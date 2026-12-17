
package kr.ac.moyeotalk.server.storage;

import kr.ac.moyeotalk.server.game.CoinService;
import kr.ac.moyeotalk.server.game.GameRecord;
import kr.ac.moyeotalk.server.game.EmoticonService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.io.UncheckedIOException;

/** 사용자 데이터 영구 저장 및 복구 자동 테스트 */
public class PlayerDataStoreTest {

    public static void main(String[] args) throws Exception {

        // 실제 사용자 데이터와 분리된 임시 테스트 폴더
        Path directory = Files.createTempDirectory("moyeotalk-test-");
        Path file = directory.resolve("players.properties");

        String userId = "test_user";

        try {

            PlayerDataStore store = new PlayerDataStore(file);

            CoinService coins = new CoinService(store);
            GameRecord records = new GameRecord(store);
            EmoticonService emoticons =
                    new EmoticonService(coins, store);

            // 1. 코인 지급 테스트
            coins.addCoins(userId, 100);

            check(coins.getBalance(userId) == 100,
                    "코인 지급");

            // 2. 최고 기록 저장 테스트
            records.updateBest(userId, "BASKETBALL", 30);

            check(records.getBest(userId, "BASKETBALL") == 30,
                    "최고 기록 저장");

            // 3. 이모티콘 구매 테스트
            check("OK".equals(emoticons.buy(userId, "E01")),
                    "이모티콘 구매");

            check(coins.getBalance(userId) == 70,
                    "구매 후 코인 차감");

            // 4. 중복 구매 방지 테스트
            check("ALREADY_OWNED".equals(
                    emoticons.buy(userId, "E01")),
                    "이모티콘 중복 구매 방지");

            check(coins.getBalance(userId) == 70,
                    "중복 구매 시 잔액 유지");

            // 5. 여러 데이터 동시 저장 테스트
            Properties updates = new Properties();

            updates.setProperty(userId + ".coins", "90");
            updates.setProperty(
                    userId + ".RPS.best", "3");

            store.setAll(updates);

            check(coins.getBalance(userId) == 90
                            && records.getBest(userId, "RPS") == 3,
                    "코인과 최고 기록 동시 저장");

            // 6. 저장소를 새로 생성하여 재시작 상황 재현
            PlayerDataStore restored =
                    new PlayerDataStore(file);

            CoinService restoredCoins =
                    new CoinService(restored);

            GameRecord restoredRecords =
                    new GameRecord(restored);

            EmoticonService restoredEmoticons =
                    new EmoticonService(restoredCoins, restored);

            check(restoredCoins.getBalance(userId) == 90,
                    "재시작 후 코인 복구");

            check(restoredRecords.getBest(
                    userId, "BASKETBALL") == 30,
                    "재시작 후 농구 최고 기록 복구");

            check(restoredRecords.getBest(
                    userId, "RPS") == 3,
                    "재시작 후 가위바위보 최고 기록 복구");

            check(restoredEmoticons.getOwnedList(userId)
                            .contains("E01"),
                    "재시작 후 이모티콘 복구");

            // 7. 사용자별 데이터 분리 테스트
            check(restoredCoins.getBalance("other_user") == 0,
                    "사용자별 코인 분리");

            check(restoredRecords.getBest(
                    "other_user", "BASKETBALL") == 0,
                    "사용자별 기록 분리");

            // 8. 의도적인 저장 실패 및 변경 취소 테스트
            Path blocked = directory.resolve("blocked");

            Files.createDirectory(blocked);

            Path blockedFile =
                    blocked.resolve("players.properties");

            PlayerDataStore failureStore =
                    new PlayerDataStore(blockedFile);

            failureStore.setInt("coins", 100);
            failureStore.setInt("best", 10);

            // 저장 경로를 사용할 수 없는 상태로 변경
            Files.delete(blockedFile);
            Files.delete(blocked);
            Files.createFile(blocked);

            try {

                Properties failedUpdates = new Properties();

                failedUpdates.setProperty("coins", "200");
                failedUpdates.setProperty("best", "20");

                failureStore.setAll(failedUpdates);

                throw new AssertionError(
                        "저장 실패가 발생해야 합니다.");

            } catch (UncheckedIOException expected) {

                check(failureStore.getInt("coins", 0) == 100,
                        "저장 실패 후 코인 변경 취소");

                check(failureStore.getInt("best", 0) == 10,
                        "저장 실패 후 최고 기록 변경 취소");
            }

            System.out.println();
            System.out.println("==============================");
            System.out.println("모든 영구 저장 테스트 통과!");
            System.out.println("==============================");

        } finally {

            // 테스트에 사용한 임시 파일 제거
            try (var paths = Files.walk(directory)) {

                for (Path path : paths.sorted(
                        java.util.Comparator.reverseOrder()).toList()) {

                    Files.deleteIfExists(path);
                }
            }
        }
    }

    /** 테스트 결과 확인 */
    private static void check(boolean condition, String name) {

        if (!condition) {
            throw new AssertionError("[FAIL] " + name);
        }

        System.out.println("[PASS] " + name);
    }
}
