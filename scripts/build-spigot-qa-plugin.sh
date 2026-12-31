#!/usr/bin/env bash
set -euo pipefail

mvn -B -ntp -q dependency:build-classpath \
  -Dmdep.outputFile=target/spigot-qa-classpath.txt \
  -Dmdep.includeScope=provided

qa_dir="target/spigot-qa-plugin"
rm -rf "$qa_dir"
mkdir -p "$qa_dir/classes"
classpath="target/classes:$(cat target/spigot-qa-classpath.txt)"

javac -encoding UTF-8 -source 21 -target 21 -cp "$classpath" \
  -d "$qa_dir/classes" \
  scripts/spigot-test-plugin/src/com/minesource/sourceminions/qa/SpigotQaPlugin.java

cp scripts/spigot-test-plugin/plugin.yml "$qa_dir/classes/plugin.yml"
jar --create --file target/SourceMinionsSpigotQA.jar -C "$qa_dir/classes" .
