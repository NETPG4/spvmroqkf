package kr.ac.moyeotalk.server.game;

import java.util.concurrent.ThreadLocalRandom;

/** 가위바위보의 선택과 승패를 판정하는 클래스 */
public class RockPaperScissorsGame {

    private static final String[] CHOICES = {
            "ROCK", "PAPER", "SCISSORS"
    };

    public String computerChoice() {
        int index = ThreadLocalRandom.current().nextInt(3);
        return CHOICES[index];
    }

    public boolean isValid(String choice) {
        return "ROCK".equals(choice)
                || "PAPER".equals(choice)
                || "SCISSORS".equals(choice);
    }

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