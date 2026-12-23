package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.ai.StudentAiCommentService;
import com.tttn.webthitracnghiem.service.ai.StudentCommentGenerateRequest;
import com.tttn.webthitracnghiem.service.ai.StudentCommentGenerateResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * REST API sinh nhận xét học sinh tự động bằng Trợ lý AI cho Sổ theo dõi học sinh.
 * Bảo mật đa tầng: Phân quyền nghiêm ngặt giữa Sổ chủ nhiệm và Sổ bộ môn của từng giáo viên.
 */
@RestController
@RequestMapping("/api/student-tracking")
public class StudentAiCommentApiController {
    private static final Logger logger = LoggerFactory.getLogger(StudentAiCommentApiController.class);

    @Autowired
    private StudentAiCommentService aiCommentService;

    @Autowired
    private StudentTrackingClassRepository trackingClassRepository;

    @Autowired
    private ClassSubjectAssignmentRepository assignmentRepository;

    @Autowired
    private IUserService userService;

    @PostMapping("/classes/{classId}/generate-ai-comments")
    public ResponseEntity<StudentCommentGenerateResponse> generateAiComments(
            @PathVariable("classId") Integer classId,
            @RequestBody StudentCommentGenerateRequest request) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(StudentCommentGenerateResponse.fail("Vui lòng đăng nhập để sử dụng tính năng Trợ lý AI viết nhận xét."));
        }

        Optional<StudentTrackingClass> classOpt = trackingClassRepository.findById(classId);
        if (classOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(StudentCommentGenerateResponse.fail("Không tìm thấy lớp học với mã #" + classId));
        }

        StudentTrackingClass trackingClass = classOpt.get();
        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));

        User currentUser = userService.findById(auth.getName());
        if (currentUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(StudentCommentGenerateResponse.fail("Tài khoản không hợp lệ hoặc đã bị vô hiệu hóa."));
        }

        // Quyền Ban giám hiệu: Chỉ có hiệu lực với lớp học thuộc trường mà mình quản lý
        boolean isBghOfSchool = isSchoolAdmin && currentUser.getSchool() != null
                && trackingClass.getSchool() != null
                && currentUser.getSchool().getId().equals(trackingClass.getSchool().getId());

        boolean isFullAdmin = isAdmin || isBghOfSchool;

        if (request == null) {
            request = new StudentCommentGenerateRequest();
        }
        request.setClassId(classId);
        if (request.getClassName() == null || request.getClassName().isBlank()) {
            request.setClassName(trackingClass.getClassName());
        }

        Integer subjectId = request.getSubjectId();

        // ══════════════════════════════════════════════════════════════════════════
        // PHÂN QUYỀN BẢO MẬT NGHIÊM NGẶT THEO QUY CHUẨN SỔ ĐIỆN TỬ
        // ══════════════════════════════════════════════════════════════════════════
        if (subjectId == null || subjectId <= 0) {
            // ─── 1. SỔ CHỦ NHIỆM ───
            // Chỉ Giáo viên chủ nhiệm lớp hoặc Ban giám hiệu/Admin trường mới có quyền can thiệp
            boolean isHomeroom = (trackingClass.getHomeroomTeacher() != null
                    && trackingClass.getHomeroomTeacher().getId().equals(currentUser.getId()));

            if (!isHomeroom && !isFullAdmin) {
                String homeroomTeacherName = trackingClass.getHomeroomTeacher() != null
                        ? trackingClass.getHomeroomTeacher().getFullName() : "chưa phân công";
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(StudentCommentGenerateResponse.fail(
                                "Bạn không phải Giáo viên chủ nhiệm lớp " + trackingClass.getClassName()
                                        + " (do " + homeroomTeacherName + " chủ nhiệm) nên chỉ có quyền xem, không được viết nhận xét sổ chủ nhiệm."));
            }
        } else {
            // ─── 2. SỔ BỘ MÔN ───
            // Chỉ Giáo viên được phân công dạy ĐÚNG môn học này của lớp mới có quyền nhận xét!
            // GVCN và các Giáo viên bộ môn khác TUYỆT ĐỐI KHÔNG ĐƯỢC can thiệp vào sổ môn của đồng nghiệp.
            List<ClassSubjectAssignment> assignments = assignmentRepository != null
                    ? assignmentRepository.findByTrackingClassId(classId) : List.of();

            ClassSubjectAssignment targetAssignment = null;
            if (assignments != null) {
                targetAssignment = assignments.stream()
                        .filter(a -> a.getSubject() != null && subjectId.equals(a.getSubject().getId()))
                        .findFirst()
                        .orElse(null);
            }

            if (targetAssignment == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(StudentCommentGenerateResponse.fail(
                                "Môn học này chưa được phân công cho giáo viên nào ở lớp " + trackingClass.getClassName() + "."));
            }

            String assignedTeacherId = targetAssignment.getTeacher() != null ? targetAssignment.getTeacher().getId() : null;
            String assignedTeacherName = targetAssignment.getTeacher() != null ? targetAssignment.getTeacher().getFullName() : "chưa rõ";
            String subjectName = targetAssignment.getSubject() != null ? targetAssignment.getSubject().getName() : "bộ môn";
            request.setSubjectName(subjectName);

            boolean isAssignedTeacherOfThisSubject = (assignedTeacherId != null && assignedTeacherId.equals(currentUser.getId()));

            if (!isAssignedTeacherOfThisSubject && !isFullAdmin) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(StudentCommentGenerateResponse.fail(
                                "Bạn không phụ trách môn " + subjectName + " của lớp này (môn do " + assignedTeacherName
                                        + " phụ trách) nên chỉ có quyền xem, tuyệt đối không được nhận xét sổ môn của thầy/cô khác."));
            }
        }

        try {
            StudentCommentGenerateResponse response = aiCommentService.generateComments(request);
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            logger.error("Lỗi khi xử lý sinh nhận xét AI: ", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(StudentCommentGenerateResponse.fail("Đã có lỗi xảy ra trong quá trình sinh nhận xét: " + ex.getMessage()));
        }
    }
}
