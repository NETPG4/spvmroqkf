package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import java.awt.*;

/** 상점과 채팅에서 같은 투명 PNG를 크기에 맞춰 재사용한다. */
final class StickerImages {
    /** 클래스패스의 그림을 한 번 축소해 보관한다. 누락되어도 화면과 통신은 계속 동작한다. */
    private static final java.util.Map<String, ImageIcon> ART = new java.util.HashMap<>();
    static JLabel illustration(String name, int width, int height) {
        String key = name + width + ":" + height;
        ImageIcon icon = ART.get(key);
        if (icon == null) {
            try (java.io.InputStream input = StickerImages.class.getResourceAsStream("/kr/ac/moyeotalk/client/art/" + name + ".png")) {
                if (input == null) throw new java.io.IOException("이미지 없음: " + name);
                java.awt.image.BufferedImage source = javax.imageio.ImageIO.read(input);
                if (source == null) throw new java.io.IOException("이미지 형식 오류: " + name);
                double scale = Math.min((double) width / source.getWidth(), (double) height / source.getHeight());
                java.awt.image.BufferedImage resized = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = resized.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                int w = (int) (source.getWidth() * scale), h = (int) (source.getHeight() * scale);
                g.drawImage(source, (width - w) / 2, (height - h) / 2, w, h, null); g.dispose();
                icon = new ImageIcon(resized); ART.put(key, icon);
            } catch (java.io.IOException e) { System.err.println("GUI 그림 로드 실패: " + e.getMessage()); }
        }
        JLabel label = new JLabel(icon); label.setAlignmentX(Component.LEFT_ALIGNMENT);
        label.setPreferredSize(new Dimension(width, height)); label.setMaximumSize(new Dimension(width, height));
        return label;
    }

    /** 상품 ID만 내장 이미지로 연결한다. 알 수 없는 상품이나 누락 이미지는 원래 기호로 표시한다. */
    static JLabel sticker(String id, String fallback, int size) {
        JLabel sticker = id.matches("E0[1-6]") ? illustration("stickers/" + id, size, size) : new JLabel();
        if (sticker.getIcon() == null) {
            sticker.setText(fallback); sticker.setFont(new Font(Font.DIALOG, Font.PLAIN, size / 2));
            sticker.setHorizontalAlignment(SwingConstants.CENTER);
        }
        sticker.setPreferredSize(new Dimension(size, size)); sticker.setMaximumSize(new Dimension(size, size));
        sticker.setAlignmentX(Component.LEFT_ALIGNMENT);
        sticker.getAccessibleContext().setAccessibleName("이모티콘 " + fallback);
        return sticker;
    }

}
