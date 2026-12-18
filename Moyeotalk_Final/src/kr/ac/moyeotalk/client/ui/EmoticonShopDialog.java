package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.Set;
import java.util.function.Consumer;

import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

/**
 * MoyeoTalk 이모티콘 보관함 & 상점 다이얼로그
 * - [내 이모티콘] / [이모티콘 상점] 2탭 구조 + 투명 PNG 이모티콘 + 다크모드 완벽 호환
 */
public class EmoticonShopDialog extends JDialog {

    private static final String[][] SHOP_ITEMS = {
            {"E01", "웃음", "30"}, {"E02", "눈물", "30"},
            {"E03", "분노", "50"}, {"E04", "하트", "50"},
            {"E05", "축하", "80"}, {"E06", "왕관", "100"}
    };

    public void refreshState(int coins) {
        currentCoins = coins;
        coinLabel.setText(coins + " C");
        rebuildCards();
    }

    private int currentCoins;
    private final Set<String> ownedCodes;
    private final Consumer<String> onSendEmoticon;
    private final Consumer<String> onBuyEmoticon;
    private JLabel coinLabel;
    private final JLabel purchaseStatus = new JLabel("게임을 끝내면 코인이 적립됩니다. 보유 코인으로 구매하세요.", SwingConstants.CENTER);
    private String pendingPurchase;

    public void showStatus(String text) {
        pendingPurchase = null;
        purchaseStatus.setText(text);
        rebuildCards();
    }
    private JPanel ownedGridPanel;
    private JPanel shopGridPanel;

    public EmoticonShopDialog(
            JFrame parent,
            Set<String> ownedCodes,
            int currentCoins,
            Consumer<String> onSendEmoticon,
            Consumer<String> onBuyEmoticon
    ) {
        super(parent, "이모티콘 & 상점", true);
        this.ownedCodes = ownedCodes;
        this.currentCoins = currentCoins;
        this.onSendEmoticon = onSendEmoticon;
        this.onBuyEmoticon = onBuyEmoticon;

        setSize(450, 440);
        setResizable(false);
        setLocationRelativeTo(parent);
        getContentPane().setBackground(BG_MAIN);
        setLayout(new BorderLayout());

        // 상단 헤더 (이모티콘 보관함 & 상점 + 골드 코인 뱃지)
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(BG_SIDEBAR);
        header.setBorder(new EmptyBorder(14, 18, 12, 18));

        JLabel title = new JLabel("이모티콘 보관함 & 상점");
        title.setFont(FONT_TITLE);
        title.setForeground(TEXT_PRIMARY);

        JPanel coinRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        coinRow.setOpaque(false);
        JLabel goldDot = new JLabel("●");
        goldDot.setFont(new Font("맑은 고딕", Font.BOLD, 12));
        goldDot.setForeground(COIN_GOLD);

        coinLabel = new JLabel(currentCoins + " C");
        coinLabel.setFont(FONT_SUBTITLE);
        coinLabel.setForeground(COIN_GOLD);

        coinRow.add(goldDot);
        coinRow.add(coinLabel);

        header.add(title, BorderLayout.WEST);
        header.add(coinRow, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        // 중앙 탭 패널: [내 이모티콘] / [이모티콘 상점] (깨지는 특수기호 제거)
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(FONT_SUBTITLE);
        tabs.setBackground(BG_MAIN);
        tabs.setForeground(TEXT_PRIMARY);

        ownedGridPanel = new JPanel(new GridLayout(0, 3, 12, 12));
        ownedGridPanel.setBackground(BG_MAIN);
        ownedGridPanel.setBorder(new EmptyBorder(16, 16, 16, 16));
        JScrollPane ownedScroll = new JScrollPane(ownedGridPanel);
        ownedScroll.setBorder(null);
        ownedScroll.getViewport().setBackground(BG_MAIN);

        shopGridPanel = new JPanel(new GridLayout(0, 3, 12, 12));
        shopGridPanel.setBackground(BG_MAIN);
        shopGridPanel.setBorder(new EmptyBorder(16, 16, 16, 16));
        JScrollPane shopScroll = new JScrollPane(shopGridPanel);
        shopScroll.setBorder(null);
        shopScroll.getViewport().setBackground(BG_MAIN);

        tabs.addTab("내 이모티콘", ownedScroll);
        tabs.addTab("이모티콘 상점", shopScroll);
        add(tabs, BorderLayout.CENTER);

        purchaseStatus.setFont(FONT_SMALL);
        purchaseStatus.setBorder(new EmptyBorder(10, 8, 12, 8));
        add(purchaseStatus, BorderLayout.SOUTH);
        rebuildCards();
    }

    private void rebuildCards() {
        ownedGridPanel.removeAll();
        shopGridPanel.removeAll();

        for (String[] item : SHOP_ITEMS) {
            String code = item[0];
            String name = item[1];
            int price = Integer.parseInt(item[2]);
            boolean owned = ownedCodes.contains(code);

            // 1) 보유 중인 경우 -> '내 이모티콘' 탭에 전송 카드 추가
            if (owned) {
                ownedGridPanel.add(createEmoticonCard(code, name, "전송", true, false, () -> {
                    onSendEmoticon.accept(code);
                    dispose();
                }));
            }

            // 2) '이모티콘 상점' 탭에 전체 목록 추가
            String btnText = owned ? "보유중" : code.equals(pendingPurchase) ? "구매 중…" : (price + " C");
            boolean canClick = !owned && pendingPurchase == null;
            shopGridPanel.add(createEmoticonCard(code, name, btnText, canClick, owned, () -> {
                if (currentCoins < price) {
                    showStatus("코인이 " + (price - currentCoins) + " C 부족합니다. 게임을 완료해 코인을 모아 주세요.");
                } else if (!owned && pendingPurchase == null) {
                    pendingPurchase = code;
                    purchaseStatus.setText(name + " 구매 요청 중…");
                    rebuildCards();
                    onBuyEmoticon.accept(code);
                }
            }));
        }

        ownedGridPanel.revalidate();
        ownedGridPanel.repaint();
        shopGridPanel.revalidate();
        shopGridPanel.repaint();
    }

    private JPanel createEmoticonCard(
            String code,
            String name,
            String buttonText,
            boolean enabled,
            boolean isOwnedBadge,
            Runnable onClick
    ) {
        RoundedPanel card = new RoundedPanel(16, BG_CARD, BORDER_LIGHT);
        card.setLayout(new BorderLayout(0, 6));
        card.setBorder(new EmptyBorder(12, 10, 10, 10));
        card.setPreferredSize(new Dimension(120, 165));

        // 원본 프로젝트의 투명 PNG를 상점 카드에 표시한다.
        JLabel art = StickerImages.sticker(code, name, 64);

        JLabel nameLbl = new JLabel(name, SwingConstants.CENTER);
        nameLbl.setFont(FONT_SMALL);
        nameLbl.setForeground(TEXT_SECONDARY);

        Color btnBg = isOwnedBadge ? OFFLINE_GRAY : (enabled ? SKY_PRIMARY : OFFLINE_GRAY);
        Color btnHover = isOwnedBadge ? OFFLINE_GRAY : (enabled ? SKY_DEEP : OFFLINE_GRAY);
        RoundedButton actionBtn = new RoundedButton(buttonText, 10, btnBg, btnHover, Color.WHITE);
        actionBtn.setPreferredSize(new Dimension(0, 28));
        actionBtn.setFont(FONT_SMALL);
        actionBtn.setEnabled(enabled);
        if (enabled) {
            actionBtn.addActionListener(e -> onClick.run());
        }

        JPanel bottomStack = new JPanel(new GridLayout(2, 1, 0, 4));
        bottomStack.setOpaque(false);
        bottomStack.add(nameLbl);
        bottomStack.add(actionBtn);

        card.add(art, BorderLayout.CENTER);
        card.add(bottomStack, BorderLayout.SOUTH);
        return card;
    }

    public static String codeToEmoji(String code) {
        for (String[] item : SHOP_ITEMS) {
            if (item[0].equals(code)) return item[1];
        }
        return "[이모티콘]";
    }
}
