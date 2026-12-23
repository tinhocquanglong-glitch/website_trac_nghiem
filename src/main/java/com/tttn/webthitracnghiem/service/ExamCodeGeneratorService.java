package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.Classes;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.repository.ClassesRepository;
import com.tttn.webthitracnghiem.repository.ExamRepository;
import com.tttn.webthitracnghiem.repository.SubjectRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Service sinh mã đề thi tự động, thông minh theo môn/khối và đảm bảo không trùng lặp (Zero-Collision).
 * Hỗ trợ bộ nhớ đệm giữ chỗ tạm thời (Reservation Cache) để chống xung đột khi nhiều người tạo đề cùng lúc.
 */
@Service
public class ExamCodeGeneratorService {

    private static final Logger logger = LoggerFactory.getLogger(ExamCodeGeneratorService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHANUMERIC = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"; // loại trừ 0, 1, I, O để tránh nhầm lẫn
    private static final long RESERVATION_TTL_MS = 10 * 60 * 1000L; // Giữ chỗ 10 phút

    // Bộ nhớ đệm giữ chỗ: key = mã đề thi (chữ hoa), value = thời điểm hết hạn (ms)
    private final ConcurrentHashMap<String, Long> reservationCache = new ConcurrentHashMap<>();

    private final ExamRepository examRepository;
    private final SubjectRepository subjectRepository;
    private final ClassesRepository classesRepository;

    public ExamCodeGeneratorService(ExamRepository examRepository,
                                    SubjectRepository subjectRepository,
                                    ClassesRepository classesRepository) {
        this.examRepository = examRepository;
        this.subjectRepository = subjectRepository;
        this.classesRepository = classesRepository;
    }

    /**
     * Sinh mã đề thi duy nhất, an toàn, không trùng trong DB và không trùng với các mã đang được người khác giữ chỗ.
     *
     * @param subjectId ID môn học (tùy chọn)
     * @param gradeId   ID lớp/khối (tùy chọn)
     * @param username  Tên đăng nhập giáo viên (tùy chọn, để tăng entropy)
     * @return Mã đề thi duy nhất (ví dụ: TOAN9_261119_7F2, HOA8_261119_8K1, DE_261119_4A9)
     */
    public synchronized String generateUniqueExamCode(Integer subjectId, Integer gradeId, String username) {
        cleanExpiredReservations();

        String subjectPrefix = resolveSubjectPrefix(subjectId);
        String gradeSuffix = resolveGradeSuffix(gradeId);
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));

        String basePrefix = subjectPrefix + gradeSuffix;
        if (basePrefix.isBlank()) {
            basePrefix = "DE";
        }

        // Tối đa 20 lần thử để tìm mã duy nhất trong DB và Cache
        int randomLength = 3;
        for (int attempt = 1; attempt <= 20; attempt++) {
            if (attempt > 10) {
                randomLength = 4; // Tăng chiều dài nếu không gian ngẫu nhiên bị hẹp
            }
            String randomPart = generateRandomString(randomLength);
            String candidateCode = String.format("%s_%s_%s", basePrefix, dateStr, randomPart);

            if (isCodeAvailable(candidateCode)) {
                // Đặt giữ chỗ tạm thời trong 10 phút
                reservationCache.put(candidateCode.toUpperCase(Locale.ROOT), System.currentTimeMillis() + RESERVATION_TTL_MS);
                logger.info("Generated unique exam code '{}' for user '{}' (attempt {})", candidateCode, username, attempt);
                return candidateCode;
            }
        }

        // Trường hợp phòng thủ cực đoan (Fallback timestamp mili-giây)
        String fallbackCode = String.format("%s_%s_%X", basePrefix, dateStr, System.currentTimeMillis() % 0xFFFFFF);
        reservationCache.put(fallbackCode.toUpperCase(Locale.ROOT), System.currentTimeMillis() + RESERVATION_TTL_MS);
        return fallbackCode;
    }

    /**
     * Kiểm tra xem mã đề thi có khả dụng (chưa tồn tại trong DB và chưa bị giữ chỗ) hay không.
     */
    public boolean isCodeAvailable(String code) {
        if (code == null || code.trim().isEmpty()) {
            return false;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);

        // 1. Kiểm tra trong DB (không phân biệt hoa thường)
        if (examRepository.existsByIdName(normalized)) {
            return false;
        }

        // 2. Kiểm tra trong Reservation Cache
        Long expiry = reservationCache.get(normalized);
        if (expiry != null) {
            if (System.currentTimeMillis() < expiry) {
                return false; // Mã đang được người khác giữ chỗ
            } else {
                reservationCache.remove(normalized); // Đã hết hạn giữ chỗ
            }
        }

        return true;
    }

    /**
     * Giải phóng mã giữ chỗ khi đề thi đã được lưu thành công vào Database hoặc khi hủy.
     */
    public void releaseReservation(String code) {
        if (code != null) {
            reservationCache.remove(code.trim().toUpperCase(Locale.ROOT));
        }
    }

    /**
     * Dọn dẹp các mã đề thi đã hết hạn giữ chỗ trong cache.
     */
    private void cleanExpiredReservations() {
        long now = System.currentTimeMillis();
        reservationCache.entrySet().removeIf(entry -> entry.getValue() < now);
    }

    /**
     * Trích xuất tiền tố viết tắt chuẩn cho môn học (TOAN, LY, HOA, SINH, KHTN...).
     */
    private String resolveSubjectPrefix(Integer subjectId) {
        if (subjectId == null || subjectId <= 0) {
            return "";
        }
        Subject subject = subjectRepository.findById(subjectId).orElse(null);
        if (subject == null || subject.getName() == null || subject.getName().isBlank()) {
            return "";
        }

        String rawName = subject.getName().trim().toLowerCase(Locale.ROOT);
        String unaccented = removeAccents(rawName);

        // Danh mục tiền tố sư phạm phổ biến
        if (unaccented.contains("toan")) return "TOAN";
        if (unaccented.contains("hoa hoc") || unaccented.equals("hoa")) return "HOA";
        if (unaccented.contains("vat ly") || unaccented.contains("vat li") || unaccented.equals("ly")) return "LY";
        if (unaccented.contains("sinh hoc") || unaccented.equals("sinh")) return "SINH";
        if (unaccented.contains("khoa hoc tu nhien") || unaccented.equals("khtn")) return "KHTN";
        if (unaccented.contains("tin hoc") || unaccented.equals("tin")) return "TIN";
        if (unaccented.contains("tieng anh") || unaccented.contains("ngoai ngu") || unaccented.equals("anh")) return "ANH";
        if (unaccented.contains("ngu van") || unaccented.contains("van")) return "VAN";
        if (unaccented.contains("lich su va dia ly")) return "SUDIA";
        if (unaccented.contains("lich su") || unaccented.equals("su")) return "SU";
        if (unaccented.contains("dia ly") || unaccented.contains("dia li") || unaccented.equals("dia")) return "DIA";
        if (unaccented.contains("giao duc cong dan") || unaccented.equals("gdcd")) return "GDCD";
        if (unaccented.contains("cong nghe")) return "CN";

        // Rút gọn mặc định cho các môn khác
        String[] words = unaccented.replaceAll("[^a-z0-9\\s]", "").split("\\s+");
        if (words.length == 1) {
            return words[0].toUpperCase(Locale.ROOT);
        }
        StringBuilder acronym = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) acronym.append(Character.toUpperCase(w.charAt(0)));
        }
        return acronym.length() > 6 ? acronym.substring(0, 6) : acronym.toString();
    }

    /**
     * Trích xuất số khối từ lớp/khối (Ví dụ: Khối 9 -> "9", Lớp 10A1 -> "10").
     */
    private String resolveGradeSuffix(Integer gradeId) {
        if (gradeId == null || gradeId <= 0) {
            return "";
        }
        Classes cls = classesRepository.findById(gradeId).orElse(null);
        if (cls == null) {
            return "";
        }
        if (cls.getGrade() != null && cls.getGrade() > 0) {
            return String.valueOf(cls.getGrade());
        }
        // Trích xuất số từ tên lớp (nếu có)
        String name = cls.getNameClass();
        if (name != null) {
            java.util.regex.Matcher m = Pattern.compile("\\d+").matcher(name);
            if (m.find()) {
                return m.group();
            }
        }
        return "";
    }

    private static String generateRandomString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHANUMERIC.charAt(RANDOM.nextInt(ALPHANUMERIC.length())));
        }
        return sb.toString();
    }

    private static String removeAccents(String text) {
        if (text == null) return "";
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD);
        Pattern pattern = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
        return pattern.matcher(normalized).replaceAll("").replace('đ', 'd').replace('Đ', 'D');
    }
}
