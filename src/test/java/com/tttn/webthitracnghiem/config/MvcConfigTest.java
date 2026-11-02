package com.tttn.webthitracnghiem.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;

import static org.mockito.Mockito.*;

public class MvcConfigTest {

    @Test
    public void testAddResourceHandlersConfiguresImgAndLectures() {
        MvcConfig mvcConfig = new MvcConfig();
        ReflectionTestUtils.setField(mvcConfig, "uploadDir", "uploads/lectures");
        ReflectionTestUtils.setField(mvcConfig, "imgDir", "src/main/resources/static/img");

        ResourceHandlerRegistry registry = mock(ResourceHandlerRegistry.class);
        ResourceHandlerRegistration lecturesReg = mock(ResourceHandlerRegistration.class);
        ResourceHandlerRegistration imgReg = mock(ResourceHandlerRegistration.class);

        when(registry.addResourceHandler("/uploads/lectures/**")).thenReturn(lecturesReg);
        when(registry.addResourceHandler("/img/**")).thenReturn(imgReg);

        mvcConfig.addResourceHandlers(registry);

        verify(registry).addResourceHandler("/uploads/lectures/**");
        verify(registry).addResourceHandler("/img/**");
        verify(lecturesReg).addResourceLocations(anyString());
        verify(imgReg).addResourceLocations(anyString(), eq("classpath:/static/img/"));
    }
}
