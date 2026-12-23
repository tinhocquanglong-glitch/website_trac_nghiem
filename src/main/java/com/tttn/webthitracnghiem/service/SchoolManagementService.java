package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.repository.SchoolRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

/**
 * Xóa mềm trường học cho Quản trị viên (Admin).
 * Khi xóa, trường học được đánh dấu đã xóa (deleted = true, active = false),
 * các môn học riêng do trường tạo được ẩn đi (status = 0),
 * và các tài khoản thuộc trường sẽ bị chặn đăng nhập kèm thông báo rõ ràng.
 */
@Service
public class SchoolManagementService {

    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final StudentTrackingClassRepository classRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public SchoolManagementService(SchoolRepository schoolRepository,
                                   UserRepository userRepository,
                                   StudentTrackingClassRepository classRepository) {
        this.schoolRepository = schoolRepository;
        this.userRepository = userRepository;
        this.classRepository = classRepository;
    }

    @Transactional
    public School deleteSchool(Integer schoolId) {
        if (schoolId == null || schoolId == 1) {
            throw new IllegalArgumentException("Không thể xóa trường Thí sinh tự do mặc định của hệ thống.");
        }

        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy trường học."));
        if ("FREE-001".equals(school.getSchoolCode())) {
            throw new IllegalArgumentException("Không thể xóa trường Thí sinh tự do mặc định của hệ thống.");
        }
        if (school.isDeleted()) {
            return school;
        }

        // 1. Đánh dấu trường đã bị xóa mềm và vô hiệu hóa hoạt động
        school.setDeleted(true);
        school.setActive(false);
        school = schoolRepository.save(school);

        // 2. Ẩn toàn bộ môn học do trường này tạo (status = 0)
        entityManager.createNativeQuery("UPDATE subject SET status = 0 WHERE school_id = :schoolId")
                .setParameter("schoolId", schoolId)
                .executeUpdate();

        // 3. Vô hiệu hóa / ẩn toàn bộ tài khoản nhân sự (giáo viên, admin trường) thuộc trường bị xóa (status = 0)
        entityManager.createNativeQuery("UPDATE user SET status = 0 WHERE school_id = :schoolId")
                .setParameter("schoolId", schoolId)
                .executeUpdate();

        // 4. Vô hiệu hóa / ẩn toàn bộ tài khoản học sinh thuộc các lớp của trường này (status = 0)
        entityManager.createNativeQuery("UPDATE user SET status = 0 WHERE class_id IN (SELECT id FROM student_tracking_class WHERE school_id = :schoolId)")
                .setParameter("schoolId", schoolId)
                .executeUpdate();

        // 5. Ẩn toàn bộ lớp học của trường này (status = 0)
        entityManager.createNativeQuery("UPDATE student_tracking_class SET status = 0 WHERE school_id = :schoolId")
                .setParameter("schoolId", schoolId)
                .executeUpdate();

        return school;
    }
}
