(() => {
    const {get, node, request, alertAt, math, letter} = ClassroomQuiz;
    const {base, code} = get('host').dataset;
    const url = base + '/manage/api/rounds/' + code;
    const errorBox = get('host-error');
    let current, displayedIndex, fetching = false, pending = false, revision = 0;
    const seconds = new Intl.NumberFormat('vi-VN', {maximumFractionDigits: 2});
    const share = new URL(base + '/room/' + code, location.origin).href;
    get('code').textContent = code;
    get('qr').src = url + '/qr';
    get('share-link').href = share;
    get('copy').addEventListener('click', async () => {
        try {
            await navigator.clipboard.writeText(share);
            get('copy-status').textContent = 'Đã sao chép liên kết.';
        } catch {
            get('copy-status').textContent = share;
        }
    });

    function renderRows(state) {
        const rows = state.participants.map(player => {
            const row = node('tr');
            const answer = player.choice == null ? (player.eligible ? 'Chưa trả lời' : 'Vào sau khi câu đã mở')
                : letter(player.choice) + (player.choice === state.correct ? ' (đúng)' : ' (sai)')
                    + ' · ' + seconds.format(player.elapsed / 1000) + ' giây · ' + player.added + ' điểm';
            row.append(node('td', player.name + (player.guest ? ' · Khách' : '')), node('td', player.classLabel),
                node('td', player.answered + '/' + state.total));
            if (state.correct != null) row.append(node('td', answer));
            row.append(node('td', player.points));
            return row;
        });
        get('host-students').replaceChildren(...rows);
        get('host-table').hidden = !rows.length;
        get('host-empty').hidden = !!rows.length;
        get('answer-column').hidden = state.correct == null;
    }

    function render(state) {
        current = state;
        const live = state.mode === 'LIVE';
        const running = state.phase === 'RUNNING';
        const waiting = state.phase === 'WAITING';
        const last = state.index + 1 === state.total;
        get('host-title').textContent = state.title;
        get('host-phase').textContent = {WAITING: 'Phòng chờ', RUNNING: 'Đang chơi', CLOSED: 'Đã đóng'}[state.phase];
        get('host-heading').textContent = waiting ? 'Phòng chờ' : state.question
            ? 'Câu ' + (state.index + 1) + '/' + state.total : 'Chế độ tự chơi';
        get('host-count').textContent = state.questionSeconds + ' giây/câu · ' + state.signedIn + ' học sinh đăng nhập / ' + state.roster
            + ' sĩ số · ' + state.guests + ' khách' + (live && running ? ' · Đã trả lời câu này ' + state.responded + '/' + state.eligible : '');
        get('host-question').hidden = !state.question;
        if (state.question && displayedIndex !== state.index) {
            displayedIndex = state.index;
            math(get('host-prompt'), state.question.prompt);
            const image = get('host-image');
            image.hidden = !state.question.hasImage;
            if (state.question.hasImage) image.src = url + '/image/' + state.index;
            get('host-options').replaceChildren(...state.question.choices.map(choice => {
                const item = node('li');
                math(item, choice);
                return item;
            }));
        }
        [...get('host-options').children].forEach((item, index) =>
            item.classList.toggle('quiz-correct', index === state.correct));
        get('host-time').hidden = !live || !running;
        get('host-time').textContent = state.correct == null
            ? Math.ceil(state.remaining / 1000) + ' giây' : 'Đáp án đúng ' + letter(state.correct);
        get('start').hidden = !waiting;
        get('start').disabled = pending || !state.participants.length;
        get('next').hidden = !live || !running;
        get('next').disabled = pending || state.correct == null;
        get('next').textContent = last ? 'Kết thúc Quiz' : 'Câu tiếp theo';
        get('close').hidden = state.phase === 'CLOSED';
        get('close').disabled = pending;
        get('share').hidden = state.phase === 'CLOSED';
        renderRows(state);
    }

    async function refresh() {
        if (pending || fetching || current?.phase === 'CLOSED') return;
        const started = revision;
        fetching = true;
        try {
            const state = await request(url);
            if (revision === started) {
                alertAt(errorBox);
                render(state);
            }
        } catch (error) {
            if (revision === started) alertAt(errorBox, error.message);
        } finally {
            fetching = false;
        }
    }

    async function command(action) {
        if (pending || !current) return;
        revision++;
        pending = true;
        render(current);
        alertAt(errorBox);
        try {
            current = await request(url, {action, index: current.index});
        } catch (error) {
            alertAt(errorBox, error.message);
        } finally {
            pending = false;
            render(current);
        }
    }

    get('start').addEventListener('click', () => command('START'));
    get('next').addEventListener('click', () => command('NEXT'));
    get('close').addEventListener('click', () => {
        if (window.confirm('Đóng lượt Quiz cho tất cả học sinh?')) command('CLOSE');
    });
    refresh();
    window.setInterval(refresh, 1000);
})();
