package kr.ac.moyeotalk.server.game;

import java.util.concurrent.ThreadLocalRandom;

/** 참참참 게임의 방향 선택과 결과를 판정하는 클래스 */
public class ChamChamChamGame {

    private static final String[] DIRECTIONS = {
            "LEFT", "RIGHT"
    };

    // 컴퓨터가 무작위로 방향을 선택한다.
    public String computerChoice() {
        int index = ThreadLocalRandom.current().nextInt(2);
        return DIRECTIONS[index];
    }

    // 사용자의 입력값이 올바른지 검사한다.
    public boolean isValid(String direction) {
        return "LEFT".equals(direction)
                || "RIGHT".equals(direction);
    }

    // 사용자와 컴퓨터의 방향을 비교한다.
    public String judge(String player, String computer) {

        if (!isValid(player) || !isValid(computer)) {
            throw new IllegalArgumentException("잘못된 방향입니다");
        }

        if (player.equals(computer)) {
            return "LOSE";
        }

        return "WIN";
    }
}