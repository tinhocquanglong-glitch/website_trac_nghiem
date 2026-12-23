package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Question;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface IQuestionService {
    Page<Question> findAll(Pageable pageable);

    Iterable<Question> findAll();
    List<Question> findAllWithContext();
    List<Question> getAll();

    Question findById(Integer id);

    Page<Question> findBySubjectAndTitle(int subjectId, String title, Pageable pageable);

    void save(Question question);

    void delete(Question question);
    void deleteByIds(List<Integer> questionIds);

    List<Exam> findActiveExamsWithResults(Integer questionId);
    Map<Integer, List<Exam>> findActiveExamsWithResultsForQuestions(List<Integer> questionIds);

    Page<Question> findAllByExams(int id, Pageable pageable);

    Page<Question> findAllByTitleContaining(String title, Pageable pageable);

    Page<Question> findAllBySubject(Optional<Integer> id, Pageable pageable);
    List<Question> findByLessonId(int id);
    List<Question> findByLessonPlanLessonId(int id);
    List<Question> findByExam(int examId);
    List<Question> findBySubAndClass(int subId, int classId);
    List<Question> findBySub(int subId);

    // School-scoped queries for teachers
    Page<Question> findAllBySubjectAndSchool(Optional<Integer> subjectId, int schoolId, Pageable pageable);
    Page<Question> findAllBySchool(int schoolId, Pageable pageable);
    Page<Question> findAllByTitleContainingAndSchool(String title, int schoolId, Pageable pageable);
    Page<Question> findBySubjectAndTitleAndSchool(int subjectId, String title, int schoolId, Pageable pageable);

    Page<Question> findByFilters(Integer subjectId, Integer classId, Integer chapterId, String title, Pageable pageable);

    Page<Question> findByFiltersAndSchool(Integer subjectId, Integer classId, Integer chapterId, String title,
                                          int schoolId, Pageable pageable);

    Page<Question> findByFiltersAndAuthor(Integer subjectId, Integer classId, Integer chapterId, String title,
                                          String authorId, Pageable pageable);
}
