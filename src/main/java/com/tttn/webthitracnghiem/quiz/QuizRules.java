package com.tttn.webthitracnghiem.quiz;

final class QuizRules {
    static final int DEFAULT_SECONDS = 30;
    static final int MIN_SECONDS = 5;
    static final int MAX_SECONDS = 300;
    enum Mode { LIVE, SELF }
    enum Phase { WAITING, RUNNING, CLOSED }

    private QuizRules() { }

    static int validateSeconds(int seconds) {
        if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
            throw QuizData.invalid("Thời gian mỗi câu cần từ " + MIN_SECONDS + " đến " + MAX_SECONDS + " giây.");
        }
        return seconds;
    }

    static int score(boolean correct, long elapsed, long duration) {
        if (!correct || elapsed < 0 || elapsed >= duration) return 0;
        if (elapsed * 5 <= duration) return 100;
        if (elapsed * 2 <= duration) return 75;
        if (elapsed * 5 <= duration * 4) return 50;
        return 25;
    }

    static long revealAt(long submittedAt) { return submittedAt + 3000; }
    static long advanceAt(long submittedAt) { return revealAt(submittedAt) + 2000; }
}
