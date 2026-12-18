package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

public class GameResultDialog extends JDialog {

    private boolean replayRequested = false;

    public GameResultDialog(
            Window parent,
            String game,
            String outcome,
            String myName,
            String opponentName,
            int myScore,
            int opponentScore,
            int reward) {

        super(parent, "게임 결과", ModalityType.APPLICATION_MODAL);

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        String resultTitle;
        String description;
        String symbol;
        Color resultColor;

        // 경기 결과에 따른 디자인 변경
        switch (outcome) {
            case "WIN":
                resultTitle = "승리했습니다!";
                description = "멋진 경기였어요!";
                symbol = "★";
                resultColor = SKY_PRIMARY;
                break;

            case "DRAW":
                resultTitle = "무승부입니다!";
                description = "팽팽한 대결이었어요!";
                symbol = "=";
                resultColor = TEXT_SECONDARY;
                break;

            default:
                resultTitle = "아쉬운 패배!";
                description = "다음 경기에서 다시 도전해 보세요!";
                symbol = "!";
                resultColor = TEXT_SECONDARY;
                break;
        }

        // 전체 배경
        JPanel main = new JPanel();
        main.setLayout(new BoxLayout(main, BoxLayout.Y_AXIS));
        main.setBackground(BG_SIDEBAR);
        main.setBorder(new EmptyBorder(24, 30, 24, 30));

        main.add(createLabel(
                GameStageDialog.title(game) + " · 경기 종료",
                13, TEXT_SECONDARY, false));

        main.add(Box.createVerticalStrut(12));

        // 결과 아이콘
        main.add(createLabel(
                symbol, 64, resultColor, true));

        // 승리 / 패배 / 무승부
        main.add(createLabel(
                resultTitle, 28, resultColor, true));

        main.add(Box.createVerticalStrut(8));

        main.add(createLabel(
                description, 14, TEXT_SECONDARY, false));

        main.add(Box.createVerticalStrut(24));

        // 최종 점수 카드
        RoundedPanel scoreCard = new RoundedPanel(
                18, BG_CARD, BORDER_LIGHT);

        scoreCard.setLayout(
                new BoxLayout(scoreCard, BoxLayout.Y_AXIS));

        scoreCard.setBorder(
                new EmptyBorder(18, 20, 18, 20));

        scoreCard.add(createLabel(
                "최종 점수", 14, TEXT_SECONDARY, true));

        scoreCard.add(Box.createVerticalStrut(15));

        JPanel scores = new JPanel(
                new GridLayout(1, 3, 10, 0));

        scores.setOpaque(false);

        scores.add(createScorePanel(
                myName, myScore, SKY_PRIMARY));

        JPanel vsPanel = new JPanel(new GridBagLayout());
        vsPanel.setOpaque(false);

        JLabel vs = new JLabel("VS");
        vs.setFont(new Font("맑은 고딕", Font.BOLD, 20));
        vs.setForeground(TEXT_SECONDARY);

        vsPanel.add(vs);
        scores.add(vsPanel);

        scores.add(createScorePanel(
                opponentName, opponentScore, TEXT_PRIMARY));

        scoreCard.add(scores);
        main.add(scoreCard);

        main.add(Box.createVerticalStrut(14));

        // 코인 보상 카드
        RoundedPanel rewardCard = new RoundedPanel(
                18, BG_CARD, BORDER_LIGHT);

        rewardCard.setLayout(
                new BoxLayout(rewardCard, BoxLayout.Y_AXIS));

        rewardCard.setBorder(
                new EmptyBorder(18, 20, 18, 20));

        rewardCard.add(createLabel(
                "이번 경기 획득 코인",
                14, TEXT_SECONDARY, true));

        rewardCard.add(Box.createVerticalStrut(8));

        rewardCard.add(createLabel(
                "+" + reward + " C",
                32, COIN_GOLD, true));

        rewardCard.add(Box.createVerticalStrut(8));

        rewardCard.add(createLabel(
                reward > 0
                        ? "획득한 코인이 적립되었습니다."
                        : "이번 경기에서 획득한 코인이 없습니다.",
                12, TEXT_SECONDARY, false));

        main.add(rewardCard);
        main.add(Box.createVerticalStrut(24));

        // 하단 버튼
        JPanel buttons = new JPanel(
                new FlowLayout(FlowLayout.CENTER, 12, 0));

        buttons.setOpaque(false);

        RoundedButton exitButton = new RoundedButton(
                "나가기",
                14,
                BG_INPUT,
                BG_HOVER,
                TEXT_PRIMARY
        );

        exitButton.setPreferredSize(
                new Dimension(150, 44));

        exitButton.addActionListener(e -> dispose());

        RoundedButton replayButton = new RoundedButton(
                "한 판 더",
                14,
                SKY_PRIMARY,
                SKY_DEEP,
                Color.WHITE
        );

        replayButton.setPreferredSize(
                new Dimension(150, 44));

        replayButton.addActionListener(e -> {
            replayRequested = true;
            dispose();
        });

        buttons.add(exitButton);
        buttons.add(replayButton);

        main.add(buttons);

        setContentPane(main);

        pack();

        setSize(
                Math.max(460, getWidth()),
                getHeight()
        );

        setLocationRelativeTo(parent);
    }

    // 공통 텍스트 생성
    private JLabel createLabel(
            String text,
            int size,
            Color color,
            boolean bold) {

        JLabel label = new JLabel(
                text, SwingConstants.CENTER);

        label.setFont(new Font(
                "맑은 고딕",
                bold ? Font.BOLD : Font.PLAIN,
                size));

        label.setForeground(color);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);

        return label;
    }

    // 플레이어 점수 표시
    private JPanel createScorePanel(
            String name, int score, Color color) {

        JPanel panel = new JPanel();

        panel.setLayout(
                new BoxLayout(panel, BoxLayout.Y_AXIS));

        panel.setOpaque(false);

        panel.add(createLabel(
                name, 14, TEXT_PRIMARY, true));

        panel.add(Box.createVerticalStrut(8));

        panel.add(createLabel(
                String.valueOf(score),
                36, color, true));

        return panel;
    }

    // 결과 화면 표시
    public static boolean showResult(
            Window parent,
            String game,
            String outcome,
            String myName,
            String opponentName,
            int myScore,
            int opponentScore,
            int reward) {

        GameResultDialog dialog = new GameResultDialog(
                parent,
                game,
                outcome,
                myName,
                opponentName,
                myScore,
                opponentScore,
                reward
        );

        dialog.setVisible(true);

        return dialog.replayRequested;
    }
}