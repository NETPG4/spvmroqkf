package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.server.storage.PlayerDataStore;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 게임 연승과 최고 기록을 관리하는 클래스 */
public class GameRecord {

    private final Map<String, Integer> streaks = new HashMap<>();
    private final Map<String, Integer> bestRecords = new HashMap<>();

    private final PlayerDataStore dataStore;

    // 기존 테스트 코드와의 호환성을 위한 생성자
    public GameRecord() {
        this(null);
    }

    // 영구 저장소를 사용하는 생성자
    public GameRecord(PlayerDataStore dataStore) {
        this.dataStore = dataStore;
    }

    // 사용자와 게임 종류를 구분하는 키 생성
    private String key(String userId, String game) {
        return userId + ":" + game;
    }

    // 최고 기록 저장용 키 생성
    private String bestKey(String userId, String game) {
        return userId + "." + game + ".best";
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

    // 개인 최고 기록을 조회한다.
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