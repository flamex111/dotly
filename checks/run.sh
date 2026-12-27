#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" app/src/main/java/com/flamex111/dotly/IslandPolicy.java checks/IslandCheck.java
java -cp "$out" com.flamex111.dotly.IslandCheck
