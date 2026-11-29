package kr.ac.moyeotalk.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import kr.ac.moyeotalk.common.Message;

/** 화면에 필요한 서버 상태. Swing 화면 스레드에서만 갱신한다. */
final class GuiState {
    String userId = "", nickname = "", activeRoom = "";
    int coins;
    final Map<String, String> users = new LinkedHashMap<>();
    final Map<String, Room> rooms = new LinkedHashMap<>();
    final Set<String> owned = new LinkedHashSet<>();
    final Map<String, Product> products = new LinkedHashMap<>();
    // 목록 응답의 마지막 줄을 받기 전까지 현재 목록을 지우지 않는다.
    final Set<String> listedRooms = new HashSet<>();

    static final class Room {
        final String id;
        String name, owner = "", notice = "";
        int members, unread;
        boolean joined;
        final LinkedHashMap<Integer, Chat> messages = new LinkedHashMap<>();
        Room(String id, String name) { this.id = id; this.name = name; }
        @Override public String toString() { return name; }
    }
    static final class Chat {
        final int id;
        final String sender, body, time;
        boolean readRequested;
        int unread = -1;
        Chat(int id, String sender, String body) {
            this.id = id; this.sender = sender; this.body = body;
            time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        }
    }
    record Product(String id, String name, String symbol, int price) { }
    Room current() { return rooms.get(activeRoom); }
    Room room(String id) { return rooms.computeIfAbsent(id, key -> new Room(key, key)); }

    /** 요청을 낙관적으로 확정하지 않고, 서버의 성공 응답과 알림으로 상태를 갱신한다. */
    void accept(Message message) {
        String[] f;
        switch (message.command()) {
            case "LOGIN_OK" -> { f = message.fields(2); userId = f[0]; nickname = f[1]; }
            case "USER_LIST" -> {
                f = message.arguments().split(" +"); users.clear();
                int count = Integer.parseInt(f[0]);
                for (int i = 0; i < count; i++) users.put(f[1 + i * 2], f[2 + i * 2]);
            }
            case "ROOM_INFO" -> {
                f = message.fields(4); Room room = room(f[0]); room.members = Integer.parseInt(f[1]);
                room.owner = f[2]; room.name = f[3]; listedRooms.add(room.id);
            }
            case "ROOM_LIST_END" -> {
                rooms.keySet().removeIf(id -> !listedRooms.contains(id)); listedRooms.clear();
                if (!rooms.containsKey(activeRoom)) activeRoom = "";
            }
            case "ROOM_CREATED", "JOIN_OK" -> {
                f = message.fields(2); Room room = room(f[0]); room.name = f[1]; room.joined = true;
                if (message.command().equals("ROOM_CREATED")) { room.owner = userId; room.members = 1; }
                activeRoom = room.id;
            }
            case "LEAVE_OK", "ROOM_DELETED" -> {
                String id = message.arguments().split(" +")[0];
                if (message.command().equals("ROOM_DELETED")) rooms.remove(id);
                else { Room room = rooms.get(id); if (room != null) { room.joined = false; room.messages.clear(); room.notice = ""; room.unread = 0; } }
                if (activeRoom.equals(id)) activeRoom = "";
            }
            case "NOTICE" -> { f = message.fields(3); room(f[0]).notice = f[2]; }
            case "NOTICE_CLEARED" -> { f = message.fields(2); room(f[0]).notice = ""; }
            case "CHAT", "EMOTICON" -> {
                f = message.fields(message.command().equals("CHAT") ? 4 : 5);
                Room room = rooms.get(f[0]);
                if (room == null || !room.joined) return;
                Chat chat = new Chat(Integer.parseInt(f[1]), f[2], f[f.length - 1]);
                room.messages.put(chat.id, chat);
                while (room.messages.size() > 200) room.messages.remove(room.messages.keySet().iterator().next());
                if (!chat.sender.equals(userId)) room.unread++;
            }
            case "MESSAGE_DELETED" -> { f = message.fields(3); Room room = rooms.get(f[0]); if (room != null) room.messages.remove(Integer.parseInt(f[1])); }
            case "MESSAGE_READ" -> {
                f = message.fields(4); Room room = rooms.get(f[0]);
                Chat chat = room == null ? null : room.messages.get(Integer.parseInt(f[1]));
                if (chat != null) chat.unread = Integer.parseInt(f[3]);
            }
            case "COIN_BALANCE", "COIN_UPDATE" -> coins = Integer.parseInt(message.arguments());
            case "EMOTICON_MY" -> {
                f = message.arguments().split(" +"); owned.clear();
                for (int i = 0; i < Integer.parseInt(f[0]); i++) owned.add(f[1 + i * 3]);
            }
            case "EMOTICON_LIST" -> {
                f = message.arguments().split(" +"); products.clear();
                for (int i = 0; i < Integer.parseInt(f[0]); i++) {
                    int j = 1 + i * 4; products.put(f[j], new Product(f[j], f[j + 1], f[j + 2], Integer.parseInt(f[j + 3])));
                }
            }
            default -> { }
        }
    }
}
