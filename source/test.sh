#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
mkdir -p out/test
javac -d out/test src/main/java/app/steklo/batteryhub/Rules.java tests/RulesTest.java
java -cp out/test app.steklo.batteryhub.RulesTest
javac -d out/test src/main/java/app/steklo/batteryhub/Packet.java src/main/java/app/steklo/batteryhub/P4.java tests/PacketTest.java
java -cp out/test app.steklo.batteryhub.PacketTest
