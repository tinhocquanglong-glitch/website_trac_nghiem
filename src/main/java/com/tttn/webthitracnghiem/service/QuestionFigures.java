package com.tttn.webthitracnghiem.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tttn.webthitracnghiem.model.QuestionFigure;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

public final class QuestionFigures {
    private static final int MAX_ENCODED_LENGTH = 1400000;
    private static final int MAX_DIMENSION = 2000;

    private QuestionFigures() { }

    public static QuestionFigure geometry(JsonNode data, int view) {
        String svg = QuestionGeometry.render(data, view);
        return new QuestionFigure("image/svg+xml", svg.getBytes(StandardCharsets.UTF_8));
    }

    public static QuestionFigure attachment(String dataUrl) {
        if (dataUrl == null || dataUrl.length() > MAX_ENCODED_LENGTH) {
            throw new IllegalArgumentException("Ảnh quá lớn. Hãy chọn ảnh nhỏ hơn.");
        }
        int split = dataUrl.indexOf(',');
        if (split < 0) throw invalidImage();
        String prefix = dataUrl.substring(0, split);
        String format = switch (prefix) {
            case "data:image/png;base64" -> "png";
            case "data:image/jpeg;base64" -> "jpeg";
            default -> throw invalidImage();
        };
        try {
            byte[] raw = Base64.getDecoder().decode(dataUrl.substring(split + 1));
            return normalize(raw, format);
        } catch (IOException | IllegalArgumentException problem) {
            throw invalidImage();
        }
    }

    private static QuestionFigure normalize(byte[] raw, String format) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(raw));
             var output = new ByteArrayOutputStream()) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalidImage();
            var reader = readers.next();
            try {
                if (!reader.getFormatName().toLowerCase(Locale.ROOT).equals(format)) throw invalidImage();
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_DIMENSION || height > MAX_DIMENSION) throw invalidImage();
                BufferedImage decoded = reader.read(0);
                BufferedImage cleaned = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                var paint = cleaned.createGraphics();
                try {
                    paint.setColor(Color.WHITE);
                    paint.fillRect(0, 0, width, height);
                    paint.drawImage(decoded, 0, 0, null);
                } finally {
                    paint.dispose();
                }
                if (!ImageIO.write(cleaned, format, output)) throw invalidImage();
                if (output.size() > 2500000) throw invalidImage();
                return new QuestionFigure("image/" + format, output.toByteArray());
            } finally {
                reader.dispose();
            }
        }
    }

    private static IllegalArgumentException invalidImage() {
        return new IllegalArgumentException("Ảnh đính kèm không hợp lệ hoặc vượt giới hạn.");
    }
}
