path = 'src/test/java/com/tttn/webthitracnghiem/controller/ExamTemplateTest.java'
with open(path, 'r', encoding='utf-8') as f:
    c = f.read()

new_test = '''
    @Test
    void editExamTemplateHasProperScopeDataAttributesAndFiltering() throws Exception {
        String legacyTemplate = Files.readString(
                Path.of("src/main/resources/templates/exam/editExam.html"),
                StandardCharsets.UTF_8);

        assertThat(legacyTemplate)
                .contains("th:data-subject-id")
                .contains("th:data-class-id")
                .contains("question.effectiveSubjectName")
                .contains("question.effectiveClassesDisplayName")
                .contains("$.fn.dataTable.ext.search.push")
                .contains("selectedQuestionIds");
    }
}'''

c = c[:c.rfind('}')] + new_test

with open(path, 'w', encoding='utf-8') as f:
    f.write(c)

print('ExamTemplateTest.java updated')
