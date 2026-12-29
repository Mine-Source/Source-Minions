#!/usr/bin/env bash
set -euo pipefail

mvn -B -ntp -q dependency:build-classpath \
  -Dmdep.outputFile=target/paper-qa-classpath.txt \
  -Dmdep.includeScope=provided

qa_dir="target/paper-qa-plugin"
rm -rf "$qa_dir"
mkdir -p "$qa_dir/classes"
classpath="target/classes:$(cat target/paper-qa-classpath.txt)"

javac -encoding UTF-8 -source 21 -target 21 -cp "$classpath" \
  -d "$qa_dir/classes" \
  scripts/paper-test-plugin/src/com/minesource/sourceminions/qa/PaperQaPlugin.java

cp scripts/paper-test-plugin/plugin.yml "$qa_dir/classes/plugin.yml"
jar --create --file target/SourceMinionsPaperQA.jar -C "$qa_dir/classes" .
