package kr.ac.moyeotalk.server.user;

import kr.ac.moyeotalk.common.Message;
import kr.ac.moyeotalk.server.ClientHandler;
import java.util.*;

/** 로그인한 사용자를 관리하고, 접속 목록이 바뀌면 모든 사용자에게 알린다. */
public final class UserManager {
    // ID로 연결을 찾으며, TreeMap은 ID 순서로 목록을 정렬한다.
    private final Map<String, ClientHandler> users = new TreeMap<>();

    // synchronized로 동시 로그인을 순서대로 처리하여 ID 중복 등록을 막는다.
    public synchronized void login(ClientHandler client, Message message) {
        if (client.isClosed()) return;
        String[] fields = message.fields(2);
        if (client.getUser() != null) { client.error("ALREADY_LOGGED_IN", "이미 로그인했습니다"); return; }
        if (!fields[0].matches("[A-Za-z0-9_-]{1,32}") || !fields[1].matches("[^\\s]{1,32}"))
            throw new IllegalArgumentException("ID는 영문 숫자 _ - 1~32자, 닉네임은 공백 없이 1~32자입니다");
        if (users.containsKey(fields[0])) { client.error("DUPLICATE_USER", "사용 중인 ID입니다"); return; }
        client.setUser(new User(fields[0], fields[1]));
        users.put(fields[0], client);
        // 새 접속자가 사용자 목록을 받기 전에 자신의 로그인 성공부터 확인하도록 순서를 지킨다.
        client.send("/LOGIN_OK " + fields[0] + " " + fields[1]);
        broadcastUsers();
    }
    public synchronized void listUsers(ClientHandler client, Message message) {
        message.noArguments();
        client.send(userList());
    }
    public void logout(ClientHandler client, Message message) {
        message.noArguments();
        client.sendAndClose("/LOGOUT_OK");
    }
    public synchronized void disconnect(ClientHandler client) {
        User user = client.getUser();
        // 이전 연결의 정리가 늦어져도 같은 ID로 재접속한 사용자는 유지한다.
        if (user != null && users.remove(user.userId(), client)) broadcastUsers();
    }
    public synchronized List<User> getUsers() {
        return users.values().stream().map(ClientHandler::getUser).toList();
    }
    public synchronized ClientHandler findClient(String id) { return users.get(id); }

    // /USER_LIST 뒤에 인원수와 ID·닉네임 쌍을 ID 순서로 보낸다.
    private String userList() {
        StringBuilder line = new StringBuilder("/USER_LIST " + users.size());
        for (ClientHandler client : users.values()) {
            User user = client.getUser();
            line.append(' ').append(user.userId()).append(' ').append(user.nickname());
        }
        return line.toString();
    }
    private void broadcastUsers() {
        String line = userList();
        for (ClientHandler client : users.values()) client.send(line);
    }
}
