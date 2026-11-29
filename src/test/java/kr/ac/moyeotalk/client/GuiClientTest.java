package kr.ac.moyeotalk.client;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.*;
import kr.ac.moyeotalk.server.ChatServer;

/** 두 GUI 모델을 실제 TCP 서버에 연결해 화면 동작을 검증하고 같은 패널을 PNG로 렌더링한다. */
public final class GuiClientTest {
    private static GuiClient a, b;
    private static JFrame window;
    public static void main(String[] args) throws Exception {
        ExecutorService runner = Executors.newSingleThreadExecutor();
        try (ChatServer server = new ChatServer(0)) {
            Future<?> serving = runner.submit(() -> { try { server.start(); } catch (IOException e) { throw new RuntimeException(e); } });
            edt(() -> { a = new GuiClient("localhost", server.getPort()); b = new GuiClient("localhost", server.getPort()); });
            if (java.util.Arrays.asList(args).contains("--window")) edt(() -> {
                window = new JFrame("모여톡 GUI 검증"); window.setContentPane(a); window.pack();
                window.setLocationRelativeTo(null); window.setVisible(true);
                window.addWindowFocusListener(new java.awt.event.WindowAdapter() {
                    @Override public void windowGainedFocus(java.awt.event.WindowEvent e) { a.windowFocused(); }
                });
            });
            screenshot(a, "login", 1180, 780);
            edt(() -> { a.login("127.0.0.1", server.getPort(), "user1", "테스터1"); b.login("127.0.0.1", server.getPort(), "user2", "테스터2"); });
            until(() -> a.state.users.size() == 2 && b.state.users.size() == 2, "두 사용자 로그인");
            edt(() -> a.createRoom("room1", "오늘의 작은 이야기"));
            until(() -> a.state.current() != null && a.state.current().joined, "방 생성");
            edt(() -> b.requestRooms());
            until(() -> b.state.rooms.containsKey("room1"), "방 목록");
            edt(() -> { b.selectRoom("room1"); click(b, "이 방에 참여하기"); });
            until(() -> b.state.current() != null && b.state.current().joined, "버튼으로 입장");
            edt(() -> { a.command("/SET_NOTICE room1 오늘은 편하게 안부를 나눠요. 서로의 이야기에 귀 기울여 주세요."); });
            until(() -> b.state.current().notice.startsWith("오늘은"), "공지 전달");
            String tooLong = "x".repeat(8191 - "/CHAT room1 user1 ".length());
            edt(() -> { JTextField input = findField(a, "메시지 입력"); input.setText(tooLong); input.postActionEvent(); });
            until(() -> containsText(a, "한 줄 메시지만") && findField(a, "메시지 입력").getText().equals(tooLong), "서버 거부 시 입력 보존");
            send(a, "오늘 하루는 어땠어요? 잠깐 쉬어가면서 이야기해요.");
            until(() -> b.state.current().messages.size() == 1, "메시지 수신");
            send(b, "저는 산책하고 왔어요. 공기가 좋아서 한 바퀴 더 걸었네요.");
            until(() -> a.state.current().messages.size() == 2, "양방향 채팅");
            send(a, "좋네요! 저는 커피 한 잔 내려놓고 쉬는 중이에요.");
            send(b, "대화 끝나면 가위바위보도 한 판 할까요?");
            until(() -> a.state.current().messages.size() == 4 && b.state.current().messages.size() == 4, "채팅 순서");
            until(() -> a.state.current().messages.get(1).unread == 0, "자동 읽음 반영");
            edt(() -> { a.createRoom("room2", "주말에 뭐 할까요"); });
            until(() -> a.state.activeRoom.equals("room2"), "두 번째 방");
            edt(() -> { a.createRoom("room3", "잠깐 게임 한 판"); });
            until(() -> a.state.activeRoom.equals("room3"), "세 번째 방");
            edt(() -> { a.selectRoom("room1"); a.showPage("chat"); });
            screenshot(a, "chat", 1180, 780); screenshot(a, "chat-small", 1000, 700);
            // 삭제는 작성자만 가능하며 서버의 삭제 알림 후 양쪽 화면에서 제거되어야 한다.
            edt(() -> b.command("/DELETE_MESSAGE room1 1"));
            edt(() -> a.command("/DELETE_MESSAGE room1 1"));
            until(() -> !a.state.current().messages.containsKey(1) && !b.state.current().messages.containsKey(1), "메시지 삭제");
            edt(() -> a.command("/SET_NOTICE room1"));
            until(() -> b.state.current().notice.isEmpty(), "공지 삭제");
            // 실제 게임 보상으로 구매하여 구매 서비스와 방 전송이 같은 보유 상태를 사용하는지 검사한다.
            edt(() -> a.showPage("games"));
            for (int i = 0; i < 100; i++) {
                AtomicReference<Boolean> enough = new AtomicReference<>(); edt(() -> enough.set(a.state.coins >= 30));
                if (enough.get()) break;
                edt(() -> a.command("/GAME_RPS ROCK")); Thread.sleep(30);
            }
            until(() -> a.state.coins >= 30, "게임 보상");
            edt(() -> a.command("/GAME_BASKET_START"));
            screenshot(a, "games", 1180, 780);
            edt(() -> { a.command("/GAME_BASKET_SHOOT"); a.command("/GAME_BASKET_QUIT"); a.showPage("shop"); a.command("/EMOTICON_BUY E01"); });
            until(() -> a.state.owned.contains("E01"), "구매 보유 반영");
            screenshot(a, "shop", 1180, 780);
            edt(() -> { if (!click(a, "보내기")) throw new AssertionError("상품 보내기 버튼 누락"); });
            until(() -> b.state.current().messages.values().stream().anyMatch(chat -> chat.body.equals("😀")), "구매 후 이모티콘 전송");
            edt(() -> a.command("/DELETE_ROOM room1"));
            until(() -> !a.state.rooms.containsKey("room1") && !b.state.rooms.containsKey("room1"), "방 삭제 반영");
            edt(() -> a.command("/LOGOUT"));
            until(() -> a.state.userId.isEmpty(), "로그아웃 초기화");
            edt(() -> a.login("127.0.0.1", server.getPort(), "user1", "테스터1"));
            until(() -> a.state.userId.equals("user1"), "재접속");
            server.close();
            until(() -> a.state.userId.isEmpty() && b.state.userId.isEmpty(), "서버 종료 화면 복구");
            serving.get(3, TimeUnit.SECONDS);
            edt(() -> a.login("127.0.0.1", server.getPort(), "user1", "테스터1"));
            until(() -> containsText(a, "서버에 연결할 수 없습니다"), "연결 실패 안내");
        } finally {
            edt(() -> { if (a != null) a.close(); if (b != null) b.close(); if (window != null) window.dispose(); }); runner.shutdownNow();
        }
        System.out.println("PASS: 두 GUI의 실제 TCP 로그인·방·채팅·읽음·삭제·공지·보상·구매·전송·재접속·서버 거부 입력 보존·연결 실패·서버 종료 및 PNG 렌더링");
    }
    private static void send(GuiClient view, String text) throws Exception {
        edt(() -> {
            JTextField input = findField(view, "메시지 입력"); input.setText(text); input.postActionEvent();
        });
    }
    private static JTextField findField(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (child instanceof JTextField field && name.equals(field.getAccessibleContext().getAccessibleName())) return field;
            if (child instanceof Container container) { JTextField field = findField(container, name); if (field != null) return field; }
        }
        return null;
    }
    private static boolean containsText(Container root, String text) {
        for (Component child : root.getComponents()) {
            if (child instanceof JLabel label && label.getText() != null && label.getText().contains(text)) return true;
            if (child instanceof Container container && containsText(container, text)) return true;
        }
        return false;
    }
    private static boolean click(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) continue;
            if (child instanceof JButton button && button.getText().equals(name) && button.isEnabled()) { button.doClick(0); return true; }
            if (child instanceof Container container && click(container, name)) return true;
        }
        return false;
    }
    private static void until(BooleanSupplier condition, String reason) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(6);
        while (System.nanoTime() < end) {
            AtomicReference<Boolean> result = new AtomicReference<>(); edt(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return; Thread.sleep(25);
        }
        throw new AssertionError("시간 초과: " + reason);
    }
    private static void edt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }
    private static void layout(Container root) { root.invalidate(); root.doLayout(); for (Component child : root.getComponents()) if (child instanceof Container c) layout(c); }
    private static void screenshot(GuiClient view, String name, int width, int height) throws Exception {
        Path dir = Path.of("build", "gui-preview"); Files.createDirectories(dir);
        edt(() -> { view.setSize(width, height); layout(view); });
        // 첫 레이아웃에서 대화 영역 너비를 얻은 뒤 말풍선 줄바꿈을 다시 계산한다.
        edt(() -> { if (!view.state.userId.isEmpty() && name.startsWith("chat")) view.selectRoom(view.state.activeRoom); layout(view); });
        edt(() -> layout(view));
        edt(() -> {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            layout(view);
            Graphics2D g = image.createGraphics(); view.printAll(g); g.dispose();
            try { ImageIO.write(image, "png", dir.resolve(name + ".png").toFile()); }
            catch (IOException e) { throw new RuntimeException(e); }
        });
    }
}
