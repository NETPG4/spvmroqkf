package kr.ac.moyeotalk.server.game;

/** 농구 게임의 진행 상태와 슛 결과를 관리하는 클래스 */
public class BasketballGame {

    public static final int MAX_SHOTS = 5;
    public static final int SUCCESS_MIN = 65;
    public static final int SUCCESS_MAX = 80;

    private int shots;
    private int score;
    private long startTime;

    public BasketballGame() {
        shots = 0;
        score = 0;
        startTime = System.nanoTime();
    }

    // 한 주기 4초를 20밀리초씩 나누고 후반부에는 게이지가 100에서 0으로 돌아오게 한다.
    public int getGauge() {

        long elapsed =
                (System.nanoTime() - startTime) / 1_000_000;

        int position = (int) ((elapsed % 4000) / 20);

        if (position > 100) {
            position = 200 - position;
        }

        return position;
    }

    public ShotResult shoot() {

        if (isFinished()) {
            throw new IllegalStateException("게임이 종료되었습니다");
        }

        int gauge = getGauge();

        boolean success =
                gauge >= SUCCESS_MIN && gauge <= SUCCESS_MAX;

        shots++;

        if (success) {
            score++;
        }

        return new ShotResult(success, gauge, score, shots);
    }

    public boolean isFinished() {
        return shots >= MAX_SHOTS;
    }

    public int getScore() {
        return score;
    }

    public int getRemainingShots() {
        return MAX_SHOTS - shots;
    }

    public record ShotResult(
            boolean success,
            int gauge,
            int score,
            int shots
    ) {
    }
}