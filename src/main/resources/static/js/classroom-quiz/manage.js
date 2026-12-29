(() => {
    const {get, node, action, request, alertAt, math, option, letter, modeLabel} = ClassroomQuiz;
    const base = get('manage').dataset.base;
    const api = base + '/manage/api';
    const editor = get('editor');
    const form = get('draft-form');
    const subject = form.elements.subjectId;
    const opener = get('open-form');
    let dashboard, draftId, questions, selectedQuiz, bankPage, searchSequence = 0;

    function error(message) {
        alertAt(get('error'), message);
        if (message) get('error').scrollIntoView({block: 'nearest'});
    }

    document.querySelectorAll('[data-close]').forEach(button =>
        button.addEventListener('click', () => button.closest('dialog').close()));

    async function load() {
        dashboard = await request(api);
        get('drafts').replaceChildren(...dashboard.quizzes.map(quiz => {
            const card = node('article', undefined, 'quiz-panel quiz-row');
            const summary = node('div');
            const name = dashboard.subjects.find(item => item.id === quiz.subjectId)?.label;
            summary.append(node('strong', quiz.title), node('p', [name, quiz.count + ' câu'].filter(Boolean).join(' · '), 'quiz-subtle'));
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

    async function edit(id) {
        if (!dashboard) return;
        try {
            error();
            const draft = id == null ? null : await request(api + '/drafts/' + id);
            draftId = id;
            questions = draft?.questions || [];
            form.elements.title.value = draft?.title || '';
            subject.replaceChildren();
            option(subject, '', 'Chọn môn học');
            dashboard.subjects.forEach(item => option(subject, item.id, item.label, item.id === draft?.subjectId));
            get('editor-title').textContent = draft ? 'Chỉnh sửa Quiz' : 'Tạo Quiz';
            editor.hidden = false;
            drawQuestions();
            form.elements.title.focus();
        } catch (err) {
            error(err.message);
        }
    }

    function add(question) {
        if (questions.length >= 40) {
            error('Mỗi Quiz có tối đa 40 câu hỏi.');
            return;
        }
        questions.push(question);
        drawQuestions();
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

    function drawQuestions() {
        get('question-list').replaceChildren(...questions.map((item, index) => {
            const section = node('section', undefined, 'quiz-question-edit');
            const heading = node('div', undefined, 'quiz-row');
            heading.append(node('strong', 'Câu ' + (index + 1) + (item.bankId ? ' · Ngân hàng' : '')),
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
            return section;
        }));
    }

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
        try {
            const query = new URLSearchParams({
                subjectId: subject.value, term: get('bank-search').elements.term.value, page
            });
            const data = await request(api + '/bank?' + query);
            if (call !== searchSequence) return;
            bankPage = page;
            get('bank-prev').disabled = page === 0;
            get('bank-next').disabled = !data.next;
            const results = get('bank-results');
            results.replaceChildren(...data.questions.map(item => {
                const row = node('div', undefined, 'quiz-question-edit');
                const prompt = node('p');
                math(prompt, item.prompt);
                row.append(prompt);
                if (item.hasImage) row.append(image(item));
                row.append(action('Thêm câu này', () => {
                    add(item);
                    get('bank').close();
                }));
                return row;
            }));
            if (!data.questions.length) results.append(node('p', 'Trang này chưa có câu hỏi phù hợp.', 'quiz-subtle'));
        } catch (err) {
            if (call === searchSequence) alertAt(errorBox, err.message);
        }
    }

    function openDialog(quiz) {
        selectedQuiz = quiz.id;
        opener.reset();
        alertAt(get('open-error'));
        get('open-title').textContent = quiz.title;
        const list = get('class-list');
        list.replaceChildren(...dashboard.classes.map(group => {
            const label = node('label', undefined, 'quiz-choice');
            const input = node('input');
            Object.assign(input, {type: 'checkbox', name: 'classId', value: group.id});
            label.append(input, group.label);
            return label;
        }));
        opener.querySelector('button[type="submit"], button:not([type])').disabled = !dashboard.classes.length;
        if (!dashboard.classes.length) list.append(node('p', 'Chưa có lớp phụ trách.', 'quiz-subtle'));
        get('open').showModal();
    }

    get('create').addEventListener('click', () => edit(null));
    get('editor-cancel').addEventListener('click', () => editor.hidden = true);
    get('manual').addEventListener('click', () => add({bankId: null, prompt: '', choices: ['', '', '', ''], correct: null}));
    get('bank-btn').addEventListener('click', () => {
        if (!subject.reportValidity()) return;
        get('bank').showModal();
        searchBank(0);
    });
    get('bank-search').addEventListener('submit', event => {
        event.preventDefault();
        searchBank(0);
    });
    get('bank-prev').addEventListener('click', () => searchBank(bankPage - 1));
    get('bank-next').addEventListener('click', () => searchBank(bankPage + 1));
    get('preview-btn').addEventListener('click', () => {
        if (!form.reportValidity()) return;
        get('preview-questions').replaceChildren(...questions.map((item, index) => {
            const block = node('article', undefined, 'quiz-question-edit');
            const prompt = node('h3');
            math(prompt, (index + 1) + '. ' + item.prompt);
            block.append(prompt);
            if (item.hasImage) block.append(image(item));
            item.choices.forEach((choice, i) => {
                const field = node('p');
                math(field, letter(i) + '. ' + choice + (item.correct === i ? ' ✓' : ''));
                block.append(field);
            });
            return block;
        }));
        get('preview').showModal();
    });
    form.addEventListener('submit', async event => {
        event.preventDefault();
        const save = get('save');
        save.disabled = true;
        try {
            error();
            const draft = await request(api + '/drafts', {
                id: draftId, title: form.elements.title.value, subjectId: Number(subject.value), questions
            });
            draftId = draft.id;
            editor.hidden = true;
            await load();
        } catch (err) {
            error(err.message);
        } finally {
            save.disabled = false;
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
            const round = await request(api + '/rounds', {quizId: selectedQuiz, mode: opener.elements.mode.value, classes});
            location.assign(base + '/manage/room/' + round.code);
        } catch (err) {
            alertAt(errorBox, err.message);
            event.submitter.disabled = false;
        }
    });
    load().catch(err => error(err.message));
})();
