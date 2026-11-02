path = 'src/main/java/com/tttn/webthitracnghiem/controller/ExamController.java'
with open(path, 'r', encoding='utf-8') as f:
    c = f.read()

s1 = '''            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            model.addAttribute("exam", exam);'''
r1 = '''            model.addAttribute("exam", exam);'''

s2 = '''        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Question> questions = getQuestionsForExam(exam, auth);'''
r2 = '''        List<Question> questions = getQuestionsForExam(exam, auth);'''

assert s1 in c, "s1 not found"
assert s2 in c, "s2 not found"

c = c.replace(s1, r1).replace(s2, r2)

with open(path, 'w', encoding='utf-8') as f:
    f.write(c)

print('ExamController.java fixed')
