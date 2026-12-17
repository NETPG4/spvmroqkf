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
    // 초대 대기 중에도 두 연결을 등록해 다른 경기와 중복으로 매칭되지 않게 한다.
    private final Map<ClientHandler, Match> occupied = new HashMap<>();
    private final Function<String, ClientHandler> lookup;
    private final GameService games;
    private final LongSupplier clock;
    private final RockPaperScissorsGame rps = new RockPaperScissorsGame();
    private static final int TOTAL_ROUNDS = 5;
    private static final long INVITE_MS = 30_000, TURN_MS = 20_000, REVEAL_MS = 1_800;

    private static final class Match {
        final String id = UUID.randomUUID().toString();
        final String game;
        final ClientHandler[] players;
        final String[] choices = new String[2];
        final int[] score = new int[2], gauge = new int[2], combo = new int[2], hits = new int[2];
        int round;
        // 초대 대기, 선택, 결과 공개 단계에 진입할 때마다 시간 측정 기준을 갱신한다.
        long phaseStartedAt;
        boolean revealed;
        Match(String game, ClientHandler a, ClientHandler b, long now) {
            this.game = game;
            players = new ClientHandler[]{a, b};
            phaseStartedAt = now;
        }

        // 참참참 화면의 공격자 표시와 서버 판정에 같은 교대 순서를 사용한다.
        int attackerIndex() {
            return (round - 1) % players.length;
        }
    }

    public ArenaService(Function<String, ClientHandler> lookup, GameService games) {
        this(lookup, games, () -> System.nanoTime() / 1_000_000);
    }
    // 테스트에서는 단조 시계를 주입해 시간 제한과 슛 타이밍을 재현한다.
    public ArenaService(Function<String, ClientHandler> lookup, GameService games, LongSupplier clock) {
        this.lookup = lookup;
        this.games = games;
        this.clock = clock;
    }

    public synchronized void handle(ClientHandler client, Message message) {
        // 주기 검사 사이에 도착한 요청도 제한 시간이 지났으면 먼저 만료 처리한다.
        tick();
        String[] fields = message.arguments().trim().split(" +");
        if (message.command().equals("ARENA_OPEN")) {
            openMatch(client, fields);
            return;
        }
        require(fields.length >= 1, "경기 ID가 필요합니다");
        Match match = matches.get(fields[0]);
        // 종료 응답과 이미 전송한 상태 조회·창 닫기가 교차해도 오류 팝업을 만들지 않는다.
        if (match == null && (message.command().equals("ARENA_SYNC") || message.command().equals("ARENA_LEAVE"))) return;
        if (match == null || occupied.get(client) != match) {
            client.error("ARENA_GONE", "종료되었거나 참여하지 않은 경기입니다");
            return;
        }
        int playerIndex = match.players[0] == client ? 0 : 1;
        switch (message.command()) {
            case "ARENA_ACCEPT" -> {
                require(fields.length == 1 && match.round == 0 && playerIndex == 1, "초대받은 사람만 수락할 수 있습니다");
                start(match);
            }
            case "ARENA_LEAVE" -> {
                require(fields.length == 1, "인자를 확인하세요");
                close(match, "CANCELLED");
            }
            case "ARENA_SYNC" -> {
                require(fields.length == 1, "인자를 확인하세요");
                if (match.round > 0 && !match.revealed) {
                    long elapsed = clock.getAsLong() - match.phaseStartedAt;
                    client.send("/ARENA_STATE " + match.id + " " + match.round + " " + elapsed);
                }
            }
            case "ARENA_MOVE" -> submitMove(match, playerIndex, fields);
            default -> throw new IllegalArgumentException("없는 경기 명령입니다");
        }
    }

    private void openMatch(ClientHandler client, String[] fields) {
        require(fields.length == 2, "게임과 상대를 선택하세요");
        require(Set.of("RPS", "CHAM", "BASKETBALL").contains(fields[0]), "없는 게임입니다");
        if (occupied.containsKey(client)) {
            client.error("ARENA_BUSY", "진행 중인 게임이나 초대를 먼저 닫으세요");
            return;
        }
        ClientHandler other = fields[1].equals("BOT") ? null : lookup.apply(fields[1]);
        if (!fields[1].equals("BOT") && (other == null || other.isClosed())) {
            client.error("ARENA_OFFLINE", "상대방이 접속 중이 아닙니다");
            return;
        }
        require(other != client, "자신에게 초대할 수 없습니다");
        if (other != null && occupied.containsKey(other)) {
            client.error("ARENA_BUSY", "상대방이 게임 중입니다");
            return;
        }
        Match match = new Match(fields[0], client, other, clock.getAsLong());
        matches.put(match.id, match);
        occupied.put(client, match);
        if (other == null) {
            start(match);
        } else {
            occupied.put(other, match);
            client.send("/ARENA_PENDING " + match.id + " " + match.game + " " + other.getUser().nickname());
            other.send("/ARENA_INVITE " + match.id + " " + match.game + " " + client.getUser().userId() + " " + client.getUser().nickname());
        }
    }

    private void submitMove(Match match, int playerIndex, String[] fields) {
        require(fields.length == 3 && match.round > 0 && !match.revealed, "현재 선택할 수 없습니다");
        require(Integer.toString(match.round).equals(fields[1]), "이미 지난 라운드입니다");
        require(match.choices[playerIndex] == null, "이미 선택했습니다");
        String choice = fields[2];
        require(isValidChoice(match.game, choice), "올바른 선택이 아닙니다");
        match.choices[playerIndex] = choice;
        // 화면에 표시된 값은 전송받지 않고 서버가 슛을 처리한 시점의 게이지로 판정한다.
        if (match.game.equals("BASKETBALL")) {
            long elapsed = clock.getAsLong() - match.phaseStartedAt;
            match.gauge[playerIndex] = BasketballRules.gauge(elapsed, match.combo[playerIndex]);
        }
        match.players[playerIndex].send("/ARENA_LOCKED " + match.id + " " + match.round);
        if (match.players[1] == null) {
            match.choices[1] = switch (match.game) {
                case "RPS" -> rps.computerChoice();
                case "CHAM" -> ThreadLocalRandom.current().nextBoolean() ? "LEFT" : "RIGHT";
                default -> "SHOOT";
            };
            match.gauge[1] = ThreadLocalRandom.current().nextInt(45, 96);
        }
        if (match.choices[0] != null && match.choices[1] != null) resolve(match);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    private boolean isValidChoice(String game, String choice) {
        return switch (game) {
            case "RPS" -> rps.isValid(choice);
            case "CHAM" -> Set.of("LEFT", "RIGHT").contains(choice);
            default -> choice.equals("SHOOT");
        };
    }

    private void start(Match match) {
        for (int i = 0; i < match.players.length; i++) {
            if (match.players[i] == null) continue;
            ClientHandler other = match.players[1 - i];
            String opponent = other == null ? "BOT 모찌"
                    : other.getUser().userId() + " " + other.getUser().nickname();
            match.players[i].send("/ARENA_START " + match.id + " " + match.game + " " + opponent);
        }
        startNextRound(match);
    }

    private void startNextRound(Match match) {
        match.round++;
        match.revealed = false;
        match.phaseStartedAt = clock.getAsLong();
        Arrays.fill(match.choices, null);
        Arrays.fill(match.gauge, 0);
        ClientHandler attackingPlayer = match.players[match.attackerIndex()];
        String attacker = attackingPlayer == null ? "BOT" : attackingPlayer.getUser().userId();
        for (int i = 0; i < match.players.length; i++) {
            if (match.players[i] == null) continue;
            match.players[i].send("/ARENA_ROUND " + match.id + " " + match.round + " " + attacker + " 0 " + match.combo[i] + " " + match.combo[1 - i]);
        }
    }

    private int[] calculatePoints(Match match) {
        int[] points = new int[2];
        if (match.game.equals("BASKETBALL")) {
            for (int i = 0; i < 2; i++) {
                if (BasketballRules.hit(match.gauge[i], match.combo[i])) {
                    points[i] = BasketballRules.points(match.combo[i]);
                    match.combo[i]++;
                    match.hits[i]++;
                } else {
                    match.combo[i] = 0;
                }
            }
        } else if (match.game.equals("CHAM")) {
            int attacker = match.attackerIndex();
            points[match.choices[0].equals(match.choices[1]) ? attacker : 1 - attacker] = 1;
        } else {
            String outcome = rps.judge(match.choices[0], match.choices[1]);
            if (!outcome.equals("DRAW")) points[outcome.equals("WIN") ? 0 : 1] = 1;
        }
        return points;
    }

    private void resolve(Match match) {
        int[] points = calculatePoints(match);
        for (int i = 0; i < points.length; i++) {
            match.score[i] += points[i];
        }
        match.revealed = true;
        match.phaseStartedAt = clock.getAsLong();

        // 결과는 각 수신자가 자기 값을 먼저 읽도록 두 선수의 순서를 바꿔 보낸다.
        for (int i = 0; i < match.players.length; i++) {
            if (match.players[i] == null) continue;
            match.players[i].send(
                "/ARENA_RESULT " + match.id + " " + match.round + " " + match.choices[i] + " " + match.choices[1 - i]
                + " " + match.score[i] + " " + match.score[1 - i] + " " + points[i] + " " + points[1 - i]
                + " " + match.gauge[i] + " " + match.gauge[1 - i] + " " + match.combo[i] + " " + match.combo[1 - i]);
        }
    }

    /** 기존 서버 감시 작업에서 호출하므로 경기별로 스레드나 타이머를 만들지 않는다. */
    public synchronized void tick() {
        long now = clock.getAsLong();
        for (Match match : new ArrayList<>(matches.values())) {
            if (Arrays.stream(match.players).anyMatch(p -> p != null && p.isClosed())) {
                close(match, "DISCONNECTED");
                continue;
            }
            long elapsed = now - match.phaseStartedAt;
            if (!match.revealed) {
                long timeout = match.round == 0 ? INVITE_MS : TURN_MS;
                if (elapsed >= timeout) close(match, "TIMEOUT");
            } else if (elapsed >= REVEAL_MS) {
                if (match.round < TOTAL_ROUNDS) {
                    startNextRound(match);
                } else {
                    finish(match);
                }
            }
        }
    }

    private void finish(Match match) {
        remove(match); // 중복 종료나 재전송으로 보상을 두 번 지급하지 않는다.
        for (int i = 0; i < match.players.length; i++) {
            if (match.players[i] == null) continue;
            String result = match.score[i] == match.score[1 - i] ? "DRAW" : match.score[i] > match.score[1 - i] ? "WIN" : "LOSE";
            int rewardUnits = match.game.equals("BASKETBALL") ? match.hits[i] : match.score[i];
            int reward = games.completeArena(match.players[i], match.game, match.score[i], rewardUnits, result);
            match.players[i].send("/ARENA_END " + match.id + " " + result + " " + match.score[i] + " " + match.score[1 - i] + " " + reward);
        }
    }

    private void broadcast(Match match, String text) {
        for (ClientHandler player : match.players) {
            if (player != null) player.send(text);
        }
    }

    private void remove(Match match) {
        matches.remove(match.id);
        for (ClientHandler player : match.players) {
            if (player != null) occupied.remove(player, match);
        }
    }

    private void close(Match match, String reason) {
        remove(match);
        broadcast(match, "/ARENA_CLOSED " + match.id + " " + reason);
    }

    public synchronized void disconnect(ClientHandler client) {
        Match match = occupied.get(client);
        if (match != null) close(match, "DISCONNECTED");
    }
}
