package kr.ac.moyeotalk.client;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** 키보드로 명령어를 보내고 서버 응답을 화면에 출력하는 실행 클래스. */
public final class ChatClient {
    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        try (SocketClient client = new SocketClient(host, port)) {
            // 입력을 기다리는 동안에도 서버 응답을 받도록 별도 스레드를 사용한다.
            Thread input = new Thread(() -> {
                try {
                    BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
                    readConsole(console, client::send, System.err);
                    client.close();
                } catch (IOException e) { try { client.close(); } catch (IOException ignored) {} }
            }, "console-input");
            // 일반 스레드가 모두 끝나면 키보드 입력 대기가 프로그램 종료를 막지 않게 한다.
            input.setDaemon(true);
            input.start();
            System.out.println("명령어 예시: /LOGIN user1 테스터1, /USER_LIST, /LOGOUT");
            String line;
            while ((line = client.receive()) != null) System.out.println(line);
            System.out.println("서버 연결 종료");
        }
    }

    /** 입력 오류는 해당 줄만 건너뛰고, 통신 오류는 호출자에게 전달해 연결을 정리한다. */
    static void readConsole(BufferedReader console, LineSender sender, PrintStream errors) throws IOException {
        String line;
        while ((line = console.readLine()) != null) {
            try { sender.send(line); }
            catch (IllegalArgumentException e) { errors.println("입력 오류: " + e.getMessage()); }
        }
    }

    // 소켓 전송의 입출력 예외를 유지하면서 입력 처리만 독립적으로 검증할 수 있게 한다.
    @FunctionalInterface
    interface LineSender { void send(String line) throws IOException; }

}
