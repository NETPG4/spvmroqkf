package kr.ac.moyeotalk.server.game;

import java.util.concurrent.ThreadLocalRandom;

/** 참참참 게임의 방향 선택과 결과를 판정하는 클래스 */
public class ChamChamChamGame {

    private static final String[] DIRECTIONS = {
            "LEFT", "RIGHT"
    };

    public String computerChoice() {
        int index = ThreadLocalRandom.current().nextInt(2);
        return DIRECTIONS[index];
    }

    public boolean isValid(String direction) {
        return "LEFT".equals(direction)
                || "RIGHT".equals(direction);
    }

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