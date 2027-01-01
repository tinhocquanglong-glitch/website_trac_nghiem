window.bindClassroomQuizScanner = onCode => {
    const {get} = ClassroomQuiz;
    const dialog = get('scanner');
    const status = get('scanner-status');
    const video = get('scanner-video');
    const fileInput = get('scanner-file');
    const {base, qrDecoder} = get('play').dataset;
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d', {willReadFrequently: true});
    let decoder, stream, scanTimer, generation = 0;

    function loadDecoder() {
        if (!decoder) {
            decoder = new Promise((resolve, reject) => {
                const script = document.createElement('script');
                script.src = qrDecoder;
                script.onload = () => typeof window.jsQR === 'function' ? resolve(window.jsQR) : reject();
                script.onerror = reject;
                document.head.append(script);
            }).catch(() => {
                decoder = null;
                throw new Error('Không tải được bộ đọc QR. Hãy nhập mã tham gia.');
            });
        }
        return decoder;
    }

    function readCode(value) {
        const text = value.trim();
        if (/^[0-9]{8}$/.test(text)) return text;
        try {
            const link = new URL(text);
            const prefix = base + '/room/';
            if (!['http:', 'https:'].includes(link.protocol) || link.host !== location.host
                || !link.pathname.startsWith(prefix)) return null;
            const code = link.pathname.slice(prefix.length);
            return /^[0-9]{8}$/.test(code) ? code : null;
        } catch {
            return null;
        }
    }

    function readImage(decode, source, width, height, limit) {
        if (!width || !height) return null;
        const scale = Math.min(1, limit / Math.max(width, height));
        canvas.width = Math.max(1, Math.round(width * scale));
        canvas.height = Math.max(1, Math.round(height * scale));
        context.drawImage(source, 0, 0, canvas.width, canvas.height);
        const frame = context.getImageData(0, 0, canvas.width, canvas.height);
        return decode(frame.data, frame.width, frame.height)?.data ?? null;
    }

    function stopCamera() {
        clearTimeout(scanTimer);
        stream?.getTracks().forEach(track => track.stop());
        stream = null;
        video.srcObject = null;
        video.hidden = true;
    }

    function accept(value) {
        if (!value) return false;
        const code = readCode(value);
        if (!code) {
            status.textContent = 'Mã QR này không phải mã tham gia Quiz của hệ thống.';
            return false;
        }
        stopCamera();
        dialog.close();
        onCode(code);
        return true;
    }

    async function startCamera() {
        const current = ++generation;
        status.textContent = 'Đang mở camera…';
        if (!navigator.mediaDevices?.getUserMedia) {
            status.textContent = 'Bạn có thể chọn ảnh QR hoặc đóng cửa sổ để nhập mã.';
            return;
        }
        try {
            const decode = await loadDecoder();
            if (current !== generation || !dialog.open) return;
            const camera = await navigator.mediaDevices.getUserMedia({
                audio: false, video: {facingMode: {ideal: 'environment'}}
            });
            if (current !== generation || !dialog.open) {
                camera.getTracks().forEach(track => track.stop());
                return;
            }
            stream = camera;
            video.srcObject = camera;
            await video.play();
            if (current !== generation || !dialog.open) return;
            video.hidden = false;
            status.textContent = 'Đưa mã QR vào khung hình.';
            const scanFrame = () => {
                if (current !== generation || !dialog.open) return;
                const value = video.readyState >= 2
                    ? readImage(decode, video, video.videoWidth, video.videoHeight, 640)
                    : null;
                if (!accept(value)) scanTimer = window.setTimeout(scanFrame, 240);
            };
            scanFrame();
        } catch (error) {
            if (current !== generation || !dialog.open) return;
            stopCamera();
            status.textContent = error.message?.startsWith('Không tải được bộ đọc') ? error.message
                : 'Không mở được camera. Bạn có thể chọn ảnh QR hoặc nhập mã.';
        }
    }

    async function scanFile(file) {
        if (!file) return;
        stopCamera();
        const current = ++generation;
        status.textContent = 'Đang đọc mã trong ảnh…';
        const url = URL.createObjectURL(file);
        try {
            const source = new Image();
            source.src = url;
            const [decode] = await Promise.all([loadDecoder(), source.decode()]);
            if (current !== generation || !dialog.open) return;
            const result = readImage(decode, source, source.naturalWidth, source.naturalHeight, 1280);
            if (result) accept(result);
            else status.textContent = 'Không tìm thấy mã QR trong ảnh. Hãy chọn ảnh rõ hơn hoặc nhập mã.';
        } catch {
            if (current === generation && dialog.open) {
                status.textContent = 'Không đọc được ảnh QR. Hãy thử ảnh khác hoặc nhập mã.';
            }
        } finally {
            URL.revokeObjectURL(url);
        }
    }

    const scanButton = get('scan');
    scanButton.addEventListener('click', () => {
        dialog.showModal();
        startCamera();
    });
    get('scanner-close').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => {
        generation++;
        stopCamera();
        fileInput.value = '';
    });
    fileInput.addEventListener('change', () => {
        scanFile(fileInput.files[0]);
        fileInput.value = '';
    });
    window.addEventListener('pagehide', () => {
        generation++;
        stopCamera();
        if (dialog.open) dialog.close();
    });
    scanButton.disabled = false;
};
