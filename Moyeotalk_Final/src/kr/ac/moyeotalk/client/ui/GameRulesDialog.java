package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

public class GameRulesDialog extends JDialog {

    private boolean confirmed = false;

    public GameRulesDialog(JFrame parent, String game) {
        super(parent, "게임 규칙 안내", true);

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        String gameName;
        String description;
        String rules;
        String controls;
        String reward;

        switch (game) {

            case "RPS":
                gameName = "가위바위보";
                description = "상대방과 가위바위보 대결을 펼쳐 보세요!";
                rules = """
                        1. 가위, 바위, 보 중 하나를 선택합니다.
                        2. 양쪽 모두 선택하면 결과가 공개됩니다.
                        3. 이기면 1점, 무승부는 0점입니다.
                        4. 총 5라운드로 진행됩니다.
                        """;
                controls = "1 : 가위    2 : 바위    3 : 보";
                reward = "라운드 승리당 10 C";
                break;

            case "CHAM":
                gameName = "참참참";
                description = "상대방의 방향을 예측해 보세요!";
                rules = """
                        1. 왼쪽 또는 오른쪽을 선택합니다.
                        2. 같은 방향이면 공격자가 승리합니다.
                        3. 다른 방향이면 수비자가 승리합니다.
                        4. 공격과 수비를 교대하며 5라운드 진행합니다.
                        """;
                controls = "← : 왼쪽    → : 오른쪽";
                reward = "라운드 승리당 5 C";
                break;

            case "BASKETBALL":
                gameName = "농구";
                description = "정확한 타이밍에 공을 던져 보세요!";
                rules = """
                        1. 게이지가 성공 구간에 들어오면 슛합니다.
                        2. 연속 골인 시 획득 점수가 증가합니다.
                        3. 콤보가 높아질수록 난이도가 상승합니다.
                        4. 총 5번의 슛 기회가 주어집니다.
                        """;
                controls = "Space : 슛";
                reward = "골인당 5 C";
                break;

            default:
                throw new IllegalArgumentException(
                        "지원하지 않는 게임: " + game);
        }

        // 전체 배경
        JPanel main = new JPanel();
        main.setLayout(new BoxLayout(main, BoxLayout.Y_AXIS));
        main.setBackground(BG_SIDEBAR);
        main.setBorder(new EmptyBorder(24, 26, 24, 26));

        // 상단 제목
        JLabel title = new JLabel(gameName);
        title.setFont(new Font("맑은 고딕", Font.BOLD, 28));
        title.setForeground(SKY_PRIMARY);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel(description);
        subtitle.setFont(FONT_BODY);
        subtitle.setForeground(TEXT_SECONDARY);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        main.add(title);
        main.add(Box.createVerticalStrut(8));
        main.add(subtitle);
        main.add(Box.createVerticalStrut(22));

        // 게임 방법
        main.add(createSection(
                "게임 방법",
                rules + "\n라운드 제한 시간 : 20초"
        ));

        main.add(Box.createVerticalStrut(12));

        // 조작 방법
        main.add(createSection(
                "조작 방법",
                controls + "\n화면의 버튼으로도 조작할 수 있습니다."
        ));

        main.add(Box.createVerticalStrut(12));

        // 게임 보상
        main.add(createSection(
                "게임 보상",
                reward
                        + "\n개인 최고 기록 갱신 시 추가 5 C"
                        + "\n보상은 경기 완료 후 지급됩니다."
        ));

        main.add(Box.createVerticalStrut(22));

        // 하단 버튼 영역
        JPanel buttons = new JPanel(
                new FlowLayout(FlowLayout.CENTER, 12, 0));
        buttons.setOpaque(false);

        RoundedButton cancelButton = new RoundedButton(
                "취소",
                14,
                BG_INPUT,
                BG_HOVER,
                TEXT_PRIMARY
        );

        cancelButton.setPreferredSize(new Dimension(110, 42));
        cancelButton.addActionListener(e -> dispose());

        RoundedButton startButton = new RoundedButton(
                "상대 선택하기",
                14,
                SKY_PRIMARY,
                SKY_DEEP,
                Color.WHITE
        );

        startButton.setPreferredSize(new Dimension(220, 42));

        startButton.addActionListener(e -> {
            confirmed = true;
            dispose();
        });

        buttons.add(cancelButton);
        buttons.add(startButton);

        main.add(buttons);

        setContentPane(main);
        getRootPane().setDefaultButton(startButton);

        pack();
        setLocationRelativeTo(parent);
    }

    // 안내 카드 생성
    private JPanel createSection(String title, String content) {

        RoundedPanel panel = new RoundedPanel(
                16,
                BG_CARD,
                BORDER_LIGHT
        );

        panel.setLayout(new BorderLayout(0, 10));
        panel.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel heading = new JLabel(title);
        heading.setFont(new Font("맑은 고딕", Font.BOLD, 15));
        heading.setForeground(SKY_PRIMARY);

        JTextArea text = new JTextArea(content);
        text.setFont(FONT_BODY);
        text.setForeground(TEXT_PRIMARY);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setColumns(34);
        text.setRows(content.split("\n").length);

        panel.add(heading, BorderLayout.NORTH);
        panel.add(text, BorderLayout.CENTER);

        panel.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.setMaximumSize(new Dimension(
                Integer.MAX_VALUE,
                panel.getPreferredSize().height
        ));

        return panel;
    }

    // 규칙 안내 창 표시 및 사용자 선택 반환
    public static boolean showRules(JFrame parent, String game) {

        GameRulesDialog dialog =
                new GameRulesDialog(parent, game);

        dialog.setVisible(true);

        return dialog.confirmed;
    }
}