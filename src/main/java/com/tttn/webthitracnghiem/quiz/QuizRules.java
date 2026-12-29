package com.tttn.webthitracnghiem.quiz;

final class QuizRules {
    static final long QUESTION_MS = 10_000;
    enum Mode { LIVE, SELF }
    enum Phase { WAITING, RUNNING, CLOSED }

    private QuizRules() { }

    static int score(boolean correct, long elapsed, Mode mode) {
        if (!correct || elapsed < 0) return 0;
        if (elapsed <= 2000) return 100;
        if (elapsed <= 5000) return 75;
        if (elapsed <= 8000) return 50;
        if (elapsed <= QUESTION_MS) return 25;
        return mode == Mode.SELF ? 10 : 0;
    }

    static long revealAt(long submittedAt) { return submittedAt + 3000; }
    static long advanceAt(long submittedAt) { return revealAt(submittedAt) + 2000; }
}
