package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.common.Message;
import kr.ac.moyeotalk.common.BasketballRules;
import kr.ac.moyeotalk.server.ClientHandler;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.LongSupplier;

/** 초대와 5라운드 경기를 관리한다. 선택은 양쪽이 확정한 뒤에만 공개한다. */
public final class ArenaService {
    private final Map<String, Match> matches = new HashMap<>();
    private final Map<ClientHandler, Match> occupied = new HashMap<>();
    private final Function<String, ClientHandler> lookup;
    private final GameService games;
    private final LongSupplier clock;
    private final RockPaperScissorsGame rps = new RockPaperScissorsGame();
    private static final long INVITE_MS = 30_000, TURN_MS = 20_000, REVEAL_MS = 1_800;

    private static final class Match {
        final String id = UUID.randomUUID().toString();
        final String game;
        final ClientHandler[] players;
        final String[] choices = new String[2];
        final int[] score = new int[2], gauge = new int[2], combo = new int[2], hits = new int[2];
        int round;
        long since;
        boolean revealed;
        Match(String game, ClientHandler a, ClientHandler b, long now) {
            this.game = game; players = new ClientHandler[]{a, b}; since = now;
        }
    }

    public ArenaService(Function<String, ClientHandler> lookup, GameService games) {
        this(lookup, games, () -> System.nanoTime() / 1_000_000);
    }
    // 테스트에서는 단조 시계를 주입해 시간 제한과 슛 타이밍을 재현한다.
    public ArenaService(Function<String, ClientHandler> lookup, GameService games, LongSupplier clock) {
        this.lookup = lookup; this.games = games; this.clock = clock;
    }

    public synchronized void handle(ClientHandler client, Message message) {
        tick();
        String[] f = message.arguments().trim().split(" +");
        if (message.command().equals("ARENA_OPEN")) {
            require(f.length == 2, "게임과 상대를 선택하세요");
            require(Set.of("RPS", "CHAM", "BASKETBALL").contains(f[0]), "없는 게임입니다");
            if (occupied.containsKey(client)) { client.error("ARENA_BUSY", "진행 중인 게임이나 초대를 먼저 닫으세요"); return; }
            ClientHandler other = f[1].equals("BOT") ? null : lookup.apply(f[1]);
            if (!f[1].equals("BOT") && (other == null || other.isClosed())) {
                client.error("ARENA_OFFLINE", "상대방이 접속 중이 아닙니다"); return;
            }
            require(other != client, "자신에게 초대할 수 없습니다");
            if (other != null && occupied.containsKey(other)) { client.error("ARENA_BUSY", "상대방이 게임 중입니다"); return; }
            Match m = new Match(f[0], client, other, clock.getAsLong());
            matches.put(m.id, m); occupied.put(client, m);
            if (other == null) start(m);
            else {
                occupied.put(other, m);
                client.send("/ARENA_PENDING " + m.id + " " + m.game + " " + other.getUser().nickname());
                other.send("/ARENA_INVITE " + m.id + " " + m.game + " " + client.getUser().userId() + " " + client.getUser().nickname());
            }
            return;
        }
        require(f.length >= 1, "경기 ID가 필요합니다");
        Match m = matches.get(f[0]);
        // 종료 응답과 이미 전송한 상태 조회·창 닫기가 교차해도 오류 팝업을 만들지 않는다.
        if (m == null && (message.command().equals("ARENA_SYNC") || message.command().equals("ARENA_LEAVE"))) return;
        if (m == null || occupied.get(client) != m) { client.error("ARENA_GONE", "종료되었거나 참여하지 않은 경기입니다"); return; }
        int me = m.players[0] == client ? 0 : 1;
        switch (message.command()) {
            case "ARENA_ACCEPT" -> {
                require(f.length == 1 && m.round == 0 && me == 1, "초대받은 사람만 수락할 수 있습니다"); start(m);
            }
            case "ARENA_LEAVE" -> { require(f.length == 1, "인자를 확인하세요"); close(m, "CANCELLED"); }
            case "ARENA_SYNC" -> {
                require(f.length == 1, "인자를 확인하세요");
                if (m.round > 0 && !m.revealed) client.send("/ARENA_STATE " + m.id + " " + m.round + " " + (clock.getAsLong() - m.since));
            }
            case "ARENA_MOVE" -> {
                require(f.length == 3 && m.round > 0 && !m.revealed, "현재 선택할 수 없습니다");
                require(Integer.toString(m.round).equals(f[1]), "이미 지난 라운드입니다");
                require(m.choices[me] == null, "이미 선택했습니다");
                String choice = f[2];
                require(valid(m.game, choice), "올바른 선택이 아닙니다");
                m.choices[me] = choice;
                if (m.game.equals("BASKETBALL")) m.gauge[me] = BasketballRules.gauge(clock.getAsLong() - m.since, m.combo[me]);
                client.send("/ARENA_LOCKED " + m.id + " " + m.round);
                if (m.players[1] == null) {
                    m.choices[1] = switch (m.game) {
                        case "RPS" -> rps.computerChoice();
                        case "CHAM" -> ThreadLocalRandom.current().nextBoolean() ? "LEFT" : "RIGHT";
                        default -> "SHOOT";
                    };
                    m.gauge[1] = ThreadLocalRandom.current().nextInt(45, 96);
                }
                if (m.choices[0] != null && m.choices[1] != null) resolve(m);
            }
            default -> throw new IllegalArgumentException("없는 경기 명령입니다");
        }
    }
    private static void require(boolean ok, String message) { if (!ok) throw new IllegalArgumentException(message); }
    private boolean valid(String game, String choice) {
        return switch (game) { case "RPS" -> rps.isValid(choice); case "CHAM" -> Set.of("LEFT", "RIGHT").contains(choice); default -> choice.equals("SHOOT"); };
    }
    private void start(Match m) {
        for (int i = 0; i < 2; i++) if (m.players[i] != null) {
            ClientHandler other = m.players[1-i];
            m.players[i].send("/ARENA_START " + m.id + " " + m.game + " " + (other == null ? "BOT 모찌" : other.getUser().userId() + " " + other.getUser().nickname()));
        }
        next(m);
    }
    private void next(Match m) {
        m.round++; m.revealed = false; m.since = clock.getAsLong();
        Arrays.fill(m.choices, null); Arrays.fill(m.gauge, 0);
        String attacker = m.round % 2 == 1 ? m.players[0].getUser().userId() : m.players[1] == null ? "BOT" : m.players[1].getUser().userId();
        for (int i = 0; i < 2; i++) if (m.players[i] != null) {
            m.players[i].send("/ARENA_ROUND " + m.id + " " + m.round + " " + attacker + " 0 " + m.combo[i] + " " + m.combo[1-i]);
        }
    }
    private void resolve(Match m) {
        int[] points = new int[2];
        if (m.game.equals("BASKETBALL")) {
            for (int i = 0; i < 2; i++) {
                if (BasketballRules.hit(m.gauge[i], m.combo[i])) {
                    points[i] = BasketballRules.points(m.combo[i]);
                    m.combo[i]++; m.hits[i]++;
                } else {
                    m.combo[i] = 0;
                }
            }
        } else if (m.game.equals("CHAM")) {
            int attacker = (m.round - 1) % 2;
            points[m.choices[0].equals(m.choices[1]) ? attacker : 1-attacker] = 1;
        } else {
            String outcome = rps.judge(m.choices[0], m.choices[1]);
            if (!outcome.equals("DRAW")) points[outcome.equals("WIN") ? 0 : 1] = 1;
        }
        for (int i = 0; i < 2; i++) m.score[i] += points[i];
        m.revealed = true; m.since = clock.getAsLong();
        for (int i = 0; i < 2; i++) if (m.players[i] != null) m.players[i].send(
                "/ARENA_RESULT " + m.id + " " + m.round + " " + m.choices[i] + " " + m.choices[1-i]
                + " " + m.score[i] + " " + m.score[1-i] + " " + points[i] + " " + points[1-i]
                + " " + m.gauge[i] + " " + m.gauge[1-i] + " " + m.combo[i] + " " + m.combo[1-i]);
    }
    /** 기존 서버 감시 작업에서 호출하므로 경기별로 스레드나 타이머를 만들지 않는다. */
    public synchronized void tick() {
        long now = clock.getAsLong();
        for (Match m : new ArrayList<>(matches.values())) {
            if (Arrays.stream(m.players).anyMatch(p -> p != null && p.isClosed())) { close(m, "DISCONNECTED"); continue; }
            long elapsed = now - m.since;
            if ((m.round == 0 && elapsed >= INVITE_MS) || (m.round > 0 && !m.revealed && elapsed >= TURN_MS)) close(m, "TIMEOUT");
            else if (m.revealed && elapsed >= REVEAL_MS) {
                if (m.round < 5) next(m); else finish(m);
            }
        }
    }
    private void finish(Match m) {
        remove(m); // 중복 종료나 재전송으로 보상을 두 번 지급하지 않는다.
        for (int i = 0; i < 2; i++) if (m.players[i] != null) {
            String result = m.score[i] == m.score[1-i] ? "DRAW" : m.score[i] > m.score[1-i] ? "WIN" : "LOSE";
            int reward = games.completeArena(m.players[i], m.game, m.score[i], m.game.equals("BASKETBALL") ? m.hits[i] : m.score[i], result);
            m.players[i].send("/ARENA_END " + m.id + " " + result + " " + m.score[i] + " " + m.score[1-i] + " " + reward);
        }
    }
    private void broadcast(Match m, String text) { for (ClientHandler p : m.players) if (p != null) p.send(text); }
    private void remove(Match m) { matches.remove(m.id); for (ClientHandler p : m.players) if (p != null) occupied.remove(p, m); }
    private void close(Match m, String reason) { remove(m); broadcast(m, "/ARENA_CLOSED " + m.id + " " + reason); }
    public synchronized void disconnect(ClientHandler client) { Match m = occupied.get(client); if (m != null) close(m, "DISCONNECTED"); }
}
