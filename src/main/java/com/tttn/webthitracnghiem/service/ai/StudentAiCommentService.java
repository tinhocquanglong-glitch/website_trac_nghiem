package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch vụ sinh nhận xét học sinh tự động bằng AI (Google Gemini) kết hợp chuẩn sư phạm Bộ GD&ĐT
 * và bộ quy tắc tinh gọn từ giải pháp SMAS AI.
 */
@Service
public class StudentAiCommentService {
    private static final Logger logger = LoggerFactory.getLogger(StudentAiCommentService.class);
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final String apiKey;
    private final String model;
    private final String baseUrl;

    @Autowired
    public StudentAiCommentService(
            ObjectMapper objectMapper,
            @Value("${gemini.api.key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${gemini.model:${GEMINI_MODEL:" + DEFAULT_MODEL + "}}") String model,
            @Value("${gemini.api.url:${GEMINI_API_URL:" + DEFAULT_BASE_URL + "}}") String baseUrl,
            @Value("${gemini.timeout.ms:${GEMINI_TIMEOUT_MS:30000}}") int timeoutMs) {
        this(objectMapper, createRestTemplate(timeoutMs), apiKey, model, baseUrl);
    }

    StudentAiCommentService(ObjectMapper objectMapper, RestTemplate restTemplate,
                            String apiKey, String model, String baseUrl) {
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplate;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public boolean isAvailable() {
        return !apiKey.isBlank() && !baseUrl.isBlank();
    }

    /**
     * Sinh nhận xét cho danh sách học sinh theo yêu cầu.
     */
    public StudentCommentGenerateResponse generateComments(StudentCommentGenerateRequest request) {
        if (request == null || request.getStudents() == null || request.getStudents().isEmpty()) {
            return StudentCommentGenerateResponse.fail("Danh sách học sinh trống. Vui lòng kiểm tra lại bảng lớp.");
        }

        // Lọc học sinh cần sinh nhận xét theo fillMode
        boolean emptyOnly = !"OVERWRITE_ALL".equalsIgnoreCase(request.getFillMode());
        List<StudentCommentInputItem> targetStudents = new ArrayList<>();
        for (StudentCommentInputItem s : request.getStudents()) {
            if (s.getFullName() == null || s.getFullName().trim().isEmpty()) {
                continue;
            }
            if (emptyOnly) {
                if (s.getCurrentComment() == null || s.getCurrentComment().trim().isEmpty()) {
                    targetStudents.add(s);
                }
            } else {
                targetStudents.add(s);
            }
        }

        if (targetStudents.isEmpty()) {
            return StudentCommentGenerateResponse.fail(
                    "Tất cả học sinh trong danh sách đã có nhận xét. Thầy/cô vui lòng chọn chế độ 'Điền lại tất cả' nếu muốn tạo mới toàn bộ.");
        }

        // Chuẩn hóa mức đánh giá cho từng học sinh
        for (StudentCommentInputItem s : targetStudents) {
            s.setCurrentEvaluation(resolveEvaluation(s));
        }

        // Thử sinh bằng Gemini AI
        if (isAvailable()) {
            try {
                List<StudentCommentOutputItem> aiComments = callGeminiForComments(request, targetStudents);
                if (aiComments != null && !aiComments.isEmpty()) {
                    return StudentCommentGenerateResponse.ok(
                            "Đã sinh thành công nhận xét bằng Trợ lý AI cho " + aiComments.size() + " học sinh.",
                            aiComments,
                            this.model.isBlank() ? DEFAULT_MODEL : this.model
                    );
                }
            } catch (Exception ex) {
                logger.warn("Gọi Gemini AI thất bại ({}), chuyển sang bộ ngân hàng nhận xét sư phạm chuẩn.", ex.getMessage());
            }
        } else {
            logger.info("Gemini API key chưa được cấu hình, sử dụng ngân hàng nhận xét chuẩn sư phạm.");
        }

        // Fallback: Sử dụng ngân hàng nhận xét sư phạm thông minh
        List<StudentCommentOutputItem> fallbackComments = generateFallbackComments(request, targetStudents);
        return StudentCommentGenerateResponse.ok(
                "Đã sinh nhận xét chuẩn sư phạm cho " + fallbackComments.size() + " học sinh (Hệ thống mẫu chuẩn Bộ GD&ĐT).",
                fallbackComments,
                "PedagogicalTemplateEngine"
        );
    }

    /**
     * Suy luận mức đánh giá Tốt / Khá / Đạt / Chưa đạt dựa trên điểm số hoặc đánh giá hiện có.
     */
    public String resolveEvaluation(StudentCommentInputItem student) {
        String eval = student.getCurrentEvaluation();
        if (eval != null && !eval.trim().isEmpty()) {
            String clean = eval.trim();
            if (clean.equalsIgnoreCase("T") || clean.equalsIgnoreCase("Tốt")) return "Tốt";
            if (clean.equalsIgnoreCase("Khá")) return "Khá";
            if (clean.equalsIgnoreCase("Đ") || clean.equalsIgnoreCase("H") || clean.equalsIgnoreCase("Đạt") || clean.equalsIgnoreCase("Hoàn thành")) return "Đạt";
            if (clean.equalsIgnoreCase("C") || clean.equalsIgnoreCase("Chưa đạt") || clean.equalsIgnoreCase("Chưa hoàn thành")) return "Chưa đạt";
            return clean;
        }

        BigDecimal score = student.getAverageScore();
        if (score == null) score = student.getFinalScore();
        if (score == null) score = student.getMidtermScore();
        if (score == null) score = student.getRegularScore1();

        if (score != null) {
            double val = score.doubleValue();
            if (val >= 8.0) return "Tốt";
            if (val >= 6.5) return "Khá";
            if (val >= 5.0) return "Đạt";
            return "Chưa đạt";
        }

        return "Đạt"; // Mặc định Đạt theo quy chuẩn tiểu học/THCS
    }

    private List<StudentCommentOutputItem> callGeminiForComments(StudentCommentGenerateRequest request,
                                                                 List<StudentCommentInputItem> students) {
        String prompt = buildPrompt(request, students);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contents", List.of(Map.of(
                "parts", List.of(Map.of("text", prompt)))));
        payload.put("generationConfig", Map.of(
                "temperature", 0.7,
                "maxOutputTokens", 8192,
                "responseMimeType", "application/json"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-goog-api-key", apiKey);

        List<String> modelsToTry = new ArrayList<>();
        if (!model.isBlank()) {
            modelsToTry.add(model);
        }
        for (String candidate : List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash", "gemini-3.5-flash")) {
            if (!modelsToTry.contains(candidate)) {
                modelsToTry.add(candidate);
            }
        }

        Exception lastException = null;
        for (String targetModel : modelsToTry) {
            URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                    .path("/models/{model}:generateContent")
                    .buildAndExpand(targetModel)
                    .toUri();
            ResponseEntity<String> response;
            try {
                logger.info("Sinh nhận xét học sinh bằng Gemini model '{}'...", targetModel);
                response = restTemplate.postForEntity(uri, new HttpEntity<>(payload, headers), String.class);
            } catch (HttpStatusCodeException ex) {
                lastException = ex;
                logger.warn("Gemini model '{}' trả về HTTP {}: {}", targetModel, ex.getRawStatusCode(), ex.getResponseBodyAsString());
                continue;
            } catch (RestClientException ex) {
                lastException = ex;
                logger.warn("Gemini model '{}' kết nối lỗi: {}", targetModel, ex.getMessage());
                continue;
            }

            try {
                List<StudentCommentOutputItem> result = parseGeminiResponse(response.getBody());
                if (!result.isEmpty()) {
                    logger.info("Sinh thành công {} nhận xét bằng model '{}'", result.size(), targetModel);
                    return result;
                }
            } catch (Exception ex) {
                logger.warn("Không parse được JSON từ Gemini model '{}': {}", targetModel, ex.getMessage());
            }
        }

        if (lastException != null) {
            logger.warn("Tất cả các model Gemini đều không phản hồi: {}", lastException.getMessage());
        }
        return Collections.emptyList();
    }

    private String buildPrompt(StudentCommentGenerateRequest request, List<StudentCommentInputItem> students) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là Chuyên gia Giáo dục và Trợ lý Giáo viên chuẩn Bộ Giáo dục & Đào tạo Việt Nam (Thông tư 22/2016 và 27/2020).\n");
        sb.append("Hãy viết nhận xét cho từng học sinh trong lớp theo đúng tinh thần sư phạm, ngắn gọn, tự nhiên, tạo động lực.\n\n");

        sb.append("THÔNG TIN BỐI CẢNH:\n");
        if (request.getClassName() != null && !request.getClassName().isBlank()) {
            sb.append("- Lớp: ").append(request.getClassName()).append("\n");
        }
        sb.append("- Học kỳ: ").append(request.getSemester() != null ? request.getSemester() : 1)
          .append(", Tháng: ").append(request.getMonth() != null ? request.getMonth() : "hiện tại").append("\n");

        String subjectName = request.getSubjectName();
        if (subjectName != null && !subjectName.isBlank()) {
            sb.append("- Môn học: ").append(subjectName).append("\n");
        } else {
            sb.append("- Sổ theo dõi: Sổ chủ nhiệm / Hoạt động giáo dục chung\n");
        }

        StudentAiCommentCategory cat = request.getCategory() != null ? request.getCategory() : StudentAiCommentCategory.SUBJECT;
        sb.append("- Nội dung nhận xét: ").append(cat.getDisplayName()).append(" (").append(cat.getDescription()).append(")\n");

        if (request.getTeacherNotes() != null && !request.getTeacherNotes().isBlank()) {
            sb.append("- Ghi chú riêng của giáo viên: ").append(request.getTeacherNotes().trim()).append("\n");
        }

        sb.append("\nQUY TẮC SƯ PHẠM BẮT BUỘC:\n");
        sb.append("1. Tất cả các câu nhận xét BẮT BUỘC BẮT ĐẦU bằng từ 'Em ' (Ví dụ: 'Em tiếp thu bài nhanh...', 'Em hoàn thành tốt các bài tập...', 'Em cần chú ý rèn thêm tính cẩn thận...').\n");
        sb.append("2. Mỗi học sinh đúng 1 đến 2 câu ngắn gọn, súc tích (15 - 35 từ), đi thẳng vào năng lực hoặc thái độ, không lan man, không ghi số thứ tự hay gạch đầu dòng trong câu.\n");
        sb.append("3. Phân tầng theo mức đánh giá chuẩn Bộ GD&ĐT:\n");
        sb.append("   - Mức 'Tốt': Khen ngợi năng lực, sự tích cực, tiếp thu bài nhanh, tự giác và sáng tạo. Lời khen trang trọng, truyền cảm hứng.\n");
        sb.append("   - Mức 'Khá' hoặc 'Đạt': Ghi nhận sự cố gắng hoàn thành nhiệm vụ học tập, chỉ ra hướng để em tiếp tục phát huy. TUYỆT ĐỐI KHÔNG dùng các từ phóng đại như 'giỏi', 'rất tốt', 'xuất sắc', 'nổi bật'.\n");
        sb.append("   - Mức 'Chưa đạt': Nhẹ nhàng, ân cần nêu rõ hạn chế cụ thể (chưa tập trung, cần luyện thêm bài tập, cần rèn tính cẩn thận...) và hướng dẫn giải pháp khắc phục cụ thể để gia đình cùng phối hợp.\n");
        sb.append("4. TÍNH ĐA DẠNG: Các học sinh cùng mức xếp loại PHẢI CÓ CÂU NHẬN XÉT KHÁC NHAU, sử dụng vốn từ phong phú, không lặp lại nguyên văn giữa các em.\n");
        sb.append("5. ĐỊNH DẠNG ĐẦU RA: Trả về một mảng JSON thuần túy (Array of Objects) với cấu trúc:\n");
        sb.append("[\n");
        sb.append("  {\n");
        sb.append("    \"studentId\": 1,\n");
        sb.append("    \"fullName\": \"Họ và tên\",\n");
        sb.append("    \"evaluation\": \"Tốt\",\n");
        sb.append("    \"comment\": \"Em tiếp thu bài nhanh, tự giác trong học tập và hoàn thành xuất sắc các nội dung bài học.\"\n");
        sb.append("  }\n");
        sb.append("]\n\n");

        sb.append("DANH SÁCH HỌC SINH:\n");
        for (int i = 0; i < students.size(); i++) {
            StudentCommentInputItem s = students.get(i);
            sb.append(i + 1).append(". ID: ").append(s.getStudentId())
              .append(" | Tên: ").append(s.getFullName())
              .append(" | Mức xếp loại: ").append(s.getCurrentEvaluation());
            if (s.getAverageScore() != null) {
                sb.append(" | ĐTB: ").append(s.getAverageScore());
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    private List<StudentCommentOutputItem> parseGeminiResponse(String responseBody) throws Exception {
        if (responseBody == null || responseBody.isBlank()) {
            return Collections.emptyList();
        }

        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            return Collections.emptyList();
        }

        JsonNode parts = candidates.get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty()) {
            return Collections.emptyList();
        }

        String rawText = parts.get(0).path("text").asText("");
        String jsonText = extractJsonArray(rawText);

        List<Map<String, Object>> list = objectMapper.readValue(jsonText, new TypeReference<>() {});
        List<StudentCommentOutputItem> result = new ArrayList<>();

        for (Map<String, Object> map : list) {
            Integer studentId = null;
            Object idObj = map.get("studentId");
            if (idObj instanceof Number) {
                studentId = ((Number) idObj).intValue();
            } else if (idObj != null) {
                try {
                    studentId = Integer.parseInt(idObj.toString().trim());
                } catch (NumberFormatException ignored) {}
            }

            String fullName = map.get("fullName") != null ? map.get("fullName").toString().trim() : "";
            String evaluation = map.get("evaluation") != null ? map.get("evaluation").toString().trim() : "Đạt";
            String comment = map.get("comment") != null ? map.get("comment").toString().trim() : "";

            if (!comment.isBlank()) {
                // Đảm bảo câu nhận xét luôn bắt đầu bằng "Em "
                if (!comment.toLowerCase().startsWith("em ")) {
                    comment = "Em " + Character.toLowerCase(comment.charAt(0)) + comment.substring(1);
                }
                result.add(new StudentCommentOutputItem(studentId, fullName, evaluation, comment));
            }
        }

        return result;
    }

    private String extractJsonArray(String raw) {
        String text = raw.trim();
        if (text.startsWith("```json")) {
            text = text.substring(7);
        } else if (text.startsWith("```")) {
            text = text.substring(3);
        }
        if (text.endsWith("```")) {
            text = text.substring(0, text.length() - 3);
        }
        text = text.trim();

        int firstBracket = text.indexOf('[');
        int lastBracket = text.lastIndexOf(']');
        if (firstBracket != -1 && lastBracket > firstBracket) {
            return text.substring(firstBracket, lastBracket + 1);
        }
        return text;
    }

    /**
     * Ngân hàng nhận xét sư phạm chuẩn Bộ GD&ĐT xoay vòng thông minh cho Fallback
     */
    private List<StudentCommentOutputItem> generateFallbackComments(StudentCommentGenerateRequest request,
                                                                    List<StudentCommentInputItem> students) {
        List<StudentCommentOutputItem> result = new ArrayList<>();
        StudentAiCommentCategory category = request.getCategory() != null ? request.getCategory() : StudentAiCommentCategory.SUBJECT;
        String subject = request.getSubjectName() != null && !request.getSubjectName().isBlank() ? request.getSubjectName() : "môn học";

        Map<String, List<String>> templates = getPedagogicalTemplates(category, subject);

        int countTot = 0, countKha = 0, countDat = 0, countChuaDat = 0;

        for (StudentCommentInputItem s : students) {
            String eval = s.getCurrentEvaluation();
            List<String> pool;
            int idx;
            if ("Tốt".equalsIgnoreCase(eval)) {
                pool = templates.get("TOT");
                idx = countTot++;
            } else if ("Khá".equalsIgnoreCase(eval)) {
                pool = templates.get("KHA");
                idx = countKha++;
            } else if ("Chưa đạt".equalsIgnoreCase(eval)) {
                pool = templates.get("CHUADAT");
                idx = countChuaDat++;
            } else {
                pool = templates.get("DAT");
                idx = countDat++;
            }

            String comment = pool.get(idx % pool.size());
            result.add(new StudentCommentOutputItem(s.getStudentId(), s.getFullName(), eval, comment));
        }

        return result;
    }

    private Map<String, List<String>> getPedagogicalTemplates(StudentAiCommentCategory category, String subject) {
        Map<String, List<String>> map = new HashMap<>();

        if (category == StudentAiCommentCategory.CORE_COMPETENCIES) {
            map.put("TOT", List.of(
                    "Em có khả năng tự học tốt, chủ động tìm tòi kiến thức và giải quyết các bài tập độc lập.",
                    "Em tích cực hợp tác với bạn bè trong thảo luận nhóm, biết lắng nghe và đóng góp ý kiến hay.",
                    "Em có tư duy sáng tạo, tự tin trình bày quan điểm cá nhân trước tập thể lớp.",
                    "Em thể hiện năng lực giải quyết vấn đề xuất sắc, biết vận dụng kiến thức linh hoạt.",
                    "Em chủ động tự giác trong học tập, giao tiếp lưu loát và hợp tác rất hiệu quả với bạn bè."
            ));
            map.put("KHA", List.of(
                    "Em có ý thức tự giác học tập, cần phát huy thêm tinh thần chủ động phát biểu xây dựng bài.",
                    "Em tích cực tham gia hoạt động nhóm cùng các bạn, cần tự tin hơn khi trình bày ý kiến.",
                    "Em biết cách giải quyết các nhiệm vụ học tập được giao, cần rèn luyện thêm kỹ năng sáng tạo.",
                    "Em biết lắng nghe ý kiến của bạn, phối hợp tương đối tốt trong các hoạt động tập thể."
            ));
            map.put("DAT", List.of(
                    "Em hoàn thành nhiệm vụ học tập theo hướng dẫn của thầy cô, cần mạnh dạn trao đổi với bạn bè.",
                    "Em có tinh thần hợp tác trong giờ học, cần chú ý phát huy tính tự chủ và rèn luyện kỹ năng tự học.",
                    "Em lắng nghe giáo viên hướng dẫn, hoàn thành bài tập cơ bản đúng yêu cầu.",
                    "Em biết phối hợp cùng nhóm, cần chủ động hơn trong việc tìm kiếm thông tin và giải quyết bài tập."
            ));
            map.put("CHUADAT", List.of(
                    "Em cần chủ động hơn trong học tập, mạnh dạn trao đổi với thầy cô và bạn bè khi gặp bài khó.",
                    "Em còn rụt rè trong giao tiếp, cần tích cực tham gia thảo luận nhóm để rèn kỹ năng tự tin.",
                    "Em cần tập trung chú ý hơn trong giờ học để hoàn thành tốt các nhiệm vụ được giao.",
                    "Em cần rèn luyện thêm khả năng tự học ở nhà và chuẩn bị bài chu đáo trước khi đến lớp."
            ));
        } else if (category == StudentAiCommentCategory.QUALITIES) {
            map.put("TOT", List.of(
                    "Em chăm chỉ, trung thực, có tinh thần trách nhiệm cao và luôn lễ phép với thầy cô.",
                    "Em luôn hòa đồng, biết yêu thương, chia sẻ và nhiệt tình giúp đỡ bạn bè trong lớp.",
                    "Em có ý thức tổ chức kỷ luật rất tốt, tích cực giữ gìn vệ sinh và bảo vệ tài sản chung.",
                    "Em luôn có tinh thần trách nhiệm với công việc của lớp, là tấm gương sáng về nề nếp.",
                    "Em ngoan ngoãn, trung thực trong học tập, luôn sẵn sàng hỗ trợ các bạn cùng tiến bộ."
            ));
            map.put("KHA", List.of(
                    "Em chăm ngoan, lễ phép, luôn hoàn thành các nhiệm vụ được giao và hòa nhã với bạn bè.",
                    "Em có tinh thần đoàn kết, chấp hành tốt nội quy lớp học, cần tiếp tục phát huy.",
                    "Em trung thực trong học tập và rèn luyện, có ý thức giữ gìn nền nếp chung của lớp.",
                    "Em có ý thức bảo vệ của công và giữ gìn vệ sinh trường lớp, cần phát huy tính chủ động."
            ));
            map.put("DAT", List.of(
                    "Em chấp hành nội quy trường lớp, ngoan ngoãn và biết vâng lời thầy cô.",
                    "Em hòa đồng với bạn bè, cần rèn luyện thêm tính kiên trì và chủ động trong công việc chung.",
                    "Em đi học chuyên cần, cư xử đúng mực, cần tích cực hơn trong các phong trào của lớp.",
                    "Em có tinh thần trách nhiệm với việc học, cần chú ý cẩn thận hơn trong sinh hoạt hằng ngày."
            ));
            map.put("CHUADAT", List.of(
                    "Em cần nâng cao ý thức chấp hành nội quy lớp học và giữ gìn trật tự trong giờ học.",
                    "Em cần rèn luyện thêm tính trung thực, cẩn thận và thực hiện đúng thời gian biểu.",
                    "Em cần chú ý lễ phép hơn với thầy cô và thân ái, hòa đồng giúp đỡ bạn bè trong lớp.",
                    "Em cần nghiêm túc hoàn thành nhiệm vụ được giao và chú ý giữ gìn nề nếp học tập."
            ));
        } else if (category == StudentAiCommentCategory.OVERALL) {
            map.put("TOT", List.of(
                    "Em có sự tiến bộ vượt bậc về mọi mặt, hoàn thành xuất sắc các nội dung học tập và rèn luyện.",
                    "Em chăm ngoan, học giỏi đều các môn, luôn dẫn đầu phong trào thi đua của lớp.",
                    "Em đạt kết quả học tập và rèn luyện rất tốt, có tinh thần cầu tiến và ý thức tự giác cao.",
                    "Em nắm vững kiến thức toàn diện, tích cực tham gia các hoạt động giáo dục của nhà trường."
            ));
            map.put("KHA", List.of(
                    "Em có nhiều nỗ lực và tiến bộ trong học tập, hoàn thành tốt các mục tiêu đề ra.",
                    "Em tiếp thu bài khá tốt, nề nếp ổn định, cần cố gắng hơn để đạt kết quả cao hơn nữa.",
                    "Em chăm ngoan, tích cực hoàn thành nhiệm vụ học tập, cần phát huy phong độ trong các kỳ tới.",
                    "Em có tinh thần học tập nghiêm túc, kết quả các môn tương đối đồng đều."
            ));
            map.put("DAT", List.of(
                    "Em hoàn thành chương trình học tập theo yêu cầu, cần cố gắng rèn luyện thêm ở các môn còn yếu.",
                    "Em có ý thức học tập và rèn luyện, cần tập trung hơn để cải thiện kết quả môn học.",
                    "Em đạt chuẩn kiến thức kỹ năng cơ bản, cần tăng cường tự học và làm thêm bài tập tại nhà.",
                    "Em ngoan ngoãn, hoàn thành nội dung bài học trên lớp, cần rèn thêm tính chuyên cần."
            ));
            map.put("CHUADAT", List.of(
                    "Em cần nỗ lực nhiều hơn trong học tập, gia đình cần phối hợp giúp đỡ em ôn luyện kiến thức cơ bản.",
                    "Em cần tập trung chú ý nghe giảng và hoàn thành bài tập đầy đủ trước khi đến lớp.",
                    "Em còn chậm trong việc tiếp thu bài, cần rèn luyện thêm kỹ năng học tập và ôn tập thường xuyên.",
                    "Em cần cố gắng rèn luyện nề nếp và chăm chỉ học bài hơn để theo kịp chương trình của lớp."
            ));
        } else {
            // StudentAiCommentCategory.SUBJECT hoặc SPECIFIC_COMPETENCIES
            map.put("TOT", List.of(
                    "Em tiếp thu bài " + subject + " nhanh, nắm vững kiến thức trọng tâm và thực hành rất tốt.",
                    "Em có tư duy tốt trong môn " + subject + ", giải quyết các bài tập thành thạo và sáng tạo.",
                    "Em rất tích cực trong giờ học " + subject + ", hăng hái phát biểu và làm bài tập chính xác.",
                    "Em có kỹ năng môn " + subject + " thành thạo, chủ động hỗ trợ bạn bè trong các giờ thực hành.",
                    "Em thể hiện năng lực vượt trội trong môn " + subject + ", vận dụng kiến thức vào thực tế rất tốt."
            ));
            map.put("KHA", List.of(
                    "Em nắm được kiến thức môn " + subject + ", làm bài tập đầy đủ, cần rèn thêm kỹ năng nâng cao.",
                    "Em tiếp thu bài tương đối tốt, thao tác thực hành môn " + subject + " đúng quy trình.",
                    "Em có ý thức học tập tốt môn " + subject + ", cần tự tin hơn khi trình bày lời giải trước lớp.",
                    "Em hoàn thành các yêu cầu của môn " + subject + ", cần tiếp tục phát huy tính chủ động."
            ));
            map.put("DAT", List.of(
                    "Em hoàn thành các bài tập cơ bản môn " + subject + ", cần chú ý rèn thêm tính cẩn thận.",
                    "Em nắm được nội dung trọng tâm môn " + subject + ", cần tích cực thực hành nhiều hơn.",
                    "Em biết vận dụng kiến thức môn " + subject + " vào bài làm, cần chú ý theo dõi kỹ bài giảng.",
                    "Em đạt yêu cầu của bài học môn " + subject + ", cần dành thêm thời gian tự luyện tập ở nhà."
            ));
            map.put("CHUADAT", List.of(
                    "Em cần tập trung hơn trong giờ học " + subject + " và tích cực ôn luyện lại các kiến thức cơ bản.",
                    "Em thao tác môn " + subject + " còn chậm, cần rèn luyện thêm để nắm vững phương pháp làm bài.",
                    "Em cần chú ý lắng nghe thầy cô hướng dẫn môn " + subject + " và làm bài tập đầy đủ hơn.",
                    "Em cần cố gắng nhiều hơn ở môn " + subject + ", chủ động hỏi thầy cô khi chưa hiểu bài."
            ));
        }

        return map;
    }

    private static RestTemplate createRestTemplate(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        return new RestTemplate(factory);
    }

    private static String normalizeBaseUrl(String url) {
        if (url == null || url.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
