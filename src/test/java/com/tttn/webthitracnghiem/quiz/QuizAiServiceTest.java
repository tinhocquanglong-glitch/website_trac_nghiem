package com.tttn.webthitracnghiem.quiz;

import com.tttn.webthitracnghiem.service.FileContentExtractorService;
import com.tttn.webthitracnghiem.service.ai.GeneratedQuestion;
import com.tttn.webthitracnghiem.service.ai.QuestionGenerationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class QuizAiServiceTest {
    private final QuizAuthorService author = mock(QuizAuthorService.class);
    private final QuestionGenerationService ai = mock(QuestionGenerationService.class);
    private final QuizAiService service = new QuizAiService(author, new FileContentExtractorService(), ai);

    @BeforeEach
    void setUp() {
        when(author.aiScope("teacher", 10, 8)).thenReturn(new QuizAuthorService.AiScope("Toán", 8));
    }

    @Test
    void discardsExistingQuestionsAndInvalidOptionsAndCapsTheBatch() {
        String source = "Tam giác có ba cạnh.";
        List<String> excluded = List.of("Ba cạnh là đặc điểm của hình nào?");
        when(ai.isAvailable()).thenReturn(true);
        when(ai.generateQuizQuestions("Toán", 8, source, 2, excluded)).thenReturn(List.of(
                item("BA CẠNH là đặc điểm của hình nào ?", "A", 2),
                item("Thiếu một phương án", "", 2),
                item("Sai định dạng đáp án", "A", 0),
                new GeneratedQuestion("Phương án lặp", "A", "  a ", "C", "D", 1, 1),
                item("Câu hợp lệ 1", "A", 2),
                item(" Câu hợp lệ 1? ", "A", 2),
                item("Câu hợp lệ 2", "A", 3),
                item("Câu vượt số lượng", "A", 4)));

        var questions = service.generate("teacher", new QuizAiService.Request(10, 8, source, 2, excluded)).questions();

        assertThat(questions).extracting(QuizAuthorService.DraftItem::prompt).containsExactly("Câu hợp lệ 1", "Câu hợp lệ 2");
        assertThat(questions).allMatch(question -> question.aiGenerated() && question.bankId() == null);
        assertThat(questions.get(0).correct()).isEqualTo(1);
    }

    @Test
    void returnsOnlyValidQuestionsWhenTheSourceIsInsufficient() {
        String source = "Một ý.";
        when(ai.isAvailable()).thenReturn(true);
        when(ai.generateQuizQuestions("Toán", 8, source, 3, List.of())).thenReturn(List.of(item("Câu duy nhất", "A", 4)));
        assertThat(service.generate("teacher", new QuizAiService.Request(10, 8, source, 3, List.of())).questions()).hasSize(1);
    }

    @Test
    void validatesFormatsAndReadsTextWithoutCallingTheModel() {
        assertThatThrownBy(() -> service.read("teacher", 10, 8, file("lesson.pptx", "Sample")))
                .hasMessageContaining("PDF có chữ");
        verifyNoInteractions(ai);
        when(ai.isAvailable()).thenReturn(true);
        assertThat(service.read("teacher", 10, 8, file("lesson.txt", "Số nguyên tố.")).text()).isEqualTo("Số nguyên tố.");
        assertThatThrownBy(() -> service.read("teacher", 10, 8, file("lesson.txt", "---")))
                .hasMessageContaining("Không đọc được chữ");
    }

    @Test
    void olderQuizItemsStillLoadWithoutASourceFlag() {
        var items = QuizData.items("""
                [{"bankId":null,"prompt":"Câu cũ","choices":["A","B","C","D"],"correct":0,"image":null}]
                """);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).aiGenerated()).isFalse();
    }

    private static GeneratedQuestion item(String prompt, String optionA, int answer) {
        return new GeneratedQuestion(prompt, optionA, "B", "C", "D", answer, 1);
    }

    private static MockMultipartFile file(String name, String text) {
        return new MockMultipartFile("file", name, "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }
}
