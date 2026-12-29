package com.tttn.webthitracnghiem.quiz;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuizRulesTest {
    @Test
    void earnsPointsOnlyForCorrectAnswersUsingServerTime() {
        assertThat(QuizRules.score(true, 2000, QuizRules.Mode.LIVE)).isEqualTo(100);
        assertThat(QuizRules.score(true, 2001, QuizRules.Mode.SELF)).isEqualTo(75);
        assertThat(QuizRules.score(true, 5001, QuizRules.Mode.LIVE)).isEqualTo(50);
        assertThat(QuizRules.score(true, 8001, QuizRules.Mode.SELF)).isEqualTo(25);
        assertThat(QuizRules.score(true, 10_000, QuizRules.Mode.LIVE)).isEqualTo(25);
        assertThat(QuizRules.score(true, 10_001, QuizRules.Mode.LIVE)).isZero();
        assertThat(QuizRules.score(true, 10_001, QuizRules.Mode.SELF)).isEqualTo(10);
        assertThat(QuizRules.score(false, 0, QuizRules.Mode.SELF)).isZero();
    }

    @Test
    void answerRevealAndAdvanceAreSeparateFromResponseTime() {
        assertThat(QuizRules.revealAt(10_000)).isEqualTo(13_000);
        assertThat(QuizRules.advanceAt(10_000)).isEqualTo(15_000);
    }
}
