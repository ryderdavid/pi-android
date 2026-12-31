#!/bin/bash
# Prepare an opt-in Mac ARM runtime in this checkout. No service or phone is started.
set -eu
cd "$(dirname "$0")/.."
if [[ $(uname -s) != Darwin || $(uname -m) != arm64 ]]; then
  echo "Use the Apple Silicon Mac: Layoutlib 17.0.3 for Linux is x86-64 only." >&2
  exit 1
fi
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
gradle=(./gradlew -PcardPreview --no-configuration-cache --daemon
  '-Dorg.gradle.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=1024m -XX:+UseG1GC -Dfile.encoding=UTF-8'
  -Dorg.gradle.workers.max=4 -Pkotlin.compiler.execution.strategy=in-process)
echo '1/3 Compile shared Compose components'
tools/limit.sh 285 'Shared renderer' "${gradle[@]}" :app:compileDebugKotlin
echo '2/3 Compile isolated preview code'
tools/limit.sh 150 'Preview worker' "${gradle[@]}" :app:compileDebugUnitTestKotlin
echo '3/3 Check all four looks and export the local classpath'
tools/limit.sh 120 'Card preview' "${gradle[@]}" :app:testDebugUnitTest --tests app.pi.ui.a2ui.CardPreviewTest
test -s app/build/card-preview/java.args
echo "PI_CARD_PREVIEW_ARGS=$PWD/app/build/card-preview/java.args"
