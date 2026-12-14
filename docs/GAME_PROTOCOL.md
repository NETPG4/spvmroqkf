# 게임 통신 규격

모든 메시지는 기존 UTF-8 한 줄 프로토콜을 사용한다. 게임 코드는 `RPS`, `CHAM`, `BASKETBALL`이다. `id`는 서버가 만드는 경기 UUID다. 클라이언트가 전송하는 점수·보상은 사용하지 않는다.

## 클라이언트 → 서버

| 형식 | 의미 |
|---|---|
| `/ARENA_OPEN game target` | target은 접속 사용자 ID 또는 BOT. 두 참여자 모두 다른 경기·초대에 참여 중이면 안 된다. |
| `/ARENA_ACCEPT id` | 초대받은 사용자만 수락할 수 있다. |
| `/ARENA_LEAVE id` | 초대 거절·취소 또는 경기 중단. 종료 후 중복 요청은 무시한다. |
| `/ARENA_MOVE id round choice` | 현재 라운드에 한 번 선택. RPS는 ROCK/PAPER/SCISSORS, CHAM은 LEFT/RIGHT, 농구는 SHOOT. |
| `/ARENA_SYNC id` | 표시용 게이지 시각 조회. 종료 후 늦게 도착한 요청은 무시한다. |

예: `/ARENA_OPEN BASKETBALL user2`, `/ARENA_MOVE 경기UUID 1 SHOOT`.

## 서버 → 클라이언트

| 형식 | 수신 처리 |
|---|---|
| `/ARENA_PENDING id game opponentNickname` | 초대한 사람에게 30초 대기 창 표시. |
| `/ARENA_INVITE id game senderId senderNickname` | 상대에게 수락·거절 창 표시. |
| `/ARENA_START id game opponentId opponentNickname` | 경기 창을 연다. 봇의 ID는 BOT, 이름은 모찌. |
| `/ARENA_ROUND id round attackerId elapsedMs ownCombo otherCombo` | 입력을 허용하고 타이머를 시작한다. round는 1~5. attackerId는 참참참의 공격자. combo는 해당 슛 이전의 연속 골인 횟수이며 각 수신자 기준으로 전송한다. |
| `/ARENA_STATE id round elapsedMs` | 서버의 해당 라운드 경과 시간을 기준으로 게이지 표시 시각을 보정한다. |
| `/ARENA_LOCKED id round` | 자신의 선택이 확정됐다. 양쪽 선택 전에는 상대 선택을 공개하지 않는다. |
| `/ARENA_RESULT id round ownChoice otherChoice ownScore otherScore ownPoint otherPoint ownGauge otherGauge ownCombo otherCombo` | 각 수신자 기준 선택·누적 점수·이번 라운드 득점을 표시한다. 농구 게이지는 서버 판정 값이며 다른 게임에서는 0. combo는 이번 슛 결과까지 반영한 값이며 실패하면 0이다. |
| `/ARENA_END id outcome ownScore otherScore reward` | WIN/LOSE/DRAW와 최종 점수·실제 적립 코인을 표시한다. |
| `/ARENA_CLOSED id reason` | TIMEOUT/DISCONNECTED/CANCELLED에 따라 안내하고 입력·타이머를 중단한다. |

오류는 기존 `/ERROR code detail` 형식이다. `ARENA_BUSY`, `ARENA_OFFLINE`, `ARENA_GONE`과 입력·권한 검증용 `BAD_REQUEST`가 사용된다.

## 규칙과 수명

초대 만료는 30초, 선택 제한은 라운드당 20초다. 양쪽 선택이 모이면 결과를 전송하고 1.8초 후 다음 라운드 또는 최종 결과를 전송한다. 가위바위보 무승부는 양쪽 0점이다. 참참참은 첫 라운드 초대한 사람이 공격하며 라운드마다 교대한다. 같은 방향이면 공격자, 다른 방향이면 수비자가 1점이다. 농구는 공통 `BasketballRules`의 콤보별 성공 구간과 왕복 주기를 사용한다. 연속 골인 횟수 0/1/2/3/4 이상에 따라 구간은 65~80/67~78/69~76/70~75/71~74, 주기는 4000/3400/2800/2200/1600ms, 배점은 2/4/6/8/10점이다. 성공하면 자신의 콤보를 1 올리고 실패하면 0으로 초기화한다. 라운드 결과를 그리는 동안에는 방금 던진 슛의 구간을 유지하며 다음 라운드부터 새 난이도를 표시한다. 상대 선택을 기다려도 이미 확정한 자신의 슛 판정은 변하지 않는다.

최종 결과 전에 `GameService`가 `/COIN_REWARD`, `/COIN_UPDATE`, `/GAME_RECORD`를 보내 실제 잔액과 기록을 갱신한다. 가위바위보·참참참 최고 기록은 매치 연승이며 농구는 5회 합산 최고 점수다. 농구 보상은 점수와 별도로 실제 골인 수 × 5 C이며 최고 기록 갱신 보너스는 5 C다. 경기 제거 후 보상 처리를 하므로 중복 요청으로 재지급되지 않는다. 사용자가 나가거나 연결이 끊기면 관련 초대·경기를 제거하고 상대에게 알린다. 기존 서버 감시 작업을 재사용해 경기별 스레드는 만들지 않는다.

## 이모티콘 구매

게임 보상은 클라이언트 화면에서 임의로 더하지 않는다. `/EMOTICON_BUY E01` 요청이 성공하면 `/EMOTICON_BUY_OK E01`, `/COIN_UPDATE balance`, `/EMOTICON_MY ...`를 순서대로 수신한다. 상점은 성공 응답 이후 보유 목록을 바꾸며, 잔액 부족·중복 구매·연결 종료를 상점 안에서 안내한다. 보유한 상품은 `/EMOTICON_SEND roomId E01`로 전송한다.
