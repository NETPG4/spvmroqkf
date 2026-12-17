package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.server.storage.PlayerDataStore;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 코인 잔액과 지급 및 차감을 관리하는 클래스 */
public class CoinService {

    private final Map<String, Integer> balances = new HashMap<>();
    private final PlayerDataStore dataStore;

    public CoinService() {
        this(null);
    }

    public CoinService(PlayerDataStore dataStore) {
        this.dataStore = dataStore;
    }

    static String balanceKey(String userId) {
        return userId + ".coins";
    }

    public synchronized int getBalance(String userId) {

        if (dataStore != null) {
            return dataStore.getInt(balanceKey(userId), 0);
        }

        return balances.getOrDefault(userId, 0);
    }

    private void saveBalance(String userId, int balance) {

        if (dataStore != null) {
            dataStore.setInt(balanceKey(userId), balance);
        } else {
            balances.put(userId, balance);
        }
    }

    public synchronized int addCoins(String userId, int amount) {

        if (amount <= 0) {
            throw new IllegalArgumentException(
                    "잘못된 지급 금액입니다");
        }

        int balance = Math.addExact(getBalance(userId), amount);

        saveBalance(userId, balance);

        return balance;
    }

    // 잔액 검사와 차감을 같은 잠금 안에서 처리해 중복 지출을 막는다.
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