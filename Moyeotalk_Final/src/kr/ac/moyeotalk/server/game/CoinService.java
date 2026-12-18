package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.server.storage.PlayerDataStore;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 코인 잔액과 지급 및 차감을 관리하는 클래스 */
public class CoinService {

    private final Map<String, Integer> balances = new HashMap<>();
    private final PlayerDataStore dataStore;

    // 기존 테스트 코드와의 호환성을 위한 생성자
    public CoinService() {
        this(null);
    }

    // 영구 저장소를 사용하는 생성자
    public CoinService(PlayerDataStore dataStore) {
        this.dataStore = dataStore;
    }

    // 사용자별 코인 저장 키 생성
    private String getKey(String userId) {
        return userId + ".coins";
    }

    // 사용자의 현재 코인 잔액 조회
    public synchronized int getBalance(String userId) {

        if (dataStore != null) {
            return dataStore.getInt(getKey(userId), 0);
        }

        return balances.getOrDefault(userId, 0);
    }

    // 변경된 코인 잔액 저장
    private void saveBalance(String userId, int balance) {

        if (dataStore != null) {
            dataStore.setInt(getKey(userId), balance);
        } else {
            balances.put(userId, balance);
        }
    }

    // 게임 보상으로 코인 지급
    public synchronized int addCoins(String userId, int amount) {

        if (amount <= 0) {
            throw new IllegalArgumentException(
                    "잘못된 지급 금액입니다");
        }

        int balance = Math.addExact(getBalance(userId), amount);

        saveBalance(userId, balance);

        return balance;
    }

    // 코인이 충분한 경우에만 차감
    public synchronized boolean spendCoins(
            String userId, int amount) {

        if (amount <= 0) {
            return false;
        }

        int balance = getBalance(userId);

        if (balance < amount) {
            return false;
        }

        saveBalance(userId, balance - amount);

        return true;
    }
}