(() => {
    const {get, node, action, request, alertAt, math, option, letter, modeLabel} = ClassroomQuiz;
    const base = get('manage').dataset.base;
    const api = base + '/manage/api';
    const editor = get('editor');
    const form = get('draft-form');
    const subject = form.elements.subjectId;
    const grade = form.elements.gradeId;
    const manualCount = get('manual-count');
    const opener = get('open-form');
    const bankForm = get('bank-search');
    const aiDialog = get('ai');
    const aiForm = get('ai-form');
    const aiResults = get('ai-results');
    let aiDraft = [], aiSource, aiBatchSize, aiBusy = false, aiRun = 0;
    const bankSelection = new Map();
    let dashboard, draftId, questions, savedSignature, previousScope, launchingDraft, selectedQuiz;
    let bankPage, searchSequence = 0, editSequence = 0, previewIndex = 0, showAnswer = false, saving = false;

    function error(message) {
        alertAt(get('error'), message);
        if (message) get('error').scrollIntoView({block: 'nearest'});
    }

    get('manage').querySelectorAll('[data-close]').forEach(button =>
        button.addEventListener('click', () => button.closest('dialog').close()));

    async function load() {
        dashboard = await request(api);
        get('drafts').replaceChildren(...dashboard.quizzes.map(quiz => {
            const card = node('article', undefined, 'quiz-panel quiz-row');
            const summary = node('div');
            const name = dashboard.subjects.find(item => item.id === quiz.subjectId)?.label;
            const level = dashboard.grades.find(item => item.id === quiz.gradeId)?.label;
            summary.append(node('strong', quiz.title), node('p',
                [name, level, modeLabel(quiz.mode || 'LIVE'), quiz.count + ' câu', quiz.questionSeconds + ' giây/câu']
                    .filter(Boolean).join(' · '), 'quiz-subtle'));
            const buttons = node('div', undefined, 'quiz-actions');
            buttons.append(action('Chỉnh sửa', () => edit(quiz.id)));
            const launch = action('Mở lượt', () => openDialog(quiz), false);
            launch.disabled = quiz.count === 0;
            buttons.append(launch);
            card.append(summary, buttons);
            return card;
        }));
        if (!dashboard.quizzes.length) get('drafts').append(node('p', 'Chưa có Quiz. Tạo Quiz để bắt đầu.', 'quiz-subtle'));
        get('history').replaceChildren(...dashboard.rounds.map(round => {
            const row = node('div', undefined, 'quiz-row quiz-history-row');
            const link = node('a', round.title + ' · ' + round.code);
            link.href = base + '/manage/room/' + round.code;
            const status = {WAITING: 'Phòng chờ', RUNNING: 'Đang mở', CLOSED: 'Đã đóng'}[round.phase];
            row.append(link, node('span', modeLabel(round.mode) + ' · ' + status, 'quiz-subtle'));
            return row;
        }));
        if (!dashboard.rounds.length) get('history').append(node('p', 'Chưa có lượt nào.', 'quiz-subtle'));
        get('create').disabled = false;
    }

    function draftPayload() {
        return {
            id: draftId, title: form.elements.title.value, subjectId: Number(subject.value),
            gradeId: Number(grade.value), mode: form.elements.mode.value, questions,
            questionSeconds: Number(form.elements.questionSeconds.value)
        };
    }

    function canLeaveEditor() {
        return !saving && (editor.hidden || savedSignature === JSON.stringify(draftPayload())
            || window.confirm('Rời bản soạn và bỏ thay đổi chưa lưu?'));
    }

    function setEditor(visible) {
        editor.hidden = !visible;
        get('library').hidden = visible;
        get('create').setAttribute('aria-expanded', String(visible));
    }

    async function edit(id) {
        if (!dashboard) return;
        if (!editor.hidden && (id == null || id === draftId)) {
            editor.scrollIntoView({block: 'nearest'});
            form.elements.title.focus({preventScroll: true});
            return;
        }
        if (!canLeaveEditor()) return;
        const call = ++editSequence;
        try {
            error();
            alertAt(get('status'));
            const draft = id == null ? null : await request(api + '/drafts/' + id);
            if (call !== editSequence) return;
            draftId = id;
            questions = draft?.questions || [];
            form.elements.title.value = draft?.title || '';
            subject.replaceChildren();
            option(subject, '', 'Chọn môn học');
            dashboard.subjects.forEach(item => option(subject, item.id, item.label, item.id === draft?.subjectId));
            grade.replaceChildren();
            option(grade, '', 'Chọn khối');
            dashboard.grades.forEach(item => option(grade, item.id, item.label, item.id === draft?.gradeId));
            form.elements.mode.value = draft?.mode || 'LIVE';
            form.elements.questionSeconds.value = draft?.questionSeconds ?? dashboard.defaultQuestionSeconds;
            previousScope = [subject.value, grade.value];
            get('editor-title').textContent = draft ? 'Chỉnh sửa Quiz' : 'Soạn Quiz';
            setEditor(true);
            drawQuestions();
            savedSignature = JSON.stringify(draftPayload());
            form.elements.title.focus();
        } catch (err) {
            error(err.message);
        }
    }

    function addManual(count) {
        if (count > 40 - questions.length) {
            error('Mỗi Quiz có tối đa 40 câu hỏi.');
            return;
        }
        const first = questions.length;
        for (let index = 0; index < count; index++) {
            questions.push({bankId: null, prompt: '', choices: ['', '', '', ''], correct: null});
        }
        drawQuestions();
        get('question-list').children[first].querySelector('textarea').focus();
    }

    function field(label, value, maxLength, update) {
        const wrapper = node('label', label);
        const control = node(maxLength > 2000 ? 'textarea' : 'input');
        control.required = true;
        control.maxLength = maxLength;
        control.value = value;
        control.addEventListener('input', () => update(control.value));
        wrapper.append(control);
        return wrapper;
    }

    function editableQuestion(section, item) {
        section.append(field('Câu hỏi', item.prompt, 4000, value => item.prompt = value));
        item.choices.forEach((choice, i) =>
            section.append(field('Phương án ' + letter(i), choice, 1200, value => item.choices[i] = value)));
        const label = node('label', 'Đáp án đúng');
        const select = node('select');
        option(select, '', 'Chọn đáp án đúng');
        select.required = true;
        item.choices.forEach((_, i) => option(select, i, letter(i), item.correct === i));
        select.addEventListener('change', () => item.correct = select.value === '' ? null : Number(select.value));
        label.append(select);
        section.append(label);
    }

    function drawQuestions() {
        get('question-count').textContent = questions.length;
        const remaining = 40 - questions.length;
        manualCount.max = Math.max(remaining, 1);
        manualCount.disabled = !remaining;
        if (manualCount.valueAsNumber > remaining) manualCount.value = Math.max(remaining, 1);
        get('manual').disabled = !remaining;
        get('ai-btn').disabled = !remaining;
        get('manual-next').hidden = !questions.length || !remaining;
        get('question-list').replaceChildren(...questions.map((item, index) => {
            const section = node('section', undefined, 'quiz-question-edit');
            const heading = node('div', undefined, 'quiz-row');
            const source = item.bankId ? ' · Ngân hàng' : item.aiGenerated ? ' · AI' : '';
            heading.append(node('strong', 'Câu ' + (index + 1) + source),
                action('Bỏ câu', () => {
                    questions.splice(index, 1);
                    drawQuestions();
                }));
            section.append(heading);
            if (item.bankId) {
                const prompt = node('p');
                math(prompt, item.prompt);
                section.append(prompt);
                return section;
            }
            editableQuestion(section, item);
            return section;
        }));
        if (!questions.length) get('question-list').append(node('p', 'Thêm câu từ ngân hàng hoặc soạn câu mới.', 'quiz-subtle'));
    }

    function renderAi() {
        const target = Number(aiForm.elements.count.value);
        get('ai-generate').disabled = aiBusy || (aiDraft.length > 0 && aiDraft.length >= target);
        get('ai-generate').textContent = aiDraft.length ? 'Tạo thêm câu còn thiếu' : 'Tạo câu hỏi';
        get('ai-add').hidden = !aiDraft.length;
        get('ai-add').disabled = aiBusy;
        get('ai-add').textContent = 'Thêm ' + aiDraft.length + ' câu vào Quiz';
        aiForm.elements.file.disabled = aiBusy;
        aiForm.elements.count.readOnly = aiBusy || aiDraft.length > 0;
        aiResults.replaceChildren(...aiDraft.map((item, index) => {
            const section = node('section', undefined, 'quiz-question-edit');
            const heading = node('div', undefined, 'quiz-row');
            const regenerate = action('Tạo lại câu này', () => generateAi(index));
            regenerate.disabled = aiBusy;
            heading.append(node('strong', 'Câu ' + (index + 1)), regenerate);
            section.append(heading);
            editableQuestion(section, item);
            section.querySelectorAll('input, textarea, select').forEach(control => control.disabled = aiBusy);
            return section;
        }));
    }

    async function generateAi(replaceIndex = null) {
        if (aiBusy || !aiForm.reportValidity()) return;
        const token = ++aiRun;
        const current = () => token === aiRun && aiDialog.open;
        const target = Number(aiForm.elements.count.value);
        const scope = {subjectId: Number(subject.value), gradeId: Number(grade.value)};
        const file = aiForm.elements.file.files[0];
        const status = get('ai-status');
        aiBusy = true;
        alertAt(get('ai-error'));
        status.textContent = aiSource ? 'Đang tạo câu hỏi…' : 'Đang đọc tài liệu…';
        renderAi();
        try {
            if (!aiSource) {
                const upload = new FormData();
                Object.entries(scope).forEach(([key, value]) => upload.set(key, value));
                upload.set('file', file);
                const source = await request(api + '/ai/source', upload);
                if (!current()) return;
                aiSource = source.text;
                aiBatchSize = source.batchSize;
            }
            const requested = replaceIndex == null ? target - aiDraft.length : 1;
            const maxRequests = replaceIndex == null ? Math.ceil(requested / aiBatchSize) + 1 : 2;
            for (let attempt = 0; attempt < maxRequests; attempt++) {
                const count = replaceIndex == null ? Math.min(aiBatchSize, target - aiDraft.length) : 1;
                if (!count) break;
                status.textContent = replaceIndex == null ? 'Đang tạo câu hỏi · ' + aiDraft.length + '/' + target : 'Đang tạo câu thay thế…';
                const excluded = [...questions, ...aiDraft].map(item => item.prompt).filter(prompt => prompt.trim());
                const result = await request(api + '/ai/questions', {...scope, source: aiSource, count, excluded});
                if (!current()) return;
                if (replaceIndex == null) aiDraft.push(...result.questions);
                else if (result.questions.length) {
                    aiDraft[replaceIndex] = result.questions[0];
                    status.textContent = 'Đã tạo câu thay thế. Hãy kiểm tra trước khi thêm.';
                    return;
                }
            }
            if (replaceIndex != null) {
                alertAt(get('ai-error'), 'Chưa tạo được câu khác phù hợp. Câu hiện tại vẫn được giữ.');
            }
            status.textContent = 'Có ' + aiDraft.length + '/' + target + ' câu hợp lệ. '
                + (aiDraft.length === target ? 'Hãy kiểm tra câu hỏi và đáp án trước khi thêm.'
                    : 'Bạn có thể thử tạo thêm hoặc dùng các câu đã có.');
        } catch (err) {
            if (current()) {
                alertAt(get('ai-error'), err.message);
                status.textContent = aiDraft.length ? 'Đã giữ ' + aiDraft.length + '/' + target + ' câu hợp lệ.' : '';
            }
        } finally {
            if (current()) {
                aiBusy = false;
                renderAi();
            }
        }
    }

    get('ai-btn').addEventListener('click', () => {
        if (!subject.reportValidity() || !grade.reportValidity()) return;
        aiForm.reset();
        aiForm.elements.count.max = 40 - questions.length;
        aiForm.elements.count.value = Math.min(10, 40 - questions.length);
        get('ai-scope').textContent = subject.selectedOptions[0].textContent + ' · ' + grade.selectedOptions[0].textContent
            + ' · Còn ' + (40 - questions.length) + ' chỗ trong Quiz';
        renderAi();
        aiDialog.showModal();
    });
    function clearAi() {
        aiRun++;
        aiBusy = false;
        aiDraft = [];
        aiSource = null;
        get('ai-status').textContent = '';
        alertAt(get('ai-error'));
        renderAi();
    }
    aiDialog.addEventListener('close', () => {
        clearAi();
        aiForm.reset();
    });
    aiForm.elements.file.addEventListener('change', clearAi);
    aiForm.addEventListener('submit', event => {
        event.preventDefault();
        generateAi();
    });
    get('ai-add').addEventListener('click', () => {
        const fields = [...aiResults.querySelectorAll('input, textarea, select')];
        if (!fields.every(field => field.reportValidity())) return;
        if (aiDraft.some(item => !item.prompt.trim()
            || item.choices.some(choice => !choice.trim())
            || new Set(item.choices.map(choice => choice.normalize().trim().toLowerCase().replace(/\s+/g, ' '))).size !== 4)) {
            alertAt(get('ai-error'), 'Mỗi câu cần có nội dung và bốn phương án khác nhau.');
            return;
        }
        questions.push(...aiDraft);
        drawQuestions();
        aiDialog.close();
    });

    function image(item) {
        const graphic = node('img', undefined, 'quiz-image');
        graphic.alt = 'Hình minh họa câu hỏi';
        graphic.src = api + '/bank/' + item.bankId + '/image?subjectId=' + subject.value;
        return graphic;
    }

    async function searchBank(page) {
        const call = ++searchSequence;
        const errorBox = get('bank-error');
        alertAt(errorBox);
        get('bank-prev').disabled = true;
        get('bank-next').disabled = true;
        get('bank-results').replaceChildren(node('p', 'Đang tìm câu hỏi…', 'quiz-subtle'));
        try {
            const query = new URLSearchParams({subjectId: subject.value, gradeId: grade.value, term: bankForm.elements.term.value, page});
            if (bankForm.elements.classroomId.value) query.set('classroomId', bankForm.elements.classroomId.value);
            const data = await request(api + '/bank?' + query);
            if (call !== searchSequence) return;
            bankPage = page;
            get('bank-prev').disabled = page === 0;
            get('bank-next').disabled = !data.next;
            get('bank-page').textContent = 'Trang ' + (page + 1);
            const results = get('bank-results');
            results.replaceChildren(...data.questions.map(item => {
                const row = node('label', undefined, 'quiz-bank-row');
                const content = node('span');
                const prompt = node('span', undefined, 'quiz-prompt');
                math(prompt, item.prompt);
                const input = node('input');
                const added = questions.some(question => question.bankId === item.bankId);
                Object.assign(input, {type: 'checkbox', checked: added || bankSelection.has(item.bankId), disabled: added});
                input.addEventListener('change', () => {
                    if (!input.checked) bankSelection.delete(item.bankId);
                    else if (questions.length + bankSelection.size < 40) bankSelection.set(item.bankId, item);
                    else {
                        input.checked = false;
                        alertAt(errorBox, 'Mỗi Quiz có tối đa 40 câu hỏi.');
                    }
                    updateBankAction();
                });
                content.append(prompt);
                if (added) content.append(node('small', ' · Đã có trong Quiz', 'quiz-subtle'));
                if (item.hasImage) content.append(image(item));
                row.append(input, content);
                return row;
            }));
            if (!data.questions.length) results.append(node('p', 'Không tìm thấy câu trắc nghiệm phù hợp.', 'quiz-subtle'));
        } catch (err) {
            if (call === searchSequence) {
                get('bank-results').replaceChildren();
                alertAt(errorBox, err.message);
            }
        }
    }

    function updateBankAction() {
        const button = get('bank-add');
        button.disabled = !bankSelection.size;
        button.textContent = bankSelection.size ? 'Thêm ' + bankSelection.size + ' câu đã chọn' : 'Thêm câu đã chọn';
    }

    function availableClasses(gradeId) {
        const level = dashboard.grades.find(item => item.id === gradeId)?.grade;
        return level == null ? dashboard.classes : dashboard.classes.filter(group => group.grade === level);
    }

    function openDialog(quiz, draft = null) {
        selectedQuiz = quiz.id;
        launchingDraft = draft;
        opener.reset();
        opener.elements.mode.value = quiz.mode || 'LIVE';
        opener.elements.questionSeconds.value = quiz.questionSeconds;
        opener.elements.questionSeconds.disabled = Boolean(draft);
        get('open-time').hidden = Boolean(draft);
        opener.querySelector('fieldset').hidden = Boolean(draft);
        alertAt(get('open-error'));
        get('open-title').textContent = draft
            ? quiz.title + ' · ' + modeLabel(draft.mode) + ' · ' + draft.questionSeconds + ' giây/câu' : quiz.title;
        const list = get('class-list');
        const classes = availableClasses(quiz.gradeId);
        list.replaceChildren(...classes.map(group => {
            const label = node('label', undefined, 'quiz-choice');
            const input = node('input');
            Object.assign(input, {type: 'checkbox', name: 'classId', value: group.id});
            label.append(input, group.label);
            return label;
        }));
        opener.querySelector('button[type="submit"]').disabled = !classes.length;
        if (!classes.length) list.append(node('p', 'Bạn chưa có lớp phụ trách thuộc khối này.', 'quiz-subtle'));
        get('open').showModal();
    }

    function preview() {
        const item = questions[previewIndex];
        const heading = node('div', undefined, 'quiz-row');
        heading.append(node('strong', form.elements.title.value), node('span', 'Câu ' + (previewIndex + 1) + '/' + questions.length, 'quiz-pill'));
        const promptCard = node('article', undefined, 'quiz-panel');
        const prompt = node('h3', undefined, 'quiz-prompt');
        math(prompt, item.prompt);
        promptCard.append(prompt);
        if (item.hasImage) promptCard.append(image(item));
        const tiles = node('div', undefined, 'quiz-options');
        tiles.classList.toggle('quiz-options-stacked', item.choices.some(value => value.length > 34 || value.includes('\n')));
        tiles.append(...item.choices.map((choice, index) => {
            const answer = node('div', undefined, 'quiz-option');
            const content = node('span', undefined, 'quiz-option-copy');
            math(content, choice);
            answer.append(node('span', letter(index), 'quiz-letter'), content);
            if (showAnswer && index === item.correct) {
                answer.classList.add('quiz-option-correct');
                answer.append(node('strong', 'Đúng'));
            }
            return answer;
        }));
        get('preview-questions').replaceChildren(heading, promptCard, tiles);
        get('preview-prev').disabled = previewIndex === 0;
        get('preview-next').disabled = previewIndex === questions.length - 1;
        get('preview-answer').setAttribute('aria-pressed', String(showAnswer));
        get('preview-answer').textContent = showAnswer ? 'Ẩn đáp án đúng' : 'Hiện đáp án đúng';
    }

    function readyToPlay() {
        if (!form.reportValidity()) return false;
        if (questions.length) return true;
        error('Hãy thêm ít nhất một câu hỏi.');
        return false;
    }

    get('create').addEventListener('click', () => edit(null));
    get('editor-cancel').addEventListener('click', () => {
        if (canLeaveEditor()) setEditor(false);
    });
    [subject, grade].forEach(control => control.addEventListener('change', () => {
        if (questions.some(question => question.bankId || question.aiGenerated)
            && !window.confirm('Đổi môn hoặc khối sẽ bỏ các câu lấy từ ngân hàng và các câu do AI tạo. Tiếp tục?')) {
            [subject.value, grade.value] = previousScope;
            return;
        }
        previousScope = [subject.value, grade.value];
        questions = questions.filter(question => !question.bankId && !question.aiGenerated);
        drawQuestions();
    }));
    get('manual').addEventListener('click', () => {
        if (!manualCount.value || !manualCount.reportValidity()) {
            manualCount.focus();
            return;
        }
        addManual(manualCount.valueAsNumber);
        manualCount.value = 1;
    });
    manualCount.addEventListener('keydown', event => {
        if (event.key !== 'Enter') return;
        event.preventDefault();
        get('manual').click();
    });
    get('manual-next').addEventListener('click', () => addManual(1));
    get('bank-btn').addEventListener('click', () => {
        if (!subject.reportValidity() || !grade.reportValidity()) return;
        bankForm.reset();
        const classroom = bankForm.elements.classroomId;
        classroom.replaceChildren();
        option(classroom, '', 'Tất cả lớp trong khối');
        availableClasses(Number(grade.value)).forEach(group => option(classroom, group.id, group.label));
        get('bank-scope').textContent = subject.selectedOptions[0].textContent + ' · ' + grade.selectedOptions[0].textContent;
        updateBankAction();
        get('bank').showModal();
        searchBank(0);
    });
    get('bank-search').addEventListener('submit', event => {
        event.preventDefault();
        searchBank(0);
    });
    get('bank-prev').addEventListener('click', () => searchBank(bankPage - 1));
    get('bank-next').addEventListener('click', () => searchBank(bankPage + 1));
    bankForm.elements.classroomId.addEventListener('change', () => searchBank(0));
    get('bank').addEventListener('close', () => {
        searchSequence++;
        bankSelection.clear();
    });
    get('bank-add').addEventListener('click', () => {
        questions.push(...bankSelection.values());
        drawQuestions();
        get('bank').close();
    });
    get('preview-btn').addEventListener('click', () => {
        if (!readyToPlay()) return;
        previewIndex = 0;
        showAnswer = false;
        preview();
        get('preview').showModal();
    });
    get('preview-prev').addEventListener('click', () => { previewIndex--; preview(); });
    get('preview-next').addEventListener('click', () => { previewIndex++; preview(); });
    get('preview-answer').addEventListener('click', () => { showAnswer = !showAnswer; preview(); });
    get('launch').addEventListener('click', () => {
        if (saving || !readyToPlay()) return;
        const draft = draftPayload();
        openDialog(draft, draft);
    });
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (saving) return;
        const save = get('save');
        saving = true;
        save.disabled = true;
        try {
            error();
            const submitted = JSON.stringify(draftPayload());
            const draft = await request(api + '/drafts', JSON.parse(submitted));
            const sameContent = submitted === JSON.stringify(draftPayload());
            draftId = draft.id;
            if (sameContent) {
                questions = draft.questions;
                savedSignature = JSON.stringify(draftPayload());
                setEditor(false);
            }
            alertAt(get('status'), 'Đã lưu Quiz “' + draft.title + '”.');
            await load();
        } catch (err) {
            error(err.message);
        } finally {
            save.disabled = false;
            saving = false;
        }
    });
    opener.addEventListener('submit', async event => {
        event.preventDefault();
        const errorBox = get('open-error');
        const classes = new FormData(opener).getAll('classId').map(Number);
        if (!classes.length) {
            alertAt(errorBox, 'Hãy chọn ít nhất một lớp.');
            return;
        }
        event.submitter.disabled = true;
        try {
            const round = launchingDraft
                ? await request(api + '/drafts/open', {draft: launchingDraft, classes})
                : await request(api + '/rounds', {
                    quizId: selectedQuiz, mode: opener.elements.mode.value, classes,
                    questionSeconds: Number(opener.elements.questionSeconds.value)
                });
            location.assign(base + '/manage/room/' + round.code);
        } catch (err) {
            alertAt(errorBox, err.message);
            event.submitter.disabled = false;
        }
    });
    load().catch(err => error(err.message));
})();
