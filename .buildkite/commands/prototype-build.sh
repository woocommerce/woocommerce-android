#!/usr/bin/env bash

set -eu

"$(dirname "${BASH_SOURCE[0]}")/restore-cache.sh"

echo "--- :rubygems: Setting up Gems"
install_gems

"$(dirname "${BASH_SOURCE[0]}")/install-secrets.sh"

APP_TO_BUILD="${1:?Usage: prototype-build.sh <WooCommerce|WooCommerce-Wear>}"
echo "Selected app: ${APP_TO_BUILD}"

if [ "${APP_TO_BUILD}" == "WooCommerce" ]; then
  echo "--- :hammer_and_wrench: Building and uploading to Firebase App Distribution"
else
  echo "--- :hammer_and_wrench: Building and uploading to S3"
fi
bundle exec fastlane build_and_upload_prototype_build app:"${APP_TO_BUILD}"
