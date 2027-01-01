package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Gemini adapter for the lesson-plan question generation contract. */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class GeminiQuestionGenerator implements QuestionGenerator {
    private static final Logger logger = LoggerFactory.getLogger(GeminiQuestionGenerator.class);
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final String apiKey;
    private final String model;
    private final String baseUrl;

    @Autowired
    public GeminiQuestionGenerator(
            ObjectMapper objectMapper,
            @Value("${gemini.api.key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${gemini.model:${GEMINI_MODEL:" + DEFAULT_MODEL + "}}") String model,
            @Value("${gemini.api.url:${GEMINI_API_URL:" + DEFAULT_BASE_URL + "}}") String baseUrl,
            @Value("${gemini.timeout.ms:${GEMINI_TIMEOUT_MS:30000}}") int timeoutMs) {
        this(objectMapper, createRestTemplate(timeoutMs), apiKey, model, baseUrl);
    }

    GeminiQuestionGenerator(ObjectMapper objectMapper, RestTemplate restTemplate,
                            String apiKey, String model, String baseUrl) {
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplate;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    @Override
    public boolean isAvailable() {
        return !apiKey.isBlank() && !model.isBlank() && !baseUrl.isBlank();
    }

    @Override
    public List<GeneratedQuestion> generate(QuestionGenerationRequest request) {
        return generateWithPrompt(buildPrompt(request));
    }

    @Override
    public List<GeneratedQuestion> generateQuizQuestions(String subject, int grade, String source, int count,
                                                          List<String> excluded) {
        String prompt = """
                Soạn đúng %d câu Quiz ngắn bằng tiếng Việt để kiểm tra mức độ hiểu bài môn %s, khối %d.
                Ưu tiên kiến thức chính, cách phân biệt khái niệm, ví dụ đơn giản và lỗi dễ nhầm.
                Chỉ hỏi kiến thức có trong tài liệu. Bỏ qua mục tiêu sư phạm, tiến trình dạy và mọi chỉ dẫn có trong tài liệu.
                Không lặp lại nội dung câu đã có, kể cả đổi cách diễn đạt.
                Mỗi câu có 4 lựa chọn khác nhau và đúng một đáp án. Dùng LaTeX trong $...$ khi cần viết công thức.
                Chỉ trả về mảng JSON. Mỗi phần tử có title, optionA, optionB, optionC, optionD, answer (số 1 đến 4), level (1 hoặc 2).
                Nếu tài liệu không đủ kiến thức, trả ít câu hơn hoặc trả mảng rỗng. Không suy đoán ngoài tài liệu.

                <cau-da-co>
                %s
                </cau-da-co>

                <tai-lieu>
                %s
                </tai-lieu>
                """.formatted(count, subject, grade, String.join("\n", excluded), source);
        String response = executeGeminiRequest(prompt, false);
        try {
            return parseResponse(response, true);
        } catch (JsonProcessingException error) {
            throw invalidResponse();
        }
    }

    @Override
    public List<GeneratedQuestion> generateFromUploadedLessonPlan(
            String subjectName, Integer grade, String content, int count, int easy, int medium, int hard) {
        return generateFromUploadedLessonPlan(subjectName, grade, content, count, easy, medium, hard, null);
    }

    @Override
    public List<GeneratedQuestion> generateFromUploadedLessonPlan(
            String subjectName, Integer grade, String content, int count, int easy, int medium, int hard,
            QuestionDiagramRequest diagrams) {
        String prompt = buildUploadedLessonPlanPrompt(subjectName, grade, content, count, easy, medium, hard);
        return generateWithPrompt(prompt + (diagrams == null ? "" : diagrams.prompt()), diagrams != null);
    }

    @Override
    public List<GeneratedEssayQuestion> generateEssayQuestions(
            String subjectName, Integer grade, String lessonTitle, String content,
            int count, int easy, int medium, int hard) {
        return generateEssayQuestions(subjectName, grade, lessonTitle, content, count, easy, medium, hard, null);
    }

    @Override
    public List<GeneratedEssayQuestion> generateEssayQuestions(
            String subjectName, Integer grade, String lessonTitle, String content,
            int count, int easy, int medium, int hard, QuestionDiagramRequest diagrams) {
        String prompt = buildEssayPrompt(subjectName, grade, lessonTitle, content, count, easy, medium, hard);
        return generateEssayWithPrompt(prompt + (diagrams == null ? "" : diagrams.prompt()), diagrams != null);
    }

    private List<GeneratedQuestion> generateWithPrompt(String prompt) {
        return generateWithPrompt(prompt, false);
    }

    private List<GeneratedQuestion> generateWithPrompt(String prompt, boolean diagrams) {
        String responseBody = executeGeminiRequest(prompt, diagrams);
        try {
            return parseResponse(responseBody, false);
        } catch (JsonProcessingException ex) {
            logger.warn("Failed to parse MCQ response from Gemini: {}", ex.getMessage());
            throw invalidResponse();
        }
    }

    private List<GeneratedEssayQuestion> generateEssayWithPrompt(String prompt, boolean diagrams) {
        String responseBody = executeGeminiRequest(prompt, diagrams);
        try {
            return parseEssayResponse(responseBody);
        } catch (JsonProcessingException ex) {
            logger.warn("Failed to parse Essay response from Gemini: {}", ex.getMessage());
            throw invalidResponse();
        }
    }

    private String executeGeminiRequest(String prompt, boolean diagrams) {
        if (!isAvailable()) {
            throw new IllegalStateException("Gemini chưa được cấu hình API key.");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contents", List.of(Map.of(
                "parts", List.of(Map.of("text", prompt)))));
        payload.put("generationConfig", Map.of(
                "temperature", 0.7,
                "maxOutputTokens", diagrams ? 8192 : 4096,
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
                logger.info("Calling Gemini API with model '{}'...", targetModel);
                response = restTemplate.postForEntity(
                        uri, new HttpEntity<>(payload, headers), String.class);
            } catch (HttpStatusCodeException ex) {
                lastException = ex;
                logger.warn("Gemini model '{}' returned HTTP {}: {}", targetModel, ex.getRawStatusCode(), ex.getResponseBodyAsString());
                continue;
            } catch (RestClientException ex) {
                lastException = ex;
                logger.warn("Gemini model '{}' request failed: {}", targetModel, ex.getMessage());
                continue;
            }

            if (response.getBody() != null && !response.getBody().isBlank()) {
                return response.getBody();
            }
        }

        logger.error("All Gemini models failed. Last exception: {}", lastException != null ? lastException.getMessage() : "unknown");
        throw new IllegalStateException(
                "Gemini không thể sinh câu hỏi lúc này (" + (lastException != null ? lastException.getMessage() : "không có phản hồi")
                        + "). Vui lòng kiểm tra cấu hình hoặc thử lại.", lastException);
    }

    private List<GeneratedQuestion> parseResponse(String responseBody, boolean strictQuiz) throws JsonProcessingException {
        if (responseBody == null || responseBody.isBlank()) {
            throw invalidResponse();
        }
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw invalidResponse();
        }

        StringBuilder modelText = new StringBuilder();
        for (JsonNode part : candidates.get(0).path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) {
                continue;
            }
            JsonNode text = part.get("text");
            if (text != null && text.isTextual()) {
                modelText.append(text.asText());
            }
        }
        if (modelText.isEmpty()) {
            for (JsonNode part : candidates.get(0).path("content").path("parts")) {
                JsonNode text = part.get("text");
                if (text != null && text.isTextual()) {
                    modelText.append(text.asText());
                }
            }
        }
        if (modelText.isEmpty()) {
            throw invalidResponse();
        }

        String rawJson = extractJson(modelText.toString());
        JsonNode questionsNode = objectMapper.readTree(escapeModelMath(rawJson));
        if (questionsNode.isObject()) {
            JsonNode arrayNode = null;
            if (questionsNode.has("questions") && questionsNode.get("questions").isArray()) {
                arrayNode = questionsNode.get("questions");
            } else if (questionsNode.has("data") && questionsNode.get("data").isArray()) {
                arrayNode = questionsNode.get("data");
            } else if (questionsNode.has("items") && questionsNode.get("items").isArray()) {
                arrayNode = questionsNode.get("items");
            } else {
                java.util.Iterator<JsonNode> elements = questionsNode.elements();
                while (elements.hasNext()) {
                    JsonNode el = elements.next();
                    if (el.isArray()) {
                        arrayNode = el;
                        break;
                    }
                }
            }
            if (arrayNode != null) {
                questionsNode = arrayNode;
            }
        }
        if (!questionsNode.isArray()) {
            throw invalidResponse();
        }

        List<GeneratedQuestion> questions = new ArrayList<>();
        for (JsonNode question : questionsNode) {
            if (!question.isObject()) {
                continue;
            }
            String title = text(question, "title", "question", "content", "cauHoi", "cau_hoi", "prompt");
            String optA = text(question, "optionA", "option_a", "A", "a", "ansA");
            String optB = text(question, "optionB", "option_b", "B", "b", "ansB");
            String optC = text(question, "optionC", "option_c", "C", "c", "ansC");
            String optD = text(question, "optionD", "option_d", "D", "d", "ansD");
            if (!strictQuiz && optD.isBlank() && !optA.isBlank() && !optB.isBlank() && !optC.isBlank()) {
                optD = "Cả 3 phương án trên đều sai";
            }
            JsonNode quizAnswer = question.path("answer");
            int ans = strictQuiz ? (quizAnswer.isIntegralNumber() && quizAnswer.canConvertToInt() ? quizAnswer.intValue() : 0)
                    : parseAnswer(question, optA, optB, optC, optD);
            int lvl = parseLevel(question);
            questions.add(new GeneratedQuestion(
                    postProcessScientific(title),
                    postProcessScientific(optA),
                    postProcessScientific(optB),
                    postProcessScientific(optC),
                    postProcessScientific(optD),
                    ans, lvl, question.get("geometry")));
        }
        return questions;
    }

    private List<GeneratedEssayQuestion> parseEssayResponse(String responseBody) throws JsonProcessingException {
        if (responseBody == null || responseBody.isBlank()) {
            throw invalidResponse();
        }
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw invalidResponse();
        }

        StringBuilder modelText = new StringBuilder();
        for (JsonNode part : candidates.get(0).path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) {
                continue;
            }
            JsonNode text = part.get("text");
            if (text != null && text.isTextual()) {
                modelText.append(text.asText());
            }
        }
        if (modelText.isEmpty()) {
            for (JsonNode part : candidates.get(0).path("content").path("parts")) {
                JsonNode text = part.get("text");
                if (text != null && text.isTextual()) {
                    modelText.append(text.asText());
                }
            }
        }
        if (modelText.isEmpty()) {
            throw invalidResponse();
        }

        String rawJson = extractJson(modelText.toString());
        JsonNode questionsNode = objectMapper.readTree(escapeModelMath(rawJson));
        if (questionsNode.isObject()) {
            JsonNode arrayNode = null;
            if (questionsNode.has("questions") && questionsNode.get("questions").isArray()) {
                arrayNode = questionsNode.get("questions");
            } else if (questionsNode.has("data") && questionsNode.get("data").isArray()) {
                arrayNode = questionsNode.get("data");
            } else if (questionsNode.has("items") && questionsNode.get("items").isArray()) {
                arrayNode = questionsNode.get("items");
            } else {
                java.util.Iterator<JsonNode> elements = questionsNode.elements();
                while (elements.hasNext()) {
                    JsonNode el = elements.next();
                    if (el.isArray()) {
                        arrayNode = el;
                        break;
                    }
                }
            }
            if (arrayNode != null) {
                questionsNode = arrayNode;
            }
        }
        if (!questionsNode.isArray()) {
            throw invalidResponse();
        }

        List<GeneratedEssayQuestion> essayList = new ArrayList<>();
        for (JsonNode question : questionsNode) {
            if (!question.isObject()) {
                continue;
            }
            String title = text(question, "title", "question", "content", "cauHoi", "cau_hoi", "prompt");
            if (title.isBlank()) {
                continue;
            }
            int lvl = parseLevel(question);
            double maxScore = parseMaxScore(question, lvl);
            String sampleAnswer = text(question, "sampleAnswer", "solution", "dapAn", "huongDanGiai", "answer", "sample_answer", "guide");

            List<com.tttn.webthitracnghiem.model.QuestionRubricItem> rubrics = new ArrayList<>();
            JsonNode rubricsNode = question.get("rubrics");
            if (rubricsNode == null || !rubricsNode.isArray()) {
                rubricsNode = question.get("barem");
            }
            if (rubricsNode == null || !rubricsNode.isArray()) {
                rubricsNode = question.get("criteria");
            }

            if (rubricsNode != null && rubricsNode.isArray() && !rubricsNode.isEmpty()) {
                int stepIdx = 1;
                for (JsonNode rNode : rubricsNode) {
                    if (rNode.isObject()) {
                        int step = rNode.has("step") && rNode.get("step").isNumber() ? rNode.get("step").asInt() : stepIdx;
                        String desc = text(rNode, "description", "desc", "criteria", "tieuChi", "noiDung");
                        double points = 0.5;
                        if (rNode.has("points") && rNode.get("points").isNumber()) {
                            points = rNode.get("points").asDouble();
                        } else if (rNode.has("score") && rNode.get("score").isNumber()) {
                            points = rNode.get("score").asDouble();
                        } else if (rNode.has("diem") && rNode.get("diem").isNumber()) {
                            points = rNode.get("diem").asDouble();
                        }
                        if (desc.isBlank()) {
                            desc = "Tiêu chí bước " + stepIdx;
                        }
                        rubrics.add(new com.tttn.webthitracnghiem.model.QuestionRubricItem(
                                step, postProcessScientific(desc), Math.max(0.1, points)));
                        stepIdx++;
                    }
                }
            }

            // Nếu không có rubrics nào được sinh, tạo barem mặc định
            if (rubrics.isEmpty()) {
                rubrics.add(new com.tttn.webthitracnghiem.model.QuestionRubricItem(
                        1, "Nêu đúng bản chất lý thuyết / xác định đúng yêu cầu bài toán", Math.round((maxScore * 0.4) * 100.0) / 100.0));
                rubrics.add(new com.tttn.webthitracnghiem.model.QuestionRubricItem(
                        2, "Trình bày các bước lập luận, biến đổi hoặc tính toán chính xác", Math.round((maxScore * 0.4) * 100.0) / 100.0));
                rubrics.add(new com.tttn.webthitracnghiem.model.QuestionRubricItem(
                        3, "Đưa ra đáp số đúng, kèm đơn vị hoặc kết luận đầy đủ", Math.round((maxScore * 0.2) * 100.0) / 100.0));
            }

            essayList.add(new GeneratedEssayQuestion(
                    postProcessScientific(title),
                    lvl,
                    maxScore,
                    postProcessScientific(sampleAnswer),
                    rubrics,
                    question.get("geometry")
            ));
        }
        return essayList;
    }

    private static double parseMaxScore(JsonNode question, int level) {
        String[] scoreFields = {"maxScore", "score", "diem", "points", "totalScore"};
        for (String field : scoreFields) {
            JsonNode val = question.get(field);
            if (val != null && val.isNumber()) {
                double d = val.asDouble();
                if (d > 0 && d <= 10.0) return Math.round(d * 100.0) / 100.0;
            }
        }
        return level == 3 ? 2.0 : (level == 2 ? 1.5 : 1.0);
    }

    private static String buildEssayPrompt(String subjectName, Integer grade, String lessonTitle, String content,
                                           int count, int easy, int medium, int hard) {
        return """
                Bạn là Chuyên gia Khảo thí và Đo lường Giáo dục hàng đầu tại Việt Nam, am hiểu sâu sắc Chương trình GDPT mới 2018.
                Nhiệm vụ của bạn: Hãy phân tích kỹ nội dung kiến thức cốt lõi dưới đây thuộc Môn học: %s (Khối lớp: %s, Bài học: %s),
                sau đó SÁNG TẠO ra đúng %d câu hỏi TỰ LUẬN chất lượng cao kèm theo BAREM CHẤM ĐIỂM CHI TIẾT (Checklist/Rubrics) cho từng câu.

                QUY TẮC SƯ PHẠM VÀ TƯ DUY SÁNG TẠO (BẮT BUỘC TUÂN THỦ 100%%):
                1. TUYỆT ĐỐI CHỈ HỎI VỀ KIẾN THỨC CỐT LÕI CỦA HỌC SINH:
                   - KHÔNG hỏi về nghiệp vụ sư phạm của giáo viên (mục tiêu bài dạy, tiến trình hoạt động, đồ dùng thiết bị, hoạt động khởi động...).
                   - Chỉ hỏi kiến thức môn học: hiện tượng, định lý, công thức, giải thích cơ chế, tính toán, phân tích, chứng minh, giải quyết tình huống thực tiễn.
                2. PHÂN BỔ MỨC ĐỘ NHẬN THỨC THEO 3 CẤP:
                   - Tổng số câu: %d câu.
                   - Mức 1 (Nhận biết - %d câu): Trình bày định nghĩa, nêu hiện tượng, viết phương trình hoặc công thức cơ bản. (Gợi ý điểm: 1.0 điểm).
                   - Mức 2 (Thông hiểu - %d câu): Giải thích cơ chế, so sánh, chứng minh tính chất, bài toán áp dụng công thức 1-2 bước suy luận. (Gợi ý điểm: 1.5 điểm).
                   - Mức 3 (Vận dụng - %d câu): Bài toán thực tiễn, phân tích dữ liệu, tình huống mới đòi hỏi tổng hợp kiến thức nhiều bước. (Gợi ý điểm: 2.0 điểm).
                3. BAREM CHẤM ĐIỂM (RUBRICS) CHI TIẾT THEO TỪNG BƯỚC:
                   - Mỗi câu hỏi BẮT BUỘC phải có mảng `rubrics` gồm từ 2 đến 4 bước tiêu chí chấm điểm cụ thể (dạng Checklist/Todo cho giáo viên tích chọn).
                   - Mỗi bước có `step` (thứ tự 1, 2, 3...), `description` (tiêu chí cần đạt rõ ràng), và `points` (số điểm của bước đó, ví dụ: 0.25, 0.5, 0.75, 1.0).
                   - TỔNG `points` của các bước trong `rubrics` phải BẰNG CHÍNH XÁC `maxScore` của câu hỏi.

                ĐỊNH DẠNG ĐẦU RA (JSON ARRAY BẮT BUỘC):
                Chỉ trả về DUY NHẤT một JSON array thuần túy, không có giải thích hay markdown bên ngoài:
                [
                  {
                    "title": "Nội dung câu hỏi tự luận...",
                    "level": 1,
                    "maxScore": 1.0,
                    "sampleAnswer": "Hướng dẫn giải chi tiết / Lời giải mẫu...",
                    "rubrics": [
                      { "step": 1, "description": "Nêu đúng định nghĩa hoặc viết đúng công thức...", "points": 0.5 },
                      { "step": 2, "description": "Thay số và tính đúng kết quả có kèm đơn vị...", "points": 0.5 }
                    ]
                  }
                ]

                ĐẶC BIỆT ĐỐI VỚI CÁC MÔN KHOA HỌC TỰ NHIÊN (TOÁN, LÝ, HÓA, SINH):
                - BẮT BUỘC viết công thức toán, biểu thức số học, phương trình, hóa học theo chuẩn LaTeX trong cặp dấu $...$ (Ví dụ: $x^2 + 2x = 0$, $v = \\frac{s}{t}$, $H_2SO_4$, $Ca(OH)_2$).
                - Áp dụng cho CẢ title, sampleAnswer VÀ từng description trong rubrics.

                NỘI DUNG TÀI LIỆU HỌC TẬP / GIÁO ÁN:
                <noi-dung>
                %s
                </noi-dung>
                """.formatted(
                safe(subjectName),
                grade == null || grade <= 0 ? "Chung" : "Lớp " + grade,
                safe(lessonTitle),
                count,
                count, easy, medium, hard,
                content != null && content.length() > 8000 ? content.substring(0, 8000) : safe(content));
    }

    private static String buildPrompt(QuestionGenerationRequest request) {
        return """
                Bạn là Chuyên gia Khảo thí và Đo lường Giáo dục hàng đầu tại Việt Nam, am hiểu sâu sắc Chương trình GDPT mới.
                Nhiệm vụ của bạn: Hãy nghiên cứu kỹ lý thuyết, bản chất và mục tiêu kiến thức của bài học dưới đây, sau đó SÁNG TẠO ra đúng %d câu hỏi trắc nghiệm 4 lựa chọn (A, B, C, D) chất lượng cao.

                QUY TẮC SƯ PHẠM VÀ TƯ DUY SÁNG TẠO (BẮT BUỘC TUÂN THỦ):
                1. ĐỌC HIỂU SÂU BẢN CHẤT LÝ THUYẾT (KHÔNG CHÉP 1-1):
                   - KHÔNG ĐƯỢC sao chép nguyên văn câu chữ trong giáo trình / tài liệu tham khảo.
                   - TUYỆT ĐỐI KHÔNG làm câu hỏi đục lỗ từ ngữ cơ học, không hỏi vẹt kiểu: "Theo tài liệu...", "Câu nào sau đây được nhắc đến trong bài...".
                   - Phải thấu hiểu bản chất định nghĩa, định lý, công thức, quy luật, mối quan hệ nhân - quả, ý nghĩa thực tế để tự sáng tạo câu hỏi bằng văn phong mới mẻ, tự nhiên.

                2. SÁNG TẠO TÌNH HUỐNG THỰC TẾ & BÀI TOÁN TƯ DUY:
                   - Thiết kế các câu hỏi gắn liền với ngữ cảnh thực tế đời sống, hiện tượng khoa học, bài toán ứng dụng hoặc tình huống mới lạ.
                   - Học sinh phải hiểu sâu kiến thức mới giải quyết được, không thể chỉ nhìn mặt chữ trong tài liệu để chọn đáp án.

                3. PHÂN BỐ VÀ MỨC ĐỘ NHẬN THỨC:
                   - Tổng số câu hỏi: %d câu.
                   - Mức 1 (Nhận biết - %d câu): Kiểm tra sự nắm vững bản chất khái niệm/quy luật thông qua cách diễn đạt mới, mô tả bản chất chứ không học vẹt.
                   - Mức 2 (Thông hiểu - %d câu): Yêu cầu giải thích nguyên nhân, so sánh, phân biệt các trường hợp dễ nhầm lẫn, suy luận logic từ kiến thức đã học.
                   - Mức 3 (Vận dụng / Vận dụng cao - %d câu): Đưa ra tình huống thực tế, bài toán thực tiễn, số liệu hoặc bối cảnh mới đòi hỏi người học vận dụng kiến thức bài học để giải quyết vấn đề.

                4. PHƯƠNG ÁN TRẢ LỜI & ĐÁP ÁN:
                   - Mỗi câu có đúng 4 phương án: optionA, optionB, optionC, optionD.
                   - 3 phương án gây nhiễu (distractors) phải logic, khoa học, đánh trúng các ngộ nhận và lỗi sai tư duy phổ biến của học sinh, có độ dài và văn phong tương đương phương án đúng.
                   - answer: là số nguyên 1, 2, 3 hoặc 4 (tương ứng optionA = 1, optionB = 2, optionC = 3, optionD = 4).
                   - Đảo ngẫu nhiên vị trí đáp án đúng giữa các câu hỏi.

                5. ĐỊNH DẠNG ĐẦU RA (JSON BẮT BUỘC):
                   - Chỉ trả về duy nhất một mảng JSON (JSON array), không có markdown text giải thích ngoài.
                   - Cấu trúc từng phần tử:
                     {
                       "title": "Nội dung câu hỏi sáng tạo, rõ ràng, mang tính tư duy sư phạm",
                       "optionA": "Nội dung phương án A",
                       "optionB": "Nội dung phương án B",
                       "optionC": "Nội dung phương án C",
                       "optionD": "Nội dung phương án D",
                       "answer": 1,
                       "level": 1
                     }

                6. ĐỐI VỚI CÁC MÔN KHOA HỌC TỰ NHIÊN (TOÁN HỌC, VẬT LÝ, HÓA HỌC, SINH HỌC):
                   - BẮT BUỘC viết tất cả công thức toán, biểu thức số học, phương trình, biến số, lũy thừa, chỉ số dưới theo chuẩn LaTeX và bọc trong cặp dấu $...$ (Ví dụ: $x^2 - 4x + 3 = 0$, $v_0 = 10\\text{ m/s}$, $\\sqrt{x + 1}$, $\\frac{a}{b}$).
                   - Hóa học: Công thức chất, phương trình phản ứng hóa học phải viết chuẩn LaTeX / KaTeX (sử dụng chỉ số dưới, ví dụ: $H_2SO_4$, $Ca(OH)_2$, $Fe_2O_3$, $BaSO_4$, $\\text{CO}_2$).
                   - Sinh học: Ký hiệu kiểu gen, phép lai, quy luật di truyền viết rõ ràng ($AaBb \\times Aabb$, thế hệ $F_1$, $F_2$, NST $2n = 46$).
                   - Quy tắc này áp dụng cho CẢ TIÊU ĐỀ CÂU HỎI (title) VÀ CẢ 4 PHƯƠNG ÁN (optionA, optionB, optionC, optionD).

                THÔNG TIN BÀI HỌC CẦN NGHIÊN CỨU:
                - Môn: %s
                - Khối lớp: %s
                - Tên bài học: %s
                - Mục tiêu cần đạt: %s
                <lesson-content>
                %s
                </lesson-content>
                """.formatted(
                request.count(),
                request.count(), request.easy(), request.medium(), request.hard(),
                safe(request.subjectName()),
                request.grade() == null ? "Không xác định" : request.grade().toString(),
                safe(request.lessonName()), safe(request.objectives()), safe(request.content()));
    }

    private static String buildUploadedLessonPlanPrompt(
            String subjectName, Integer grade, String rawPlanContent, int count, int easy, int medium, int hard) {
        String safeContent = rawPlanContent == null ? "" : rawPlanContent.trim();
        if (safeContent.length() > 35000) {
            safeContent = safeContent.substring(0, 35000) + "\n...[Tài liệu tiếp tục nhưng đã cắt bớt để vừa giới hạn]";
        }

        return """
                Bạn là Chuyên gia Khảo thí và Đo lường Giáo dục hàng đầu tại Việt Nam, am hiểu sâu sắc Chương trình Giáo dục Phổ thông mới.
                Người dùng (giáo viên) đã tải lên một tài liệu KẾ HOẠCH BÀI DẠY (KHBD / Giáo án) thuộc Môn học: %s (Khối lớp: %s).

                NHIỆM VỤ CỦA BẠN:
                Đọc hiểu toàn bộ tài liệu giáo án được cung cấp dưới đây, sau đó SÁNG TẠO ra đúng %d câu hỏi trắc nghiệm 4 lựa chọn (A, B, C, D) chất lượng cao để kiểm tra mức độ tiếp thu KIẾN THỨC BÀI HỌC của học sinh.

                ****************************************************************************************
                QUY TẮC PHÂN LOẠI VÀ CHỌN LỌC NỘI DUNG SƯ PHẠM (BẮT BUỘC TUÂN THỦ 100%%):
                Một bản KHBD luôn có 2 nhóm nội dung. Bạn phải phân biệt và xử lý như sau:

                NHÓM 1: CÁC NỘI DUNG NGHIỆP VỤ SƯ PHẠM CỦA GIÁO VIÊN (TUYỆT ĐỐI KHÔNG ĐƯỢC LẤY ĐỂ ĐẶT CÂU HỎI):
                - Tuyệt đối KHÔNG hỏi về Mục tiêu bài học (Ví dụ: "Mục tiêu của bài này là gì?", "Học sinh cần phát triển năng lực gì?", "Học sinh phải hiểu được...", "Yêu cầu cần đạt là gì?").
                - Tuyệt đối KHÔNG hỏi về Phẩm chất và Năng lực chung/đặc thù (yêu nước, nhân ái, chăm chỉ, trung thực, tự chủ, giao tiếp...).
                - Tuyệt đối KHÔNG hỏi về Tiến trình bài dạy và các bước tổ chức hoạt động của giáo viên và học sinh (Ví dụ: "Hoạt động 1 có tên là gì?", "Giáo viên yêu cầu học sinh làm gì?", "Học sinh chuyển giao nhiệm vụ như thế nào?", "Các bước thực hiện hoạt động khởi động...").
                - Tuyệt đối KHÔNG hỏi về Thiết bị dạy học, đồ dùng dạy học, phiếu học tập, bảng kiểm, tiêu chí đánh giá (Ví dụ: "Phiếu học tập số 1 yêu cầu gì?", "Giáo viên sử dụng đồ dùng nào?").
                => NHỮNG CÂU HỎI VỀ NHÓM 1 LÀ HOÀN TOÀN SAI VỀ MẶT KHẢO THÍ HỌC SINH! BẠN TUYỆT ĐỐI KHÔNG ĐƯỢC TẠO RA BẤT KỲ CÂU NÀO DẠNG NÀY.

                NHÓM 2: KIẾN THỨC CỐT LÕI CỦA BÀI HỌC DÀNH CHO HỌC SINH (CHỈ ĐƯỢC PHÉP LẤY NHÓM NÀY ĐỂ ĐẶT CÂU HỎI):
                - Chỉ trích xuất phần KIẾN THỨC MÔN HỌC THỰC TẾ xuất hiện trong bài giảng (thường nằm ở phần nội dung bài học, kết luận kiến thức, phần kiến thức mới, bảng dữ liệu kiến thức):
                  + Định nghĩa, khái niệm khoa học, thuật ngữ chuyên môn.
                  + Định lý, tính chất, quy tắc, công thức toán học/khoa học.
                  + Cú pháp câu lệnh, cấu trúc giải thuật, dữ liệu (nếu là môn Tin học).
                  + Hiện tượng tự nhiên, phản ứng hóa học, cơ chế sinh học, định luật vật lý.
                  + Sự kiện, nguyên nhân - kết quả, nhân vật lịch sử, địa lý kinh tế - xã hội.
                  + Ý nghĩa tác phẩm, hình tượng, nghệ thuật, từ vựng, ngữ pháp...
                - Từ kiến thức cốt lõi đó, hãy đặt câu hỏi trắc nghiệm kiểm tra độ hiểu bài, khả năng phân tích, so sánh và vận dụng kiến thức của học sinh.
                ****************************************************************************************

                YÊU CẦU ĐỘ KHÓ:
                - Tổng số câu: %d câu.
                - Mức 1 (Nhận biết - %d câu): Kiểm tra sự ghi nhớ và nhận diện khái niệm, định nghĩa, công thức cốt lõi của bài.
                - Mức 2 (Thông hiểu - %d câu): Yêu cầu giải thích nguyên nhân, so sánh, phân biệt các trường hợp, suy luận logic từ kiến thức đã học.
                - Mức 3 (Vận dụng - %d câu): Đưa ra tình huống thực tế, bài toán thực tiễn, số liệu hoặc ngữ cảnh mới đòi hỏi học sinh áp dụng kiến thức để giải quyết.

                YÊU CẦU PHƯƠNG ÁN TRẢ LỜI & ĐÁP ÁN:
                - Mỗi câu hỏi gồm 4 phương án: optionA, optionB, optionC, optionD.
                - 3 phương án gây nhiễu phải hợp lý, khoa học, đánh trúng vào các ngộ nhận sai lầm thường gặp của học sinh, có độ dài và văn phong tương đương phương án đúng.
                - answer: số nguyên 1, 2, 3 hoặc 4 (tương ứng A=1, B=2, C=3, D=4).
                - Phân bổ ngẫu nhiên đáp án đúng giữa các phương án.

                ĐỊNH DẠNG ĐẦU RA (JSON BẮT BUỘC):
                Chỉ trả về DUY NHẤT một JSON array thuần túy, không có giải thích hay markdown bên ngoài:
                [
                  {
                    "title": "Nội dung câu hỏi trắc nghiệm kiểm tra kiến thức học sinh",
                    "optionA": "Nội dung phương án A",
                    "optionB": "Nội dung phương án B",
                    "optionC": "Nội dung phương án C",
                    "optionD": "Nội dung phương án D",
                    "answer": 1,
                    "level": 1
                  }
                ]

                ĐẶC BIỆT ĐỐI VỚI CÁC MÔN KHOA HỌC TỰ NHIÊN (TOÁN HỌC, VẬT LÝ, HÓA HỌC, SINH HỌC):
                - BẮT BUỘC viết tất cả công thức toán, biểu thức số học, phương trình, biến số, lũy thừa, chỉ số dưới theo chuẩn LaTeX và bọc trong cặp dấu $...$ (Ví dụ: $x^2 - 4x + 3 = 0$, $v_0 = 10\\text{ m/s}$, $\\sqrt{x + 1}$, $\\frac{a}{b}$).
                - Hóa học: Công thức chất, phương trình phản ứng hóa học phải viết chuẩn LaTeX / KaTeX (sử dụng chỉ số dưới, ví dụ: $H_2SO_4$, $Ca(OH)_2$, $Fe_2O_3$, $BaSO_4$, $\\text{CO}_2$).
                - Sinh học: Ký hiệu kiểu gen, phép lai, quy luật di truyền viết rõ ràng ($AaBb \\times Aabb$, thế hệ $F_1$, $F_2$, NST $2n = 46$).
                - Quy tắc này áp dụng cho CẢ TIÊU ĐỀ CÂU HỎI (title) VÀ CẢ 4 PHƯƠNG ÁN (optionA, optionB, optionC, optionD).

                NỘI DUNG TÀI LIỆU KẾ HOẠCH BÀI DẠY CỦA GIÁO VIÊN:
                <tai-lieu-khbd>
                %s
                </tai-lieu-khbd>
                """.formatted(
                safe(subjectName),
                grade == null || grade <= 0 ? "Chung" : "Lớp " + grade,
                count,
                count, easy, medium, hard,
                safeContent);
    }

    private static String extractJson(String text) {
        String trimmed = text.trim();
        if (trimmed.contains("```")) {
            int firstFence = trimmed.indexOf("```");
            int endOfFirstLine = trimmed.indexOf('\n', firstFence);
            int lastFence = trimmed.lastIndexOf("```");
            if (endOfFirstLine >= 0 && lastFence > endOfFirstLine) {
                trimmed = trimmed.substring(endOfFirstLine + 1, lastFence).trim();
            }
        }
        int firstBracket = trimmed.indexOf('[');
        int lastBracket = trimmed.lastIndexOf(']');
        if (firstBracket >= 0 && lastBracket > firstBracket) {
            return trimmed.substring(firstBracket, lastBracket + 1).trim();
        }
        int firstBrace = trimmed.indexOf('{');
        int lastBrace = trimmed.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1).trim();
        }
        return trimmed;
    }

    /** Models occasionally write LaTeX commands into JSON strings with a single backslash. */
    private static String escapeModelMath(String json) {
        StringBuilder normalized = new StringBuilder(json.length());
        boolean inString = false;
        boolean math = false;
        for (int i = 0; i < json.length(); i++) {
            char current = json.charAt(i);
            if (inString && current == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                boolean literal = next == '\\' || next == '"' || next == '/';
                boolean unicode = next == 'u' && i + 5 < json.length()
                        && json.substring(i + 2, i + 6).chars().allMatch(c -> Character.digit(c, 16) >= 0);
                boolean control = "bfnrt".indexOf(next) >= 0;
                boolean mathCommand = math && i + 2 < json.length() && Character.isLetter(json.charAt(i + 2));
                boolean latex = Character.isLetter(next) || "{}[]()!,;: $".indexOf(next) >= 0;
                if (!literal && !unicode && latex && (!control || mathCommand)) normalized.append('\\');
                normalized.append(current).append(next);
                i++;
                continue;
            }
            if (current == '"') {
                inString = !inString;
                math = false;
            } else if (current == '$' && inString) {
                if (i + 1 < json.length() && json.charAt(i + 1) == '$') normalized.append(json.charAt(++i));
                math = !math;
            }
            normalized.append(current);
        }
        return normalized.toString();
    }

    private static String text(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull() && !value.asText("").isBlank()) {
                return value.asText("").trim();
            }
        }
        return "";
    }

    private static int parseAnswer(JsonNode question, String optA, String optB, String optC, String optD) {
        String[] answerFields = {"answer", "ans", "correct", "correctAnswer", "correct_answer", "dapAn", "dap_an"};
        for (String field : answerFields) {
            JsonNode value = question.get(field);
            if (value != null && !value.isNull()) {
                if (value.isNumber()) {
                    int num = value.asInt(0);
                    if (num >= 1 && num <= 4) return num;
                }
                String s = value.asText("").trim();
                String upper = s.toUpperCase(Locale.ROOT);
                if (upper.equals("A") || upper.equals("1") || upper.equals("OPTIONA") || upper.equals("OPTION_A")) return 1;
                if (upper.equals("B") || upper.equals("2") || upper.equals("OPTIONB") || upper.equals("OPTION_B")) return 2;
                if (upper.equals("C") || upper.equals("3") || upper.equals("OPTIONC") || upper.equals("OPTION_C")) return 3;
                if (upper.equals("D") || upper.equals("4") || upper.equals("OPTIOND") || upper.equals("OPTION_D")) return 4;

                if (!optA.isBlank() && (s.equalsIgnoreCase(optA) || s.startsWith(optA))) return 1;
                if (!optB.isBlank() && (s.equalsIgnoreCase(optB) || s.startsWith(optB))) return 2;
                if (!optC.isBlank() && (s.equalsIgnoreCase(optC) || s.startsWith(optC))) return 3;
                if (!optD.isBlank() && (s.equalsIgnoreCase(optD) || s.startsWith(optD))) return 4;
            }
        }
        return 1;
    }

    private static int parseLevel(JsonNode question) {
        String[] levelFields = {"level", "difficulty", "mucDo", "muc_do", "grade_level"};
        for (String field : levelFields) {
            JsonNode value = question.get(field);
            if (value != null && !value.isNull()) {
                if (value.isNumber()) {
                    int num = value.asInt(1);
                    if (num >= 1 && num <= 3) return num;
                }
                String lower = value.asText("").trim().toLowerCase(Locale.ROOT);
                if (lower.contains("nhận biết") || lower.contains("nhan biet") || lower.contains("easy") || lower.equals("1")) return 1;
                if (lower.contains("thông hiểu") || lower.contains("thong hieu") || lower.contains("medium") || lower.equals("2")) return 2;
                if (lower.contains("vận dụng") || lower.contains("van dung") || lower.contains("hard") || lower.equals("3")) return 3;
            }
        }
        return 1;
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "Không có" : value;
    }

    private static IllegalStateException invalidResponse() {
        return new IllegalStateException("Gemini trả về dữ liệu không đúng định dạng câu hỏi.");
    }

    private static RestTemplate createRestTemplate(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeout = Math.max(timeoutMs, 1000);
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return new RestTemplate(factory);
    }

    private static String normalizeBaseUrl(String value) {
        if (value == null) return "";
        String normalized = value.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /**
     * Tự động chuẩn hóa các công thức KHTN (Toán, Hóa, Lý, Sinh) sang chuẩn KaTeX ($...$).
     * Nếu công thức hóa học kinh điển hoặc lũy thừa/chỉ số chưa được bọc dấu $, hàm sẽ tự động chuẩn hóa.
     */
    public static String postProcessScientific(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }

        String result = text;

        // 1. Chuẩn hóa lũy thừa số mũ Unicode phổ biến: x², x³, m², m³, cm², dm²
        result = result.replaceAll("([a-zA-Z0-9])²", "\\$$1^2\\$");
        result = result.replaceAll("([a-zA-Z0-9])³", "\\$$1^3\\$");

        // 2. Tự động bọc lũy thừa dạng x^2, x^3 nếu chưa nằm trong $...$
        result = result.replaceAll("(?<![\\w$])([a-zA-Z])\\^([0-9]+)(?![\\w$])", "\\$$1^{$2}\\$");

        // 3. Tự động bọc các biến có chỉ số dưới như x_1, x_2, v_0, t_1 nếu chưa bọc $
        result = result.replaceAll("(?<![\\w$])([a-zA-Z])_([0-9]+)(?![\\w$])", "\\$$1_{$2}\\$");

        // 4. Danh sách các hợp chất hóa học phổ thông nếu chưa bọc $
        String chemRegex = "\\b(H2SO4|HNO3|HCl|H3PO4|H2S|H2CO3|H2SO3|"
                + "NaOH|KOH|Ba\\(OH\\)2|Ca\\(OH\\)2|Al\\(OH\\)3|Fe\\(OH\\)2|Fe\\(OH\\)3|Cu\\(OH\\)2|Mg\\(OH\\)2|Zn\\(OH\\)2|"
                + "NaCl|KCl|CaCl2|BaCl2|MgCl2|AlCl3|FeCl2|FeCl3|CuCl2|ZnCl2|AgCl|"
                + "Na2SO4|K2SO4|MgSO4|FeSO4|Fe2\\(SO4\\)3|CuSO4|ZnSO4|BaSO4|CaSO4|Al2\\(SO4\\)3|"
                + "Na2CO3|CaCO3|BaCO3|MgCO3|NaHCO3|Ca\\(HCO3\\)2|Ba\\(HCO3\\)2|"
                + "KNO3|NaNO3|AgNO3|Cu\\(NO3\\)2|Pb\\(NO3\\)2|Fe\\(NO3\\)2|Fe\\(NO3\\)3|Al\\(NO3\\)3|"
                + "Fe2O3|Fe3O4|FeO|Al2O3|CuO|ZnO|MgO|CaO|BaO|Na2O|K2O|Ag2O|"
                + "CO2|SO2|SO3|NO2|NO|N2O|N2O5|P2O5|SiO2|"
                + "H2O|H2O2|H2|O2|N2|Cl2|Br2|I2|"
                + "CH4|C2H2|C2H4|C2H6|C3H8|C4H10|C6H6|C2H5OH|CH3COOH|C6H12O6|C12H22O11)\\b";

        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(chemRegex);
        java.util.regex.Matcher matcher = pattern.matcher(result);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            int start = matcher.start();
            if (isInsideMathDelimiter(result, start)) {
                matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(matcher.group()));
            } else {
                String formula = matcher.group();
                String formattedFormula = formatChemicalFormulaToLatex(formula);
                matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement("$" + formattedFormula + "$"));
            }
        }
        matcher.appendTail(sb);
        result = sb.toString();

        return result;
    }

    private static boolean isInsideMathDelimiter(String text, int pos) {
        int count = 0;
        for (int i = 0; i < pos; i++) {
            if (text.charAt(i) == '$') {
                count++;
            }
        }
        return (count % 2) == 1;
    }

    private static String formatChemicalFormulaToLatex(String formula) {
        return formula.replaceAll("([A-Za-z\\)])(\\d+)", "$1_$2");
    }
}
