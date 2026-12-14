package kr.ac.moyeotalk.server;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import kr.ac.moyeotalk.server.chat.RoomManager;
import kr.ac.moyeotalk.server.game.GameService;

/** 실제 명령 분배와 전송 스레드를 메모리 소켓으로 검증한다. TCP 자체 검증은 아니다. */
public final class ArenaIntegrationTest {
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
    public static void main(String[] args) throws Exception {
        try (Fixture f = new Fixture(new RoomManager(), 30000, 3000);
             Peer a = f.connect(); Peer b = f.connect()) {
            a.send("/LOGIN user1 테스터1"); a.expect("/LOGIN_OK user1 테스터1"); a.expect("/USER_LIST 1 user1 테스터1");
            b.send("/LOGIN user2 테스터2"); b.expect("/LOGIN_OK user2 테스터2");
            a.expect("/USER_LIST 2 user1 테스터1 user2 테스터2"); b.expect("/USER_LIST 2 user1 테스터1 user2 테스터2");
            // 기존 구매 실패를 재현한다. 서버 잔액이 0이면 구매할 수 없다.
            a.send("/EMOTICON_BUY E01"); a.error("NOT_ENOUGH_COINS");
            String id = invite(a,b,"RPS");
            a.send("/ARENA_ACCEPT " + id); a.error("BAD_REQUEST");
            a.send("/ARENA_OPEN CHAM user2"); a.error("ARENA_BUSY");
            b.send("/ARENA_ACCEPT " + id); starts(a,b,id,"RPS");
            play(f,a,b,id,"RPS");
            // 실제 서버가 적립한 55코인으로 구매하고, 차감·보유·중복 구매를 검증한다.
            a.send("/EMOTICON_BUY E01"); a.expect("/EMOTICON_BUY_OK E01"); a.expect("/COIN_UPDATE 25"); a.expect("/EMOTICON_MY 1 E01 웃음 😀");
            a.send("/EMOTICON_BUY E01"); a.error("ALREADY_OWNED");
            a.send("/CREATE_ROOM test 테스트방"); prefix(a,"/ROOM_CREATED ");
            b.send("/JOIN_ROOM test");
            // 방 알림을 모두 비운 뒤 이모티콘 전송이 양쪽에 같은 ID로 도착하는지 검사한다.
            drainTo(b,"/JOIN_OK"); drainTo(a,"/ROOM_JOINED");
            a.send("/EMOTICON_SEND test E01");
            String emo = drainTo(a,"/EMOTICON "); check(emo.endsWith("user1 E01 😀"),emo);
            check(emo.equals(drainTo(b,"/EMOTICON ")),"상대 이모티콘 불일치");
            for(String game : new String[]{"CHAM","BASKETBALL"}) {
                id=invite(a,b,game); b.send("/ARENA_ACCEPT "+id); starts(a,b,id,game);play(f,a,b,id,game);
            }
            id=invite(a,b,"CHAM");b.send("/ARENA_LEAVE "+id);a.expect("/ARENA_CLOSED "+id+" CANCELLED");b.expect("/ARENA_CLOSED "+id+" CANCELLED");
            id=invite(a,b,"RPS");f.time.addAndGet(30001);f.server.arena.tick();a.expect("/ARENA_CLOSED "+id+" TIMEOUT");b.expect("/ARENA_CLOSED "+id+" TIMEOUT");
            a.send("/ARENA_ACCEPT "+id);a.error("ARENA_GONE");
            // 봇 경기의 결과도 같은 서버 경로에서 생성한다.
            a.send("/ARENA_OPEN CHAM BOT");String[] start=prefix(a,"/ARENA_START ").split(" ");id=start[1];prefix(a,"/ARENA_ROUND ");
            a.send("/ARENA_MOVE "+id+" 1 LEFT");prefix(a,"/ARENA_LOCKED ");prefix(a,"/ARENA_RESULT ");
            a.send("/ARENA_LEAVE "+id);a.expect("/ARENA_CLOSED "+id+" CANCELLED");
            // 라운드 입력이 없으면 양쪽이 종료되고, 이전 경기 명령은 재사용할 수 없다.
            id=invite(a,b,"RPS");b.send("/ARENA_ACCEPT "+id);starts(a,b,id,"RPS");prefix(a,"/ARENA_ROUND ");prefix(b,"/ARENA_ROUND ");
            f.time.addAndGet(20001);f.server.arena.tick();a.expect("/ARENA_CLOSED "+id+" TIMEOUT");b.expect("/ARENA_CLOSED "+id+" TIMEOUT");
            a.send("/ARENA_MOVE "+id+" 1 ROCK");a.error("ARENA_GONE");
            a.send("/COIN_BALANCE");a.expect("/COIN_BALANCE 85");
            comboReset(f,a,b);
            id=invite(a,b,"BASKETBALL");b.send("/ARENA_ACCEPT "+id);starts(a,b,id,"BASKETBALL");prefix(a,"/ARENA_ROUND ");prefix(b,"/ARENA_ROUND ");
            b.close();check(drainTo(a,"/ARENA_CLOSED ").endsWith(" DISCONNECTED"),"연결 해제 정리 실패");
        }
        System.out.println("PASS: 대전 3종·선택 비공개·중복 입력·초대 권한/거절/만료·연결 종료·봇·보상→구매→전송");
    }
    private static String prefix(Peer p,String expected) throws Exception {String s=p.read();check(s!=null&&s.startsWith(expected),"예상="+expected+", 실제="+s);return s;}
    private static String drainTo(Peer p,String expected) throws Exception {for(int i=0;i<15;i++){String s=p.read();if(s!=null&&s.startsWith(expected))return s;}throw new AssertionError(expected);}
    private static String invite(Peer a,Peer b,String game) throws Exception {
        a.send("/ARENA_OPEN "+game+" user2");String id=prefix(a,"/ARENA_PENDING ").split(" ")[1];
        b.expect("/ARENA_INVITE "+id+" "+game+" user1 테스터1");return id;
    }
    private static void starts(Peer a,Peer b,String id,String game) throws Exception {
        a.expect("/ARENA_START "+id+" "+game+" user2 테스터2");b.expect("/ARENA_START "+id+" "+game+" user1 테스터1");
    }
    private static void play(Fixture f,Peer a,Peer b,String id,String game) throws Exception {
        for(int round=1;round<=5;round++) {
            String roundA = prefix(a,"/ARENA_ROUND "+id+" "+round+" ");
            String roundB = prefix(b,"/ARENA_ROUND "+id+" "+round+" ");
            if(game.equals("BASKETBALL")) {
                check(roundA.endsWith(" " + (round-1) + " 0"), "플레이어별 난이도 불일치");
                check(roundB.endsWith(" 0 " + (round-1)), "상대 콤보 정보 불일치");
            }
            int shotTime = game.equals("BASKETBALL") ? (4000 - (round-1)*600) * 72 / 200 : 0;
            if(game.equals("BASKETBALL")) f.time.addAndGet(shotTime);
            String ac=game.equals("RPS")?"ROCK":game.equals("CHAM")?"LEFT":"SHOOT";
            String bc=game.equals("RPS")?"SCISSORS":game.equals("CHAM")?(round%2==1?"LEFT":"RIGHT"):"SHOOT";
            a.send("/ARENA_MOVE "+id+" "+round+" "+ac);a.expect("/ARENA_LOCKED "+id+" "+round);
            a.send("/ARENA_MOVE "+id+" "+round+" "+ac);a.error("BAD_REQUEST");
            check(b.serverSocket.output.bytes.isEmpty(),"상대 선택 전에 결과가 공개됨");
            if(game.equals("BASKETBALL"))f.time.addAndGet(2000-shotTime);
            b.send("/ARENA_MOVE "+id+" "+round+" "+bc);b.expect("/ARENA_LOCKED "+id+" "+round);
            String[] ar=prefix(a,"/ARENA_RESULT ").split(" ");String[] br=prefix(b,"/ARENA_RESULT ").split(" ");
            int expectedScore = game.equals("BASKETBALL") ? round*(round+1) : round;
            check(ar[5].equals(Integer.toString(expectedScore))&&ar[6].equals("0"),"점수 판정 실패");
            if(game.equals("BASKETBALL")) check(ar[7].equals(Integer.toString(round*2)),"연속 골인 배점 실패");
            check(ar[5].equals(br[6])&&ar[6].equals(br[5]),"양쪽 결과 불일치");
            f.time.addAndGet(1801);f.server.arena.tick();
        }
        prefix(a,"/COIN_REWARD ");prefix(a,"/COIN_UPDATE ");prefix(a,"/GAME_RECORD ");
        int total = game.equals("BASKETBALL") ? 30 : 5;
        String end=prefix(a,"/ARENA_END ");check(end.contains(" WIN " + total + " 0 "),end);
        if(game.equals("BASKETBALL")) check(end.endsWith(" 30"),"콤보 점수로 코인이 중복 지급됨");
        prefix(b,"/GAME_RECORD ");check(prefix(b,"/ARENA_END ").contains(" LOSE 0 " + total + " 0"),"패자 보상 오류");
    }
    /** 성공 두 번 뒤 실패하면 다음 슛이 기본 난이도·2점으로 돌아와야 한다. */
    private static void comboReset(Fixture f, Peer a, Peer b) throws Exception {
        String id=invite(a,b,"BASKETBALL");b.send("/ARENA_ACCEPT "+id);starts(a,b,id,"BASKETBALL");
        int[] before={0,1,2,0,1}, after={1,2,0,1,2}, points={2,4,0,2,4};
        int score=0;
        for(int round=1;round<=5;round++) {
            check(prefix(a,"/ARENA_ROUND ").endsWith(" "+before[round-1]+" 0"),"실패 후 난이도 초기화 실패");
            prefix(b,"/ARENA_ROUND ");
            int shotTime=round==3?0:(4000-before[round-1]*600)*72/200;
            f.time.addAndGet(shotTime);
            a.send("/ARENA_MOVE "+id+" "+round+" SHOOT");prefix(a,"/ARENA_LOCKED ");
            f.time.addAndGet(2000-shotTime);
            b.send("/ARENA_MOVE "+id+" "+round+" SHOOT");prefix(b,"/ARENA_LOCKED ");
            String[] result=prefix(a,"/ARENA_RESULT ").split(" ");prefix(b,"/ARENA_RESULT ");
            score+=points[round-1];
            check(Integer.parseInt(result[5])==score && Integer.parseInt(result[7])==points[round-1],"콤보 초기화 후 배점 실패");
            check(Integer.parseInt(result[11])==after[round-1],"결과의 콤보 값 불일치");
            f.time.addAndGet(1801);f.server.arena.tick();
        }
        a.expect("/COIN_REWARD 20");a.expect("/COIN_UPDATE 105");prefix(a,"/GAME_RECORD ");
        check(prefix(a,"/ARENA_END ").endsWith(" WIN 12 0 20"),"콤보 경기 최종 결과 실패");
        prefix(b,"/GAME_RECORD ");prefix(b,"/ARENA_END ");
    }
    /** 실제 accept 루프와 작업 스레드를 실행하고 종료 완료까지 검사한다. */
    private static final class Fixture implements AutoCloseable {
        final java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong();
        final MemoryListener listener = new MemoryListener();
        final ChatServer server;
        final ExecutorService runner = Executors.newSingleThreadExecutor();
        final Future<?> serving;
        Fixture(RoomManager rooms, int loginMs, int writeMs) throws IOException {
            server = new ChatServer(listener, rooms, new GameService(), loginMs, writeMs, time::get);
            serving = runner.submit(() -> { server.start(); return null; });
        }
        Peer connect() throws Exception {
            MemorySocket socket = new MemorySocket();
            listener.pending.add(socket);
            Peer p = new Peer(socket); p.expect("/WELCOME MOYEOTALK"); return p;
        }
        @Override public void close() throws Exception {
            server.close();
            try {
                serving.get(3, TimeUnit.SECONDS);
                check(server.awaitTermination(3, TimeUnit.SECONDS), "서버 작업 스레드가 남아 있음");
            } finally { runner.shutdownNow(); }
        }
    }

    /** 메모리 대기열로 accept와 연결 해제를 재현한다. 실제 포트는 열지 않는다. */
    private static final class MemoryListener extends ServerSocket {
        final BlockingQueue<MemorySocket> pending = new LinkedBlockingQueue<>();
        volatile boolean stopped;
        MemoryListener() throws IOException {}
        @Override public Socket accept() throws IOException {
            try {
                while (!stopped) {
                    MemorySocket socket = pending.poll(50, TimeUnit.MILLISECONDS);
                    if (socket != null) return socket;
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            throw new SocketException("테스트 리스너 종료");
        }
        @Override public void close() { stopped = true; }
        @Override public int getLocalPort() { return 0; }
    }

    /** close가 막힌 읽기·쓰기를 해제하는 소켓 동작을 재현한다. */
    private static final class MemorySocket extends Socket {
        final Pipe input = new Pipe();
        final Pipe output = new Pipe();
        final CountDownLatch writeStarted = new CountDownLatch(1);
        final CountDownLatch releaseWrite = new CountDownLatch(1);
        volatile boolean blockWrites;
        volatile boolean stopped;
        @Override public InputStream getInputStream() { return input; }
        @Override public OutputStream getOutputStream() {
            return new OutputStream() {
                @Override public void write(int value) throws IOException {
                    write(new byte[] {(byte)value});
                }
                @Override public void write(byte[] data, int off, int len) throws IOException {
                    if (blockWrites) {
                        writeStarted.countDown();
                        try { releaseWrite.await(); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
                    }
                    if (stopped) throw new SocketException("테스트 연결 종료");
                    for (int i = off; i < off + len; i++) output.bytes.add(data[i] & 255);
                }
            };
        }
        @Override public synchronized void close() {
            if (stopped) return;
            stopped = true; input.close(); output.close(); releaseWrite.countDown();
        }
    }

    private static final class Pipe extends InputStream {
        final BlockingQueue<Integer> bytes = new LinkedBlockingQueue<>();
        boolean eof;
        @Override public int read() throws IOException {
            if (eof) return -1;
            try {
                Integer value = bytes.poll(3, TimeUnit.SECONDS);
                if (value == null) throw new SocketTimeoutException("테스트 읽기 시간 초과");
                if (value == -1) eof = true;
                return value;
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
        }
        // 기본 구현은 버퍼 전체를 기다리므로 한 번에 현재 도착한 바이트만 반환한다.
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            int first = read();
            if (first == -1) return -1;
            b[off] = (byte)first;
            int n = 1;
            while (n < len) {
                Integer next = bytes.poll();
                if (next == null) break;
                if (next == -1) { eof = true; break; }
                b[off + n++] = (byte)(int)next;
            }
            return n;
        }
        @Override public void close() { bytes.offer(-1); }
    }

    private static final class Peer implements AutoCloseable {
        final MemorySocket serverSocket;
        final BufferedReader reader;
        Peer(MemorySocket socket) {
            serverSocket = socket;
            reader = new BufferedReader(new InputStreamReader(socket.output, StandardCharsets.UTF_8));
        }
        void raw(String text) { for (byte b : text.getBytes(StandardCharsets.UTF_8)) serverSocket.input.bytes.add(b & 255); }
        void send(String line) { raw(line + "\n"); }
        String read() throws IOException { return reader.readLine(); }
        void expect(String expected) throws IOException {
            String actual = read(); check(expected.equals(actual), "예상=" + expected + ", 실제=" + actual);
        }
        void error(String code) throws IOException {
            String actual = read(); check(actual != null && actual.startsWith("/ERROR " + code + " "), actual);
        }
        void eof() throws IOException { check(read() == null, "연결이 종료되지 않음"); }
        @Override public void close() { serverSocket.close(); }
    }
}
