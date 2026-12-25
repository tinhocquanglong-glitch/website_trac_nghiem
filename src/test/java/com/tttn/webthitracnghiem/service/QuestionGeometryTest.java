package com.tttn.webthitracnghiem.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.*;

class QuestionGeometryTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void drawsAValidatedRightTriangleAndAnExactMidpoint() throws Exception {
        String svg = QuestionGeometry.render(json.readTree("""
                {"kind":"PLANE","points":[{"name":"A","x":0,"y":0},{"name":"B","x":3,"y":0},{"name":"C","x":0,"y":4}],
                 "edges":[{"from":"A","to":"B","length":true},{"from":"B","to":"C"},{"from":"C","to":"A"}],
                 "edgePoints":[{"name":"M","from":"B","to":"C","ratio":0.5}],"rightAngles":[["B","A","C"]]}
                """), 0);
        assertThat(svg).contains("<svg", ">M</text>", "data-mark=\"right-angle\"", ">3</text>").doesNotContain(">5</text>");
    }

    @Test
    void projectsSolidWithHiddenEdgesAndReprojectsAtAnotherAngle() throws Exception {
        var shape = json.readTree("""
                {"kind":"PYRAMID","width":6,"depth":4,"height":5,"apexAt":"A","rightAngles":[["S","A","B"]]}
                """);
        String first = QuestionGeometry.render(shape, 0);
        assertThat(first).contains(">S</text>", "stroke-dasharray", "data-mark=\"right-angle\"");
        assertThat(QuestionGeometry.render(shape, 1)).isNotEqualTo(first);
    }

    @Test
    void rejectsFalseGeometricClaimsAndUnsafeLabels() throws Exception {
        var invalid = json.readTree("""
                {"kind":"PLANE","points":[{"name":"A","x":0,"y":0},{"name":"B","x":3,"y":0},{"name":"C","x":2,"y":4}],
                 "edges":[{"from":"A","to":"B"}],"rightAngles":[["B","A","C"]]}
                """);
        assertThatThrownBy(() -> QuestionGeometry.render(invalid, 0)).isInstanceOf(IllegalArgumentException.class);
        var injected = json.readTree("""
                {"kind":"BOX","width":1,"depth":2,"height":3,"labels":{"A":"<script>"}}
                """);
        assertThatThrownBy(() -> QuestionGeometry.render(injected, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void drawsCirclesAndAxesAndCanConstructAnIntersection() throws Exception {
        String svg = QuestionGeometry.render(json.readTree("""
                {"kind":"PLANE","points":[{"name":"A","x":-2,"y":-2},{"name":"B","x":2,"y":2},
                {"name":"C","x":-2,"y":2},{"name":"D","x":2,"y":-2}],
                "intersections":[{"name":"O","a":"A","b":"B","c":"C","d":"D"}],
                "edges":[{"from":"A","to":"B"},{"from":"C","to":"D"}],"circles":[{"center":"O","radius":1}],"axes":true}
                """), 0);
        assertThat(svg).contains(">O</text>", ">x</text>", ">y</text>");
    }

    @Test
    void normalizesRasterUploadsAndRejectsSvgOrWrongMimeTypes() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB), "png", output);
        String encoded = Base64.getEncoder().encodeToString(output.toByteArray());
        assertThat(QuestionFigures.attachment("data:image/png;base64," + encoded).dataUrl()).startsWith("data:image/png;base64,");
        assertThatThrownBy(() -> QuestionFigures.attachment("data:image/jpeg;base64," + encoded))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QuestionFigures.attachment("data:image/svg+xml;base64," + encoded))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
