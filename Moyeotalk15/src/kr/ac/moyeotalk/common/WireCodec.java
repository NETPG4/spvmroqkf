package kr.ac.moyeotalk.common;

import java.io.*;

/** 한 줄을 메시지 하나로 읽고, 길이와 줄바꿈 규칙을 검사한다. */
public final class WireCodec {
    // 메시지 길이의 상한. 바이트 수가 아니라 자바 문자열의 길이를 기준으로 한다.
    public static final int MAX_LINE_LENGTH = 8192;
    private WireCodec() {}
    // 줄 끝이 오지 않아도 버퍼가 계속 커지지 않도록 읽는 도중에 길이를 검사한다.
    public static String readLine(Reader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int ch;
        while ((ch = reader.read()) != -1) {
            if (ch == '\n') {
                // CRLF로 보낸 경우에만 마지막 CR을 제거해 LF로 보낸 메시지와 같은 결과를 얻는다.
                if (!line.isEmpty() && line.charAt(line.length() - 1) == '\r') line.setLength(line.length() - 1);
                return line.toString();
            }
            if (line.length() >= MAX_LINE_LENGTH) throw new IOException("메시지 길이 초과");
            line.append((char) ch);
        }
        return null; // 개행 없이 끊긴 불완전한 메시지는 실행하지 않는다.
    }
    // 본문에 줄바꿈이 있으면 수신 측에서 다음 줄을 별도 명령으로 해석할 수 있다.
    public static void validate(String line) {
        if (line.length() > MAX_LINE_LENGTH || line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0)
            throw new IllegalArgumentException("한 줄 메시지만 전송할 수 있습니다");
    }
}
