(() => {
    const {get, node, request, alertAt, math, option, letter} = ClassroomQuiz;
    const {base, code: initialCode} = get('play').dataset;
    const errorBox = get('player-error');
    const guestForm = get('guest-form');
    const options = get('options');
    const feedbackTime = 3000;
    let url, view, loadedAt, nextRead, busy = false, polling = false, revision = 0;
    let displayedIndex, buttons = [];

    function show(section) {
        ['entry', 'waiting', 'work', 'finished'].forEach(id => get(id).hidden = id !== section);
    }

    function question(state) {
        if (displayedIndex === state.index && buttons.length) return;
        displayedIndex = state.index;
        math(get('question'), state.question.prompt);
        get('enlarge').hidden = !state.question.hasImage;
        if (state.question.hasImage) get('question-image').src = url + '/image/' + state.index;
        if (get('zoom').open) get('zoom').close();
        options.classList.toggle('quiz-options-stacked', state.question.choices.some(value => value.length > 34 || value.includes('\n')));
        buttons = state.question.choices.map((value, choice) => {
            const button = node('button', undefined, 'quiz-option');
            button.type = 'button';
            const content = node('span', undefined, 'quiz-option-copy');
            math(content, value);
            button.append(node('span', letter(choice), 'quiz-letter'), content);
            button.addEventListener('click', () => submit(choice));
            return button;
        });
        options.replaceChildren(...buttons);
    }

    function updateButtons(state, remaining) {
        const locked = busy || state.status !== 'QUESTION' || remaining <= 0;
        get('confirm-area').hidden = state.mode !== 'SELF' || state.status !== 'QUESTION';
        get('confirm').disabled = locked || state.choice == null;
        buttons.forEach((button, index) => {
            const selected = state.choice === index;
            const wrong = selected && state.wasCorrect === false;
            const correct = state.correct === index;
            button.disabled = locked;
            button.classList.toggle('quiz-option-selected', selected && !wrong && !correct);
            button.classList.toggle('quiz-option-wrong', wrong);
            button.classList.toggle('quiz-option-correct', correct);
            button.setAttribute('aria-pressed', selected);
            const label = correct ? 'Đáp án đúng' : wrong ? 'Đã chọn, sai' : selected ? 'Đã chọn' : '';
            if (label) button.setAttribute('aria-description', label);
            else button.removeAttribute('aria-description');
        });
    }

    function render(state) {
        view = state;
        loadedAt = performance.now();
        const pollIn = state.mode === 'LIVE' ? 950 : 2500;
        nextRead = loadedAt + (state.status === 'QUESTION' ? Math.min(pollIn, state.remaining) : pollIn);
        alertAt(errorBox);
        get('points').hidden = false;
        get('points').textContent = state.points + ' điểm Quiz';
        if (state.status === 'FINISHED') {
            show('finished');
            get('finished-summary').textContent = state.title + ' · ' + state.points + ' điểm · '
                + state.right + '/' + state.total + ' câu đúng';
            if (get('zoom').open) get('zoom').close();
            return;
        }
        if (state.status === 'WAITING') {
            show('waiting');
            get('waiting-title').textContent = state.title;
            get('waiting-name').textContent = state.name + ' · ' + state.classLabel;
            get('waiting-status').textContent = state.index < 0 ? 'Đang chờ giáo viên bắt đầu.'
                : 'Bạn sẽ tham gia từ câu tiếp theo.';
            return;
        }
        show('work');
        get('progress').textContent = 'Câu ' + (state.index + 1) + '/' + state.total;
        question(state);
        const response = get('response');
        if (state.correct != null) {
            response.textContent = (state.choice == null ? 'Hết giờ.' : state.wasCorrect ? 'Chính xác!' : 'Chưa đúng.')
                + ' Đáp án ' + letter(state.correct) + (state.added ? ' · +' + state.added + ' điểm' : '');
        } else if (state.status === 'FEEDBACK') {
            response.textContent = state.choice == null ? 'Hết giờ. Đang chờ đáp án.'
                : state.wasCorrect === false ? 'Chưa đúng. Đang chờ đáp án.' : 'Đang chờ đáp án.';
        } else {
            response.textContent = state.status === 'QUESTION' && state.choice != null
                ? 'Đã chọn ' + letter(state.choice) + '. Bạn có thể đổi trước khi hết giờ.' : '';
        }
        paint();
    }

    function paint() {
        const elapsed = performance.now() - loadedAt;
        const remaining = Math.max(0, view.remaining - elapsed);
        const ticking = view.mode === 'LIVE' || view.status === 'QUESTION';
        get('time').hidden = !ticking;
        get('timer').hidden = !ticking;
        get('time').textContent = remaining > 0 ? Math.ceil(remaining / 1000) + ' giây' : 'Hết giờ';
        get('timer').firstElementChild.style.transform = 'scaleX(' + remaining / view.duration + ')';
        const feedback = view.status === 'FEEDBACK' && view.correct == null;
        const feedbackBar = get('feedback-timer');
        feedbackBar.hidden = !feedback;
        if (feedback) feedbackBar.firstElementChild.style.transform =
            'scaleX(' + Math.max(0, view.revealIn - elapsed) / feedbackTime + ')';
        updateButtons(view, remaining);
    }

    async function read(path = '/state', body) {
        if (busy) return;
        if (body === undefined) {
            if (polling) return;
            polling = true;
            const started = revision;
            try {
                const state = await request(url + path);
                if (started === revision) render(state);
            } catch (error) {
                if (started === revision) {
                    alertAt(errorBox, error.message);
                    nextRead = performance.now() + 1200;
                }
            } finally {
                polling = false;
            }
            return;
        }
        busy = true;
        revision++;
        if (view?.question) paint();
        try {
            render(await request(url + path, body));
        } catch (error) {
            alertAt(errorBox, error.message);
            nextRead = performance.now() + 1200;
        } finally {
            busy = false;
            if (view?.question) paint();
        }
    }

    function submit(choice, confirm = false) {
        if (busy || view?.status !== 'QUESTION' || choice == null || performance.now() - loadedAt >= view.remaining) return;
        read('/answer', {index: view.index, choice, confirm});
    }
    get('confirm').addEventListener('click', () => submit(view.choice, true));

    async function enter(code) {
        if (busy) return;
        if (!/^[0-9]{8}$/.test(code)) {
            alertAt(errorBox, 'Hãy nhập mã Quiz gồm 8 chữ số.');
            return;
        }
        busy = true;
        alertAt(errorBox);
        guestForm.hidden = true;
        try {
            url = base + '/api/room/' + code;
            const entry = await request(url);
            history.replaceState(null, '', base + '/room/' + code);
            if (entry.joined) render(await request(url + '/state'));
            else if (!entry.guest) render(await request(url + '/join', {}));
            else {
                get('guest-title').textContent = entry.title;
                const classes = guestForm.elements.classId;
                classes.replaceChildren();
                option(classes, '', 'Chọn lớp');
                entry.classes.forEach(group => option(classes, group.id, group.label));
                guestForm.hidden = false;
                guestForm.elements.name.focus();
            }
        } catch (error) {
            alertAt(errorBox, error.message);
        } finally {
            busy = false;
            if (view?.question) paint();
        }
    }

    get('code-form').addEventListener('submit', event => {
        event.preventDefault();
        enter(get('code-input').value.replace(/[\s-]/g, ''));
    });
    window.bindClassroomQuizScanner?.(code => {
        get('code-input').value = code;
        enter(code);
    });
    guestForm.addEventListener('submit', event => {
        event.preventDefault();
        read('/join', {name: guestForm.elements.name.value, classId: Number(guestForm.elements.classId.value)});
    });
    get('enlarge').addEventListener('click', () => {
        get('zoom-image').src = get('question-image').src;
        get('zoom').showModal();
    });
    get('zoom-close').addEventListener('click', () => get('zoom').close());
    window.setInterval(() => {
        if (!view || view.status === 'FINISHED') return;
        const now = performance.now();
        if (view.question) paint();
        if (busy) return;
        const elapsed = now - loadedAt;
        if (view.status === 'FEEDBACK') {
            if (now < retryAt) return;
            if (view.correct == null && elapsed >= view.revealIn) {
                feedbackRead('/state');
            } else if (view.correct != null && elapsed >= view.advanceIn) {
                feedbackRead('/next', {index: view.index});
            }
        } else if (now >= nextRead) {
            read();
        }
    }, 180);

    let retryAt = 0;
    function feedbackRead(path, body) {
        retryAt = performance.now() + 500;
        read(path, body);
    }

    if (initialCode) {
        get('code-input').value = initialCode;
        enter(initialCode);
    }
})();
