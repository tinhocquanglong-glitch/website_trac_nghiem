package com.tttn.webthitracnghiem.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.service.AiQuestionExcelExporter;
import com.tttn.webthitracnghiem.service.ISubjectService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class QuestionControllerAiExportTest {

    private MockMvc mockMvc;

    @Mock
    private ISubjectService subjectService;

    @Mock
    private com.tttn.webthitracnghiem.service.IExamService examService;

    @Spy
    private AiQuestionExcelExporter aiQuestionExcelExporter = new AiQuestionExcelExporter();

    @InjectMocks
    private QuestionController questionController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(questionController).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "gv_toan", "Demo@123456", List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))
                )
        );
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("API xuất Excel câu hỏi AI trả về 200, Content-Type spreadsheet và header attachment")
    void shouldExportAiQuestionsToExcelSuccessfully() throws Exception {
        SaveAiQuestionsRequest request = new SaveAiQuestionsRequest();
        request.setSubjectName("Toán học");
        request.setSubjectId(1);

        List<SaveAiQuestionsRequest.QuestionItem> items = new ArrayList<>();
        SaveAiQuestionsRequest.QuestionItem item = new SaveAiQuestionsRequest.QuestionItem();
        item.setTitle("1 + 1 bằng mấy?");
        item.setOptionA("2");
        item.setOptionB("3");
        item.setOptionC("4");
        item.setOptionD("5");
        item.setAns(1);
        item.setLevel(1);
        items.add(item);
        request.setQuestions(items);

        mockMvc.perform(post("/question/ai-generate-from-file/export-excel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().exists("Content-Disposition"));
    }

    @Test
    @DisplayName("API xuất Excel tự động lấy tên môn học từ database nếu request chỉ có subjectId")
    void shouldFallbackToSubjectServiceWhenSubjectNameIsMissing() throws Exception {
        Subject math = new Subject();
        math.setId(1);
        math.setName("Toán học");
        when(subjectService.findById(1)).thenReturn(math);

        SaveAiQuestionsRequest request = new SaveAiQuestionsRequest();
        request.setSubjectId(1);

        List<SaveAiQuestionsRequest.QuestionItem> items = new ArrayList<>();
        SaveAiQuestionsRequest.QuestionItem item = new SaveAiQuestionsRequest.QuestionItem();
        item.setTitle("Tam giác đều có mấy cạnh bằng nhau?");
        item.setOptionA("1");
        item.setOptionB("2");
        item.setOptionC("3");
        item.setOptionD("4");
        item.setAns(3);
        item.setLevel(1);
        items.add(item);
        request.setQuestions(items);

        mockMvc.perform(post("/question/ai-generate-from-file/export-excel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("Toan_hoc-1_cau_hoi.xlsx")));
    }

    @Test
    @DisplayName("API xuất Excel trả về Bad Request 400 nếu danh sách câu hỏi rỗng")
    void shouldReturnBadRequestWhenQuestionsListIsEmpty() throws Exception {
        SaveAiQuestionsRequest request = new SaveAiQuestionsRequest();
        request.setSubjectName("Toán học");
        request.setQuestions(List.of());

        mockMvc.perform(post("/question/ai-generate-from-file/export-excel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
