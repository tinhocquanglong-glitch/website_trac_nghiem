with open('src/main/resources/templates/exam/editExam.html', 'r', encoding='utf-8') as f:
    text = f.read()

start_marker = "$('#sub-question').on('change', function () {"
end_marker = "var questionList;"

idx1 = text.find(start_marker)
idx3 = text.find(end_marker, idx1)
print('idx1:', idx1, 'idx3:', idx3)
print('BLOCK:\n' + text[idx1:idx3])
