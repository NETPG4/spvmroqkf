package kr.ac.moyeotalk.client.ui;

import kr.ac.moyeotalk.common.Message;
import kr.ac.moyeotalk.common.WireCodec;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

/**
 * MoyeoTalk 클라이언트 메인 화면
 * - 기존 채팅방 진입 시 "이미 있는 채팅방입니다. 들어가시겠습니까?" 확인 팝업 보장
 * - 채팅방 입장 및 참여자 변동 시 양쪽 클라이언트 인원수 실시간 동기화
 */
public class MoyeoTalkApp extends JFrame {

    private static final int MAX_CHAT_LENGTH = 8191;

    private final String myUserId;
    private final String myNickname;
    private final String serverHost;
    private final int serverPort;

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile boolean isConnected = false;

    private String activeRailMenu = "CHAT";
    private String currentRoomId = "ROOM-1";
    private String currentRoomName = "네프 4조 프로젝트방";
    private int myCoins = 0;
    private int bestRpsStreak = 0;
    private int bestChamStreak = 0;
    private int bestBasketballScore = 0;
    private boolean soundEnabled = true;
    private GameStageDialog gameStage;
    private JDialog inviteDialog;
    private String pendingMatch;
    private boolean gameRequestPending;
    private javax.swing.Timer gameRequestTimeout;

    private void clearGameRequest() {
        gameRequestPending = false;
        if (gameRequestTimeout != null) {
            gameRequestTimeout.stop();
            gameRequestTimeout = null;
        }
    }

    private void beginGameRequest() {
        clearGameRequest();
        gameRequestPending = true;
        gameRequestTimeout = new javax.swing.Timer(8000, e -> {
            clearGameRequest();
            JOptionPane.showMessageDialog(this,
                    "게임 서버의 시작 응답이 없어 요청 대기를 해제했습니다.\n서버와 앱을 최신 빌드로 다시 실행한 뒤 시도해 주세요.",
                    "게임 응답 시간 초과", JOptionPane.WARNING_MESSAGE);
        });
        gameRequestTimeout.setRepeats(false);
        gameRequestTimeout.start();
    }

    private final Set<String> ownedEmoticons = new HashSet<>();

    private JPanel searchBarPanel;
    private JTextField searchField;
    private JLabel searchResultLabel;
    private String currentSearchKeyword = "";

    private JPanel navRailPanel;
    private JPanel roomListPanel;
    private JPanel memberListPanel;
    private JLabel memberHeaderLabel;
    private JLabel roomTitleLabel;
    private JLabel statusSubLabel;
    private JLabel topCoinBadgeLabel;
    private JLabel sidebarCoinLabel;
    private JLabel rpsRecordLabel;
    private JLabel chamRecordLabel;
    private JLabel basketRecordLabel;
    private JLabel charCountLabel;
    private RoundedButton sendBtn;
    private JTextArea inputArea;
    private JPanel chatStreamPanel;
    private JScrollPane chatScrollPane;

    private final Map<String, String> roomNames = new LinkedHashMap<>();
    private final Map<String, String> roomNotices = new HashMap<>();
    private final Map<String, Integer> roomUnreadBadges = new HashMap<>();
    private final Set<String> pinnedRooms = new HashSet<>();
    private final Map<String, List<ChatItem>> roomMessages = new HashMap<>();
    private final Map<String, Set<String>> roomMembers = new HashMap<>();

    // 로그인 시점부터 접속한 참여자 로그 기록 (로그인 이후 유지)
    private final Set<String> loggedInMembers = new LinkedHashSet<>();

    private final Map<String, String> idToNick = new HashMap<>();
    private final Map<String, Integer> serverRoomCounts = new HashMap<>();

    private boolean initialSyncDone = false;
    private boolean duplicateDialogOpen = false;
    private boolean roomListRefreshQueued = false;
    private String pendingDuplicateRoomId = null;
    private String pendingDuplicateRoomName = null;
    private String pendingCreateRoomId = null;   // CREATE_ROOM 보낸 뒤 응답 대기 중인 방
    private String pendingCreateRoomName = null;
    private String pendingJoinRoomId = null;     // JOIN_ROOM 보낸 뒤 응답 대기 중인 방
    private final Set<String> joinedRooms = new LinkedHashSet<>();     // 서버 기준 내가 들어가 있는 방
    private final Map<String, String> roomOwners = new HashMap<>();   // 방 ID -> 방장 ID (ROOM_INFO)
    private final Map<String, String> serverRoomNames = new HashMap<>(); // [FIX] 서버에 있는 전체 방(중복 판정 전용, 목록에 표시하지 않음)
    private final Set<String> listedRoomsThisRound = new HashSet<>(); // ROOM_LIST 수신 중 본 방

    private static class ChatItem {
        String id;
        String sender;
        String content;
        String time;
        int unread;
        boolean isMine;
        boolean deleted;
        boolean isSystem;

        ChatItem(String id, String sender, String content, String time, int unread, boolean isMine, boolean isSystem) {
            this.id = id;
            this.sender = sender;
            this.content = content;
            this.time = time;
            this.unread = unread;
            this.isMine = isMine;
            this.isSystem = isSystem;
        }
    }

    public MoyeoTalkApp(String nickname, String host, int port) {
        this.myNickname = nickname;

        this.myUserId = java.util.prefs.Preferences
                .userNodeForPackage(MoyeoTalkApp.class)
                .get("user_" + nickname,
                        "u_" + UUID.randomUUID()
                                .toString()
                                .replace("-", "")
                                .substring(0, 30));

        java.util.prefs.Preferences
                .userNodeForPackage(MoyeoTalkApp.class)
                .put("user_" + nickname, this.myUserId);

        this.serverHost = host;
        this.serverPort = port;

        this.idToNick.put(this.myUserId, this.myNickname);
        this.loggedInMembers.add(this.myNickname);

        setTitle("MoyeoTalk - 모여톡 (" + nickname + ")");
        setSize(1240, 760);
        setMinimumSize(new Dimension(1080, 680));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        initDefaultRooms();
        rebuildEntireUI();

        getRootPane().registerKeyboardAction(
                e -> toggleSearchBar(),
                KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        connectToServer();
    }

    private void recordLoginMember(String nickOrId) {
        String resolved = resolveNickname(nickOrId);
        if (resolved != null && !resolved.isBlank() && !"알 수 없음".equals(resolved)) {
            loggedInMembers.add(resolved);
        }
        loggedInMembers.add(myNickname);
        syncDefaultRoomsWithLoggedInMembers();
    }

    // [FIX] 예전에는 '전체 로그인 사용자 수(loggedInMembers)'를 방 인원수에 섞었다.
    //       전체 접속자 != 방 참여자이므로 기본 방은 부풀고, 새 방은 쪽마다 다른 값이 나왔다.
    //       이제 방 인원수는 서버 ROOM_INFO 값만 기준으로 하고, 이 메서드는 인원수를 건드리지 않는다.
    private void syncDefaultRoomsWithLoggedInMembers() {
        // 의도적으로 비워 둠 (호환용)
    }

    private int getEffectiveRoomMemberCount(String roomId) {
        // [FIX] 서버 값(ROOM_INFO / JOIN 이벤트로 보정된 값)이 있으면 그 값을 그대로 쓴다.
        Integer srv = serverRoomCounts.get(roomId);
        if (srv != null) return Math.max(1, srv);
        Set<String> members = roomMembers.getOrDefault(roomId, Collections.emptySet());
        return Math.max(1, members.size());
    }

    private void rebuildEntireUI() {
        getContentPane().removeAll();
        getContentPane().setBackground(BG_MAIN);
        setLayout(new BorderLayout());

        JPanel westContainer = new JPanel(new BorderLayout());
        navRailPanel = buildLeftNavRail();
        westContainer.add(navRailPanel, BorderLayout.WEST);
        westContainer.add(buildLeftRoomSidebar(), BorderLayout.CENTER);
        add(westContainer, BorderLayout.WEST);

        add(buildCenterChatArea(), BorderLayout.CENTER);
        add(buildRightPanel(), BorderLayout.EAST);

        refreshRoomListUI();
        refreshMemberListUI();
        updateHeaderStatusText();
        renderChatStream();

        revalidate();
        repaint();
    }

    private void setActiveRailMenu(String menuKey) {
        this.activeRailMenu = menuKey;
        if (navRailPanel != null && navRailPanel.getParent() instanceof JPanel) {
            JPanel west = (JPanel) navRailPanel.getParent();
            west.remove(navRailPanel);
            navRailPanel = buildLeftNavRail();
            west.add(navRailPanel, BorderLayout.WEST);
            west.revalidate();
            west.repaint();
        }
    }

    private void initDefaultRooms() {
        roomNames.put("ROOM-1", "네프 4조 프로젝트방");
        roomNames.put("ROOM-2", "전체 자유 로비");
        roomNames.put("ROOM-3", "미니게임 내기방");
        pinnedRooms.add("ROOM-1");

        roomNotices.put("ROOM-1", "클릭하여 공지를 등록/수정하세요.");
        roomNotices.put("ROOM-2", "자유롭게 대화하는 전체 로비입니다.");
        roomNotices.put("ROOM-3", "자유투 농구 최고기록 도전방!");

        roomUnreadBadges.put("ROOM-1", 0);
        roomUnreadBadges.put("ROOM-2", 0);
        roomUnreadBadges.put("ROOM-3", 0);

        for (String rId : roomNames.keySet()) {
            Set<String> members = new LinkedHashSet<>();
            members.add(myNickname);
            roomMembers.put(rId, members);
            serverRoomCounts.put(rId, 1);
            roomMessages.put(rId, new ArrayList<>());
        }
    }

    private Set<String> getCurrentRoomMembers() {
        return roomMembers.computeIfAbsent(currentRoomId, k -> {
            Set<String> s = new LinkedHashSet<>();
            s.add(myNickname);
            return s;
        });
    }

    // ==================== 서버 소켓 연결 ====================
    private void connectToServer() {
        new Thread(() -> {
            try {
                socket = new Socket(serverHost, serverPort);
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                isConnected = true;

                sendCommand("/LOGIN " + myUserId + " " + myNickname);

                SwingUtilities.invokeLater(() ->
                        appendSystemNotice("실시간 연결", serverHost + ":" + serverPort + " 서버에 접속되었습니다.")
                );

                String line;
                while (isConnected && (line = WireCodec.readLine(in)) != null) {
                    final String rawLine = line;
                    SwingUtilities.invokeLater(() -> handleServerLine(rawLine));
                }
            } catch (IOException e) {
                isConnected = false;
                SwingUtilities.invokeLater(() ->
                        appendSystemNotice("로컬 모드", "서버(" + serverHost + ":" + serverPort + ") 응답이 없어 로컬 모드로 실행됩니다.")
                );
            } finally {
                isConnected = false;
                try { if (socket != null) socket.close(); } catch (IOException ignored) {}
                SwingUtilities.invokeLater(() -> {
                    clearGameRequest(); closeInvite();
                    if (gameStage != null) gameStage.disconnected("서버와 연결이 끊겼습니다");
                    if (emoticonDialog != null) emoticonDialog.showStatus("서버 연결이 끊겨 구매할 수 없습니다.");
                });
            }
        }, "MoyeoTalk-Socket-Receiver").start();
    }

    private void sendCommand(String line) {
        if (!isConnected || out == null) return;
        try {
            String sanitized = line.replace("\r", " ").replace("\n", " ");
            WireCodec.validate(sanitized);
            out.println(sanitized);
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "전송 오류", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void handleServerLine(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) return;

        if (rawLine.startsWith("/")) {
            try {
                Message msg = Message.parse(rawLine);
                dispatchParsedMessage(msg);
                return;
            } catch (IllegalArgumentException ignored) {
            }
        }

        String upper = rawLine.toUpperCase();
        if (upper.startsWith("OK LOGIN") || upper.startsWith("LOGIN_OK")) {
            onLoginSuccess();
        } else if (upper.startsWith("ERR") || upper.contains("DUPLICATE_ROOM") || upper.contains("ALREADY_IN_ROOM")) {
            handleServerErrorMessage(rawLine);
        }
    }

    private void showDuplicateRoomConfirmDialog() {
        String targetId = pendingDuplicateRoomId;
        String targetName = pendingDuplicateRoomName;
        // [FIX] 상태를 먼저 비워서, 모달이 떠 있는 동안 들어온 다른 오류가 팝업을 또 띄우지 않게 한다.
        pendingDuplicateRoomId = null;
        pendingDuplicateRoomName = null;
        if (targetId == null && targetName != null) targetId = computeRoomId(targetName);
        if (targetId == null) return;
        if (duplicateDialogOpen) return;

        String shownName = roomNames.getOrDefault(targetId,
                serverRoomNames.getOrDefault(targetId, targetName != null ? targetName : targetId));
        duplicateDialogOpen = true;
        int choice;
        try {
            choice = JOptionPane.showConfirmDialog(
                    this,
                    "이미 있는 채팅방입니다. 들어가시겠습니까? (" + shownName + ")",
                    "중복 채팅방 안내",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE
            );
        } finally {
            duplicateDialogOpen = false;
        }
        if (choice != JOptionPane.YES_OPTION) return;

        if (joinedRooms.contains(targetId)) { // 이미 들어가 있는 방
            switchRoom(targetId);
            return;
        }
        registerRoomLocally(targetId, shownName);
        if (!isConnected) {
            joinedRooms.add(targetId);
            switchRoom(targetId);
            return;
        }
        // [FIX] 인원수를 로컬에서 부풀리지 않는다. JOIN_OK + ROOM_INFO로 확정한다.
        pendingJoinRoomId = targetId;
        sendCommand("/JOIN_ROOM " + targetId);
    }

    private void handleServerErrorMessage(String detail) {
        // 구버전 서버는 ARENA_OPEN에 UNKNOWN_COMMAND를 반환한다. 이때도 대기를 해제해야 한다.
        if (gameRequestPending && (detail.startsWith("UNKNOWN_COMMAND") || detail.startsWith("NOT_IMPLEMENTED"))) {
            clearGameRequest();
            JOptionPane.showMessageDialog(this,
                    "접속한 서버가 새 게임 명령을 지원하지 않습니다.\n기존 서버를 종료하고 현재 프로젝트의 서버를 다시 실행해 주세요.\n서버 재시작 후 앱도 다시 실행해야 합니다.",
                    "게임 서버 업데이트 필요", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (detail.startsWith("ARENA_") || (gameRequestPending && (detail.startsWith("BAD_REQUEST") || detail.startsWith("LOGIN_REQUIRED")))) {
            clearGameRequest();
            JOptionPane.showMessageDialog(gameStage != null && gameStage.isDisplayable() ? gameStage : this,
                    detail.substring(detail.indexOf(' ') + 1), "게임 안내", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (emoticonDialog != null && (detail.startsWith("EMOTICON_") || detail.startsWith("NOT_ENOUGH_COINS")
                || detail.startsWith("ALREADY_OWNED") || detail.startsWith("PURCHASE_FAILED"))) {
            emoticonDialog.showStatus(detail.substring(detail.indexOf(' ') + 1));
            sendCommand("/COIN_BALANCE"); sendCommand("/EMOTICON_MY");
            return;
        }

        // 형식: /ERROR CODE 설명  (서버 오류에는 방 ID가 없으므로 '대기 중인 요청'으로 어느 방인지 판단한다)
        if (detail.contains("DUPLICATE_ROOM")) {
            if (pendingCreateRoomId != null) {
                // 내가 방금 만들려던 방이 이미 서버에 있음 -> 확인 팝업
                pendingDuplicateRoomId = pendingCreateRoomId;
                pendingDuplicateRoomName = pendingCreateRoomName;
                pendingCreateRoomId = null;
                pendingCreateRoomName = null;
                showDuplicateRoomConfirmDialog();
            }
            // 로그인 직후 기본 방(ROOM-1~3) 생성 중복은 정상 상황이므로 조용히 무시
            return;
        }
        if (detail.contains("ALREADY_IN_ROOM")) {
            // 기본 방 재입장 등: 이미 들어가 있는 방. 상태만 맞춘다.
            if (pendingJoinRoomId != null) {
                joinedRooms.add(pendingJoinRoomId);
                switchRoom(pendingJoinRoomId);
                pendingJoinRoomId = null;
            }
            return;
        }
        if (detail.contains("ROOM_NOT_FOUND")) {
            if (pendingJoinRoomId != null) {
                String gone = pendingJoinRoomId;
                pendingJoinRoomId = null;
                if (!joinedRooms.contains(gone) && roomNames.size() > 1) removeRoomLocally(gone);
                appendSystemNotice("서버 안내", "입장하려던 방이 이미 사라졌습니다.");
                requestRoomListSoon();
            }
            if (!initialSyncDone) return;
            return;
        }
        if (detail.contains("ROOM_LIMIT") || detail.contains("방 이름") || detail.contains("방 ID")) {
            pendingCreateRoomId = null;
            pendingCreateRoomName = null;
        }
        appendSystemNotice("서버 안내", detail);
        if (detail.contains("FORBIDDEN") || detail.contains("방을 만든 사람만")) {
            JOptionPane.showMessageDialog(
                    this,
                    "방장이 아니므로 권한이 없습니다.\n(공지 수정 및 방 삭제는 방을 만든 사람만 가능합니다.)",
                    "권한 없음",
                    JOptionPane.WARNING_MESSAGE
            );
        }
    }

    private void onLoginSuccess() {
        idToNick.put(myUserId, myNickname);
        initialSyncDone = false;
        pendingCreateRoomId = null;
        pendingJoinRoomId = null;
        recordLoginMember(myNickname);

        // 기본 방: 없으면 만들고(생성자는 자동 입장), 있으면 DUPLICATE_ROOM -> 무시 후 JOIN.
        // 이미 생성자로 들어간 방에 JOIN을 보내면 ALREADY_IN_ROOM이 오는데, 이것도 조용히 무시된다.
        sendCommand("/CREATE_ROOM ROOM-1 네프 4조 프로젝트방");
        sendCommand("/CREATE_ROOM ROOM-2 전체 자유 로비");
        sendCommand("/CREATE_ROOM ROOM-3 미니게임 내기방");
        sendCommand("/JOIN_ROOM ROOM-1");
        sendCommand("/JOIN_ROOM ROOM-2");
        sendCommand("/JOIN_ROOM ROOM-3");
        joinedRooms.addAll(Arrays.asList("ROOM-1", "ROOM-2", "ROOM-3"));
        sendCommand("/ROOM_LIST");
        sendCommand("/USER_LIST");
        sendCommand("/EMOTICON_MY");
        sendCommand("/COIN_BALANCE");
        sendCommand("/GAME_RECORD");
    }

    private void dispatchParsedMessage(Message msg) {
        String cmd = msg.command();
        String args = msg.arguments();

        switch (cmd) {
            case "LOGIN_OK": {
                onLoginSuccess();
                break;
            }
            case "CHAT":
            case "MSG":
            case "BROADCAST": {
                String[] f4 = args.split(" +", 4);
                if (f4.length >= 4) {
                    String roomId = f4[0];
                    String msgId = f4[1];
                    String senderId = f4[2];
                    String content = f4[3];

                    if (senderId.equals(myUserId)) {
                        syncLastOwnMessageId(roomId, msgId);
                        break;
                    }

                    String sender = resolveNickname(senderId);
                    recordLoginMember(sender);
                    roomNames.putIfAbsent(roomId, roomId);
                    roomMembers.computeIfAbsent(roomId, k -> new LinkedHashSet<>()).add(sender);
                    addMessageToRoom(roomId, msgId, sender, content, 0, false);

                    if (roomId.equals(currentRoomId)) {
                        markMyMessagesAsRead(roomId);
                        refreshMemberListUI();
                        sendCommand("/READ_MESSAGE " + roomId + " " + msgId);
                    }
                }
                break;
            }
            case "EMOTICON": {
                // 서버 응답: 방 ID, 메시지 ID, 발신자 ID, 상품 ID, 기본 기호.
                String[] f = args.split(" +", 5);
                if (f.length == 5 && f[3].matches("E0[1-6]")) {
                    String sender = resolveNickname(f[2]);
                    boolean mine = f[2].equals(myUserId);
                    addMessageToRoom(f[0], f[1], sender, f[3], 0, mine);
                    if (f[0].equals(currentRoomId)) {
                        sendCommand("/READ_MESSAGE " + f[0] + " " + f[1]);
                    }
                }
                break;
            }
            case "EMOTICON_BUY_OK": {
                ownedEmoticons.add(args.trim());
                if (emoticonDialog != null) {
                    emoticonDialog.showStatus(EmoticonShopDialog.codeToEmoji(args.trim()) + " 구매 완료! 내 이모티콘에서 전송하세요.");
                    emoticonDialog.refreshState(myCoins);
                }
                break;
            }
            case "EMOTICON_MY": {
                String[] f = args.trim().split(" +");
                ownedEmoticons.clear();
                for (int i = 1; i + 2 < f.length; i += 3) {
                    if (f[i].matches("E0[1-6]")) ownedEmoticons.add(f[i]);
                }
                if (emoticonDialog != null) emoticonDialog.refreshState(myCoins);
                break;
            }
            case "JOIN_OK": {
                // 형식: /JOIN_OK roomId roomName  (내가 입장 성공)
                String[] f = args.trim().split(" +", 2);
                String rid = f[0].trim();
                registerRoomLocally(rid, f.length >= 2 ? f[1].trim() : rid);
                joinedRooms.add(rid);
                roomMembers.get(rid).add(myNickname);
                // [FIX] 나중에 들어온 쪽은 기존 인원을 모르므로 '최소 2명(방장+나)'으로 임시 표시하고
                //       곧바로 ROOM_LIST로 서버 인원수를 받아 확정한다. (예전엔 1로 남았음)
                int provisional = Math.max(2, roomMembers.get(rid).size());
                serverRoomCounts.put(rid, Math.max(serverRoomCounts.getOrDefault(rid, 0) + 1, provisional));
                if (rid.equals(pendingJoinRoomId)) {
                    pendingJoinRoomId = null;
                    switchRoom(rid);
                }
                requestRoomListSoon();
                refreshRoomListUI();
                refreshMemberListUI();
                updateHeaderStatusText();
                break;
            }
            case "ROOM_JOINED":
            case "JOIN_ROOM":
            case "JOIN": {
                // 형식: /ROOM_JOINED roomId userId nickname  (다른 사람이 내 방에 입장)
                String[] f = args.trim().split(" +", 3);
                if (f.length >= 2) {
                    String targetRoom = f[0].trim();
                    String joinUserId = f[1].trim();
                    String joinNick = f.length >= 3 ? f[2].trim() : resolveNickname(joinUserId);
                    if (!joinUserId.equals(joinNick)) idToNick.put(joinUserId, joinNick);
                    recordLoginMember(joinNick);
                    registerRoomLocally(targetRoom, targetRoom);
                    Set<String> members = roomMembers.get(targetRoom);
                    members.add(myNickname);
                    boolean added = members.add(joinNick);
                    if (added) serverRoomCounts.put(targetRoom, serverRoomCounts.getOrDefault(targetRoom, 1) + 1);
                    requestRoomListSoon();
                    refreshRoomListUI();
                    refreshMemberListUI();
                    updateHeaderStatusText();
                }
                break;
            }
            case "ROOM_LEFT":
            case "LEAVE_ROOM":
            case "LEAVE": {
                String[] f = args.trim().split(" +", 2);
                if (f.length >= 2) {
                    String targetRoom = f[0].trim();
                    String leaverNick = resolveNickname(f[1].trim());
                    Set<String> members = roomMembers.get(targetRoom);
                    if (members != null) members.remove(leaverNick);
                    // 임시 감소 후 서버 값으로 다시 맞춘다.
                    Integer cur = serverRoomCounts.get(targetRoom);
                    if (cur != null) serverRoomCounts.put(targetRoom, Math.max(1, cur - 1));
                    requestRoomListSoon();
                    refreshRoomListUI();
                    updateHeaderStatusText();
                }
                break;
            }
            case "READ":
            case "READ_ACK":
            case "MESSAGE_READ": {
                // 형식: /MESSAGE_READ 방ID 메시지번호 읽은사람ID 안읽은사람수  (서버가 계산한 값을 그대로 쓴다)
                String[] f = args.trim().split(" +");
                String targetRoom = f.length >= 1 && !f[0].isBlank() ? f[0] : currentRoomId;
                boolean updated = false;
                if (f.length >= 4) {
                    List<ChatItem> list = roomMessages.get(targetRoom);
                    if (list != null) {
                        for (ChatItem item : list) {
                            if (!item.isSystem && item.id.equals(f[1])) {
                                try {
                                    item.unread = Integer.parseInt(f[3]);
                                    updated = true;
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                    }
                }
                if (updated) {
                    if (targetRoom.equals(currentRoomId)) renderChatStream();
                    refreshRoomListUI();
                } else {
                    markMyMessagesAsRead(targetRoom); // 형식을 알 수 없는 알림은 예전 방식대로 처리한다.
                }
                break;
            }
            case "MESSAGE_DELETED":
            case "DELETE_MSG": {
                String[] f = args.split(" +", 3);
                if (f.length >= 2) {
                    String roomId = f[0];
                    String targetMsgId = f[1];
                    List<ChatItem> list = roomMessages.get(roomId);
                    if (list != null) {
                        for (ChatItem item : list) {
                            if (item.id.equals(targetMsgId)) item.deleted = true;
                        }
                        if (roomId.equals(currentRoomId)) renderChatStream();
                    }
                }
                break;
            }
            case "NOTICE": {
                // 형식: /NOTICE 방ID 올린사람ID 공지내용  (서버가 방 전체에 보낸다)
                String[] f = args.trim().split(" +", 3);
                if (f.length >= 3) {
                    roomNotices.put(f[0], f[2].trim());
                    if (f[0].equals(currentRoomId)) updateHeaderStatusText();
                }
                break;
            }
            case "NOTICE_CLEARED": {
                // 형식: /NOTICE_CLEARED 방ID 지운사람ID  (방장이 공지를 지웠다)
                String roomId = args.trim().split(" +", 2)[0];
                roomNotices.put(roomId, "없음");
                if (roomId.equals(currentRoomId)) updateHeaderStatusText();
                break;
            }
            case "SET_NOTICE":
            case "NOTICE_UPDATED": {
                String[] f = args.split(" +", 2);
                if (f.length >= 2) {
                    String roomId = f[0];
                    String cleanedNotice = sanitizeNoticeText(f[1]);
                    roomNotices.put(roomId, cleanedNotice);
                    if (roomId.equals(currentRoomId)) updateHeaderStatusText();
                }
                break;
            }
            case "CREATE_ROOM":
            case "ROOM_CREATED": {
                // 형식: /ROOM_CREATED roomId roomName  (서버가 생성자를 이미 방에 넣은 상태)
                String[] f = args.trim().split(" +", 2);
                if (f.length >= 1 && !f[0].isBlank()) {
                    String rId = f[0].trim();
                    String rName = f.length >= 2 ? f[1].trim() : rId;
                    registerRoomLocally(rId, rName);
                    roomNames.put(rId, rName);
                    joinedRooms.add(rId);
                    roomOwners.put(rId, myUserId);
                    roomMembers.get(rId).add(myNickname);
                    serverRoomCounts.put(rId, 1); // 방금 만든 방은 서버 기준 1명
                    boolean mine = rId.equals(pendingCreateRoomId);
                    if (mine) {
                        pendingCreateRoomId = null;
                        pendingCreateRoomName = null;
                        switchRoom(rId);
                    }
                    requestRoomListSoon();
                    refreshRoomListUI();
                    updateHeaderStatusText();
                }
                break;
            }
            case "ROOM_INFO": {
                // 형식: /ROOM_INFO roomId memberCount ownerId roomName
                String[] f = args.trim().split(" +", 4);
                if (f.length >= 2) {
                    String rId = f[0].trim();
                    String rName = f.length >= 4 ? f[3].trim() : rId;
                    listedRoomsThisRound.add(rId);
                    serverRoomNames.put(rId, rName);
                    // [FIX] 내가 들어가 있지 않은 방은 사이드바에 넣지 않는다.
                    //  (예전엔 '+ 새 채팅'을 누를 때 보낸 /ROOM_LIST 응답으로 남의 방이 목록에 저절로 나타났음)
                    if (!joinedRooms.contains(rId) && !rId.equals(pendingJoinRoomId)) break;
                    registerRoomLocally(rId, rName);
                    if (f.length >= 3) roomOwners.put(rId, f[2].trim());
                    try {
                        // [FIX] 서버 인원수를 그대로(권위 값으로) 쓴다. 로컬 추정치와 max()로 섞지 않는다.
                        serverRoomCounts.put(rId, Math.max(0, Integer.parseInt(f[1].trim())));
                    } catch (NumberFormatException ignored) {}
                    refreshRoomListUI();
                    if (rId.equals(currentRoomId)) updateHeaderStatusText();
                }
                break;
            }
            case "ROOM_LIST_END": {
                initialSyncDone = true;
                // [FIX] 서버 목록에 없는 방(다른 사람이 지우거나 모두 나가 사라진 방)을 정리한다.
                //  내가 들어가 있는 방은 ROOM_DELETED로 따로 통보되므로 여기서 지우지 않는다(요청 경합 방지).
                if (isConnected) {
                    serverRoomNames.keySet().retainAll(listedRoomsThisRound);
                    for (String rId : new ArrayList<>(roomNames.keySet())) {
                        // [FIX] 참여하지 않은 방은 서버에 있더라도 목록에서 뺀다.
                        if (!joinedRooms.contains(rId) && !rId.equals(pendingJoinRoomId)
                                && !rId.equals(pendingCreateRoomId) && roomNames.size() > 1) {
                            removeRoomLocally(rId);
                        }
                    }
                }
                listedRoomsThisRound.clear();
                refreshRoomListUI();
                updateHeaderStatusText();
                break;
            }
            case "DELETE_ROOM":
            case "ROOM_DELETED": {
                String rId = args.trim().split(" +")[0];
                if (roomNames.size() > 1 && roomNames.containsKey(rId)) {
                    String deletedName = roomNames.getOrDefault(rId, rId);
                    removeRoomLocally(rId);
                    appendSystemNotice("방 삭제", "'" + deletedName + "' 채팅방이 삭제되었습니다.");
                    JOptionPane.showMessageDialog(
                            this,
                            "'" + deletedName + "' 채팅방이 삭제되었습니다.",
                            "방 삭제 완료",
                            JOptionPane.INFORMATION_MESSAGE
                    );
                }
                break;
            }
            case "USER_LIST": {
                String[] t = args.trim().split(" +");
                idToNick.clear();
                loggedInMembers.clear();
                for (int i = 1; i + 1 < t.length; i += 2) {
                    String uid = t[i];
                    String nick = t[i + 1];
                    idToNick.put(uid, nick);
                    recordLoginMember(nick);
                }
                recordLoginMember(myNickname);

                refreshMemberListUI();
                refreshRoomListUI();
                updateHeaderStatusText();
                break;
            }
            case "ARENA_PENDING":
            case "ARENA_INVITE":
            case "ARENA_START":
            case "ARENA_ROUND":
            case "ARENA_STATE":
            case "ARENA_LOCKED":
            case "ARENA_RESULT":
            case "ARENA_END":
            case "ARENA_CLOSED": {
                receiveArena(msg.command(), args.trim().split(" +"));
                break;
            }
            case "GAME_RECORD": {
                String[] f = args.trim().split(" +");
                for (int i = 0; i + 1 < f.length; i += 2) {
                    int record = Integer.parseInt(f[i + 1]);
                    if (f[i].equals("RPS")) bestRpsStreak = record;
                    if (f[i].equals("CHAMCHAMCHAM")) bestChamStreak = record;
                    if (f[i].equals("BASKETBALL")) bestBasketballScore = record;
                }
                refreshGameRecords();
                break;
            }
            case "COIN_BALANCE":
            case "COIN":
            case "COIN_UPDATE": {
                try {
                    int coins = Integer.parseInt(args.trim().split(" +")[0]);
                    updateCoinDisplays(coins);
                } catch (NumberFormatException ignored) {}
                break;
            }
            case "ERROR": {
                // [FIX] 모든 오류를 한 곳(handleServerErrorMessage)에서 처리한다.
                handleServerErrorMessage(args);
                break;
            }
            default:
                break;
        }
    }

    private String resolveNickname(String userIdOrNick) {
        if (userIdOrNick == null || userIdOrNick.isBlank()) return "알 수 없음";
        String mapped = idToNick.get(userIdOrNick.trim());
        if (mapped != null) return mapped;
        String cleaned = cleanNickname(userIdOrNick);
        return cleaned != null ? cleaned : userIdOrNick.trim();
    }

    private void syncLastOwnMessageId(String roomId, String serverMsgId) {
        List<ChatItem> list = roomMessages.get(roomId);
        if (list == null || serverMsgId == null || serverMsgId.isBlank()) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            ChatItem item = list.get(i);
            if (item.isMine && !item.id.equals(serverMsgId)) {
                item.id = serverMsgId;
                break;
            }
        }
    }

    private String cleanNickname(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String token = raw.trim();
        if (token.matches("\\d+")) return null;
        if (token.contains(":")) {
            token = token.substring(token.indexOf(':') + 1).trim();
        }
        if (token.isEmpty() || token.matches("^u_[0-9a-fA-F]+(_\\d+)?$")) {
            return null;
        }
        return token;
    }

    private String sanitizeNoticeText(String rawNotice) {
        if (rawNotice == null || rawNotice.isBlank()) return "없음";
        String cleaned = rawNotice.trim().replaceFirst("^u_[0-9a-fA-F]+_\\d+\\s*", "").trim();
        return cleaned.isEmpty() ? "없음" : cleaned;
    }

    private void markMyMessagesAsRead(String roomId) {
        List<ChatItem> list = roomMessages.get(roomId);
        if (list == null) return;
        boolean changed = false;
        for (ChatItem item : list) {
            if (item.isMine && item.unread > 0) {
                item.unread = 0;
                changed = true;
            }
        }
        if (changed) {
            refreshRoomListUI();
            if (roomId.equals(currentRoomId)) {
                renderChatStream();
            }
        }
    }

    // ==================== 1-A. 좌측 세로 아이콘 레일 ====================
    private JPanel buildLeftNavRail() {
        JPanel rail = new JPanel();
        rail.setLayout(new BoxLayout(rail, BoxLayout.Y_AXIS));
        rail.setPreferredSize(new Dimension(64, 0));
        rail.setBackground(BG_RAIL);
        rail.setBorder(new MatteBorder(0, 0, 0, 1, BORDER_LIGHT));

        rail.add(Box.createVerticalStrut(16));

        RoundedPanel brandIcon = new RoundedPanel(14, SKY_PRIMARY);
        brandIcon.setMaximumSize(new Dimension(42, 42));
        brandIcon.setPreferredSize(new Dimension(42, 42));
        brandIcon.setLayout(new GridBagLayout());
        brandIcon.add(new CloudBadgeLogo());
        brandIcon.setAlignmentX(Component.CENTER_ALIGNMENT);
        brandIcon.setToolTipText("MoyeoTalk");
        rail.add(brandIcon);
        rail.add(Box.createVerticalStrut(22));

        rail.add(createRailMenuButton("채팅", "CHAT", "CHAT".equals(activeRailMenu), () -> {
            setActiveRailMenu("CHAT");
            inputArea.requestFocusInWindow();
        }));
        rail.add(Box.createVerticalStrut(10));
        rail.add(createRailMenuButton("상점", "SHOP", "SHOP".equals(activeRailMenu), () -> {
            setActiveRailMenu("SHOP");
            openEmoticonShop();
            setActiveRailMenu("CHAT");
        }));
        rail.add(Box.createVerticalStrut(10));
        rail.add(createRailMenuButton("전적", "RECORD", "RECORD".equals(activeRailMenu), () -> {
            setActiveRailMenu("RECORD");
            showRecordDialog();
            setActiveRailMenu("CHAT");
        }));

        rail.add(Box.createVerticalGlue());

        rail.add(createRailMenuButton(IS_DARK ? "라이트" : "다크", "THEME", false, () -> {
            applyTheme(!IS_DARK);
            rebuildEntireUI();
        }));
        rail.add(Box.createVerticalStrut(10));

        rail.add(createRailMenuButton("내정보", "PROFILE", "PROFILE".equals(activeRailMenu), () -> {
            setActiveRailMenu("PROFILE");
            showProfileDialog();
            setActiveRailMenu("CHAT");
        }));
        rail.add(Box.createVerticalStrut(16));

        return rail;
    }

    private static class CloudBadgeLogo extends JComponent {
        CloudBadgeLogo() { setPreferredSize(new Dimension(28, 22)); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Float(2, 8, 10, 10));
            g2.fill(new Ellipse2D.Float(8, 2, 13, 13));
            g2.fill(new Ellipse2D.Float(16, 7, 10, 10));
            g2.fill(new RoundRectangle2D.Float(4, 11, 20, 8, 8, 8));
            g2.dispose();
        }
    }

    private JPanel createRailMenuButton(String label, String iconType, boolean active, Runnable onClick) {
        RoundedPanel btn = new RoundedPanel(14, active ? SKY_PRIMARY : BG_RAIL);
        btn.setLayout(new BoxLayout(btn, BoxLayout.Y_AXIS));
        btn.setMaximumSize(new Dimension(50, 54));
        btn.setPreferredSize(new Dimension(50, 54));
        btn.setBorder(new EmptyBorder(7, 4, 6, 4));
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);

        VectorNavIcon icon = new VectorNavIcon(iconType, active ? Color.WHITE : ("THEME".equals(iconType) && IS_DARK ? COIN_GOLD : TEXT_SECONDARY));
        icon.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel text = new JLabel(label);
        text.setFont(new Font("맑은 고딕", Font.BOLD, 10));
        text.setForeground(active ? Color.WHITE : TEXT_SECONDARY);
        text.setAlignmentX(Component.CENTER_ALIGNMENT);

        btn.add(icon);
        btn.add(Box.createVerticalStrut(3));
        btn.add(text);

        btn.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { if (!active) btn.setBgColor(BG_HOVER); }
            @Override public void mouseExited(MouseEvent e) { if (!active) btn.setBgColor(BG_RAIL); }
            @Override public void mouseClicked(MouseEvent e) { onClick.run(); }
        });
        return btn;
    }

    private static class VectorNavIcon extends JComponent {
        private final String type;
        private final Color color;

        VectorNavIcon(String type, Color color) {
            this.type = type;
            this.color = color;
            setPreferredSize(new Dimension(22, 22));
            setMaximumSize(new Dimension(22, 22));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(2f));

            switch (type) {
                case "CHAT":
                    g2.drawRoundRect(3, 4, 16, 12, 6, 6);
                    g2.drawLine(7, 16, 5, 19);
                    break;
                case "SHOP":
                    g2.drawRoundRect(4, 7, 14, 12, 4, 4);
                    g2.drawArc(7, 3, 8, 8, 0, 180);
                    break;
                case "RECORD":
                    g2.drawLine(5, 18, 5, 11);
                    g2.drawLine(11, 18, 11, 6);
                    g2.drawLine(17, 18, 17, 9);
                    break;
                case "THEME":
                    g2.drawOval(5, 5, 12, 12);
                    g2.fillOval(8, 5, 9, 9);
                    break;
                default:
                    g2.drawOval(7, 3, 8, 8);
                    g2.drawArc(4, 13, 14, 10, 0, 180);
                    break;
            }
            g2.dispose();
        }
    }

    // ==================== 1-B. 채팅방 목록 사이드바 ====================
    private JPanel buildLeftRoomSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(275, 0));
        sidebar.setBackground(BG_SIDEBAR);
        sidebar.setBorder(new MatteBorder(0, 0, 0, 1, BORDER_LIGHT));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.setBorder(new EmptyBorder(18, 14, 12, 14));

        JLabel logo = new JLabel("MoyeoTalk");
        logo.setFont(new Font("맑은 고딕", Font.BOLD, 18));
        logo.setForeground(SKY_PRIMARY);

        RoundedButton newRoomBtn = new RoundedButton("+ 새 채팅", 14, SKY_PRIMARY, SKY_DEEP, Color.WHITE);
        newRoomBtn.setPreferredSize(new Dimension(92, 30));
        newRoomBtn.setMargin(new Insets(0, 4, 0, 4));
        newRoomBtn.setFont(new Font("맑은 고딕", Font.BOLD, 11));
        newRoomBtn.addActionListener(e -> promptCreateOrJoinRoom());

        top.add(logo, BorderLayout.WEST);
        top.add(newRoomBtn, BorderLayout.EAST);
        sidebar.add(top, BorderLayout.NORTH);

        roomListPanel = new JPanel();
        roomListPanel.setLayout(new BoxLayout(roomListPanel, BoxLayout.Y_AXIS));
        roomListPanel.setOpaque(false);
        roomListPanel.setBorder(new EmptyBorder(4, 10, 10, 10));
        sidebar.add(roomListPanel, BorderLayout.CENTER);

        JPanel myProfile = new JPanel(new BorderLayout(10, 0));
        myProfile.setBackground(BG_MAIN);
        myProfile.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(1, 0, 0, 0, BORDER_LIGHT),
                new EmptyBorder(12, 14, 12, 14)
        ));
        myProfile.add(new AvatarBadge(myNickname, SKY_PRIMARY, true), BorderLayout.WEST);

        JPanel info = new JPanel(new GridLayout(2, 1));
        info.setOpaque(false);
        JLabel nameLbl = new JLabel(myNickname + " (나)");
        nameLbl.setFont(FONT_SUBTITLE);
        nameLbl.setForeground(TEXT_PRIMARY);

        sidebarCoinLabel = new JLabel("보유 코인: " + myCoins + " C");
        sidebarCoinLabel.setFont(FONT_SMALL);
        sidebarCoinLabel.setForeground(SKY_PRIMARY);

        info.add(nameLbl);
        info.add(sidebarCoinLabel);
        myProfile.add(info, BorderLayout.CENTER);

        sidebar.add(myProfile, BorderLayout.SOUTH);
        return sidebar;
    }

    private void refreshRoomListUI() {
        roomListPanel.removeAll();

        List<String> orderedIds = new ArrayList<>(roomNames.keySet());
        orderedIds.sort((a, b) -> Boolean.compare(pinnedRooms.contains(b), pinnedRooms.contains(a)));

        for (String rId : orderedIds) {
            String rName = roomNames.get(rId);
            boolean selected = rId.equals(currentRoomId);
            boolean isPinned = pinnedRooms.contains(rId);
            int unreadCount = roomUnreadBadges.getOrDefault(rId, 0);
            int memberCount = getEffectiveRoomMemberCount(rId);

            RoundedPanel item = new RoundedPanel(14, selected ? BG_HOVER : BG_SIDEBAR);
            item.setLayout(new BorderLayout(8, 0));
            item.setBorder(new EmptyBorder(9, 10, 9, 8));
            item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
            item.setCursor(new Cursor(Cursor.HAND_CURSOR));

            item.add(new AvatarBadge(rName, selected ? SKY_PRIMARY : new Color(100, 116, 139), selected), BorderLayout.WEST);

            JPanel textCol = new JPanel(new GridLayout(2, 1, 0, 2));
            textCol.setOpaque(false);

            JLabel titleLbl = new JLabel((isPinned ? "★ " : "") + rName + " (" + memberCount + ")");
            titleLbl.setFont(FONT_SUBTITLE);
            titleLbl.setForeground(TEXT_PRIMARY);

            List<ChatItem> msgs = roomMessages.getOrDefault(rId, Collections.emptyList());
            String lastMsg = msgs.isEmpty()
                    ? "새로운 대화를 시작해 보세요"
                    : (msgs.get(msgs.size() - 1).deleted ? "삭제된 메시지" : msgs.get(msgs.size() - 1).content);
            if (lastMsg.matches("E0[1-6]")) lastMsg = "[이모티콘]";
            JLabel previewLbl = new JLabel(lastMsg);
            previewLbl.setFont(FONT_SMALL);
            previewLbl.setForeground(unreadCount > 0 ? TEXT_PRIMARY : TEXT_SECONDARY);

            textCol.add(titleLbl);
            textCol.add(previewLbl);
            item.add(textCol, BorderLayout.CENTER);

            JPanel eastCol = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
            eastCol.setOpaque(false);

            if (unreadCount > 0) {
                RoundedPanel redBadge = new RoundedPanel(10, new Color(239, 68, 68));
                redBadge.setPreferredSize(new Dimension(22, 18));
                redBadge.setLayout(new GridBagLayout());
                JLabel badgeTxt = new JLabel(String.valueOf(unreadCount));
                badgeTxt.setFont(new Font("맑은 고딕", Font.BOLD, 10));
                badgeTxt.setForeground(Color.WHITE);
                redBadge.add(badgeTxt);
                eastCol.add(redBadge);
            }

            if (roomNames.size() > 1) {
                MiniActionIcon leaveBtn = new MiniActionIcon("DOOR_OPEN", TEXT_SECONDARY, "방 나가기");
                leaveBtn.addActionListener(ev -> leaveRoom(rId, rName));
                eastCol.add(leaveBtn);

                MiniActionIcon deleteBtn = new MiniActionIcon("TRASH", new Color(220, 38, 38), "방 삭제");
                deleteBtn.addActionListener(ev -> confirmAndDeleteRoom(rId, rName));
                eastCol.add(deleteBtn);
            }

            item.add(eastCol, BorderLayout.EAST);

            JPopupMenu roomMenu = new JPopupMenu();
            JMenuItem pinItem = new JMenuItem(isPinned ? "상단 고정 해제" : "★ 상단 즐겨찾기 고정");
            pinItem.addActionListener(ev -> {
                if (pinnedRooms.contains(rId)) pinnedRooms.remove(rId);
                else pinnedRooms.add(rId);
                refreshRoomListUI();
            });
            roomMenu.add(pinItem);

            if (roomNames.size() > 1) {
                JMenuItem leaveItem = new JMenuItem("방 나가기");
                leaveItem.addActionListener(ev -> leaveRoom(rId, rName));
                roomMenu.add(leaveItem);

                JMenuItem delRoomItem = new JMenuItem("채팅방 삭제");
                delRoomItem.addActionListener(ev -> confirmAndDeleteRoom(rId, rName));
                roomMenu.add(delRoomItem);
            }

            item.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (e.isPopupTrigger()) roomMenu.show(e.getComponent(), e.getX(), e.getY()); }
                @Override public void mouseReleased(MouseEvent e) { if (e.isPopupTrigger()) roomMenu.show(e.getComponent(), e.getX(), e.getY()); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (!SwingUtilities.isRightMouseButton(e)) {
                        switchRoom(rId);
                        refreshRoomListUI();
                    }
                }
            });

            roomListPanel.add(item);
            roomListPanel.add(Box.createVerticalStrut(6));
        }
        roomListPanel.revalidate();
        roomListPanel.repaint();
    }

    private static class MiniActionIcon extends JButton {
        private final String kind;
        private final Color tint;

        MiniActionIcon(String kind, Color tint, String tooltip) {
            this.kind = kind;
            this.tint = tint;
            setToolTipText(tooltip);
            setPreferredSize(new Dimension(22, 22));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setCursor(new Cursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(tint);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            if ("DOOR_OPEN".equals(kind)) {
                g2.drawRect(5, 4, 8, 14);
                g2.drawPolygon(new int[]{13, 18, 18, 13}, new int[]{6, 4, 18, 16}, 4);
                g2.drawLine(10, 11, 10, 12);
            } else {
                g2.drawLine(5, 6, 17, 6);
                g2.drawRect(9, 4, 4, 2);
                g2.drawRect(7, 6, 8, 12);
                g2.drawLine(10, 9, 10, 15);
                g2.drawLine(12, 9, 12, 15);
            }
            g2.dispose();
        }
    }

    private String normalizeRoomMatchKey(String text) {
        if (text == null) return "";
        return text.trim().replaceAll("\\s+", "").toLowerCase();
    }

    private String findExistingRoomId(String inputName, String computedId) {
        String normInput = normalizeRoomMatchKey(inputName);
        for (Map.Entry<String, String> entry : roomNames.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key.equalsIgnoreCase(inputName.trim()) || key.equalsIgnoreCase(computedId)) {
                return key;
            }
            if (val != null && normalizeRoomMatchKey(val).equals(normInput)) {
                return key;
            }
        }
        // [FIX] 목록에 안 보이는(참여하지 않은) 서버 방도 중복 판정에 포함한다.
        for (Map.Entry<String, String> entry : serverRoomNames.entrySet()) {
            String key = entry.getKey();
            if (key.equalsIgnoreCase(inputName.trim()) || key.equalsIgnoreCase(computedId)
                    || (entry.getValue() != null && normalizeRoomMatchKey(entry.getValue()).equals(normInput))) {
                return key;
            }
        }
        return null;
    }

    private void promptCreateOrJoinRoom() {
        // [FIX] 입력창이 떠 있는 동안 최신 방 목록을 받아 두어, 다른 사람이 만든 방도 중복 판정에 포함한다.
        sendCommand("/ROOM_LIST");
        String input = JOptionPane.showInputDialog(
                this,
                "만들거나 입장할 채팅방 이름을 입력하세요:",
                "새 채팅방 만들기",
                JOptionPane.PLAIN_MESSAGE
        );
        if (input == null || input.trim().isEmpty()) return;
        String cleanName = input.trim();
        if (cleanName.length() > 30) {
            JOptionPane.showMessageDialog(this, "방 이름은 30자까지입니다.", "입력 오류", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String computedId = computeRoomId(cleanName);
        String matchedRoomId = findExistingRoomId(cleanName, computedId);

        if (matchedRoomId != null) {
            // 이미 내가 들어가 있는 방이면 팝업 없이 그 방으로 이동만 한다.
            if (joinedRooms.contains(matchedRoomId)) {
                switchRoom(matchedRoomId);
                return;
            }
            pendingDuplicateRoomId = matchedRoomId;
            pendingDuplicateRoomName = roomNames.getOrDefault(matchedRoomId,
                    serverRoomNames.getOrDefault(matchedRoomId, cleanName));
            showDuplicateRoomConfirmDialog();
            return;
        }

        // [FIX] 로컬 목록에 없더라도 서버에는 있을 수 있다(동기화 지연).
        //  - CREATE_ROOM만 보내고, 결과는 서버 응답으로 판단한다.
        //    ROOM_CREATED  -> 생성 성공(서버가 생성자를 자동 입장시킴, JOIN_ROOM 불필요)
        //    ERROR DUPLICATE_ROOM -> 중복 팝업 후 사용자가 원하면 JOIN_ROOM
        //  - 예전 코드는 CREATE 직후 무조건 JOIN_ROOM을 보내고 인원수를 1로 고정해서
        //    중복 팝업이 막히고, 남의 방에 '조용히' 들어가 (1)이 남는 원인이었다.
        if (!isConnected) {
            // 로컬 모드: 바로 로컬 방을 만든다.
            registerRoomLocally(computedId, cleanName);
            joinedRooms.add(computedId);
            serverRoomCounts.put(computedId, 1);
            switchRoom(computedId);
            return;
        }
        pendingCreateRoomId = computedId;
        pendingCreateRoomName = cleanName;
        sendCommand("/CREATE_ROOM " + computedId + " " + cleanName);
    }

    private String computeRoomId(String name) {
        return "ROOM-" + Integer.toHexString(name.toLowerCase().hashCode());
    }

    private void registerRoomLocally(String rId, String rName) {
        // 이름이 ID로 임시 등록돼 있었다면 실제 이름으로 덮어쓴다.
        String old = roomNames.get(rId);
        if (old == null || old.equals(rId)) roomNames.put(rId, rName != null && !rName.isBlank() ? rName : rId);
        roomMessages.putIfAbsent(rId, new ArrayList<>());
        roomUnreadBadges.putIfAbsent(rId, 0);
        roomNotices.putIfAbsent(rId, "클릭하여 공지를 등록하세요.");
        roomMembers.computeIfAbsent(rId, k -> new LinkedHashSet<>());
    }

    /** 방 인원수 관련 이벤트 후 서버의 권위 있는 인원수(ROOM_INFO)를 다시 받는다. 짧은 시간 내 중복 요청은 합친다. */
    private void requestRoomListSoon() {
        if (!isConnected || roomListRefreshQueued) return;
        roomListRefreshQueued = true;
        javax.swing.Timer t = new javax.swing.Timer(150, e -> {
            roomListRefreshQueued = false;
            sendCommand("/ROOM_LIST");
        });
        t.setRepeats(false);
        t.start();
    }

    private void leaveRoom(String roomId, String roomName) {
        if (roomNames.size() <= 1) return;
        sendCommand("/LEAVE_ROOM " + roomId);
        removeRoomLocally(roomId);
        appendSystemNotice("방 퇴장", "'" + roomName + "' 채팅방에서 나갔습니다.");
        JOptionPane.showMessageDialog(
                this,
                "'" + roomName + "' 채팅방에서 나갔습니다.",
                "방 퇴장",
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    private void confirmAndDeleteRoom(String roomId, String roomName) {
        if (roomNames.size() <= 1) return;
        int ok = JOptionPane.showConfirmDialog(
                MoyeoTalkApp.this,
                "'" + roomName + "' 채팅방을 삭제할까요?",
                "방 삭제",
                JOptionPane.YES_NO_OPTION
        );
        if (ok == JOptionPane.YES_OPTION) {
            if (!isConnected) {
                removeRoomLocally(roomId);
                appendSystemNotice("방 삭제", "'" + roomName + "' 채팅방이 삭제되었습니다.");
                JOptionPane.showMessageDialog(
                        this,
                        "'" + roomName + "' 채팅방이 삭제되었습니다.",
                        "방 삭제 완료",
                        JOptionPane.INFORMATION_MESSAGE
                );
            } else {
                sendCommand("/DELETE_ROOM " + roomId);
            }
        }
    }

    private void removeRoomLocally(String roomId) {
        roomNames.remove(roomId);
        roomMessages.remove(roomId);
        roomUnreadBadges.remove(roomId);
        roomNotices.remove(roomId);
        roomMembers.remove(roomId);
        serverRoomCounts.remove(roomId);
        pinnedRooms.remove(roomId);
        joinedRooms.remove(roomId);
        if (currentRoomId.equals(roomId) && !roomNames.isEmpty()) {
            switchRoom(roomNames.keySet().iterator().next());
        }
        refreshRoomListUI();
    }

    private void switchRoom(String roomId) {
        this.currentRoomId = roomId;
        this.currentRoomName = roomNames.getOrDefault(roomId, "채팅방");
        roomUnreadBadges.put(roomId, 0);
        getCurrentRoomMembers().add(myNickname);

        if (roomTitleLabel != null) roomTitleLabel.setText(currentRoomName);
        updateHeaderStatusText();
        refreshMemberListUI();

        List<ChatItem> list = roomMessages.get(roomId);
        String targetMsgId = null;
        if (list != null && !list.isEmpty()) {
            for (ChatItem item : list) {
                if (!item.isMine && item.unread > 0) {
                    item.unread = 0;
                }
                if (!item.isMine && !item.isSystem && !item.deleted) {
                    targetMsgId = item.id;
                }
            }
        }

        renderChatStream();
        refreshRoomListUI();

        if (targetMsgId != null) {
            sendCommand("/READ_MESSAGE " + roomId + " " + targetMsgId);
        }
    }

    private void updateHeaderStatusText() {
        if (statusSubLabel == null) return;
        int count = getEffectiveRoomMemberCount(currentRoomId);
        String notice = sanitizeNoticeText(roomNotices.getOrDefault(currentRoomId, "없음"));
        statusSubLabel.setText("● " + count + "명 온라인 · 공지: " + notice);
    }

    // ==================== 2. 중앙 채팅 영역 ====================
    private JPanel buildCenterChatArea() {
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(BG_MAIN);

        JPanel northWrapper = new JPanel();
        northWrapper.setLayout(new BoxLayout(northWrapper, BoxLayout.Y_AXIS));
        northWrapper.setBackground(BG_MAIN);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(BG_MAIN);
        header.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, BORDER_LIGHT),
                new EmptyBorder(14, 18, 14, 18)
        ));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        left.add(new AvatarBadge(currentRoomName, SKY_PRIMARY, true));

        JPanel titleBox = new JPanel(new GridLayout(2, 1, 0, 2));
        titleBox.setOpaque(false);
        roomTitleLabel = new JLabel(currentRoomName);
        roomTitleLabel.setFont(FONT_TITLE);
        roomTitleLabel.setForeground(TEXT_PRIMARY);

        statusSubLabel = new JLabel("● 1명 온라인 · 공지: 클릭하여 공지를 등록/수정하세요.");
        statusSubLabel.setFont(FONT_SMALL);
        statusSubLabel.setForeground(ONLINE_GREEN);
        statusSubLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
        statusSubLabel.setToolTipText("클릭하여 방 공지 등록/수정");
        statusSubLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                String cur = sanitizeNoticeText(roomNotices.getOrDefault(currentRoomId, ""));
                if ("없음".equals(cur) || cur.startsWith("클릭하여")) cur = "";
                String updated = (String) JOptionPane.showInputDialog(
                        MoyeoTalkApp.this,
                        "채팅방 공지 내용을 입력하세요 (빈칸 입력 시 해제):",
                        "공지 등록/수정",
                        JOptionPane.PLAIN_MESSAGE,
                        null,
                        null,
                        cur
                );
                if (updated != null) {
                    String val = updated.trim().isEmpty() ? "없음" : updated.trim();
                    if (!isConnected) {
                        roomNotices.put(currentRoomId, val);
                        updateHeaderStatusText();
                    } else {
                        sendCommand("없음".equals(val) ? "/SET_NOTICE " + currentRoomId : "/SET_NOTICE " + currentRoomId + " " + val);
                    }
                }
            }
        });

        titleBox.add(roomTitleLabel);
        titleBox.add(statusSubLabel);
        left.add(titleBox);
        header.add(left, BorderLayout.WEST);

        JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        rightWrap.setOpaque(false);

        rightWrap.add(createZoomIconBtn(12, 0, "작은 글씨 (12px)"));
        rightWrap.add(createZoomIconBtn(13, 1, "기본 글씨 (13px)"));
        rightWrap.add(createZoomIconBtn(16, 2, "큰 글씨 (16px)"));

        IconActionButton bellBtn = new IconActionButton("BELL", false, "메시지 수신 알림음 켜기/끄기");
        bellBtn.addActionListener(e -> {
            soundEnabled = !soundEnabled;
            bellBtn.repaint();
            if (soundEnabled) Toolkit.getDefaultToolkit().beep();
        });
        rightWrap.add(bellBtn);

        IconActionButton planeSearchBtn = new IconActionButton("PLANE", false, "현재 방 대화 키워드 검색 (Ctrl+F)");
        planeSearchBtn.addActionListener(e -> toggleSearchBar());
        rightWrap.add(planeSearchBtn);

        RoundedPanel coinPill = new RoundedPanel(18, new Color(254, 249, 195), new Color(253, 224, 71));
        coinPill.setLayout(new FlowLayout(FlowLayout.CENTER, 7, 4));
        coinPill.setBorder(new EmptyBorder(2, 10, 2, 10));
        coinPill.setCursor(new Cursor(Cursor.HAND_CURSOR));

        JLabel goldDot = new JLabel("●");
        goldDot.setFont(new Font("맑은 고딕", Font.BOLD, 11));
        goldDot.setForeground(COIN_GOLD);

        topCoinBadgeLabel = new JLabel(myCoins + " C");
        topCoinBadgeLabel.setFont(FONT_SUBTITLE);
        topCoinBadgeLabel.setForeground(new Color(146, 64, 14));

        coinPill.add(goldDot);
        coinPill.add(topCoinBadgeLabel);
        coinPill.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                setActiveRailMenu("SHOP");
                openEmoticonShop();
                setActiveRailMenu("CHAT");
            }
        });

        rightWrap.add(coinPill);
        header.add(rightWrap, BorderLayout.EAST);
        northWrapper.add(header);

        searchBarPanel = new JPanel(new BorderLayout(8, 0));
        searchBarPanel.setBackground(BG_HOVER);
        searchBarPanel.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, BORDER_LIGHT),
                new EmptyBorder(8, 20, 8, 20)
        ));
        searchBarPanel.setVisible(false);

        JLabel searchPrefix = new JLabel("대화 검색:");
        searchPrefix.setFont(FONT_SMALL);
        searchPrefix.setForeground(IS_DARK ? Color.WHITE : SKY_PRIMARY);

        searchField = new JTextField();
        searchField.setFont(FONT_BODY);
        searchField.setBackground(BG_MAIN);
        searchField.setForeground(TEXT_PRIMARY);
        searchField.setCaretColor(TEXT_PRIMARY);
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_LIGHT),
                new EmptyBorder(4, 8, 4, 8)
        ));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            private void onSearch() {
                currentSearchKeyword = searchField.getText().trim().toLowerCase();
                renderChatStream();
            }
            @Override public void insertUpdate(DocumentEvent e) { onSearch(); }
            @Override public void removeUpdate(DocumentEvent e) { onSearch(); }
            @Override public void changedUpdate(DocumentEvent e) { onSearch(); }
        });

        searchResultLabel = new JLabel("");
        searchResultLabel.setFont(FONT_SMALL);
        searchResultLabel.setForeground(IS_DARK ? COIN_GOLD : SKY_PRIMARY);

        JButton closeSearchBtn = new JButton("닫기");
        closeSearchBtn.setFont(FONT_SMALL);
        closeSearchBtn.addActionListener(e -> toggleSearchBar());

        JPanel searchEast = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        searchEast.setOpaque(false);
        searchEast.add(searchResultLabel);
        searchEast.add(closeSearchBtn);

        searchBarPanel.add(searchPrefix, BorderLayout.WEST);
        searchBarPanel.add(searchField, BorderLayout.CENTER);
        searchBarPanel.add(searchEast, BorderLayout.EAST);
        northWrapper.add(searchBarPanel);

        center.add(northWrapper, BorderLayout.NORTH);

        chatStreamPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                g2.setColor(IS_DARK ? new Color(255, 255, 255, 10) : new Color(0, 122, 255, 8));
                int cx = getWidth() / 2;
                int cy = Math.min(300, getHeight() / 3);

                g2.fill(new Ellipse2D.Float(cx - 30, cy - 12, 28, 28));
                g2.fill(new Ellipse2D.Float(cx - 10, cy - 25, 40, 40));
                g2.fill(new Ellipse2D.Float(cx + 18, cy - 15, 28, 28));
                g2.fill(new RoundRectangle2D.Float(cx - 24, cy + 3, 64, 18, 12, 12));

                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(cx - 20, cy + 32, cx - 18, cy + 42);
                g2.drawLine(cx - 5, cy + 28, cx - 2, cy + 40);
                g2.drawLine(cx + 10, cy + 34, cx + 13, cy + 46);
                g2.drawLine(cx + 25, cy + 28, cx + 27, cy + 38);
                g2.dispose();
            }
        };
        chatStreamPanel.setLayout(new BoxLayout(chatStreamPanel, BoxLayout.Y_AXIS));
        chatStreamPanel.setBackground(BG_MAIN);
        chatStreamPanel.setBorder(new EmptyBorder(12, 0, 12, 0));

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(BG_MAIN);
        wrapper.add(chatStreamPanel, BorderLayout.NORTH);

        chatScrollPane = new JScrollPane(wrapper);
        chatScrollPane.setBorder(null);
        chatScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        center.add(chatScrollPane, BorderLayout.CENTER);

        center.add(buildBottomInputArea(), BorderLayout.SOUTH);
        return center;
    }

    private IconActionButton createZoomIconBtn(int targetFontSize, int zoomLevel, String tooltip) {
        boolean active = CHAT_FONT_SIZE == targetFontSize;
        IconActionButton btn = new IconActionButton("ZOOM_" + zoomLevel, active, tooltip);
        btn.addActionListener(e -> {
            setChatFontSize(targetFontSize);
            rebuildEntireUI();
        });
        return btn;
    }

    private class IconActionButton extends JButton {
        private final String iconKind;
        private final boolean active;
        private boolean hovered = false;

        IconActionButton(String iconKind, boolean active, String tooltip) {
            this.iconKind = iconKind;
            this.active = active;
            setToolTipText(tooltip);
            setPreferredSize(new Dimension(32, 30));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setCursor(new Cursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color bg = active ? SKY_PRIMARY : (hovered ? BG_HOVER : BG_INPUT);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 10, 10));

            Color fg = active ? Color.WHITE : TEXT_PRIMARY;
            g2.setColor(fg);
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            int cx = getWidth() / 2;
            int cy = getHeight() / 2;

            if (iconKind.startsWith("ZOOM_")) {
                int level = Integer.parseInt(iconKind.substring(5));
                int r = (level == 0) ? 4 : (level == 1 ? 5 : 6);
                g2.drawOval(cx - r - 1, cy - r - 1, r * 2, r * 2);
                g2.drawLine(cx + r - 2, cy + r - 2, cx + r + 3, cy + r + 3);
                if (level == 0) {
                    g2.drawLine(cx - 3, cy - 1, cx + 1, cy - 1);
                } else if (level == 2) {
                    g2.drawLine(cx - 4, cy - 1, cx + 2, cy - 1);
                    g2.drawLine(cx - 1, cy - 4, cx - 1, cy + 2);
                }
            } else if ("BELL".equals(iconKind)) {
                g2.drawArc(cx - 5, cy - 6, 10, 10, 0, 180);
                g2.drawLine(cx - 5, cy - 1, cx - 6, cy + 4);
                g2.drawLine(cx + 5, cy - 1, cx + 6, cy + 4);
                g2.drawLine(cx - 7, cy + 4, cx + 7, cy + 4);
                g2.fillOval(cx - 2, cy + 5, 4, 3);
                if (!soundEnabled) {
                    g2.setColor(new Color(239, 68, 68));
                    g2.drawLine(cx - 7, cy - 7, cx + 7, cy + 7);
                }
            } else if ("PLANE".equals(iconKind)) {
                Polygon wingTop = new Polygon(
                        new int[]{cx - 7, cx + 8, cx - 2},
                        new int[]{cy - 1, cy - 6, cy + 1},
                        3
                );
                Polygon wingBottom = new Polygon(
                        new int[]{cx - 1, cx + 8, cx + 3},
                        new int[]{cy + 2, cy - 6, cy + 7},
                        3
                );
                g2.drawPolygon(wingTop);
                g2.drawPolygon(wingBottom);
                g2.drawLine(cx - 2, cy + 1, cx - 2, cy + 6);
            }

            g2.dispose();
        }
    }

    private void toggleSearchBar() {
        boolean next = !searchBarPanel.isVisible();
        searchBarPanel.setVisible(next);
        if (next) {
            searchField.requestFocusInWindow();
        } else {
            searchField.setText("");
            currentSearchKeyword = "";
            searchResultLabel.setText("");
            renderChatStream();
        }
    }

    private JPanel buildBottomInputArea() {
        JPanel outer = new JPanel(new BorderLayout(0, 4));
        outer.setBackground(BG_MAIN);
        outer.setBorder(new EmptyBorder(6, 18, 16, 18));

        charCountLabel = new JLabel("0 / " + MAX_CHAT_LENGTH + "자", SwingConstants.RIGHT);
        charCountLabel.setFont(new Font("맑은 고딕", Font.BOLD, 11));
        charCountLabel.setForeground(TEXT_SECONDARY);
        charCountLabel.setVisible(true);
        outer.add(charCountLabel, BorderLayout.NORTH);

        RoundedPanel pillBox = new RoundedPanel(18, BG_INPUT);
        pillBox.setLayout(new BorderLayout(8, 0));
        pillBox.setBorder(new EmptyBorder(6, 12, 6, 8));

        JButton emojiBtn = new JButton() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(SKY_PRIMARY);
                g2.setStroke(new BasicStroke(1.8f));
                int x = (getWidth() - 18) / 2;
                int y = (getHeight() - 18) / 2;
                g2.drawOval(x, y, 18, 18);
                g2.fillOval(x + 5, y + 6, 2, 2);
                g2.fillOval(x + 11, y + 6, 2, 2);
                g2.drawArc(x + 5, y + 8, 8, 6, 190, 160);
                g2.dispose();
            }
        };
        emojiBtn.setPreferredSize(new Dimension(28, 28));
        emojiBtn.setBorderPainted(false);
        emojiBtn.setContentAreaFilled(false);
        emojiBtn.setFocusPainted(false);
        emojiBtn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        emojiBtn.setToolTipText("이모티콘 전송 및 상점");
        emojiBtn.addActionListener(e -> {
            setActiveRailMenu("SHOP");
            openEmoticonShop();
            setActiveRailMenu("CHAT");
        });

        inputArea = new JTextArea(2, 20);
        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(false);
        inputArea.setOpaque(false);
        inputArea.setFont(FONT_BODY);
        inputArea.setForeground(TEXT_PRIMARY);
        inputArea.setCaretColor(TEXT_PRIMARY);

        inputArea.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "sendChat");
        inputArea.getActionMap().put("sendChat", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                handleSendText();
            }
        });
        inputArea.getInputMap().put(KeyStroke.getKeyStroke("shift ENTER"), "insertBreak");
        inputArea.getActionMap().put("insertBreak", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                inputArea.append("\n");
            }
        });

        JScrollPane inputScroll = new JScrollPane(
                inputArea,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED
        );
        inputScroll.setBorder(null);
        inputScroll.setOpaque(false);
        inputScroll.getViewport().setOpaque(false);
        inputScroll.setPreferredSize(new Dimension(0, 48));

        inputArea.getDocument().addDocumentListener(new DocumentListener() {
            private void updateLength() {
                int len = inputArea.getText().length();
                charCountLabel.setText(len + " / " + MAX_CHAT_LENGTH + "자");
                if (len > MAX_CHAT_LENGTH) {
                    charCountLabel.setForeground(new Color(220, 38, 38));
                    sendBtn.setEnabled(false);
                } else if (len >= 7500) {
                    charCountLabel.setForeground(COIN_GOLD);
                    sendBtn.setEnabled(true);
                } else {
                    charCountLabel.setForeground(TEXT_SECONDARY);
                    sendBtn.setEnabled(true);
                }
            }
            @Override public void insertUpdate(DocumentEvent e) { updateLength(); }
            @Override public void removeUpdate(DocumentEvent e) { updateLength(); }
            @Override public void changedUpdate(DocumentEvent e) { updateLength(); }
        });

        sendBtn = new RoundedButton("전송", 18, SKY_PRIMARY, SKY_DEEP, Color.WHITE);
        sendBtn.setPreferredSize(new Dimension(64, 34));
        sendBtn.addActionListener(e -> handleSendText());

        JPanel leftWrap = new JPanel(new BorderLayout());
        leftWrap.setOpaque(false);
        leftWrap.add(emojiBtn, BorderLayout.NORTH);

        pillBox.add(leftWrap, BorderLayout.WEST);
        pillBox.add(inputScroll, BorderLayout.CENTER);
        pillBox.add(sendBtn, BorderLayout.EAST);

        outer.add(pillBox, BorderLayout.CENTER);
        return outer;
    }

    private void handleSendText() {
        String text = inputArea.getText();
        if (text.trim().isEmpty()) return;
        if (text.length() > MAX_CHAT_LENGTH) {
            JOptionPane.showMessageDialog(
                    this,
                    "메시지는 최대 " + MAX_CHAT_LENGTH + "자까지만 보낼 수 있습니다. (현재 " + text.length() + "자)",
                    "글자 수 제한 초과",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        String msgId = "m_" + (System.currentTimeMillis() % 100000);
        int roomCount = getEffectiveRoomMemberCount(currentRoomId);
        int initialUnread = Math.max(1, roomCount - 1);
        addMessageToRoom(currentRoomId, msgId, myNickname, text, initialUnread, true);
        inputArea.setText("");

        sendCommand("/CHAT " + currentRoomId + " " + myUserId + " " + text);
    }

    private void updateCoinDisplays(int newCoins) {
        this.myCoins = newCoins;
        if (emoticonDialog != null) emoticonDialog.refreshState(newCoins);
        if (topCoinBadgeLabel != null) topCoinBadgeLabel.setText(myCoins + " C");
        if (sidebarCoinLabel != null) sidebarCoinLabel.setText("보유 코인: " + myCoins + " C");
    }

    private EmoticonShopDialog emoticonDialog;

    private void openEmoticonShop() {
        if (!isConnected) { JOptionPane.showMessageDialog(this, "서버에 연결해야 이모티콘을 구매할 수 있습니다."); return; }
        sendCommand("/EMOTICON_MY");
        sendCommand("/COIN_BALANCE");
        EmoticonShopDialog dialog = new EmoticonShopDialog(
                this,
                ownedEmoticons,
                myCoins,
                code -> sendCommand("/EMOTICON_SEND " + currentRoomId + " " + code),
                buyCode -> {
                    if (!isConnected) { if (emoticonDialog != null) emoticonDialog.showStatus("서버 연결이 끊겨 구매할 수 없습니다."); return; }
                    sendCommand("/EMOTICON_BUY " + buyCode);
                }
        );
        emoticonDialog = dialog;
        try {
            dialog.setVisible(true);
        } finally {
            emoticonDialog = null;
        }
    }

    private void addMessageToRoom(String roomId, String id, String sender, String content, int unread, boolean isMine) {
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("a h:mm"));
        ChatItem item = new ChatItem(id, sender, content, now, unread, isMine, false);
        roomMessages.computeIfAbsent(roomId, k -> new ArrayList<>()).add(item);

        if (!isMine && soundEnabled) {
            Toolkit.getDefaultToolkit().beep();
        }

        if (roomId.equals(currentRoomId)) {
            renderChatStream();
        } else if (!isMine) {
            roomUnreadBadges.put(roomId, roomUnreadBadges.getOrDefault(roomId, 0) + 1);
        }
        refreshRoomListUI();
    }

    private void appendSystemNotice(String badge, String text) {
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("a h:mm"));
        ChatItem item = new ChatItem(UUID.randomUUID().toString(), badge, text, now, 0, false, true);
        roomMessages.computeIfAbsent(currentRoomId, k -> new ArrayList<>()).add(item);
        renderChatStream();
    }

    private void renderChatStream() {
        if (chatStreamPanel == null) return;
        chatStreamPanel.removeAll();
        List<ChatItem> items = roomMessages.getOrDefault(currentRoomId, Collections.emptyList());
        int matchCount = 0;

        for (ChatItem item : items) {
            if (item.isSystem) {
                chatStreamPanel.add(createSystemCard(item.sender, item.content));
            } else {
                boolean isMatch = !currentSearchKeyword.isEmpty()
                        && !item.deleted
                        && item.content.toLowerCase().contains(currentSearchKeyword);
                if (isMatch) matchCount++;

                JPanel bubbleRow = createChatBubble(
                        item.id,
                        item.sender,
                        item.content,
                        item.time,
                        item.unread,
                        item.isMine,
                        item.deleted,
                        () -> {
                            item.deleted = true;
                            sendCommand("/DELETE_MESSAGE " + currentRoomId + " " + item.id);
                            renderChatStream();
                        }
                );
                if (isMatch) {
                    bubbleRow.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(COIN_GOLD, 2),
                            bubbleRow.getBorder()
                    ));
                }
                chatStreamPanel.add(bubbleRow);
            }
        }

        if (searchResultLabel != null) {
            searchResultLabel.setText(currentSearchKeyword.isEmpty() ? "" : matchCount + "건 일치");
        }

        chatStreamPanel.revalidate();
        chatStreamPanel.repaint();

        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = chatScrollPane.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    // ==================== 3. 우측 미니게임 & 참여자 패널 ====================
    private JPanel buildRightPanel() {
        JPanel right = new JPanel();
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        right.setPreferredSize(new Dimension(250, 0));
        right.setBackground(BG_SIDEBAR);
        right.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 1, 0, 0, BORDER_LIGHT),
                new EmptyBorder(18, 16, 18, 16)
        ));

        JLabel gameHeader = new JLabel("미니게임 & 코인");
        gameHeader.setFont(FONT_TITLE);
        gameHeader.setForeground(TEXT_PRIMARY);
        gameHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        right.add(gameHeader);
        right.add(Box.createVerticalStrut(12));

        rpsRecordLabel = new JLabel("라운드 승리 10 C · 최고 " + bestRpsStreak + "연승");
        chamRecordLabel = new JLabel("라운드 승리 5 C · 최고 " + bestChamStreak + "연승");
        basketRecordLabel = new JLabel("골인 5 C · 최고 " + bestBasketballScore + "점");

        right.add(createGameCard("[RPS] 가위바위보", rpsRecordLabel, "RPS"));
        right.add(Box.createVerticalStrut(10));
        right.add(createGameCard("[방향] 참참참", chamRecordLabel, "CHAM"));
        right.add(Box.createVerticalStrut(10));
        right.add(createGameCard("[슛] 자유투 농구", basketRecordLabel, "BASKETBALL"));
        right.add(Box.createVerticalStrut(20));

        int logCount = Math.max(1, loggedInMembers.size());
        memberHeaderLabel = new JLabel("접속자 (" + logCount + ")");
        memberHeaderLabel.setFont(FONT_SUBTITLE);
        memberHeaderLabel.setForeground(TEXT_SECONDARY);
        memberHeaderLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        right.add(memberHeaderLabel);
        right.add(Box.createVerticalStrut(10));

        memberListPanel = new JPanel();
        memberListPanel.setLayout(new BoxLayout(memberListPanel, BoxLayout.Y_AXIS));
        memberListPanel.setOpaque(false);
        memberListPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        right.add(memberListPanel);

        return right;
    }

    private void refreshMemberListUI() {
        if (memberListPanel == null) return;
        memberListPanel.removeAll();

        Set<String> members = new LinkedHashSet<>();
        members.add(myNickname);
        for (String logged : loggedInMembers) {
            String resolved = resolveNickname(logged);
            if (resolved != null && !resolved.isBlank()) {
                members.add(resolved);
            }
        }

        memberHeaderLabel.setText("접속자 (" + members.size() + ")");
        for (String nick : members) {
            boolean isMe = nick.equals(myNickname);
            memberListPanel.add(createMemberRow(isMe ? nick + " (나)" : nick, true));
            memberListPanel.add(Box.createVerticalStrut(8));
        }
        memberListPanel.revalidate();
        memberListPanel.repaint();
    }

    private JPanel createGameCard(String title, JLabel recordDescLabel, String gameCode) {
        RoundedPanel card = new RoundedPanel(16, BG_CARD, BORDER_LIGHT);
        card.setLayout(new BorderLayout(0, 6));
        card.setBorder(new EmptyBorder(12, 14, 12, 14));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel t = new JLabel(title);
        t.setFont(FONT_SUBTITLE);
        t.setForeground(TEXT_PRIMARY);

        recordDescLabel.setFont(FONT_SMALL);
        recordDescLabel.setForeground(TEXT_SECONDARY);

        RoundedButton playBtn = new RoundedButton("플레이", 12, BG_HOVER, SKY_PRIMARY, IS_DARK ? Color.WHITE : SKY_PRIMARY);
        playBtn.setPreferredSize(new Dimension(0, 26));
        playBtn.addActionListener(e -> chooseOpponent(gameCode));

        JPanel top = new JPanel(new GridLayout(2, 1));
        top.setOpaque(false);
        top.add(t);
        top.add(recordDescLabel);

        card.add(top, BorderLayout.CENTER);
        card.add(playBtn, BorderLayout.SOUTH);
        return card;
    }

    private void refreshGameRecords() {
        if (rpsRecordLabel != null) rpsRecordLabel.setText("라운드 승리 10 C · 최고 " + bestRpsStreak + "연승");
        if (chamRecordLabel != null) chamRecordLabel.setText("라운드 승리 5 C · 최고 " + bestChamStreak + "연승");
        if (basketRecordLabel != null) basketRecordLabel.setText("골인 5 C · 최고 " + bestBasketballScore + "점");
    }

    private void chooseOpponent(String game) {
        if (!isConnected) { JOptionPane.showMessageDialog(this, "서버에 연결한 뒤 게임을 시작해 주세요."); return; }
        if (gameStage != null && gameStage.isDisplayable()) {
            gameStage.setVisible(true); gameStage.toFront(); gameStage.requestFocus();
            return;
        }
        if (inviteDialog != null && inviteDialog.isDisplayable()) {
            inviteDialog.setVisible(true); inviteDialog.toFront(); inviteDialog.requestFocus();
            return;
        }
        if (gameRequestPending) {
            JOptionPane.showMessageDialog(this, "게임 서버의 시작 응답을 기다리고 있습니다. 최대 8초 후 자동으로 대기가 해제됩니다.");
            return;
        }
        if (!GameRulesDialog.showRules(this, game)) return;
        java.util.List<String> ids = new ArrayList<>();
        java.util.List<String> labels = new ArrayList<>();
        ids.add("BOT"); labels.add("모찌 캐릭터와 플레이");
        idToNick.entrySet().stream().filter(entry -> !entry.getKey().equals(myUserId))
                .sorted(Map.Entry.comparingByValue()).forEach(entry -> {
                    ids.add(entry.getKey()); labels.add(entry.getValue() + " · 접속 중 · " + entry.getKey());
                });
        Object choice = JOptionPane.showInputDialog(this,
                "5라운드 대결 · 접속자를 선택하면 초대가 전송됩니다.\n보상은 경기 완료 후 적립됩니다.",
                GameStageDialog.title(game), JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
        if (choice != null) {
            beginGameRequest();
            sendCommand("/ARENA_OPEN " + game + " " + ids.get(labels.indexOf(choice.toString())));
        }
    }

    private void receiveArena(String command, String[] f) {
        if (command.equals("ARENA_START")) {
            clearGameRequest();
            closeInvite();
            if (gameStage != null && gameStage.isDisplayable()) {
                gameStage.disconnected("새 경기를 시작합니다"); gameStage.dispose();
            }
            try {
                gameStage = new GameStageDialog(this, f[0], f[1], myUserId, myNickname, f[2], f[3], this::sendCommand,
                        () -> chooseOpponent(f[1]));
                gameStage.setVisible(true);
            } catch (RuntimeException error) {
                sendCommand("/ARENA_LEAVE " + f[0]);
                if (gameStage != null) { gameStage.disconnected("게임 창을 열지 못했습니다"); gameStage.dispose(); gameStage = null; }
                error.printStackTrace();
                JOptionPane.showMessageDialog(this, "게임 창을 열지 못했습니다: " + error.getClass().getSimpleName()
                        + "\n" + error.getMessage(), "게임 시작 오류", JOptionPane.ERROR_MESSAGE);
            }
        } else if (command.equals("ARENA_PENDING") || command.equals("ARENA_INVITE")) {
            clearGameRequest();
            boolean incoming = command.equals("ARENA_INVITE");
            // 다른 경기 결과 창이 열려 있어도 새 초대에 응답할 수 있다.
            closeInvite(); pendingMatch = f[0];
            JDialog dialog = new JDialog(this, "게임 대전 초대", false); inviteDialog = dialog;
            dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
            JPanel panel = new JPanel(new BorderLayout(12,12)); panel.setBorder(new EmptyBorder(22,22,22,22));
            String name = incoming ? f[3] : f[2];
            panel.add(new JLabel(name + (incoming ? "님이 " + GameStageDialog.title(f[1]) + " 대전을 신청했어요." : "님의 응답을 기다리는 중입니다. (30초)")), BorderLayout.CENTER);
            JPanel buttons = new JPanel();
            if (incoming) {
                JButton accept = new JButton("수락하고 대결");
                accept.addActionListener(e -> { accept.setEnabled(false); sendCommand("/ARENA_ACCEPT " + f[0]); });
                buttons.add(accept);
            }
            JButton cancel = new JButton(incoming ? "거절" : "초대 취소");
            Runnable leave = () -> { sendCommand("/ARENA_LEAVE " + f[0]); closeInvite(); };
            cancel.addActionListener(e -> leave.run()); buttons.add(cancel);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override public void windowClosing(java.awt.event.WindowEvent e) { leave.run(); }
            });
            panel.add(buttons, BorderLayout.SOUTH); dialog.add(panel); dialog.pack(); dialog.setLocationRelativeTo(this); dialog.setVisible(true);
        } else {
            if (command.equals("ARENA_CLOSED") && f[0].equals(pendingMatch)) {
                closeInvite(); appendSystemNotice("게임 안내", f[1].equals("TIMEOUT") ? "초대 시간이 만료되었습니다." : "초대가 취소되었거나 거절되었습니다.");
            }
            if (gameStage != null) gameStage.receive(command, f);
        }
    }
    private void closeInvite() {
        if (inviteDialog != null) { inviteDialog.dispose(); inviteDialog = null; }
        pendingMatch = null;
    }

    private JPanel createMemberRow(String name, boolean online) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);

        row.add(new AvatarBadge(name, online ? SKY_PRIMARY : OFFLINE_GRAY, online));
        JLabel nameLbl = new JLabel(name);
        nameLbl.setFont(FONT_BODY);
        nameLbl.setForeground(online ? TEXT_PRIMARY : TEXT_SECONDARY);
        row.add(nameLbl);
        return row;
    }

    private void showRecordDialog() {
        String msg = String.format(
                "<html><body style='width:220px; font-family:맑은 고딕;'>" +
                        "<b>[%s님의 미니게임 기록]</b><br><br>" +
                        "• 보유 코인: <b>%d C</b><br>" +
                        "• 가위바위보 최고 기록: <b>%d연승</b><br>" +
                        "• 참참참 최고 기록: <b>%d연승</b><br>" +
                        "• 자유투 농구 최고 기록: <b>%d점</b>" +
                        "</body></html>",
                myNickname, myCoins, bestRpsStreak, bestChamStreak, bestBasketballScore
        );
        JOptionPane.showMessageDialog(this, msg, "미니게임 전적 & 코인", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showProfileDialog() {
        String msg = String.format(
                "<html><body style='width:220px; font-family:맑은 고딕;'>" +
                        "<b>[내 프로필 정보]</b><br><br>" +
                        "• 닉네임: <b>%s</b><br>" +
                        "• 접속 상태: <font color='#22C55E'>● 온라인</font><br>" +
                        "• 화면 테마: <b>%s</b><br>" +
                        "• 서버 주소: %s:%d<br>" +
                        "• 보유 코인: <b>%d C</b>" +
                        "</body></html>",
                myNickname, IS_DARK ? "다크 모드" : "라이트 모드", serverHost, serverPort, myCoins
        );
        JOptionPane.showMessageDialog(this, msg, "내 프로필", JOptionPane.INFORMATION_MESSAGE);
    }
}