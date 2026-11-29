package kr.ac.moyeotalk.server.game;

import java.util.HashMap;
import java.util.Map;

/** 사용자별 코인 잔액과 지급 및 차감을 관리하는 클래스 */
public class CoinService {

    private final Map<String, Integer> balances = new HashMap<>();

    // 사용자의 현재 코인 잔액을 반환한다.
    public synchronized int getBalance(String userId) {
        return balances.getOrDefault(userId, 0);
    }

    // 게임 보상으로 코인을 지급한다.
    public synchronized int addCoins(String userId, int amount) {

        if (amount <= 0) {
            throw new IllegalArgumentException("잘못된 지급 금액입니다");
        }

        int balance = getBalance(userId) + amount;

        balances.put(userId, balance);

        return balance;
    }

    // 코인이 충분한 경우에만 차감한다.
    public synchronized boolean spendCoins(
            String userId, int amount) {

        if (amount <= 0) {
            return false;
        }

        int balance = getBalance(userId);

        if (balance < amount) {
            return false;
        }

        balances.put(userId, balance - amount);

        return true;
    }
}
