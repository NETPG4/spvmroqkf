package kr.ac.moyeotalk.server.game;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 이모티콘 상점과 사용자별 구매 목록을 관리하는 클래스 */
public class EmoticonService {

    private final CoinService coinService;

    private final Map<String, Emoticon> shop =
            new LinkedHashMap<>();

    private final Map<String, Set<String>> ownedEmoticons =
            new HashMap<>();

    // 이모티콘 정보와 가격을 등록한다.
    public EmoticonService(CoinService coinService) {

        this.coinService = coinService;

        register("E01", "웃음", "😀", 30);
        register("E02", "눈물", "😭", 30);
        register("E03", "분노", "😡", 50);
        register("E04", "하트", "❤️", 50);
        register("E05", "축하", "🎉", 80);
        register("E06", "왕관", "👑", 100);
    }

    // 상점에 새로운 이모티콘을 등록한다.
    private void register(
            String id, String name, String symbol, int price) {

        shop.put(id, new Emoticon(id, name, symbol, price));
    }

    // 판매 중인 이모티콘 목록을 반환한다.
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

    // 사용자가 이모티콘을 보유하고 있는지 확인한다.
    public synchronized boolean owns(
            String userId, String emoticonId) {

        Set<String> owned = ownedEmoticons.get(userId);

        return owned != null && owned.contains(emoticonId);
    }

    // 이모티콘 구매 요청을 처리한다.
    public synchronized String buy(
            String userId, String emoticonId) {

        Emoticon emoticon = shop.get(emoticonId);

        // 존재하지 않는 상품인지 검사한다.
        if (emoticon == null) {
            return "NOT_FOUND";
        }

        // 이미 구매한 상품인지 검사한다.
        if (owns(userId, emoticonId)) {
            return "ALREADY_OWNED";
        }

        // 코인이 충분한 경우에만 차감한다.
        if (!coinService.spendCoins(
                userId, emoticon.price())) {

            return "NOT_ENOUGH_COINS";
        }

        // 구매한 이모티콘을 보유 목록에 추가한다.
        ownedEmoticons
                .computeIfAbsent(
                        userId, key -> new LinkedHashSet<>())
                .add(emoticonId);

        return "OK";
    }

    // 사용자가 보유한 이모티콘 목록을 반환한다.
    public synchronized String getOwnedList(String userId) {

        Set<String> owned = ownedEmoticons.get(userId);

        if (owned == null || owned.isEmpty()) {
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

    // 이모티콘 정보를 반환한다.
    public synchronized Emoticon getEmoticon(String id) {
        return shop.get(id);
    }

    // 이모티콘의 기본 정보를 저장한다.
    public record Emoticon(
            String id,
            String name,
            String symbol,
            int price
    ) {
    }
}
