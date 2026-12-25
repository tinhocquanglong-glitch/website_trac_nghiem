package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

class GeminiQuestionGeneratorTest {

    @Test
    void isUnavailableWhenApiKeyIsMissing() {
        GeminiQuestionGenerator generator = generator(new RestTemplate(), "", "gemini-test");

        assertThat(generator.isAvailable()).isFalse();
    }

    @Test
    void parsesJsonQuestionsFromGeminiResponse() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {"text": "```json\\n[{\\\"title\\\":\\\"Câu hỏi mẫu\\\",\\\"optionA\\\":\\\"A\\\",\\\"optionB\\\":\\\"B\\\",\\\"optionC\\\":\\\"C\\\",\\\"optionD\\\":\\\"D\\\",\\\"answer\\\":2,\\\"level\\\":1}]\\n```"}
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<GeneratedQuestion> questions = generator(restTemplate, "test-key", "gemini-test")
                .generate(request());

        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).title()).isEqualTo("Câu hỏi mẫu");
        assertThat(questions.get(0).answer()).isEqualTo(2);
        assertThat(questions.get(0).level()).isEqualTo(1);
        server.verify();
    }

    @Test
    void retainsLatexAndGeometryWhenTheModelOmitsJsonEscaping() throws Exception {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        String model = """
                [{"title":"Tính $\\sqrt{4}$ và $\\frac{1}{2}$. Dòng 1\\nDòng 2.",
                  "optionA":"$\\\\sqrt{4}$","optionB":"B","optionC":"C","optionD":"D","answer":1,
                  "geometry":{"kind":"PLANE","points":[{"name":"A","x":0,"y":0}]}}]
                """;
        String response = new ObjectMapper().writeValueAsString(Map.of("candidates", List.of(
                Map.of("content", Map.of("parts", List.of(Map.of("text", model)))))));
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        var questions = generator(restTemplate, "test-key", "gemini-test")
                .generateFromUploadedLessonPlan("Toán", 8, "Tam giác", 1, 1, 0, 0,
                        new QuestionDiagramRequest(QuestionDiagramRequest.Mode.PLANE, 1));

        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).title()).contains("$\\sqrt{4}$", "$\\frac{1}{2}$", "Dòng 1\nDòng 2.");
        assertThat(questions.get(0).optionA()).isEqualTo("$\\sqrt{4}$");
        assertThat(questions.get(0).geometry().path("kind").asText()).isEqualTo("PLANE");
        server.verify();
    }

    @Test
    void parsesQuestionWithQuestionKeyAndLetterAnswer() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {"text": "[{\\\"question\\\":\\\"Khái niệm lực là gì?\\\",\\\"optionA\\\":\\\"Là đại lượng vecto\\\",\\\"optionB\\\":\\\"Là vô hướng\\\",\\\"optionC\\\":\\\"C\\\",\\\"optionD\\\":\\\"D\\\",\\\"answer\\\":\\\"A\\\",\\\"level\\\":\\\"vận dụng\\\"}]"}
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<GeneratedQuestion> questions = generator(restTemplate, "test-key", "gemini-test")
                .generate(request());

        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).title()).isEqualTo("Khái niệm lực là gì?");
        assertThat(questions.get(0).optionA()).isEqualTo("Là đại lượng vecto");
        assertThat(questions.get(0).answer()).isEqualTo(1);
        assertThat(questions.get(0).level()).isEqualTo(3);
        server.verify();
    }

    @Test
    void parsesQuestionsWrappedInObject() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {"text": "{\\\"questions\\\": [{\\\"title\\\":\\\"Câu 1\\\",\\\"optionA\\\":\\\"A\\\",\\\"optionB\\\":\\\"B\\\",\\\"optionC\\\":\\\"C\\\",\\\"optionD\\\":\\\"D\\\",\\\"answer\\\":4,\\\"level\\\":2}]}"}
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<GeneratedQuestion> questions = generator(restTemplate, "test-key", "gemini-test")
                .generate(request());

        assertThat(questions).hasSize(1);
        assertThat(questions.get(0).title()).isEqualTo("Câu 1");
        assertThat(questions.get(0).answer()).isEqualTo(4);
        assertThat(questions.get(0).level()).isEqualTo(2);
        server.verify();
    }

    @Test
    void rejectsNonJsonModelOutput() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[{"text":"not json"}]}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> generator(restTemplate, "test-key", "gemini-test").generate(request()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("định dạng");
    }

    @Test
    void postProcessScientificFormatsChemicalAndMathExpressions() {
        String input = "Cho phản ứng giữa H2SO4 và Ba(OH)2 tạo kết tủa BaSO4 và H2O. Tính x^2 khi x_1 = 3.";
        String output = GeminiQuestionGenerator.postProcessScientific(input);

        assertThat(output).contains("$H_2SO_4$");
        assertThat(output).contains("$Ba(OH)_2$");
        assertThat(output).contains("$BaSO_4$");
        assertThat(output).contains("$H_2O$");
        assertThat(output).contains("$x^{2}$");
        assertThat(output).contains("$x_{1}$");
    }

    @Test
    void postProcessScientificDoesNotDoubleWrapFormulasAlreadyWrapped() {
        String input = "Biểu thức $H_2SO_4 + 2NaOH \\rightarrow Na_2SO_4 + 2H_2O$ đã có dấu đô la.";
        String output = GeminiQuestionGenerator.postProcessScientific(input);

        assertThat(output).isEqualTo(input);
    }

    @Test
    void parsesEssayQuestionsWithRubricsChecklist() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {"text": "[{\\\"title\\\":\\\"Viết phương trình phản ứng giữa H2SO4 và NaOH\\\",\\\"level\\\":2,\\\"maxScore\\\":1.5,\\\"sampleAnswer\\\":\\\"H2SO4 + 2NaOH -> Na2SO4 + 2H2O\\\",\\\"rubrics\\\":[{\\\"step\\\":1,\\\"description\\\":\\\"Viết đúng công thức các chất tham gia\\\",\\\"points\\\":0.5},{\\\"step\\\":2,\\\"description\\\":\\\"Cân bằng đúng hệ số phản ứng\\\",\\\"points\\\":1.0}]}]"}
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<GeneratedEssayQuestion> questions = generator(restTemplate, "test-key", "gemini-test")
                .generateEssayQuestions("Hóa học", 9, "Axit và Bazo", "Nội dung bài học", 1, 0, 1, 0);

        assertThat(questions).hasSize(1);
        GeneratedEssayQuestion q = questions.get(0);
        assertThat(q.level()).isEqualTo(2);
        assertThat(q.maxScore()).isEqualTo(1.5);
        assertThat(q.title()).contains("$H_2SO_4$");
        assertThat(q.rubrics()).hasSize(2);
        assertThat(q.rubrics().get(0).getStep()).isEqualTo(1);
        assertThat(q.rubrics().get(0).getPoints()).isEqualTo(0.5);
        assertThat(q.rubrics().get(1).getPoints()).isEqualTo(1.0);
        server.verify();
    }

    private static GeminiQuestionGenerator generator(RestTemplate restTemplate, String apiKey, String model) {
        return new GeminiQuestionGenerator(
                new ObjectMapper(), restTemplate, apiKey, model,
                "https://generativelanguage.googleapis.com/v1beta");
    }

    private static QuestionGenerationRequest request() {
        return new QuestionGenerationRequest(
                "Toán", 6, "Bài mẫu", "Hiểu khái niệm", "Nội dung bài học", 1, 1, 0, 0);
    }
}
