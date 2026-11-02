path = r"d:\thuctap\TechByte\GiaoViec\hotrodoan\website_trac_nghiem\src\test\java\com\tttn\webthitracnghiem\controller\StudentTrackingTemplateTest.java"
with open(path, "r", encoding="utf-8") as f:
    content = f.read()

old_target = """                .contains("/student-tracking/classes/1?semester=1&amp;month=11&amp;subjectId=5")
                .doesNotContain("name=\\"rows[0].attendanceStatus\\" aria-label")
                .doesNotContain("aria-label=\\"Họ và tên\\"");"""

new_target = """                .contains("/student-tracking/classes/1?semester=1&amp;month=11&amp;subjectId=5")
                .contains("name=\\"rows[0].attendanceStatus\\" aria-label")
                .doesNotContain("aria-label=\\"Họ và tên\\"");"""

if old_target in content:
    content = content.replace(old_target, new_target)
    print("Replaced directly")
else:
    content = content.replace(old_target.replace("\r\n", "\n"), new_target.replace("\r\n", "\n"))
    print("Replaced with LF")

with open(path, "w", encoding="utf-8") as f:
    f.write(content)
print("Saved StudentTrackingTemplateTest.java")
