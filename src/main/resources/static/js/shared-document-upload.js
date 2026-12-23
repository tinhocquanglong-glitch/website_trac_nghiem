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
    let previewVersion = Date.now();

    function refreshButtons() {
        save.disabled = busy;
        if (file) file.disabled = busy;
        if (!publish) return;
        const validScope = audience.value === 'SCHOOL'
            || (audience.value === 'CLASSES' && classField.querySelector('input:enabled:checked'))
            || (audience.value === 'GRADE' && grade.value && !grade.disabled);
        publish.disabled = busy || !validScope || (latest?.fileName && !latest.previewReady)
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

    function showPreview(payload) {
        latest = payload;
        filename.textContent = payload.fileName;
        filename.hidden = !payload.fileName;
        status.hidden = payload.previewReady;
        status.textContent = payload.failure || (payload.processing ? 'Đang chuẩn bị bản xem…'
            : 'Chọn tệp để xem ngay tại đây.');
        frame.hidden = !payload.previewReady;
        openPreview.hidden = !payload.previewReady;
        if (payload.previewReady) {
            const url = base + '/' + payload.id + '/xem-truoc?v=' + previewVersion;
            openPreview.href = url;
            if (frame.getAttribute('src') !== url) frame.src = url;
        }
        refreshButtons();
        if (payload.processing) scheduleStatus();
    }

    function scheduleStatus() {
        clearTimeout(timer);
        timer = setTimeout(async () => {
            if (!id.value || busy) return;
            const version = previewVersion;
            try {
                const payload = await request(base + '/' + id.value + '/trang-thai');
                if (!busy && version === previewVersion) showPreview(payload);
            } catch (failure) {
                showError(failure.message);
                refreshButtons();
            }
        }, 2300);
    }

    async function submit(action) {
        if (busy) return;
        const data = new FormData(form);
        const uploading = Boolean(file?.files.length);
        busy = true;
        clearTimeout(timer);
        showError('');
        refreshButtons();
        if (uploading) {
            frame.hidden = true;
            openPreview.hidden = true;
            status.hidden = false;
            status.textContent = 'Đang tải tệp…';
            previewVersion = Date.now();
        }
        try {
            const payload = await request(form.action, { method: 'POST', headers: csrf, body: data });
            id.value = payload.id;
            if (file) file.value = '';
            history.replaceState(null, '', base + '/' + payload.id + '/chinh-sua');
            showPreview(payload);
            if (action === 'publish') {
                await request(base + '/' + payload.id + '/cong-bo', { method: 'POST', headers: csrf });
            }
            if (action !== 'preview') window.location.assign(form.dataset.manageUrl);
        } catch (failure) {
            showError(failure.message);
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
        file.addEventListener('change', () => { if (file.files.length) submit('preview'); });
        showTargets(true, year.dataset.saved, grade.dataset.saved);
    }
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
