package com.tttn.webthitracnghiem.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LessonPlanImageStorageServiceTest {
    private Path tempDir;
    private LessonPlanImageStorageService storageService;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("lp_test_images_");
        storageService = new LessonPlanImageStorageService(tempDir.toString());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tempDir != null && Files.exists(tempDir)) {
            Files.walk(tempDir)
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {}
                    });
        }
    }

    @Test
    void storeImageFromBytesReturnsValidUrlAndCreatesFile() throws IOException {
        byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01, 0x02};
        String url = storageService.storeImage(fakePng, "png", "diagram.png");

        assertThat(url).startsWith("/uploads/lesson-plans/images/img_").endsWith(".png");

        byte[] loaded = storageService.loadImage(url);
        assertThat(loaded).isEqualTo(fakePng);
    }

    @Test
    void storeImageFromMultipartFileSuccess() {
        byte[] fakeJpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02};
        MockMultipartFile file = new MockMultipartFile("file", "circuit.jpg", "image/jpeg", fakeJpg);

        String url = storageService.storeImage(file);

        assertThat(url).startsWith("/uploads/lesson-plans/images/img_").endsWith(".jpg");
        byte[] loaded = storageService.loadImage(url);
        assertThat(loaded).isEqualTo(fakeJpg);
    }

    @Test
    void loadImageFromBase64DataUri() {
        byte[] original = "test image bytes".getBytes();
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(original);

        byte[] loaded = storageService.loadImage(dataUri);

        assertThat(loaded).isEqualTo(original);
    }

    @Test
    void storeImageRejectsEmptyData() {
        assertThatThrownBy(() -> storageService.storeImage(new byte[0], "png", "empty.png"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
