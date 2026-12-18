package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.server.storage.PlayerDataStore;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.Properties;

/** 이모티콘 상점과 사용자별 구매 목록을 관리하는 클래스 */
public class EmoticonService {

    private final CoinService coinService;
    private final PlayerDataStore dataStore;

    private final Map<String, Emoticon> shop =
            new LinkedHashMap<>();

    private final Map<String, Set<String>> ownedEmoticons =
            new HashMap<>();

    // 기존 코드와의 호환성을 위한 생성자
    public EmoticonService(CoinService coinService) {
        this(coinService, null);
    }

    // 영구 저장소를 사용하는 생성자
    public EmoticonService(
            CoinService coinService,
            PlayerDataStore dataStore) {

        this.coinService = coinService;
        this.dataStore = dataStore;

        register("E01", "웃음", "😀", 30);
        register("E02", "눈물", "😭", 30);
        register("E03", "분노", "😡", 50);
        register("E04", "하트", "❤️", 50);
        register("E05", "축하", "🎉", 80);
        register("E06", "왕관", "👑", 100);
    }

    // 이모티콘 상품 등록
    private void register(
            String id, String name,
            String symbol, int price) {

        shop.put(id, new Emoticon(
                id, name, symbol, price));
    }

    // 사용자별 이모티콘 저장 키 생성
    private String ownedKey(String userId) {
        return userId + ".emoticons";
    }

    // 사용자의 보유 이모티콘 불러오기
    private Set<String> getOwned(String userId) {

        if (dataStore == null) {

            return ownedEmoticons.computeIfAbsent(
                    userId,
                    key -> new LinkedHashSet<>());
        }

        Set<String> owned = new LinkedHashSet<>();

        String saved = dataStore.getString(
                ownedKey(userId), "");

        if (!saved.isBlank()) {

            for (String id : saved.split(",")) {

                if (shop.containsKey(id)) {
                    owned.add(id);
                }
            }
        }

        return owned;
    }

    // 판매 중인 이모티콘 목록 반환
    public synchronized String getShopList() {

        StringBuilder result = new StringBuilder();

        result.append(shop.size());

        for (Emoticon emoticon : shop.values()) {

            result.append(" ")
                    .append(emoticon.id())
                    .append(" ")
                    .append(emoticon.name())
                    .append(" ")
                    .append(emoticon.symbol())
                    .append(" ")
                    .append(emoticon.price());
        }

        return result.toString();
    }

    // 이모티콘 보유 여부 확인
    public synchronized boolean owns(
            String userId, String emoticonId) {

        return getOwned(userId).contains(emoticonId);
    }

    // 이모티콘 구매 요청 처리
    public synchronized String buy(
            String userId, String emoticonId) {

        Emoticon emoticon = shop.get(emoticonId);

        if (emoticon == null) {
            return "NOT_FOUND";
        }

        Set<String> owned = getOwned(userId);

        if (owned.contains(emoticonId)) {
            return "ALREADY_OWNED";
        }

        // 기존 메모리 저장 방식
        if (dataStore == null) {

            if (!coinService.spendCoins(
                    userId, emoticon.price())) {

                return "NOT_ENOUGH_COINS";
            }

            owned.add(emoticonId);

            return "OK";
        }

        // 코인 차감과 구매 목록을 함께 저장
        synchronized (coinService) {

            int balance =
                    coinService.getBalance(userId);

            if (balance < emoticon.price()) {
                return "NOT_ENOUGH_COINS";
            }

            owned.add(emoticonId);

            Properties updates = new Properties();

            updates.setProperty(
                    userId + ".coins",
                    String.valueOf(
                            balance - emoticon.price()));

            updates.setProperty(
                    ownedKey(userId),
                    String.join(",", owned));

            dataStore.setAll(updates);
        }

        return "OK";
    }

    // 보유 이모티콘 목록 반환
    public synchronized String getOwnedList(
            String userId) {

        Set<String> owned = getOwned(userId);

        if (owned.isEmpty()) {
            return "0";
        }

        StringBuilder result = new StringBuilder();

        result.append(owned.size());

        for (String id : owned) {

            Emoticon emoticon = shop.get(id);

            result.append(" ")
                    .append(emoticon.id())
                    .append(" ")
                    .append(emoticon.name())
                    .append(" ")
                    .append(emoticon.symbol());
        }

        return result.toString();
    }

    // 이모티콘 정보 반환
    public synchronized Emoticon getEmoticon(
            String id) {

        return shop.get(id);
    }

    // 이모티콘 기본 정보
    public record Emoticon(
            String id,
            String name,
            String symbol,
            int price
    ) {
    }
}