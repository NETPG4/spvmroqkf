package kr.ac.moyeotalk.server.game;

/** 농구 게임의 진행 상태와 슛 결과를 관리하는 클래스 */
public class BasketballGame {

    public static final int MAX_SHOTS = 5;
    public static final int SUCCESS_MIN = 65;
    public static final int SUCCESS_MAX = 80;

    private int shots;
    private int score;
    private long startTime;

    // 새로운 게임을 시작한다.
    public BasketballGame() {
        shots = 0;
        score = 0;
        startTime = System.nanoTime();
    }

    // 경과 시간을 이용하여 현재 게이지 위치를 계산한다.
    public int getGauge() {

        long elapsed =
                (System.nanoTime() - startTime) / 1_000_000;

        int position = (int) ((elapsed % 4000) / 20);

        if (position > 100) {
            position = 200 - position;
        }

        return position;
    }

    // 슛을 실행하고 성공 여부를 판정한다.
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

    // 게임 종료 여부를 확인한다.
    public boolean isFinished() {
        return shots >= MAX_SHOTS;
    }

    // 현재 성공한 골 수를 반환한다.
    public int getScore() {
        return score;
    }

    // 남은 슛 횟수를 반환한다.
    public int getRemainingShots() {
        return MAX_SHOTS - shots;
    }

    // 한 번의 슛 결과를 저장한다.
    public record ShotResult(
            boolean success,
            int gauge,
            int score,
            int shots
    ) {
    }
}