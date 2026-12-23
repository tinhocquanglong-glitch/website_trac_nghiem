package com.tttn.webthitracnghiem.service.ai;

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
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch vụ AI hỗ trợ chuẩn hóa công thức Khoa học Tự nhiên (Toán - Lý - Hóa - Sinh)
 * cho Kế hoạch bài dạy (KHBD).
 */
@Service
public class LessonPlanAiFormulaService {
    private static final Logger logger = LoggerFactory.getLogger(LessonPlanAiFormulaService.class);
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;
    private final String apiKey;
    private final String model;
    private final String baseUrl;

    @Autowired
    public LessonPlanAiFormulaService(
            ObjectMapper objectMapper,
            @Value("${gemini.api.key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${gemini.model:${GEMINI_MODEL:" + DEFAULT_MODEL + "}}") String model,
            @Value("${gemini.api.url:${GEMINI_API_URL:" + DEFAULT_BASE_URL + "}}") String baseUrl,
            @Value("${gemini.timeout.ms:${GEMINI_TIMEOUT_MS:20000}}") int timeoutMs) {
        this.objectMapper = objectMapper;
        this.restTemplate = createRestTemplate(timeoutMs);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.baseUrl = baseUrl == null ? DEFAULT_BASE_URL : baseUrl.trim();
    }

    private static RestTemplate createRestTemplate(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.max(5000, timeoutMs));
        factory.setReadTimeout(Math.max(5000, timeoutMs));
        return new RestTemplate(factory);
    }

    public boolean isAvailable() {
        return !apiKey.isBlank();
    }

    /**
     * Chuẩn hóa công thức khoa học trong nội dung bài dạy bằng AI (hoặc bộ lọc rule-based dự phòng).
     */
    public String formatScientificContent(String rawContent, String subjectName) {
        if (rawContent == null || rawContent.trim().isEmpty()) {
            return rawContent;
        }

        if (isAvailable()) {
            try {
                String aiResult = callGeminiToFormat(rawContent, subjectName);
                if (aiResult != null && !aiResult.trim().isEmpty()) {
                    return aiResult.trim();
                }
            } catch (Exception e) {
                logger.warn("Gemini AI formula formatting failed, falling back to local formatter: {}", e.getMessage());
            }
        }

        return fallbackLocalFormat(rawContent);
    }

    private String callGeminiToFormat(String content, String subjectName) throws Exception {
        String prompt = buildPrompt(content, subjectName);
        URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .pathSegment("models", model + ":generateContent")
                .queryParam("key", apiKey)
                .build(true)
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))
                ),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "maxOutputTokens", 4096
                )
        );

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(uri, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (!textNode.isMissingNode()) {
                String result = textNode.asText().trim();
                // Bỏ code block markdown nếu AI vô tình bọc trong ```html hoặc ```
                if (result.startsWith("```html")) {
                    result = result.substring(7);
                } else if (result.startsWith("```")) {
                    result = result.substring(3);
                }
                if (result.endsWith("```")) {
                    result = result.substring(0, result.length() - 3);
                }
                return result.trim();
            }
        }
        return null;
    }

    private String buildPrompt(String content, String subjectName) {
        String subjectContext = (subjectName != null && !subjectName.isBlank()) ? " (môn " + subjectName + ")" : "";
        return """
                Bạn là chuyên gia sư phạm và trợ lý biên soạn Kế hoạch bài dạy (KHBD) môn Khoa học Tự nhiên%s.
                Nhiệm vụ của bạn là nhận diện và chuẩn hóa các ký tự, công thức Toán học, Vật lý, Hóa học, Sinh học được viết thô trong đoạn văn bản dưới đây thành định dạng chuẩn:
                
                QUY TẮC CHUẨN HÓA:
                1. Môn Toán & Vật lý:
                   - Bọc các biểu thức, phương trình, đại lượng toán/lý trong dấu $ ... $ (ví dụ: $x^2 - 4x + 3 = 0$, $\\vec{F} = m\\vec{a}$, $\\lambda = 500\\text{ nm}$, $\\frac{-b \\pm \\sqrt{\\Delta}}{2a}$, $\\Delta t$).
                   - Dùng ký hiệu chuẩn: $\\pm$, $\\approx$, $\\neq$, $\\le$, $\\ge$, $\\in$, $\\subset$, $\\cup$, $\\cap$, $\\Delta$, $\\perp$, $\\parallel$, $\\angle$.
                2. Môn Hóa học:
                   - Viết công thức phân tử dùng thẻ chỉ số dưới: H<sub>2</sub>SO<sub>4</sub>, CaCO<sub>3</sub>, Fe<sup>3+</sup>, SO<sub>4</sub><sup>2-</sup>.
                   - Mũi tên phản ứng: dùng &rarr; hoặc → (một chiều), &hArr; hoặc ⇌ (thuận nghịch), kết tủa &darr; hoặc ↓, bay hơi &uarr; hoặc ↑, nhiệt độ &rarr;<sup>t&deg;</sup>.
                3. Môn Sinh học:
                   - Ký hiệu giới tính & lai giống: đực ♂, cái ♀, phép lai ×, thế hệ P, F₁, F₂, kiểu gen AaBb, AB/ab.
                
                YÊU CẦU BẮT BUỘC:
                - GIỮ NGUYÊN 100% ngữ nghĩa, văn phong tiếng Việt và cấu trúc các đoạn văn của giáo viên.
                - KHÔNG thêm bất kỳ lời bình luận, lời giải thích hay lời chào nào (ví dụ: "Dưới đây là...", "Đây là kết quả...").
                - Chỉ trả về duy nhất nội dung văn bản sau khi đã chuẩn hóa công thức.
                
                NỘI DUNG CẦN CHUẨN HÓA:
                %s
                """.formatted(subjectContext, content);
    }

    /**
     * Bộ chuẩn hóa quy tắc cục bộ (chạy offline / fallback khi mất kết nối).
     */
    public String fallbackLocalFormat(String text) {
        if (text == null) return null;
        String res = text;

        // Số mũ đơn giản: x^2, x^3, x^n, 10^3, 10^-3 (cần chạy trước ký hiệu bay hơi ^)
        res = res.replaceAll("([a-zA-Z0-9])\\^([0-9n\\-]+)", "$1<sup>$2</sup>");

        // Chỉ số dưới đơn giản: x_1, x_2, v_0, t_1, F_1
        res = res.replaceAll("([a-zA-Z])_([0-9a-zA-Z]+)", "$1<sub>$2</sub>");

        // Mũi tên & phản ứng hóa học
        res = res.replaceAll("(?i)<=>|<->", "⇌")
                 .replaceAll("->", "→")
                 .replaceAll("<-", "←")
                 .replaceAll("(?<=\\w)\\s*\\^(?=\\s|$|,|\\.)", "↑")
                 .replaceAll("(?<=\\w)\\s*v(?=\\s|$|,|\\.)", "↓");

        // Các công thức hóa học thông dụng viết thô: H2SO4, CaCO3, BaCl2, H2O, CO2, NaCl, Fe2O3, SO2
        res = res.replaceAll("\\bH2SO4\\b", "H<sub>2</sub>SO<sub>4</sub>")
                 .replaceAll("\\bCaCO3\\b", "CaCO<sub>3</sub>")
                 .replaceAll("\\bBaCl2\\b", "BaCl<sub>2</sub>")
                 .replaceAll("\\bH2O\\b", "H<sub>2</sub>O")
                 .replaceAll("\\bCO2\\b", "CO<sub>2</sub>")
                 .replaceAll("\\bSO2\\b", "SO<sub>2</sub>")
                 .replaceAll("\\bFe2O3\\b", "Fe<sub>2</sub>O<sub>3</sub>")
                 .replaceAll("\\bFeSO4\\b", "FeSO<sub>4</sub>")
                 .replaceAll("\\bBaSO4\\b", "BaSO<sub>4</sub>")
                 .replaceAll("\\bAl2O3\\b", "Al<sub>2</sub>O<sub>3</sub>")
                 .replaceAll("\\bNaOH\\b", "NaOH")
                 .replaceAll("\\bCa\\(OH\\)2\\b", "Ca(OH)<sub>2</sub>")
                 .replaceAll("\\bCuSO4\\b", "CuSO<sub>4</sub>");

        // Ký hiệu so sánh
        res = res.replaceAll("<=", "≤")
                 .replaceAll(">=", "≥")
                 .replaceAll("!=", "≠")
                 .replaceAll("\\+/-|\\+-", "±");

        // Sinh học
        res = res.replaceAll("(?i)\\bnam\\b(?=\\s*:|\\s*x|\\s*\\))", "♂")
                 .replaceAll("(?i)\\bnu\\b(?=\\s*:|\\s*x|\\s*\\))", "♀");

        return res;
    }
}
