package kr.ac.moyeotalk.server.game;

import kr.ac.moyeotalk.common.Message;
import kr.ac.moyeotalk.server.ClientHandler;
import kr.ac.moyeotalk.server.storage.PlayerDataStore;
import java.util.Properties;

import java.util.Map;
import java.util.WeakHashMap;

/** 미니게임과 보상 관련 요청을 처리하는 클래스 */
public class GameService {

    private final RockPaperScissorsGame rpsGame =
            new RockPaperScissorsGame();

    private final ChamChamChamGame chamGame =
            new ChamChamChamGame();

    private final GameRecord gameRecord;
    private final CoinService coinService;
    private final EmoticonService emoticonService;

    private final PlayerDataStore dataStore;
    // 기존 테스트 코드와의 호환성을 위한 생성자
    public GameService() {
        this(null);
    }

    // 영구 저장소를 사용하는 생성자
    public GameService(PlayerDataStore dataStore) {
        this.dataStore = dataStore;

        this.gameRecord = new GameRecord(dataStore);

        this.coinService = new CoinService(dataStore);

        this.emoticonService =
                new EmoticonService(coinService, dataStore);
    }

    // 채팅방에서 이모티콘을 보낼 때 구매 여부를 확인하려고 B가 꺼내 쓴다.
    public EmoticonService getEmoticonService() {
        return emoticonService;
    }

    private final Map<ClientHandler, BasketballGame> basketballGames =
            new WeakHashMap<>();

    // 클라이언트의 명령어에 따라 기능을 실행한다.
    public synchronized void handle(ClientHandler client, Message message) {

        basketballGames.keySet().removeIf(ClientHandler::isClosed);

        switch (message.command()) {

            case "GAME_LIST" -> {
                message.noArguments();
                client.send("/GAME_LIST RPS BASKETBALL CHAMCHAMCHAM");
            }

            case "GAME_RPS" -> playRps(client, message);

            case "GAME_CHAM" -> playCham(client, message);

            case "GAME_BASKET_START" -> {
                message.noArguments();
                startBasketball(client);
            }

            case "GAME_BASKET_STATUS" -> {
                message.noArguments();
                basketballStatus(client);
            }

            case "GAME_BASKET_SHOOT" -> {
                message.noArguments();
                shootBasketball(client);
            }

            case "GAME_BASKET_QUIT" -> {
                message.noArguments();
                quitBasketball(client);
            }

            case "GAME_RECORD" -> {
                message.noArguments();
                showRecords(client);
            }

            case "COIN_BALANCE" -> {
                message.noArguments();
                showBalance(client);
            }

            case "COIN_UPDATE" -> client.error(
                    "FORBIDDEN",
                    "코인은 서버에서만 변경할 수 있습니다"
            );

            case "EMOTICON_LIST" -> {
                message.noArguments();
                showEmoticonShop(client);
            }

            case "EMOTICON_BUY" -> buyEmoticon(client, message);

            case "EMOTICON_MY" -> {
                message.noArguments();
                showOwnedEmoticons(client);
            }

            default -> client.error(
                    "NOT_IMPLEMENTED",
                    "C 담당 기능 연결 예정"
            );
        }
    }

    // 가위바위보 요청을 처리한다.
    private void playRps(ClientHandler client, Message message) {

        String player = message.arguments().strip();

        if (!rpsGame.isValid(player)) {
            client.error(
                    "INVALID_CHOICE",
                    "ROCK, PAPER, SCISSORS 중 하나를 입력하세요"
            );
            return;
        }

        String computer = rpsGame.computerChoice();
        String result = rpsGame.judge(player, computer);

        client.send("/GAME_RESULT RPS "
                + player + " "
                + computer + " "
                + result);

        processStreak(client, "RPS", result, 10);
    }

    // 참참참 요청을 처리한다.
    private void playCham(ClientHandler client, Message message) {

        String player = message.arguments().strip();

        if (!chamGame.isValid(player)) {
            client.error(
                    "INVALID_DIRECTION",
                    "LEFT, RIGHT 중 하나를 입력하세요"
            );
            return;
        }

        String computer = chamGame.computerChoice();
        String result = chamGame.judge(player, computer);

        client.send("/GAME_RESULT CHAMCHAMCHAM "
                + player + " "
                + computer + " "
                + result);

        processStreak(client, "CHAMCHAMCHAM", result, 5);
    }

    // 연승 기록을 갱신하고 게임 보상을 지급한다.
    private void processStreak(
            ClientHandler client,
            String game,
            String result,
            int reward) {

        String userId = client.getUser().userId();

        int streak = gameRecord.updateStreak(
                userId, game, result);

        int earned = 0;

        if ("WIN".equals(result)) {
            earned += reward;
        }

        if (gameRecord.updateBest(userId, game, streak)) {

            earned += 5;

            client.send("/GAME_NEW_RECORD "
                    + game + " " + streak);
        }

        client.send("/GAME_STREAK "
                + game + " " + streak);

        if (earned > 0) {
            rewardCoins(client, earned);
        }
    }

    // 새로운 농구 게임을 시작한다.
    private void startBasketball(ClientHandler client) {

        if (basketballGames.containsKey(client)) {
            client.error(
                    "GAME_ALREADY_STARTED",
                    "이미 농구 게임이 진행 중입니다"
            );
            return;
        }

        basketballGames.put(client, new BasketballGame());

        client.send("/GAME_BASKET_READY 5 65 80 4000");
    }

    // 현재 농구 게임 상태를 조회한다.
    private void basketballStatus(ClientHandler client) {

        BasketballGame game = basketballGames.get(client);

        if (game == null) {
            client.error(
                    "GAME_NOT_STARTED",
                    "농구 게임을 먼저 시작하세요"
            );
            return;
        }

        client.send("/GAME_BASKET_STATUS "
                + game.getGauge() + " "
                + game.getScore() + " "
                + game.getRemainingShots());
    }

    // 농구 슛 요청을 처리한다.
    private void shootBasketball(ClientHandler client) {

        BasketballGame game = basketballGames.get(client);

        if (game == null) {
            client.error(
                    "GAME_NOT_STARTED",
                    "농구 게임을 먼저 시작하세요"
            );
            return;
        }

        BasketballGame.ShotResult result = game.shoot();

        String outcome = result.success() ? "HIT" : "MISS";

        client.send("/GAME_BASKET_RESULT "
                + outcome + " "
                + result.gauge() + " "
                + result.score() + " "
                + game.getRemainingShots());

        // 골인하면 코인을 지급한다.
        if (result.success()) {
            rewardCoins(client, 5);
        }

        // 다섯 번의 슛이 끝나면 최고 기록을 확인한다.
        if (game.isFinished()) {

            String userId = client.getUser().userId();

            client.send("/GAME_BASKET_END "
                    + game.getScore() + " "
                    + BasketballGame.MAX_SHOTS);

            if (gameRecord.updateBest(
                    userId, "BASKETBALL", game.getScore())) {

                client.send("/GAME_NEW_RECORD BASKETBALL "
                        + game.getScore());

                rewardCoins(client, 5);
            }

            basketballGames.remove(client);
        }
    }

    // 진행 중인 농구 게임을 중단한다.
    private void quitBasketball(ClientHandler client) {

        if (basketballGames.remove(client) == null) {
            client.error(
                    "GAME_NOT_STARTED",
                    "진행 중인 농구 게임이 없습니다"
            );
            return;
        }

        client.send("/GAME_BASKET_QUIT OK");
    }

    // 게임 결과에 따른 코인을 지급한다.
    private void rewardCoins(ClientHandler client, int amount) {

        String userId = client.getUser().userId();

        int balance = coinService.addCoins(userId, amount);

        client.send("/COIN_REWARD " + amount);
        client.send("/COIN_UPDATE " + balance);
    }

    // 사용자의 현재 코인 잔액을 조회한다.
    private void showBalance(ClientHandler client) {

        String userId = client.getUser().userId();

        client.send("/COIN_BALANCE "
                + coinService.getBalance(userId));
    }

    // 사용자의 게임별 최고 기록을 조회한다.
    private void showRecords(ClientHandler client) {

        String userId = client.getUser().userId();

        client.send("/GAME_RECORD RPS "
                + gameRecord.getBest(userId, "RPS")
                + " BASKETBALL "
                + gameRecord.getBest(userId, "BASKETBALL")
                + " CHAMCHAMCHAM "
                + gameRecord.getBest(userId, "CHAMCHAMCHAM"));
    }

    /** 완료한 5라운드 경기만 서버 코인과 기존 최고 기록에 반영한다. */

    /** 완료한 경기의 최고 기록과 코인 보상을 저장한다. */
    public synchronized int completeArena(
            ClientHandler client,
            String game,
            int score,
            int rewardUnits,
            String result) {

        String id = client.getUser().userId();

        String recordGame = game.equals("CHAM")
                ? "CHAMCHAMCHAM" : game;

        int record = game.equals("BASKETBALL")
                ? score
                : gameRecord.updateStreak(id, recordGame, result);

        int reward = rewardUnits * (game.equals("RPS") ? 10 : 5);

        // 기존 메모리 저장 방식 유지
        if (dataStore == null) {

            if (gameRecord.updateBest(id, recordGame, record)) {
                reward += 5;
            }

            if (reward > 0) {
                rewardCoins(client, reward);
            }

            showRecords(client);
            return reward;
        }

        // 최고 기록 갱신 여부 확인
        boolean newBest =
                record > gameRecord.getBest(id, recordGame);

        if (newBest) {
            reward += 5;
        }

        int balance;

        // 최고 기록과 코인을 하나의 저장 작업으로 처리
        synchronized (coinService) {

            balance = Math.addExact(
                    coinService.getBalance(id), reward);

            Properties updates = new Properties();

            if (newBest) {
                updates.setProperty(
                        id + "." + recordGame + ".best",
                        String.valueOf(record));
            }

            if (reward > 0) {
                updates.setProperty(
                        id + ".coins",
                        String.valueOf(balance));
            }

            if (!updates.isEmpty()) {
                dataStore.setAll(updates);
            }
        }

        // 저장 성공 후 클라이언트에 결과 전송
        if (reward > 0) {
            client.send("/COIN_REWARD " + reward);
            client.send("/COIN_UPDATE " + balance);
        }

        showRecords(client);

        return reward;
    }


    // 판매 중인 이모티콘 목록을 전송한다.
    private void showEmoticonShop(ClientHandler client) {

        client.send("/EMOTICON_LIST "
                + emoticonService.getShopList());
    }

    // 이모티콘 구매 요청을 처리한다.
    private void buyEmoticon(
            ClientHandler client, Message message) {

        String userId = client.getUser().userId();

        String emoticonId = message.arguments().strip();

        String result = emoticonService.buy(
                userId, emoticonId);

        switch (result) {

            case "OK" -> {

                client.send("/EMOTICON_BUY_OK "
                        + emoticonId);

                client.send("/COIN_UPDATE "
                        + coinService.getBalance(userId));

                showOwnedEmoticons(client);
            }

            case "NOT_FOUND" -> client.error(
                    "EMOTICON_NOT_FOUND",
                    "존재하지 않는 이모티콘입니다"
            );

            case "ALREADY_OWNED" -> client.error(
                    "ALREADY_OWNED",
                    "이미 구매한 이모티콘입니다"
            );

            case "NOT_ENOUGH_COINS" -> client.error(
                    "NOT_ENOUGH_COINS",
                    "코인이 부족합니다"
            );

            default -> client.error(
                    "PURCHASE_FAILED",
                    "이모티콘 구매에 실패했습니다"
            );
        }
    }

    // 사용자가 보유한 이모티콘 목록을 전송한다.
    private void showOwnedEmoticons(ClientHandler client) {

        String userId = client.getUser().userId();

        client.send("/EMOTICON_MY "
                + emoticonService.getOwnedList(userId));
    }
}