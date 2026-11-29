package kr.ac.moyeotalk.client;

import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import kr.ac.moyeotalk.server.ChatServer;

/** 실제 서버를 통해 GUI 콜백의 화면 스레드 준수, 전송 순서, 입력 오류 복구와 종료를 확인한다. */
public final class GuiConnectionTest {
    public static void main(String[] args) throws Exception {
        ExecutorService runner = Executors.newSingleThreadExecutor();
        BlockingQueue<String> events = new LinkedBlockingQueue<>();
        AtomicInteger closes = new AtomicInteger();
        try (ChatServer server = new ChatServer(0)) {
            Future<?> serving = runner.submit(() -> {
                try { server.start(); }
                catch (IOException e) { throw new RuntimeException(e); }
            });
            GuiConnection.Listener listener = new GuiConnection.Listener() {
                public void received(String line) {
                    events.add(SwingUtilities.isEventDispatchThread() ? line : "WRONG_THREAD");
                }
                public void disconnected(String reason) {
                    closes.incrementAndGet();
                    events.add(SwingUtilities.isEventDispatchThread() ? "CLOSED" : "WRONG_THREAD");
                }
            };
            try (GuiConnection connection = new GuiConnection("127.0.0.1", server.getPort(), listener)) {
                expect(events, "/WELCOME MOYEOTALK");
                SwingUtilities.invokeAndWait(() -> {
                    connection.send("/LOGIN user1 테스터1");
                    connection.send("/CREATE_ROOM room1 테스트 방");
                });
                expect(events, "/LOGIN_OK user1 테스터1");
                expect(events, "/USER_LIST 1 user1 테스터1");
                expect(events, "/ROOM_CREATED room1 테스트 방");
                try {
                    connection.send("/CHAT room1 user1 잘못된\n입력");
                    throw new AssertionError("개행 입력이 허용됨");
                } catch (IllegalArgumentException expected) { }
                connection.send("/CHAT room1 user1 정상  메시지");
                expect(events, "/CHAT room1 1 user1 정상  메시지");
                connection.send("/QUIT");
                expect(events, "/LOGOUT_OK");
                expect(events, "CLOSED");
                connection.close();
                SwingUtilities.invokeAndWait(() -> { });
                if (closes.get() != 1) throw new AssertionError("종료 알림 중복");
            }
            server.close();
            serving.get(3, TimeUnit.SECONDS);
        } finally { runner.shutdownNow(); }
        System.out.println("PASS: GUI 통신의 화면 스레드 콜백·전송 순서·입력 복구·정상 종료");
    }

    private static void expect(BlockingQueue<String> events, String expected) throws Exception {
        String actual = events.poll(5, TimeUnit.SECONDS);
        if (!expected.equals(actual)) throw new AssertionError("expected=" + expected + ", actual=" + actual);
    }
}
