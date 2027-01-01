window.ClassroomQuiz = (() => {
    const get = id => document.getElementById('quiz-' + id);
    const node = (tag, value, className) => {
        const element = document.createElement(tag);
        if (value !== undefined) element.textContent = value;
        if (className) element.className = className;
        return element;
    };
    const action = (label, handler, secondary = true) => {
        const button = node('button', label, secondary ? 'quiz-secondary' : undefined);
        button.type = 'button';
        button.addEventListener('click', handler);
        return button;
    };
    async function request(url, body) {
        const headers = { Accept: 'application/json' };
        const options = { headers, cache: 'no-store' };
        if (body !== undefined) {
            const multipart = body instanceof FormData;
            if (!multipart) headers['Content-Type'] = 'application/json';
            headers[document.querySelector('[name="quiz-csrf-header"]').content] =
                document.querySelector('[name="quiz-csrf-token"]').content;
            Object.assign(options, { method: 'POST', body: multipart ? body : JSON.stringify(body) });
        }
        const response = await fetch(url, options);
        const data = await response.json().catch(() => null);
        if (!response.ok || !data) {
            const error = new Error(data?.message || 'Chưa kết nối được với phòng Quiz. Hãy thử lại.');
            error.status = response.status;
            throw error;
        }
        return data;
    }
    function alertAt(element, message) {
        element.textContent = message || '';
        element.hidden = !message;
    }
    function math(element, text) {
        element.textContent = text;
        if (typeof window.renderMathInElement === 'function') {
            window.renderMathInElement(element, {
                delimiters: [{left:'$$', right:'$$', display:true}, {left:'$',right:'$',display:false},
                    {left:'\\(',right:'\\)',display:false}, {left:'\\[',right:'\\]',display:true}],
                throwOnError: false, trust: false
            });
        }
    }
    function option(select, value, label, selected = false) {
        select.add(new Option(label, value, false, selected));
    }
    const letter = index => 'ABCD'[index];
    const modeLabel = mode => mode === 'LIVE' ? 'Cả lớp cùng nhịp' : 'Tự chơi';
    return {get, node, action, request, alertAt, math, option, letter, modeLabel};
})();
