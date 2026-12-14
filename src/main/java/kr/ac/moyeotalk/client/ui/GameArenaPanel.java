package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import kr.ac.moyeotalk.common.BasketballRules;
import java.awt.*;
import java.awt.geom.*;

/** 경기 장면만 그린다. 점수와 승패는 서버 응답으로 전달받으며 여기서 판정하지 않는다. */
public final class GameArenaPanel extends JPanel {
    String game, opponent = "모찌", mine = "나", ownChoice = "", otherChoice = "";
    int ownScore, otherScore, round, ownPoint, otherPoint, ownGauge;
    int ownCombo, otherCombo, difficultyCombo;
    private Image basketballImage;
    boolean revealed, reducedMotion, active, shotLocked;
    long revealAt, anchorAt = System.nanoTime(), elapsedAtAnchor;
    private static final Color INK = new Color(27, 48, 77), BLUE = new Color(41, 111, 238);
    private static final Color ORANGE = new Color(243, 137, 61), GREEN = new Color(31, 161, 117);

    public GameArenaPanel(String game) {
        this.game = game;
        setPreferredSize(new Dimension(760, 420));
        if (game.equals("BASKETBALL")) {
            Icon ball = StickerImages.illustration("game/basketball", 128, 128).getIcon();
            if (ball instanceof ImageIcon image) basketballImage = image.getImage();
        }
        if (!game.equals("BASKETBALL")) MochiSprites.frame(MochiSprites.IDLE);
        getAccessibleContext().setAccessibleName("게임 경기장");
    }
    long elapsed() { return elapsedAtAnchor + (System.nanoTime() - anchorAt) / 1_000_000; }
    int gauge() { return BasketballRules.gauge(elapsed(), difficultyCombo); }
    void sync(long elapsed) { elapsedAtAnchor = elapsed; anchorAt = System.nanoTime(); }
    double progress() { return reducedMotion ? 1 : Math.min(1, (System.nanoTime() - revealAt) / 1_400_000_000.0); }
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(getWidth() / 760.0, getHeight() / 420.0);
        g.setColor(new Color(238, 246, 255)); g.fillRect(0, 0, 760, 420);
        g.setColor(new Color(218, 234, 251));
        for (int x = 20; x < 760; x += 30) g.fillOval(x, 18, 3, 3);
        text(g, mine, 185, 42, 17, INK); text(g, opponent, 575, 42, 17, INK);
        text(g, ownScore + "   :   " + otherScore, 380, 46, 30, INK);
        g.setColor(new Color(202, 222, 244)); g.drawLine(380, 76, 380, 344);
        if (game.equals("BASKETBALL")) basketball(g); else characters(g);
        g.dispose();
    }
    private void basketball(Graphics2D g) {
        g.setColor(new Color(244, 216, 177)); g.fillRect(0, 302, 760, 118);
        g.setColor(new Color(224, 191, 149));
        for (int y=310; y<420; y+=24) g.drawLine(0,y,760,y);
        for (int x=0; x<760; x+=76) g.drawLine(x,302,x,420);
        for (int side=0; side<2; side++) {
            int base = side * 390;
            g.setStroke(new BasicStroke(3)); g.setColor(Color.WHITE);
            g.draw(new Ellipse2D.Double(base+40, 305, 280, 70));
            g.drawLine(base+180, 302, base+180, 420);
            hoopBack(g,base);
            boolean hit = (side==0 ? ownPoint : otherPoint) > 0;
            double t = revealed ? progress() : 0;
            double x=base+90, y=277, radius=23;
            if (revealed) {
                if (t < .68) {
                    double u=t/.68;
                    x=base+90+185*u;
                    y=277+(147-277)*u-155*4*u*(1-u);
                    radius=23-7*u;
                } else {
                    double u=(t-.68)/.32;
                    x=base+275+(hit ? 0 : 65*u);
                    y=147+(hit ? 166*u*u : -75*u+240*u*u);
                    radius=16;
                }
            }
            g.setColor(new Color(53,72,92,30));
            g.fill(new Ellipse2D.Double(x-24, 314, 48, 10));
            if (revealed && !reducedMotion && t<.68) {
                g.setColor(new Color(243,137,61,60));
                g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine((int)x-25,(int)y+15,(int)x-8,(int)y+5);
            }
            ball(g,x,y,radius,t*6);
            hoopFront(g,base,hit && revealed && t>.68 && t<.95 ? Math.sin((t-.68)*30)*5 : 0);
            int combo = side == 0 ? ownCombo : otherCombo;
            g.setColor(new Color(255,255,255,225)); g.fillRoundRect(base+105,326,160,27,14,14);
            text(g, combo > 0 ? combo + "연속 골인" : "콤보를 시작하세요", base + 185, 345, 14, combo > 0 ? GREEN : INK);
            if (revealed && t>.7) text(g,hit ? "골인! +" + (side==0 ? ownPoint : otherPoint) + "점" : "실패 · 콤보 초기화",base+185,270,23,hit ? GREEN : INK);
        }
        // 성공 구간과 현재 커서를 함께 표시해 색을 구분하지 않아도 조작할 수 있다.
        int gx=80, gy=377, gw=600;
        g.setColor(new Color(255,255,255,230));g.fillRoundRect(gx,gy,gw,14,14,14);
        int min = BasketballRules.min(difficultyCombo), max = BasketballRules.max(difficultyCombo);
        g.setColor(GREEN);g.fillRect(gx+gw*min/100,gy,gw*(max-min+1)/100,14);
        int value = revealed || shotLocked ? ownGauge : active ? gauge() : 0;
        int px=gx+gw*value/100;
        g.setColor(INK);g.fillPolygon(new int[]{px-6,px+6,px},new int[]{gy-10,gy-10,gy-2},3);
        text(g,min + "–" + max + " 구간 · 골인 +" + BasketballRules.points(difficultyCombo) + "점 · 속도 "
                + String.format(java.util.Locale.ROOT, "%.2f", 4000.0 / BasketballRules.cycleMs(difficultyCombo)) + "배 · 스페이스 키",380,412,13,INK);
    }
    private void hoopBack(Graphics2D g,int b) {
        g.setColor(new Color(126,151,178));g.fillRoundRect(b+304,110,9,205,6,6);
        g.setColor(Color.WHITE);g.fillRoundRect(b+246,87,80,68,8,8);
        g.setColor(BLUE);g.setStroke(new BasicStroke(3));g.drawRoundRect(b+246,87,80,68,8,8);
        g.drawRect(b+268,112,37,28);
        g.setColor(ORANGE);g.drawOval(b+247,141,55,12);
    }
    private void hoopFront(Graphics2D g,int b,double sway) {
        g.setColor(new Color(255,255,255,220));g.setStroke(new BasicStroke(2));
        for(int i=0;i<=5;i++) {
            int x=b+249+i*10;
            g.drawLine(x,149,(int)(b+259+i*6+sway),190);
        }
        g.drawLine(b+252,162,b+299,162);g.drawLine(b+256,177,b+295,177);
        g.setStroke(new BasicStroke(5,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(new Color(222,92,36));g.drawArc(b+247,141,55,12,180,180);
    }
    private void ball(Graphics2D g,double x,double y,double r,double angle) {
        Graphics2D b=(Graphics2D)g.create();b.translate(x,y);b.rotate(angle);
        b.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        if (basketballImage != null) {
            int size = (int)Math.round(r * 2 / .92);
            b.drawImage(basketballImage,-size/2,-size/2,size,size,null);
        } else {
            // 누락된 배포 리소스는 빈 공 대신 오류 표시로 식별한다.
            b.setColor(Color.RED); b.drawString("?", -4, 4);
        }
        b.dispose();
    }
    private void characters(Graphics2D g) {
        for(int side=0;side<2;side++) {
            int cx=side==0?185:575;
            String choice=side==0?ownChoice:otherChoice;
            long revealMs = revealed ? Math.max(0, (System.nanoTime()-revealAt)/1_000_000) : 0;
            g.setColor(new Color(30,89,145,20));g.fillOval(cx-90,305,180,18);
            int frame;
            if (game.equals("RPS")) frame = revealed ? MochiSprites.gesture(choice) : MochiSprites.IDLE;
            else frame = revealed ? MochiSprites.turnFrame(choice,revealMs,reducedMotion) : MochiSprites.FRONT;
            // 몸 전체를 회전시키지 않고, 얼굴 방향이 다른 실제 이미지 프레임을 보여준다.
            g.drawImage(MochiSprites.frame(frame),cx-128,82,256,240,null);
            if (game.equals("RPS")) {
                text(g,revealed?choiceName(choice):"선택을 숨기고 있어요",cx,345,17,INK);
            } else {
                if(revealed) {
                    int dir=choice.equals("LEFT")?-1:1;
                    g.setStroke(new BasicStroke(8,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setColor(BLUE);
                    int x=cx+dir*38;
                    g.drawLine(cx-dir*20,83,x,83);g.drawLine(x,83,x-dir*13,73);g.drawLine(x,83,x-dir*13,93);
                }
                text(g,revealed?choiceName(choice):"어느 쪽으로 움직일까요?",cx,345,17,INK);
            }
        }
        text(g,revealed?(ownPoint>otherPoint?"좋아요! 이번 라운드 승리":ownPoint<otherPoint?"다음 라운드에 도전해요":"이번 라운드는 무승부"):
                game.equals("CHAM")?"같은 방향이면 공격 성공 · 다른 방향이면 회피 성공":"가위, 바위, 보! 상대와 동시에 공개합니다",380,398,16,INK);
    }
    static String choiceName(String value) {return switch(value){case "LEFT"->"왼쪽";case "RIGHT"->"오른쪽";case "ROCK"->"바위";case "PAPER"->"보";case "SCISSORS"->"가위";default->value;};}
    private void text(Graphics2D g,String s,int x,int y,int size,Color color) {
        g.setFont(new Font(Font.DIALOG,Font.BOLD,size));g.setColor(color);
        g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);
    }
}
