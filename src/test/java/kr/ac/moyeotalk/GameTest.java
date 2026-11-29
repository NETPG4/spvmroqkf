package kr.ac.moyeotalk;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import kr.ac.moyeotalk.server.ChatServer;
import kr.ac.moyeotalk.server.game.*;

/** 실제 TCP로 C 명령어 연결, 보상 계산, 구매 및 사용자별 상태 분리를 검증한다. */
public final class GameTest {
    // 잔액 조회를 경계로 삼아 한 요청의 가변 개수 알림을 모두 읽는다.
    // 서버는 한 연결의 요청과 출력 큐 순서를 보존하므로 잠이나 확률적 대기가 필요 없다.
    private static List<String> request(RoomTest.Peer p, String command) throws IOException {
        p.send(command);
        p.send("/COIN_BALANCE");
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String line = p.in.readLine();
            if (line == null) throw new AssertionError("예상하지 않은 연결 종료");
            lines.add(line);
            if (line.startsWith("/COIN_BALANCE ")) return lines;
        }
        throw new AssertionError("응답 경계를 찾지 못함: " + lines);
    }

    private static void check(boolean condition, Object detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private static int balance(List<String> lines) {
        return Integer.parseInt(lines.get(lines.size() - 1).split(" ")[1]);
    }

    private static void error(RoomTest.Peer p, String command, String code) throws IOException {
        List<String> lines = request(p, command);
        check(lines.get(0).startsWith("/ERROR " + code + " "), lines);
    }

    public static void main(String[] args) throws Exception {
        // 무작위 선택과 독립적으로 모든 승패 조합과 무승부의 연승 유지 규칙을 확인한다.
        RockPaperScissorsGame rps = new RockPaperScissorsGame();
        String[] choices = {"ROCK", "PAPER", "SCISSORS"};
        String[][] outcomes = {{"DRAW", "LOSE", "WIN"}, {"WIN", "DRAW", "LOSE"}, {"LOSE", "WIN", "DRAW"}};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++)
            check(rps.judge(choices[i], choices[j]).equals(outcomes[i][j]), "가위바위보 판정");
        ChamChamChamGame cham = new ChamChamChamGame();
        for (String a : List.of("LEFT", "RIGHT")) for (String b : List.of("LEFT", "RIGHT"))
            check(cham.judge(a, b).equals(a.equals(b) ? "LOSE" : "WIN"), "참참참 판정");
        GameRecord records = new GameRecord();
        check(records.updateStreak("user1", "RPS", "WIN") == 1, "연승");
        check(records.updateStreak("user1", "RPS", "DRAW") == 1, "무승부 유지");
        check(records.updateStreak("user1", "RPS", "LOSE") == 0, "패배 초기화");

        ExecutorService runner = Executors.newSingleThreadExecutor();
        try (ChatServer server = new ChatServer(0)) {
            Future<?> serving = runner.submit(() -> {
                try { server.start(); } catch (IOException e) { throw new UncheckedIOException(e); }
            });
            try (RoomTest.Peer a = new RoomTest.Peer(server.getPort());
                 RoomTest.Peer b = new RoomTest.Peer(server.getPort())) {
                a.send("/GAME_LIST"); a.error("LOGIN_REQUIRED");
                a.login("user1", "테스터1", "/USER_LIST 1 user1 테스터1");
                b.login("user2", "테스터2", "/USER_LIST 2 user1 테스터1 user2 테스터2");
                a.expect("/USER_LIST 2 user1 테스터1 user2 테스터2");
                check(request(a, "/GAME_LIST").contains("/GAME_LIST RPS BASKETBALL CHAMCHAMCHAM"), "목록");
                error(a, "/GAME_RPS BAD", "INVALID_CHOICE");
                error(a, "/GAME_CHAM UP", "INVALID_DIRECTION");
                error(a, "/GAME_LIST extra", "BAD_REQUEST");
                error(a, "/COIN_UPDATE 999999", "FORBIDDEN");
                error(a, "/EMOTICON_BUY E99", "EMOTICON_NOT_FOUND");
                error(a, "/EMOTICON_BUY E01", "NOT_ENOUGH_COINS");
                error(a, "/EMOTICON_SEND room1 E01", "ROOM_NOT_FOUND");

                // 실제 무작위 결과를 기준으로 기대 보상을 누적한다. 승리를 고정 가정하지 않는다.
                int coins = 0;
                for (String game : List.of("RPS", "CHAMCHAMCHAM")) {
                    int streak = 0, best = 0;
                    for (int i = 0; i < 100; i++) {
                        List<String> lines = request(a, game.equals("RPS") ? "/GAME_RPS ROCK" : "/GAME_CHAM LEFT");
                        String result = lines.get(0).split(" ")[4];
                        if (result.equals("WIN")) { streak++; coins += game.equals("RPS") ? 10 : 5; }
                        else if (result.equals("LOSE")) streak = 0;
                        if (streak > best) { best = streak; coins += 5; }
                        check(lines.contains("/GAME_STREAK " + game + " " + streak), lines);
                        check(balance(lines) == coins, lines);
                    }
                }
                check(coins >= 30, "200회 게임 후 구매용 코인 부족");
                List<String> bought = request(a, "/EMOTICON_BUY E01");
                check(bought.equals(List.of("/EMOTICON_BUY_OK E01", "/COIN_UPDATE " + (coins - 30),
                        "/EMOTICON_MY 1 E01 웃음 😀", "/COIN_BALANCE " + (coins - 30))), bought);
                error(a, "/EMOTICON_BUY E01", "ALREADY_OWNED");
                check(balance(request(a, "/EMOTICON_MY")) == coins - 30, "중복 구매 차감");
                check(request(b, "/EMOTICON_MY").equals(List.of("/EMOTICON_MY 0", "/COIN_BALANCE 0")), "사용자 분리");
                check(request(b, "/GAME_RECORD").contains("/GAME_RECORD RPS 0 BASKETBALL 0 CHAMCHAMCHAM 0"), "기록 분리");

                request(a, "/GAME_BASKET_START");
                error(a, "/GAME_BASKET_START", "GAME_ALREADY_STARTED");
                error(b, "/GAME_BASKET_SHOOT", "GAME_NOT_STARTED");
                int score = 0;
                for (int i = 1; i <= 5; i++) {
                    List<String> shot = request(a, "/GAME_BASKET_SHOOT");
                    String[] fields = shot.get(0).split(" ");
                    int gauge = Integer.parseInt(fields[2]);
                    boolean hit = gauge >= 65 && gauge <= 80;
                    if (hit) score++;
                    check(fields[1].equals(hit ? "HIT" : "MISS"), shot);
                    check(Integer.parseInt(fields[3]) == score && Integer.parseInt(fields[4]) == 5 - i, shot);
                    if (i == 5) check(shot.contains("/GAME_BASKET_END " + score + " 5"), shot);
                }
                error(a, "/GAME_BASKET_SHOOT", "GAME_NOT_STARTED");
                request(a, "/GAME_BASKET_START");
                check(request(a, "/GAME_BASKET_QUIT").contains("/GAME_BASKET_QUIT OK"), "중단");
                error(a, "/GAME_BASKET_STATUS", "GAME_NOT_STARTED");
                server.close();
            }
            serving.get(3, TimeUnit.SECONDS);
        } finally { runner.shutdownNow(); }
        System.out.println("PASS: 게임 판정·실제 TCP 명령어·보상·구매·중복 차감 방지·사용자 상태 분리·농구 종료");
    }
}
