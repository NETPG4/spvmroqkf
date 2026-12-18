package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * MoyeoTalk 모던 로열 블루 & 화이트 / 다크 슬레이트 듀얼 테마 시스템 + 그림 이모티콘 지원
 */
public final class PastelTheme {

    public static boolean IS_DARK = false;
    public static int CHAT_FONT_SIZE = 13;

    // 동적 전환 색상 팔레트
    public static Color BG_MAIN = new Color(255, 255, 255);
    public static Color BG_SIDEBAR = new Color(248, 250, 252);
    public static Color BG_RAIL = new Color(241, 245, 249);
    public static Color BG_CARD = new Color(255, 255, 255);
    public static Color BG_HOVER = new Color(239, 246, 255);
    public static Color BG_INPUT = new Color(242, 244, 247);
    public static Color BG_BUBBLE_OTHER = new Color(242, 244, 247);

    public static Color SKY_PRIMARY = new Color(0, 122, 255);
    public static Color SKY_DEEP = new Color(0, 98, 204);
    public static Color SKY_LIGHT = new Color(219, 234, 254);

    public static Color TEXT_PRIMARY = new Color(17, 24, 39);
    public static Color TEXT_SECONDARY = new Color(107, 114, 128);
    public static Color BORDER_LIGHT = new Color(229, 231, 235);

    public static final Color ONLINE_GREEN = new Color(34, 197, 94);
    public static final Color OFFLINE_GRAY = new Color(156, 163, 175);
    public static final Color COIN_GOLD = new Color(245, 158, 11);

    // 폰트
    public static final Font FONT_TITLE = new Font("맑은 고딕", Font.BOLD, 16);
    public static final Font FONT_SUBTITLE = new Font("맑은 고딕", Font.BOLD, 13);
    public static Font FONT_BODY = new Font("맑은 고딕", Font.PLAIN, 13);
    public static final Font FONT_SMALL = new Font("맑은 고딕", Font.PLAIN, 11);

    private PastelTheme() {}

    public static void applyTheme(boolean dark) {
        IS_DARK = dark;
        if (dark) {
            BG_MAIN = new Color(15, 23, 42);
            BG_SIDEBAR = new Color(30, 41, 59);
            BG_RAIL = new Color(11, 17, 32);
            BG_CARD = new Color(30, 41, 59);
            BG_HOVER = new Color(30, 58, 138);
            BG_INPUT = new Color(30, 41, 59);
            BG_BUBBLE_OTHER = new Color(30, 41, 59);
            SKY_PRIMARY = new Color(59, 130, 246);
            SKY_DEEP = new Color(37, 99, 235);
            TEXT_PRIMARY = new Color(248, 250, 252);
            TEXT_SECONDARY = new Color(148, 163, 184);
            BORDER_LIGHT = new Color(51, 65, 85);
        } else {
            BG_MAIN = new Color(255, 255, 255);
            BG_SIDEBAR = new Color(248, 250, 252);
            BG_RAIL = new Color(241, 245, 249);
            BG_CARD = new Color(255, 255, 255);
            BG_HOVER = new Color(239, 246, 255);
            BG_INPUT = new Color(242, 244, 247);
            BG_BUBBLE_OTHER = new Color(242, 244, 247);
            SKY_PRIMARY = new Color(0, 122, 255);
            SKY_DEEP = new Color(0, 98, 204);
            TEXT_PRIMARY = new Color(17, 24, 39);
            TEXT_SECONDARY = new Color(107, 114, 128);
            BORDER_LIGHT = new Color(229, 231, 235);
        }
    }

    public static void setChatFontSize(int size) {
        CHAT_FONT_SIZE = size;
        FONT_BODY = new Font("맑은 고딕", Font.PLAIN, size);
    }

    /** 둥근 카드/배경 패널 */
    public static class RoundedPanel extends JPanel {
        private final int radius;
        private Color bgColor;
        private Color borderColor;

        public RoundedPanel(int radius, Color bgColor) {
            this(radius, bgColor, null);
        }

        public RoundedPanel(int radius, Color bgColor, Color borderColor) {
            this.radius = radius;
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            setOpaque(false);
        }

        public void setBgColor(Color c) {
            this.bgColor = c;
            repaint();
        }

        public void setBorderColor(Color c) {
            this.borderColor = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape round = new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            g2.setColor(bgColor);
            g2.fill(round);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.draw(round);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 호버 효과가 적용된 둥근 버튼 */
    public static class RoundedButton extends JButton {
        private final int radius;
        private Color normalBg;
        private Color hoverBg;
        private boolean hovered = false;

        public RoundedButton(String text, int radius, Color normalBg, Color hoverBg, Color fg) {
            super(text);
            this.radius = radius;
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            setForeground(fg);
            setFont(FONT_SUBTITLE);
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
            g2.setColor(hovered ? hoverBg : normalBg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** 원형 프로필 아바타 + 우측 하단 온라인 초록색 점 */
    public static class AvatarBadge extends JComponent {
        private final String initial;
        private final Color bgColor;
        private final boolean online;

        public AvatarBadge(String name, Color bgColor, boolean online) {
            this.initial = (name == null || name.isEmpty()) ? "?" : name.substring(0, 1).toUpperCase();
            this.bgColor = bgColor;
            this.online = online;
            setPreferredSize(new Dimension(40, 40));
            setMinimumSize(new Dimension(40, 40));
            setMaximumSize(new Dimension(40, 40));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bgColor);
            g2.fill(new Ellipse2D.Float(2, 2, 34, 34));

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("맑은 고딕", Font.BOLD, 14));
            FontMetrics fm = g2.getFontMetrics();
            int tx = 2 + (34 - fm.stringWidth(initial)) / 2;
            int ty = 2 + ((34 - fm.getHeight()) / 2) + fm.getAscent();
            g2.drawString(initial, tx, ty);

            g2.setColor(BG_MAIN);
            g2.fill(new Ellipse2D.Float(26, 26, 12, 12));
            g2.setColor(online ? ONLINE_GREEN : OFFLINE_GRAY);
            g2.fill(new Ellipse2D.Float(28, 28, 8, 8));
            g2.dispose();
        }
    }

    /** 시스템/공지/미니게임 결과 안내 카드 */
    public static JPanel createSystemCard(String badgeText, String messageText) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 6));
        row.setOpaque(false);

        RoundedPanel pill = new RoundedPanel(16, BG_HOVER, new Color(59, 130, 246, 70));
        pill.setLayout(new FlowLayout(FlowLayout.CENTER, 8, 5));
        pill.setBorder(new EmptyBorder(2, 12, 2, 12));

        JLabel badge = new JLabel(badgeText);
        badge.setFont(new Font("맑은 고딕", Font.BOLD, 11));
        badge.setForeground(SKY_PRIMARY);

        JLabel body = new JLabel(messageText);
        body.setFont(FONT_SMALL);
        body.setForeground(TEXT_PRIMARY);

        pill.add(badge);
        pill.add(body);
        row.add(pill);
        return row;
    }

    /** 말풍선 행 생성 (그림 이모티콘 완벽 지원형) */
    public static JPanel createChatBubble(
            String msgId,
            String sender,
            String text,
            String time,
            int unreadCount,
            boolean isMine,
            boolean isDeleted,
            Runnable onDeleteAction
    ) {
        JPanel outerRow = new JPanel(new BorderLayout());
        outerRow.setOpaque(false);
        outerRow.setBorder(new EmptyBorder(4, 18, 4, 18));

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);

        if (!isMine) {
            JLabel senderLbl = new JLabel(sender);
            senderLbl.setFont(FONT_SMALL);
            senderLbl.setForeground(TEXT_SECONDARY);
            senderLbl.setBorder(new EmptyBorder(0, 4, 3, 0));
            senderLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            stack.add(senderLbl);
        }

        JPanel bubbleWithMeta = new JPanel(new FlowLayout(isMine ? FlowLayout.RIGHT : FlowLayout.LEFT, 6, 0));
        bubbleWithMeta.setOpaque(false);
        bubbleWithMeta.setAlignmentX(isMine ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);

        JPanel metaCol = new JPanel();
        metaCol.setLayout(new BoxLayout(metaCol, BoxLayout.Y_AXIS));
        metaCol.setOpaque(false);

        if (unreadCount > 0 && !isDeleted) {
            JLabel unreadLbl = new JLabel(String.valueOf(unreadCount));
            unreadLbl.setFont(new Font("맑은 고딕", Font.BOLD, 10));
            unreadLbl.setForeground(SKY_PRIMARY);
            unreadLbl.setAlignmentX(isMine ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);
            metaCol.add(unreadLbl);
        }

        JLabel timeLbl = new JLabel(time);
        timeLbl.setFont(new Font("맑은 고딕", Font.PLAIN, 10));
        timeLbl.setForeground(TEXT_SECONDARY);
        timeLbl.setAlignmentX(isMine ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);
        metaCol.add(timeLbl);

        // 글자인지 이모티콘 코드인지 식별
        boolean isEmoticon = text.matches("E0[1-6]") && !isDeleted;

        Color bubbleBg = isDeleted ? BG_MAIN : (isMine ? SKY_PRIMARY : BG_BUBBLE_OTHER);
        Color bubbleBorder = isDeleted ? BORDER_LIGHT : null;
        
        // 이모티콘일 때는 배경을 투명하게 하거나 깔끔한 라운드 카드로 처리
        if (isEmoticon) {
            bubbleBg = new Color(0,0,0,0); // 투명 처리
            bubbleBorder = null;
        }

        RoundedPanel bubble = new RoundedPanel(18, bubbleBg, bubbleBorder);
        bubble.setLayout(new BorderLayout());

        if (isEmoticon) {
            bubble.setBorder(new EmptyBorder(4, 4, 4, 4));
            bubble.add(StickerImages.sticker(text, EmoticonShopDialog.codeToEmoji(text), 180), BorderLayout.CENTER);
        } else {
            bubble.setBorder(new EmptyBorder(9, 14, 9, 14));
            String displayStr = isDeleted ? "삭제된 메시지입니다." : text;
            String safeHtml = displayStr.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
            int widthPx = Math.min(340, Math.max(46, displayStr.length() * (CHAT_FONT_SIZE - 1)));
            JLabel msgLabel = new JLabel("<html><body style='width:" + widthPx + "px;'>" + safeHtml + "</body></html>");
            msgLabel.setFont(isDeleted ? new Font("맑은 고딕", Font.ITALIC, 12) : FONT_BODY);
            msgLabel.setForeground(isDeleted ? TEXT_SECONDARY : (isMine ? Color.WHITE : TEXT_PRIMARY));
            bubble.add(msgLabel, BorderLayout.CENTER);
        }

        if (isMine && !isDeleted && onDeleteAction != null) {
            bubble.setCursor(new Cursor(Cursor.HAND_CURSOR));
            bubble.setToolTipText("우클릭하여 메시지 삭제");
            JPopupMenu menu = new JPopupMenu();
            JMenuItem delItem = new JMenuItem("메시지 삭제");
            delItem.addActionListener(e -> onDeleteAction.run());
            menu.add(delItem);

            bubble.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (e.isPopupTrigger()) showMenu(e); }
                @Override public void mouseReleased(MouseEvent e) { if (e.isPopupTrigger()) showMenu(e); }
                private void showMenu(MouseEvent e) { menu.show(e.getComponent(), e.getX(), e.getY()); }
            });
        }

        if (isMine) {
            bubbleWithMeta.add(metaCol);
            bubbleWithMeta.add(bubble);
        } else {
            bubbleWithMeta.add(bubble);
            bubbleWithMeta.add(metaCol);
        }

        stack.add(bubbleWithMeta);
        outerRow.add(stack, isMine ? BorderLayout.EAST : BorderLayout.WEST);
        return outerRow;
    }
}