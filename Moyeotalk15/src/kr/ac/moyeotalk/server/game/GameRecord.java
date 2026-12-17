package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.server.storage.PlayerDataStore;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 게임 연승과 최고 기록을 관리하는 클래스 */
public class GameRecord {

    private final Map<String, Integer> streaks = new HashMap<>();
    private final Map<String, Integer> bestRecords = new HashMap<>();

    private final PlayerDataStore dataStore;

    // 저장소를 생략하면 최고 기록도 서버가 실행되는 동안만 유지한다.
    public GameRecord() {
        this(null);
    }

    public GameRecord(PlayerDataStore dataStore) {
        this.dataStore = dataStore;
    }

    private String key(String userId, String game) {
        return userId + ":" + game;
    }

    static String bestKey(String userId, String game) {
        return userId + "." + game + ".best";
    }

    // 무승부는 현재 연승을 유지하고 패배한 경우에만 연승을 초기화한다.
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

    public synchronized boolean updateBest(
            String userId, String game, int score) {

        int best = getBest(userId, game);

        if (score > best) {

            if (dataStore != null) {

                dataStore.setInt(
                        bestKey(userId, game), score);

            } else {

                bestRecords.put(
                        key(userId, game), score);
            }

            return true;
        }

        return false;
    }

    public synchronized int getBest(
            String userId, String game) {

        if (dataStore != null) {

            return dataStore.getInt(
                    bestKey(userId, game), 0);
        }

        return bestRecords.getOrDefault(
                key(userId, game), 0);
    }
}