package kr.ac.moyeotalk.server.game;

import java.util.concurrent.ThreadLocalRandom;

/** 가위바위보의 선택과 승패를 판정하는 클래스 */
public class RockPaperScissorsGame {

    private static final String[] CHOICES = {
            "ROCK", "PAPER", "SCISSORS"
    };

    // 서버가 무작위로 가위, 바위, 보 중 하나를 선택한다.
    public String computerChoice() {
        int index = ThreadLocalRandom.current().nextInt(3);
        return CHOICES[index];
    }

    // 사용자가 올바른 값을 입력했는지 검사한다.
    public boolean isValid(String choice) {
        return "ROCK".equals(choice)
                || "PAPER".equals(choice)
                || "SCISSORS".equals(choice);
    }

    // 사용자의 선택과 컴퓨터의 선택을 비교한다.
    public String judge(String player, String computer) {

        if (!isValid(player) || !isValid(computer)) {
            throw new IllegalArgumentException("잘못된 선택입니다");
        }

        if (player.equals(computer)) {
            return "DRAW";
        }

        if ((player.equals("ROCK") && computer.equals("SCISSORS"))
                || (player.equals("PAPER") && computer.equals("ROCK"))
                || (player.equals("SCISSORS") && computer.equals("PAPER"))) {
            return "WIN";
        }

        return "LOSE";
    }
}