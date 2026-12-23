package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StudentAiCommentServiceTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void resolveEvaluationCorrectlyDeterminesLevel() {
        StudentAiCommentService service = new StudentAiCommentService(
                objectMapper, new RestTemplate(), "", "gemini-3.5-flash-lite", "https://example.com");

        StudentCommentInputItem s1 = new StudentCommentInputItem();
        s1.setCurrentEvaluation("T");
        assertThat(service.resolveEvaluation(s1)).isEqualTo("Tốt");

        StudentCommentInputItem s2 = new StudentCommentInputItem();
        s2.setAverageScore(new BigDecimal("8.5"));
        assertThat(service.resolveEvaluation(s2)).isEqualTo("Tốt");

        StudentCommentInputItem s3 = new StudentCommentInputItem();
        s3.setAverageScore(new BigDecimal("7.0"));
        assertThat(service.resolveEvaluation(s3)).isEqualTo("Khá");

        StudentCommentInputItem s4 = new StudentCommentInputItem();
        s4.setAverageScore(new BigDecimal("5.5"));
        assertThat(service.resolveEvaluation(s4)).isEqualTo("Đạt");

        StudentCommentInputItem s5 = new StudentCommentInputItem();
        s5.setAverageScore(new BigDecimal("3.5"));
        assertThat(service.resolveEvaluation(s5)).isEqualTo("Chưa đạt");
    }

    @Test
    void generatesFallbackPedagogicalCommentsWhenGeminiKeyIsMissing() {
        StudentAiCommentService service = new StudentAiCommentService(
                objectMapper, new RestTemplate(), "", "gemini-3.5-flash-lite", "https://example.com");

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(1);
        req.setClassName("10A1");
        req.setSubjectName("Tin học");
        req.setCategory(StudentAiCommentCategory.SUBJECT);
        req.setFillMode("OVERWRITE_ALL");

        StudentCommentInputItem st1 = new StudentCommentInputItem(
                1, "Nguyễn Văn A", "Tốt", null, null, null, null, new BigDecimal("9.0"), null);
        StudentCommentInputItem st2 = new StudentCommentInputItem(
                2, "Trần Thị B", "Đạt", null, null, null, null, new BigDecimal("5.5"), null);
        req.setStudents(List.of(st1, st2));

        StudentCommentGenerateResponse resp = service.generateComments(req);

        assertThat(resp.isSuccess()).isTrue();
        assertThat(resp.getComments()).hasSize(2);
        for (StudentCommentOutputItem item : resp.getComments()) {
            assertThat(item.getComment()).startsWith("Em ");
        }
        assertThat(resp.getComments().get(0).getEvaluation()).isEqualTo("Tốt");
        assertThat(resp.getComments().get(1).getEvaluation()).isEqualTo("Đạt");
    }

    @Test
    void parsesGeminiResponseCorrectlyWhenAvailable() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        String geminiJson = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {
                            "text": "[{\\"studentId\\": 1, \\"fullName\\": \\"Nguyễn Văn A\\", \\"evaluation\\": \\"Tốt\\", \\"comment\\": \\"Em tiếp thu bài nhanh và thực hành tốt.\\"}]"
                          }
                        ]
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo(containsString("/models/gemini-test:generateContent")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andRespond(withSuccess(geminiJson, MediaType.APPLICATION_JSON));

        StudentAiCommentService service = new StudentAiCommentService(
                objectMapper, restTemplate, "test-key", "gemini-test", "https://api.gemini.test");

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(10);
        req.setClassName("12A1");
        req.setSubjectName("Toán học");
        req.setCategory(StudentAiCommentCategory.SUBJECT);
        req.setFillMode("OVERWRITE_ALL");

        StudentCommentInputItem st1 = new StudentCommentInputItem(
                1, "Nguyễn Văn A", "Tốt", null, null, null, null, new BigDecimal("9.0"), null);
        req.setStudents(List.of(st1));

        StudentCommentGenerateResponse resp = service.generateComments(req);

        assertThat(resp.isSuccess()).isTrue();
        assertThat(resp.getComments()).hasSize(1);
        assertThat(resp.getComments().get(0).getComment()).isEqualTo("Em tiếp thu bài nhanh và thực hành tốt.");
        server.verify();
    }
}
