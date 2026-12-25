package com.tttn.webthitracnghiem.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.repository.QuestionRepository;
import com.tttn.webthitracnghiem.service.ISubjectService;
import com.tttn.webthitracnghiem.service.IUserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class QuestionControllerFigureTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void savesAnAttachmentWhenTheJsonGeometryIsNull() throws Exception {
        var controller = new QuestionController();
        var subjects = mock(ISubjectService.class);
        when(subjects.findById(1)).thenReturn(new Subject());
        ReflectionTestUtils.setField(controller, "subjectService", subjects);
        ReflectionTestUtils.setField(controller, "userService", mock(IUserService.class));
        var repository = mock(QuestionRepository.class);
        ReflectionTestUtils.setField(controller, "questionRepository", repository);
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(5, 5, BufferedImage.TYPE_INT_RGB), "jpeg", output);
        var request = mapper.readValue("""
                {"subjectId":1,"questions":[{"title":"Quan sát biểu đồ","figureRequired":true,
                  "geometry":null,"image":"data:image/jpeg;base64,%s"}]}
                """.formatted(Base64.getEncoder().encodeToString(output.toByteArray())), SaveAiQuestionsRequest.class);

        assertThat(controller.saveAiQuestionsFromFile(request).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(repository).saveAll(argThat(questions -> {
            Question question = questions.iterator().next();
            return question.hasFigure() && question.getFigureDataUrl().startsWith("data:image/jpeg;base64,");
        }));
    }

    @Test
    void validatesAllFiguresBeforeWritingAnyQuestions() throws Exception {
        var controller = new QuestionController();
        var subjects = mock(ISubjectService.class);
        when(subjects.findById(1)).thenReturn(new Subject());
        ReflectionTestUtils.setField(controller, "subjectService", subjects);
        ReflectionTestUtils.setField(controller, "userService", mock(IUserService.class));
        var repository = mock(QuestionRepository.class);
        ReflectionTestUtils.setField(controller, "questionRepository", repository);
        var request = mapper.readValue("""
                {"subjectId":1,"questions":[{"title":"Câu cũ"},{"title":"Câu cần hình","figureRequired":true}]}
                """, SaveAiQuestionsRequest.class);

        assertThat(controller.saveAiQuestionsFromFile(request).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(repository);
    }
}
