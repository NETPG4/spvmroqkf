package kr.ac.moyeotalk.client.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static kr.ac.moyeotalk.client.ui.PastelTheme.*;

/** 서버 경기를 보여주는 창. 타이머는 그림과 게이지만 갱신하고 승패를 만들지 않는다. */
public class GameStageDialog extends JDialog {
    private final String matchId, game, myId;
    private final Consumer<String> send;
    private final Runnable replay;
    final GameArenaPanel arena;
    private final JLabel status = new JLabel("경기를 준비하고 있습니다", SwingConstants.CENTER);
    private final JLabel roundLabel = new JLabel("5라운드 매치", SwingConstants.CENTER);
    private final JLabel countdown = new JLabel(" ", SwingConstants.CENTER);
    private final List<JButton> controls = new ArrayList<>();
    private final Timer frames, sync;
    private final JButton again = new JButton("한 판 더");
    private boolean ended, locked = true;

    public GameStageDialog(JFrame parent,String matchId,String game,String myId,String myName,
                           String opponentId,String opponentName,Consumer<String> send,Runnable replay) {
        super(parent, title(game), false);
        this.matchId=matchId;this.game=game;this.myId=myId;this.send=send;
        this.replay = replay;

        arena=new GameArenaPanel(game);arena.mine=myName;arena.opponent=opponentName;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);setLayout(new BorderLayout());
        getContentPane().setBackground(BG_MAIN);
        JPanel header=new JPanel(new BorderLayout(10,8));header.setBackground(BG_CARD);header.setBorder(new EmptyBorder(16,22,14,22));
        JLabel title=new JLabel(title(game));title.setFont(new Font(Font.DIALOG,Font.BOLD,23));title.setForeground(SKY_PRIMARY);
        header.add(title,BorderLayout.WEST);roundLabel.setFont(FONT_SUBTITLE);header.add(roundLabel,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);add(arena,BorderLayout.CENTER);
        JPanel bottom=new JPanel();bottom.setLayout(new BoxLayout(bottom,BoxLayout.Y_AXIS));bottom.setBackground(BG_CARD);bottom.setBorder(new EmptyBorder(12,16,12,16));
        status.setFont(new Font(Font.DIALOG,Font.BOLD,16));status.setAlignmentX(.5f);bottom.add(status);
        countdown.setFont(FONT_SMALL);countdown.setAlignmentX(.5f);bottom.add(countdown);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.CENTER,12,10));actions.setOpaque(false);
        if(game.equals("RPS")){addChoice(actions,"가위  [1]","SCISSORS","1");addChoice(actions,"바위  [2]","ROCK","2");addChoice(actions,"보  [3]","PAPER","3");}
        else if(game.equals("CHAM")){addChoice(actions,"← 왼쪽","LEFT","LEFT");addChoice(actions,"오른쪽 →","RIGHT","RIGHT");}
        else addChoice(actions,"슛!  [Space]","SHOOT","SPACE");
        bottom.add(actions);
        JPanel footer=new JPanel(new FlowLayout(FlowLayout.CENTER,12,0));footer.setOpaque(false);
        JCheckBox reduced = new JCheckBox("움직임 줄이기");
        reduced.setOpaque(false);
        reduced.setFocusable(false);

        reduced.addActionListener(e -> {
            arena.reducedMotion = reduced.isSelected();
            arena.repaint();
        });

        footer.add(reduced);
        again.setVisible(false);again.addActionListener(e->{dispose();replay.run();});footer.add(again);
        JButton leave = new JButton("나가기");
        leave.setFocusable(false);
        leave.addActionListener(e -> dispose());

        footer.add(leave);
        bottom.add(footer);
        add(bottom, BorderLayout.SOUTH);
        // 화면은 로컬 시계로 갱신하고 서버에서 주기적으로 받은 경과 시간으로 오차를 보정한다.
        frames=new Timer(16,e->{arena.repaint();if(arena.active&&!arena.revealed)countdown.setText("선택 시간 "+Math.max(0,20-arena.elapsed()/1000)+"초 · "+(locked?"상대 선택 대기 중":"지금 선택하세요"));});
        sync=new Timer(500,e->{if(!ended&&arena.active&&!arena.revealed)send.accept("/ARENA_SYNC "+matchId);});
        addWindowListener(new WindowAdapter(){@Override public void windowClosed(WindowEvent e){frames.stop();sync.stop();if(!ended)send.accept("/ARENA_LEAVE "+matchId);}});
        setMinimumSize(new Dimension(700,620));setSize(800,680);setLocationRelativeTo(parent);frames.start();sync.start();setControls(false);
    }
        private void addChoice(JPanel panel, String label,
                String choice, String key) {

            RoundedButton button = new RoundedButton(
                    label, 14, SKY_PRIMARY, SKY_DEEP, Color.WHITE);

            button.setPreferredSize(new Dimension(170, 44));
            button.setFocusable(false);

            button.addActionListener(e -> move(choice));

            panel.add(button);
            controls.add(button);

            getRootPane()
                    .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .put(KeyStroke.getKeyStroke(key), choice);

            getRootPane()
                    .getActionMap()
                    .put(choice, new AbstractAction() {
                        @Override
                        public void actionPerformed(ActionEvent e) {
                            move(choice);
                        }
                    });
        }

    private void move(String choice) {
        if(ended||locked||!arena.active||arena.revealed)return;
        if (game.equals("BASKETBALL")) { arena.ownGauge=arena.gauge(); arena.shotLocked=true; }
        locked=true;setControls(false);status.setText("선택 완료! 상대와 함께 결과를 공개합니다");
        send.accept("/ARENA_MOVE "+matchId+" "+arena.round+" "+choice);
    }
    private void setControls(boolean enabled){for(JButton b:controls)b.setEnabled(enabled);}
    public void receive(String command,String[] f) {
        if(f.length==0||!f[0].equals(matchId))return;
        switch(command){
            case "ARENA_ROUND" -> {
                arena.round=Integer.parseInt(f[1]);arena.revealed=false;arena.shotLocked=false;arena.active=true;arena.sync(Long.parseLong(f[3]));locked=false;
                arena.ownCombo = f.length > 4 ? Integer.parseInt(f[4]) : 0;
                arena.otherCombo = f.length > 5 ? Integer.parseInt(f[5]) : 0;
                // 결과에 포함된 새 콤보가 이번 슛의 성공 구간을 바꾸지 않도록 시작 시점의 값을 따로 둔다.
                arena.difficultyCombo = arena.ownCombo;
                roundLabel.setText("ROUND "+arena.round+" / 5");setControls(true);
                status.setText(game.equals("CHAM")?(f[2].equals(myId)?"공격! 상대가 고개 돌릴 방향을 찍으세요":"수비! 상대의 손을 피해 고개를 돌리세요"):
                    game.equals("BASKETBALL")?"연속 골인으로 고득점! 성공할수록 구간이 좁아지고 빨라집니다":"상대의 선택을 예상해 보세요");
            }
            case "ARENA_STATE" -> {if(Integer.parseInt(f[1])==arena.round&&!arena.revealed)arena.sync(Long.parseLong(f[2]));}
            case "ARENA_LOCKED" -> {locked=true;setControls(false);}
            case "ARENA_RESULT" -> {
                if(Integer.parseInt(f[1])!=arena.round)return;
                arena.ownChoice=f[2];arena.otherChoice=f[3];arena.ownScore=Integer.parseInt(f[4]);arena.otherScore=Integer.parseInt(f[5]);
                arena.ownPoint=Integer.parseInt(f[6]);arena.otherPoint=Integer.parseInt(f[7]);arena.ownGauge=Integer.parseInt(f[8]);
                arena.ownCombo = f.length > 10 ? Integer.parseInt(f[10]) : 0;
                arena.otherCombo = f.length > 11 ? Integer.parseInt(f[11]) : 0;
                arena.revealed=true;arena.revealAt=System.nanoTime();locked=true;setControls(false);
                status.setText(game.equals("BASKETBALL")?"슛! 공의 궤적을 확인하세요":arena.ownPoint>arena.otherPoint?"이번 라운드 승리!":arena.ownPoint<arena.otherPoint?"이번 라운드는 상대 승리":"무승부!");
                countdown.setText(arena.round==5?"최종 결과 집계 중":"잠시 후 다음 라운드");
            }
            case "ARENA_END" -> {

                if (ended) return;

                ended = true;
                locked = true;
                arena.active = false;

                sync.stop();
                frames.stop();

                setControls(false);
                again.setVisible(false);

                String outcome = f[1];
                int myScore = Integer.parseInt(f[2]);
                int opponentScore = Integer.parseInt(f[3]);
                int reward = Integer.parseInt(f[4]);

                status.setText("경기 종료");
                countdown.setText("최종 결과가 집계되었습니다.");
                roundLabel.setText("최종 결과");

                SwingUtilities.invokeLater(() -> {

                    if (!isDisplayable()) return;

                    boolean playAgain = GameResultDialog.showResult(
                            this,
                            game,
                            outcome,
                            arena.mine,
                            arena.opponent,
                            myScore,
                            opponentScore,
                            reward
                    );

                    dispose();

                    if (playAgain) {
                        replay.run();
                    }
                });
            }
            case "ARENA_CLOSED" -> disconnected(switch(f[1]){case "TIMEOUT"->"대기 시간이 지나 경기가 종료됐습니다";case "DISCONNECTED"->"상대방의 연결이 끊겼습니다";default->"초대가 거절되었거나 상대가 나갔습니다";});
        }
        arena.repaint();
    }
    public void disconnected(String message){ended=true;locked=true;arena.active=false;sync.stop();frames.stop();setControls(false);status.setText(message);countdown.setText("중단된 경기는 코인을 지급하지 않습니다");}
    public String matchId(){return matchId;}
    public static String title(String code){return switch(code){case "RPS"->"가위바위보 아레나";case "CHAM"->"모찌와 참참참";default->"버저비터 · 자유투 대결";};}
}
