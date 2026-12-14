---
name: smoke-tests
description: Prepare the local environment for the Maestro smoke-test suite — choose and prepare the APK, verify tooling, select a device, validate the .env file by variable name only, then hand the user the exact lab-store CLI command to run or run it on request.
allowed-tools: Bash, Read, Edit, Write, Grep, Glob, AskUserQuestion, Skill(setup-test-stores)
user-invocable: true
---

# Prepare & launch the Maestro smoke-test suite

This skill is a **setup + handoff** flow. Its job is to get everything ready so `.maestro/scripts/run-smoke-tests.sh` will work on the first try, then give the user the CLI command.

It does NOT own the test-runner mechanics. Ordering, per-flow recording, report generation, and the "recordings are kept only for failures, outside the repo" contract all live in the script itself.

## Scope (what this skill is responsible for)

1. **APK (`--apk`)** — ask what to test first: a GitHub release, the current checkout, or a local APK path. Then prepare the production release APK the runner will install.
2. **Tooling** — set up the pinned Maestro and Java with `.maestro/scripts/configure-toolchain.sh`, and confirm `adb` is on PATH.
3. **Device** — confirm the devices the profile needs exist: a phone, plus a tablet for `full`. For `full`, or any run that includes the `android_system` tag, the phone must run Android 16 or later (`adb -s <serial> shell getprop ro.build.version.release`), or the two `android_system` launcher flows fail. Pass AVD names and the runner starts them. Choose the runner `--device` and `--pos-device` values with the user.
4. **`.env.local`** — check it with `lint-env.py` and the doctor, which name missing variables without printing values.
5. **Handoff** — print the exact CLI command, with `--apk <apk path>`. If the user explicitly asks ("run it", "go ahead", etc.), invoke the script for them and stream its output.

Everything below the handoff — P2 ordering, store selection, seed/cleanup, animation restore, retry accounting, artifact policy, HTML + JUnit reports — is handled by `.maestro/scripts/run-smoke-tests.sh`.

## Steps

### 1. Choose what to test (`--apk`)

Ask the user which build they want to test, then prepare that APK. The runner requires `--apk <path>`: a production release build of `com.woocommerce.android` that is not debuggable. Debug and wasabi builds are rejected. The runner uninstalls the installed app and installs this APK cleanly before it runs the flows.

1. **A GitHub release** (published, draft, or release candidate): list recent releases with `gh release list --repo woocommerce/woocommerce-android --limit 10`. Drafts and RCs show up when `gh` is authenticated with `gh auth login`. Confirm the tag with the user, skipping Wear OS releases (their tags end in `w`), then download the phone universal APK into `build/maestro-release-apk/`:
   ```bash
   mkdir -p build/maestro-release-apk
   gh release download <tag> --repo woocommerce/woocommerce-android --pattern 'WooCommerce-<tag>-universal.apk' --dir build/maestro-release-apk --clobber
   ```
   If `gh` isn't installed or logged in, tell the user to run `gh auth login` or to supply a local APK path instead.
2. **The current checkout:** run `./gradlew :WooCommerce:assembleVanillaRelease` in the foreground. It produces `WooCommerce/build/outputs/apk/vanilla/release/WooCommerce-vanilla-release.apk`.
3. **A local APK path:** use the path the user provides.

### 2. Check tooling

Run `source .maestro/scripts/configure-toolchain.sh`. It installs the pinned Maestro 2.9.0 into the workspace, selects Java 21 and fails with a clear message when either is missing. Then run `command -v adb`; if adb is missing, tell the user to install the Android SDK platform-tools and stop.

Each Bash call starts a new shell, so put `source .maestro/scripts/configure-toolchain.sh &&` in front of every later command that runs Maestro, the doctor or the runner.

### 3. Ensure an emulator is running

Run `adb devices`. Count the lines whose second column is `device`.

- **0 devices:** list AVDs with `emulator -list-avds`.
  - If none → tell the user to create one in Android Studio (AVD Manager) and stop.
  - If exactly one → ask the user if they want to boot it, then `emulator -avd <name> -no-snapshot-save &` (backgrounded). Find its `emulator-*` serial in `adb devices` and poll `adb -s <serial> shell getprop sys.boot_completed` until `1` (up to ~90s); a phone on wireless adb can be attached too.
  - If multiple → ask which one to boot.
- **1+ devices:** proceed. For `full`, a tablet AVD must exist too; pass its name as `--pos-device` and the runner starts it, or offer `--profile core` instead.

### 4. Validate `.maestro/.env.local`

Run `.maestro/scripts/lint-env.py`, then `source .maestro/scripts/configure-toolchain.sh && .maestro/scripts/doctor.sh --profile <profile> --device <serial>`, adding `--pos-device <tablet serial>` for `full`. The doctor validates tooling, `.env.local`, connected devices and the English device locale; it does not install or download an APK. Both lint and doctor name missing or malformed variables without printing their values, and the doctor checks the store block each flow needs: flows tagged `store_shared` use the `MAESTRO_WOO_SHARED_*` block, every other flow the `MAESTRO_WOO_LAB_*` block. `.maestro/env.example` lists every variable and what it is for.

If the file is missing, the lint fails, a variable is missing or the lab store doesn't respond, run the `setup-test-stores` skill with the same profile. It tells the user which values to fill in themselves, creates the stores for the rest after the user confirms, and writes those values into the file. Don't ask the user to fill in values marked `[setup]` in `.maestro/env.example`, and don't read the file yourself. Run the doctor again once it finishes.

Never commit `.env.local`. Never ask the user to paste secret values into chat. Never echo secret values back to the user.

### 5. Hand off the CLI command

Once steps 1–4 all pass, print the command the user should run:

```
source .maestro/scripts/configure-toolchain.sh && .maestro/scripts/run-smoke-tests.sh --profile full --device <phone serial> --pos-device <tablet serial> --apk <apk path>
```

Tell the user:

- Without `--profile`, the runner runs `smoke_core` only and excludes `quarantine`.
- `full` runs every flow except the quarantined ones: the phone flows on `--device` and, at the same time, the POS flows on the tablet passed with `--pos-device`. Each output line starts with its lane (`phone │` or `pos   │`). `--no-parallel` runs the POS flows after the phone flows.
- Each flow runs against the store it needs: `store_shared` flows on the shared store, the rest on the lab store. `--store lab|shared` forces one store for every flow, and the runner refuses destructive flows on the shared store.
- Destructive flows need seeded fixtures. `full` and `pos` seed them without `--seed`, and cleanup deletes what the run created when it exits.
- It captures and restores device animation settings.
- Screen recordings are kept only for failed lab-store flows; shared-store credential paths use screenshots only.
- Artifacts (recordings, logs, HTML + JUnit report) are written OUTSIDE the repo, under `$HOME/woocommerce-maestro-output/<timestamp>/` by default. Override with `--output-dir <path>` or the `WOO_MAESTRO_OUTPUT_DIR` env var.
- The HTML report auto-opens at the end on macOS, or can be opened manually from the path the script prints.

If the user asks to run it ("go ahead", "run it", "yes please", etc.), invoke the script yourself via `Bash` and stream its output. Always pass `--apk <apk path>` with the APK prepared in step 1.

When the script exits, read the last line of its output (it prints `Report:` and `Result:` summary lines) and relay a one-line summary to the user plus the clickable `file://` path to the HTML report. If any flows failed, call out the first failing flow by name — it's usually the most actionable one.

## Notes

- The skill's job ends at handoff. Don't reinvent the test-runner behaviour here — if something about per-flow recording, ordering, or artifact location needs to change, change it in `.maestro/scripts/run-smoke-tests.sh`.
- `.env.local` is git-ignored. Never stage or commit it, even if the user asks you to save their credentials.
- Artifacts default to `$HOME/woocommerce-maestro-output/` (outside the repo) — the repo's `.gitignore` still excludes the legacy `.maestro/output/` path for safety.
- Do NOT run more flows at once than the runner does. `adb shell screenrecord` only supports one invocation per device, and Maestro runs one flow at a time against a single emulator. The runner already runs the POS flows on their own device alongside the phone flows; it never runs two flows on one device.
