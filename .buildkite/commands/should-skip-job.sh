#!/usr/bin/env bash
set -eu

run_job() { echo false; exit 0; }

[[ "${PIPELINE:-pipeline.yml}" == pipeline.yml && -z ${BUILDKITE_TAG:-} ]] || run_job
if [[ ${BUILDKITE_SOURCE:-} == webhook && ${BUILDKITE_PULL_REQUEST:-} =~ ^[0-9]+$ ]]; then
  changed_files=(pr_changed_files)
elif [[ -n ${2:-} ]]; then
  changed_files=(check_changed_files --base "$2")
else
  run_job
fi

patterns=(
  'README.md' 'AGENTS.md' 'CLAUDE.md' 'CHANGELOG.md' 'CODE-OF-CONDUCT.md' 'CONTRIBUTING.md'
  'CONVENTION.md' 'LICENSE.md' 'docs/*' 'RELEASE-NOTES.txt' 'fastlane/metadata/*'
  '.github/*.md' '.github/dependabot.yml' '.agents/skills/*.md' '.claude/skills/*.md'
)
case "$1" in
  # Translations can skip tests. Default strings and API overrides such as values-v29 still run.
  validation|instrumented-tests)
    patterns+=(
      '*/src/main/res/values-[a-z][a-z]/strings.xml'
      '*/src/main/res/values-[a-z][a-z]-r[A-Z][A-Z]/strings.xml'
    )
    ;;
  build|gradle) ;;
  *) exit 15 ;;
esac

# Prototypes and instrumented tests invoke Fastlane. The other jobs only use Gradle.
case "$1" in
  gradle|validation) patterns+=('fastlane/*' 'Gemfile' 'Gemfile.lock') ;;
esac

"${changed_files[@]}" --all-match "${patterns[@]}" >&2 || run_job
echo 'No relevant files changed'
