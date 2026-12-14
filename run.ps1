
param(
    [string]$Mode = "server",
    [string]$HostName = "localhost",
    [int]$Port = 5000
)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# Java 17 대상 컴파일
New-Item -ItemType Directory -Force build/classes | Out-Null

$sources = Get-ChildItem src/main/java,src/test/java -Recurse -Filter *.java |
    ForEach-Object { $_.FullName }

& javac -encoding UTF-8 --release 17 -d build/classes $sources

if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

# 게임 및 GUI 이미지 리소스 복사
$art = "build/classes/kr/ac/moyeotalk/client/art"

New-Item -ItemType Directory -Force $art | Out-Null

Copy-Item "src/main/java/kr/ac/moyeotalk/client/art/*" $art -Recurse -Force

Write-Host "BUILD SUCCESS" -ForegroundColor Green

switch ($Mode) {
    "build" {
        exit 0
    }

    "server" {
        & java -cp build/classes kr.ac.moyeotalk.server.ChatServer $Port
    }

    "gui" {
        & java -cp build/classes kr.ac.moyeotalk.client.GuiClient $HostName $Port
    }

    "game-gui" {
        & java -cp build/classes kr.ac.moyeotalk.client.ui.LoginFrame
    }

    "client" {
        & java -cp build/classes kr.ac.moyeotalk.client.ChatClient $HostName $Port
    }

    { $_ -in "test", "test-local" } {
        & java -ea -cp build/classes kr.ac.moyeotalk.StarterTest codec
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -ea -cp build/classes kr.ac.moyeotalk.client.ConsoleInputTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -ea -cp build/classes kr.ac.moyeotalk.server.ReliabilityTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -ea -cp build/classes kr.ac.moyeotalk.common.BasketballRulesTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -ea -cp build/classes kr.ac.moyeotalk.server.storage.PlayerDataStoreTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        & java -ea -cp build/classes kr.ac.moyeotalk.server.ArenaIntegrationTest
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        if ($Mode -eq "test") {
            & java -ea -cp build/classes kr.ac.moyeotalk.StarterTest
        }
    }

    default {
        throw "Mode: build, server, client, gui, game-gui, test, test-local"
    }
}

exit $LASTEXITCODE
