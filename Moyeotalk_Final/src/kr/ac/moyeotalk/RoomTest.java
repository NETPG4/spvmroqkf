package kr.ac.moyeotalk;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import kr.ac.moyeotalk.server.ChatServer;
import kr.ac.moyeotalk.server.chat.RoomManager;
import kr.ac.moyeotalk.server.game.CoinService;
import kr.ac.moyeotalk.server.game.EmoticonService;
import kr.ac.moyeotalk.server.game.GameService;

/** 실제 TCP로 채팅방, 메시지, 읽음, 삭제, 공지, 이모티콘 전송, 방 목록, 연결 끊김 처리를 확인하는 테스트. */
public final class RoomTest {
    // 테스트용 사용자 한 명. 서버에 접속해서 보내고 받는다.
    static final class Peer implements AutoCloseable {
        final Socket socket;
        final BufferedReader in;
        final PrintWriter out;

        Peer(int port) throws IOException {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(3000); // 응답이 안 오면 3초 뒤 실패
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            expect("/WELCOME MOYEOTALK");
        }

        void send(String line) { out.println(line); }

        void expect(String expected) throws IOException {
            String actual = in.readLine();
            if (!expected.equals(actual)) throw new AssertionError("expected=" + expected + ", actual=" + actual);
        }

        void error(String code) throws IOException {
            String line = in.readLine();
            if (line == null || !line.startsWith("/ERROR " + code + " ")) throw new AssertionError(code + " 기대, 실제=" + line);
        }

        // 로그인 성공 응답과 그때 오는 접속자 목록 알림을 받아 둔다.
        void login(String id, String nick, String firstList) throws IOException {
            send("/LOGIN " + id + " " + nick);
            expect("/LOGIN_OK " + id + " " + nick);
            expect(firstList);
        }

        // /ROOM_LIST를 보내고 /ROOM_INFO 줄들을 모아서 돌려준다. 마지막 줄의 개수가 줄 수와 같은지도 확인한다.
        List<String> roomList() throws IOException {
            send("/ROOM_LIST");
            List<String> rooms = new ArrayList<>();
            String line;
            while ((line = in.readLine()) != null && line.startsWith("/ROOM_INFO ")) rooms.add(line);
            if (!("/ROOM_LIST_END " + rooms.size()).equals(line)) throw new AssertionError("목록 끝 줄이 이상함: " + line);
            return rooms;
        }

        @Override public void close() throws IOException { socket.close(); }
    }

    static void all(String line, Peer... peers) throws IOException {
        for (Peer p : peers) p.expect(line);
    }

    public static void main(String[] args) throws Exception {
        ExecutorService runner = Executors.newSingleThreadExecutor();
        // 이모티콘 전송 확인용: user1만 E01(웃음)을 산 상태로 만든다. 게임으로 코인을 벌지 않아도 되게 직접 지급한다.
        CoinService coins = new CoinService();
        EmoticonService shop = new EmoticonService(coins);
        coins.addCoins("user1", 100);
        if (!shop.buy("user1", "E01").equals("OK")) throw new AssertionError("테스트용 구매 실패");
        GameService games = new GameService() {
            @Override public EmoticonService getEmoticonService() { return shop; }
        };
        try (ChatServer server = new ChatServer(0, new RoomManager(), games)) {
            Future<?> serving = runner.submit(() -> { try { server.start(); } catch (IOException e) { throw new UncheckedIOException(e); } });
            try (Peer a = new Peer(server.getPort()); Peer b = new Peer(server.getPort()); Peer c = new Peer(server.getPort())) {
                // 로그인: 새 사용자가 들어올 때마다 기존 사용자도 목록 알림을 받는다.
                a.login("user1", "테스터1", "/USER_LIST 1 user1 테스터1");
                b.login("user2", "테스터2", "/USER_LIST 2 user1 테스터1 user2 테스터2");
                a.expect("/USER_LIST 2 user1 테스터1 user2 테스터2");
                c.login("user3", "테스터3", "/USER_LIST 3 user1 테스터1 user2 테스터2 user3 테스터3");
                a.expect("/USER_LIST 3 user1 테스터1 user2 테스터2 user3 테스터3");
                b.expect("/USER_LIST 3 user1 테스터1 user2 테스터2 user3 테스터3");

                // 방 만들기: 방 이름의 공백은 유지되고, 중복 ID와 잘못된 요청은 거부한다.
                a.send("/CREATE_ROOM room1 우리  방"); a.expect("/ROOM_CREATED room1 우리  방");
                a.send("/CREATE_ROOM room1 또 방"); a.error("DUPLICATE_ROOM");
                a.send("/CREATE_ROOM bad!id 이름"); a.error("BAD_REQUEST");
                a.send("/CREATE_ROOM room2"); a.error("BAD_REQUEST");
                a.send("/CREATE_ROOM room2 " + "긴".repeat(31)); a.error("BAD_REQUEST");

                // 방에 들어가지 않은 사람은 채팅, 읽음, 삭제, 공지를 할 수 없다.
                c.send("/JOIN_ROOM nothing"); c.error("ROOM_NOT_FOUND");
                c.send("/CHAT room1 user3 몰래"); c.error("NOT_IN_ROOM");
                c.send("/READ_THROUGH room1 1"); c.error("NOT_IN_ROOM");
                c.send("/READ_MESSAGE room1 1"); c.error("NOT_IN_ROOM");
                c.send("/DELETE_MESSAGE room1 1"); c.error("NOT_IN_ROOM");
                c.send("/DELETE_ROOM room1"); c.error("NOT_IN_ROOM");
                c.send("/SET_NOTICE room1 몰래 공지"); c.error("NOT_IN_ROOM");
                c.send("/EMOTICON_SEND room1 E01"); c.error("NOT_IN_ROOM");
                c.send("/CHAT room1 user1 사칭"); c.error("SENDER_MISMATCH");

                // 입장: 중복 입장은 거부하고, 성공하면 기존 사람에게만 알린다.
                b.send("/JOIN_ROOM room1"); b.expect("/JOIN_OK room1 우리  방");
                a.expect("/ROOM_JOINED room1 user2 테스터2");
                b.send("/JOIN_ROOM room1"); b.error("ALREADY_IN_ROOM");
                c.send("/JOIN_ROOM room1"); c.expect("/JOIN_OK room1 우리  방");
                a.expect("/ROOM_JOINED room1 user3 테스터3");
                b.expect("/ROOM_JOINED room1 user3 테스터3");

                // 채팅: 보낸 사람을 포함해 모두 받고, 메시지 번호가 1부터 붙으며 본문 공백이 유지된다.
                a.send("/CHAT room1 user1 안녕  하세요");
                all("/CHAT room1 1 user1 안녕  하세요", a, b, c);
                b.send("/CHAT room1 user2 반가워요");
                all("/CHAT room1 2 user2 반가워요", a, b, c);

                // 읽음: 읽을 때마다 방 전체가 안 읽은 사람 수를 받는다. (1번 메시지는 보낸 사람 a가 이미 읽은 상태)
                b.send("/READ_MESSAGE room1 1");
                all("/MESSAGE_READ room1 1 user2 1", a, b, c);
                c.send("/READ_MESSAGE room1 1");
                all("/MESSAGE_READ room1 1 user3 0", a, b, c);

                // 이미 읽은 메시지를 다시 읽거나 자기 메시지를 읽으면 아무 알림도 없다.
                // 바로 다음에 보낸 요청의 응답이 첫 줄로 오면 중간에 알림이 없었다는 뜻이다.
                b.send("/READ_MESSAGE room1 1"); b.send("/READ_MESSAGE room1 99"); b.error("MESSAGE_NOT_FOUND");
                b.send("/READ_MESSAGE room1 abc"); b.error("BAD_REQUEST");
                a.send("/READ_MESSAGE room1 1");
                a.send("/READ_MESSAGE room1 2");
                all("/MESSAGE_READ room1 2 user1 1", a, b, c);

                // 메시지 삭제: 보낸 사람만 지울 수 있고, 지운 뒤에는 읽음 처리도 할 수 없다.
                a.send("/DELETE_MESSAGE room1 2"); a.error("FORBIDDEN");
                b.send("/DELETE_MESSAGE room1 2");
                all("/MESSAGE_DELETED room1 2 user2", a, b, c);
                b.send("/DELETE_MESSAGE room1 2"); b.error("MESSAGE_NOT_FOUND");
                c.send("/READ_MESSAGE room1 2"); c.error("MESSAGE_NOT_FOUND");

                // 길이 제한: 번호가 붙은 전달 줄이 8192자를 넘으면 저장하기 전에 거부해서 번호가 비지 않는다.
                // 요청은 8191자로 보낸다. 8192자면 Windows의 CRLF(\r\n) 줄바꿈에서 서버가 요청 자체를 길이 초과로 보고 연결을 끊는다.
                // 요청이 8191자이면 번호(한 자리)가 붙은 전달 줄은 8193자가 되어 8192자를 넘는다.
                a.send("/CHAT room1 user1 " + "x".repeat(8191 - "/CHAT room1 user1 ".length())); a.error("BAD_REQUEST");
                a.send("/CHAT room1 user1 다시");
                all("/CHAT room1 3 user1 다시", a, b, c);

                // 이모티콘 전송: 산 사람만 보낼 수 있고, 일반 메시지처럼 번호를 받아 읽음 처리와 삭제가 된다.
                a.send("/EMOTICON_SEND room1 E01");
                all("/EMOTICON room1 4 user1 E01 😀", a, b, c);
                b.send("/EMOTICON_SEND room1 E01"); b.error("EMOTICON_NOT_OWNED");
                a.send("/EMOTICON_SEND room1 E99"); a.error("EMOTICON_NOT_FOUND");
                // 방을 다시 열면 도착한 범위만 반영하고, 같은 요청을 반복해도 알림은 한 번만 보낸다.
                b.send("/READ_THROUGH room1 3");
                all("/READ_COUNTS room1 3 1", a, b, c);
                b.send("/READ_THROUGH room1 3");
                b.send("/READ_THROUGH room1 5"); b.error("MESSAGE_NOT_FOUND");
                c.send("/READ_THROUGH room1 4");
                all("/READ_COUNTS room1 3 0 4 1", a, b, c);
                b.send("/READ_MESSAGE room1 4");
                all("/MESSAGE_READ room1 4 user2 0", a, b, c);
                a.send("/DELETE_MESSAGE room1 4");
                all("/MESSAGE_DELETED room1 4 user1", a, b, c);

                // 공지: 방장(user1)만 올리고 지울 수 있고, 방 전체가 받는다. 너무 긴 공지는 거부한다.
                b.send("/SET_NOTICE room1 내 맘대로 공지"); b.error("FORBIDDEN");
                a.send("/SET_NOTICE room1 " + "공".repeat(101)); a.error("BAD_REQUEST");
                a.send("/SET_NOTICE room1 시험  공지입니다");
                all("/NOTICE room1 user1 시험  공지입니다", a, b, c);

                // 퇴장: 나간 사람은 방 알림과 채팅을 받지 않고 다시 쓸 수도 없다.
                c.send("/LEAVE_ROOM room1"); c.expect("/LEAVE_OK room1");
                a.expect("/ROOM_LEFT room1 user3"); b.expect("/ROOM_LEFT room1 user3");
                c.send("/LEAVE_ROOM room1"); c.error("NOT_IN_ROOM");
                c.send("/CHAT room1 user3 나감"); c.error("NOT_IN_ROOM");

                // c가 없는 사이에 올라온 메시지(5번)는 c가 못 본 것이므로, 다시 입장한 c는 안 읽은 사람 수에 끼지 않는다.
                a.send("/CHAT room1 user1 c가 없는 사이"); all("/CHAT room1 5 user1 c가 없는 사이", a, b);

                // 다시 입장하면 입장 성공 다음에 현재 공지를 본인에게만 보내 준다.
                c.send("/JOIN_ROOM room1");
                c.expect("/JOIN_OK room1 우리  방");
                c.expect("/NOTICE room1 user1 시험  공지입니다");
                a.expect("/ROOM_JOINED room1 user3 테스터3"); b.expect("/ROOM_JOINED room1 user3 테스터3");
                b.send("/READ_MESSAGE room1 5");
                all("/MESSAGE_READ room1 5 user2 0", a, b, c);

                // 공지 삭제: 내용 없이 보내면 지워지고, 다시 입장해도 공지가 오지 않는다.
                a.send("/SET_NOTICE room1");
                all("/NOTICE_CLEARED room1 user1", a, b, c);

                // 방별 구분: room2의 채팅은 room2 사람에게만 가고, room1 사람은 받지 않는다.
                a.send("/CREATE_ROOM room2 혼자방"); a.expect("/ROOM_CREATED room2 혼자방");
                a.send("/CHAT room2 user1 room2 첫 글"); a.expect("/CHAT room2 1 user1 room2 첫 글");
                // b의 다음 응답이 /CHAT이 아니라 방 목록이면 room2 메시지가 새어 나가지 않은 것이다.
                List<String> rooms = b.roomList();
                if (!rooms.equals(List.of("/ROOM_INFO room1 3 user1 우리  방", "/ROOM_INFO room2 1 user1 혼자방")))
                    throw new AssertionError("방 목록이 다름: " + rooms);

                // 방 삭제: 방장이 아니면 거부하고, 방장이 지우면 방 안 모든 사람이 알림을 받고 방이 사라진다.
                b.send("/DELETE_ROOM room1"); b.error("FORBIDDEN");
                a.send("/DELETE_ROOM room1");
                all("/ROOM_DELETED room1 user1", a, b, c);
                b.send("/CHAT room1 user2 지워진 방"); b.error("ROOM_NOT_FOUND");
                b.send("/JOIN_ROOM room1"); b.error("ROOM_NOT_FOUND");
                if (!c.roomList().equals(List.of("/ROOM_INFO room2 1 user1 혼자방"))) throw new AssertionError("삭제 후 목록");
                c.send("/ROOM_LIST 인자"); c.error("BAD_REQUEST");

                // 마지막 사람이 나가면 방도 없어진다.
                a.send("/LEAVE_ROOM room2"); a.expect("/LEAVE_OK room2");
                if (!b.roomList().isEmpty()) throw new AssertionError("빈 방이 남아 있음");

                // 방 개수 제한: 50개까지만 만들 수 있다.
                for (int i = 1; i <= 50; i++) { a.send("/CREATE_ROOM many" + i + " 방" + i); a.expect("/ROOM_CREATED many" + i + " 방" + i); }
                a.send("/CREATE_ROOM many51 방51"); a.error("ROOM_LIMIT");
                if (b.roomList().size() != 50) throw new AssertionError("방이 50개가 아님");

                // 연결이 갑자기 끊기면 방에서 빠지고, 혼자 있던 방은 없어진다. 방 알림이 목록 알림보다 먼저 온다.
                b.send("/JOIN_ROOM many1"); b.expect("/JOIN_OK many1 방1");
                a.expect("/ROOM_JOINED many1 user2 테스터2");
                b.send("/CREATE_ROOM lonely 혼자"); b.error("ROOM_LIMIT");
                a.send("/DELETE_ROOM many2"); a.expect("/ROOM_DELETED many2 user1");
                b.send("/CREATE_ROOM lonely 혼자"); b.expect("/ROOM_CREATED lonely 혼자");
                b.close();
                a.expect("/ROOM_LEFT many1 user2");
                a.expect("/USER_LIST 2 user1 테스터1 user3 테스터3");
                c.expect("/USER_LIST 2 user1 테스터1 user3 테스터3");
                List<String> after = a.roomList();
                if (after.size() != 49 || after.stream().anyMatch(s -> s.contains("lonely")))
                    throw new AssertionError("끊긴 사용자의 빈 방이 남아 있음: " + after.size());

                server.close();
            }
            serving.get(3, TimeUnit.SECONDS);
        } finally { runner.shutdownNow(); }
        System.out.println("PASS: 방 생성·입장·퇴장·삭제, 메시지 번호·읽음·삭제, 길이 제한, 공지, 이모티콘 전송, 방 목록, 방별 구분, 방 개수 제한, 빈 방 정리");
    }
}
