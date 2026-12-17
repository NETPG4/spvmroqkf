package kr.ac.moyeotalk.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import kr.ac.moyeotalk.common.WireCodec;

/** 콘솔 클라이언트와 서버 사이에서 UTF-8 메시지를 한 줄씩 주고받는다. */
public final class SocketClient implements AutoCloseable {
    private static final int CONNECT_TIMEOUT_MS = 5_000;

    private final Socket socket;
    private final BufferedReader reader;
    private final BufferedWriter writer;

    public SocketClient(String host, int port) throws IOException {
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException failure) {
            try {
                socket.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    // 여러 스레드가 보내더라도 본문과 줄바꿈 사이에 다른 메시지가 끼어들지 않게 한다.
    public synchronized void send(String line) throws IOException {
        WireCodec.validate(line);
        // 서버가 다음 명령을 기다리지 않고 현재 줄을 처리할 수 있도록 바로 전송한다.
        writer.write(line);
        writer.write('\n');
        writer.flush();
    }

    public String receive() throws IOException {
        return WireCodec.readLine(reader);
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
