package com.tttn.webthitracnghiem.quiz;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuizRulesTest {
    @Test
    void earnsPointsOnlyForCorrectAnswersUsingServerTime() {
        for (long duration : new long[]{5000, 30_000, 300_000}) {
            assertThat(QuizRules.score(true, duration / 5, duration)).isEqualTo(100);
            assertThat(QuizRules.score(true, duration / 5 + 1, duration)).isEqualTo(75);
            assertThat(QuizRules.score(true, duration / 2 + 1, duration)).isEqualTo(50);
            assertThat(QuizRules.score(true, duration * 4 / 5 + 1, duration)).isEqualTo(25);
            assertThat(QuizRules.score(true, duration - 1, duration)).isEqualTo(25);
            assertThat(QuizRules.score(true, duration, duration)).isZero();
            assertThat(QuizRules.score(false, 0, duration)).isZero();
        }
    }

    @Test
    void teacherCanChooseSecondsWithinTheSupportedRange() {
        assertThat(QuizRules.validateSeconds(5)).isEqualTo(5);
        assertThat(QuizRules.validateSeconds(300)).isEqualTo(300);
        assertThatThrownBy(() -> QuizRules.validateSeconds(4)).hasMessageContaining("5 đến 300");
        assertThatThrownBy(() -> QuizRules.validateSeconds(301)).hasMessageContaining("5 đến 300");
    }

    @Test
    void answerRevealAndAdvanceAreSeparateFromResponseTime() {
        assertThat(QuizRules.revealAt(10_000)).isEqualTo(13_000);
        assertThat(QuizRules.advanceAt(10_000)).isEqualTo(15_000);
    }
}
