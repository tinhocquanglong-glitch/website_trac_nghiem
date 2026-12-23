package com.tttn.webthitracnghiem.service.impl;

import com.tttn.webthitracnghiem.dto.RankItemDTO;
import com.tttn.webthitracnghiem.model.Result;
import com.tttn.webthitracnghiem.repository.ResultRepository;
import com.tttn.webthitracnghiem.service.IResultService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

@Service
public class ResultServiceImpl implements IResultService {
    @Autowired
    ResultRepository resultRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<Result> getTopTen() {
        return resultRepository.findTopTen();
    }

    @Override
    public List<RankItemDTO> getRankings(Integer grade, Integer subjectId, Integer limit) {
        return getRankings(grade, subjectId, null, limit);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<RankItemDTO> getRankings(Integer grade, Integer subjectId, Integer examId, Integer limit) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT r.id, r.username, u.full_name, u.img, r.mark, r.id_exam, e.name_exam, ")
           .append("       COALESCE(e.subject_id, sc.subject_id) AS resolved_subject_id, ")
           .append("       s.name AS resolved_subject_name, ")
           .append("       COALESCE(e.grade_level, e.target_grade, stc.grade, c.grade, ustc.grade) AS resolved_grade, ")
           .append("       COALESCE(ustc.class_name, stc.class_name) AS resolved_class_name, ")
           .append("       TIMESTAMPDIFF(SECOND, r.start_time, r.end_time) AS duration_seconds, ")
           .append("       r.end_time, ")
           .append("       e.is_practice, ")
           .append("       e.score_type ")
           .append("FROM result r ")
           .append("INNER JOIN ( ")
           .append("    SELECT r_inner.username, r_inner.id_exam, MAX(r_inner.mark) AS max_mark, MAX(r_inner.id) AS max_id ")
           .append("    FROM result r_inner ")
           .append("    WHERE r_inner.username IS NOT NULL AND r_inner.id_exam IS NOT NULL ")
           .append("    GROUP BY r_inner.username, r_inner.id_exam ")
           .append(") sub ON r.id = sub.max_id ")
           .append("LEFT JOIN user u ON r.username = u.id ")
           .append("LEFT JOIN student_tracking_class ustc ON u.class_id = ustc.id ")
           .append("LEFT JOIN exam e ON r.id_exam = e.id ")
           .append("LEFT JOIN student_tracking_class stc ON e.target_class_id = stc.id ")
           .append("LEFT JOIN lesson l ON e.lesson_id = l.id ")
           .append("LEFT JOIN chapter ch ON l.chapter_id = ch.id ")
           .append("LEFT JOIN subject_classes sc ON ch.subject_class_id = sc.id ")
           .append("LEFT JOIN classes c ON sc.class_id = c.id ")
           .append("LEFT JOIN subject s ON s.id = COALESCE(e.subject_id, sc.subject_id) ")
           .append("WHERE 1=1 ");

        if (grade != null && grade > 0) {
            sql.append(" AND COALESCE(e.grade_level, e.target_grade, stc.grade, c.grade, ustc.grade) = :grade ");
        }
        if (subjectId != null && subjectId > 0) {
            sql.append(" AND COALESCE(e.subject_id, sc.subject_id) = :subjectId ");
        }
        if (examId != null && examId > 0) {
            sql.append(" AND r.id_exam = :examId ");
        }

        sql.append("ORDER BY r.mark DESC, duration_seconds ASC, r.end_time DESC ");

        Query query = entityManager.createNativeQuery(sql.toString());
        if (grade != null && grade > 0) {
            query.setParameter("grade", grade);
        }
        if (subjectId != null && subjectId > 0) {
            query.setParameter("subjectId", subjectId);
        }
        if (examId != null && examId > 0) {
            query.setParameter("examId", examId);
        }

        int maxLimit = (limit != null && limit > 0) ? limit : 10;
        query.setMaxResults(maxLimit);

        List<Object[]> rows = query.getResultList();
        List<RankItemDTO> resultList = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm");

        for (int i = 0; i < rows.size(); i++) {
            Object[] row = rows.get(i);
            RankItemDTO dto = new RankItemDTO();
            dto.setRank(i + 1);

            dto.setResultId(row[0] != null ? ((Number) row[0]).intValue() : 0);
            String username = row[1] != null ? row[1].toString() : "";
            dto.setUsername(username);

            String fullName = row[2] != null ? row[2].toString().trim() : "";
            if (fullName.isEmpty()) {
                fullName = !username.isEmpty() ? username : "Học sinh";
            }
            dto.setFullName(fullName);

            String avatar = row[3] != null ? row[3].toString().trim() : "";
            if (avatar.isEmpty()) {
                avatar = "/img/avatar/default.jpg";
            }
            dto.setAvatar(avatar);

            dto.setMark(row[4] != null ? ((Number) row[4]).doubleValue() : 0.0);
            dto.setExamId(row[5] != null ? ((Number) row[5]).intValue() : null);
            dto.setExamName(row[6] != null ? row[6].toString() : "Bài kiểm tra");

            dto.setSubjectId(row[7] != null ? ((Number) row[7]).intValue() : null);
            dto.setSubjectName(row[8] != null ? row[8].toString() : "");

            dto.setGrade(row[9] != null ? ((Number) row[9]).intValue() : null);
            dto.setClassName(row[10] != null ? row[10].toString() : "");

            long duration = row[11] != null ? ((Number) row[11]).longValue() : 0L;
            dto.setDurationSeconds(duration);
            dto.setFormattedDuration(formatDuration(duration));

            Timestamp endTime = null;
            if (row[12] instanceof Timestamp) {
                endTime = (Timestamp) row[12];
            } else if (row[12] instanceof java.util.Date) {
                endTime = new Timestamp(((java.util.Date) row[12]).getTime());
            }
            dto.setEndTime(endTime);
            dto.setFormattedEndTime(endTime != null ? sdf.format(endTime) : "");
            boolean isPractice = toBoolean(row[13]);
            dto.setPractice(isPractice);
            String scoreType = row[14] != null ? row[14].toString() : "";
            dto.setScoreTypeLabel(!isPractice ? resolveScoreTypeLabel(scoreType) : "");

            resultList.add(dto);
        }

        return resultList;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<java.util.Map<String, Object>> getRankExamOptions(Integer grade, Integer subjectId) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT e.id, e.name_exam, e.id_name, ")
           .append("       COALESCE(e.grade_level, e.target_grade, stc.grade, c.grade) AS resolved_grade, ")
           .append("       s.name AS subject_name, ")
           .append("       COUNT(DISTINCT r.username) AS student_count, ")
           .append("       e.is_practice, ")
           .append("       e.score_type ")
           .append("FROM exam e ")
           .append("INNER JOIN result r ON r.id_exam = e.id AND r.username IS NOT NULL ")
           .append("LEFT JOIN student_tracking_class stc ON e.target_class_id = stc.id ")
           .append("LEFT JOIN lesson l ON e.lesson_id = l.id ")
           .append("LEFT JOIN chapter ch ON l.chapter_id = ch.id ")
           .append("LEFT JOIN subject_classes sc ON ch.subject_class_id = sc.id ")
           .append("LEFT JOIN classes c ON sc.class_id = c.id ")
           .append("LEFT JOIN subject s ON s.id = COALESCE(e.subject_id, sc.subject_id) ")
           .append("WHERE 1=1 ");

        if (grade != null && grade > 0) {
            sql.append(" AND COALESCE(e.grade_level, e.target_grade, stc.grade, c.grade) = :grade ");
        }
        if (subjectId != null && subjectId > 0) {
            sql.append(" AND COALESCE(e.subject_id, sc.subject_id) = :subjectId ");
        }

        sql.append("GROUP BY e.id, e.name_exam, e.id_name, resolved_grade, s.name, e.is_practice, e.score_type ")
           .append("ORDER BY e.id DESC ");

        Query query = entityManager.createNativeQuery(sql.toString());
        if (grade != null && grade > 0) {
            query.setParameter("grade", grade);
        }
        if (subjectId != null && subjectId > 0) {
            query.setParameter("subjectId", subjectId);
        }
        query.setMaxResults(100);

        List<Object[]> rows = query.getResultList();
        List<java.util.Map<String, Object>> list = new ArrayList<>();
        for (Object[] row : rows) {
            java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("id", ((Number) row[0]).intValue());
            String nameExam = row[1] != null ? row[1].toString() : "Bài kiểm tra";
            String idName = row[2] != null ? row[2].toString() : "";
            Integer resolvedGrade = row[3] != null ? ((Number) row[3]).intValue() : null;
            String subjName = row[4] != null ? row[4].toString() : "";
            long cnt = row[5] != null ? ((Number) row[5]).longValue() : 0L;
            boolean practice = toBoolean(row[6]);
            String scoreTypeLabel = !practice ? resolveScoreTypeLabel(row[7] != null ? row[7].toString() : "") : "";

            StringBuilder label = new StringBuilder(nameExam);
            if (practice) {
                label.append(" [Thi thử]");
            } else if (!scoreTypeLabel.isEmpty()) {
                label.append(" [").append(scoreTypeLabel).append("]");
            }
            if (subjName != null && !subjName.isEmpty()) {
                label.append(" (").append(subjName);
                if (resolvedGrade != null) label.append(" - K").append(resolvedGrade);
                label.append(")");
            } else if (resolvedGrade != null) {
                label.append(" (Khối ").append(resolvedGrade).append(")");
            }
            label.append(" [").append(cnt).append(" HS]");

            item.put("name", nameExam);
            item.put("practice", practice);
            item.put("idName", idName);
            item.put("grade", resolvedGrade);
            item.put("subjectName", subjName);
            item.put("studentCount", cnt);
            item.put("label", label.toString());
            list.add(item);
        }
        return list;
    }

    private String formatDuration(long seconds) {
        if (seconds <= 0) return "00:00";
        long mins = seconds / 60;
        long secs = seconds % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    @Override
    public List<Result> findByHistory(String id) {
        return resultRepository.findByHistory(id);
    }

    @Override
    public Object findSum(String id) {
        return resultRepository.findSum(id);
    }

    @Override
    public Object findAvg(String id) {
        return resultRepository.findAvg(id);
    }

    @Override
    public List<Result> findAll() {
        return resultRepository.findAll();
    }

    @Override
    public Result findById(int id) {
        return resultRepository.findById(id).orElse(null);
    }

    private boolean toBoolean(Object val) {
        if (val == null) return false;
        if (val instanceof Boolean) return (Boolean) val;
        if (val instanceof Number) return ((Number) val).intValue() != 0;
        if (val instanceof byte[]) {
            byte[] bytes = (byte[]) val;
            return bytes.length > 0 && bytes[0] != 0;
        }
        return "true".equalsIgnoreCase(val.toString()) || "1".equals(val.toString());
    }

    private String resolveScoreTypeLabel(String scoreType) {
        if (scoreType == null) return "";
        switch (scoreType.trim().toUpperCase()) {
            case "REGULAR_1": return "ĐGTX 1";
            case "REGULAR_2": return "ĐGTX 2";
            case "MIDTERM": return "ĐGK";
            case "FINAL": return "ĐCK";
            default: return "";
        }
    }
}
