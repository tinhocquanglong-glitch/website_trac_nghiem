import re

path = 'src/main/resources/templates/exam/editExam.html'
with open(path, 'r', encoding='utf-8') as f:
    content = f.read()

# 1. Update sub-question and sub-class selects
sub_selects_old = '''                                <select id="sub-question" class="btn dropdown-toggle" data-toggle="dropdown"
                                        style="background-color: #14c4ff" onchange="getSubClass()">
                                    <option value="" selected>--Chọn môn--</option>
                                    <th:block class="dropdown-menu" th:each="sub : ${subjects}">
                                        <option class="dropdown-item" th:value="${sub.id}"
                                                th:text="${sub.name}"></option>
                                    </th:block>
                                </select>
                                <select id="sub-class" class="btn dropdown-toggle" data-toggle="dropdown"
                                        style="background-color: #14c4ff" onchange="getSubChapter()">
                                    <option value="" id="sub-default">--Chọn lớp--</option>
                                    <th:block th:each="classOJ : ${classes}">
                                        <option class="dropdown-item" th:value="${classOJ.id}"
                                                th:text="${classOJ.nameClass}"
                                                th:selected="${classOJ.id == exam.lesson.chapter.subjectClasses.subject.id}"></option>
                                    </th:block>
                                </select>'''

sub_selects_new = '''                                <select id="sub-question" class="btn dropdown-toggle" data-toggle="dropdown"
                                        style="background-color: #14c4ff" onchange="getSubClass()">
                                    <option value="">--Chọn môn--</option>
                                    <th:block class="dropdown-menu" th:each="sub : ${subjects}">
                                        <option class="dropdown-item" th:value="${sub.id}"
                                                th:text="${sub.name}"
                                                th:selected="${exam.lesson != null && exam.lesson.chapter != null && exam.lesson.chapter.subjectClasses != null && exam.lesson.chapter.subjectClasses.subject != null && sub.id == exam.lesson.chapter.subjectClasses.subject.id}"></option>
                                    </th:block>
                                </select>
                                <select id="sub-class" class="btn dropdown-toggle" data-toggle="dropdown"
                                        style="background-color: #14c4ff" onchange="getSubChapter()">
                                    <option value="" id="sub-default">--Chọn lớp--</option>
                                    <th:block th:each="classOJ : ${classes}">
                                        <option class="dropdown-item" th:value="${classOJ.id}"
                                                th:text="${classOJ.displayName != null ? classOJ.displayName : classOJ.nameClass}"
                                                th:selected="${exam.lesson != null && exam.lesson.chapter != null && exam.lesson.chapter.subjectClasses != null && exam.lesson.chapter.subjectClasses.classes != null && classOJ.id == exam.lesson.chapter.subjectClasses.classes.id}"></option>
                                    </th:block>
                                </select>'''

assert sub_selects_old in content, "sub_selects_old not found"
content = content.replace(sub_selects_old, sub_selects_new)

# 2. Update table rows
row_old_pattern = re.compile(
    r'<tr th:each="question ,i: \$\{questions\}">\s*'
    r'<td th:text="\$\{i\.count\}"></td>\s*'
    r'<td th:utext="\$\{question\.title\}"></td>\s*'
    r'<td th:text="[^"]+"></td>\s*'
    r'<td th:text="[^"]+"></td>\s*'
    r'<td th:text="[^"]+"></td>\s*'
    r'<td style="display:none;" th:text="[^"]+"></td>\s*'
    r'<td th:text="\$\{question\.optionA\}"></td>\s*'
    r'<td th:text="\$\{question\.optionB\}"></td>\s*'
    r'<td th:text="\$\{question\.optionC\}"></td>\s*'
    r'<td th:text="\$\{question\.optionD\}"></td>\s*'
    r'<td th:text="\$\{question\.ans\}"></td>\s*'
    r'<td class="text-center">\s*'
    r'<div class="justify-content-center">\s*'
    r'<input type="checkbox" name="A" class="check"\s*'
    r'th:value="\$\{question\.quesId\}" th:field="\*\{questions\}">\s*'
    r'<label class="form-check-label" th:value="\$\{question\.quesId\}"></label>\s*'
    r'<div th:if="\$\{#fields\.hasErrors\(\'questions\'\)\}" th:errors="\*\{questions\}"\s*'
    r'style="color: red"></div>\s*'
    r'</div>\s*'
    r'</td>\s*'
    r'</tr>',
    re.DOTALL
)

row_new = '''<tr th:each="question ,i: ${questions}"
                                    th:data-subject-id="${question.effectiveSubject != null ? question.effectiveSubject.id : ''}"
                                    th:data-class-id="${question.effectiveClasses != null ? question.effectiveClasses.id : ''}"
                                    th:data-chapter-id="${question.effectiveChapterId != null ? question.effectiveChapterId : ''}"
                                    th:data-lesson-id="${question.effectiveLessonId != null ? question.effectiveLessonId : ''}"
                                    th:data-ques-id="${question.quesId}">
                                    <td th:text="${i.count}"></td>
                                    <td th:utext="${question.title}"></td>
                                    <td th:text="${question.effectiveSubjectName}"></td>
                                    <td th:text="${question.effectiveClasses != null ? question.effectiveClassesDisplayName : 'Áp dụng chung'}"></td>
                                    <td th:text="${question.effectiveLessonName != '' ? question.effectiveLessonName : 'Ngân hàng câu hỏi'}"></td>
                                    <td style="display:none;" th:text="${question.effectiveChapterId != null ? question.effectiveChapterId : ''}"></td>
                                    <td th:text="${question.optionA}"></td>
                                    <td th:text="${question.optionB}"></td>
                                    <td th:text="${question.optionC}"></td>
                                    <td th:text="${question.optionD}"></td>
                                    <td th:text="${question.ans}"></td>
                                    <td class="text-center">
                                        <div class="justify-content-center">
                                            <input type="checkbox" name="questions" class="check question-selection"
                                                   th:value="${question.quesId}"
                                                   th:checked="${selectedQuestionIds != null ? selectedQuestionIds.contains(question.quesId) : (exam.questions != null && #lists.contains(exam.questions.![quesId], question.quesId))}">
                                            <label class="form-check-label" th:text="${question.quesId}"></label>
                                            <div th:if="${#fields.hasErrors('questions')}" th:errors="*{questions}"
                                                 style="color: red"></div>
                                        </div>
                                    </td>
                                </tr>'''

content, count = row_old_pattern.subn(row_new, content)
assert count == 1, f"row_old_pattern matched {count} times"

# 3. Add back button in wrapFormQuestion
btn_old = '''                            <div class="text-center">
                                <button type="button" id="saveExam" class="btn m-2" style="background-color: #3bceff">
                                    Cập
                                    nhập
                                </button>
                                <a href="/exam/list" class="btn btn-secondary m-2"
                                   style="background-color: #3bceff">Hủy</a>
                            </div>'''

btn_new = '''                            <div class="text-center">
                                <button type="button" id="saveExam" class="btn m-2" style="background-color: #3bceff">
                                    Cập nhật đề thi
                                </button>
                                <button type="button" onclick="displayFormExam()" class="btn btn-outline-info m-2">
                                    Quay lại thông tin đề
                                </button>
                                <a href="/exam/list" class="btn btn-secondary m-2">Hủy</a>
                            </div>'''

assert btn_old in content, "btn_old not found"
content = content.replace(btn_old, btn_new)

# 4. Replace filter script logic using exact start/end markers
start_marker = "$('#sub-question').on('change', function () {"
end_marker = "var questionList;"

idx1 = content.find(start_marker)
idx3 = content.find(end_marker, idx1)
assert idx1 != -1 and idx3 != -1, "Filter script markers not found"

filter_new = '''$.fn.dataTable.ext.search.push(function (settings, data, dataIndex) {
        if (settings.nTable.id !== 'questForm') {
            return true;
        }
        var row = settings.aoData && settings.aoData[dataIndex] ? settings.aoData[dataIndex].nTr : null;
        if (!row) return true;

        var selSub = $('#sub-question').val();
        var selClass = $('#sub-class').val();
        var selChap = $('#sub-chapter').val();
        var selLesson = $('#sub-lesson').val();

        var rowSub = row.getAttribute('data-subject-id');
        var rowClass = row.getAttribute('data-class-id');
        var rowChap = row.getAttribute('data-chapter-id');
        var rowLesson = row.getAttribute('data-lesson-id');
        var checkbox = row.querySelector('input[type="checkbox"]');
        var isChecked = checkbox ? checkbox.checked : false;

        // If the question is currently selected/checked in the exam, always keep it visible
        if (isChecked) {
            return true;
        }

        // 1. Filter by Subject
        if (selSub && selSub !== '') {
            if (!rowSub || String(rowSub) !== String(selSub)) {
                return false;
            }
        }

        // 2. Filter by Class / Grade
        if (selClass && selClass !== '') {
            if (rowClass && rowClass !== '' && String(rowClass) !== String(selClass)) {
                return false;
            }
        }

        // 3. Filter by Chapter
        if (selChap && selChap !== '') {
            if (!rowChap || String(rowChap) !== String(selChap)) {
                return false;
            }
        }

        // 4. Filter by Lesson
        if (selLesson && selLesson !== '') {
            if (!rowLesson || String(rowLesson) !== String(selLesson)) {
                return false;
            }
        }

        return true;
    });

    function a() {
        document.getElementById('forms1').submit();
    }

    function displayFormExam() {
        document.getElementById("wrapFormExam").style.display = "block";
        document.getElementById("wrapFormQuestion").style.display = "none";
        document.getElementById("de").innerText = "Sửa đề thi";
    }

    displayFormExam();

    $('#sub-question').on('change', function () {
        getSubClass();
        table.draw();
    });
    $('#sub-class').on('change', function () {
        getSubChapter();
        table.draw();
    });
    $('#sub-chapter').on('change', function () {
        getSubLesson();
        table.draw();
    });
    $('#sub-lesson').on('change', function () {
        table.draw();
    });

    function displayFormQuestion() {
        var examSubId = $("#subject").val();
        if (examSubId) {
            $("#sub-question").val(examSubId);
        }
        var examClassId = $("#class").val();
        if (examClassId) {
            $("#sub-class").val(examClassId);
        }
        document.getElementById("de").innerText = "Bước 2: Sửa câu hỏi đề thi!";
        document.getElementById("wrapFormExam").style.display = "none";
        document.getElementById("wrapFormQuestion").style.display = "block";
        table.draw();
        getSubChapter();
    }

    '''

content = content[:idx1] + filter_new + content[idx3:]

# 5. Patch getSubClass, getSubChapter, getSubLesson, getQuestion
get_sub_class_old = '''    function getSubClass() {
        var subId = $("#sub-question").val();
        $('#sub-class').find('option:not(:first)').remove();
        $("#sub-chapter").find('option:not(:first)').remove();
        $("#sub-lesson").find('option:not(:first)').remove();
        document.getElementById("default").selected = true;
        document.getElementById("sub-chapter-default").selected = true;
        document.getElementById("sub-lesson-default").selected = true;
        $.ajax({
            type: 'GET',
            url: '/api/class/' + subId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                for (let i = 0; i < response.length; i++) {
                    var x = document.getElementById("sub-class");
                    var option = document.createElement("option");
                    option.text = response[i].nameClass;
                    option.value = response[i].id;
                    option.setAttribute("class", "dropdown-item");
                    x.add(option);
                }
            }
        });
    }'''

get_sub_class_new = '''    function getSubClass() {
        var subId = $("#sub-question").val();
        $('#sub-class').find('option:not(:first)').remove();
        $("#sub-chapter").find('option:not(:first)').remove();
        $("#sub-lesson").find('option:not(:first)').remove();
        var subDef = document.getElementById("sub-default");
        if (subDef) subDef.selected = true;
        var chapDef = document.getElementById("sub-chapter-default");
        if (chapDef) chapDef.selected = true;
        var lesDef = document.getElementById("sub-lesson-default");
        if (lesDef) lesDef.selected = true;
        if (!subId) {
            table.draw();
            return;
        }
        $.ajax({
            type: 'GET',
            url: '/api/class/' + subId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                for (let i = 0; i < response.length; i++) {
                    var x = document.getElementById("sub-class");
                    var option = document.createElement("option");
                    option.text = response[i].displayName || response[i].nameClass;
                    option.value = response[i].id;
                    option.setAttribute("class", "dropdown-item");
                    x.add(option);
                }
                table.draw();
            }
        });
    }'''

assert get_sub_class_old in content, "get_sub_class_old not found"
content = content.replace(get_sub_class_old, get_sub_class_new)

# Patch getSubChapter
get_sub_chap_old = '''    function getSubChapter() {
        var subId = $("#sub-question").val();
        var classId = $("#sub-class").val();
        $('#sub-chapter').find('option:not(:first)').remove();
        $('#sub-lesson').find('option:not(:first)').remove();
        document.getElementById("sub-chapter-default").selected = true;
        document.getElementById("sub-lesson-default").selected = true;
        $.ajax({
            type: 'GET',
            url: '/api/chapter/' + subId + '/' + classId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                questions = [];
                var x = document.getElementById("sub-chapter");
                for (let i = 0; i < response.length; i++) {
                    var option = document.createElement("option");
                    option.text = 'Chủ đề ' + (i + 1);
                    option.value = response[i].id;
                    x.add(option);
                    // response[i].lessons.sort(function (it1, it2) {
                    //     let a = it1.serial;
                    //     let b = it2.serial;
                    //     return a === b ? 0 : a > b ? 1 : -1;
                    // });
                    for (let j = 0; j < response[i].lessons.length; j++) {
                        questions = questions.concat(response[i].lessons[j].questions);
                    }
                }
                customQuestion();
            }
        });
    }'''

get_sub_chap_new = '''    function getSubChapter() {
        var subId = $("#sub-question").val();
        var classId = $("#sub-class").val();
        $('#sub-chapter').find('option:not(:first)').remove();
        $('#sub-lesson').find('option:not(:first)').remove();
        var chapDef = document.getElementById("sub-chapter-default");
        if (chapDef) chapDef.selected = true;
        var lesDef = document.getElementById("sub-lesson-default");
        if (lesDef) lesDef.selected = true;
        if (!subId || !classId) {
            table.draw();
            return;
        }
        $.ajax({
            type: 'GET',
            url: '/api/chapter/' + subId + '/' + classId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                questions = [];
                var x = document.getElementById("sub-chapter");
                for (let i = 0; i < response.length; i++) {
                    var option = document.createElement("option");
                    option.text = response[i].chapterName || ('Chủ đề ' + (i + 1));
                    option.value = response[i].id;
                    x.add(option);
                    if (response[i].lessons) {
                        for (let j = 0; j < response[i].lessons.length; j++) {
                            if (response[i].lessons[j].questions) {
                                questions = questions.concat(response[i].lessons[j].questions);
                            }
                        }
                    }
                }
                table.draw();
                customQuestion();
            }
        });
    }'''

assert get_sub_chap_old in content, "get_sub_chap_old not found"
content = content.replace(get_sub_chap_old, get_sub_chap_new)

# Patch getSubLesson
get_sub_les_old = '''    function getSubLesson() {
        var chapId = $("#sub-chapter").val();
        $('#sub-lesson').find('option:not(:first)').remove();
        document.getElementById("sub-lesson-default").selected = true;
        $.ajax({
            type: 'GET',
            url: '/api/lesson/' + chapId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                questions = [];
                var x = document.getElementById("sub-lesson");
                for (let i = 0; i < response.length; i++) {
                    var option = document.createElement("option");
                    option.text = response[i].nameLesson;
                    option.value = response[i].id;
                    x.add(option);
                    questions = questions.concat(response[i].questions);
                }
                customQuestion();
            }
        });
    }'''

get_sub_les_new = '''    function getSubLesson() {
        var chapId = $("#sub-chapter").val();
        $('#sub-lesson').find('option:not(:first)').remove();
        var lesDef = document.getElementById("sub-lesson-default");
        if (lesDef) lesDef.selected = true;
        if (!chapId) {
            table.draw();
            return;
        }
        $.ajax({
            type: 'GET',
            url: '/api/lesson/' + chapId,
            enctype: 'application/json',
            dataType: 'json',
            processData: false,
            cache: false,
            contentType: false,
            error: function (error) {
            },
            success: function (response) {
                questions = [];
                var x = document.getElementById("sub-lesson");
                for (let i = 0; i < response.length; i++) {
                    var option = document.createElement("option");
                    option.text = response[i].nameLesson;
                    option.value = response[i].id;
                    x.add(option);
                    if (response[i].questions) {
                        questions = questions.concat(response[i].questions);
                    }
                }
                table.draw();
                customQuestion();
            }
        });
    }'''

assert get_sub_les_old in content, "get_sub_les_old not found"
content = content.replace(get_sub_les_old, get_sub_les_new)

# Patch getQuestion
get_ques_old = '''    function getQuestion() {
        var id = $("#sub-lesson").val();
        if (id === '') {
            getSubLesson();
        } else {
            $.ajax({
                type: 'GET',
                url: '/api/question/' + id,
                enctype: 'application/json',
                dataType: 'json',
                processData: false,
                cache: false,
                contentType: false,
                error: function (error) {
                },
                success: function (response) {
                    questions = response;
                    customQuestion();
                }
            });
        }
    }'''

get_ques_new = '''    function getQuestion() {
        var id = $("#sub-lesson").val();
        if (id === '') {
            getSubLesson();
        } else {
            table.draw();
            $.ajax({
                type: 'GET',
                url: '/api/question/' + id,
                enctype: 'application/json',
                dataType: 'json',
                processData: false,
                cache: false,
                contentType: false,
                error: function (error) {
                },
                success: function (response) {
                    questions = response;
                    customQuestion();
                }
            });
        }
    }'''

assert get_ques_old in content, "get_ques_old not found"
content = content.replace(get_ques_old, get_ques_new)

with open(path, 'w', encoding='utf-8') as f:
    f.write(content)
print("editExam.html patched successfully!")
