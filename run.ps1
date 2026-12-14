@'
#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

mkdir -p build/classes

find src/main/java src/test/java -name '*.java' > build/sources.txt

javac -encoding UTF-8 --release 17 -d build/classes @build/sources.txt

mkdir -p build/classes/kr/ac/moyeotalk/client/art

cp -R src/main/java/kr/ac/moyeotalk/client/art/. build/classes/kr/ac/moyeotalk/client/art/

echo "BUILD SUCCESS"

mode="${1:-server}"
if [ "$#" -gt 0 ]; then shift; fi

case "$mode" in
  build)
    ;;
  server)
    java -cp build/classes kr.ac.moyeotalk.server.ChatServer "$@"
    ;;
  gui)
    java -cp build/classes kr.ac.moyeotalk.client.GuiClient "$@"
    ;;
  game-gui)
    java -cp build/classes kr.ac.moyeotalk.client.ui.LoginFrame
    ;;
  client)
    java -cp build/classes kr.ac.moyeotalk.client.ChatClient "$@"
    ;;
  test|test-local)
    java -ea -cp build/classes kr.ac.moyeotalk.StarterTest codec
    java -ea -cp build/classes kr.ac.moyeotalk.client.ConsoleInputTest
    java -ea -cp build/classes kr.ac.moyeotalk.server.ReliabilityTest
    java -ea -cp build/classes kr.ac.moyeotalk.common.BasketballRulesTest
    java -ea -cp build/classes kr.ac.moyeotalk.server.storage.PlayerDataStoreTest
    java -ea -cp build/classes kr.ac.moyeotalk.server.ArenaIntegrationTest

    if [ "$mode" = "test" ]; then
      java -ea -cp build/classes kr.ac.moyeotalk.StarterTest
    fi
    ;;
  *)
    echo "Mode: build, server, client, gui, game-gui, test, test-local"
    exit 1
    ;;
esac
'@ -replace "`r`n", "`n" | ForEach-Object {
    [System.IO.File]::WriteAllText(
        (Join-Path (Get-Location).Path "run.sh"),
        $_ + "`n",
        [System.Text.UTF8Encoding]::new($false)
    )
}
