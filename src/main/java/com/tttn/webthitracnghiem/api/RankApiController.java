package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.dto.RankItemDTO;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.service.IResultService;
import com.tttn.webthitracnghiem.service.ISubjectService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/rank")
public class RankApiController {

    @Autowired
    private IResultService resultService;

    @Autowired
    private ISubjectService subjectService;

    @GetMapping
    public ResponseEntity<?> getRankings(
            @RequestParam(value = "grade", required = false) Integer grade,
            @RequestParam(value = "subjectId", required = false) Integer subjectId,
            @RequestParam(value = "examId", required = false) Integer examId,
            @RequestParam(value = "limit", required = false, defaultValue = "10") Integer limit) {
        
        List<RankItemDTO> rankings = resultService.getRankings(grade, subjectId, examId, limit);
        
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("grade", grade);
        response.put("subjectId", subjectId);
        response.put("examId", examId);
        response.put("count", rankings.size());
        response.put("data", rankings);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/filters")
    public ResponseEntity<?> getRankFilters(
            @RequestParam(value = "grade", required = false) Integer grade,
            @RequestParam(value = "subjectId", required = false) Integer subjectId) {
        List<Subject> allSubjects = subjectService.getAll();
        List<Map<String, Object>> subjectOptions = new ArrayList<>();
        if (allSubjects != null) {
            for (Subject s : allSubjects) {
                Map<String, Object> item = new HashMap<>();
                item.put("id", s.getId());
                item.put("name", s.getName());
                subjectOptions.add(item);
            }
        }

        List<Integer> grades = Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        List<Map<String, Object>> examOptions = resultService.getRankExamOptions(grade, subjectId);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("grades", grades);
        response.put("subjects", subjectOptions);
        response.put("exams", examOptions);

        return ResponseEntity.ok(response);
    }
}
