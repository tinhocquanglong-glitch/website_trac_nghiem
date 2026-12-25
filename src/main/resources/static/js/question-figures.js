const QuestionFigureEditor = (() => {
    const endpoint = '/question/ai-generate-from-file';
    const drafts = new WeakMap();

    function csrfHeaders() {
        const header = document.querySelector('meta[name="question-csrf-header"]')?.content;
        const token = document.querySelector('meta[name="question-csrf-token"]')?.content;
        return header && token ? { [header]: token } : {};
    }

    async function jsonRequest(url, body) {
        const response = await fetch(endpoint + url, {
            method: 'POST',
            headers: { ...csrfHeaders(), 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
        return response.json();
    }

    async function readAttachment(file) {
        if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type) || file.size > 8 * 1024 * 1024) {
            throw new Error('Chọn ảnh PNG, JPEG hoặc WebP tối đa 8 MB.');
        }
        const bitmap = await createImageBitmap(file);
        try {
            const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
            const canvas = document.createElement('canvas');
            canvas.width = Math.max(1, Math.round(bitmap.width * scale));
            canvas.height = Math.max(1, Math.round(bitmap.height * scale));
            const context = canvas.getContext('2d');
            context.fillStyle = 'white';
            context.fillRect(0, 0, canvas.width, canvas.height);
            context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
            let data = canvas.toDataURL('image/jpeg', 0.9);
            if (data.length > 1400000) data = canvas.toDataURL('image/jpeg', 0.72);
            if (data.length > 1400000) throw new Error('Ảnh quá lớn sau khi xử lý. Hãy chọn ảnh nhỏ hơn.');
            return data;
        } finally {
            bitmap.close();
        }
    }

    function mount(card, question, preview, onRegenerate) {
        const required = Boolean(preview);
        const state = { required, geometry: preview?.image ? question.geometry : null, view: 0, image: null, busy: false, dirty: false };
        drafts.set(card, state);
        const panel = document.createElement('fieldset');
        panel.className = 'border rounded p-2 mt-3';
        panel.innerHTML =
            '<legend class="w-auto px-1 small font-weight-bold">Hình câu hỏi</legend>' +
            '<p class="small text-muted mb-2" data-figure-state role="status"></p>' +
            '<div class="d-flex flex-wrap gap-2 align-items-center">' +
            '<label class="small mb-1">Đính kèm hoặc thay ảnh <input type="file" accept="image/png,image/jpeg,image/webp" class="form-control-file"></label>' +
            '<button type="button" class="btn btn-sm btn-outline-secondary ml-2" data-remove-figure>Bỏ hình</button>' +
            '<button type="button" class="btn btn-sm btn-outline-secondary ml-2" data-retry-figure>Tạo lại câu này</button></div>' +
            '<div class="row mt-2" data-figure-controls>' +
            '<label class="col-sm-4 small" data-figure-view-label>Góc nhìn <select class="form-control form-control-sm" data-figure-view>' +
            '<option value="0">Góc 1</option><option value="1">Góc 2</option>' +
            '<option value="2">Góc 3</option><option value="3">Góc 4</option></select></label>' +
            '<details class="col-sm-8 small"><summary>Sửa dữ kiện hoặc nhãn hình</summary>' +
            '<label class="d-block mt-2">Dữ kiện hình (JSON)<textarea class="form-control form-control-sm" rows="6" data-figure-spec></textarea></label>' +
            '<button type="button" class="btn btn-sm btn-outline-secondary" data-redraw-figure>Vẽ lại từ dữ kiện</button></details></div>';
        const previewBox = card.querySelector('.math-preview-box');
        const image = document.createElement('img');
        image.alt = 'Hình minh họa câu hỏi';
        image.className = 'my-2';
        image.style.maxWidth = 'min(100%, 440px)';
        image.style.maxHeight = '340px';
        previewBox.querySelector('.preview-title').after(image);
        previewBox.after(panel);
        const status = panel.querySelector('[data-figure-state]');
        const input = panel.querySelector('input[type=file]');
        const spec = panel.querySelector('[data-figure-spec]');
        const view = panel.querySelector('[data-figure-view]');
        const controls = panel.querySelector('[data-figure-controls]');
        const retry = panel.querySelector('[data-retry-figure]');
        const remove = panel.querySelector('[data-remove-figure]');
        controls.classList.toggle('d-none', !required);
        retry.hidden = !required;
        spec.value = question.geometry ? JSON.stringify(question.geometry, null, 2) : '';

        function show(url, message, error = false) {
            image.classList.toggle('d-none', !url);
            if (url) image.src = url;
            else image.removeAttribute('src');
            status.textContent = message;
            status.classList.toggle('text-danger', error);
            status.classList.toggle('text-muted', !error);
            remove.disabled = !url;
        }

        function updateView(geometry) {
            panel.querySelector('[data-figure-view-label]').classList.toggle('d-none', !geometry || geometry.kind === 'PLANE');
        }
        show(preview?.image, preview?.error || (preview?.image ? 'Hình đã dựng từ dữ kiện.' : 'Có thể gắn một ảnh vào đề.'), Boolean(preview?.error));
        updateView(question.geometry);
        spec.addEventListener('input', () => {
            state.dirty = true;
            status.textContent = 'Bấm Vẽ lại từ dữ kiện để kiểm tra thay đổi.';
        });

        async function redraw() {
            if (state.busy) return;
            state.busy = true;
            try {
                const geometry = JSON.parse(spec.value);
                const angle = Number(view.value);
                const result = await jsonRequest('/figure', { geometry, view: angle });
                if (!result.image) throw new Error(result.error || 'Chưa vẽ được hình.');
                Object.assign(state, { geometry, view: angle, dirty: false, image: null });
                input.value = '';
                updateView(geometry);
                show(result.image, 'Đã cập nhật bản xem hình.');
            } catch (problem) {
                state.dirty = true;
                show(null, problem.message, true);
            } finally {
                state.busy = false;
            }
        }
        view.addEventListener('change', redraw);
        panel.querySelector('[data-redraw-figure]').addEventListener('click', redraw);

        input.addEventListener('change', async () => {
            if (!input.files.length || state.busy) return;
            state.busy = true;
            try {
                const data = await readAttachment(input.files[0]);
                Object.assign(state, { image: data, geometry: null, dirty: false });
                show(data, 'Đang dùng ảnh đính kèm.');
            } catch (problem) {
                input.value = '';
                status.textContent = problem.message;
                status.classList.add('text-danger');
            } finally {
                state.busy = false;
            }
        });
        remove.addEventListener('click', () => {
            if (state.busy) return;
            Object.assign(state, { image: null, geometry: null, dirty: false });
            input.value = '';
            show(null, required ? 'Câu này cần hình trước khi lưu.' : 'Đã bỏ ảnh đính kèm.', required);
        });
        retry.addEventListener('click', async () => {
            if (state.busy) return;
            state.busy = true;
            retry.disabled = true;
            status.textContent = 'Đang tạo lại câu hỏi…';
            try {
                await onRegenerate();
            } catch (problem) {
                status.textContent = problem.message;
                status.classList.add('text-danger');
            } finally {
                state.busy = false;
                retry.disabled = false;
            }
        });
    }

    function payload(card) {
        const state = drafts.get(card);
        if (!state) return {};
        if (state.busy) throw new Error('Hãy đợi xử lý hình xong.');
        if (state.dirty) throw new Error('Cần vẽ lại hình sau khi sửa dữ kiện.');
        if (state.required && !state.geometry && !state.image) throw new Error('Cần hình hợp lệ trước khi lưu.');
        return { geometry: state.geometry, image: state.image, view: state.view, figureRequired: state.required };
    }

    return { mount, payload, csrfHeaders };
})();
