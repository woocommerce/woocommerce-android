#!/bin/bash
set -euo pipefail

# WooCommerce Android Maestro smoke-test runner.
#
# Defaults match the v2 smoke-test plan:
#   - lab store, or the shared store for flows tagged store_shared
#   - smoke_core only by default
#   - quarantine excluded unless explicitly requested
#   - no REST fixture seed unless --seed is passed or the profile seeds
#   - animation settings captured and restored
#   - autofill service turned off and restored
#   - one retry per failed non-destructive flow, recorded as flaky

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
FLOWS_DIR="$REPO_ROOT/.maestro/flows"
ENV_FILE="${WOO_MAESTRO_ENV_FILE:-$REPO_ROOT/.maestro/.env.local}"
STRINGS_ENV_FILE="$REPO_ROOT/.maestro/strings.env"
MEDIA_FIXTURE="$REPO_ROOT/.maestro/assets/smoke-test-image.jpg"
MEDIA_FIXTURE_DEVICE_PATH="/sdcard/Pictures/woocommerce-maestro-smoke-test-image.jpg"
SEED_SCRIPT="${WOO_MAESTRO_SEED_SCRIPT:-$REPO_ROOT/.maestro/scripts/seed-fixtures.py}"
PLAN_SCRIPT="$REPO_ROOT/.maestro/scripts/smoke_plan.py"
CHECK_TOOLCHAIN_SCRIPT="$REPO_ROOT/.maestro/scripts/check-toolchain.py"
CHECK_DEVICE_LOCALE_SCRIPT="$REPO_ROOT/.maestro/scripts/device_locale.py"
ENSURE_RELEASE_APP_SCRIPT="${WOO_MAESTRO_ENSURE_RELEASE_APP_SCRIPT:-$REPO_ROOT/.maestro/scripts/ensure_release_app.py}"
JN_SSH_SCRIPT="$REPO_ROOT/.maestro/scripts/jn-ssh.exp"
APP_ID="com.woocommerce.android"

RUN_STAMP="$(date +%Y%m%d%H%M%S)"
RUN_HASH="$(printf '%s-%s-%s' "$RUN_STAMP" "$$" "${RANDOM:-0}" | cksum | awk '{print $1}')"
SUITE_RUN_ID="SUITE-${RUN_STAMP}-${RUN_HASH}"
TIMESTAMP="$RUN_STAMP"

DEFAULT_OUTPUT_ROOT="${WOO_MAESTRO_OUTPUT_DIR:-$HOME/woocommerce-maestro-output}"
STORE="lab"
STORE_OVERRIDE=""
APK_PATH=""
DEVICE_SELECTOR=""
POS_DEVICE_SELECTOR=""
TARGET=""
PROFILE=""
RERUN_FAILED_FILE=""
OPEN_REPORT="auto"
RECORD="yes"
SEED="no"
SEED_EXPLICIT="no"
PARALLEL="yes"
PROFILE_SEEDS="no"
CLEANUP="yes"
SWEEP_DRY_RUN="no"
OUTPUT_ROOT=""
REPEAT=1
INCLUDE_TAGS=("smoke_core")
EXCLUDE_TAGS=("quarantine")
INCLUDE_TAGS_EXPLICIT="no"
EXCLUDE_TAGS_EXPLICIT="no"
INCLUDE_QUARANTINE="no"
TAGS_AFTER_PROFILE="no"
PLAN="no"

usage() {
  cat <<'USAGE'
WooCommerce Android Maestro smoke-test runner.

Defaults:
  - lab store, or the shared store for flows tagged store_shared
  - smoke_core only
  - quarantine excluded unless explicitly requested
  - no REST fixture seed unless --seed is passed
  - animation settings captured and restored
  - autofill service turned off and restored
  - one retry per failed non-destructive flow, recorded as flaky

Usage:
  .maestro/scripts/run-smoke-tests.sh --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --profile core --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --profile full --device emulator-5554 --pos-device emulator-5556 --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --profile pos --device emulator-5556 --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --include-tags smoke_extended --include-quarantine --seed --store lab --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --store shared --include-tags smoke_core --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --device emulator-5554 --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --repeat 5 --store shared --include-tags smoke_core --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh --rerun-failed path/to/report.xml --store lab --apk path/to/WooCommerce.apk
  .maestro/scripts/run-smoke-tests.sh .maestro/flows/orders_list_and_search.yaml --apk path/to/WooCommerce.apk

Options:
  --profile name              Preset: core, full, pos. full and pos skip quarantine and seed fixtures.
  --store lab|shared          Run every selected flow against this store. Default: each flow's own store.
  --device serial|avd-name    Device serial or emulator AVD name. An AVD that isn't running is started.
  --pos-device serial|avd-name
                              Tablet for the POS flows. Needed when the selection also has phone flows.
                              An AVD that isn't running is started before the flows begin. The POS
                              flows run at the same time as the phone flows, each on its own device.
  --no-parallel               Run the POS flows after the phone flows instead of at the same time.
  --apk path                  Required unless --plan. Path to a production release APK (non-debuggable
                              com.woocommerce.android) from `gh release download <tag> --repo woocommerce/woocommerce-android --pattern 'WooCommerce-<tag>-universal.apk'`
                              or `./gradlew :WooCommerce:assembleVanillaRelease`. The runner validates it,
                              uninstalls the installed app, and installs this APK before running flows.
  --repeat N                  Run the selected flow set N times.
  -t, --tag tag               Alias for --include-tags.
  --include-tags a,b          Include flows with any listed tag. Default: smoke_core.
  --exclude-tags a,b          Exclude flows with any listed tag. Default: quarantine.
  --include-quarantine        Remove quarantine from the active exclusions.
  --rerun-failed report.xml   Rerun only testcases with failure/error in a previous JUnit report.
  --seed                      Run REST fixture seed/cleanup. Requires Woo REST API credentials.
  --no-seed                   Skip REST fixture seed/cleanup.
  --no-cleanup                Leave seeded manifest entities behind.
  --sweep-dry-run             Log stale-orphan sweep candidates without deleting.
  --no-record                 Disable failure videos.
  --no-open                   Do not open the HTML report on macOS.
  --output-dir path           Override output root.
  --plan                      Print the resolved selection without touching tools, credentials, or devices.
USAGE
}

add_csv_tags() {
  local target_name="$1"
  local csv="$2"
  [[ -z "$csv" ]] && return
  local old_ifs="$IFS"
  IFS=","
  read -r -a parts <<< "$csv"
  IFS="$old_ifs"
  local part
  for part in "${parts[@]}"; do
    part="$(printf '%s' "$part" | xargs)"
    [[ -z "$part" ]] && continue
    eval "$target_name+=(\"\$part\")"
  done
}

apply_profile() {
  PROFILE="$1"
  local profile_output key value
  if ! profile_output="$(python3 "$PLAN_SCRIPT" profile "$PROFILE")"; then
    exit 2
  fi
  INCLUDE_TAGS=()
  EXCLUDE_TAGS=()
  while IFS=$'\t' read -r key value; do
    case "$key" in
      include) add_csv_tags INCLUDE_TAGS "$value" ;;
      exclude) add_csv_tags EXCLUDE_TAGS "$value" ;;
      seed) PROFILE_SEEDS="$value" ;;
    esac
  done <<< "$profile_output"
  INCLUDE_TAGS_EXPLICIT="yes"
  EXCLUDE_TAGS_EXPLICIT="yes"
  TAGS_AFTER_PROFILE="no"
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --profile)
      apply_profile "${2:?--profile requires a profile name}"
      shift 2
      ;;
    --rerun-failed)
      RERUN_FAILED_FILE="${2:?--rerun-failed requires a JUnit report path}"
      shift 2
      ;;
    --apk)
      APK_PATH="${2:?--apk requires a path}"
      shift 2
      ;;
    --device)
      DEVICE_SELECTOR="${2:?--device requires a serial or AVD name}"
      shift 2
      ;;
    --pos-device)
      POS_DEVICE_SELECTOR="${2:?--pos-device requires a serial or AVD name}"
      shift 2
      ;;
    --store)
      STORE="${2:?--store requires lab or shared}"
      STORE_OVERRIDE="$STORE"
      shift 2
      ;;
    --repeat)
      REPEAT="${2:?--repeat requires a number}"
      shift 2
      ;;
    --output-dir)
      OUTPUT_ROOT="${2:?--output-dir requires a path}"
      shift 2
      ;;
    --plan)
      PLAN="yes"
      shift
      ;;
    -t|--tag|--include-tags)
      if [[ -n "$PROFILE" ]]; then
        TAGS_AFTER_PROFILE="yes"
      fi
      if [[ "$INCLUDE_TAGS_EXPLICIT" == "no" ]]; then
        INCLUDE_TAGS=()
        INCLUDE_TAGS_EXPLICIT="yes"
      fi
      add_csv_tags INCLUDE_TAGS "${2:?--include-tags requires a tag}"
      shift 2
      ;;
    --exclude-tags)
      if [[ -n "$PROFILE" ]]; then
        TAGS_AFTER_PROFILE="yes"
      fi
      if [[ "$EXCLUDE_TAGS_EXPLICIT" == "no" ]]; then
        EXCLUDE_TAGS=()
        EXCLUDE_TAGS_EXPLICIT="yes"
      fi
      add_csv_tags EXCLUDE_TAGS "${2:?--exclude-tags requires a tag}"
      shift 2
      ;;
    --include-quarantine)
      INCLUDE_QUARANTINE="yes"
      shift
      ;;
    --no-parallel)
      PARALLEL="no"
      shift
      ;;
    --no-seed)
      SEED="no"
      SEED_EXPLICIT="yes"
      shift
      ;;
    --seed)
      SEED="yes"
      SEED_EXPLICIT="yes"
      shift
      ;;
    --no-cleanup)
      CLEANUP="no"
      shift
      ;;
    --sweep-dry-run)
      SWEEP_DRY_RUN="yes"
      shift
      ;;
    --no-record)
      RECORD="no"
      shift
      ;;
    --no-open)
      OPEN_REPORT="no"
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      if [[ -n "$TARGET" ]]; then
        echo "Unexpected argument: $1" >&2
        exit 2
      fi
      TARGET="$1"
      shift
      ;;
  esac
done

if [[ -n "$RERUN_FAILED_FILE" && -n "$TARGET" ]]; then
  echo "--rerun-failed cannot be combined with a positional flow target." >&2
  exit 2
fi
if [[ "$PROFILE_SEEDS" == "yes" && "$SEED_EXPLICIT" == "no" ]]; then
  SEED="yes"
fi
if [[ "$STORE" != "lab" && "$STORE" != "shared" ]]; then
  echo "--store must be lab or shared" >&2
  exit 2
fi
if ! [[ "$REPEAT" =~ ^[0-9]+$ ]] || [[ "$REPEAT" -lt 1 ]]; then
  echo "--repeat must be a positive integer" >&2
  exit 2
fi
if [[ "$INCLUDE_TAGS_EXPLICIT" == "yes" ]]; then
  for tag in ${INCLUDE_TAGS[@]+"${INCLUDE_TAGS[@]}"}; do
    if [[ "$tag" == "quarantine" && "$EXCLUDE_TAGS_EXPLICIT" == "no" ]]; then
      EXCLUDE_TAGS=()
    fi
  done
fi
if [[ "$INCLUDE_QUARANTINE" == "yes" ]]; then
  FILTERED_EXCLUDE_TAGS_CSV=""
  for tag in ${EXCLUDE_TAGS[@]+"${EXCLUDE_TAGS[@]}"}; do
    if [[ "$tag" != "quarantine" ]]; then
      FILTERED_EXCLUDE_TAGS_CSV="${FILTERED_EXCLUDE_TAGS_CSV:+$FILTERED_EXCLUDE_TAGS_CSV,}$tag"
    fi
  done
  EXCLUDE_TAGS=()
  if [[ -n "$FILTERED_EXCLUDE_TAGS_CSV" ]]; then
    add_csv_tags EXCLUDE_TAGS "$FILTERED_EXCLUDE_TAGS_CSV"
  fi
fi

join_tags_csv() {
  local old_ifs="$IFS"
  IFS=","
  printf '%s' "$*"
  IFS="$old_ifs"
}

if [[ "$PLAN" == "yes" ]]; then
  if [[ -n "$RERUN_FAILED_FILE" || -n "$TARGET" ]]; then
    echo "--plan currently supports profile/tag selections only." >&2
    exit 2
  fi
  INCLUDE_TAGS_CSV=""
  EXCLUDE_TAGS_CSV=""
  if [[ ${#INCLUDE_TAGS[@]} -gt 0 ]]; then
    INCLUDE_TAGS_CSV="$(join_tags_csv "${INCLUDE_TAGS[@]}")"
  fi
  if [[ ${#EXCLUDE_TAGS[@]} -gt 0 ]]; then
    EXCLUDE_TAGS_CSV="$(join_tags_csv "${EXCLUDE_TAGS[@]}")"
  fi
  plan_args=(
    plan
    --profile-label "$PROFILE"
    --repeat "$REPEAT"
    --include-tags "$INCLUDE_TAGS_CSV"
    --exclude-tags "$EXCLUDE_TAGS_CSV"
  )
  if [[ -n "$STORE_OVERRIDE" ]]; then
    plan_args+=(--store "$STORE_OVERRIDE")
  fi
  if [[ "$SEED" == "yes" ]]; then
    plan_args+=(--seed)
  fi
  exec python3 "$PLAN_SCRIPT" "${plan_args[@]}"
fi

if [[ -z "$APK_PATH" ]]; then
  echo "--apk is required. Pass a production release APK (from 'gh release download' or './gradlew :WooCommerce:assembleVanillaRelease')." >&2
  exit 2
fi

OUTPUT_ROOT_OPTION="$OUTPUT_ROOT"
OUTPUT_ROOT="${OUTPUT_ROOT:-$DEFAULT_OUTPUT_ROOT}"
OUTPUT_DIR="$OUTPUT_ROOT/$TIMESTAMP"
RECORDINGS_DIR="$OUTPUT_DIR/recordings"
SCREENSHOTS_DIR="$OUTPUT_DIR/screenshots"
LOGS_DIR="$OUTPUT_DIR/logs"
TMP_DIR="$OUTPUT_DIR/tmp"
REPORT_FILE="$OUTPUT_DIR/report.html"
JUNIT_FILE="$OUTPUT_DIR/report.xml"
MANIFEST_FILE="$TMP_DIR/run-manifest.json"
RUN_ENV_FILE="$TMP_DIR/run-env.sh"
SWEEP_REPORT="$TMP_DIR/orphan-sweep.json"

export MAESTRO_SUITE_RUN_ID="$SUITE_RUN_ID"
mkdir -p "$LOGS_DIR" "$TMP_DIR" "$SCREENSHOTS_DIR"

echo "--- Pre-flight checks"
if ! command -v maestro >/dev/null 2>&1; then
  echo "maestro CLI not found. Run 'source .maestro/scripts/configure-toolchain.sh' in this shell first." >&2
  exit 1
fi
if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found. Ensure Android SDK platform-tools is on PATH." >&2
  exit 1
fi
python3 "$CHECK_TOOLCHAIN_SCRIPT"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi
if [[ -f "$STRINGS_ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$STRINGS_ENV_FILE"
  set +a
fi

map_store_env() {
  local target="$1"
  shift
  local source value
  for source in "$@"; do
    value="${!source:-}"
    if [[ -n "$value" ]]; then
      export "$target=$value"
      return
    fi
  done
}

select_store_env() {
  local upper
  upper="$(printf '%s' "$STORE" | tr '[:lower:]' '[:upper:]')"
  unset \
    MAESTRO_WOO_JETPACK_STORE_URL \
    MAESTRO_WOO_WPCOM_EMAIL \
    MAESTRO_WOO_WPCOM_PASSWORD \
    MAESTRO_WOO_WPCOM_USERNAME \
    MAESTRO_WOO_CONSUMER_KEY \
    MAESTRO_WOO_CONSUMER_SECRET
  map_store_env MAESTRO_WOO_JETPACK_STORE_URL "MAESTRO_WOO_${upper}_JETPACK_STORE_URL"
  map_store_env MAESTRO_WOO_WPCOM_EMAIL "MAESTRO_WOO_${upper}_WPCOM_EMAIL"
  map_store_env MAESTRO_WOO_WPCOM_PASSWORD "MAESTRO_WOO_${upper}_WPCOM_PASSWORD"
  map_store_env MAESTRO_WOO_WPCOM_USERNAME "MAESTRO_WOO_${upper}_WPCOM_USERNAME"
  map_store_env MAESTRO_WOO_CONSUMER_KEY "MAESTRO_WOO_${upper}_CONSUMER_KEY"
  map_store_env MAESTRO_WOO_CONSUMER_SECRET "MAESTRO_WOO_${upper}_CONSUMER_SECRET"
}
select_store_env

flow_tags() {
  awk '
    /^---/ { exit }
    /^tags:/ { in_tags = 1; next }
    in_tags && /^[[:space:]]*-[[:space:]]*/ {
      gsub(/^[[:space:]]*-[[:space:]]*/, "", $0)
      gsub(/[[:space:]]+$/, "", $0)
      print $0
      next
    }
    in_tags && /^[^[:space:]]/ { in_tags = 0 }
  ' "$1"
}

flow_has_any_tag() {
  local flow="$1"
  shift
  [[ $# -eq 0 ]] && return 1
  local tags tag wanted
  tags="$(flow_tags "$flow")"
  for wanted in "$@"; do
    while IFS= read -r tag; do
      [[ "$tag" == "$wanted" ]] && return 0
    done <<< "$tags"
  done
  return 1
}

url_host() {
  local value="${1:-}"
  value="${value#http://}"
  value="${value#https://}"
  value="${value%%/*}"
  value="${value%%:*}"
  printf '%s' "$value" | tr '[:upper:]' '[:lower:]'
}

flow_uses_wpcom_credentials() {
  local flow name
  local wpcom_ref_pattern
  wpcom_ref_pattern='\$\{MAESTRO_WOO_(JETPACK_STORE_URL|WPCOM_EMAIL|WPCOM_PASSWORD)\}'
  for flow in "${ORDERED_FLOWS[@]}"; do
    name="$(basename "$flow")"
    case "$name" in
      login_help.yaml|login_not_wp_site.yaml)
        continue
        ;;
    esac
    # The runner logs in itself before a flow that changes the app language or upgrades the app.
    if grep -Eq "$wpcom_ref_pattern|subflows/(ensure_logged_in|login)\\.yaml" "$flow" || flow_has_any_tag "$flow" app_locale_de app_upgrade; then
      return 0
    fi
  done
  return 1
}

read_failed_flow_names() {
  local report="$1"
  if [[ ! -f "$report" ]]; then
    echo "JUnit report not found: $report" >&2
    exit 1
  fi
  python3 - "$report" <<'PY'
import pathlib
import sys
import xml.etree.ElementTree as ET

path = pathlib.Path(sys.argv[1])
try:
    root = ET.parse(path).getroot()
except ET.ParseError as error:
    raise SystemExit(f"Could not parse JUnit report {path}: {error}")

seen = set()
for testcase in root.iter("testcase"):
    # The runner reports its own fixture cleanup as a testcase too; it is not a flow.
    if testcase.attrib.get("classname") == "maestro.teardown":
        continue
    status = testcase.find("./properties/property[@name='maestro.status']")
    is_flaky = status is not None and status.attrib.get("value") in {"FLAKY", "FLAKY_RECOVERY"}
    if testcase.find("failure") is None and testcase.find("error") is None and not is_flaky:
        continue
    name = testcase.attrib.get("name", "").strip()
    if not name or name in seen:
        continue
    seen.add(name)
    print(name)
PY
}

ORDERED_FLOWS=()
if [[ -n "$RERUN_FAILED_FILE" ]]; then
  RERUN_FAILED_NAMES=()
  # Read the names first: a failure inside a process substitution would not stop the run.
  RERUN_FAILED_OUTPUT="$(read_failed_flow_names "$RERUN_FAILED_FILE")"
  while IFS= read -r name; do
    [[ -z "$name" ]] && continue
    RERUN_FAILED_NAMES+=("$name")
  done <<< "$RERUN_FAILED_OUTPUT"
  if [[ ${#RERUN_FAILED_NAMES[@]} -eq 0 ]]; then
    echo "No failed or flaky testcases found in $RERUN_FAILED_FILE."
    exit 0
  fi
  for name in "${RERUN_FAILED_NAMES[@]}"; do
    name="${name%.yaml}.yaml"
    flow_path="$FLOWS_DIR/$name"
    if [[ ! -f "$flow_path" ]]; then
      echo "Failed testcase does not map to a flow file: $name" >&2
      exit 1
    fi
    ORDERED_FLOWS+=("$flow_path")
  done
elif [[ -n "$TARGET" ]]; then
  if [[ ! -f "$TARGET" ]]; then
    echo "Target flow not found: $TARGET" >&2
    exit 1
  fi
  ORDERED_FLOWS+=("$(cd "$(dirname "$TARGET")" && pwd)/$(basename "$TARGET")")
else
  INCLUDE_TAGS_CSV=""
  EXCLUDE_TAGS_CSV=""
  if [[ ${#INCLUDE_TAGS[@]} -gt 0 ]]; then
    INCLUDE_TAGS_CSV="$(join_tags_csv "${INCLUDE_TAGS[@]}")"
  fi
  if [[ ${#EXCLUDE_TAGS[@]} -gt 0 ]]; then
    EXCLUDE_TAGS_CSV="$(join_tags_csv "${EXCLUDE_TAGS[@]}")"
  fi
  if ! SELECTION_OUTPUT="$(
    python3 "$PLAN_SCRIPT" select \
      --include-tags "$INCLUDE_TAGS_CSV" \
      --exclude-tags "$EXCLUDE_TAGS_CSV"
  )"; then
    exit 1
  fi
  while IFS= read -r flow_path; do
    [[ -n "$flow_path" ]] && ORDERED_FLOWS+=("$flow_path")
  done <<< "$SELECTION_OUTPUT"
fi
if [[ ${#ORDERED_FLOWS[@]} -eq 0 ]]; then
  echo "No flows matched the current filters." >&2
  exit 1
fi
flow_store() {
  if [[ -n "$STORE_OVERRIDE" ]]; then
    printf '%s' "$STORE_OVERRIDE"
  elif flow_has_any_tag "$1" store_shared; then
    printf 'shared'
  else
    printf 'lab'
  fi
}

# POS flows need a tablet. When the selection also has phone flows, they run last on
# --pos-device, in the same run, so the two never share the lab store at once. A
# selection of only POS flows runs on --pos-device alone when it is given.
POS_FLOW_COUNT=0
for flow in "${ORDERED_FLOWS[@]}"; do
  if flow_has_any_tag "$flow" pos_tablet; then
    POS_FLOW_COUNT=$((POS_FLOW_COUNT + 1))
  fi
done
DEVICE_OPTION="--device"
if [[ "$POS_FLOW_COUNT" -eq ${#ORDERED_FLOWS[@]} && -n "$POS_DEVICE_SELECTOR" ]]; then
  DEVICE_SELECTOR="$POS_DEVICE_SELECTOR"
  DEVICE_OPTION="--pos-device"
  POS_DEVICE_SELECTOR=""
fi
USES_POS_DEVICE="no"
if [[ "$POS_FLOW_COUNT" -gt 0 && "$POS_FLOW_COUNT" -lt ${#ORDERED_FLOWS[@]} ]]; then
  if [[ -z "$POS_DEVICE_SELECTOR" ]]; then
    echo "The selection has POS flows, which need a tablet. Pass --pos-device with a tablet serial or AVD name." >&2
    exit 2
  fi
  USES_POS_DEVICE="yes"
fi

# Lab flows run first, then the flows that need the shared store, then the POS flows.
LAB_FLOWS=()
SHARED_FLOWS=()
POS_FLOWS=()
for flow in "${ORDERED_FLOWS[@]}"; do
  if [[ "$USES_POS_DEVICE" == "yes" ]] && flow_has_any_tag "$flow" pos_tablet; then
    POS_FLOWS+=("$flow")
  elif [[ "$(flow_store "$flow")" == "shared" ]]; then
    SHARED_FLOWS+=("$flow")
  else
    LAB_FLOWS+=("$flow")
  fi
done
ORDERED_FLOWS=(
  ${LAB_FLOWS[@]+"${LAB_FLOWS[@]}"} ${SHARED_FLOWS[@]+"${SHARED_FLOWS[@]}"} ${POS_FLOWS[@]+"${POS_FLOWS[@]}"}
)
ALL_FLOWS=("${ORDERED_FLOWS[@]}")
# POS flows are grouped by device, so the store of each flow decides its store group.
flows_on_store() {
  local flow
  for flow in "${ALL_FLOWS[@]}"; do
    [[ "$(flow_store "$flow")" == "$1" ]] && printf '%s\n' "$flow"
  done
  return 0
}
RUN_STORES=()
for store in lab shared; do
  [[ -n "$(flows_on_store "$store")" ]] && RUN_STORES+=("$store")
done

use_store_group() {
  STORE="$1"
  ORDERED_FLOWS=()
  local flow
  while IFS= read -r flow; do
    [[ -n "$flow" ]] && ORDERED_FLOWS+=("$flow")
  done <<< "$(flows_on_store "$STORE")"
  select_store_env
}

use_all_flows() {
  ORDERED_FLOWS=("${ALL_FLOWS[@]}")
}

SUITE_HAS_DESTRUCTIVE="no"
for flow in "${ORDERED_FLOWS[@]}"; do
  if flow_has_any_tag "$flow" destructive; then
    SUITE_HAS_DESTRUCTIVE="yes"
  fi
done
if [[ "$SEED" == "yes" && "$SUITE_HAS_DESTRUCTIVE" != "yes" ]]; then
  echo "No destructive flows selected; skipping fixture seeding."
  SEED="no"
fi
if [[ "$SUITE_HAS_DESTRUCTIVE" == "yes" && "$SEED" != "yes" ]]; then
  echo "Destructive flows need --seed, which creates their fixtures and deletes what they create." >&2
  exit 1
fi
if [[ "$SUITE_HAS_DESTRUCTIVE" == "yes" && "$REPEAT" -gt 1 ]]; then
  echo "Destructive flows use up the fixtures of one seed, so run them once per run instead of with --repeat." >&2
  exit 1
fi
for flow in "${ALL_FLOWS[@]}"; do
  if [[ "$(flow_store "$flow")" == "shared" ]] && flow_has_any_tag "$flow" destructive; then
    echo "Refusing to run destructive flows against the shared store." >&2
    echo "Use --store lab for destructive iteration, or remove destructive flows from the selection." >&2
    exit 1
  fi
done

# Store values come from the selected store's block, so errors name that block's variable.
scoped_env_name() {
  local upper
  upper="$(printf '%s' "$STORE" | tr '[:lower:]' '[:upper:]')"
  case "$1" in
    MAESTRO_WOO_JETPACK_STORE_URL | MAESTRO_WOO_WPCOM_EMAIL | MAESTRO_WOO_WPCOM_PASSWORD | \
      MAESTRO_WOO_WPCOM_USERNAME | MAESTRO_WOO_CONSUMER_KEY | MAESTRO_WOO_CONSUMER_SECRET)
      printf '%s' "MAESTRO_WOO_${upper}_${1#MAESTRO_WOO_}"
      ;;
    *) printf '%s' "$1" ;;
  esac
}

validate_referenced_env() {
  local missing=()
  local flow ref var
  for flow in "${ORDERED_FLOWS[@]}"; do
    while IFS= read -r ref; do
      [[ -z "$ref" ]] && continue
      var="$ref"
      if [[ -z "${!var:-}" ]]; then
        missing+=("$(scoped_env_name "$var")")
      fi
    done < <(grep -Eoh '\$\{MAESTRO_WOO_[A-Z0-9_]+\}' "$flow" | sed 's/[${}]//g' | sort -u)
  done
  if flow_uses_wpcom_credentials; then
    for var in MAESTRO_WOO_JETPACK_STORE_URL MAESTRO_WOO_WPCOM_EMAIL MAESTRO_WOO_WPCOM_PASSWORD; do
      if [[ -z "${!var:-}" ]]; then
        missing+=("$(scoped_env_name "$var")")
      fi
    done
  fi
  if [[ ${#missing[@]} -gt 0 ]]; then
    printf '%s\n' "${missing[@]}" | sort -u | sed 's/^/Missing required env var: /' >&2
    echo "Populate $ENV_FILE from .maestro/env.example. Values are intentionally not echoed." >&2
    exit 1
  fi
}
for store in "${RUN_STORES[@]}"; do
  use_store_group "$store"
  validate_referenced_env
done
use_all_flows

RECORDER_PID=""
CLEANUP_DONE="no"
CLEANUP_STATUS="NOT_REQUESTED"
CLEANUP_ERROR=""

DEVICE_SERIALS=()
while read -r serial state _rest; do
  if [[ "${state:-}" == "device" ]]; then
    DEVICE_SERIALS+=("$serial")
  fi
done < <(adb devices)

EMULATOR="${ANDROID_HOME:-$HOME/Library/Android/sdk}/emulator/emulator"
# Emulators this run started, stopped again when it ends.
STARTED_SERIALS=()

is_attached() {
  local serial
  for serial in ${DEVICE_SERIALS[@]+"${DEVICE_SERIALS[@]}"}; do
    [[ "$serial" == "$1" ]] && return 0
    [[ "$(adb -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | head -n 1 || true)" == "$1" ]] && return 0
  done
  return 1
}

# Whether adb still lists the device as connected.
device_listed() {
  adb devices 2>/dev/null | tr -d '\r' | awk -v serial="$1" '$1 == serial && $2 == "device" { found = 1 } END { exit !found }'
}

# Emulators this run shut down on purpose, which must not count as lost.
STOPPED_SERIALS=" "

# Checks twice, so a device that is offline for a moment doesn't count as lost.
device_connected() {
  [[ "$STOPPED_SERIALS" == *" $1 "* ]] && return 0
  device_listed "$1" && return 0
  sleep 2
  device_listed "$1"
}

is_avd() {
  "$EMULATOR" -list-avds 2>/dev/null | grep -qx "$1"
}

# Starts an AVD and prints its serial once it has booted.
start_avd() {
  local avd="$1" serial attempt
  nohup "$EMULATOR" -avd "$avd" -no-snapshot-save -no-boot-anim -no-audio </dev/null >"$TMP_DIR/emulator-$avd.log" 2>&1 &
  for attempt in $(seq 1 120); do
    for serial in $(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }'); do
      if [[ "$(adb -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | head -n 1 || true)" == "$avd" &&
        "$(adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == "1" ]]; then
        printf '%s' "$serial"
        return
      fi
    done
    sleep 5
  done
  echo "The $avd emulator did not finish booting." >&2
  exit 1
}

resolve_device() {
  local selector="$1"
  local option="${2:---device}"
  local serial avd
  if [[ ${#DEVICE_SERIALS[@]} -eq 0 ]]; then
    echo "No Android device/emulator connected. Start one and retry." >&2
    exit 1
  fi
  if [[ -n "$selector" ]]; then
    for serial in "${DEVICE_SERIALS[@]}"; do
      if [[ "$serial" == "$selector" ]]; then
        printf '%s' "$serial"
        return
      fi
      avd="$(adb -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | head -n 1 || true)"
      if [[ "$avd" == "$selector" ]]; then
        printf '%s' "$serial"
        return
      fi
    done
    echo "No attached device matched $option $selector" >&2
    exit 1
  fi
  if [[ ${#DEVICE_SERIALS[@]} -eq 1 ]]; then
    # The run clears the app's data, so only an emulator is picked without asking.
    if [[ "${DEVICE_SERIALS[0]}" == emulator-* ]]; then
      printf '%s' "${DEVICE_SERIALS[0]}"
      return
    fi
    echo "${DEVICE_SERIALS[0]} is not an emulator. Pass --device ${DEVICE_SERIALS[0]} to run on it anyway." >&2
    exit 1
  fi
  echo "Multiple Android devices are connected:" >&2
  local index=1
  for serial in "${DEVICE_SERIALS[@]}"; do
    avd="$(adb -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | head -n 1 || true)"
    echo "  $index) $serial ${avd:+($avd)}" >&2
    index=$((index + 1))
  done
  if [[ ! -t 0 ]]; then
    echo "Pass --device when multiple devices are connected." >&2
    exit 1
  fi
  read -r -p "Select device number: " selected
  if ! [[ "$selected" =~ ^[0-9]+$ ]] || [[ "$selected" -lt 1 || "$selected" -gt ${#DEVICE_SERIALS[@]} ]]; then
    echo "Invalid device selection." >&2
    exit 1
  fi
  printf '%s' "${DEVICE_SERIALS[$((selected - 1))]}"
}

if [[ -n "$DEVICE_SELECTOR" ]] && ! is_attached "$DEVICE_SELECTOR" && is_avd "$DEVICE_SELECTOR"; then
  echo "--- Starting the $DEVICE_SELECTOR emulator"
  started_serial="$(start_avd "$DEVICE_SELECTOR")"
  STARTED_SERIALS+=("$started_serial")
  DEVICE_SERIALS+=("$started_serial")
fi
PHONE_SERIAL="$(resolve_device "$DEVICE_SELECTOR" "$DEVICE_OPTION")"
RUN_DEVICES=("$PHONE_SERIAL")
POS_DEVICE_SERIAL=""
POS_DEVICE_AVD=""
if [[ "$USES_POS_DEVICE" == "yes" ]]; then
  if ! is_attached "$POS_DEVICE_SELECTOR" && is_avd "$POS_DEVICE_SELECTOR"; then
    # Started when the POS flows begin, so only one emulator runs the flows at a time.
    POS_DEVICE_AVD="$POS_DEVICE_SELECTOR"
  else
    POS_DEVICE_SERIAL="$(resolve_device "$POS_DEVICE_SELECTOR" --pos-device)"
    if [[ "$POS_DEVICE_SERIAL" == "$PHONE_SERIAL" ]]; then
      echo "--pos-device must be a different device than --device." >&2
      exit 2
    fi
    RUN_DEVICES+=("$POS_DEVICE_SERIAL")
  fi
fi
DEVICE_SERIAL="$PHONE_SERIAL"
MAESTRO_DEVICE_ARGS=(--device "$DEVICE_SERIAL")
echo "Device: $PHONE_SERIAL"
[[ -n "$POS_DEVICE_SERIAL" ]] && echo "POS device: $POS_DEVICE_SERIAL"
[[ -n "$POS_DEVICE_AVD" ]] && echo "POS device: $POS_DEVICE_AVD, started for the POS flows"
echo "--- Checking device language"
for serial in "${RUN_DEVICES[@]}"; do
  python3 "$CHECK_DEVICE_LOCALE_SCRIPT" --device "$serial"
done

ANIMATION_KEYS=(window_animation_scale transition_animation_scale animator_duration_scale)
# One entry per device and key, in RUN_DEVICES order.
ORIGINAL_ANIMATION_VALUES=()
# Google Password Manager's save sheet covers the app after a password is typed.
ORIGINAL_AUTOFILL_SERVICES=()
PREPARED_DEVICES=0

prepare_device_settings() {
  local serial="$1" key value
  for key in "${ANIMATION_KEYS[@]}"; do
    value="$(adb -s "$serial" shell settings get global "$key" 2>/dev/null | tr -d '\r' || true)"
    ORIGINAL_ANIMATION_VALUES+=("${value:-1}")
    adb -s "$serial" shell settings put global "$key" 0 >/dev/null
  done
  value="$(adb -s "$serial" shell settings get secure autofill_service 2>/dev/null | tr -d '\r' || true)"
  ORIGINAL_AUTOFILL_SERVICES+=("$value")
  adb -s "$serial" shell settings put secure autofill_service null >/dev/null
  PREPARED_DEVICES=$((PREPARED_DEVICES + 1))
}

restore_device_settings() {
  local index=0 serial key value autofill offset
  while [[ "$index" -lt "$PREPARED_DEVICES" ]]; do
    serial="${RUN_DEVICES[$index]}"
    offset=$((index * ${#ANIMATION_KEYS[@]}))
    for key in "${ANIMATION_KEYS[@]}"; do
      value="${ORIGINAL_ANIMATION_VALUES[$offset]:-1}"
      adb -s "$serial" shell settings put global "$key" "$value" >/dev/null 2>&1 || true
      offset=$((offset + 1))
    done
    autofill="${ORIGINAL_AUTOFILL_SERVICES[$index]:-}"
    if [[ -z "$autofill" || "$autofill" == "null" ]]; then
      adb -s "$serial" shell settings delete secure autofill_service >/dev/null 2>&1 || true
    else
      adb -s "$serial" shell settings put secure autofill_service "$autofill" >/dev/null 2>&1 || true
    fi
    index=$((index + 1))
  done
}

prepare_device_media_fixture() {
  local flow selected="no"
  for flow in "${ORDERED_FLOWS[@]}"; do
    if [[ "$(basename "$flow")" == "products_media_upload.yaml" ]]; then
      selected="yes"
      break
    fi
  done
  [[ "$selected" == "yes" ]] || return 0

  if [[ ! -f "$MEDIA_FIXTURE" ]]; then
    echo "Device media fixture not found at: $MEDIA_FIXTURE" >&2
    exit 1
  fi

  echo "--- Preparing deterministic device media fixture"
  adb -s "$DEVICE_SERIAL" shell mkdir -p /sdcard/Pictures >/dev/null
  adb -s "$DEVICE_SERIAL" push "$MEDIA_FIXTURE" "$MEDIA_FIXTURE_DEVICE_PATH" >/dev/null
  adb -s "$DEVICE_SERIAL" shell am broadcast \
    -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
    -d "file://$MEDIA_FIXTURE_DEVICE_PATH" >/dev/null
}

stop_screenrecord() {
  adb -s "$DEVICE_SERIAL" shell "pkill -INT screenrecord 2>/dev/null || true" >/dev/null 2>&1 || true
  sleep 1
}

collapse_system_ui() {
  adb -s "$DEVICE_SERIAL" shell cmd statusbar collapse >/dev/null 2>&1 || true
}

# WordPress.com asks for a verification code when the account is flagged, or when it has
# 2FA on. Maestro writes each failed step's screen hierarchy under its debug output, and the
# highest-numbered step is the screen the flow stopped on.
detect_wpcom_verification_challenge() {
  local debug_dir="$1"
  local code
  read -r -d '' code <<'PY' || true
import pathlib
import re
import sys

files = list(pathlib.Path(sys.argv[1]).glob("**/screen-hierarchy/*.json"))
if not files:
    raise SystemExit(0)


def step_order(path):
    match = re.search(r"step-(\d+)", path.name)
    return (int(match.group(1)), path.name) if match else (0, path.name)


text = max(files, key=step_order).read_text(encoding="utf-8", errors="replace")
lower = text.lower()
two_factor_prompts = (
    "enter a verification code to continue",
    "enter the verification code from your authenticator app",
    "enter the verification code in the sms",
    "enter the verification code from the message",
)
if "check your email for a verification code from wordpress.com" in lower:
    print("email")
elif "login_2fa_row" in text or any(prompt in lower for prompt in two_factor_prompts):
    print("2fa")
PY
  python3 -c "$code" "$debug_dir"
}

wpcom_auth_block_message() {
  case "$1" in
    email) echo "WordPress.com requested an email verification code for the $2 store account (account is likely flagged; clear the flag and rerun)" ;;
    2fa) echo "WordPress.com requested a 2FA verification code for the $2 store account (disable 2FA on the test account)" ;;
  esac
}

# Kept in a file, because the lanes run in subshells and a block one lane hits must
# also stop the other lane from logging in to the same account.
mark_store_auth_blocked() {
  case "$1" in
    lab | shared) printf '%s' "$2" >"$TMP_DIR/auth-block-$1" ;;
  esac
}

store_auth_block_error() {
  case "$1" in
    lab | shared) cat "$TMP_DIR/auth-block-$1" 2>/dev/null || true ;;
  esac
}

# Only flows that log in to WordPress.com are skipped once their store is blocked.
single_flow_uses_wpcom_credentials() {
  local flow="$1" pattern
  pattern='\$\{MAESTRO_WOO_(JETPACK_STORE_URL|WPCOM_PASSWORD|WPCOM_USERNAME|LAB_WPCOM_PASSWORD|LAB_WPCOM_USERNAME)\}|subflows/(ensure_logged_in|login)\.yaml'
  case "$(basename "$flow")" in
    login_wrong_credentials.yaml) return 1 ;;
  esac
  if grep -Eq "$pattern" "$flow" || flow_has_any_tag "$flow" app_locale_de app_upgrade push_new_order; then
    return 0
  fi
  return 1
}

# Maestro cannot change the app's language, so the runner logs in first, in English,
# and then sets it for flows tagged app_locale_de.
APP_LOCALE_SET=""
set_app_locale() {
  log_in_before_flow "$2" || true
  if [[ -n "$LAST_PREFLOW_AUTH_BLOCK" ]]; then
    return 0
  fi
  # A failure here fails only this flow, not the whole run.
  if adb -s "$DEVICE_SERIAL" shell cmd locale set-app-locales "$APP_ID" --locales "$1" >/dev/null 2>&1; then
    APP_LOCALE_SET="$DEVICE_SERIAL"
  else
    echo "  could not set the app language to $1"
  fi
}

LAST_PREFLOW_AUTH_BLOCK=""
LAST_PREFLOW_AUTH_ERROR=""
ACTIVE_LOGIN_DEBUG_DIR=""
log_in_before_flow() {
  local log_file="$LOGS_DIR/${1}_login_before_flow.log" status=0 auth_block=""
  local login_debug_dir
  login_debug_dir="$(mktemp -d "${TMPDIR:-/tmp}/woo-maestro-login.XXXXXX")"
  ACTIVE_LOGIN_DEBUG_DIR="$login_debug_dir"
  LAST_PREFLOW_AUTH_BLOCK=""
  LAST_PREFLOW_AUTH_ERROR=""
  "${MAESTRO_PROCESS_ENV_ARGS[@]}" maestro test "${MAESTRO_DEVICE_ARGS[@]}" "${MAESTRO_ENV_ARGS[@]}" \
    --debug-output "$login_debug_dir" --flatten-debug-output \
    "$REPO_ROOT/.maestro/subflows/ensure_logged_in.yaml" >"$log_file" 2>&1 || status=$?
  if [[ "$status" -ne 0 ]]; then
    echo "  logging in before the flow failed, see logs/$(basename "$log_file")"
    auth_block="$(detect_wpcom_verification_challenge "$login_debug_dir" || true)"
    if [[ -n "$auth_block" ]]; then
      LAST_PREFLOW_AUTH_BLOCK="$auth_block"
      LAST_PREFLOW_AUTH_ERROR="$(wpcom_auth_block_message "$auth_block" "$ACTIVE_STORE")"
      echo "  $LAST_PREFLOW_AUTH_ERROR"
      mark_store_auth_blocked "$ACTIVE_STORE" "$LAST_PREFLOW_AUTH_ERROR"
    fi
  fi
  rm -rf "$login_debug_dir"
  ACTIVE_LOGIN_DEBUG_DIR=""
  scrub_log "$log_file"
  return "$status"
}

# Maestro cannot install apps, so for a flow tagged app_upgrade the runner installs the
# latest release, logs in, and installs the --apk build over it. The flow reads
# APP_UPGRADED to know the upgrade happened.
APP_UPGRADED="no"
upgrade_app() {
  if python3 "$ENSURE_RELEASE_APP_SCRIPT" --device "$DEVICE_SERIAL" --latest-release \
    && log_in_before_flow "$1" \
    && python3 "$ENSURE_RELEASE_APP_SCRIPT" --device "$DEVICE_SERIAL" --upgrade-to "$APK_PATH"; then
    APP_UPGRADED="yes"
    return 0
  fi
  # The device may now have the release or no app, so put the --apk build back for the next flows.
  echo "  the upgrade could not be set up, so the --apk build is installed again"
  ensure_release_app_or_abort "the upgrade could not be set up, and putting the --apk build back on $DEVICE_SERIAL failed" \
    --device "$DEVICE_SERIAL" --apk "$APK_PATH"
}

# A push only reaches a signed-in device, so for a flow tagged push_new_order the
# runner logs in first and then creates an order. The flow finds the order's push
# by PUSH_ORDER_TOTAL and checks it opens PUSH_ORDER_NUMBER.
PUSH_ORDER_NUMBER=""
PUSH_ORDER_TOTAL=""
create_push_order() {
  local order
  log_in_before_flow "$1" || return 0
  if order="$("$SEED_SCRIPT" push-order --store lab --run-id "$SUITE_RUN_ID" --manifest "$MANIFEST_FILE")"; then
    read -r PUSH_ORDER_NUMBER PUSH_ORDER_TOTAL <<< "$order"
  else
    echo "  creating the order for the push failed"
  fi
}

# The flows on the store without Jetpack connect it to WordPress.com or install
# Jetpack, so for a flow tagged no_jetpack_store the runner resets the store first.
# It clears auto_login, which makes Jurassic Ninja send the site's first login to
# wp-admin instead of where the app asked, so the app's login gets a redirect it
# can't follow. If Jetpack is active, wp-cli deregisters the site on WordPress.com,
# then Jetpack is uninstalled and the site's own connection is removed, as Jurassic
# Ninja keeps the site ID. The check runs in a separate wp-cli call, as the
# previous one still holds the removed tokens. The flow checks
# NO_JETPACK_DISCONNECTED first.
NO_JETPACK_DISCONNECTED="no"
reset_no_jetpack_store() {
  if disconnect_jn_site "${MAESTRO_WOO_NO_JETPACK_SITE_URL:-}" "${MAESTRO_WOO_NO_JETPACK_SITE_ADMIN_PASSWORD:-}" \
    'wp option update auto_login 0 >/dev/null 2>&1; wp plugin is-active jetpack >/dev/null 2>&1 && wp jetpack disconnect blog >/dev/null 2>&1; wp plugin uninstall jetpack --deactivate >/dev/null 2>&1; wp eval '\''$options = get_option( "jetpack_options" ); unset( $options["id"], $options["master_user"] ); update_option( "jetpack_options", $options ); $tokens = get_option( "jetpack_private_options" ); unset( $tokens["blog_token"], $tokens["user_tokens"] ); update_option( "jetpack_private_options", $tokens );'\'' && wp eval '\''$manager = new Automattic\Jetpack\Connection\Manager(); echo $manager->is_connected() || $manager->has_connected_owner() ? "CONNECTED" : "DISCONNECTED";'\'''; then
    NO_JETPACK_DISCONNECTED="yes"
  else
    echo "  resetting the store without Jetpack failed"
  fi
}

# The Jetpack-not-connected login flow connects Jetpack from the app, so for a flow
# tagged jetpack_not_connected the runner disconnects Jetpack first, after clearing
# auto_login as for the store without Jetpack: wp-cli deregisters the site on
# WordPress.com, then the site's own connection is removed, as Jurassic Ninja keeps
# the site ID. The check runs in a separate wp-cli call, as the previous one still
# holds the removed tokens. The flow checks JETPACK_DISCONNECTED first.
JETPACK_DISCONNECTED="no"
disconnect_jetpack_not_connected_store() {
  if disconnect_jn_site "${MAESTRO_WOO_JETPACK_NOT_CONNECTED_SITE_URL:-}" \
    "${MAESTRO_WOO_JETPACK_NOT_CONNECTED_SITE_ADMIN_PASSWORD:-}" \
    'wp option update auto_login 0 >/dev/null 2>&1; wp jetpack disconnect blog >/dev/null 2>&1; wp eval '\''$options = get_option( "jetpack_options" ); unset( $options["id"], $options["master_user"] ); update_option( "jetpack_options", $options ); $tokens = get_option( "jetpack_private_options" ); unset( $tokens["blog_token"], $tokens["user_tokens"] ); update_option( "jetpack_private_options", $tokens );'\'' && wp eval '\''$manager = new Automattic\Jetpack\Connection\Manager(); echo $manager->is_connected() || $manager->has_connected_owner() ? "CONNECTED" : "DISCONNECTED";'\'''; then
    JETPACK_DISCONNECTED="yes"
  else
    echo "  disconnecting Jetpack on the store with Jetpack not connected failed"
  fi
}

# Runs a wp-cli command on a Jurassic Ninja site that prints DISCONNECTED once the
# site has no WordPress.com connection left. SSH to Jurassic Ninja sometimes drops
# a session, so it tries a few times.
disconnect_jn_site() {
  local site="${1#*://}" password="$2" command="$3" result
  site="${site%%/*}"
  for _ in 1 2 3; do
    result="$(JN_SSH_PASS="$password" "$JN_SSH_SCRIPT" "$site" "$command" 2>/dev/null | tr -d '\r' || true)"
    [[ "$result" == *DISCONNECTED* ]] && return 0
  done
  return 1
}

# Maestro cannot remove a home screen widget, so the runner drags any Woo widget
# to the launcher's Remove target before and after flows tagged home_widget.
remove_home_widgets() {
  local attempt bounds x1 y1 x2 y2 width
  adb -s "$DEVICE_SERIAL" shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
  # The app's own views share the widget's package, so read the screen only once
  # the launcher is in front.
  for attempt in 1 2 3 4 5 6 7 8 9 10; do
    adb -s "$DEVICE_SERIAL" shell dumpsys activity activities 2>/dev/null \
      | grep -q "topResumedActivity.*launcher" && break
    sleep 1
  done
  if ! adb -s "$DEVICE_SERIAL" shell dumpsys activity activities 2>/dev/null \
    | grep -q "topResumedActivity.*launcher"; then
    echo "  warning: the launcher didn't open, so Woo widgets weren't removed"
    return 0
  fi
  width="$(adb -s "$DEVICE_SERIAL" shell wm size | sed -n 's/.*: \([0-9]*\)x[0-9]*.*/\1/p' | tail -1 || true)"
  for attempt in 1 2 3 4 5 6; do
    sleep 1
    if ! adb -s "$DEVICE_SERIAL" shell uiautomator dump /sdcard/maestro_widgets.xml >/dev/null 2>&1; then
      echo "  warning: couldn't read the home screen, so Woo widgets weren't removed"
      return 0
    fi
    bounds="$(adb -s "$DEVICE_SERIAL" shell cat /sdcard/maestro_widgets.xml 2>/dev/null \
      | grep -o 'package="com.woocommerce.android"[^>]*bounds="[^"]*"' \
      | head -n 1 | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/' || true)"
    [[ -n "$bounds" ]] || break
    if [[ "$attempt" -eq 6 ]]; then
      echo "  warning: a Woo widget is still on the home screen"
      break
    fi
    read -r x1 y1 x2 y2 <<< "$bounds"
    # The first Woo node is a widget's root. A drag from its title row doesn't
    # pick it up, so drag from its middle.
    adb -s "$DEVICE_SERIAL" shell input draganddrop \
      $(((x1 + x2) / 2)) $(((y1 + y2) / 2)) $((${width:-1080} / 2)) 300 2500 >/dev/null 2>&1 || true
    # The launcher hides the other widgets while it settles after a removal.
    sleep 3
  done
  adb -s "$DEVICE_SERIAL" shell rm -f /sdcard/maestro_widgets.xml >/dev/null 2>&1 || true
}

reset_app_locale() {
  if [[ -n "$APP_LOCALE_SET" ]]; then
    adb -s "$APP_LOCALE_SET" shell cmd locale set-app-locales "$APP_ID" --locales "" >/dev/null 2>&1 || true
    APP_LOCALE_SET=""
  fi
}

xml_escape() {
  python3 -c 'import html,sys; print(html.escape(sys.stdin.read()), end="")'
}

join_csv() {
  local old_ifs="$IFS"
  IFS=","
  printf '%s' "$*"
  IFS="$old_ifs"
}

shell_arg() {
  local value="$1"
  if [[ "$value" =~ ^[A-Za-z0-9_./:=,+@%-]+$ ]]; then
    printf '%s' "$value"
  else
    printf "'%s'" "$(printf '%s' "$value" | sed "s/'/'\\\\''/g")"
  fi
}

render_command() {
  local first="yes"
  local arg
  for arg in "$@"; do
    if [[ "$first" == "yes" ]]; then
      first="no"
    else
      printf ' '
    fi
    shell_arg "$arg"
  done
}

# A profile that later tag options changed is written as the tags it resolved to.
selection_args() {
  if [[ -n "$PROFILE" && "$TAGS_AFTER_PROFILE" == "no" ]]; then
    printf '%s\0%s\0' --profile "$PROFILE"
    if [[ "$INCLUDE_QUARANTINE" == "yes" ]]; then
      printf '%s\0' --include-quarantine
    fi
    return
  fi
  if [[ ${#INCLUDE_TAGS[@]} -gt 0 ]]; then
    printf '%s\0%s\0' --include-tags "$(join_csv "${INCLUDE_TAGS[@]}")"
  fi
  if [[ ${#EXCLUDE_TAGS[@]} -gt 0 ]]; then
    printf '%s\0%s\0' --exclude-tags "$(join_csv "${EXCLUDE_TAGS[@]}")"
  else
    # The runner rejects an empty --exclude-tags, and without the option it skips
    # quarantine.
    printf '%s\0' --include-quarantine
  fi
}

# A single flow or a rerun of an earlier report narrows the tag selection.
target_args() {
  if [[ -n "$TARGET" ]]; then
    printf '%s\0' "$TARGET"
  elif [[ -n "$RERUN_FAILED_FILE" ]]; then
    printf '%s\0%s\0' --rerun-failed "$RERUN_FAILED_FILE"
  fi
}

# Takes an optional repeat count, for a command that must not repeat the selection.
common_run_args() {
  local repeat="${1:-$REPEAT}"
  if [[ -n "$STORE_OVERRIDE" ]]; then
    printf '%s\0%s\0' --store "$STORE_OVERRIDE"
  fi
  if [[ -n "$DEVICE_SELECTOR" ]]; then
    printf '%s\0%s\0' --device "$DEVICE_SELECTOR"
  fi
  if [[ -n "$POS_DEVICE_SELECTOR" ]]; then
    printf '%s\0%s\0' --pos-device "$POS_DEVICE_SELECTOR"
  fi
  if [[ -n "$APK_PATH" ]]; then
    printf '%s\0%s\0' --apk "$APK_PATH"
  fi
  printf '%s\0%s\0' --repeat "$repeat"
  if [[ -n "$OUTPUT_ROOT_OPTION" ]]; then
    printf '%s\0%s\0' --output-dir "$OUTPUT_ROOT_OPTION"
  fi
  if [[ "$PARALLEL" == "no" ]]; then
    printf '%s\0' --no-parallel
  fi
  if [[ "$SEED" == "yes" ]]; then
    printf '%s\0' --seed
  else
    printf '%s\0' --no-seed
  fi
  printf '%s\0' --no-open
}

build_current_command() {
  local args=(".maestro/scripts/run-smoke-tests.sh")
  local value
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(target_args)
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(selection_args)
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(common_run_args)
  render_command "${args[@]}"
}

# Takes an optional report, defaulting to this run's, and repeat count.
build_rerun_failed_command() {
  local report="${1:-$JUNIT_FILE}" repeat="${2:-$REPEAT}"
  local args=(".maestro/scripts/run-smoke-tests.sh" "--rerun-failed" "$report")
  local value
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(selection_args)
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(common_run_args "$repeat")
  render_command "${args[@]}"
}

build_doctor_command() {
  local args=(".maestro/scripts/doctor.sh")
  local value
  while IFS= read -r -d '' value; do
    args+=("$value")
  done < <(selection_args)
  if [[ -n "$STORE_OVERRIDE" ]]; then
    args+=(--store "$STORE_OVERRIDE")
  fi
  args+=(--device "${DEVICE_SELECTOR:-$PHONE_SERIAL}")
  if [[ -n "$POS_DEVICE_SELECTOR" ]]; then
    args+=(--pos-device "$POS_DEVICE_SELECTOR")
  fi
  if [[ "$SEED" == "yes" ]]; then
    args+=(--seed)
  fi
  render_command "${args[@]}"
}

# What stopped the run, for the summary the EXIT trap prints. abort() names the
# cause for the failures the runner expects; the ERR trap records any other command
# that stopped the run under set -e.
INTERRUPT_REASON=""
ERROR_REASON=""
FLOWS_STARTED="no"
RUN_COMPLETED="no"
LANES_DIR="$TMP_DIR/lanes"
LANE_NAMES=()
STARTED_LANES=()
LANE_OUTPUT_PIDS=()
RUN_FLOWS=()
RESULTS=()
RESULTS_LOG="$TMP_DIR/results.log"
REMAINING_FILE="$OUTPUT_DIR/remaining.xml"
INTERRUPTION_HTML=""

abort() {
  INTERRUPT_REASON="$1"
  exit 1
}

# A failure inside a command substitution sets ERROR_REASON in that subshell only, so
# only a failure that stops this shell reaches the summary.
on_error() {
  local status="$1" line="$2" command="$3" where="${FUNCNAME[1]:-main}"
  command="${command//$'\n'/ }"
  if [[ ${#command} -gt 160 ]]; then
    command="${command:0:157}..."
  fi
  ERROR_REASON="command failed with exit status $status (run-smoke-tests.sh:$line, in $where): $command"
}

# Runs ensure_release_app.py and stops the run with its error line when it fails.
ensure_release_app_or_abort() {
  local context="$1"
  shift
  local stderr_file
  stderr_file="$(mktemp "$TMP_DIR/ensure-release-app.XXXXXX")"
  if python3 "$ENSURE_RELEASE_APP_SCRIPT" "$@" 2>"$stderr_file"; then
    cat "$stderr_file" >&2
    return 0
  fi
  cat "$stderr_file" >&2
  abort "$context: $(grep -v '^[[:space:]]*$' "$stderr_file" | tail -n 1 | sed 's/^Production release app check failed: //')"
}

# Checkpoints a flow's result to tmp/results.log as soon as the flow finishes, so the
# run keeps it when a lane or the whole run stops later. Each lane runs in a subshell,
# so this file, not an array, is how results reach the run. A line is far shorter than
# PIPE_BUF, so appends from two lanes don't interleave.
record_result() {
  printf '%s\n' "$1" >>"$RESULTS_LOG"
  rm -f "${LANE_STATE:-}.current"
}

# Reads the results the lanes checkpointed, in run order rather than the order the two
# lanes finished them in.
collect_results() {
  local line lines=() repeat flow name result_repeat result_name
  RESULTS=()
  [[ -f "$RESULTS_LOG" ]] || return 0
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ -n "$line" ]] && lines+=("$line")
  done <"$RESULTS_LOG"
  for repeat in $(seq 1 "$REPEAT"); do
    for flow in ${RUN_FLOWS[@]+"${RUN_FLOWS[@]}"}; do
      name="$(basename "$flow" .yaml)"
      for line in ${lines[@]+"${lines[@]}"}; do
        IFS='|' read -r _ result_repeat result_name _ <<<"$line"
        if [[ "$result_repeat" == "$repeat" && "$result_name" == "$name" ]]; then
          RESULTS+=("$line")
        fi
      done
    done
  done
}

count_results() {
  local result status
  PASSED=0
  FLAKY=0
  FAILED=0
  for result in ${RESULTS[@]+"${RESULTS[@]}"}; do
    status="${result%%|*}"
    case "$status" in
      PASS) PASSED=$((PASSED + 1)) ;;
      FLAKY | FLAKY_RECOVERY) PASSED=$((PASSED + 1)); FLAKY=$((FLAKY + 1)) ;;
      FAIL) FAILED=$((FAILED + 1)) ;;
    esac
  done
}

# Called from the EXIT trap when the run stops early. Says what stopped it and, once
# flows have started, writes a partial report plus remaining.xml, which lists the flow
# that was running and every flow that never started, for --rerun-failed.
report_interruption() {
  local exit_code="$1" reason stopped_at position flow repeat name result not_run=0 command
  local flow_count=${#RUN_FLOWS[@]} seen=" " remaining=()
  reason="${INTERRUPT_REASON:-$ERROR_REASON}"
  echo
  if [[ "$FLOWS_STARTED" != "yes" ]]; then
    # The runner's own checks already explain an early exit without a recorded cause.
    [[ -z "$reason" ]] && return 0
    echo "--- Run stopped before the first flow"
    echo "Cause: $reason"
    echo "Fix the cause, then run the same command again:"
    echo "  $(build_current_command)"
    return 0
  fi
  reason="${reason:-the runner exited with status $exit_code; see the output above}"

  stop_lanes
  collect_results
  count_results

  # A flow that a lane was running when the run stopped is INTERRUPTED.
  local lane state label base stopped=() done_runs=" "
  for lane in ${LANE_NAMES[@]+"${LANE_NAMES[@]}"}; do
    [[ -f "$LANES_DIR/$lane.current" ]] || continue
    IFS='|' read -r label repeat base <"$LANES_DIR/$lane.current"
    stopped+=("$label $base")
    RESULTS+=("INTERRUPTED|$repeat|$base|0|||$reason|0")
    remaining+=("$base")
    seen="$seen$base "
    done_runs="$done_runs$repeat:$base "
  done
  # The cause a lane recorded is more precise than the exit status of the run. When both
  # lanes stopped on their own, each cause is named.
  if [[ -z "${INTERRUPT_REASON:-}${ERROR_REASON:-}" ]]; then
    local lane_reasons="" lane_reason
    for lane in ${LANE_NAMES[@]+"${LANE_NAMES[@]}"}; do
      if [[ -f "$LANES_DIR/$lane.stopped" ]]; then
        lane_reason="$(cat "$LANES_DIR/$lane.stopped")"
        if [[ ${#LANE_NAMES[@]} -gt 1 ]]; then
          lane_reason="$lane_reason (in the $lane lane)"
        fi
        lane_reasons="${lane_reasons:+$lane_reasons; }$lane_reason"
      fi
    done
    reason="${lane_reasons:-$reason}"
  fi
  if [[ ${#stopped[@]} -gt 0 ]]; then
    stopped_at="$(printf '%s, ' "${stopped[@]}")"
    stopped_at="${stopped_at%, }"
  else
    stopped_at="between flows, after $((PASSED + FAILED)) of $TOTAL_RUNS"
  fi
  # Every flow execution with no result yet is NOT_RUN.
  for result in ${RESULTS[@]+"${RESULTS[@]}"}; do
    IFS='|' read -r state repeat name _ <<<"$result"
    done_runs="$done_runs$repeat:$name "
  done
  for ((position = 1; position <= TOTAL_RUNS; position++)); do
    flow="${RUN_FLOWS[$(((position - 1) % flow_count))]}"
    repeat=$(((position - 1) / flow_count + 1))
    name="$(basename "$flow" .yaml)"
    [[ "$done_runs" == *" $repeat:$name "* ]] && continue
    RESULTS+=("NOT_RUN|$repeat|$name|0||||0")
    not_run=$((not_run + 1))
    if [[ "$seen" != *" $name "* ]]; then
      remaining+=("$name")
      seen="$seen$name "
    fi
  done

  if [[ ${#remaining[@]} -gt 0 ]]; then
    {
      printf '<?xml version="1.0" encoding="UTF-8"?>\n'
      printf '<testsuite name="woocommerce-android-maestro-smoke-remaining" tests="%d" failures="%d">\n' \
        "${#remaining[@]}" "${#remaining[@]}"
      for name in "${remaining[@]}"; do
        printf '  <testcase classname="maestro.remaining" name="%s"><failure message="NOT_FINISHED">the run was interrupted</failure></testcase>\n' "$name"
      done
      printf '</testsuite>\n'
    } >"$REMAINING_FILE"
    # Each remaining flow runs once: --rerun-failed does not carry repeats over.
    command="$(build_rerun_failed_command "$REMAINING_FILE" 1)"
  fi

  SUITE_DURATION=$(($(date +%s) - SUITE_START))
  CLEANUP_FAILED=0
  if [[ "$CLEANUP_STATUS" == "FAIL" ]]; then
    CLEANUP_FAILED=1
    CLEANUP_ERROR="fixture cleanup failed; see the output above"
  fi
  REPORT_TOTAL_RUNS=$((TOTAL_RUNS + CLEANUP_FAILED))
  REPORT_FAILURES=$((FAILED + CLEANUP_FAILED))
  INTERRUPTION_HTML="<section class=\"interruption\"><h2>Run interrupted</h2>"
  INTERRUPTION_HTML+="<p><strong>Stopped at:</strong> $(printf '%s' "$stopped_at" | xml_escape)<br>"
  INTERRUPTION_HTML+="<strong>Cause:</strong> $(printf '%s' "$reason" | xml_escape)</p>"
  if [[ -n "${command:-}" ]]; then
    INTERRUPTION_HTML+="<p>Fix the cause, then run the ${#remaining[@]} flow(s) that didn't finish:</p>"
    INTERRUPTION_HTML+="<pre><code>$(printf '%s' "$command" | xml_escape)</code></pre>"
  fi
  INTERRUPTION_HTML+="</section>"$'\n'
  write_reports

  echo "--- Run interrupted"
  echo "Stopped at: $stopped_at"
  echo "Cause:      $reason"
  echo "Finished:   $((PASSED + FAILED)) of $TOTAL_RUNS flow executions ($PASSED passed, $FAILED failed)"
  echo "Report:     $REPORT_FILE (partial)"
  if [[ -n "${command:-}" ]]; then
    echo "Fix the cause, then run the ${#remaining[@]} flow(s) that didn't finish:"
    echo "  $command"
    if [[ "$REPEAT" -gt 1 ]]; then
      echo "That runs each remaining flow once; the run asked for --repeat $REPEAT."
    fi
  fi
  if [[ "$FAILED" -gt 0 ]]; then
    echo "The $FAILED flow execution(s) that failed before the stop aren't in that list; to rerun them:"
    echo "  $(build_rerun_failed_command)"
  fi
}

cleanup_on_exit() {
  local exit_code=$? serial
  # Failures while cleaning up must not replace the cause the summary reports.
  trap - ERR
  # Lanes still running must stop before cleanup deletes their fixtures and devices.
  if declare -F stop_lanes >/dev/null; then
    stop_lanes
  fi
  # A device that disconnects between flows makes the next adb command fail; name the
  # device instead of that command. Check before the emulators this run started are
  # shut down below, and only when no lane already recorded why it stopped.
  if [[ "$exit_code" -ne 0 && "$RUN_COMPLETED" != "yes" && -z "$INTERRUPT_REASON" && -n "${DEVICE_SERIAL:-}" ]] \
    && ! ls "${LANES_DIR:-/nonexistent}"/*.stopped >/dev/null 2>&1 \
    && ! device_connected "$DEVICE_SERIAL"; then
    INTERRUPT_REASON="lost the connection to $DEVICE_SERIAL"
  fi
  # Attempts record from a command substitution, so the recorder's PID never
  # reaches this shell; stop it on each device and drop unpulled recordings.
  for serial in "${RUN_DEVICES[@]}"; do
    adb -s "$serial" shell "pkill -INT screenrecord 2>/dev/null || true" >/dev/null 2>&1 || true
    adb -s "$serial" shell "rm -f /sdcard/maestro_*.mp4" >/dev/null 2>&1 || true
  done
  if [[ "$CLEANUP_DONE" != "yes" && "$CLEANUP" == "yes" && "$SEED" == "yes" && -f "$MANIFEST_FILE" ]]; then
    if "$SEED_SCRIPT" cleanup --manifest "$MANIFEST_FILE" --store lab; then
      CLEANUP_STATUS="PASS"
    else
      CLEANUP_STATUS="FAIL"
      exit_code=1
    fi
  fi
  if [[ -n "${ACTIVE_LOGIN_DEBUG_DIR:-}" ]]; then
    rm -rf "$ACTIVE_LOGIN_DEBUG_DIR" 2>/dev/null || true
    ACTIVE_LOGIN_DEBUG_DIR=""
  fi
  reset_app_locale
  restore_device_settings
  for serial in ${STARTED_SERIALS[@]+"${STARTED_SERIALS[@]}"}; do
    adb -s "$serial" emu kill >/dev/null 2>&1 || true
  done
  if [[ "$exit_code" -ne 0 && "$RUN_COMPLETED" != "yes" ]]; then
    report_interruption "$exit_code" || true
  fi
  exit "$exit_code"
}
trap cleanup_on_exit EXIT
# Exiting runs the EXIT trap once; trapping INT and TERM with it too ran it twice.
trap 'INTERRUPT_REASON="the run was stopped (SIGINT)"; exit 130' INT
trap 'INTERRUPT_REASON="the run was stopped (SIGTERM)"; exit 143' TERM
# errtrace makes the ERR trap fire inside functions too, where the failing command is.
set -E
trap 'on_error "$?" "$LINENO" "$BASH_COMMAND"' ERR

prepare_run_device() {
  local serial="$1"
  prepare_device_settings "$serial"
  ensure_release_app_or_abort "could not install the --apk build on $serial" --device "$serial" --apk "$APK_PATH"
}

start_pos_device() {
  # Run one after the other, the phone flows are done, so an emulator this run started for
  # them can go.
  if [[ "$PARALLEL_LANES" != "yes" && "$REPEAT" -eq 1 && " ${STARTED_SERIALS[*]-} " == *" $PHONE_SERIAL "* ]]; then
    restore_device_settings
    adb -s "$PHONE_SERIAL" emu kill >/dev/null 2>&1 || true
    STOPPED_SERIALS+="$PHONE_SERIAL "
  fi
  echo "--- Starting the $POS_DEVICE_AVD emulator"
  if ! POS_DEVICE_SERIAL="$(start_avd "$POS_DEVICE_AVD")"; then
    abort "the $POS_DEVICE_AVD emulator did not finish booting"
  fi
  STARTED_SERIALS+=("$POS_DEVICE_SERIAL")
  RUN_DEVICES+=("$POS_DEVICE_SERIAL")
  python3 "$CHECK_DEVICE_LOCALE_SCRIPT" --device "$POS_DEVICE_SERIAL"
  prepare_run_device "$POS_DEVICE_SERIAL"
}

echo "--- Ensuring production release app"
for serial in "${RUN_DEVICES[@]}"; do
  prepare_run_device "$serial"
done

prepare_device_media_fixture

if [[ "$SEED" == "yes" ]]; then
  echo "--- Stale automation orphan sweep"
  sweep_args=(sweep --store lab --report "$SWEEP_REPORT")
  if [[ "$SWEEP_DRY_RUN" == "yes" ]]; then
    sweep_args+=(--dry-run)
  fi
  "$SEED_SCRIPT" "${sweep_args[@]}"

  echo "--- Seeding deterministic fixtures"
  "$SEED_SCRIPT" seed --store lab --run-id "$SUITE_RUN_ID" --manifest "$MANIFEST_FILE" --env-file "$RUN_ENV_FILE"
  # shellcheck disable=SC1090
  source "$RUN_ENV_FILE"
fi

MAESTRO_ENV_ARGS=(-e "SUITE_RUN_ID=$SUITE_RUN_ID")
build_maestro_process_env() {
  MAESTRO_PROCESS_ENV_ARGS=(env)
  local name _value ref value
  while IFS='=' read -r name _value; do
    if [[ -n "$name" ]]; then
      MAESTRO_PROCESS_ENV_ARGS+=(-u "$name")
    fi
  done < <(env | grep '^MAESTRO_WOO_' || true)

  FLOW_ENV_REFS=()
  while IFS= read -r ref; do
    if [[ -n "$ref" ]]; then
      FLOW_ENV_REFS+=("$ref")
    fi
  done < <(grep -Eoh '\$\{MAESTRO_WOO_[A-Z0-9_]+\}' "${ORDERED_FLOWS[@]}" | sed 's/[${}]//g' | sort -u || true)
  if flow_uses_wpcom_credentials; then
    FLOW_ENV_REFS+=(MAESTRO_WOO_JETPACK_STORE_URL MAESTRO_WOO_WPCOM_EMAIL MAESTRO_WOO_WPCOM_PASSWORD MAESTRO_WOO_WPCOM_USERNAME)
  fi
  if [[ ${#FLOW_ENV_REFS[@]} -gt 0 ]]; then
    while IFS= read -r ref; do
      [[ -z "$ref" ]] && continue
      value="${!ref:-}"
      # Maestro imports MAESTRO_* shell variables without renaming them. Keep
      # credentials in the process environment so they do not appear in CLI arguments.
      if [[ -n "$value" ]]; then
        MAESTRO_PROCESS_ENV_ARGS+=("$ref=$value")
      fi
    done < <(printf '%s\n' "${FLOW_ENV_REFS[@]}" | sort -u)
  fi
}

# Forward only the STRING_* variables the selected flows reference; forwarding
# all generated strings would risk exceeding ARG_MAX.
while IFS= read -r ref; do
  [[ -z "$ref" ]] && continue
  if [[ -z "${!ref:-}" ]]; then
    echo "Missing generated string variable: $ref (regenerate .maestro/strings.env)" >&2
    exit 1
  fi
  MAESTRO_ENV_ARGS+=(-e "${ref}=${!ref}")
done < <(grep -Eoh '\$\{STRING_[A-Z0-9_]+\}' "${ORDERED_FLOWS[@]}" 2>/dev/null | sed 's/[${}]//g' | sort -u || true)

scrub_log() {
  local file="$1"
  python3 - "$file" <<'PY'
import os
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text(errors="replace")
# Longest first, so a value that contains another one is hidden whole.
values = {value for key, value in os.environ.items() if key.startswith("MAESTRO_WOO_") and value}
for value in sorted(values, key=len, reverse=True):
    text = text.replace(value, "[REDACTED]")
path.write_text(text)
PY
}

PASSED=0
FLAKY=0
FAILED=0
TOTAL_RUNS=$((${#ORDERED_FLOWS[@]} * REPEAT))
SUITE_START=$(date +%s)

echo "--- Running Maestro flows"
echo "Run ID:       $SUITE_RUN_ID"
RUN_STORES_LABEL="$(join_csv "${RUN_STORES[@]}")"
echo "Store:        $RUN_STORES_LABEL"
echo "Output:       $OUTPUT_DIR"
echo "Repeat:       $REPEAT"
echo "Include tags: ${INCLUDE_TAGS[*]:-<none>}"
echo "Exclude tags: ${EXCLUDE_TAGS[*]:-<none>}"
echo "Recording:    $RECORD (shared-store credential paths use screenshots only)"

run_one_attempt() {
  local flow="$1"
  local base="$2"
  local attempt="$3"
  local repeat_index="$4"
  local log_file="$LOGS_DIR/${repeat_index}_${base}_attempt${attempt}.log"
  local attempt_screenshots_dir="$SCREENSHOTS_DIR/${repeat_index}_${base}_attempt${attempt}"
  local attempt_screenshots_rel="screenshots/${repeat_index}_${base}_attempt${attempt}/"
  local attempt_debug_dir="$TMP_DIR/maestro-debug/${repeat_index}_${base}_attempt${attempt}"
  local media_rel=""
  local device_recording=""
  local host_recording=""
  local screenshot_file=""
  local use_video="$RECORD"
  if [[ "$STORE" == "shared" ]]; then
    use_video="no"
  fi
  if [[ "$use_video" == "yes" ]]; then
    mkdir -p "$RECORDINGS_DIR"
    device_recording="/sdcard/maestro_${repeat_index}_${base}_attempt${attempt}.mp4"
    host_recording="$RECORDINGS_DIR/${repeat_index}_${base}_attempt${attempt}.mp4"
    stop_screenrecord
    collapse_system_ui
    adb -s "$DEVICE_SERIAL" shell "rm -f $device_recording" >/dev/null
    adb -s "$DEVICE_SERIAL" shell "screenrecord --time-limit 180 --bit-rate 4000000 $device_recording" >/dev/null 2>&1 &
    RECORDER_PID=$!
    sleep 1
  else
    collapse_system_ui
  fi

  local started ended exit_code
  started=$(date +%s)
  set +e
  mkdir -p "$attempt_debug_dir"
  "${MAESTRO_PROCESS_ENV_ARGS[@]}" maestro test "${MAESTRO_DEVICE_ARGS[@]}" "${MAESTRO_ENV_ARGS[@]}" -e "APP_UPGRADED=$APP_UPGRADED" \
    -e "PUSH_ORDER_NUMBER=$PUSH_ORDER_NUMBER" -e "PUSH_ORDER_TOTAL=$PUSH_ORDER_TOTAL" \
    -e "NO_JETPACK_DISCONNECTED=$NO_JETPACK_DISCONNECTED" -e "JETPACK_DISCONNECTED=$JETPACK_DISCONNECTED" \
    --debug-output "$attempt_debug_dir" --flatten-debug-output "$flow" >"$log_file" 2>&1
  exit_code=$?
  set -e
  ended=$(date +%s)

  # Maestro 2.9.0 writes named screenshots under its debug output as
  # <debug dir>/<flow name>/takeScreenshot/<name>.png. Each attempt gets its
  # own directory, so nothing here can pick up a screenshot left by an earlier
  # attempt or run.
  mkdir -p "$attempt_screenshots_dir"
  while IFS= read -r screenshot_path; do
    [[ -f "$screenshot_path" ]] && mv "$screenshot_path" "$attempt_screenshots_dir/"
  done < <(find "$attempt_debug_dir" -type f -path '*/takeScreenshot/*.png' 2>/dev/null)
  if compgen -G "$attempt_screenshots_dir/*.png" >/dev/null; then
    media_rel="$attempt_screenshots_rel"
  else
    rmdir "$attempt_screenshots_dir" 2>/dev/null || true
  fi

  if [[ "$use_video" == "yes" ]]; then
    stop_screenrecord
    wait "$RECORDER_PID" 2>/dev/null || true
    RECORDER_PID=""
    if adb -s "$DEVICE_SERIAL" shell "[ -f $device_recording ]" >/dev/null 2>&1; then
      adb -s "$DEVICE_SERIAL" pull "$device_recording" "$host_recording" >/dev/null 2>&1 || true
      adb -s "$DEVICE_SERIAL" shell "rm -f $device_recording" >/dev/null 2>&1 || true
      if [[ -f "$host_recording" ]]; then
        media_rel="${media_rel:+$media_rel,}recordings/$(basename "$host_recording")"
      fi
    fi
  elif [[ "$exit_code" -ne 0 ]]; then
    screenshot_file="$SCREENSHOTS_DIR/${repeat_index}_${base}_attempt${attempt}.png"
    device_screenshot="/sdcard/maestro_${repeat_index}_${base}_attempt${attempt}.png"
    adb -s "$DEVICE_SERIAL" shell "screencap -p $device_screenshot" >/dev/null 2>&1 || true
    adb -s "$DEVICE_SERIAL" pull "$device_screenshot" "$screenshot_file" >/dev/null 2>&1 || true
    adb -s "$DEVICE_SERIAL" shell "rm -f $device_screenshot" >/dev/null 2>&1 || true
    if [[ -f "$screenshot_file" ]]; then
      media_rel="${media_rel:+$media_rel,}screenshots/$(basename "$screenshot_file")"
    fi
  fi

  scrub_log "$log_file"
  local error_line recovery_count auth_block=""
  error_line="$(grep -E '^\[Failed\]|Assertion|Couldn|Could not find|Timeout|Exception|Error' "$log_file" | head -n 1 | tr '|' '/' || true)"
  recovery_count="$(grep -c '✅.*recovery_' "$log_file" || true)"
  if [[ "$exit_code" -ne 0 ]]; then
    auth_block="$(detect_wpcom_verification_challenge "$attempt_debug_dir" || true)"
    if [[ -n "$auth_block" ]]; then
      error_line="$(wpcom_auth_block_message "$auth_block" "$ACTIVE_STORE")"
    fi
  fi
  printf '%s|%s|%s|%s|%s|%s|%s\n' "$exit_code" "$((ended - started))" "$media_rel" "logs/$(basename "$log_file")" "$error_line" "$recovery_count" "$auth_block"
}

ACTIVE_STORE=""
STORE_MARKER="/data/local/tmp/woo-maestro-store"

# The marker holds the host the app last logged in to, also across runs. Clearing app
# data when it differs makes the next flow log in with this store's account.
switch_store() {
  ACTIVE_STORE="$1"
  use_store_group "$1"
  build_maestro_process_env
  use_all_flows
  local logged_in_host
  logged_in_host="$(adb -s "$DEVICE_SERIAL" shell cat "$STORE_MARKER" 2>/dev/null | tr -d '\r' || true)"
  if [[ "$(url_host "${MAESTRO_WOO_JETPACK_STORE_URL:-}")" != "$logged_in_host" ]]; then
    echo "--- Clearing app data before the $1 store flows"
    adb -s "$DEVICE_SERIAL" shell pm clear "$APP_ID" >/dev/null
    remember_store
  fi
}

remember_store() {
  adb -s "$DEVICE_SERIAL" shell "echo '$(url_host "${MAESTRO_WOO_JETPACK_STORE_URL:-}")' > $STORE_MARKER" >/dev/null
}

forget_store() {
  adb -s "$DEVICE_SERIAL" shell rm -f "$STORE_MARKER" >/dev/null 2>&1 || true
}

# Writes report.xml and report.html from RESULTS. A run that was interrupted also has
# INTERRUPTED and NOT_RUN entries, which the reports show as an error and as skipped.
write_reports() {
  local result status repeat_index name duration media log_rel error recovery msg cleanup_message
  local artifact media_items media_item media_label error_html
  local interrupted=0 not_run=0 interrupted_counts="" not_run_label=""
  for result in ${RESULTS[@]+"${RESULTS[@]}"}; do
    case "${result%%|*}" in
      INTERRUPTED) interrupted=$((interrupted + 1)) ;;
      NOT_RUN) not_run=$((not_run + 1)) ;;
    esac
  done
  if [[ "$interrupted" -gt 0 || "$not_run" -gt 0 ]]; then
    interrupted_counts=" errors=\"$interrupted\" skipped=\"$not_run\""
    not_run_label=", $interrupted interrupted, $not_run not run"
  fi
{
  printf '<?xml version="1.0" encoding="UTF-8"?>\n'
  printf '<testsuite name="woocommerce-android-maestro-smoke" tests="%d" failures="%d"%s time="%d">\n' \
    "$REPORT_TOTAL_RUNS" "$REPORT_FAILURES" "$interrupted_counts" "$SUITE_DURATION"
  for result in ${RESULTS[@]+"${RESULTS[@]}"}; do
    IFS='|' read -r status repeat_index name duration media log_rel error recovery <<< "$result"
    printf '  <testcase classname="maestro.%s" name="%s" time="%s">' "$repeat_index" "$name" "$duration"
    if [[ "$status" == "FAIL" ]]; then
      msg="$(printf '%s' "${error:-$status}" | xml_escape)"
      printf '<failure message="%s">%s</failure>' "$status" "$msg"
    elif [[ "$status" == "INTERRUPTED" ]]; then
      msg="$(printf '%s' "$error" | xml_escape)"
      printf '<error message="INTERRUPTED">%s</error>' "$msg"
    elif [[ "$status" == "NOT_RUN" ]]; then
      printf '<skipped message="not run: the run was interrupted"/>'
    elif [[ "$status" == "FLAKY" || "$status" == "FLAKY_RECOVERY" ]]; then
      printf '<properties><property name="maestro.status" value="%s"/></properties>' "$status"
    fi
    printf '</testcase>\n'
  done
  if [[ "$CLEANUP_FAILED" -ne 0 ]]; then
    cleanup_message="$(printf '%s' "${CLEANUP_ERROR:-Fixture cleanup failed}" | xml_escape)"
    printf '  <testcase classname="maestro.teardown" name="fixture_cleanup"><failure message="SETUP_ERROR">%s</failure></testcase>\n' "$cleanup_message"
  fi
  printf '</testsuite>\n'
} > "$JUNIT_FILE"

  CURRENT_COMMAND_HTML="$(build_current_command | xml_escape)"
  RERUN_FAILED_COMMAND_HTML="$(build_rerun_failed_command | xml_escape)"
  # In an interrupted run this command covers only the flows that failed before the stop;
  # the interruption section above has the command for the flows that didn't finish.
  RERUN_CARD_HTML="  <div class=\"command-card\">
    <h2>Rerun failed or flaky flows</h2>
    <pre><code>$RERUN_FAILED_COMMAND_HTML</code></pre>
  </div>
"
  if [[ -n "$INTERRUPTION_HTML" ]]; then
    if [[ "$FAILED" -gt 0 ]]; then
      RERUN_CARD_HTML="${RERUN_CARD_HTML/Rerun failed or flaky flows/Rerun failed flows (not the ones that never ran)}"
    else
      RERUN_CARD_HTML=""
    fi
  fi
  DOCTOR_COMMAND_HTML="$(build_doctor_command | xml_escape)"
  OPEN_REPORT_COMMAND_HTML="$(render_command open "$REPORT_FILE" | xml_escape)"

{
  cat <<HTML_HEAD
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>WooCommerce Android Maestro smoke report</title>
<style>
body { font: 14px/1.5 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; margin: 24px auto; max-width: 1100px; padding: 0 20px; }
table { width: 100%; border-collapse: collapse; }
th, td { border-bottom: 1px solid #ddd; padding: 8px; text-align: left; vertical-align: top; }
th { background: #f6f8fa; }
.PASS { color: #136f2d; font-weight: 700; }
.FLAKY, .FLAKY_RECOVERY { color: #9a6700; font-weight: 700; }
.FAIL, .INTERRUPTED { color: #9a1111; font-weight: 700; }
.NOT_RUN { color: #57606a; }
.interruption { border: 1px solid #d1242f; border-radius: 8px; padding: 12px; background: #fff5f5; }
code { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
pre { background: #f6f8fa; border: 1px solid #d8dee4; border-radius: 6px; padding: 10px 12px; overflow-x: auto; }
.commands { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin: 16px 0 20px; }
.command-card { border: 1px solid #d8dee4; border-radius: 8px; padding: 12px; }
.command-card h2 { font-size: 15px; margin: 0 0 8px; }
@media (max-width: 760px) { .commands { grid-template-columns: 1fr; } }
</style>
</head>
<body>
<h1>WooCommerce Android Maestro smoke report</h1>
<p><strong>Run:</strong> <code>$SUITE_RUN_ID</code> | <strong>Store:</strong> $RUN_STORES_LABEL | <strong>Device:</strong> <code>$PHONE_SERIAL</code>${POS_DEVICE_SERIAL:+ | <strong>POS device:</strong> <code>$POS_DEVICE_SERIAL</code>} | <strong>Duration:</strong> ${SUITE_DURATION}s</p>
<p><strong>Result:</strong> $PASSED passed ($FLAKY flaky), $FAILED failed$not_run_label out of $TOTAL_RUNS flow executions. <strong>Cleanup:</strong> $CLEANUP_STATUS.</p>
$INTERRUPTION_HTML<section class="commands">
  <div class="command-card">
    <h2>Run the same selection</h2>
    <pre><code>$CURRENT_COMMAND_HTML</code></pre>
  </div>
$RERUN_CARD_HTML  <div class="command-card">
    <h2>Pre-flight doctor</h2>
    <pre><code>$DOCTOR_COMMAND_HTML</code></pre>
  </div>
  <div class="command-card">
    <h2>Open this report</h2>
    <pre><code>$OPEN_REPORT_COMMAND_HTML</code></pre>
  </div>
</section>
<table>
<thead><tr><th>Repeat</th><th>Flow</th><th>Status</th><th>Duration</th><th>Recovery</th><th>Artifact</th><th>Error</th></tr></thead>
<tbody>
HTML_HEAD
  for result in ${RESULTS[@]+"${RESULTS[@]}"}; do
    IFS='|' read -r status repeat_index name duration media log_rel error recovery <<< "$result"
    artifact=""
    if [[ -n "$media" ]]; then
      IFS=',' read -r -a media_items <<< "$media"
      for media_item in "${media_items[@]}"; do
        case "$media_item" in
          recordings/*) media_label="recording" ;;
          screenshots/*) media_label="screenshots" ;;
          *) media_label="media" ;;
        esac
        artifact="$artifact${artifact:+ | }<a href=\"$media_item\">$media_label</a>"
      done
    fi
    if [[ -n "$log_rel" && -f "$OUTPUT_DIR/$log_rel" ]]; then
      artifact="$artifact ${artifact:+| }<a href=\"$log_rel\">log</a>"
    fi
    error_html="$(printf '%s' "$error" | xml_escape)"
    printf '<tr><td>%s</td><td><code>%s</code></td><td class="%s">%s</td><td>%ss</td><td>%s</td><td>%s</td><td>%s</td></tr>\n' \
      "$repeat_index" "$name" "$status" "$status" "$duration" "${recovery:-0}" "$artifact" "$error_html"
  done
  if [[ "$CLEANUP_FAILED" -ne 0 ]]; then
    error_html="$(printf '%s' "${CLEANUP_ERROR:-Fixture cleanup failed}" | xml_escape)"
    printf '<tr><td>-</td><td><code>fixture_cleanup</code></td><td class="FAIL">SETUP_ERROR</td><td>-</td><td>0</td><td><a href="logs/fixture-cleanup.log">log</a></td><td>%s</td></tr>\n' "$error_html"
  fi
  cat <<HTML_FOOT
</tbody>
</table>
<p><a href="report.xml">JUnit XML</a> | <a href="tmp/run-manifest.json">run manifest</a> | <a href="tmp/orphan-sweep.json">orphan sweep report</a></p>
</body>
</html>
HTML_FOOT
} > "$REPORT_FILE"
}

# A run with phone and POS flows has two lanes: the phone flows on --device and the POS
# flows on --pos-device. They run at the same time unless --no-parallel is given. Each lane
# runs in its own subshell, so its device, store and per-flow state stay its own; it shares
# only what it writes under tmp/: results.log, and lanes/<lane>.current (the flow it is
# running), lanes/<lane>.stopped (why it stopped early), lanes/<lane>.pid (while it runs) and
# lanes/<lane>.done (once it has exited).
PHONE_LANE_FLOWS=()
POS_LANE_FLOWS=()
for flow in "${ORDERED_FLOWS[@]}"; do
  if [[ "$USES_POS_DEVICE" == "yes" ]] && flow_has_any_tag "$flow" pos_tablet; then
    POS_LANE_FLOWS+=("$flow")
  else
    PHONE_LANE_FLOWS+=("$flow")
  fi
done
if [[ ${#POS_LANE_FLOWS[@]} -gt 0 ]]; then
  LANE_NAMES=(phone pos)
else
  LANE_NAMES=(device)
fi
PARALLEL_LANES="no"
if [[ ${#LANE_NAMES[@]} -gt 1 && "$PARALLEL" == "yes" ]]; then
  PARALLEL_LANES="yes"
fi

# The label a flow has in the summary: [phone 3/35] when the run has two lanes, else [3/37].
lane_label() {
  if [[ ${#LANE_NAMES[@]} -gt 1 ]]; then
    printf '[%s %s/%s]' "$1" "$2" "$3"
  else
    printf '[%s/%s]' "$2" "$3"
  fi
}

lane_exit() {
  local status=$? state="$1"
  trap - ERR
  # A finished lane's PID can be reused; stop_lanes must not signal that process.
  rm -f "$state.pid"
  : >"$state.done"
  reset_app_locale
  if [[ -n "${ACTIVE_LOGIN_DEBUG_DIR:-}" ]]; then
    rm -rf "$ACTIVE_LOGIN_DEBUG_DIR" 2>/dev/null || true
  fi
  if [[ "$status" -ne 0 ]]; then
    # A device that disconnects between flows makes the next adb command fail; name the
    # device instead of that command.
    if [[ -z "$INTERRUPT_REASON" ]] && ! device_connected "$DEVICE_SERIAL"; then
      INTERRUPT_REASON="lost the connection to $DEVICE_SERIAL"
    fi
    printf '%s\n' "${INTERRUPT_REASON:-${ERROR_REASON:-the lane exited with status $status}}" >"$state.stopped"
  fi
  exit "$status"
}

# Runs in a subshell: run_lane <lane> <device serial> <flow>...
run_lane() {
  local lane="$1"
  DEVICE_SERIAL="$2"
  shift 2
  local lane_flows=("$@")
  local lane_total=$((${#lane_flows[@]} * REPEAT)) lane_index=0 lane_start label summary_label
  LANE_STATE="$LANES_DIR/$lane"
  trap "lane_exit '$LANE_STATE'" EXIT
  trap 'INTERRUPT_REASON="the run was stopped (SIGINT)"; exit 130' INT
  trap 'INTERRUPT_REASON="the run was stopped (SIGTERM)"; exit 143' TERM
  # $PPID of a direct child is this subshell, which the EXIT trap of the run stops.
  sh -c 'echo "$PPID"' >"$LANE_STATE.pid"
  lane_start=$(date +%s)
  MAESTRO_DEVICE_ARGS=(--device "$DEVICE_SERIAL")
  ACTIVE_STORE=""
  PASSED=0
  FLAKY=0
  FAILED=0
  for repeat_index in $(seq 1 "$REPEAT"); do
    for flow in "${lane_flows[@]}"; do
      lane_index=$((lane_index + 1))
      base="$(basename "$flow" .yaml)"
      summary_label="$(lane_label "$lane" "$lane_index" "$lane_total")"
      # In parallel the line prefix already names the lane.
      label="$summary_label"
      if [[ "$PARALLEL_LANES" == "yes" ]]; then
        label="[$lane_index/$lane_total]"
      fi
      echo "$label $base (repeat $repeat_index/$REPEAT)"
      printf '%s|%s|%s\n' "$summary_label" "$repeat_index" "$base" >"$LANE_STATE.current"
      target_store="$(flow_store "$flow")"
      block_error="$(store_auth_block_error "$target_store")"
      if [[ -n "$block_error" ]] && single_flow_uses_wpcom_credentials "$flow"; then
        echo "  FAIL (skipped: $block_error)"
        record_result "FAIL|$repeat_index|$base|0|||$block_error|0"
        FAILED=$((FAILED + 1))
        continue
      fi
      if [[ "$(flow_store "$flow")" != "$ACTIVE_STORE" ]]; then
        switch_store "$(flow_store "$flow")"
      fi
      # A flow that fails or is stopped half way can leave the app signed in to
      # another site, so the marker names a store only between flows.
      forget_store
      LAST_PREFLOW_AUTH_BLOCK=""
      LAST_PREFLOW_AUTH_ERROR=""
      reset_app_locale
      if flow_has_any_tag "$flow" app_locale_de; then
        set_app_locale de-DE "$base"
      fi
      APP_UPGRADED="no"
      if flow_has_any_tag "$flow" app_upgrade; then
        upgrade_app "$base"
      fi
      if flow_has_any_tag "$flow" home_widget; then
        remove_home_widgets
      fi
      PUSH_ORDER_NUMBER=""
      PUSH_ORDER_TOTAL=""
      if flow_has_any_tag "$flow" push_new_order; then
        create_push_order "$base"
      fi
      NO_JETPACK_DISCONNECTED="no"
      if flow_has_any_tag "$flow" no_jetpack_store; then
        reset_no_jetpack_store
      fi
      JETPACK_DISCONNECTED="no"
      if flow_has_any_tag "$flow" jetpack_not_connected; then
        disconnect_jetpack_not_connected_store
      fi

      if [[ -n "$LAST_PREFLOW_AUTH_BLOCK" ]]; then
        record_result "FAIL|$repeat_index|$base|0||logs/${base}_login_before_flow.log|$LAST_PREFLOW_AUTH_ERROR|0"
        echo "  FAIL in 0s"
        FAILED=$((FAILED + 1))
        ACTIVE_STORE=""
        continue
      fi

      first="$(run_one_attempt "$flow" "$base" 1 "$repeat_index")"
      IFS='|' read -r first_exit first_duration first_media first_log first_error first_recovery first_auth_block <<< "$first"
      # A device that disconnects mid-flow fails the attempt. Stop here, so the flow counts
      # as interrupted and the resume command runs it again, instead of a failure and a retry.
      if [[ "$first_exit" -ne 0 ]] && ! device_connected "$DEVICE_SERIAL"; then
        abort "lost the connection to $DEVICE_SERIAL during the flow"
      fi
      status="PASS"
      duration="$first_duration"
      media="$first_media"
      log_rel="$first_log"
      error="$first_error"
      recovery="$first_recovery"

      if [[ "$first_exit" -ne 0 ]]; then
        if [[ -n "$first_auth_block" ]]; then
          echo "  WordPress.com verification challenge detected; skipping retry"
          echo "  $first_error"
          status="FAIL"
          FAILED=$((FAILED + 1))
          mark_store_auth_blocked "$ACTIVE_STORE" "$first_error"
        elif flow_has_any_tag "$flow" destructive; then
          echo "  destructive flow failed; automatic retry is disabled"
          status="FAIL"
          FAILED=$((FAILED + 1))
        else
          echo "  first attempt failed; retrying once"
          if flow_has_any_tag "$flow" home_widget; then
            remove_home_widgets
          fi
          retry="$(run_one_attempt "$flow" "$base" 2 "$repeat_index")"
          IFS='|' read -r retry_exit retry_duration retry_media retry_log retry_error retry_recovery retry_auth_block <<< "$retry"
          if [[ "$retry_exit" -ne 0 ]] && ! device_connected "$DEVICE_SERIAL"; then
            abort "lost the connection to $DEVICE_SERIAL during the flow"
          fi
          duration=$((first_duration + retry_duration))
          if [[ "$retry_exit" -eq 0 ]]; then
            status="FLAKY"
            PASSED=$((PASSED + 1))
            FLAKY=$((FLAKY + 1))
          else
            status="FAIL"
            FAILED=$((FAILED + 1))
            media="${retry_media:-$first_media}"
            log_rel="$retry_log"
            error="${retry_error:-$first_error}"
            if [[ -n "$retry_auth_block" ]]; then
              echo "  $retry_error"
              mark_store_auth_blocked "$ACTIVE_STORE" "$retry_error"
            fi
          fi
          recovery=$((first_recovery + retry_recovery))
        fi
      elif [[ "${first_recovery:-0}" -gt 0 ]]; then
        status="FLAKY_RECOVERY"
        PASSED=$((PASSED + 1))
        FLAKY=$((FLAKY + 1))
      else
        PASSED=$((PASSED + 1))
        [[ -n "$first_log" ]] && rm -f "$OUTPUT_DIR/$first_log" 2>/dev/null || true
        # A clean pass drops its recording but keeps the named screenshots, and
        # the report only links what is left.
        kept_media=""
        if [[ -n "$first_media" ]]; then
          IFS=',' read -r -a media_entries <<< "$first_media"
          for media_entry in "${media_entries[@]}"; do
            case "$media_entry" in
              recordings/*) rm -f "$OUTPUT_DIR/$media_entry" 2>/dev/null || true ;;
              *) kept_media="${kept_media:+$kept_media,}$media_entry" ;;
            esac
          done
        fi
        media="$kept_media"
      fi

      record_result "$status|$repeat_index|$base|$duration|$media|$log_rel|$error|$recovery"
      echo "  $status in ${duration}s"
      if flow_has_any_tag "$flow" home_widget; then
        remove_home_widgets
      fi
      # Login flows and failed flows can end signed in to another site, so the next
      # flow signs in again.
      if flow_has_any_tag "$flow" login || [[ "$status" == "FAIL" ]]; then
        ACTIVE_STORE=""
      else
        remember_store
      fi
    done
  done
  if [[ ${#LANE_NAMES[@]} -gt 1 ]]; then
    echo "--- The $lane lane finished: $PASSED passed ($FLAKY flaky), $FAILED failed in $(($(date +%s) - lane_start))s"
  fi
}

# Prefixes each line with the lane it comes from, so parallel output stays readable.
prefix_lines() {
  local line
  while IFS= read -r line || [[ -n "$line" ]]; do
    printf '%s%s\n' "$1" "$line"
  done
}

# A lane always runs as a background job that the run waits for. Run in the foreground
# behind `|| true`, bash would ignore set -e inside it, and a failing command would no
# longer stop the lane.
start_lane() {
  local lane="$1"
  shift
  STARTED_LANES+=("$lane")
  if [[ "$PARALLEL_LANES" == "yes" ]]; then
    ( run_lane "$lane" "$@" ) 2>&1 | prefix_lines "$(printf '%-5s │ ' "$lane")" &
  else
    ( run_lane "$lane" "$@" ) &
  fi
  LANE_OUTPUT_PIDS+=("$!")
}

wait_for_lanes() {
  local pid
  for pid in ${LANE_OUTPUT_PIDS[@]+"${LANE_OUTPUT_PIDS[@]}"}; do
    wait "$pid" || true
  done
  LANE_OUTPUT_PIDS=()
}

# Stops lanes that are still running, Maestro included, so the summary reads their final
# state. A lane gets TERM before its children, so it stops instead of starting another flow.
stop_lanes() {
  local pid_file pid descendants lane attempt
  # A lane writes its PID as it starts; one stopped right after starting may not have
  # yet, so give each started lane a moment to write it or finish.
  for lane in ${STARTED_LANES[@]+"${STARTED_LANES[@]}"}; do
    for attempt in $(seq 1 20); do
      [[ -f "$LANES_DIR/$lane.pid" || -f "$LANES_DIR/$lane.done" ]] && break
      sleep 0.1
    done
  done
  for pid_file in "$LANES_DIR"/*.pid; do
    [[ -f "$pid_file" ]] || continue
    pid="$(cat "$pid_file")"
    if kill -0 "$pid" 2>/dev/null; then
      descendants="$(descendant_pids "$pid")"
      kill -TERM "$pid" 2>/dev/null || true
      # shellcheck disable=SC2086
      [[ -n "$descendants" ]] && kill -TERM $descendants 2>/dev/null || true
    fi
  done
  wait_for_lanes
}

descendant_pids() {
  local child
  for child in $(pgrep -P "$1" 2>/dev/null || true); do
    printf '%s ' "$child"
    descendant_pids "$child"
  done
}

RUN_FLOWS=("${ORDERED_FLOWS[@]}")
mkdir -p "$LANES_DIR"
: >"$RESULTS_LOG"
FLOWS_STARTED="yes"
if [[ "$PARALLEL_LANES" == "yes" ]]; then
  if [[ -z "$POS_DEVICE_SERIAL" ]]; then
    start_pos_device
  fi
  echo "--- Running 2 flows in parallel: one on the phone, one on the POS tablet"
  echo "$(printf '%-5s │ ' phone)${#PHONE_LANE_FLOWS[@]} flow(s) x $REPEAT on $PHONE_SERIAL"
  echo "$(printf '%-5s │ ' pos)${#POS_LANE_FLOWS[@]} flow(s) x $REPEAT on $POS_DEVICE_SERIAL"
  echo "Each line below starts with the lane it comes from. Pass --no-parallel to run them one after the other."
  start_lane phone "$PHONE_SERIAL" "${PHONE_LANE_FLOWS[@]}"
  start_lane pos "$POS_DEVICE_SERIAL" "${POS_LANE_FLOWS[@]}"
  wait_for_lanes
elif [[ ${#LANE_NAMES[@]} -gt 1 ]]; then
  start_lane phone "$PHONE_SERIAL" "${PHONE_LANE_FLOWS[@]}"
  wait_for_lanes
  if [[ -f "$LANES_DIR/phone.stopped" ]]; then
    echo "--- The phone flows stopped early; the POS flows still run"
  fi
  if [[ -z "$POS_DEVICE_SERIAL" ]]; then
    start_pos_device
  fi
  echo "--- Running the POS flows on $POS_DEVICE_SERIAL"
  start_lane pos "$POS_DEVICE_SERIAL" "${POS_LANE_FLOWS[@]}"
  wait_for_lanes
else
  start_lane device "$PHONE_SERIAL" "${ORDERED_FLOWS[@]}"
  wait_for_lanes
fi
collect_results
count_results
for lane in "${LANE_NAMES[@]}"; do
  if [[ -f "$LANES_DIR/$lane.stopped" || -f "$LANES_DIR/$lane.current" ]]; then
    exit 1
  fi
done
RUN_COMPLETED="yes"

SUITE_END=$(date +%s)
SUITE_DURATION=$((SUITE_END - SUITE_START))

CLEANUP_FAILED=0
if [[ "$SEED" == "yes" && "$CLEANUP" == "yes" && -f "$MANIFEST_FILE" ]]; then
  echo "--- Cleaning run-owned fixtures"
  CLEANUP_LOG="$LOGS_DIR/fixture-cleanup.log"
  if "$SEED_SCRIPT" cleanup --manifest "$MANIFEST_FILE" --store lab >"$CLEANUP_LOG" 2>&1; then
    CLEANUP_STATUS="PASS"
  else
    CLEANUP_STATUS="FAIL"
    CLEANUP_FAILED=1
    CLEANUP_ERROR="$(tail -n 1 "$CLEANUP_LOG" | tr '|' '/' || true)"
  fi
  CLEANUP_DONE="yes"
elif [[ "$SEED" == "yes" ]]; then
  CLEANUP_STATUS="SKIPPED"
fi
REPORT_TOTAL_RUNS=$((TOTAL_RUNS + CLEANUP_FAILED))
REPORT_FAILURES=$((FAILED + CLEANUP_FAILED))

echo "--- Generating reports"
write_reports

echo "Report: $REPORT_FILE"
echo "JUnit:  $JUNIT_FILE"
echo "Result: $PASSED passed ($FLAKY flaky), $FAILED failed out of $TOTAL_RUNS flow executions; cleanup $CLEANUP_STATUS (${SUITE_DURATION}s)"

if [[ -f "$REPORT_FILE" && "$OPEN_REPORT" == "auto" && "$(uname)" == "Darwin" ]]; then
  open "$REPORT_FILE" || true
fi

if [[ "$FAILED" -gt 0 || "$CLEANUP_FAILED" -gt 0 ]]; then
  exit 1
fi
exit 0
