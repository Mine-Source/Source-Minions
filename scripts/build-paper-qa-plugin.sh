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

build_fake_plugin() {
  local name="$1"
  local source_dir="$2"
  local descriptor="$3"
  local output="$4"
  local build_dir="target/fake-$name"
  rm -rf "$build_dir"
  mkdir -p "$build_dir/classes"
  mapfile -d '' sources < <(find "$source_dir" -name '*.java' -print0)
  javac -encoding UTF-8 -source 21 -target 21 -cp "$classpath" \
    -d "$build_dir/classes" "${sources[@]}"
  cp "$descriptor" "$build_dir/classes/plugin.yml"
  jar --create --file "$output" -C "$build_dir/classes" .
}

build_fake_plugin griefprevention scripts/fake-griefprevention/src \
  scripts/fake-griefprevention/plugin.yml target/FakeGriefPrevention.jar
build_fake_plugin worldguard scripts/fake-worldguard/src \
  scripts/fake-worldguard/plugin.yml target/FakeWorldGuard.jar
build_fake_plugin bentobox scripts/fake-bentobox/src \
  scripts/fake-bentobox/plugin.yml target/FakeBentoBox.jar
build_fake_plugin superiorskyblock scripts/fake-superiorskyblock/src \
  scripts/fake-superiorskyblock/plugin.yml target/FakeSuperiorSkyblock.jar
build_fake_plugin lands scripts/fake-lands/src \
  scripts/fake-lands/plugin.yml target/FakeLands.jar
