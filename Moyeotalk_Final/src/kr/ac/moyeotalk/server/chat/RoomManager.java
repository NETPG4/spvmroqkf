package kr.ac.moyeotalk.server.chat;

import java.util.*;
import kr.ac.moyeotalk.common.Message;
import kr.ac.moyeotalk.common.WireCodec;
import kr.ac.moyeotalk.server.ClientHandler;
import kr.ac.moyeotalk.server.game.EmoticonService;
import kr.ac.moyeotalk.server.user.User;

/**
 * 채팅방 생성·입장·퇴장·삭제, 채팅 전달, 읽음 처리, 메시지 삭제, 공지, 이모티콘 전송을 맡는다.
 * 여러 클라이언트 스레드가 동시에 부르므로 상태를 바꾸는 메서드는 모두 synchronized다.
 */
public class RoomManager {
    // 방 목록을 한 번에 내려보내도 전송 대기열(128개)이 차지 않도록 방 개수를 제한한다.
    private static final int MAX_ROOMS = 50;
    private static final int MAX_NOTICE_LENGTH = 100;
    private static final int MAX_ROOM_NAME_LENGTH = 30;

    // 방 ID -> 채팅방. 만든 순서대로 목록을 보여 주려고 LinkedHashMap을 쓴다.
    private final Map<String, ChatRoom> rooms = new LinkedHashMap<>();

    // /CREATE_ROOM roomId roomName : 방을 만들고 만든 사람은 바로 입장한다. 만든 사람이 방장이 된다.
    public synchronized void createRoom(ClientHandler client, Message message) {
        String[] fields = message.fields(2); // 방 ID, 공백을 포함한 방 이름
        checkRoomId(fields[0]);
        if (fields[1].length() > MAX_ROOM_NAME_LENGTH)
            throw new IllegalArgumentException("방 이름은 " + MAX_ROOM_NAME_LENGTH + "자까지입니다");
        if (rooms.containsKey(fields[0])) {
            client.error("DUPLICATE_ROOM", "이미 있는 방입니다");
            return;
        }
        if (rooms.size() >= MAX_ROOMS) {
            client.error("ROOM_LIMIT", "방은 최대 " + MAX_ROOMS + "개까지 만들 수 있습니다");
            return;
        }
        ChatRoom room = new ChatRoom(fields[0], fields[1], client.getUser().userId());
        room.addMember(client);
        rooms.put(fields[0], room);
        client.send("/ROOM_CREATED " + room.getRoomId() + " " + room.getRoomName());
    }

    // /JOIN_ROOM roomId : 있는 방에 들어간다. 공지가 있으면 들어온 사람에게만 보여 준다.
    public synchronized void joinRoom(ClientHandler client, Message message) {
        ChatRoom room = findRoom(client, readRoomId(message));
        if (room == null) return;
        if (!room.addMember(client)) {
            client.error("ALREADY_IN_ROOM", "이미 들어간 방입니다");
            return;
        }
        User user = client.getUser();
        room.markAllRead(user.userId());
        client.send("/JOIN_OK " + room.getRoomId() + " " + room.getRoomName());
        if (room.hasNotice())
            client.send("/NOTICE " + room.getRoomId() + " " + room.getNoticeBy() + " " + room.getNotice());
        room.broadcastExcept(client, "/ROOM_JOINED " + room.getRoomId() + " " + user.userId() + " " + user.nickname());
    }

    // /LEAVE_ROOM roomId : 방에서 나간다. 마지막 사람이 나가면 방도 없어진다.
    public synchronized void leaveRoom(ClientHandler client, Message message) {
        ChatRoom room = findMemberRoom(client, readRoomId(message));
        if (room == null) return;
        room.removeMember(client);
        client.send("/LEAVE_OK " + room.getRoomId());
        if (room.isEmpty()) rooms.remove(room.getRoomId());
        else room.broadcastExcept(client, "/ROOM_LEFT " + room.getRoomId() + " " + client.getUser().userId());
    }

    // /DELETE_ROOM roomId : 방장만 방을 지울 수 있다. 방에 있던 모든 사람에게 알린다.
    public synchronized void deleteRoom(ClientHandler client, Message message) {
        ChatRoom room = findMemberRoom(client, readRoomId(message));
        if (room == null || !checkOwner(client, room)) return;
        rooms.remove(room.getRoomId());
        room.broadcastMessage("/ROOM_DELETED " + room.getRoomId() + " " + client.getUser().userId());
    }

    // /CHAT roomId senderId 본문 : 메시지에 번호를 붙여 방 전체(보낸 사람 포함)에게 보낸다.
    public synchronized void chat(ClientHandler client, Message message) {
        String[] fields = message.fields(3); // 방 ID, 발신자 ID, 공백을 포함한 본문
        // 다른 사용자의 ID로 메시지를 보내는 것을 막는다.
        if (!fields[1].equals(client.getUser().userId())) {
            client.error("SENDER_MISMATCH", "로그인 ID와 발신자 ID가 다릅니다");
            return;
        }
        ChatRoom room = findMemberRoom(client, fields[0]);
        if (room == null) return;
        // 번호가 붙으면 줄이 길어지므로, 보낼 줄을 먼저 만들어 길이를 검사한 뒤에 저장한다.
        String line = "/CHAT " + room.getRoomId() + " " + room.getNextMessageId()
                + " " + fields[1] + " " + fields[2];
        WireCodec.validate(line);
        room.addMessage(fields[1], fields[2]);
        room.broadcastMessage(line);
    }

    // /EMOTICON_SEND roomId emoticonId : 구매한 이모티콘을 방에 보낸다.
    // 일반 채팅처럼 메시지 번호를 받으므로 읽음 처리와 삭제도 같은 방식으로 된다.
    public synchronized void sendEmoticon(ClientHandler client, Message message, EmoticonService shop) {
        String[] fields = message.fields(2); // 방 ID, 이모티콘 ID
        ChatRoom room = findMemberRoom(client, fields[0]);
        if (room == null) return;
        EmoticonService.Emoticon emoticon = shop.getEmoticon(fields[1]);
        if (emoticon == null) {
            client.error("EMOTICON_NOT_FOUND", "없는 이모티콘입니다");
            return;
        }
        String userId = client.getUser().userId();
        if (!shop.owns(userId, emoticon.id())) {
            client.error("EMOTICON_NOT_OWNED", "구매한 이모티콘만 보낼 수 있습니다");
            return;
        }
        ChatMessage chat = room.addMessage(userId, emoticon.symbol());
        room.broadcastMessage("/EMOTICON " + room.getRoomId() + " " + chat.getMessageId()
                + " " + userId + " " + emoticon.id() + " " + emoticon.symbol());
    }

    // /DELETE_MESSAGE roomId messageId : 보낸 사람만 자기 메시지를 지울 수 있다.
    public synchronized void deleteMessage(ClientHandler client, Message message) {
        String[] fields = message.fields(2); // 방 ID, 메시지 번호
        ChatRoom room = findMemberRoom(client, fields[0]);
        if (room == null) return;
        int messageId = readMessageId(fields[1]);
        ChatMessage chat = room.getMessage(messageId);
        if (chat == null) {
            client.error("MESSAGE_NOT_FOUND", "없는 메시지입니다");
            return;
        }
        String userId = client.getUser().userId();
        if (!chat.getSenderId().equals(userId)) {
            client.error("FORBIDDEN", "보낸 사람만 삭제할 수 있습니다");
            return;
        }
        room.removeMessage(messageId);
        room.broadcastMessage("/MESSAGE_DELETED " + room.getRoomId() + " " + messageId + " " + userId);
    }

    // /READ_MESSAGE roomId messageId : 읽음 처리 후 방 전체에 안 읽은 사람 수를 알린다.
    public synchronized void readMessage(ClientHandler client, Message message) {
        String[] fields = message.fields(2); // 방 ID, 메시지 번호
        ChatRoom room = findMemberRoom(client, fields[0]);
        if (room == null) return;
        int messageId = readMessageId(fields[1]);
        ChatMessage chat = room.getMessage(messageId);
        if (chat == null) {
            client.error("MESSAGE_NOT_FOUND", "없는 메시지입니다");
            return;
        }
        // 이미 읽은 메시지를 또 읽음 처리하면 아무것도 보내지 않는다.
        if (chat.markAsRead(client.getUser().userId())) {
            room.broadcastMessage("/MESSAGE_READ " + room.getRoomId() + " " + messageId
                    + " " + client.getUser().userId() + " " + room.countUnread(chat));
        }
    }

    // 방 전환 중 도착한 새 글은 읽음 처리하지 않도록 화면에서 확인한 번호를 상한으로 사용한다.
    public synchronized void readThrough(ClientHandler client, Message message) {
        String[] fields = message.fields(2);
        ChatRoom room = findMemberRoom(client, fields[0]);
        if (room == null) return;
        int last = readMessageId(fields[1]);
        if (last < 1 || last >= room.getNextMessageId()) {
            client.error("MESSAGE_NOT_FOUND", "없는 메시지입니다");
            return;
        }
        room.readThrough(client.getUser().userId(), last);
    }

    // /SET_NOTICE roomId 내용 : 방장이 공지를 올린다. 내용 없이 /SET_NOTICE roomId 만 보내면 공지가 지워진다.
    public synchronized void setNotice(ClientHandler client, Message message) {
        String[] parts = message.arguments().strip().split(" +", 2); // 방 ID, (공백을 포함한 공지)
        checkRoomId(parts[0]);
        ChatRoom room = findMemberRoom(client, parts[0]);
        if (room == null || !checkOwner(client, room)) return;
        String userId = client.getUser().userId();
        if (parts.length == 1) {
            room.clearNotice();
            room.broadcastMessage("/NOTICE_CLEARED " + room.getRoomId() + " " + userId);
            return;
        }
        if (parts[1].length() > MAX_NOTICE_LENGTH)
            throw new IllegalArgumentException("공지는 " + MAX_NOTICE_LENGTH + "자까지입니다");
        room.setNotice(parts[1], userId);
        room.broadcastMessage("/NOTICE " + room.getRoomId() + " " + userId + " " + parts[1]);
    }

    // /ROOM_LIST : 지금 있는 방을 한 줄씩 보내고 마지막에 개수를 보낸다. 입장하지 않아도 볼 수 있다.
    public synchronized void listRooms(ClientHandler client, Message message) {
        message.noArguments();
        for (ChatRoom room : rooms.values()) {
            client.send("/ROOM_INFO " + room.getRoomId() + " " + room.getMemberCount()
                    + " " + room.getOwnerId() + " " + room.getRoomName());
        }
        client.send("/ROOM_LIST_END " + rooms.size());
    }

    // 연결이 끊기면 들어가 있던 모든 방에서 빼고 남은 사람들에게 알린다. 비어 버린 방은 없앤다.
    // 로그인 전에 끊긴 연결은 getUser()가 null이라 알림 없이 정리만 한다.
    public synchronized void disconnect(ClientHandler client) {
        User user = client.getUser();
        for (Iterator<ChatRoom> it = rooms.values().iterator(); it.hasNext(); ) {
            ChatRoom room = it.next();
            if (!room.removeMember(client)) continue;
            if (room.isEmpty()) it.remove();
            else if (user != null)
                room.broadcastExcept(client, "/ROOM_LEFT " + room.getRoomId() + " " + user.userId());
        }
    }

    // 방 ID 하나만 있는 요청에서 ID를 꺼내 형식을 검사한다.
    private String readRoomId(Message message) {
        String roomId = message.fields(1)[0];
        checkRoomId(roomId);
        return roomId;
    }

    private void checkRoomId(String roomId) {
        if (!roomId.matches("[A-Za-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("방 ID는 영문 숫자 _ - 1~32자입니다");
    }

    private int readMessageId(String text) {
        try { return Integer.parseInt(text); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("메시지 번호는 숫자입니다"); }
    }

    // 방을 찾는다. 없으면 오류를 보내고 null을 돌려주므로 호출한 쪽은 null이면 바로 끝낸다.
    private ChatRoom findRoom(ClientHandler client, String roomId) {
        ChatRoom room = rooms.get(roomId);
        if (room == null) client.error("ROOM_NOT_FOUND", "없는 방입니다");
        return room;
    }

    // 방을 찾고, 요청한 사람이 그 방에 들어와 있는지도 확인한다. 아니면 오류를 보내고 null.
    private ChatRoom findMemberRoom(ClientHandler client, String roomId) {
        ChatRoom room = findRoom(client, roomId);
        if (room == null) return null;
        if (!room.isMember(client)) {
            client.error("NOT_IN_ROOM", "먼저 방에 입장하세요");
            return null;
        }
        return room;
    }

    // 요청한 사람이 방장인지 확인한다. 아니면 오류를 보내고 false.
    private boolean checkOwner(ClientHandler client, ChatRoom room) {
        if (room.getOwnerId().equals(client.getUser().userId())) return true;
        client.error("FORBIDDEN", "방을 만든 사람만 할 수 있습니다");
        return false;
    }
}
