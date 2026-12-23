package com.tttn.webthitracnghiem.service.impl;

import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.ExamRequest;
import com.tttn.webthitracnghiem.repository.ExamRepository;
import com.tttn.webthitracnghiem.repository.LessonRepository;
import com.tttn.webthitracnghiem.repository.UserRepository;
import com.tttn.webthitracnghiem.service.IExamService;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ExamServiceImpl implements IExamService {
    @Autowired
    private ExamRepository examRepository;
    @Autowired
    private ModelMapper modelMapper;

    @Override
    public Page<Exam> findAll(Pageable pageable) {
        return examRepository.findAllActive(pageable);
    }

    @Override
    public Exam save(ExamRequest examRequest) {
        Exam exam = modelMapper.map(examRequest,Exam.class);
        System.out.println("Đề thi mới lưu : "+exam);
        return examRepository.save(exam);
    }

    @Override
    public List<Exam> findAllBySubject(int id) {
        return examRepository.findAllBySubject(id);
    }

    @Override
    public Iterable<Exam> findAll() {
        return examRepository.findAll();
    }

    @Override
    public List<Exam> getAll() {
        return examRepository.findAll();
    }

    @Override
    public Exam findById(Integer id) {
        return examRepository.findById(id).orElse(null);
    }

    @Override
    public void save(Exam exam) {
        examRepository.save(exam);
    }

    @Override
    public void delete(Exam exam) {
        exam.setStatus(0);
        examRepository.save(exam);
    }

    @Override
    public Page<Exam> findAllBySubject(int id, Pageable pageable) {
        return examRepository.findAllBySubject(id, pageable);
    }

    @Override
    public Page<Exam> findAllByLesson(int id, Pageable pageable) {
        return examRepository.findAllByLesson(id,pageable);
    }

    @Override
    public Page<Exam> findAllByLessonPlanLesson(int id, Pageable pageable) {
        return examRepository.findAllByLessonPlanLesson_Id(id, pageable);
    }

    @Override
    public Page<Exam> findAllByNameExamContainingAndByLessonPlanLesson(int id, String name, Pageable pageable) {
        return examRepository.findByNameExamContainingAndLessonPlanLesson_Id(name, id, pageable);
    }

    @Override
    public Page<Exam> findAllByNameExamContaining(String name, Pageable pageable) {
        return examRepository.findAllByNameExamContaining(name, pageable);
    }

    @Override
    public Page<Exam> findAllByNameExamContainingAndBySubject(int id, String name, Pageable pageable) {
        return examRepository.findAllBySubjectAndNameExamContaining(id,name,pageable);
    }

    @Override
    public Page<Exam> findAllByNameExamContainingAndByLesson(int id, String name, Pageable pageable) {
        return examRepository.findByNameExamContainingAndLesson(id,name,pageable);
    }

    @Override
    public Page<Exam> findByTeacher(String userId, Pageable pageable) {
        return examRepository.findByUsersId(userId, pageable);
    }

    @Override
    public Page<Exam> findByTeacherAndSubject(String userId, int subjectId, Pageable pageable) {
        return examRepository.findByUsersIdAndSubject(userId, subjectId, pageable);
    }

    @Override
    public Page<Exam> findByTeacherAndNameContaining(String userId, String name, Pageable pageable) {
        return examRepository.findByUsersIdAndNameExamContaining(userId, name, pageable);
    }

    @Override
    public Page<Exam> findByTeacherAndSubjectAndNameContaining(String userId, int subjectId, String name, Pageable pageable) {
        return examRepository.findByUsersIdAndSubjectAndNameExamContaining(userId, subjectId, name, pageable);
    }

    @Override
    public Page<Exam> searchExams(String teacherId, String keyword, Integer subjectId, Integer grade, Integer classId, String scoreType, Pageable pageable) {
        return examRepository.searchExams(teacherId, keyword, subjectId, grade, classId, scoreType, pageable);
    }

}
