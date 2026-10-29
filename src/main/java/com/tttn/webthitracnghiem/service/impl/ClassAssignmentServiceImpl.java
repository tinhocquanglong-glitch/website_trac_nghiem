package com.tttn.webthitracnghiem.service.impl;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.SubjectRepository;
import com.tttn.webthitracnghiem.repository.UserRepository;
import com.tttn.webthitracnghiem.service.IClassAssignmentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ClassAssignmentServiceImpl implements IClassAssignmentService {

    @Autowired
    private ClassSubjectAssignmentRepository assignmentRepository;

    @Autowired
    private StudentTrackingClassRepository classRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ClassSubjectAssignment> findByClassId(Integer classId) {
        return assignmentRepository.findByTrackingClassId(classId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClassSubjectAssignment> findByTeacherId(String teacherId) {
        return assignmentRepository.findByTeacherId(teacherId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClassSubjectAssignment> findBySchoolId(Integer schoolId) {
        return assignmentRepository.findBySchoolId(schoolId);
    }

    @Override
    @Transactional
    public ClassSubjectAssignment assignTeacher(Integer classId, Integer subjectId, String teacherId) {
        StudentTrackingClass trackingClass = classRepository.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lớp học"));
        Subject subject = subjectRepository.findById(subjectId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy môn học"));
        User teacher = userRepository.findById(teacherId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy giáo viên"));

        if (trackingClass.getGrade() != null) {
            Integer schoolId = trackingClass.getSchool() != null ? trackingClass.getSchool().getId() : null;
            List<Subject> validSubjects = subjectRepository.findByGradeAndSchoolOrGlobal(trackingClass.getGrade(), schoolId);
            if (validSubjects != null) {
                boolean isValid = validSubjects.stream().anyMatch(s -> s.getId() != null && s.getId().equals(subjectId));
                if (!isValid) {
                    throw new IllegalArgumentException("Môn học '" + subject.getName() + "' không áp dụng cho Khối " + trackingClass.getGrade() + "!");
                }
            }
        }

        Optional<ClassSubjectAssignment> existing = assignmentRepository
                .findByTrackingClassIdAndSubjectId(classId, subjectId);

        ClassSubjectAssignment assignment;
        if (existing.isPresent()) {
            assignment = existing.get();
            assignment.setTeacher(teacher);
        } else {
            assignment = new ClassSubjectAssignment(trackingClass, subject, teacher);
        }
        return assignmentRepository.save(assignment);
    }

    @Override
    @Transactional
    public int assignTeacherToClasses(List<Integer> classIds, Integer subjectId, String teacherId) {
        if (classIds == null || classIds.isEmpty()) {
            return 0;
        }
        int assigned = 0;
        for (Integer classId : classIds) {
            if (classId != null) {
                assignTeacher(classId, subjectId, teacherId);
                assigned++;
            }
        }
        return assigned;
    }

    @Override
    @Transactional
    public void removeAssignment(Integer assignmentId) {
        assignmentRepository.deleteById(assignmentId);
    }

    @Override
    @Transactional
    public void removeAssignment(Integer classId, Integer subjectId) {
        assignmentRepository.findByTrackingClassIdAndSubjectId(classId, subjectId)
                .ifPresent(assignmentRepository::delete);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isTeacherAssignedToClass(Integer classId, String teacherId) {
        return assignmentRepository.existsByTrackingClassIdAndTeacherId(classId, teacherId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isTeacherAssignedToClassAndSubject(Integer classId, Integer subjectId, String teacherId) {
        return assignmentRepository.existsByTrackingClassIdAndSubjectIdAndTeacherId(classId, subjectId, teacherId);
    }
}
