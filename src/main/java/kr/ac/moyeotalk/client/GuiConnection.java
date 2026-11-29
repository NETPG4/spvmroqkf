package kr.ac.moyeotalk.client;

import java.io.IOException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import kr.ac.moyeotalk.common.WireCodec;

/** GUI 한 접속의 연결·전송·수신을 화면 스레드 밖에서 수행한다. 재접속은 새 객체를 사용한다. */
public final class GuiConnection implements AutoCloseable {
    /** 모든 알림은 Swing 화면 스레드에서 호출된다. 종료 알림은 한 번만 전달한다. */
    public interface Listener {
        void received(String line);
        void disconnected(String reason);
    }

    private final Listener listener;
    private final AtomicBoolean closed = new AtomicBoolean();
    // 전송 순서와 메모리 사용량을 함께 보장한다. 접속 작업도 같은 큐의 첫 작업이다.
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(1, 1, 0,
            TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(128), task -> {
                Thread thread = new Thread(task, "gui-send");
                thread.setDaemon(true);
                return thread;
            });
    private volatile SocketClient socket;

    public GuiConnection(String host, int port, Listener listener) {
        this.listener = java.util.Objects.requireNonNull(listener);
        sender.execute(() -> connect(host, port));
    }

    private void connect(String host, int port) {
        try {
            SocketClient connected = new SocketClient(host, port);
            socket = connected;
            // 접속 대기 중 창을 닫은 경우 뒤늦게 만들어진 소켓도 반드시 정리한다.
            if (closed.get()) { connected.close(); return; }
            Thread receiver = new Thread(() -> receive(connected), "gui-receive");
            receiver.setDaemon(true);
            receiver.start();
        } catch (IOException | RuntimeException e) {
            finish("서버에 연결할 수 없습니다: " + e.getMessage());
        }
    }

    /** 호출 즉시 반환한다. 입력 오류·가득 찬 큐는 호출자가 화면에 안내할 수 있게 돌려준다. */
    public void send(String line) {
        WireCodec.validate(line);
        if (closed.get()) throw new IllegalStateException("연결이 종료되었습니다");
        try {
            sender.execute(() -> {
                if (closed.get()) return;
                try { socket.send(line); }
                catch (IOException e) { finish("메시지 전송에 실패했습니다: " + e.getMessage()); }
            });
        } catch (RejectedExecutionException e) {
            throw new IllegalStateException("전송 대기 중입니다. 잠시 후 다시 시도하세요", e);
        }
    }

    private void receive(SocketClient connected) {
        try {
            String line;
            while (!closed.get() && (line = connected.receive()) != null) {
                String received = line;
                // 화면 반영을 기다리는 쪽은 수신 스레드다. 화면 이벤트가 무한히 쌓이지 않는다.
                SwingUtilities.invokeAndWait(() -> {
                    if (!closed.get()) listener.received(received);
                });
            }
            finish("서버 연결이 종료되었습니다");
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            finish("연결 처리 중 오류가 발생했습니다: " + e.getMessage());
        }
    }

    private void finish(String reason) {
        if (!closed.compareAndSet(false, true)) return;
        sender.shutdownNow();
        SocketClient connected = socket;
        if (connected != null) {
            try { connected.close(); }
            catch (IOException e) { System.err.println("GUI 소켓 종료 실패: " + e.getMessage()); }
        }
        SwingUtilities.invokeLater(() -> listener.disconnected(reason));
    }

    /** 수신·전송 대기는 소켓 종료로 해제한다. 화면 스레드에서는 작업 종료를 기다리지 않는다. */
    @Override public void close() { finish("연결을 종료했습니다"); }
}
