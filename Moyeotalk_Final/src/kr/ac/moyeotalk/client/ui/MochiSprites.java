package kr.ac.moyeotalk.client.ui;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/** 생성한 3×3 아틀라스를 읽어 같은 크기·발 위치의 게임 프레임으로 캐시한다. 원본 파일은 바꾸지 않는다. */
final class MochiSprites {
    static final int ROCK = 0, PAPER = 1, SCISSORS = 2;
    static final int LEFT = 3, LEFT_HALF = 4, FRONT = 5, RIGHT_HALF = 6, RIGHT = 7, IDLE = 8;
    private static final BufferedImage[] FRAMES = load();
    private MochiSprites() {}

    private static BufferedImage[] load() {
        BufferedImage[] frames = new BufferedImage[9];
        try (InputStream input = MochiSprites.class.getResourceAsStream("/kr/ac/moyeotalk/client/art/game/mochi-game-atlas.png")) {
            if (input == null) throw new IOException("모찌 게임 이미지가 없습니다");
            BufferedImage atlas = ImageIO.read(input);
            if (atlas == null) throw new IOException("모찌 게임 이미지 형식이 올바르지 않습니다");
            for (int i=0;i<9;i++) {
                int x0=(i%3)*atlas.getWidth()/3, x1=(i%3+1)*atlas.getWidth()/3;
                int y0=(i/3)*atlas.getHeight()/3, y1=(i/3+1)*atlas.getHeight()/3;
                int left=x1, right=x0, top=y1, bottom=y0;
                // 거의 투명한 주변 픽셀을 제외하고 캐릭터 몸체의 크기와 발 위치를 맞춘다.
                for (int y=y0;y<y1;y++) for (int x=x0;x<x1;x++) {
                    if ((atlas.getRGB(x,y)>>>24)>32) {
                        left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
                    }
                }
                if(left>right||top>bottom)throw new IOException("빈 모찌 프레임: "+i);
                left=Math.max(x0,left-2);right=Math.min(x1,right+3);top=Math.max(y0,top-2);bottom=Math.min(y1,bottom+3);
                double scale=Math.min(244.0/(right-left),220.0/(bottom-top));
                int width=(int)Math.round((right-left)*scale),height=(int)Math.round((bottom-top)*scale);
                BufferedImage frame=new BufferedImage(256,240,BufferedImage.TYPE_INT_ARGB);
                Graphics2D g=frame.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(atlas,(256-width)/2,230-height,(256+width)/2,230,left,top,right,bottom,null);
                g.dispose();frames[i]=frame;
            }
        } catch(IOException error) { throw new IllegalStateException("모찌 게임 리소스를 다시 빌드해 주세요",error); }
        return frames;
    }
    static BufferedImage frame(int index) { return FRAMES[index]; }
    static int gesture(String choice) {
        return switch(choice) { case "ROCK"->ROCK;case "PAPER"->PAPER;case "SCISSORS"->SCISSORS;default->IDLE; };
    }
    /** 정면 → 45도 → 옆모습으로 240ms 안에 고개를 돌리고 다음 라운드 전에 정면으로 돌아온다. */
    static int turnFrame(String choice,long elapsedMs,boolean reduced) {
        if (!choice.equals("LEFT")&&!choice.equals("RIGHT")) return FRONT;
        int half=choice.equals("LEFT")?LEFT_HALF:RIGHT_HALF;
        int profile=choice.equals("LEFT")?LEFT:RIGHT;
        if(reduced)return profile;
        long t=Math.max(0,elapsedMs);
        if(t<80)return FRONT;
        if(t<160)return half;
        if(t<1440)return profile;
        if(t<1520)return half;
        return FRONT;
    }
}
