package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.ResultRepository;
import com.tttn.webthitracnghiem.repository.StudentEssayAnswerRepository;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.StudentTrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TeacherEssayGradingTest {

    @Mock private IExamService examService;
    @Mock private IUserService userService;
    @Mock private ResultRepository resultRepository;
    @Mock private StudentEssayAnswerRepository essayAnswerRepository;
    @Mock private StudentTrackingService trackingService;

    @InjectMocks
    private TeacherEssayGradingController controller;

    private User teacher;
    private User student;
    private Exam exam;
    private Result result;
    private Question essayQ;
    private StudentEssayAnswer essayAnswer;

    @BeforeEach
    void setUp() {
        teacher = new User();
        teacher.setId("teacher1");
        teacher.setFullName("Thầy Nguyễn Văn A");

        StudentTrackingClass trackingCls = new StudentTrackingClass();
        trackingCls.setId(10);
        trackingCls.setClassName("9A");

        student = new User();
        student.setId("student1");
        student.setFullName("Em Trần Thị B");
        student.setTrackingClass(trackingCls);

        exam = new Exam();
        exam.setId(100);
        exam.setNameExam("Đề kiểm tra 1 tiết KHTN 9");
        exam.setUsers(teacher);
        exam.setScoreType("1TIET");
        exam.setGradeMonth(11);

        essayQ = new Question();
        essayQ.setQuesId(50);
        essayQ.setTitle("Nêu định luật bảo toàn khối lượng và viết phương trình minh họa");
        essayQ.setQuestionType(Question.TYPE_ESSAY);
        essayQ.setMaxScore(2.0);
        essayQ.setRubricJson("[{\"step\":1,\"description\":\"Phát biểu đúng định luật\",\"points\":1.0},{\"step\":2,\"description\":\"Viết đúng phương trình\",\"points\":1.0}]");

        exam.setQuestions(List.of(essayQ));

        result = new Result();
        result.setId(200);
        result.setExam(exam);
        result.setUsers(student);
        result.setMcqMark(7.0); // Điểm trắc nghiệm đạt 7.0/8.0
        result.setGradingStatus("PENDING_ESSAY");
        result.setMark(7.0);

        essayAnswer = new StudentEssayAnswer();
        essayAnswer.setId(1);
        essayAnswer.setResult(result);
        essayAnswer.setExam(exam);
        essayAnswer.setStudent(student);
        essayAnswer.setQuestion(essayQ);
        essayAnswer.setContent("Định luật bảo toàn khối lượng: Tổng khối lượng các chất tham gia bằng tổng khối lượng sản phẩm tạo thành. Phương trình: $2H_2 + O_2 -> 2H_2O$");
        essayAnswer.setStatus("SUBMITTED");
        essayAnswer.setScore(0.0);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("teacher1", "pass", List.of(new SimpleGrantedAuthority("ROLE_TEACHER")))
        );
    }

    @Test
    void savesGradingComputesFinalScoreAndSyncsToStudentTracking() {
        when(resultRepository.findForGrading(200)).thenReturn(Optional.of(result));
        when(userService.findById("teacher1")).thenReturn(teacher);
        when(essayAnswerRepository.findById(1)).thenReturn(Optional.of(essayAnswer));
        when(trackingService.recordEssayScore(result)).thenReturn(new StudentTrackingService.EssayScoreSync(11, 1, ""));

        TeacherEssayGradingController.SaveGradingRequest request = new TeacherEssayGradingController.SaveGradingRequest();
        request.setGeneralFeedback("Bài làm tốt, trình bày sạch đẹp và công thức chính xác!");

        TeacherEssayGradingController.SaveGradingRequest.AnswerGradeItem item = new TeacherEssayGradingController.SaveGradingRequest.AnswerGradeItem();
        item.setAnswerId(1);
        item.setScore(2.0); // Đạt tối đa 2.0 điểm tự luận
        item.setCheckedRubrics(List.of(1, 2));
        item.setFeedback("Đạt trọn vẹn cả 2 tiêu chí");
        request.setAnswers(List.of(item));

        ResponseEntity<?> response = controller.saveGrading(200, request);

        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        Map<?, ?> body = (Map<?, ?>) response.getBody();
        assertThat(body.get("success")).isEqualTo(true);
        // Điểm tổng = 7.0 (trắc nghiệm) + 2.0 (tự luận) = 9.0 điểm
        assertThat(body.get("finalMark")).isEqualTo(9.0);
        assertThat(body.get("essayMark")).isEqualTo(2.0);
        assertThat(body.get("trackingMonth")).isEqualTo(11);

        // Kiểm tra Result đã được cập nhật
        assertThat(result.getGradingStatus()).isEqualTo("GRADED");
        assertThat(result.getMark()).isEqualTo(9.0);
        assertThat(result.getEssayMark()).isEqualTo(2.0);
        assertThat(result.getGeneralFeedback()).isEqualTo("Bài làm tốt, trình bày sạch đẹp và công thức chính xác!");

        // Kiểm tra đã gọi lưu vào resultRepository
        verify(resultRepository).save(result);
        // Kiểm tra đã lưu câu trả lời tự luận
        verify(essayAnswerRepository).save(essayAnswer);
        assertThat(essayAnswer.getStatus()).isEqualTo("GRADED");
        assertThat(essayAnswer.getScore()).isEqualTo(2.0);

        // Kiểm tra đã đồng bộ điểm tổng kết 9.0 vào Sổ theo dõi nề nếp
        verify(trackingService).recordEssayScore(result);
    }

    @Test
    void capsItemScoreAtMaxScore() {
        when(resultRepository.findForGrading(200)).thenReturn(Optional.of(result));
        when(userService.findById("teacher1")).thenReturn(teacher);
        when(essayAnswerRepository.findById(1)).thenReturn(Optional.of(essayAnswer));

        TeacherEssayGradingController.SaveGradingRequest request = new TeacherEssayGradingController.SaveGradingRequest();
        TeacherEssayGradingController.SaveGradingRequest.AnswerGradeItem item = new TeacherEssayGradingController.SaveGradingRequest.AnswerGradeItem();
        item.setAnswerId(1);
        item.setScore(5.0); // Chấm vượt quá maxScore (2.0)
        request.setAnswers(List.of(item));

        ResponseEntity<?> response = controller.saveGrading(200, request);

        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        // Điểm tự luận bị chặn ở 2.0 -> Tổng điểm = 7.0 + 2.0 = 9.0
        assertThat(essayAnswer.getScore()).isEqualTo(2.0);
        assertThat(result.getMark()).isEqualTo(9.0);
    }
}
