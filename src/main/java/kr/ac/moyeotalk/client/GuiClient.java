package kr.ac.moyeotalk.client;

import java.awt.*;
import java.awt.event.*;
import java.util.Map;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import kr.ac.moyeotalk.common.Message;
import static kr.ac.moyeotalk.client.GuiTheme.*;

/** 로그인·방·대화·게임·상점을 표시하는 데스크톱 클라이언트. 모든 화면 상태는 EDT가 소유한다. */
public final class GuiClient extends JPanel implements AutoCloseable {
    final GuiState state = new GuiState();
    private GuiConnection connection;
    // 재접속 후 이전 연결의 지연된 종료 알림이 새 화면을 지우지 않도록 세대를 구분한다.
    private int generation;
    private boolean loggedIn, listing, refreshingList, basketball, basketPending;
    private String page = "chat";
    private String pendingBody, pendingRoom;
    private final CardLayout rootLayout = new CardLayout(), pageLayout = new CardLayout();
    private final JPanel root = panel(rootLayout, PAPER), pages = panel(pageLayout, WHITE);
    private final JTextField host, port, loginId = field("", "사용자 ID"), nick = field("", "닉네임");
    private final JTextField search = field("", "채팅방 검색"), composer = field("", "메시지 입력");
    private final JLabel loginError = label(" ", 13, GuiTheme.ERROR), status = label("서버에 연결해 대화를 시작하세요", 12, MUTED);
    private final JLabel profile = label("", 17, WHITE), balance = label("0 코인", 21, WHITE);
    private final JLabel roomTitle = label("대화를 시작해 볼까요?", 24, INK), roomMeta = label("", 13, MUTED);
    private final JLabel notice = label("", 13, GREEN), online = label("", 12, MUTED);
    private final JLabel gameResult = label("선택하면 게임이 시작됩니다", 17, INK), records = label("", 13, MUTED);
    private final JLabel basketResult = label("시작을 누르고 초록 구간에서 슛하세요", 14, MUTED);
    private final Map<String, JButton> navigation = new java.util.LinkedHashMap<>();
    private final DefaultListModel<GuiState.Room> roomModel = new DefaultListModel<>();
    private final JList<GuiState.Room> roomList = new JList<>(roomModel);
    private final JPanel messages = column(WHITE), shopItems = column(WHITE), people = column(WHITE);
    private final JScrollPane messageScroll = scroll(messages);
    private final JPanel chatCenter = panel(new BorderLayout(), WHITE), chatActions = panel(new FlowLayout(FlowLayout.RIGHT, 6, 0), WHITE);
    private final JButton loginButton, sendButton, joinButton, leaveButton, noticeButton, deleteRoomButton;
    private final JButton basketStart, basketShoot, basketQuit;
    private final JProgressBar gauge = new JProgressBar(0, 100);
    private final Timer roomTimer, basketTimer;

    public GuiClient(String initialHost, int initialPort) {
        super(new BorderLayout());
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("GUI는 화면 스레드에서 생성해야 합니다");
        setBackground(PAPER); setPreferredSize(new Dimension(1180, 780));
        host = field(initialHost, "서버 주소"); port = field(String.valueOf(initialPort), "서버 포트");
        loginButton = button("모여톡 시작하기", true, this::loginFromFields);
        sendButton = button("보내기", true, this::sendChat);
        joinButton = button("이 방에 참여하기", true, () -> {
            GuiState.Room room = state.current(); if (room != null) command("/JOIN_ROOM " + room.id);
        });
        leaveButton = button("나가기", false, () -> roomCommand("/LEAVE_ROOM"));
        noticeButton = button("공지", false, this::editNotice);
        deleteRoomButton = button("방 삭제", false, () -> {
            GuiState.Room room = state.current();
            if (room != null && confirm("이 방을 삭제할까요? 참여 중인 모든 사용자가 퇴장합니다.")) command("/DELETE_ROOM " + room.id);
        });
        basketStart = button("게임 시작", true, () -> command("/GAME_BASKET_START"));
        basketShoot = button("슛!", true, () -> command("/GAME_BASKET_SHOOT"));
        basketQuit = button("중단", false, () -> command("/GAME_BASKET_QUIT"));
        roomTimer = new Timer(5000, event -> requestRooms());
        // 서버의 현재 게이지를 표시한다. 클라이언트의 임의 애니메이션으로 판정을 예측하지 않는다.
        basketTimer = new Timer(120, event -> {
            if (basketball && !basketPending && page.equals("games")) basketPending = command("/GAME_BASKET_STATUS");
        });
        root.add(buildLogin(), "login"); root.add(buildWorkspace(), "workspace"); add(root);
        rootLayout.show(root, "login");
        composer.addActionListener(event -> sendChat());
        nick.addActionListener(event -> loginFromFields());
        loginId.addActionListener(event -> nick.requestFocusInWindow());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updateRoomList(); }
            public void removeUpdate(DocumentEvent e) { updateRoomList(); }
            public void changedUpdate(DocumentEvent e) { updateRoomList(); }
        });
        updateBasketControls();
    }

    private JPanel buildLogin() {
        JPanel screen = panel(new GridLayout(1, 2), PAPER);
        JPanel intro = column(GREEN); pad(intro, 64, 52, 48, 52);
        JLabel logo = label("모여톡", 36, WHITE); logo.setFont(font(36, true)); intro.add(logo);
        intro.add(Box.createVerticalGlue());
        intro.add(label("대화가 모이는 곳.", 35, WHITE)); intro.add(Box.createVerticalStrut(12));
        intro.add(label("이야기하고, 잠깐 놀고, 다시 만나요.", 17, MINT));
        intro.add(Box.createVerticalStrut(36));
        JPanel sample = column(GREEN); sample.setAlignmentX(LEFT_ALIGNMENT);
        sample.add(loginBubble("오늘은 무슨 이야기를 나눌까요?", false));
        sample.add(Box.createVerticalStrut(14)); sample.add(loginBubble("우리, 여기서 만나요.", true)); intro.add(sample);
        intro.add(Box.createVerticalGlue()); intro.add(label("함께하는 채팅과 세 가지 미니게임", 13, MINT));
        JPanel outer = panel(new GridBagLayout(), PAPER), form = column(PAPER); form.setPreferredSize(new Dimension(340, 550));
        JLabel welcome = label("반가워요", 32, INK); welcome.setFont(font(32, true)); form.add(welcome);
        form.add(Box.createVerticalStrut(12)); form.add(label("대화에 사용할 이름을 알려주세요.", 15, MUTED));
        form.add(Box.createVerticalStrut(32)); addField(form, "사용자 ID", loginId); addField(form, "닉네임", nick);
        JPanel address = panel(new GridLayout(1, 2, 12, 0), PAPER);
        JPanel h = column(PAPER), p = column(PAPER); addField(h, "서버 주소", host); addField(p, "포트", port); address.add(h); address.add(p);
        address.setMaximumSize(new Dimension(600, 90)); address.setAlignmentX(LEFT_ALIGNMENT); form.add(address);
        form.add(Box.createVerticalStrut(12)); loginButton.setAlignmentX(LEFT_ALIGNMENT);
        loginButton.setMaximumSize(new Dimension(600, 46)); form.add(loginButton); form.add(Box.createVerticalStrut(16));
        loginError.setAlignmentX(LEFT_ALIGNMENT); form.add(loginError); form.add(Box.createVerticalStrut(14));
        form.add(label("비밀번호 없이 접속 이름을 등록합니다.", 12, MUTED));
        outer.add(form); screen.add(intro); screen.add(outer); return screen;
    }

    private JPanel loginBubble(String text, boolean mine) {
        JPanel row = panel(new FlowLayout(mine ? FlowLayout.RIGHT : FlowLayout.LEFT), GREEN);
        JLabel bubble = label(text, 17, mine ? GREEN : WHITE); bubble.setOpaque(true);
        bubble.setBackground(mine ? MINT : new Color(0x38695B)); pad(bubble, 18, 20, 18, 20); row.add(bubble);
        row.setMaximumSize(new Dimension(600, 70)); return row;
    }

    private static void addField(JPanel parent, String title, JTextField field) {
        JLabel label = label(title, 13, MUTED); label.setLabelFor(field); label.setAlignmentX(LEFT_ALIGNMENT);
        field.setAlignmentX(LEFT_ALIGNMENT); field.setMaximumSize(new Dimension(600, 44));
        parent.add(label); parent.add(Box.createVerticalStrut(7)); parent.add(field); parent.add(Box.createVerticalStrut(18));
    }

    private JPanel buildWorkspace() {
        JPanel workspace = panel(new BorderLayout(), PAPER);
        JPanel rail = column(GREEN); rail.setPreferredSize(new Dimension(188, 0)); pad(rail, 34, 24, 24, 24);
        JLabel logo = label("모여톡", 29, WHITE); logo.setFont(font(29, true)); rail.add(logo);
        rail.add(Box.createVerticalStrut(7)); rail.add(label("우리의 작은 모임", 12, MINT)); rail.add(Box.createVerticalStrut(48));
        rail.add(profile); rail.add(Box.createVerticalStrut(8)); rail.add(label("지금 연결되어 있어요", 12, MINT));
        rail.add(Box.createVerticalStrut(35));
        for (String[] nav : new String[][]{{"대화", "chat"}, {"미니게임", "games"}, {"이모티콘", "shop"}, {"접속한 사람", "people"}}) {
            JButton b = button(nav[0], false, () -> showPage(nav[1])); b.setAlignmentX(LEFT_ALIGNMENT);
            b.putClientProperty("navigation", true); b.setHorizontalAlignment(SwingConstants.LEFT);
            navigation.put(nav[1], b);
            b.setMaximumSize(new Dimension(160, 44)); rail.add(b); rail.add(Box.createVerticalStrut(12));
        }
        rail.add(Box.createVerticalGlue()); rail.add(label("내가 모은 보상", 12, MINT)); rail.add(Box.createVerticalStrut(7)); rail.add(balance);
        rail.add(Box.createVerticalStrut(24)); rail.add(button("로그아웃", false, () -> command("/LOGOUT")));
        workspace.add(rail, BorderLayout.WEST);
        JPanel main = panel(new BorderLayout(), PAPER);
        pages.add(buildChat(), "chat"); pages.add(buildGames(), "games"); pages.add(buildShop(), "shop"); pages.add(buildPeople(), "people");
        main.add(pages); pad(status, 8, 20, 8, 20); main.add(status, BorderLayout.SOUTH); workspace.add(main);
        return workspace;
    }

    private JPanel buildChat() {
        JPanel chat = panel(new BorderLayout(), WHITE), list = panel(new BorderLayout(), PAPER);
        list.setPreferredSize(new Dimension(290, 0)); list.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, LINE));
        JPanel head = column(PAPER); pad(head, 30, 22, 18, 22);
        JLabel title = label("대화", 27, INK); title.setFont(font(27, true)); head.add(title); head.add(Box.createVerticalStrut(6));
        head.add(label("함께하고 싶은 방을 찾아보세요", 12, MUTED)); head.add(Box.createVerticalStrut(24));
        search.setAlignmentX(LEFT_ALIGNMENT); search.setMaximumSize(new Dimension(500, 42)); head.add(search); head.add(Box.createVerticalStrut(12));
        JPanel actions = panel(new FlowLayout(FlowLayout.LEFT, 0, 0), PAPER);
        actions.setAlignmentX(LEFT_ALIGNMENT);
        actions.add(button("+ 새 대화", true, this::createRoomDialog)); actions.add(Box.createHorizontalStrut(8)); actions.add(button("새로고침", false, this::requestRooms)); head.add(actions);
        list.add(head, BorderLayout.NORTH);
        roomList.setBackground(PAPER); roomList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomList.setFixedCellHeight(91); roomList.setCellRenderer(new RoomRenderer()); roomList.getAccessibleContext().setAccessibleName("채팅방 목록");
        roomList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !refreshingList) {
                GuiState.Room selected = roomList.getSelectedValue(); if (selected != null) selectRoom(selected.id);
            }
        });
        list.add(scroll(roomList)); pad(online, 16, 22, 16, 22); list.add(online, BorderLayout.SOUTH); chat.add(list, BorderLayout.WEST);
        JPanel conversation = panel(new BorderLayout(), WHITE);
        JPanel heading = panel(new BorderLayout(8, 8), WHITE); pad(heading, 28, 28, 20, 28);
        JPanel titles = column(WHITE); roomTitle.setFont(font(24, true)); titles.add(roomTitle); titles.add(Box.createVerticalStrut(7)); titles.add(roomMeta);
        heading.add(titles); chatActions.add(noticeButton); chatActions.add(leaveButton); chatActions.add(deleteRoomButton); heading.add(chatActions, BorderLayout.SOUTH);
        JPanel top = panel(new BorderLayout(), WHITE); top.add(heading, BorderLayout.NORTH);
        notice.setOpaque(true); notice.setBackground(MINT); pad(notice, 12, 28, 12, 28); top.add(notice, BorderLayout.SOUTH);
        conversation.add(top, BorderLayout.NORTH); chatCenter.add(messageScroll); conversation.add(chatCenter);
        JPanel compose = panel(new BorderLayout(10, 10), WHITE); pad(compose, 18, 24, 20, 24);
        compose.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LINE), BorderFactory.createEmptyBorder(18, 24, 20, 24)));
        JButton emoticons = button("표정", false, () -> showPage("shop")); emoticons.setToolTipText("보유 이모티콘을 선택해 보내기");
        compose.add(emoticons, BorderLayout.WEST); compose.add(composer); compose.add(sendButton, BorderLayout.EAST);
        conversation.add(compose, BorderLayout.SOUTH); chat.add(conversation); renderConversation(false); return chat;
    }

    /** 방 목록은 반복 카드 대신 이름·최근 메시지·인원과 얇은 구분선을 사용한다. */
    private final class RoomRenderer implements ListCellRenderer<GuiState.Room> {
        public Component getListCellRendererComponent(JList<? extends GuiState.Room> list, GuiState.Room room, int index, boolean selected, boolean focus) {
            JPanel row = new JPanel() {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(selected ? MINT : PAPER); g.fillRect(0, 0, getWidth(), getHeight());
                    g.setColor(LINE); g.drawLine(22, getHeight() - 1, getWidth() - 18, getHeight() - 1);
                    if (selected) { g.setColor(GREEN); g.fillRect(0, 0, 3, getHeight()); }
                    g.setColor(selected ? GREEN : LINE); g.fillRoundRect(20, 25, 38, 38, 14, 14);
                    g.setFont(font(19, true)); g.setColor(selected ? WHITE : GREEN);
                    g.drawString(room.name.substring(0, room.name.offsetByCodePoints(0, 1)), 30, 51);
                    g.setFont(font(15, true)); g.setColor(INK); g.drawString(shorten(room.name, 12), 72, 35);
                    String preview = room.joined ? "새로운 이야기를 시작해 보세요" : "참여해서 대화를 나눠보세요";
                    for (GuiState.Chat message : room.messages.values()) preview = message.body;
                    g.setFont(font(12, false)); g.setColor(MUTED); g.drawString(shorten(preview, 16), 72, 57);
                    g.setFont(font(10, false)); g.drawString(room.members + "명" + (room.unread > 0 ? "  새 메시지 " + room.unread : ""), 72, 75);
                    if (focus) { g.setColor(GOLD); g.drawRect(3, 3, getWidth() - 7, getHeight() - 7); }
                    g.dispose();
                }
            };
            row.getAccessibleContext().setAccessibleName(room.name + ", " + room.members + "명");
            return row;
        }
    }

    private JPanel pageHeader(String title, String subtitle) {
        JPanel header = column(WHITE); pad(header, 36, 36, 26, 36);
        JLabel name = label(title, 30, INK); name.setFont(font(30, true)); header.add(name); header.add(Box.createVerticalStrut(10)); header.add(label(subtitle, 14, MUTED)); return header;
    }
    private JPanel buildGames() {
        JPanel games = panel(new BorderLayout(), WHITE); games.add(pageHeader("잠깐, 같이 놀아요", "게임으로 코인을 모으고 나만의 표정을 골라보세요."), BorderLayout.NORTH);
        JPanel content = column(WHITE); pad(content, 0, 36, 30, 36);
        content.add(gameSection("가위바위보", "이기면 10코인. 연승 기록에 도전하세요.", new String[]{"바위", "보", "가위"}, new String[]{"/GAME_RPS ROCK", "/GAME_RPS PAPER", "/GAME_RPS SCISSORS"}));
        content.add(gameSection("참참참", "왼쪽 또는 오른쪽! 피하면 5코인.", new String[]{"왼쪽", "오른쪽"}, new String[]{"/GAME_CHAM LEFT", "/GAME_CHAM RIGHT"}));
        JPanel basket = column(WHITE); pad(basket, 22, 0, 22, 0); basket.setAlignmentX(LEFT_ALIGNMENT);
        basket.add(label("농구", 23, INK)); basket.add(Box.createVerticalStrut(9)); basket.add(label("다섯 번의 기회. 게이지 65–80에서 슛하면 골인!", 14, MUTED));
        basket.add(Box.createVerticalStrut(16)); gauge.setStringPainted(true); gauge.setForeground(GREEN); gauge.setBackground(MINT); gauge.setFont(font(13, true));
        gauge.setBorder(BorderFactory.createLineBorder(LINE));
        gauge.setUI(new javax.swing.plaf.basic.BasicProgressBarUI() {
            @Override protected Color getSelectionBackground() { return GREEN; }
            @Override protected Color getSelectionForeground() { return WHITE; }
        });
        gauge.setMaximumSize(new Dimension(800, 28)); gauge.setAlignmentX(LEFT_ALIGNMENT); basket.add(gauge); basket.add(Box.createVerticalStrut(10)); basket.add(basketResult);
        JPanel controls = panel(new FlowLayout(FlowLayout.LEFT, 8, 8), WHITE); controls.setAlignmentX(LEFT_ALIGNMENT);
        controls.add(basketStart); controls.add(basketShoot); controls.add(basketQuit); basket.add(controls); content.add(basket);
        gameResult.setAlignmentX(LEFT_ALIGNMENT); content.add(gameResult); content.add(Box.createVerticalStrut(14)); content.add(records);
        games.add(scroll(content)); return games;
    }
    private JPanel gameSection(String title, String subtitle, String[] labels, String[] commands) {
        JPanel section = column(WHITE); section.setAlignmentX(LEFT_ALIGNMENT);
        section.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE), BorderFactory.createEmptyBorder(15, 0, 20, 0)));
        section.add(label(title, 23, INK)); section.add(Box.createVerticalStrut(8)); section.add(label(subtitle, 14, MUTED));
        JPanel choices = panel(new FlowLayout(FlowLayout.LEFT, 8, 12), WHITE); choices.setAlignmentX(LEFT_ALIGNMENT);
        for (int i = 0; i < labels.length; i++) { String cmd = commands[i]; choices.add(button(labels[i], false, () -> command(cmd))); }
        section.add(choices); return section;
    }
    private JPanel buildShop() {
        JPanel shop = panel(new BorderLayout(), WHITE); shop.add(pageHeader("말보다 표정", "게임에서 모은 코인으로, 대화에 내 마음을 더해보세요."), BorderLayout.NORTH);
        pad(shopItems, 0, 36, 30, 36); shop.add(scroll(shopItems)); return shop;
    }
    private JPanel buildPeople() {
        JPanel page = panel(new BorderLayout(), WHITE); page.add(pageHeader("지금 함께하는 사람", "같은 서버에 접속한 사람들입니다. 방에서 대화를 시작하세요."), BorderLayout.NORTH);
        pad(people, 0, 36, 30, 36); page.add(scroll(people)); return page;
    }

    private void loginFromFields() {
        try { login(host.getText().strip(), Integer.parseInt(port.getText().strip()), loginId.getText().strip(), nick.getText().strip()); }
        catch (IllegalArgumentException e) { loginError.setText("ID·닉네임과 서버 주소·포트를 확인하세요."); }
    }
    /** 폼과 통합 테스트가 같은 연결 경로를 사용한다. ID와 닉네임은 서버에서도 다시 검증한다. */
    void login(String server, int serverPort, String id, String nickname) {
        if (server.isBlank() || serverPort < 1 || serverPort > 65535 || !id.matches("[A-Za-z0-9_-]{1,32}")
                || nickname.isBlank() || nickname.length() > 32 || nickname.chars().anyMatch(Character::isWhitespace))
            throw new IllegalArgumentException("로그인 입력 오류");
        closeConnection(); final int session = generation;
        loginButton.setEnabled(false); loginError.setText("연결하고 있습니다…");
        connection = new GuiConnection(server, serverPort, new GuiConnection.Listener() {
            public void received(String line) { if (session == generation) receive(line); }
            public void disconnected(String reason) { if (session == generation) GuiClient.this.disconnected(reason); }
        });
        connection.send("/LOGIN " + id + " " + nickname);
    }
    private void disconnected(String reason) {
        loggedIn = false; roomTimer.stop(); basketTimer.stop(); basketball = false; listing = false; basketPending = false;
        loginButton.setEnabled(true); loginError.setText(reason); rootLayout.show(root, "login"); clearState();
    }
    private void clearState() {
        pendingBody = null; pendingRoom = null;
        state.userId = ""; state.nickname = ""; state.activeRoom = ""; state.coins = 0;
        state.rooms.clear(); state.users.clear(); state.owned.clear(); state.products.clear(); state.listedRooms.clear();
        roomModel.clear(); composer.setText(""); search.setText(""); gameResult.setText("선택하면 게임이 시작됩니다"); records.setText("");
        gauge.setValue(0); basketResult.setText("시작을 누르고 초록 구간에서 슛하세요"); updateBasketControls();
    }
    private void closeConnection() {
        generation++; roomTimer.stop(); basketTimer.stop();
        if (connection != null) { connection.close(); connection = null; }
        loggedIn = false; listing = false; basketball = false; basketPending = false;
    }
    @Override public void close() { closeConnection(); }

    /** 서버 오류는 화면에 표시하고 다음 입력은 계속 받는다. 전송 성공은 서버 처리 성공과 구분한다. */
    boolean command(String line) {
        if (connection == null || !loggedIn) { setStatus("먼저 서버에 접속해 주세요.", true); return false; }
        try { connection.send(line); return true; }
        catch (IllegalArgumentException | IllegalStateException e) { setStatus(e.getMessage(), true); return false; }
    }
    private void setStatus(String text, boolean error) { status.setText(text); status.setToolTipText(text); status.setForeground(error ? GuiTheme.ERROR : MUTED); }
    void requestRooms() {
        if (loggedIn && !listing) { state.listedRooms.clear(); listing = command("/ROOM_LIST"); }
    }
    void createRoom(String id, String name) { command("/CREATE_ROOM " + id + " " + name); }
    private void createRoomDialog() {
        String name = JOptionPane.showInputDialog(this, "어떤 이야기를 나눌까요? 방 이름을 입력하세요.", "새 대화", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.isBlank()) createRoom("room" + Long.toString(System.nanoTime(), 36), name.strip());
    }
    private void roomCommand(String command) { GuiState.Room room = state.current(); if (room != null) command(command + " " + room.id); }
    private boolean confirm(String text) { return JOptionPane.showConfirmDialog(this, text, "확인", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION; }
    private void editNotice() {
        GuiState.Room room = state.current(); if (room == null) return;
        String value = (String) JOptionPane.showInputDialog(this, "공지 내용을 입력하세요. 비우면 삭제됩니다.", "방 공지", JOptionPane.PLAIN_MESSAGE, null, null, room.notice);
        if (value != null) command("/SET_NOTICE " + room.id + (value.isBlank() ? "" : " " + value.strip()));
    }
    void selectRoom(String id) { state.activeRoom = id; updateRoomList(); renderConversation(true); markRead(); }
    void showPage(String name) {
        page = name; pageLayout.show(pages, name);
        navigation.forEach((key, button) -> {
            boolean selected = key.equals(name); button.putClientProperty("selected", selected);
            button.setForeground(selected ? GREEN : WHITE); button.repaint();
        });
        if (name.equals("chat")) { renderConversation(false); markRead(); requestRooms(); }
        if (name.equals("games")) command("/GAME_RECORD");
        if (name.equals("shop")) { command("/EMOTICON_LIST"); command("/EMOTICON_MY"); renderShop(); }
        if (name.equals("people")) command("/USER_LIST");
    }
    private void sendChat() {
        GuiState.Room room = state.current(); String body = composer.getText();
        if (room == null || !room.joined || body.isBlank() || pendingBody != null) return;
        // 서버가 전달한 내 메시지를 확인한 후에만 입력을 지운다. 거부된 긴 입력은 수정할 수 있다.
        if (command("/CHAT " + room.id + " " + state.userId + " " + body)) {
            pendingBody = body; pendingRoom = room.id; sendButton.setEnabled(false);
        }
    }

    private void receive(String line) {
        try {
            Message message = Message.parse(line); String cmd = message.command();
            if (cmd.equals("ERROR")) {
                String[] f = message.fields(2); setStatus(f[1], true);
                pendingBody = null; pendingRoom = null; renderConversation(false);
                if (!loggedIn) { loginError.setText(f[1]); loginButton.setEnabled(true); }
                if (f[0].equals("GAME_NOT_STARTED")) { basketball = false; basketPending = false; updateBasketControls(); }
                return;
            }
            if (cmd.equals("CHAT") && pendingBody != null) {
                String[] f = message.fields(4);
                if (f[0].equals(pendingRoom) && f[2].equals(state.userId) && f[3].equals(pendingBody)) {
                    if (composer.getText().equals(pendingBody)) composer.setText("");
                    pendingBody = null; pendingRoom = null;
                }
            }
            state.accept(message);
            switch (cmd) {
                case "LOGIN_OK" -> {
                    loggedIn = true; clearWorkspaceLabels(); profile.setText(state.nickname); rootLayout.show(root, "workspace"); showPage("chat");
                    command("/COIN_BALANCE"); command("/EMOTICON_LIST"); command("/EMOTICON_MY"); roomTimer.start();
                    setStatus("연결되었습니다. 대화방을 선택하거나 새로 만들어보세요.", false);
                }
                case "USER_LIST" -> { online.setText("지금 " + state.users.size() + "명이 함께해요"); renderPeople(); }
                case "ROOM_LIST_END" -> { listing = false; updateRoomList(); renderConversation(false); }
                case "ROOM_CREATED", "JOIN_OK" -> {
                    showPage("chat"); updateRoomList(); renderConversation(true); requestRooms();
                    setStatus("방에 참여했습니다. 입장 후 받은 메시지부터 표시합니다.", false);
                }
                case "ROOM_JOINED", "ROOM_LEFT", "LEAVE_OK", "ROOM_DELETED" -> { requestRooms(); updateRoomList(); renderConversation(false); }
                case "CHAT", "EMOTICON" -> { renderConversation(true); markRead(); updateRoomList(); }
                case "MESSAGE_READ", "MESSAGE_DELETED", "NOTICE", "NOTICE_CLEARED" -> { renderConversation(false); updateRoomList(); }
                case "COIN_BALANCE", "COIN_UPDATE" -> balance.setText(state.coins + " 코인");
                case "EMOTICON_LIST", "EMOTICON_MY" -> renderShop();
                case "EMOTICON_BUY_OK" -> setStatus("구매했습니다. 참여한 방에 표정을 보내보세요.", false);
                case "GAME_RESULT" -> {
                    String[] f = message.fields(4);
                    gameResult.setText(gameName(f[0]) + "  ·  나: " + choice(f[1]) + " / 상대: " + choice(f[2]) + "  ·  " + choice(f[3]));
                }
                case "GAME_STREAK" -> { String[] f = message.fields(2); setStatus(gameName(f[0]) + " 현재 " + f[1] + "연승", false); }
                case "GAME_RECORD" -> {
                    String[] f = message.arguments().split(" +"); records.setText("최고 기록    가위바위보 " + f[1] + "연승    농구 " + f[3] + "골    참참참 " + f[5] + "연승");
                }
                case "GAME_NEW_RECORD" -> { command("/GAME_RECORD"); }
                case "GAME_BASKET_READY" -> { basketball = true; basketPending = false; basketTimer.start(); updateBasketControls(); }
                case "GAME_BASKET_STATUS" -> {
                    String[] f = message.fields(3); basketPending = false; gauge.setValue(Integer.parseInt(f[0])); gauge.setString(f[0] + " / 100   ·   성공 구간 65–80");
                }
                case "GAME_BASKET_RESULT" -> {
                    String[] f = message.fields(4); basketResult.setText(choice(f[0]) + "  ·  슛 게이지 " + f[1] + "  ·  " + f[2] + "골 / 남은 기회 " + f[3]);
                }
                case "GAME_BASKET_END", "GAME_BASKET_QUIT" -> { basketball = false; basketTimer.stop(); updateBasketControls(); if (cmd.endsWith("QUIT")) basketResult.setText("게임을 중단했습니다."); }
                default -> { }
            }
        } catch (RuntimeException e) {
            setStatus("서버 응답을 표시하지 못했습니다. 다시 접속해 주세요.", true);
            System.err.println("GUI 응답 처리 실패: " + e);
        }
    }
    private void clearWorkspaceLabels() { balance.setText("0 코인"); updateBasketControls(); }
    private static String gameName(String name) { return switch (name) { case "RPS" -> "가위바위보"; case "CHAMCHAMCHAM" -> "참참참"; default -> "농구"; }; }
    private static String choice(String word) {
        return switch (word) { case "ROCK" -> "바위"; case "PAPER" -> "보"; case "SCISSORS" -> "가위"; case "LEFT" -> "왼쪽"; case "RIGHT" -> "오른쪽";
            case "WIN" -> "이겼어요!"; case "LOSE" -> "다음 기회에!"; case "DRAW" -> "무승부"; case "HIT" -> "골인!"; case "MISS" -> "아쉬워요!"; default -> word; };
    }
    private void updateBasketControls() { basketStart.setEnabled(!basketball); basketShoot.setEnabled(basketball); basketQuit.setEnabled(basketball); }
    private void updateRoomList() {
        refreshingList = true; roomModel.clear();
        String query = search.getText().strip().toLowerCase(java.util.Locale.ROOT);
        for (GuiState.Room room : state.rooms.values()) if (room.name.toLowerCase(java.util.Locale.ROOT).contains(query)) roomModel.addElement(room);
        if (state.current() != null) roomList.setSelectedValue(state.current(), false);
        refreshingList = false;
    }
    private void markRead() {
        GuiState.Room room = state.current();
        Window window = SwingUtilities.getWindowAncestor(this);
        if (!page.equals("chat") || room == null || !room.joined || (window != null && !window.isFocused())) return;
        room.unread = 0;
        for (GuiState.Chat chat : room.messages.values()) if (!chat.sender.equals(state.userId) && !chat.readRequested)
            chat.readRequested = command("/READ_MESSAGE " + room.id + " " + chat.id);
    }
    void windowFocused() { markRead(); updateRoomList(); }

    private void renderConversation(boolean bottom) {
        GuiState.Room room = state.current(); boolean joined = room != null && room.joined;
        roomTitle.setText(room == null ? "대화를 시작해 볼까요?" : room.name);
        roomMeta.setText(room == null ? "왼쪽에서 방을 선택하거나 새 대화를 만드세요" : room.members + "명 참여  ·  " + (joined ? "함께 이야기하는 중" : "참여하면 메시지를 보낼 수 있어요"));
        notice.setText(room != null && !room.notice.isBlank() ? "공지   " + room.notice : " "); notice.setVisible(room != null && !room.notice.isBlank());
        composer.setEnabled(joined); sendButton.setEnabled(joined && pendingBody == null); leaveButton.setVisible(joined);
        boolean owner = joined && room.owner.equals(state.userId); noticeButton.setVisible(owner); deleteRoomButton.setVisible(owner);
        int previous = messageScroll.getVerticalScrollBar().getValue();
        messages.removeAll(); pad(messages, 20, 28, 20, 28);
        if (room == null || !joined || room.messages.isEmpty()) {
            JPanel empty = column(WHITE); pad(empty, 65, 10, 30, 10);
            empty.add(label(room == null ? "여기서, 이야기가 시작돼요." : joined ? "첫 인사를 건네보세요." : "이 대화에 함께할까요?", 22, GREEN));
            empty.add(Box.createVerticalStrut(12)); empty.add(label("참여 후 받은 대화가 이곳에 표시됩니다.", 13, MUTED));
            if (room != null && !joined) { empty.add(Box.createVerticalStrut(22)); empty.add(joinButton); }
            empty.setAlignmentX(LEFT_ALIGNMENT); messages.add(empty);
        } else {
            JLabel day = label("접속 중 나눈 대화", 12, MUTED); day.setAlignmentX(LEFT_ALIGNMENT); messages.add(day); messages.add(Box.createVerticalStrut(24));
            int width = Math.max(200, Math.min(390, (messageScroll.getViewport().getWidth() - 90) * 3 / 4));
            for (GuiState.Chat message : room.messages.values()) messages.add(messageBubble(room, message, width));
        }
        messages.add(Box.createVerticalGlue()); messages.revalidate(); messages.repaint();
        SwingUtilities.invokeLater(() -> messageScroll.getVerticalScrollBar().setValue(bottom ? messageScroll.getVerticalScrollBar().getMaximum() : previous));
    }
    private JPanel messageBubble(GuiState.Room room, GuiState.Chat message, int maxWidth) {
        boolean mine = message.sender.equals(state.userId);
        JPanel row = panel(new BorderLayout(), WHITE), block = column(WHITE);
        row.setAlignmentX(LEFT_ALIGNMENT); pad(row, 0, 0, 18, 0);
        JLabel sender = label(mine ? "나" : state.users.getOrDefault(message.sender, message.sender), 12, MUTED);
        block.add(sender); block.add(Box.createVerticalStrut(6));
        JTextArea body = new JTextArea(message.body); body.setFont(font(15, false)); body.setEditable(false); body.setLineWrap(true); body.setWrapStyleWord(true);
        body.setForeground(mine ? WHITE : INK); body.setBackground(mine ? GREEN : PAPER); pad(body, 12, 16, 12, 16);
        int width = Math.min(maxWidth, Math.max(100, body.getFontMetrics(body.getFont()).stringWidth(message.body) + 34));
        body.setSize(width, Short.MAX_VALUE); Dimension size = body.getPreferredSize(); body.setPreferredSize(new Dimension(width, size.height));
        body.setAlignmentX(LEFT_ALIGNMENT); block.add(body); block.add(Box.createVerticalStrut(5));
        JPanel foot = panel(new FlowLayout(FlowLayout.LEFT, 0, 0), WHITE); foot.setAlignmentX(LEFT_ALIGNMENT);
        String read = message.unread < 0 ? "" : message.unread == 0 ? "  모두 읽음" : "  안 읽음 " + message.unread;
        foot.add(label(message.time + read, 11, MUTED));
        if (mine) {
            JButton delete = new JButton("삭제"); delete.setFont(font(11, false)); delete.setForeground(MUTED); delete.setContentAreaFilled(false); delete.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 0));
            delete.addActionListener(event -> command("/DELETE_MESSAGE " + room.id + " " + message.id)); foot.add(delete);
        }
        block.add(foot); row.add(block, mine ? BorderLayout.EAST : BorderLayout.WEST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, block.getPreferredSize().height + 18)); return row;
    }
    private void renderPeople() {
        people.removeAll();
        for (Map.Entry<String, String> user : state.users.entrySet()) {
            JPanel row = panel(new BorderLayout(), WHITE); pad(row, 18, 0, 18, 0);
            row.add(label(user.getValue() + (user.getKey().equals(state.userId) ? " (나)" : ""), 18, INK));
            row.add(label("접속 중", 12, GREEN), BorderLayout.EAST); row.setMaximumSize(new Dimension(1200, 64)); people.add(row);
        }
        people.revalidate(); people.repaint();
    }
    private void renderShop() {
        shopItems.removeAll();
        GuiState.Room room = state.current();
        JLabel target = label(room != null && room.joined ? "보낼 대화방: " + room.name : "전송하려면 먼저 대화방에 참여하세요.", 14, GREEN);
        target.setAlignmentX(LEFT_ALIGNMENT); shopItems.add(target); shopItems.add(Box.createVerticalStrut(20));
        for (GuiState.Product product : state.products.values()) {
            JPanel row = panel(new BorderLayout(22, 0), WHITE); row.setAlignmentX(LEFT_ALIGNMENT);
            row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE), BorderFactory.createEmptyBorder(20, 0, 20, 0)));
            JLabel symbol = label(product.symbol(), 33, INK); symbol.setFont(new Font(Font.DIALOG, Font.PLAIN, 33)); symbol.setPreferredSize(new Dimension(55, 48)); row.add(symbol, BorderLayout.WEST);
            JPanel info = column(WHITE); info.add(label(product.name(), 18, INK)); info.add(Box.createVerticalStrut(6)); info.add(label(product.price() + " 코인", 13, MUTED)); row.add(info);
            boolean owned = state.owned.contains(product.id());
            JButton action = button(owned ? "보내기" : "구매하기", !owned, () -> {
                if (owned) { GuiState.Room current = state.current(); if (current != null && current.joined && command("/EMOTICON_SEND " + current.id + " " + product.id())) showPage("chat"); }
                else command("/EMOTICON_BUY " + product.id());
            });
            action.setEnabled(!owned || room != null && room.joined); row.add(action, BorderLayout.EAST);
            row.setMaximumSize(new Dimension(1200, 94)); shopItems.add(row);
        }
        shopItems.revalidate(); shopItems.repaint();
    }
    private static String shorten(String text, int count) { return text.length() <= count ? text : text.substring(0, count) + "…"; }

    public static void main(String[] args) {
        String server = args.length > 0 ? args[0] : "localhost";
        int serverPort;
        try { serverPort = args.length > 1 ? Integer.parseInt(args[1]) : 5000; }
        catch (NumberFormatException e) { System.err.println("포트는 숫자로 입력하세요."); return; }
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
            catch (Exception e) { System.err.println("기본 화면 스타일을 사용합니다: " + e.getMessage()); }
            UIManager.put("Label.font", font(14, false)); UIManager.put("Button.font", font(14, true));
            GuiClient view = new GuiClient(server, serverPort); JFrame frame = new JFrame("모여톡");
            frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE); frame.setContentPane(view); frame.pack();
            frame.setMinimumSize(new Dimension(1000, 700)); frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent event) { view.close(); frame.dispose(); } });
            frame.addWindowFocusListener(new WindowAdapter() { @Override public void windowGainedFocus(WindowEvent event) { view.windowFocused(); } });
            // 창 크기 변경이 끝날 때마다 대화 본문 줄바꿈 폭을 다시 계산한다.
            Timer resize = new Timer(150, event -> view.renderConversation(false)); resize.setRepeats(false);
            frame.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent event) { resize.restart(); } });
            frame.setVisible(true);
        });
    }
}
