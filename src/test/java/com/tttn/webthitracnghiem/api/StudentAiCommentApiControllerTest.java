package com.tttn.webthitracnghiem.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.ai.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentAiCommentApiControllerTest {

    private MockMvc mockMvc;

    @Mock
    private StudentAiCommentService aiCommentService;

    @Mock
    private StudentTrackingClassRepository trackingClassRepository;

    @Mock
    private ClassSubjectAssignmentRepository assignmentRepository;

    @Mock
    private IUserService userService;

    @InjectMocks
    private StudentAiCommentApiController controller;

    private ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsUnauthorizedWhenNotAuthenticated() throws Exception {
        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();

        mockMvc.perform(post("/api/student-tracking/classes/1/generate-ai-comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsForbiddenWhenTeacherTriesToCommentOnAnotherTeachersSubject() throws Exception {
        // Giáo viên đăng nhập: teacherA
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "teacherA", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        User currentTeacher = new User();
        currentTeacher.setId("teacherA");
        currentTeacher.setFullName("Cô Nguyễn Thị A");

        User otherTeacher = new User();
        otherTeacher.setId("teacherB");
        otherTeacher.setFullName("Thầy Trần Văn B");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(10);
        trackingClass.setClassName("10A1");

        // Môn Toán (subjectId = 5) được phân công cho teacherB
        Subject math = new Subject();
        math.setId(5);
        math.setName("Toán học");

        ClassSubjectAssignment assignment = new ClassSubjectAssignment();
        assignment.setTrackingClass(trackingClass);
        assignment.setSubject(math);
        assignment.setTeacher(otherTeacher);

        when(trackingClassRepository.findById(10)).thenReturn(Optional.of(trackingClass));
        when(userService.findById("teacherA")).thenReturn(currentTeacher);
        when(assignmentRepository.findByTrackingClassId(10)).thenReturn(List.of(assignment));

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(10);
        req.setSubjectId(5); // teacherA cố gắng can thiệp vào môn Toán của teacherB!

        mockMvc.perform(post("/api/student-tracking/classes/10/generate-ai-comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("tuyệt đối không được nhận xét sổ môn của thầy/cô khác")));
    }

    @Test
    void returnsForbiddenWhenHomeroomTeacherTriesToCommentOnSubjectBookOfAnotherTeacher() throws Exception {
        // Giáo viên chủ nhiệm: teacherHomeroom (không dạy môn Lý)
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "teacherHomeroom", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        User homeroomTeacher = new User();
        homeroomTeacher.setId("teacherHomeroom");
        homeroomTeacher.setFullName("Thầy Chủ Nhiệm");

        User physicsTeacher = new User();
        physicsTeacher.setId("teacherPhysics");
        physicsTeacher.setFullName("Cô Dạy Vật Lý");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(10);
        trackingClass.setClassName("10A1");
        trackingClass.setHomeroomTeacher(homeroomTeacher);

        Subject physics = new Subject();
        physics.setId(8);
        physics.setName("Vật lý");

        ClassSubjectAssignment assignment = new ClassSubjectAssignment();
        assignment.setTrackingClass(trackingClass);
        assignment.setSubject(physics);
        assignment.setTeacher(physicsTeacher);

        when(trackingClassRepository.findById(10)).thenReturn(Optional.of(trackingClass));
        when(userService.findById("teacherHomeroom")).thenReturn(homeroomTeacher);
        when(assignmentRepository.findByTrackingClassId(10)).thenReturn(List.of(assignment));

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(10);
        req.setSubjectId(8); // GVCN cố gắng viết nhận xét vào sổ môn Vật Lý của đồng nghiệp!

        mockMvc.perform(post("/api/student-tracking/classes/10/generate-ai-comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void returnsSuccessWhenAssignedSubjectTeacherGeneratesCommentsForTheirOwnSubject() throws Exception {
        // Giáo viên dạy đúng môn: teacherMath
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "teacherMath", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        User mathTeacher = new User();
        mathTeacher.setId("teacherMath");
        mathTeacher.setFullName("Thầy Dạy Toán");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(10);
        trackingClass.setClassName("10A1");

        Subject math = new Subject();
        math.setId(5);
        math.setName("Toán học");

        ClassSubjectAssignment assignment = new ClassSubjectAssignment();
        assignment.setTrackingClass(trackingClass);
        assignment.setSubject(math);
        assignment.setTeacher(mathTeacher);

        when(trackingClassRepository.findById(10)).thenReturn(Optional.of(trackingClass));
        when(userService.findById("teacherMath")).thenReturn(mathTeacher);
        when(assignmentRepository.findByTrackingClassId(10)).thenReturn(List.of(assignment));

        StudentCommentOutputItem commentItem = new StudentCommentOutputItem(
                1, "Học sinh 1", "Tốt", "Em tiếp thu bài nhanh và giải toán tốt.");
        when(aiCommentService.generateComments(any())).thenReturn(
                StudentCommentGenerateResponse.ok("Thành công", List.of(commentItem), "gemini-3.5-flash-lite"));

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(10);
        req.setSubjectId(5); // Đúng môn Toán của mình!

        mockMvc.perform(post("/api/student-tracking/classes/10/generate-ai-comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.comments[0].comment").value("Em tiếp thu bài nhanh và giải toán tốt."));
    }

    @Test
    void returnsForbiddenWhenSubjectTeacherTriesToCommentOnHomeroomBook() throws Exception {
        // Giáo viên bộ môn (không phải GVCN)
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "teacherSubject", "password", List.of(new SimpleGrantedAuthority("ROLE_TEACHER")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        User subjectTeacher = new User();
        subjectTeacher.setId("teacherSubject");

        User actualHomeroom = new User();
        actualHomeroom.setId("actualHomeroom");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(10);
        trackingClass.setClassName("10A1");
        trackingClass.setHomeroomTeacher(actualHomeroom);

        when(trackingClassRepository.findById(10)).thenReturn(Optional.of(trackingClass));
        when(userService.findById("teacherSubject")).thenReturn(subjectTeacher);

        StudentCommentGenerateRequest req = new StudentCommentGenerateRequest();
        req.setClassId(10);
        req.setSubjectId(null); // Sổ chủ nhiệm!

        mockMvc.perform(post("/api/student-tracking/classes/10/generate-ai-comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("không được viết nhận xét sổ chủ nhiệm")));
    }
}
