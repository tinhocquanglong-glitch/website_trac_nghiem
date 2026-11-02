package com.tttn.webthitracnghiem.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir:uploads/lectures}")
    private String uploadDir;

    @Value("${app.upload.img-dir:src/main/resources/static/img}")
    private String imgDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(uploadPath);
        } catch (IOException ignored) {
        }
        String uploadUri = uploadPath.toUri().toString();
        if (!uploadUri.endsWith("/")) {
            uploadUri += "/";
        }
        registry.addResourceHandler("/uploads/lectures/**")
                .addResourceLocations(uploadUri);

        Path imgPath = Paths.get(imgDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(imgPath);
        } catch (IOException ignored) {
        }
        String imgUri = imgPath.toUri().toString();
        if (!imgUri.endsWith("/")) {
            imgUri += "/";
        }
        registry.addResourceHandler("/img/**")
                .addResourceLocations(imgUri, "classpath:/static/img/");
    }
}
