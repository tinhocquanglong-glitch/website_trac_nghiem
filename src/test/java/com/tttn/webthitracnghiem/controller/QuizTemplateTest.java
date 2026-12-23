package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.Classes;
import com.tttn.webthitracnghiem.model.CreateExam;
import com.tttn.webthitracnghiem.model.IQ;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.QuestionForm;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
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

import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuizTemplateTest {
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
    void generatedQuizRendersModernTwoColumnLayoutAndBindings() {
        Subject subject = new Subject();
        subject.setId(4);
        subject.setName("Tin học");

        Classes classes = new Classes();
        classes.setId(3);
        classes.setNameClass("Grade 3");

        CreateExam exam = new CreateExam();
        exam.setSubject(subject);
        exam.setClasses(classes);
        exam.setNumQuestion(2);
        exam.setTime(20);

        Question q1 = new Question();
        q1.setQuesId(101);
        q1.setTitle("Hành động nào thể hiện tiếp nhận thông tin?");
        q1.setOptionA("Nghe tiếng chuông báo giờ học");
        q1.setOptionB("Vẽ tranh");
        q1.setOptionC("Chạy bộ");
        q1.setOptionD("Ngủ");
        q1.setAns(1);

        Question q2 = new Question();
        q2.setQuesId(102);
        q2.setTitle("Bộ phận nào thu nhận hình ảnh?");
        q2.setOptionA("Đôi mắt");
        q2.setOptionB("Đôi tay");
        q2.setAns(1);

        QuestionForm qForm = new QuestionForm();
        qForm.setQuestions(List.of(q1, q2));

        MockServletContext servletContext = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        WebContext context = new WebContext(request, new MockHttpServletResponse(), servletContext);
        context.setVariable("exam", exam);
        context.setVariable("qForm", qForm);
        context.setVariable("futureDate", new Date(System.currentTimeMillis() + 20 * 60_000L));

        String html = templateEngine.process("exam/quiz", context);

        assertThat(html)
                .contains("Bài kiểm tra tổng hợp – Tin học Grade 3")
                .contains("action=\"/submit1\"")
                .contains("class=\"question-card\"")
                .contains("class=\"exam-sidebar-card\"")
                .contains("class=\"palette-grid\"")
                .contains("name=\"questions[0].chose\"")
                .contains("name=\"questions[0].quesId\" value=\"101\"")
                .contains("name=\"questions[1].chose\"")
                .contains("id=\"submitModal\"")
                .doesNotContain("ques-box bg-dark")
                .doesNotContain("bootstrap@4.0.0")
                .doesNotContain("/css/blog.css");
    }

    @Test
    void generatedQuizResultRendersSummaryCardSafely() {
        User student = new User();
        student.setFullName("Nguyễn Văn A");
        IQ iq = new IQ();
        iq.setUsers(student);
        iq.setMark(8.5);

        Question q1 = new Question();
        Question q2 = new Question();
        QuestionForm qForm = new QuestionForm();
        qForm.setQuestions(List.of(q1, q2));

        MockServletContext servletContext = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        WebContext context = new WebContext(request, new MockHttpServletResponse(), servletContext);
        context.setVariable("iq", iq);
        context.setVariable("qForm", qForm);
        context.setVariable("time", "00:05:12");

        String html = templateEngine.process("exam/result", context);

        assertThat(html)
                .contains("Kết quả bài kiểm tra")
                .contains("Nguyễn Văn A")
                .contains("00:05:12")
                .contains("8.5")
                .doesNotContain("card bg-dark");
    }
}
