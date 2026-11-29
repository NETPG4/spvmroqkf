package kr.ac.moyeotalk.client;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** 모여톡의 색·글꼴·여백을 모은다. 외부 UI 라이브러리 없이 Java 17에서 실행한다. */
final class GuiTheme {
    static final Color PAPER = new Color(0xF6F7F2), WHITE = new Color(0xFFFFFF);
    static final Color GREEN = new Color(0x245448), INK = new Color(0x243A34);
    static final Color MINT = new Color(0xE2ECE4), MUTED = new Color(0x63756B);
    static final Color LINE = new Color(0xDAE2DA), GOLD = new Color(0xA77A25);
    static final Color ERROR = new Color(0xA33E35);
    private static final String FAMILY = chooseFont();

    private GuiTheme() { }

    private static String chooseFont() {
        java.util.List<String> available = java.util.Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String name : new String[]{"Apple SD Gothic Neo", "맑은 고딕", "Malgun Gothic", "Noto Sans CJK KR"})
            if (available.contains(name)) return name;
        return Font.DIALOG;
    }

    static Font font(int size, boolean bold) { return new Font(FAMILY, bold ? Font.BOLD : Font.PLAIN, size); }
    static JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(font(size, false)); label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setMaximumSize(new Dimension(Integer.MAX_VALUE, label.getFontMetrics(label.getFont()).getHeight() + 6));
        return label;
    }
    static JPanel panel(LayoutManager layout, Color color) {
        JPanel panel = new JPanel(layout); panel.setBackground(color); return panel;
    }
    static JPanel column(Color color) {
        JPanel panel = panel(null, color); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); return panel;
    }
    static void pad(JComponent component, int top, int left, int bottom, int right) {
        component.setBorder(new EmptyBorder(top, left, bottom, right));
    }
    static JTextField field(String text, String name) {
        JTextField field = new JTextField(text) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (getText().isEmpty() && (name.equals("채팅방 검색") || name.equals("메시지 입력"))) {
                    Graphics2D g = (Graphics2D) graphics.create(); g.setColor(MUTED); g.setFont(getFont());
                    g.drawString(name.equals("채팅방 검색") ? "방 이름 검색" : "메시지를 입력하세요", 12,
                            (getHeight() - g.getFontMetrics().getHeight()) / 2 + g.getFontMetrics().getAscent());
                    g.dispose();
                }
            }
        };
        field.setFont(font(15, false)); field.setForeground(INK); field.setBackground(WHITE);
        field.setCaretColor(GREEN);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(10, 12, 10, 12)));
        field.getAccessibleContext().setAccessibleName(name);
        field.setToolTipText(name);
        return field;
    }
    static JButton button(String text, boolean primary, Runnable action) {
        JButton button = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean navigation = Boolean.TRUE.equals(getClientProperty("navigation"));
                boolean selected = Boolean.TRUE.equals(getClientProperty("selected"));
                g.setColor(!isEnabled() ? LINE : getModel().isPressed() ? MINT.darker()
                        : navigation && !selected ? GREEN : primary ? GREEN : MINT);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                if (isFocusOwner()) {
                    g.setColor(GOLD); g.setStroke(new BasicStroke(2));
                    g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 10, 10);
                }
                g.dispose(); super.paintComponent(graphics);
            }
        };
        button.setFont(font(14, true)); button.setForeground(primary ? WHITE : GREEN);
        button.setContentAreaFilled(false); button.setFocusPainted(false); button.setBorderPainted(false);
        button.setBorder(new EmptyBorder(10, 16, 10, 16));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(event -> action.run());
        return button;
    }
    static JScrollPane scroll(Component content) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(null); scroll.getViewport().setBackground(WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(9, 0));
        scroll.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() { thumbColor = LINE.darker(); trackColor = PAPER; }
            @Override protected JButton createDecreaseButton(int orientation) { return emptyButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return emptyButton(); }
            private JButton emptyButton() { JButton b = new JButton(); b.setPreferredSize(new Dimension(0, 0)); return b; }
        });
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }
}
