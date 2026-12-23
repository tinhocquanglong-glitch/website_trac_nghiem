package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.dto.RankItemDTO;
import com.tttn.webthitracnghiem.model.Result;

import java.util.List;

public interface IResultService {
    List<Result> getTopTen();

    List<RankItemDTO> getRankings(Integer grade, Integer subjectId, Integer limit);

    List<RankItemDTO> getRankings(Integer grade, Integer subjectId, Integer examId, Integer limit);

    List<java.util.Map<String, Object>> getRankExamOptions(Integer grade, Integer subjectId);

    List<Result> findByHistory(String id);

    Object findSum(String id);

    Object findAvg(String id);
    List<Result> findAll();
    Result findById(int id);
}
