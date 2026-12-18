#!/bin/sh
set -eu
cd "$(dirname "$0")"
# 자바 소스와 이모티콘 리소스를 같은 클래스패스에 준비한다.
mkdir -p bin
sources=$(mktemp)
trap 'rm -f "$sources"' EXIT
find src -name '*.java' -print > "$sources"
javac --release 17 -encoding UTF-8 -d bin @"$sources"
mkdir -p bin/kr/ac/moyeotalk/client/art
cp -R src/kr/ac/moyeotalk/client/art/. bin/kr/ac/moyeotalk/client/art/
