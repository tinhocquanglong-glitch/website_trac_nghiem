const form = document.querySelector('#share-document');

if (form) {
    const field = name => form.elements.namedItem(name);
    const subject = field('subjectId');
    const audience = field('audience');
    const year = field('schoolYear');
    const grade = field('grade');
    const file = field('file');
    const id = field('id');
    const save = form.querySelector('[value=save]');
    const publish = form.querySelector('#share-submit');
    const error = form.querySelector('#share-error');
    const status = form.querySelector('#share-preview-status');
    const frame = form.querySelector('#share-preview-frame');
    const openPreview = form.querySelector('#share-preview-open');
    const filename = form.querySelector('#share-filename');
    const editWord = form.querySelector('#share-edit-word');
    const wordEditor = form.querySelector('#share-word-editor');
    const wordParagraphs = form.querySelector('#share-word-paragraphs');
    const cancelWord = form.querySelector('#share-cancel-word');
    const updateStatus = form.querySelector('#share-update-status');
    const previewTitle = form.querySelector('#share-preview-title');
    const previewContent = form.querySelector('#share-preview-content');
    const classField = form.querySelector('#share-classes');
    const classOptions = Array.from(classField?.querySelectorAll('[data-subject]') || []);
    const gradeOptions = Array.from(grade?.querySelectorAll('[data-subject]') || []);
    const csrf = { [form.dataset.csrfHeader]: form.dataset.csrfToken };
    const base = form.dataset.base;
    let latest = null;
    let busy = false;
    let timer = null;
    let requestVersion = 0;
    let wordVersion = null;
    let wordFields = [];
    let loadingWord = false;

    function wordEdits() {
        return wordFields.filter(item => item.input.value !== item.original)
            .map(item => ({ index: item.index, text: item.input.value }));
    }

    function refreshButtons() {
        save.disabled = busy;
        file.disabled = busy || Boolean(latest?.updatingAttachment);
        editWord.hidden = !latest?.canEditWord || !wordEditor.hidden;
        editWord.disabled = busy || loadingWord || Boolean(latest?.updatingAttachment) || Boolean(file.files.length);
        cancelWord.disabled = busy;
        if (!publish) return;
        const validScope = audience.value === 'SCHOOL'
            || (audience.value === 'CLASSES' && classField.querySelector('input:enabled:checked'))
            || (audience.value === 'GRADE' && grade.value && !grade.disabled);
        publish.disabled = busy || !validScope || wordEdits().length > 0 || (latest?.fileName && !latest.previewReady)
            || (!latest?.fileName && !file.files.length && !field('content').value.trim());
    }

    function showTargets(resetYears, savedYear, savedGrade) {
        if (!audience) return;
        const byClass = audience.value === 'CLASSES';
        const byGrade = audience.value === 'GRADE';
        const target = form.querySelector('#share-target');
        const noTarget = form.querySelector('#share-no-target');
        const gradeLabel = form.querySelector('#share-grade-label');
        const options = byClass ? classOptions : gradeOptions;
        const years = [...new Set(options.filter(option => option.dataset.subject === subject.value)
            .map(option => option.dataset.year))];
        if (resetYears) {
            const previous = savedYear || year.value;
            year.replaceChildren(...years.map(value => new Option(value, value)));
            if (years.includes(previous)) year.value = previous;
        }
        target.hidden = !byClass && !byGrade;
        year.disabled = target.hidden || !years.length;
        classField.hidden = !byClass || !years.length;
        gradeLabel.hidden = !byGrade || !years.length;
        grade.disabled = gradeLabel.hidden;

        const matches = option => option.dataset.subject === subject.value && option.dataset.year === year.value;
        for (const option of classOptions) {
            option.hidden = !byClass || !matches(option);
            const checkbox = option.querySelector('input');
            checkbox.disabled = option.hidden;
            if (option.hidden) checkbox.checked = false;
        }
        const wantedGrade = savedGrade || grade.value;
        grade.selectedIndex = 0;
        for (const option of gradeOptions) {
            option.hidden = !byGrade || !matches(option);
            option.disabled = option.hidden;
            if (!option.disabled && option.value === wantedGrade) option.selected = true;
        }
        noTarget.hidden = target.hidden || years.length > 0;
        noTarget.textContent = byGrade
            ? 'Bạn chưa dạy môn này ở tất cả các lớp của một khối.'
            : 'Môn này chưa có lớp được phân công.';
        refreshButtons();
    }

    function showText() {
        previewTitle.textContent = field('title').value.trim() || 'Tài liệu chưa đặt tên';
        previewContent.textContent = field('content').value;
        previewContent.hidden = !previewContent.textContent.trim();
        refreshButtons();
    }

    async function request(url, options) {
        const response = await fetch(url, options);
        const json = response.headers.get('content-type')?.includes('application/json') ? await response.json() : null;
        if (!response.ok || !json) {
            throw new Error(json?.message || (response.status === 413
                ? 'Tệp vượt quá giới hạn dung lượng.' : 'Chưa lưu được tài liệu. Hãy tải lại trang rồi thử lại.'));
        }
        return json;
    }

    function showError(message) {
        error.textContent = message;
        error.hidden = !message;
    }

    function announceUpdate(message) {
        updateStatus.textContent = message;
        updateStatus.hidden = !message;
    }

    function closeWordEditor() {
        wordVersion = null;
        wordFields = [];
        wordParagraphs.replaceChildren();
        wordEditor.hidden = true;
        editWord.setAttribute('aria-expanded', 'false');
        refreshButtons();
    }

    async function openWordEditor() {
        loadingWord = true;
        showError('');
        refreshButtons();
        try {
            const result = await request(base + '/' + id.value + '/word');
            if (result.version !== latest?.fileVersion || latest.updatingAttachment || file.files.length) {
                throw new Error('Tệp đang thay đổi. Hãy mở lại trình sửa Word.');
            }
            if (!result.paragraphs.length) {
                throw new Error('Tệp này không có đoạn chữ có thể sửa tại đây. Bạn có thể chọn tệp thay thế.');
            }
            wordVersion = result.version;
            wordFields = result.paragraphs.map(({ index, text }) => {
                const label = document.createElement('label');
                label.textContent = 'Đoạn ' + (index + 1);
                const input = document.createElement('textarea');
                input.className = 'form-control';
                input.rows = text.length > 100 ? 3 : 2;
                input.maxLength = 20000;
                input.value = text;
                input.addEventListener('input', () => {
                    input.value = input.value.replace(/[\r\n\t]+/g, ' ');
                    refreshButtons();
                });
                label.append(input);
                wordParagraphs.append(label);
                return { index, original: text, input };
            });
            editWord.setAttribute('aria-expanded', 'true');
            wordEditor.hidden = false;
            wordFields[0].input.focus();
        } catch (failure) {
            showError(failure.message);
        } finally {
            loadingWord = false;
            refreshButtons();
        }
    }

    function showPreview(payload) {
        const previous = latest;
        latest = payload;
        if (wordVersion && wordVersion !== payload.fileVersion) {
            showError('Tệp Word đã thay đổi. Hãy mở lại trình sửa.');
            closeWordEditor();
        }
        filename.textContent = payload.fileName;
        filename.hidden = !payload.fileName;
        status.hidden = payload.previewReady;
        status.textContent = payload.failure || (payload.processing ? 'Đang chuẩn bị bản xem…'
            : 'Chọn tệp để xem ngay tại đây.');
        frame.hidden = !payload.previewReady;
        openPreview.hidden = !payload.previewReady;
        if (payload.previewReady) {
            const url = base + '/' + payload.id + '/xem-truoc?v=' + encodeURIComponent(payload.fileVersion);
            openPreview.href = url;
            if (frame.getAttribute('src') !== url) frame.src = url;
        }
        if (payload.updatingAttachment) announceUpdate('Đang chuẩn bị bản xem cho tệp mới. Học sinh vẫn tải bản hiện tại.');
        else if (payload.attachmentFailure) announceUpdate(payload.attachmentFailure);
        else if (previous?.updatingAttachment) announceUpdate('Đã cập nhật tệp và bản xem.');
        else if (previous?.processing && !payload.processing) announceUpdate(payload.previewReady ? 'Bản xem đã sẵn sàng.' : '');
        refreshButtons();
        if (payload.processing || payload.updatingAttachment) scheduleStatus();
    }

    function scheduleStatus() {
        clearTimeout(timer);
        timer = setTimeout(async () => {
            if (!id.value || busy) return;
            const version = requestVersion;
            try {
                const payload = await request(base + '/' + id.value + '/trang-thai');
                if (!busy && version === requestVersion) showPreview(payload);
            } catch (failure) {
                showError(failure.message);
                refreshButtons();
            }
        }, 2300);
    }

    async function submit(action) {
        if (busy) return;
        const data = new FormData(form);
        const uploading = Boolean(file.files.length);
        const edits = wordEdits();
        if (uploading && edits.length) {
            showError('Hãy lưu hoặc hủy phần sửa Word trước khi chọn tệp thay thế.');
            return;
        }
        if (edits.length) {
            data.set('wordChanges', new Blob([JSON.stringify({ version: wordVersion, edits })], { type: 'application/json' }));
        }
        const updatingFile = uploading || edits.length > 0;
        busy = true;
        requestVersion++;
        clearTimeout(timer);
        showError('');
        refreshButtons();
        if (updatingFile) announceUpdate('Đang lưu tệp…');
        try {
            const payload = await request(form.action, { method: 'POST', headers: csrf, body: data });
            id.value = payload.id;
            file.value = '';
            if (updatingFile) closeWordEditor();
            history.replaceState(null, '', base + '/' + payload.id + '/chinh-sua');
            showPreview(payload);
            if (updatingFile && !payload.updatingAttachment && !payload.processing) announceUpdate('Đã lưu tệp và bản xem.');
            if (updatingFile && payload.processing) announceUpdate('Đã lưu tệp. Đang chuẩn bị bản xem…');
            if (action === 'publish') {
                await request(base + '/' + payload.id + '/cong-bo', { method: 'POST', headers: csrf });
            }
            if (action === 'publish' || (action !== 'preview' && !updatingFile)) window.location.assign(form.dataset.manageUrl);
        } catch (failure) {
            showError(failure.message);
            announceUpdate('');
            if (latest) showPreview(latest);
            else status.textContent = 'Chọn lại tệp để xem trước.';
        } finally {
            busy = false;
            refreshButtons();
        }
    }

    if (audience) {
        subject.addEventListener('change', () => showTargets(true));
        audience.addEventListener('change', () => showTargets(true));
        year.addEventListener('change', () => showTargets(false));
        classField.addEventListener('change', refreshButtons);
        grade.addEventListener('change', refreshButtons);
        showTargets(true, year.dataset.saved, grade.dataset.saved);
    }
    file.addEventListener('change', () => {
        if (file.files.length && wordEdits().length) {
            file.value = '';
            showError('Hãy lưu hoặc hủy phần sửa Word trước khi chọn tệp thay thế.');
        }
        refreshButtons();
        if (audience && file.files.length) submit('preview');
    });
    editWord.addEventListener('click', openWordEditor);
    cancelWord.addEventListener('click', () => {
        closeWordEditor();
        editWord.focus();
    });
    field('title').addEventListener('input', showText);
    field('content').addEventListener('input', showText);
    form.addEventListener('submit', event => {
        event.preventDefault();
        submit(event.submitter?.value === 'publish' ? 'publish' : 'save');
    });
    showText();
    if (id.value) {
        busy = true;
        refreshButtons();
        request(base + '/' + id.value + '/trang-thai').then(showPreview)
            .catch(failure => showError(failure.message)).finally(() => {
                busy = false;
                refreshButtons();
            });
    }
}
