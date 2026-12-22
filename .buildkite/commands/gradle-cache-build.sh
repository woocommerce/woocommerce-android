#!/bin/bash -eu

# This script is used to populate Gradle's build cache with task outputs that can be reused
# by the local machine.

"$(dirname "${BASH_SOURCE[0]}")/restore-cache.sh"

echo "--- :hammer_and_wrench: Building"
./gradlew assembleWasabiDebug
