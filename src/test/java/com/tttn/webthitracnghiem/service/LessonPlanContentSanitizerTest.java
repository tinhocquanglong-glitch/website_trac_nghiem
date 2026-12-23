package com.tttn.webthitracnghiem.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LessonPlanContentSanitizerTest {
    @Test
    void sanitizeKeepsVietnameseAndValidEmojiButDropsInvalidUnicodeCharacters() {
        String html = "<p>Ti\u1ebfng Vi\u1ec7t \uD800\u0001 \uD83D\uDE00</p>";

        String sanitized = LessonPlanContentSanitizer.sanitize(html);

        assertThat(sanitized).contains("Ti\u1ebfng Vi\u1ec7t", "\uD83D\uDE00")
                .doesNotContain("\uD800", "\u0001");
    }

    @Test
    void sanitizeDropsUnicodeNoncharactersThatCanBreakDatabaseWrites() {
        String html = "<p>Trước\uFDD0 giữa\uFFFE và sau\uFFFF</p>";

        String sanitized = LessonPlanContentSanitizer.sanitize(html);

        assertThat(sanitized).isEqualTo("<p>Trước giữa và sau</p>");
    }

    @Test
    void sanitizeKeepsSubAndSupAndMathScientificSymbols() {
        String html = "<p>Hóa học: H<sub>2</sub>SO<sub>4</sub> + BaCl<sub>2</sub> &rarr; BaSO<sub>4</sub>&darr; + 2HCl</p>"
                + "<p>Toán học: f(x) = x<sup>2</sup> - 4x + 3, nghiệm x<sub>1</sub> = 1, x<sub>2</sub> = 3, &Delta; = 4 &ge; 0</p>"
                + "<p>Vật lý: Điện trở R = 10&Omega;, bước sóng &lambda; = 500nm, góc &alpha; = 30&deg;</p>"
                + "<p>Sinh học: P: &female; AaBb &times; &male; aabb &rarr; F<sub>1</sub></p>"
                + "<p>Công thức LaTeX: <span class=\"math-tex\">$\\frac{-b \\pm \\sqrt{\\Delta}}{2a}$</span></p>";

        String sanitized = LessonPlanContentSanitizer.sanitize(html);

        assertThat(sanitized)
                .contains("H<sub>2</sub>SO<sub>4</sub>")
                .contains("BaSO<sub>4</sub>")
                .contains("x<sup>2</sup>")
                .contains("x<sub>1</sub>")
                .contains("&Delta;")
                .contains("&Omega;")
                .contains("&lambda;")
                .contains("&female;")
                .contains("&male;")
                .contains("<span class=\"math-tex\">")
                .contains("$\\frac{-b \\pm \\sqrt{\\Delta}}{2a}$");
    }

    @Test
    void sanitizeKeepsSafeImagesAndSanitizesAttributes() {
        String html = "<p>Sơ đồ thí nghiệm:</p>"
                + "<p><img src=\"/uploads/lesson-plans/images/img_12345.png\" alt=\"Sơ đồ điều chế O2\" style=\"max-width: 100%; height: auto;\"></p>";

        String sanitized = LessonPlanContentSanitizer.sanitize(html);

        assertThat(sanitized)
                .contains("<img src=\"/uploads/lesson-plans/images/img_12345.png\"")
                .contains("class=\"img-fluid lesson-plan-img\"")
                .contains("alt=\"Sơ đồ điều chế O2\"")
                .contains("style=\"max-width: 100%; height: auto;\"");
    }

    @Test
    void sanitizeDropsMaliciousScriptImages() {
        String html = "<p><img src=\"javascript:alert('xss')\" alt=\"hack\"></p>"
                + "<p><img src=\"data:text/html;base64,PHNjcmlwdD5hbGVydCgxKTwvc2NyaXB0Pg==\" alt=\"xss\"></p>";

        String sanitized = LessonPlanContentSanitizer.sanitize(html);

        assertThat(sanitized).doesNotContain("javascript:", "data:text/html");
    }

    @Test
    void toPlainTextConvertsImagesToDescriptiveMarkers() {
        String html = "<p>Bài 1: Sơ đồ tế bào</p>"
                + "<p><img src=\"/uploads/lesson-plans/images/cell.png\" alt=\"Tế bào thực vật\"></p>";

        String plainText = LessonPlanContentSanitizer.toPlainText(html);

        assertThat(plainText)
                .contains("Bài 1: Sơ đồ tế bào")
                .contains("[Hình ảnh: Tế bào thực vật]");
    }
}
