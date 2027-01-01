package com.tttn.webthitracnghiem.quiz;

import com.tttn.webthitracnghiem.service.FileContentExtractorService;
import com.tttn.webthitracnghiem.service.ai.QuestionGenerationService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import static com.tttn.webthitracnghiem.quiz.QuizData.invalid;

@Service
class QuizAiService {
    private static final int MAX_SOURCE_LENGTH = 35_000;
    private static final int MAX_BATCH = 12;
    private static final Set<String> FILE_TYPES = Set.of("doc", "docx", "pdf", "txt");
    private final QuizAuthorService author;
    private final FileContentExtractorService extractor;
    private final QuestionGenerationService ai;

    QuizAiService(QuizAuthorService author, FileContentExtractorService extractor, QuestionGenerationService ai) {
        this.author = author;
        this.extractor = extractor;
        this.ai = ai;
    }

    record Source(String text, int batchSize) { }
    record Request(Integer subjectId, Integer gradeId, String source, int count, List<String> excluded) { }
    record Preview(List<QuizAuthorService.DraftItem> questions) { }

    Source read(String owner, int subjectId, int gradeId, MultipartFile file) {
        author.aiScope(owner, subjectId, gradeId);
        String filename = file.getOriginalFilename();
        int dot = filename == null ? -1 : filename.lastIndexOf('.');
        if (dot < 0 || !FILE_TYPES.contains(filename.substring(dot + 1).toLowerCase(Locale.ROOT))) {
            throw invalid("Hãy chọn tệp Word, PDF có chữ hoặc TXT.");
        }
        requireAi();
        String text;
        try {
            text = extractor.extractText(file);
        } catch (IllegalArgumentException error) {
            throw invalid(error.getMessage());
        }
        return new Source(usableSource(text), MAX_BATCH);
    }

    Preview generate(String owner, Request input) {
        var scope = author.aiScope(owner, input.subjectId(), input.gradeId());
        if (input.count() < 1 || input.count() > MAX_BATCH) throw invalid("Số câu trong một yêu cầu AI không hợp lệ.");
        String source = usableSource(input.source());
        var exclusions = input.excluded() == null ? List.<String>of() : input.excluded();
        if (exclusions.size() > 40 || exclusions.stream().anyMatch(text -> text == null || text.length() > 4000)) {
            throw invalid("Danh sách câu hỏi hiện tại không hợp lệ.");
        }
        requireAi();
        var seen = new HashSet<String>();
        exclusions.forEach(prompt -> seen.add(promptKey(prompt)));
        var accepted = new ArrayList<QuizAuthorService.DraftItem>();
        try {
            var suggestions = ai.generateQuizQuestions(scope.subject(), scope.grade(), source, input.count(),
                    exclusions.stream().map(text -> text.substring(0, Math.min(text.length(), 400))).toList());
            for (var suggestion : suggestions) {
                if (accepted.size() == input.count()) break;
                if (suggestion == null || !fits(suggestion.title(), 4000)
                        || suggestion.answer() < 1 || suggestion.answer() > 4) continue;
                var choices = Arrays.asList(suggestion.optionA(), suggestion.optionB(), suggestion.optionC(), suggestion.optionD());
                if (choices.stream().anyMatch(choice -> !fits(choice, 1200)) || !distinctChoices(choices)
                        || !seen.add(promptKey(suggestion.title()))) continue;
                accepted.add(new QuizAuthorService.DraftItem(null, suggestion.title().strip(),
                        choices.stream().map(String::strip).toList(), suggestion.answer() - 1, false, true));
            }
        } catch (IllegalStateException error) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI chưa trả được câu hỏi. Hãy thử lại.");
        }
        return new Preview(accepted);
    }

    static boolean distinctChoices(List<String> choices) {
        return choices.stream().map(QuizAiService::key).distinct().count() == choices.size();
    }

    private static String promptKey(String value) {
        return key(value).replaceFirst("[?.!…]+$", "").strip();
    }

    private static String key(String value) {
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replaceAll("(?U)\\s+", " ");
    }

    private void requireAi() {
        if (!ai.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ tạo câu hỏi AI chưa được cấu hình.");
        }
    }

    private static boolean fits(String text, int limit) {
        return text != null && !text.isBlank() && text.strip().length() <= limit;
    }

    private static String usableSource(String input) {
        String source = Objects.toString(input, "").strip();
        if (source.codePoints().noneMatch(Character::isLetterOrDigit)) {
            throw invalid("Không đọc được chữ trong tài liệu. Hãy dùng tệp có thể chọn và sao chép văn bản.");
        }
        if (source.length() > MAX_SOURCE_LENGTH) {
            throw invalid("Nội dung dài quá 35.000 ký tự. Hãy tách phần cần ôn thành một tệp riêng.");
        }
        return source;
    }
}
