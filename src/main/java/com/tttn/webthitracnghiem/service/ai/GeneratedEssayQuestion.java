package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.tttn.webthitracnghiem.model.QuestionRubricItem;
import java.util.List;

/**
 * Một câu hỏi tự luận được AI sinh tự động kèm theo Barem điểm chi tiết.
 */
public record GeneratedEssayQuestion(
        String title,
        int level,
        double maxScore,
        String sampleAnswer,
        List<QuestionRubricItem> rubrics,
        JsonNode geometry
) {
    public GeneratedEssayQuestion(String title, int level, double maxScore, String sampleAnswer, List<QuestionRubricItem> rubrics) {
        this(title, level, maxScore, sampleAnswer, rubrics, null);
    }
}
