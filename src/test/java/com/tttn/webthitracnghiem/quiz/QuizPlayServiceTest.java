package com.tttn.webthitracnghiem.quiz;

import com.tttn.webthitracnghiem.quiz.QuizData.Answer;
import com.tttn.webthitracnghiem.quiz.QuizData.Group;
import com.tttn.webthitracnghiem.quiz.QuizData.Identity;
import com.tttn.webthitracnghiem.quiz.QuizData.Item;
import com.tttn.webthitracnghiem.quiz.QuizPlayService.Reply;
import com.tttn.webthitracnghiem.quiz.QuizPlayService.Status;
import com.tttn.webthitracnghiem.quiz.QuizRules.Mode;
import com.tttn.webthitracnghiem.quiz.QuizRules.Phase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuizPlayServiceTest {
    private static final String CODE = "87654321";
    private static final Identity IDENTITY = new Identity("student", null);
    private ClassroomQuizRound round;
    private ClassroomQuizPlayer player;
    private QuizPlayService service;

    @BeforeEach
    void setUp() {
        var rounds = mock(ClassroomQuizRoundRepository.class);
        var players = mock(ClassroomQuizPlayerRepository.class);
        service = new QuizPlayService(rounds, players, null, null);
        round = new ClassroomQuizRound();
        round.code = CODE;
        round.ownerId = "teacher";
        round.phase = Phase.RUNNING;
        round.title = "Quiz";
        round.questionSeconds = 45;
        round.questionAt = System.currentTimeMillis() - 1500;
        round.groups = QuizData.encode(List.of(new Group(1, "8A", 32)));
        round.questions = QuizData.encode(List.of(new Item(null, "Question", List.of("A", "B", "C", "D"), 1, null, false)));
        player = new ClassroomQuizPlayer();
        player.classId = 1;
        player.displayName = "Student";
        player.questionAt = round.questionAt;
        when(rounds.findById(CODE)).thenReturn(Optional.of(round));
        when(rounds.lock(CODE)).thenReturn(Optional.of(round));
        when(players.findByRoundCodeAndIdentity(CODE, IDENTITY.key())).thenReturn(Optional.of(player));
        when(players.findByRoundCodeOrderById(CODE)).thenReturn(List.of(player));
    }

    @Test
    void liveReplacesTheChoiceUntilTheConfiguredDeadlineWithoutLeakingTheAnswer() {
        round.mode = Mode.LIVE;
        var first = service.answer(CODE, IDENTITY, new Reply(0, 0, false));
        assertThat(first.status()).isEqualTo(Status.QUESTION);
        assertThat(first.duration()).isEqualTo(45_000);
        assertThat(first.remaining()).isGreaterThan(10_000);
        var revised = service.answer(CODE, IDENTITY, new Reply(0, 1, false));
        assertThat(revised.choice()).isEqualTo(1);
        assertThat(revised.correct()).isNull();
        assertThat(revised.points()).isZero();
        assertThat(service.host(CODE, "teacher").participants().get(0).choice()).isNull();
        assertThat(QuizData.answers(player.answers)).hasSize(1);

        round.questionAt = System.currentTimeMillis() - 46_000;
        assertThatThrownBy(() -> service.answer(CODE, IDENTITY, new Reply(0, 2, false)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("hết thời gian");
        var result = service.state(CODE, IDENTITY);
        assertThat(result.status()).isEqualTo(Status.SENT);
        assertThat(result.choice()).isEqualTo(1);
        assertThat(result.points()).isPositive();
    }

    @Test
    void selfPacedCanReviseThenConfirmWithoutChangingTheRecordedSelectionTime() {
        round.mode = Mode.SELF;
        service.answer(CODE, IDENTITY, new Reply(0, 0, false));
        var latest = service.answer(CODE, IDENTITY, new Reply(0, 1, false));
        Answer choice = QuizData.answers(player.answers).get(0);
        assertThat(latest.status()).isEqualTo(Status.QUESTION);
        assertThat(latest.wasCorrect()).isNull();

        var confirmed = service.answer(CODE, IDENTITY, new Reply(0, 1, true));
        assertThat(confirmed.status()).isEqualTo(Status.FEEDBACK);
        assertThat(confirmed.correct()).isNull();
        assertThat(QuizData.answers(player.answers).get(0).when()).isEqualTo(choice.when());
        assertThat(service.answer(CODE, IDENTITY, new Reply(0, 2, false)).choice()).isEqualTo(1);
    }

    @Test
    void expiredSelfPacedQuestionWithNoChoiceRevealsThenAdvancesWithoutPoints() {
        round.mode = Mode.SELF;
        player.questionAt = System.currentTimeMillis() - 51_000;
        var feedback = service.state(CODE, IDENTITY);
        assertThat(feedback.status()).isEqualTo(Status.FEEDBACK);
        assertThat(feedback.correct()).isEqualTo(1);
        assertThat(feedback.choice()).isNull();
        assertThat(service.advance(CODE, IDENTITY, 0).status()).isEqualTo(Status.FINISHED);
        assertThat(service.state(CODE, IDENTITY).points()).isZero();
    }
}
