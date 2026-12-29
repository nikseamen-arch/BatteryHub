#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
j=src/main/java/app/steklo/batteryhub
rm -rf out/test
mkdir -p out/test
javac -encoding UTF-8 -d out/test $j/{Rules,Polls,Links,Show,Plan,Packet,P4,Frames}.java tests/*.java
for t in RulesTest PacketTest StateTest FramesTest; do java -cp out/test app.steklo.batteryhub.$t; done
