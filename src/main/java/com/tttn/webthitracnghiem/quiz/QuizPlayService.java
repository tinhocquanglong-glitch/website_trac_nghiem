package com.tttn.webthitracnghiem.quiz;

import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.UserRepository;
import com.tttn.webthitracnghiem.service.DocumentSharingPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.tttn.webthitracnghiem.quiz.QuizData.*;
import static com.tttn.webthitracnghiem.quiz.QuizRules.*;

@Service
@Transactional(readOnly = true)
class QuizPlayService {
    private final ClassroomQuizRoundRepository rounds;
    private final ClassroomQuizPlayerRepository players;
    private final UserRepository users;
    private final EntityManager database;

    QuizPlayService(ClassroomQuizRoundRepository rounds, ClassroomQuizPlayerRepository players,
                    UserRepository users, EntityManager database) {
        this.rounds = rounds;
        this.players = players;
        this.users = users;
        this.database = database;
    }

    enum Status { WAITING, QUESTION, SENT, FEEDBACK, FINISHED }
    enum Action { START, NEXT, CLOSE }
    record GroupChoice(int id, String label) { }
    record Entry(String title, Mode mode, Phase phase, List<GroupChoice> classes, boolean guest, boolean joined) { }
    record QuestionView(String prompt, List<String> choices, boolean hasImage) { }
    record PlayerView(Status status, String title, Mode mode, String name, String classLabel, int index, int total,
                      long remaining, QuestionView question, Integer choice, Integer correct, Boolean wasCorrect,
                      long revealIn, long advanceIn, Integer added, int points, long right, int answered) { }
    record Row(String name, String classLabel, boolean guest, int answered, int points,
               Integer choice, Long elapsed, Integer added, boolean eligible) { }
    record Host(String title, Mode mode, Phase phase, int index, int total, long remaining, long roster,
                long signedIn, long guests, int responded, int eligible, QuestionView question, Integer correct,
                List<Row> participants) { }
    record Reply(int index, int choice) { }

    public Entry entry(String code, Identity identity) {
        var round = find(code);
        boolean joined = player(round, identity) != null;
        if (!joined && round.phase == Phase.CLOSED) throw conflict("Lượt Quiz đã kết thúc.");
        return new Entry(round.title, round.mode, round.phase, groups(round.groups).stream()
                .map(group -> new GroupChoice(group.id(), group.label())).toList(), identity.guest(), joined);
    }

    @Transactional
    public PlayerView join(String code, Identity identity, Guest guest) {
        var round = locked(code);
        long now = System.currentTimeMillis();
        var existing = player(round, identity);
        if (existing != null) return view(round, existing, now);
        if (round.phase == Phase.CLOSED) throw conflict("Lượt Quiz đã kết thúc.");
        if (players.countByRoundCode(code) >= 500) throw conflict("Phòng Quiz đã đủ người.");
        var player = new ClassroomQuizPlayer();
        player.round = round;
        player.identity = identity.key();
        player.guest = identity.guest();
        if (identity.guest()) {
            if (guest == null) throw invalid("Hãy nhập họ tên và chọn lớp.");
            player.displayName = required(guest.name(), 150, "Họ tên");
            player.classId = positive(guest.classId(), "lớp");
        } else {
            User user = users.findById(identity.username()).filter(User::isActive)
                    .filter(u -> DocumentSharingPolicy.hasRole(u, "ROLE_USER"))
                    .orElseThrow(() -> forbidden("Hãy tham gia bằng tài khoản học sinh."));
            var trackingClass = user.getTrackingClass();
            if (trackingClass == null || trackingClass.getSchool() == null
                    || !trackingClass.getSchool().getId().equals(round.schoolId)
                    || (trackingClass.getStatus() != null && trackingClass.getStatus() != 1)) {
                throw forbidden("Tài khoản chưa có lớp phù hợp để tham gia.");
            }
            player.displayName = required(user.getFullName(), 150, "Họ tên trong tài khoản");
            player.classId = trackingClass.getId();
        }
        if (groups(round.groups).stream().noneMatch(group -> group.id() == player.classId)) {
            throw forbidden("Lượt Quiz này dành cho các lớp giáo viên đã chọn.");
        }
        player.firstIndex = round.mode == Mode.LIVE && round.phase == Phase.RUNNING ? round.currentIndex + 1 : 0;
        player.currentIndex = 0;
        player.questionAt = round.mode == Mode.SELF ? now : 0;
        players.save(player);
        return view(round, player, now);
    }

    public PlayerView state(String code, Identity identity) {
        var round = find(code);
        return view(round, requirePlayer(round, identity), System.currentTimeMillis());
    }

    @Transactional
    public PlayerView answer(String code, Identity identity, Reply reply) {
        long submitted = System.currentTimeMillis();
        if (reply == null || reply.choice() < 0 || reply.choice() > 3) throw invalid("Hãy chọn một trong bốn đáp án.");
        var round = locked(code);
        var player = requirePlayer(round, identity);
        var history = answers(player.answers);
        if (at(history, reply.index()) != null) return view(round, player, System.currentTimeMillis());
        int index = round.mode == Mode.LIVE ? round.currentIndex : player.currentIndex;
        if (round.phase != Phase.RUNNING || index != reply.index() || index < player.firstIndex) {
            throw conflict("Câu này đã đóng hoặc chưa đến lượt của bạn.");
        }
        var items = items(round.questions);
        if (index < 0 || index >= items.size()) throw conflict("Câu này đã kết thúc.");
        long elapsed = submitted - (round.mode == Mode.LIVE ? round.questionAt : player.questionAt);
        if (elapsed < 0 || (round.mode == Mode.LIVE && elapsed > QUESTION_MS)) {
            throw conflict("Đã hết thời gian trả lời câu này.");
        }
        boolean correct = items.get(index).correct() == reply.choice();
        var saved = new ArrayList<>(history);
        saved.add(new Answer(index, reply.choice(), submitted, elapsed, correct, score(correct, elapsed, round.mode)));
        player.answers = encode(saved);
        return view(round, player, System.currentTimeMillis());
    }

    @Transactional
    public PlayerView advance(String code, Identity identity, int expectedIndex) {
        var round = locked(code);
        var player = requirePlayer(round, identity);
        long now = System.currentTimeMillis();
        if (round.mode != Mode.SELF || round.phase != Phase.RUNNING || expectedIndex != player.currentIndex) {
            return view(round, player, now);
        }
        var answer = at(answers(player.answers), player.currentIndex);
        if (answer == null || now < advanceAt(answer.when())) throw conflict("Đang chờ công bố đáp án.");
        player.currentIndex++;
        player.questionAt = now;
        return view(round, player, now);
    }

    public Host host(String code, String owner) {
        return hostView(owned(find(code), owner), System.currentTimeMillis());
    }

    @Transactional
    public Host control(String code, String owner, Action action, Integer expectedIndex) {
        var round = owned(locked(code), owner);
        long now = System.currentTimeMillis();
        if (action == null) throw invalid("Thiếu thao tác điều khiển.");
        switch (action) {
            case START -> {
                if (round.mode != Mode.LIVE || round.phase != Phase.WAITING) throw conflict("Lượt này đã bắt đầu.");
                if (players.countByRoundCode(code) == 0) throw conflict("Chưa có học sinh vào phòng.");
                round.phase = Phase.RUNNING;
                round.currentIndex = 0;
                round.questionAt = now;
            }
            case NEXT -> {
                if (round.mode != Mode.LIVE || round.phase != Phase.RUNNING || !Objects.equals(expectedIndex, round.currentIndex)) {
                    throw conflict("Câu hỏi đã thay đổi.");
                }
                if (now <= round.questionAt + QUESTION_MS) throw conflict("Học sinh vẫn đang trả lời.");
                if (round.currentIndex + 1 >= items(round.questions).size()) round.phase = Phase.CLOSED;
                else {
                    round.currentIndex++;
                    round.questionAt = now;
                }
            }
            case CLOSE -> round.phase = Phase.CLOSED;
        }
        return hostView(round, now);
    }

    public String image(String code, int index, Identity identity) {
        var round = find(code);
        var player = requirePlayer(round, identity);
        int current = round.mode == Mode.LIVE ? round.currentIndex : player.currentIndex;
        if (index != current || index < player.firstIndex || round.phase != Phase.RUNNING) {
            throw missing("Hình chưa khả dụng.");
        }
        return image(round, index);
    }

    public String hostImage(String code, int index, String owner) {
        return image(owned(find(code), owner), index);
    }

    private String image(ClassroomQuizRound round, int index) {
        var items = items(round.questions);
        if (index < 0 || index >= items.size()) throw missing("Không tìm thấy hình.");
        String id = items.get(index).image();
        if (id == null) throw missing("Không tìm thấy hình.");
        var image = database.find(ClassroomQuizImage.class, id);
        if (image == null) throw missing("Không tìm thấy hình.");
        return image.dataUrl;
    }

    private PlayerView view(ClassroomQuizRound round, ClassroomQuizPlayer player, long now) {
        var content = items(round.questions);
        var history = answers(player.answers);
        int points = history.stream().mapToInt(Answer::points).sum();
        long right = history.stream().filter(Answer::correct).count();
        String label = classLabel(groups(round.groups), player.classId);
        int index = round.mode == Mode.LIVE ? round.currentIndex : player.currentIndex;
        if (round.phase == Phase.CLOSED || index >= content.size()) {
            return new PlayerView(Status.FINISHED, round.title, round.mode, player.displayName, label, index, content.size(),
                    0, null, null, null, null, 0, 0, null, points, right, history.size());
        }
        if (round.phase == Phase.WAITING || index < player.firstIndex) {
            return new PlayerView(Status.WAITING, round.title, round.mode, player.displayName, label, index, content.size(),
                    0, null, null, null, null, 0, 0, null, points, right, history.size());
        }
        Item item = content.get(index);
        var answer = at(history, index);
        boolean live = round.mode == Mode.LIVE;
        long remaining = Math.max(0, (live ? round.questionAt : player.questionAt) + QUESTION_MS - now);
        if (live) {
            boolean closed = now > round.questionAt + QUESTION_MS;
            boolean submitted = answer != null;
            return new PlayerView(submitted || closed ? Status.SENT : Status.QUESTION, round.title, round.mode,
                    player.displayName, label, index, content.size(), remaining, question(item),
                    submitted ? answer.choice() : null, closed ? item.correct() : null,
                    closed && submitted ? answer.correct() : null, 0, 0, closed && submitted ? answer.points() : null,
                    submitted && !closed ? points - answer.points() : points,
                    submitted && !closed && answer.correct() ? right - 1 : right, history.size());
        }
        if (answer == null) {
            return new PlayerView(Status.QUESTION, round.title, round.mode, player.displayName, label, index, content.size(),
                    remaining, question(item), null, null, null, 0, 0, null, points, right, history.size());
        }
        boolean revealed = now >= revealAt(answer.when());
        return new PlayerView(Status.FEEDBACK, round.title, round.mode, player.displayName, label, index, content.size(),
                0, question(item), answer.choice(), revealed ? item.correct() : null, answer.correct(),
                Math.max(0, revealAt(answer.when()) - now), Math.max(0, advanceAt(answer.when()) - now),
                revealed ? answer.points() : null, revealed ? points : points - answer.points(),
                !revealed && answer.correct() ? right - 1 : right, history.size());
    }

    private Host hostView(ClassroomQuizRound round, long now) {
        var groups = groups(round.groups);
        var content = items(round.questions);
        var participants = players.findByRoundCodeOrderById(round.code);
        long guests = participants.stream().filter(p -> p.guest).count();
        int index = round.currentIndex;
        long remaining = round.mode == Mode.LIVE && round.phase == Phase.RUNNING
                ? Math.max(0, round.questionAt + QUESTION_MS - now) : 0;
        boolean showAnswers = round.phase == Phase.CLOSED || (index >= 0 && now > round.questionAt + QUESTION_MS);
        var rows = new ArrayList<Row>();
        int responded = 0;
        int eligible = 0;
        for (var player : participants) {
            var history = answers(player.answers);
            var last = at(history, index);
            if (last != null) responded++;
            boolean inQuestion = index >= player.firstIndex;
            if (inQuestion) eligible++;
            int points = history.stream().mapToInt(Answer::points).sum();
            if (!showAnswers && last != null) points -= last.points();
            rows.add(new Row(player.displayName, classLabel(groups, player.classId), player.guest, history.size(),
                    points,
                    showAnswers && last != null ? last.choice() : null,
                    showAnswers && last != null ? last.elapsed() : null,
                    showAnswers && last != null ? last.points() : null, inQuestion));
        }
        QuestionView question = index >= 0 ? question(content.get(index)) : null;
        Integer correct = showAnswers && index >= 0 ? content.get(index).correct() : null;
        return new Host(round.title, round.mode, round.phase, index, content.size(), remaining,
                groups.stream().mapToLong(Group::roster).sum(), participants.size() - guests, guests, responded, eligible,
                question, correct, rows);
    }

    private static QuestionView question(Item item) {
        return new QuestionView(item.prompt(), item.choices(), item.image() != null);
    }

    private static Answer at(List<Answer> answers, int index) {
        return answers.stream().filter(answer -> answer.index() == index).findFirst().orElse(null);
    }

    private static String classLabel(List<Group> groups, int classId) {
        return groups.stream().filter(group -> group.id() == classId).findFirst().orElseThrow().label();
    }

    private ClassroomQuizPlayer player(ClassroomQuizRound round, Identity identity) {
        return players.findByRoundCodeAndIdentity(round.code, identity.key()).orElse(null);
    }

    private ClassroomQuizPlayer requirePlayer(ClassroomQuizRound round, Identity identity) {
        var player = player(round, identity);
        if (player == null) throw forbidden("Bạn chưa tham gia phòng Quiz này.");
        return player;
    }

    private ClassroomQuizRound find(String code) {
        checkCode(code);
        return rounds.findById(code).orElseThrow(() -> missing("Mã Quiz không hợp lệ."));
    }

    private ClassroomQuizRound locked(String code) {
        checkCode(code);
        return rounds.lock(code).orElseThrow(() -> missing("Mã Quiz không hợp lệ."));
    }

    private static void checkCode(String code) {
        if (code == null || !code.matches("[0-9]{8}")) throw missing("Mã Quiz không hợp lệ.");
    }

    private static ClassroomQuizRound owned(ClassroomQuizRound round, String owner) {
        if (!round.ownerId.equals(owner)) throw missing("Không tìm thấy lượt Quiz.");
        return round;
    }
}
