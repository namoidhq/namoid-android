#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew --no-daemon --console=plain \
  :sdk:assembleDebug :ui:assembleDebug \
  :sample-native:assembleDebug :sample-twa:assembleDebug \
  :sdk:testDebugUnitTest :ui:testDebugUnitTest \
  :sdk:lintDebug :ui:lintDebug \
  :sample-native:lintDebug :sample-twa:lintDebug \
  :sdk:publishReleasePublicationToLocalRepository :ui:publishReleasePublicationToLocalRepository
