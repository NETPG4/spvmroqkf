package kr.ac.moyeotalk.server.game;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 게임 연승과 최고 기록을 관리하는 클래스 */
public class GameRecord {

    private final Map<String, Integer> streaks = new HashMap<>();
    private final Map<String, Integer> bestRecords = new HashMap<>();

    // 사용자와 게임 종류를 구분하는 키를 생성한다.
    private String key(String userId, String game) {
        return userId + ":" + game;
    }

    // 승리, 패배, 무승부에 따라 연승 횟수를 변경한다.
    public synchronized int updateStreak(
            String userId, String game, String result) {

        String key = key(userId, game);
        int streak = streaks.getOrDefault(key, 0);

        if ("WIN".equals(result)) {
            streak++;
        } else if ("LOSE".equals(result)) {
            streak = 0;
        }

        streaks.put(key, streak);

        return streak;
    }

    // 기존 최고 기록보다 높은 경우에만 갱신한다.
    public synchronized boolean updateBest(
            String userId, String game, int score) {

        String key = key(userId, game);
        int best = bestRecords.getOrDefault(key, 0);

        if (score > best) {
            bestRecords.put(key, score);
            return true;
        }

        return false;
    }

    // 개인 최고 기록을 조회한다.
    public synchronized int getBest(String userId, String game) {
        return bestRecords.getOrDefault(key(userId, game), 0);
    }
}
