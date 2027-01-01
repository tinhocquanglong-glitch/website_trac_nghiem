package com.tttn.webthitracnghiem.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

final class QuizData {
    private static final ObjectMapper JSON = new ObjectMapper();

    private QuizData() { }

    record Item(Integer bankId, String prompt, List<String> choices, int correct, String image, boolean aiGenerated) { }
    record Group(int id, String label, long roster) { }
    record Answer(int index, int choice, long when, long elapsed, boolean correct, int points, Long finalizedAt) {
        long finalTime() { return finalizedAt == null ? when : finalizedAt; }
    }
    record Guest(String name, Integer classId) { }
    record Identity(String username, String browserKey) {
        String key() { return username == null ? "g:" + browserKey : "u:" + username; }
        boolean guest() { return username == null; }
    }

    static List<Item> items(String value) { return decode(value, new TypeReference<List<Item>>() { }); }
    static List<Group> groups(String value) { return decode(value, new TypeReference<List<Group>>() { }); }
    static List<Answer> answers(String value) { return decode(value, new TypeReference<List<Answer>>() { }); }

    static String encode(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Could not serialize quiz", error);
        }
    }

    private static <T> T decode(String value, TypeReference<T> type) {
        try {
            return JSON.readValue(value, type);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Could not read stored quiz", error);
        }
    }

    static ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    static ResponseStatusException missing(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
    static ResponseStatusException forbidden(String message) { return new ResponseStatusException(HttpStatus.FORBIDDEN, message); }

    static String required(String value, int limit, String label) {
        String text = value == null ? "" : value.trim();
        if (text.isBlank() || text.length() > limit) throw invalid(label + " cần từ 1 đến " + limit + " ký tự.");
        return text;
    }

    static int positive(Integer id, String label) {
        if (id == null || id <= 0) throw invalid("Hãy chọn " + label + ".");
        return id;
    }
}
