# 모여톡 서버·채팅방·미니게임

Java TCP 소켓 기반 서버·사용자 관리 시작 코드입니다. 합의한 `/명령어 값` 문자열 방식과 공통 설계안의 클래스명을 사용합니다. JDK 17 이상만 있으면 실행할 수 있고 외부 라이브러리는 필요하지 않습니다.

개발·검토·제출 준비에는 [필수 작업 규칙](AGENTS.md)과 [제출·평가 기준 및 체크리스트](docs/PROJECT_RULES.md)를 적용합니다. 원본 PDF의 필수·권장·선택 사항과 현재 미완료 항목을 구분해 기록했습니다.

구현 범위는 서버 실행, 다중 클라이언트 연결, ID·닉네임 로그인, 중복 ID 차단, 사용자 목록 조회 및 변경 알림, 로그아웃과 연결 종료 정리입니다. 로그인은 접속 이름 등록이며 비밀번호 인증은 제공하지 않습니다. 게임 관련 데이터는 별도로 영구 저장합니다. B의 방 생성·입장·퇴장, 채팅 전달, 메시지 번호와 읽음 처리는 구현되어 있습니다.
C의 미니게임 3종(가위바위보, 농구, 참참참), 개인 최고 기록, 코인 지급·잔액 관리, 이모티콘 상점·구매·보유 목록 관리 기능을 구현했습니다. 게임 기록, 코인 및 이모티콘 보유 목록은
서버의 data/players.properties 파일에 저장되며 서버 재시작 후에도 유지됩니다.
B 13주차 ZIP의 방·메시지 삭제, 공지, 방 목록 및 구매한 이모티콘의 방 전송·읽음·삭제를 통합했습니다. 이모티콘 규격에 대한 C 담당 확인과 15주차 공동 검토는 남아 있으며 Java Swing GUI를 추가했습니다.

## 실행

macOS/Linux에서 터미널을 각각 열어 실행합니다.

```sh
chmod +x run.sh
./run.sh server 5000
./run.sh client localhost 5000
./run.sh client localhost 5000
```

Windows PowerShell:

```powershell
.\run.ps1 -Mode server -Port 5000
.\run.ps1 -Mode client -HostName localhost -Port 5000
```

첫 번째 클라이언트에 `/LOGIN user1 테스터1`, 두 번째에 `/LOGIN user2 테스터2`를 입력합니다. 두 창 모두 `/USER_LIST 2 user1 테스터1 user2 테스터2`를 받습니다. `/USER_LIST`로 다시 조회하고 `/LOGOUT`으로 종료합니다. 서버는 Ctrl+C로 종료합니다. 다른 컴퓨터에서 연결하려면 localhost 대신 서버 PC의 LAN IP를 사용하고 해당 포트를 방화벽에서 허용합니다.

## GUI 실행

서버를 실행한 상태에서 별도 터미널로 GUI를 실행합니다. 각 명령은 실행 전에 Java 17 대상으로 컴파일합니다.

```sh
./run.sh server 5000
# 다른 터미널에서 실행
./run.sh gui localhost 5000
```

Windows에서는 `.\run.ps1 -Mode gui -HostName localhost -Port 5000`을 사용합니다. 로그인 화면에 가상 ID `user1`, 닉네임 `테스터1`을 입력합니다. 두 번째 창은 다른 ID로 접속합니다. GUI에는 로그인, 방 검색·생성·참여·퇴장·삭제, 채팅·읽음·삭제·공지, 접속자 목록, 미니게임 3종, 기록·코인, 이모티콘 구매·전송이 포함됩니다. 창을 닫으면 연결과 GUI 타이머를 정리합니다.

기본 창 크기는 1180×780, 최소 크기는 1000×700입니다. 콘솔 모드는 그대로 사용할 수 있습니다. 상세 동작·제약·검증은 [GUI 안내](docs/GUI.md)를 참고하세요.

## 코드 구조

```text
src/main/java/kr/ac/moyeotalk/
├── client/ChatClient.java       콘솔 실행과 화면 출력
├── client/GuiClient.java        Swing 화면 및 사용자 동작 연결
├── client/GuiConnection.java    비동기 접속·송수신 및 EDT 콜백
├── client/GuiState.java         서버 응답으로 갱신하는 화면 상태
├── client/GuiTheme.java         색상·글꼴·공통 화면 구성
├── client/SocketClient.java     재사용 가능한 송수신
├── common/Message.java          명령어 및 인자 파싱
├── common/WireCodec.java        줄 단위 메시지와 길이 제한
└── server/
    ├── ChatServer.java          접속 수락 및 서버 종료
    ├── ClientHandler.java       사용자별 수신과 한 줄 위임
    ├── user/User.java           사용자 ID·닉네임
    ├── user/UserManager.java    로그인·목록·접속 해제
    ├── chat/RoomManager.java    방·채팅·읽음 처리 및 동기화
    ├── chat/ChatRoom.java       방 참여자와 최근 200개 메시지
    ├── chat/ChatMessage.java    메시지 내용과 읽은 사용자
    └── game/
        ├── GameService.java             게임 및 보상 명령어 처리
        ├── RockPaperScissorsGame.java   가위바위보 판정
        ├── ChamChamChamGame.java        참참참 판정
        ├── BasketballGame.java          농구 게임 상태 및 판정
        ├── GameRecord.java              개인 최고 기록 관리
        ├── CoinService.java             코인 지급 및 차감
        └── EmoticonService.java         이모티콘 구매 및 관리
```

`build/`는 실행 스크립트가 생성하는 산출물이므로 공유 소스에서 제외합니다. 보내주신 트리의 DesktopApp, ClientSession, UserService 등의 기존 소스는 제공되지 않아 복원하지 않았습니다. 문서의 ChatClient, ClientHandler, UserManager 이름을 유지하며 별도의 GuiClient 진입점으로 GUI를 제공합니다. 교수님 수업 원본 코드도 제공되지 않아 Java 표준 소켓으로 새로 작성했습니다.

## 검증

```sh
./run.sh test
# 위 명령의 컴파일 결과로 B의 실제 TCP 테스트도 실행
java -ea -cp build/classes kr.ac.moyeotalk.RoomTest
java -ea -cp build/classes kr.ac.moyeotalk.GameTest
java -Djava.awt.headless=true -ea -cp build/classes kr.ac.moyeotalk.client.GuiConnectionTest
java -Djava.awt.headless=true -ea -cp build/classes kr.ac.moyeotalk.client.GuiClientTest
# 실제 Swing 창까지 띄워 같은 GUI 통합 흐름을 검증
java -ea -cp build/classes kr.ac.moyeotalk.client.GuiClientTest --window
# 포트를 열지 않고 문자열·입력·서버 처리 로직을 검사할 때
./run.sh test-local
```

Windows에서는 `.\run.ps1 -Mode test`를 실행합니다. 포트 없는 검사는 `-Mode test-local`을 사용합니다. B 테스트는 위의 `java` 명령을 동일하게 실행합니다. 통합 테스트는 임의의 빈 포트를 사용하며 A 테스트는 클라이언트 두 개, B 테스트는 세 개를 연결합니다.

작성 환경에서는 Java 17 대상 컴파일, 문자열 처리, 긴 콘솔 입력 복구, 소켓 대역 기반 서버 신뢰성 테스트를 통과했습니다. 소켓 대역은 실제 서버 처리 코드를 사용하지만 운영체제 TCP 연결을 검증하지는 않습니다. 2026-11-22 PR #1 병합 검증에서는 샌드박스의 포트 바인딩 제한을 확인한 후 승인된 별도 실행으로 A·B 실제 TCP 통합 테스트도 통과했습니다. 상세 결과와 남은 문제는 [B 병합 검증 기록](docs/B_VERIFICATION.md)을 참고하세요. PowerShell 스크립트는 이 macOS 환경에서 실행 검증하지 않았습니다.

이 코드는 수업용 시작점입니다. 최대 연결 수는 50이며, 연결별 전송 대기열은 128개로 제한합니다. 로그인 전 대기는 30초, 전송 한 건과 로그아웃 응답 마무리는 5초로 제한하고 100밀리초 간격으로 검사합니다. 사용자 관리 잠금에서는 메시지를 큐에 넣기만 합니다. 인증·암호화와 실제 네트워크에서의 부하 검증은 포함하지 않습니다.

보완 내용과 검증 근거는 [A 담당 검증 기록](docs/A_VERIFICATION.md)에 정리했습니다.

팀 연결 방법은 [ARCHITECTURE](docs/ARCHITECTURE.md), 명령어는 [PROTOCOL](docs/PROTOCOL.md), 작업 분담은 [TEAM](docs/TEAM.md)을 참고하세요.

11주차의 통신 형식, 명령어 연결, 기준 코드·공유 방법, 공지·이모티콘 담당 합의는 [역할분담](역할분담.md)에 정리되어 있습니다.

2026-11-26 C 코드 ZIP을 로컬 병합하고 A·B·C 실제 TCP 테스트를 통과했습니다. 게임은 로그인 후 `/GAME_LIST`, `/GAME_RPS ROCK`, `/GAME_CHAM LEFT`, `/GAME_BASKET_START`, `/GAME_BASKET_STATUS`, `/GAME_BASKET_SHOOT`로 실행합니다. `/GAME_RECORD`, `/COIN_BALANCE`, `/EMOTICON_LIST`, `/EMOTICON_BUY E01`, `/EMOTICON_MY`로 기록·상점을 확인합니다. 병합 범위와 검증 한계는 [C 검증 기록](docs/C_VERIFICATION.md)을 참고하세요.

## C 담당 추가 개발 사항 (2026-12-14)

### 주요 기능

- 가위바위보, 농구, 참참참 실시간 미니게임
- 실제 사용자 및 봇과의 대전
- 게임 초대, 수락, 거절 및 종료
- 게임 규칙 안내창 및 최종 결과창
- 캐릭터 애니메이션 및 키보드 조작
- 농구 연속 성공 보너스 및 난이도 조절
- 개인 최고 기록 및 코인 보상
- 이모티콘 구매, 보유 및 전송
- 경기 종료 후 다시 하기
- 게임 데이터 영구 저장

### 새로운 GUI 실행 방법

Windows PowerShell에서 서버를 실행한다.

```powershell
powershell -ExecutionPolicy Bypass -File .\run.ps1 -Mode server -Port 5001
```

별도의 터미널에서 클라이언트를 실행한다.

```powershell
java -cp build/classes kr.ac.moyeotalk.client.ui.LoginFrame
```

로그인 화면에서 서버 주소 localhost, 포트 5001을 입력한다.

기존 GUI 및 콘솔 실행 방식도 유지한다.

### 데이터 저장

개인 최고 기록, 코인 및 이모티콘 보유 목록은 `data/players.properties`에 저장되며 서버 재시작 후에도 유지된다.

동일한 PC와 운영체제 사용자 환경에서 같은 닉네임으로 접속하면 기존 사용자 ID를 재사용한다. 비밀번호 인증 및 다른 PC 간 계정 연동은 제공하지 않는다.

사용자 데이터 및 컴파일 산출물은 GitHub 공유 대상에서 제외한다.

### 추가 테스트

- BasketballRulesTest
- ArenaIntegrationTest
- PlayerDataStoreTest

Windows 환경에서 컴파일, 자동 테스트 및 주요 기능 실행을 확인하였다. macOS 환경과 다른 PC 간 통신은 추가 검증이 필요하다.

### 관련 문서

- [게임 통신 규격](docs/GAME_PROTOCOL.md)
- [C 담당 검증 기록](docs/C_VERIFICATION.md)
- [농구 에셋](docs/BASKETBALL_ASSET.md)
- [캐릭터 에셋](docs/MOCHI_GAME_ASSETS.md)
