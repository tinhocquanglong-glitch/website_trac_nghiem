package com.tttn.webthitracnghiem.service.ai;

import java.util.List;

/**
 * Generates multiple-choice questions from the content of one lesson.
 *
 * <p>No implementation ships with the application yet. To plug in an AI model, add a Spring bean
 * implementing this interface (for example one that calls the Claude API with a key read from an
 * environment variable). {@link QuestionGenerationService} picks it up, stores its output in the
 * question bank as questions pending review, and teachers approve them before exams can use them.
 */
public interface QuestionGenerator {

    /** False while the generator is not configured (e.g. no API key); the UI then hides the action. */
    boolean isAvailable();

    /** Questions for the request; may return fewer than asked. Output is validated by the caller. */
    List<GeneratedQuestion> generate(QuestionGenerationRequest request);

    default List<GeneratedQuestion> generateQuizQuestions(String subject, int grade, String source,
                                                           int count, List<String> excluded) {
        return generateFromUploadedLessonPlan(subject, grade, source, count, count, 0, 0);
    }

    /**
     * Sinh câu hỏi tự luận từ bài học/tài liệu kèm Barem chấm điểm checklist (Rubrics).
     */
    default List<GeneratedEssayQuestion> generateEssayQuestions(
            String subjectName, Integer grade, String lessonTitle, String content,
            int count, int easy, int medium, int hard) {
        return List.of();
    }

    default List<GeneratedEssayQuestion> generateEssayQuestions(
            String subjectName, Integer grade, String lessonTitle, String content,
            int count, int easy, int medium, int hard, QuestionDiagramRequest diagrams) {
        return generateEssayQuestions(subjectName, grade, lessonTitle, content, count, easy, medium, hard);
    }

    /**
     * Generates multiple-choice questions directly from raw lesson-plan document content,
     * applying strict pedagogical filtering to ignore teacher management/administrative sections
     * and strictly extract pure subject-matter knowledge.
     */
    default List<GeneratedQuestion> generateFromUploadedLessonPlan(
            String subjectName, Integer grade, String content, int count, int easy, int medium, int hard) {
        int c = Math.max(1, count);
        return generate(new QuestionGenerationRequest(
                subjectName != null ? subjectName : "",
                grade != null ? grade : 0,
                "Bài học từ tài liệu KHBD",
                null,
                content != null && content.length() > 8000 ? content.substring(0, 8000) : (content != null ? content : ""),
                c, easy, medium, hard
        ));
    }

    default List<GeneratedQuestion> generateFromUploadedLessonPlan(
            String subjectName, Integer grade, String content, int count, int easy, int medium, int hard,
            QuestionDiagramRequest diagrams) {
        return generateFromUploadedLessonPlan(subjectName, grade, content, count, easy, medium, hard);
    }
}
