package kr.ac.moyeotalk.server.chat;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import kr.ac.moyeotalk.server.ClientHandler;

/**
 * 채팅방 하나의 정보, 참여자, 공지, 최근 메시지를 관리한다.
 * 이 클래스는 잠금을 쓰지 않는다. RoomManager의 synchronized 메서드 안에서만 사용한다.
 */
public class ChatRoom {
    // 메시지를 무한정 쌓으면 메모리가 늘어나므로 방마다 최근 200개만 보관한다.
    private static final int MAX_MESSAGES = 200;

    private final String roomId;    // 방 ID (영문, 숫자, _, -)
    private final String roomName;  // 방 이름 (공백 가능)
    private final String ownerId;   // 방을 만든 사람의 ID. 방 삭제와 공지는 이 사람만 할 수 있다.
    private final Set<ClientHandler> members = new LinkedHashSet<>(); // 참여 사용자 목록
    private final Map<Integer, ChatMessage> messages = new LinkedHashMap<>() {
        // 200개를 넘으면 가장 오래된 메시지부터 지운다.
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, ChatMessage> eldest) {
            return size() > MAX_MESSAGES;
        }
    };
    private int nextMessageId = 1;
    private String notice = "";     // 현재 공지. 비어 있으면 공지가 없는 것이다.
    private String noticeBy = "";   // 공지를 올린 사람의 ID

    public ChatRoom(String roomId, String roomName, String ownerId) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.ownerId = ownerId;
    }

    /** 참여자 추가. 이미 들어와 있으면 false. */
    public boolean addMember(ClientHandler client) { return members.add(client); }

    /** 참여자 제거. 원래 없던 사람이면 false. */
    public boolean removeMember(ClientHandler client) { return members.remove(client); }

    public boolean isMember(ClientHandler client) { return members.contains(client); }

    public boolean isEmpty() { return members.isEmpty(); }

    public int getMemberCount() { return members.size(); }

    /** 방 전체에 메시지 전달. send는 대기열에 넣기만 하므로 오래 걸리지 않는다. */
    public void broadcastMessage(String line) {
        for (ClientHandler member : members) member.send(line);
    }

    /** 방 전체 중 except만 빼고 전달. 입장·퇴장 알림에 쓴다. */
    public void broadcastExcept(ClientHandler except, String line) {
        for (ClientHandler member : members) {
            if (member != except) member.send(line);
        }
    }

    /** 다음에 붙일 메시지 번호. 전송할 줄의 길이를 저장하기 전에 검사할 때 쓴다. */
    public int getNextMessageId() { return nextMessageId; }

    /** 새 메시지를 만들어 보관하고 돌려준다. */
    public ChatMessage addMessage(String senderId, String content) {
        ChatMessage message = new ChatMessage(nextMessageId++, senderId, content);
        messages.put(message.getMessageId(), message);
        return message;
    }

    /** 번호로 메시지를 찾는다. 없거나 오래돼서 지워졌으면 null. */
    public ChatMessage getMessage(int messageId) { return messages.get(messageId); }

    /** 메시지를 지운다. 이미 없었으면 false. */
    public boolean removeMessage(int messageId) { return messages.remove(messageId) != null; }

    /** 입장하기 전에 올라온 메시지는 읽은 것으로 표시한다. 못 본 메시지가 안 읽은 사람 수에 끼지 않게 하려는 것이다. */
    public void markAllRead(String userId) {
        for (ChatMessage message : messages.values()) message.markAsRead(userId);
    }

    /** 최근 200개 중 새로 읽은 글만 한 줄로 전송해 대기열이 넘치지 않게 한다. */
    public void readThrough(String userId, int last) {
        StringBuilder updates = new StringBuilder();
        for (ChatMessage message : messages.values()) {
            if (message.getMessageId() > last) break;
            if (message.markAsRead(userId)) {
                updates.append(' ').append(message.getMessageId()).append(' ').append(countUnread(message));
            }
        }
        if (!updates.isEmpty()) broadcastMessage("/READ_COUNTS " + roomId + updates);
    }

    /** 지금 방에 있는 사람 중 이 메시지를 아직 안 읽은 사람 수. */
    public int countUnread(ChatMessage message) {
        int count = 0;
        for (ClientHandler member : members) {
            if (!message.isReadBy(member.getUser().userId())) count++;
        }
        return count;
    }

    public void setNotice(String content, String userId) {
        notice = content;
        noticeBy = userId;
    }

    public void clearNotice() {
        notice = "";
        noticeBy = "";
    }

    public boolean hasNotice() { return !notice.isEmpty(); }

    public String getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public String getOwnerId() { return ownerId; }
    public String getNotice() { return notice; }
    public String getNoticeBy() { return noticeBy; }
}
