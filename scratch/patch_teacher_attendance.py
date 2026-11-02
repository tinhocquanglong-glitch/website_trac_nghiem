import os

# 1. Update StudentTrackingService.java
service_path = r"d:\thuctap\TechByte\GiaoViec\hotrodoan\website_trac_nghiem\src\main\java\com\tttn\webthitracnghiem\service\StudentTrackingService.java"
with open(service_path, "r", encoding="utf-8") as f:
    s_content = f.read()

old_get_attendance = """            if (!homeroomBook) {
                StudentMonthlyRecord homeroomRecord = homeroomRecords.get(student.getId());
                row.setAttendanceStatus(homeroomRecord == null ? null : homeroomRecord.getAttendanceStatus());
                row.setAttendanceDates(homeroomRecord == null ? null : homeroomRecord.getAttendanceDates());
            }"""

new_get_attendance = """            if (!homeroomBook) {
                StudentMonthlyRecord homeroomRecord = homeroomRecords.get(student.getId());
                if (row.getAttendanceStatus() == null || row.getAttendanceStatus() == AttendanceStatus.NONE) {
                    if (homeroomRecord != null && homeroomRecord.getAttendanceStatus() != null) {
                        row.setAttendanceStatus(homeroomRecord.getAttendanceStatus());
                    }
                }
                if (row.getAttendanceDates() == null || row.getAttendanceDates().isBlank()) {
                    if (homeroomRecord != null && homeroomRecord.getAttendanceDates() != null) {
                        row.setAttendanceDates(homeroomRecord.getAttendanceDates());
                    }
                }
            }"""

old_save_attendance = "copyRowToRecord(row, record, homeroomBook);"
new_save_attendance = "copyRowToRecord(row, record, true);"

s_content = s_content.replace(old_get_attendance.replace("\r\n", "\n"), new_get_attendance.replace("\r\n", "\n"))
s_content = s_content.replace(old_get_attendance, new_get_attendance)
s_content = s_content.replace(old_save_attendance, new_save_attendance)

with open(service_path, "w", encoding="utf-8") as f:
    f.write(s_content)
print("Updated StudentTrackingService.java successfully")

# 2. Update sheet.html
sheet_path = r"d:\thuctap\TechByte\GiaoViec\hotrodoan\website_trac_nghiem\src\main\resources\templates\student-tracking\sheet.html"
with open(sheet_path, "r", encoding="utf-8") as f:
    h_content = f.read()

# Replace attendance status
h_content = h_content.replace('select th:if="${editRoster and canEdit}" th:name="|rows[${stat.index}].attendanceStatus|"',
                              'select th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceStatus|"')

# Replace attendance dates
h_content = h_content.replace('input th:if="${editRoster and canEdit}" th:name="|rows[${stat.index}].attendanceDates|"',
                              'input th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceDates|"')

# Replace th:unless for status & dates
# In cell-status:
old_status_block = """                                <td class="cell-status">
                                    <select th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceStatus|" aria-label="Điểm danh">
                                        <option th:each="status : ${attendanceStatuses}" th:value="${status}" th:text="${status.displayName}"
                                                th:selected="${status == row.attendanceStatus or (row.attendanceStatus == null and status.name() == 'NONE')}"></option>
                                    </select>
                                    <th:block th:unless="${editRoster and canEdit}">"""

new_status_block = """                                <td class="cell-status">
                                    <select th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceStatus|" aria-label="Điểm danh">
                                        <option th:each="status : ${attendanceStatuses}" th:value="${status}" th:text="${status.displayName}"
                                                th:selected="${status == row.attendanceStatus or (row.attendanceStatus == null and status.name() == 'NONE')}"></option>
                                    </select>
                                    <th:block th:unless="${canEdit}">"""

h_content = h_content.replace(old_status_block.replace("\r\n", "\n"), new_status_block.replace("\r\n", "\n"))
h_content = h_content.replace(old_status_block, new_status_block)

old_days_block = """                                <td class="cell-days">
                                    <input th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceDates|" th:value="${row.attendanceDates}"
                                           maxlength="500" placeholder="Ghi chú tùy ý" aria-label="Ghi chú số ngày">
                                    <th:block th:unless="${editRoster and canEdit}">"""

new_days_block = """                                <td class="cell-days">
                                    <input th:if="${canEdit}" th:name="|rows[${stat.index}].attendanceDates|" th:value="${row.attendanceDates}"
                                           maxlength="500" placeholder="Ghi chú tùy ý" aria-label="Ghi chú số ngày">
                                    <th:block th:unless="${canEdit}">"""

h_content = h_content.replace(old_days_block.replace("\r\n", "\n"), new_days_block.replace("\r\n", "\n"))
h_content = h_content.replace(old_days_block, new_days_block)

with open(sheet_path, "w", encoding="utf-8") as f:
    f.write(h_content)
print("Updated sheet.html successfully")

# 3. Update StudentTrackingServiceTest.java
test_path = r"d:\thuctap\TechByte\GiaoViec\hotrodoan\website_trac_nghiem\src\test\java\com\tttn\webthitracnghiem\service\StudentTrackingServiceTest.java"
with open(test_path, "r", encoding="utf-8") as f:
    t_content = f.read()

old_test_assert = "assertThat(saved.getAttendanceStatus()).isNull();"
new_test_assert = "assertThat(saved.getAttendanceStatus()).isEqualTo(AttendanceStatus.ABSENT);"

t_content = t_content.replace(old_test_assert, new_test_assert)

with open(test_path, "w", encoding="utf-8") as f:
    f.write(t_content)
print("Updated StudentTrackingServiceTest.java successfully")
