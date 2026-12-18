package kr.ac.moyeotalk.client.ui;

import kr.ac.moyeotalk.common.WireCodec;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

/**
 * MoyeoTalk 모던 로열 블루 & 화이트 로그인 화면 (기본 포트 5001 연동)
 */
public class LoginFrame extends JFrame {

    private final JTextField nicknameField;
    private final JTextField hostField;
    private final JTextField portField;
    private final JPanel advancedPanel;
    private boolean advancedOpen = false;

    public LoginFrame() {
        setTitle("MoyeoTalk - 로그인");
        setSize(420, 500);
        setResizable(false);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_SIDEBAR);
        setLayout(new GridBagLayout());

        RoundedPanel card = new RoundedPanel(24, Color.WHITE, BORDER_LIGHT);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(42, 32, 32, 32));
        card.setPreferredSize(new Dimension(340, 385));

        // 벡터 구름 로고 + 타이틀
        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        brandRow.setOpaque(false);
        brandRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        brandRow.add(new CloudLogoIcon());

        JLabel titleLabel = new JLabel("MoyeoTalk");
        titleLabel.setFont(new Font("맑은 고딕", Font.BOLD, 27));
        titleLabel.setForeground(SKY_PRIMARY);
        brandRow.add(titleLabel);

        JLabel subLabel = new JLabel("실시간 채팅 & 미니게임 메신저");
        subLabel.setFont(FONT_SMALL);
        subLabel.setForeground(TEXT_SECONDARY);
        subLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        card.add(brandRow);
        card.add(Box.createVerticalStrut(6));
        card.add(subLabel);
        card.add(Box.createVerticalStrut(32));

        // 닉네임 입력창
        RoundedPanel inputBox = new RoundedPanel(16, BG_INPUT, BORDER_LIGHT);
        inputBox.setLayout(new BorderLayout());
        inputBox.setBorder(new EmptyBorder(10, 14, 10, 14));
        inputBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

        nicknameField = new JTextField();
        nicknameField.setBorder(null);
        nicknameField.setOpaque(false);
        nicknameField.setFont(FONT_BODY);
        nicknameField.setForeground(TEXT_PRIMARY);
        nicknameField.setToolTipText("사용할 닉네임을 입력하세요");
        nicknameField.addActionListener(e -> connectToApp());

        JLabel placeholderHint = new JLabel("닉네임 입력");
        placeholderHint.setFont(FONT_SMALL);
        placeholderHint.setForeground(TEXT_SECONDARY);

        inputBox.add(nicknameField, BorderLayout.CENTER);
        inputBox.add(placeholderHint, BorderLayout.EAST);
        card.add(inputBox);
        card.add(Box.createVerticalStrut(14));

        // 시작하기 버튼
        RoundedButton startBtn = new RoundedButton("모여톡 시작하기", 16, SKY_PRIMARY, SKY_DEEP, Color.WHITE);
        startBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        startBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        startBtn.addActionListener(e -> connectToApp());
        card.add(startBtn);
        card.add(Box.createVerticalStrut(22));

        // 접이식 서버 설정 (기본 포트 5001)
        String defaultPort = System.getProperty("moyeotalk.port", String.valueOf(WireCodec.DEFAULT_PORT));
        JLabel toggleLabel = new JLabel("서버 연결 설정 (localhost:" + defaultPort + ") ▼");
        toggleLabel.setFont(FONT_SMALL);
        toggleLabel.setForeground(TEXT_SECONDARY);
        toggleLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
        toggleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        card.add(toggleLabel);

        advancedPanel = new JPanel(new GridLayout(1, 2, 8, 0));
        advancedPanel.setOpaque(false);
        advancedPanel.setBorder(new EmptyBorder(10, 0, 0, 0));
        advancedPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        advancedPanel.setVisible(false);

        hostField = new JTextField("localhost");
        hostField.setFont(FONT_SMALL);
        portField = new JTextField(defaultPort);
        portField.setFont(FONT_SMALL);
        advancedPanel.add(hostField);
        advancedPanel.add(portField);
        card.add(advancedPanel);

        toggleLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                advancedOpen = !advancedOpen;
                advancedPanel.setVisible(advancedOpen);
                toggleLabel.setText(advancedOpen ? "서버 연결 설정 접기 ▲" : "서버 연결 설정 (localhost:" + defaultPort + ") ▼");
                card.revalidate();
            }
        });

        add(card);
    }

    private static class CloudLogoIcon extends JComponent {
        public CloudLogoIcon() {
            setPreferredSize(new Dimension(38, 28));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(SKY_PRIMARY);
            g2.fill(new Ellipse2D.Float(3, 10, 14, 14));
            g2.fill(new Ellipse2D.Float(11, 3, 18, 18));
            g2.fill(new Ellipse2D.Float(22, 9, 13, 14));
            g2.fill(new RoundRectangle2D.Float(6, 14, 26, 11, 10, 10));
            g2.dispose();
        }
    }

    private void connectToApp() {
        String nick = nicknameField.getText().trim();
        if (nick.isEmpty()) {
            JOptionPane.showMessageDialog(this, "사용할 닉네임을 입력해 주세요!", "안내", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String host = hostField.getText().trim();
        int port = WireCodec.DEFAULT_PORT;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException ignored) {}

        MoyeoTalkApp app = new MoyeoTalkApp(nick, host, port);
        app.setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}