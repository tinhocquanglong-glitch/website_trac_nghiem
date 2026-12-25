package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * One generated multiple-choice question.
 *
 * @param answer correct option, 1 = A ... 4 = D (same convention as {@code Question.ans})
 * @param level  1 easy, 2 medium, 3 hard (same convention as {@code Question.level})
 */
public record GeneratedQuestion(String title, String optionA, String optionB, String optionC, String optionD,
                                int answer, int level, JsonNode geometry) {
    public GeneratedQuestion(String title, String optionA, String optionB, String optionC, String optionD, int answer, int level) {
        this(title, optionA, optionB, optionC, optionD, answer, level, null);
    }
}
