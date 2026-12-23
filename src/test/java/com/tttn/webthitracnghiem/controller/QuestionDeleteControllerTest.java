package com.tttn.webthitracnghiem.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.service.IClassesService;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.IQuestionService;
import com.tttn.webthitracnghiem.service.ISubjectService;
import com.tttn.webthitracnghiem.service.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class QuestionDeleteControllerTest {

    private MockMvc mockMvc;

    @Mock
    private IQuestionService questionService;

    @Mock
    private IUserService userService;

    @Mock
    private BCryptPasswordEncoder passwordEncoder;

    @Mock
    private ISubjectService subjectService;

    @Mock
    private IExamService examService;

    @Mock
    private IClassesService classesService;

    @InjectMocks
    private QuestionController questionController;

    private User adminUser;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(questionController).build();

        School school = new School();
        school.setId(1);
        school.setName("Trường THPT Chu Văn An");

        adminUser = new User();
        adminUser.setId("admin1");
        adminUser.setPassWord("$2a$10$hashedpassword");
        adminUser.setSchool(school);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin1", "rawPass", List.of(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"))
                )
        );
        lenient().when(userService.findById("admin1")).thenReturn(adminUser);
        lenient().when(passwordEncoder.matches("rawPass", "$2a$10$hashedpassword")).thenReturn(true);
    }

    @Test
    @DisplayName("Xóa 1 câu hỏi bị CHẶN khi câu hỏi đã được dùng trong đề thi có điểm học sinh")
    void deleteSingleQuestion_blockedWhenExamHasScores() throws Exception {
        Question q = new Question();
        q.setQuesId(101);
        q.setTitle("Đâu là thiết bị nhập dữ liệu?");
        q.setSchool(adminUser.getSchool());
        q.setStatus(1);

        Exam exam = new Exam();
        exam.setId(5);
        exam.setNameExam("Kiểm tra 15 phút Tin học 3");
        exam.setTurn(20);

        when(questionService.findById(101)).thenReturn(q);
        when(questionService.findActiveExamsWithResults(101)).thenReturn(List.of(exam));

        mockMvc.perform(post("/question/delete")
                        .param("id", "101")
                        .param("password", "rawPass"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/question/list"))
                .andExpect(flash().attributeExists("error"));

        // Tuyệt đối không được gọi delete
        verify(questionService, never()).delete(any(Question.class));
    }

    @Test
    @DisplayName("Xóa 1 câu hỏi THÀNH CÔNG khi câu hỏi chưa gắn vào đề thi nào có điểm")
    void deleteSingleQuestion_successWhenNoScores() throws Exception {
        Question q = new Question();
        q.setQuesId(102);
        q.setTitle("Bàn phím là gì?");
        q.setSchool(adminUser.getSchool());
        q.setStatus(1);

        when(questionService.findById(102)).thenReturn(q);
        when(questionService.findActiveExamsWithResults(102)).thenReturn(Collections.emptyList());

        mockMvc.perform(post("/question/delete")
                        .param("id", "102")
                        .param("password", "rawPass"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/question/list"))
                .andExpect(flash().attributeExists("message"));

        verify(questionService, times(1)).delete(q);
    }

    @Test
    @DisplayName("Xóa nhiều câu hỏi: câu hỏi có điểm được BẢO VỆ, câu hỏi hợp lệ được XÓA")
    void bulkDelete_protectsBlockedQuestionsAndDeletesAllowed() throws Exception {
        // Câu hỏi 201: Đã có điểm thi
        Question q1 = new Question();
        q1.setQuesId(201);
        q1.setTitle("Câu hỏi số 1 đã thi");
        q1.setSchool(adminUser.getSchool());
        q1.setStatus(1);

        Exam exam = new Exam();
        exam.setId(10);
        exam.setNameExam("Thi giữa kỳ Tin học");
        exam.setTurn(35);

        // Câu hỏi 202: Hợp lệ chưa thi
        Question q2 = new Question();
        q2.setQuesId(202);
        q2.setTitle("Câu hỏi số 2 chưa thi");
        q2.setSchool(adminUser.getSchool());
        q2.setStatus(1);

        when(questionService.findById(201)).thenReturn(q1);
        when(questionService.findById(202)).thenReturn(q2);
        when(questionService.findActiveExamsWithResults(201)).thenReturn(List.of(exam));
        when(questionService.findActiveExamsWithResults(202)).thenReturn(Collections.emptyList());

        mockMvc.perform(post("/question/bulk-delete")
                        .param("ids", "201", "202")
                        .param("password", "rawPass"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/question/list"))
                .andExpect(flash().attributeExists("warning"));

        // Chỉ xóa câu hỏi 202, không xóa câu hỏi 201
        verify(questionService, times(1)).deleteByIds(eq(List.of(202)));
    }

    @Test
    @DisplayName("API kiểm tra ràng buộc thi cử trả về chi tiết câu hỏi bị chặn")
    void checkBulkDeleteUsage_returnsBlockedDetails() throws Exception {
        Question q1 = new Question();
        q1.setQuesId(301);
        q1.setTitle("<p>Chuột máy tính dùng để làm gì?</p>");
        q1.setStatus(1);

        Exam exam = new Exam();
        exam.setId(15);
        exam.setNameExam("Kiểm tra 1 tiết");
        exam.setTurn(40);

        when(questionService.findById(301)).thenReturn(q1);
        when(questionService.findActiveExamsWithResults(301)).thenReturn(List.of(exam));

        mockMvc.perform(post("/question/check-bulk-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(301))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSelected").value(1))
                .andExpect(jsonPath("$.blockedCount").value(1))
                .andExpect(jsonPath("$.allowedCount").value(0))
                .andExpect(jsonPath("$.blockedQuestions[0].quesId").value(301))
                .andExpect(jsonPath("$.blockedQuestions[0].exams[0].name").value("Kiểm tra 1 tiết"))
                .andExpect(jsonPath("$.blockedQuestions[0].exams[0].turns").value(40));
    }
}
