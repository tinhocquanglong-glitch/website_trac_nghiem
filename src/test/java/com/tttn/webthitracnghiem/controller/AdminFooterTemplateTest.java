package com.tttn.webthitracnghiem.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdminFooterTemplateTest {
    private TemplateEngine templateEngine;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        templateEngine = engine;
    }

    @Test
    void footerAdminUsesOnlineExamBankBrandingAndModernClass() {
        MockServletContext servletContext = new MockServletContext();
        WebContext context = new WebContext(new MockHttpServletRequest(servletContext), new MockHttpServletResponse(), servletContext);

        String html = templateEngine.process("index", Set.of("footerAdmin"), context);

        assertThat(html)
                .contains("class=\"admin-modern-footer\"")
                .contains("Ngân hàng đề thi trực tuyến")
                .contains("Dương Vũ Long")
                .doesNotContain("Website thi trắc nghiệm trực tuyến");
    }
}
