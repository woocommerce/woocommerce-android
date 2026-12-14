# Maestro Smoke Tests

Automated UI smoke tests for the WooCommerce Android P2 checklist:
WooMobile P2: Smoke testing page

## Operating Model

The suite has two store targets:

- `lab`: default for local development, repair loops, can-fail checks, and destructive iteration. Use an
  automation-owned WooCommerce store that is connected to Jetpack/WP.com with a dedicated WP.com test account.
- `shared`: `inpersonpayments.wpcomstaging.com`, for the flows tagged `store_shared`. Their checks need what this
  store's account has: a second store to switch to, and Google for WooCommerce.

Each flow runs against the lab store unless it is tagged `store_shared`. When a run includes both, the lab flows run
first. Before each store's flows, the runner clears the app data if the app was last logged in to a different store,
in this run or an earlier one, so the next flow logs in with this store's account. `--store lab|shared` runs every
selected flow against one store instead.

The not-Woo store login runs against the shared store and logs in to a WordPress.com-hosted site with that store's
account.

The runner refuses destructive flows against the shared store. Run them with `--store lab`.

## Local Setup

Install prerequisites:

```bash
source .maestro/scripts/configure-toolchain.sh
adb devices
```

Source the setup script from Bash or Zsh so its `JAVA_HOME` and `PATH` exports
remain active in the current shell.

The script selects an installed JDK 21, downloads the immutable Maestro 2.9.0
release archive into the workspace, verifies the SHA-256 in
`toolchain.properties`, and runs the checker. The runner and doctor fail fast
when either version differs.

The `maestro` server in `.mcp.json` is only used by the `maestro-flow-doctor` skill. It
runs this script when it starts, so it downloads Maestro into `build/` and needs JDK 21;
leave it disabled if you do not use that skill.

Create local credentials. With an agent, run the `/setup-test-stores` skill: it walks you through the file, tells you
which values to fill in yourself, and creates the test stores for the rest. By hand:

```bash
cp .maestro/env.example .maestro/.env.local
```

`env.example` lists the values you fill in first: `[you]` is your own WordPress.com test account and `[P2]` values
come from the smoke testing P2. The `[setup]` values after them are written by `setup-jn-store.sh` (see
[Provisioning a lab store](#provisioning-a-lab-store)). Do not paste credential values into agent conversations.
Validate the file before running flows, especially after pasting passwords:

```bash
.maestro/scripts/lint-env.py
```

Run the pre-flight doctor when setting up a machine or changing credentials:

```bash
.maestro/scripts/doctor.sh --profile full --device emulator-5554 --pos-device emulator-5556
```

The doctor validates tooling, `.env.local`, connected devices, and the English device locale. It does not install
or download an APK. The runner requires `--apk <path>` (see [Which APK to run against](#which-apk-to-run-against)),
so pass it to every run that is not `--plan`.

The selected device's primary system locale must use English (`en`, with any region). The doctor and runner fail before
APK setup or Maestro execution when another language is primary; they do not change the device language automatically.

### Provisioning a lab store

`.maestro/scripts/setup-jn-store.sh` turns a Jurassic Ninja site into the lab store:
it connects Jetpack to your own WordPress.com test account, creates WooCommerce REST
API keys, and writes the matching `.env.local` entries. Everything site-side runs over
SSH and wp-cli; only the WordPress.com calls go over HTTP.

The quickest path is the `/setup-test-stores` skill, which creates the site through the
`jurassic-ninja` ContextA8C MCP and then runs the script. To do it by hand instead,
create a site at
`https://jurassic.ninja/create/?woocommerce&woocommerce-import-sample-data`, take the
admin password from the notice the site shows in `/wp-admin`, and run:

```bash
.maestro/scripts/setup-jn-store.sh --site your-site.jurassic.ninja
```

The first run needs a test account for Jetpack to connect to. Supply it either by filling
`MAESTRO_WOO_LAB_WPCOM_EMAIL` and `MAESTRO_WOO_LAB_WPCOM_PASSWORD` in `.env.local`
beforehand, or by letting the script prompt when you run it in a terminal. The script
reads the account's username itself and writes `MAESTRO_WOO_LAB_WPCOM_USERNAME`.
Without a terminal, supply the passwords through the environment:

```bash
JN_SSH_PASS=… MAESTRO_WOO_LAB_WPCOM_EMAIL=… MAESTRO_WOO_LAB_WPCOM_PASSWORD=… \
  .maestro/scripts/setup-jn-store.sh --site your-site.jurassic.ninja
```

Requirements: `expect` (ships with macOS), `wc.oauth.app_id` and `wc.oauth.app_secret` in
`secrets.properties` (run `a8c-secrets decrypt`), and a **WordPress.com test
account with two-factor authentication disabled**. The OAuth password grant cannot answer
a 2FA challenge non-interactively. Use test accounts only.

The store ships with the WooCommerce sample products. The script tops it up to 100 products
and 100 completed orders, and adds one customer and a `maestro10` coupon. The negative-login
fixtures are filled in by hand.

`no_jetpack.yaml` and `push_no_jetpack.yaml` need a second site, with WooCommerce and without Jetpack. Only the
`full` profile runs them, and the skill creates the site when you set up for `full`. For one you created yourself, run:

```bash
.maestro/scripts/setup-jn-store.sh --no-jetpack-site your-other-site.jurassic.ninja
```

`jetpack_not_connected.yaml` needs a third site, with WooCommerce and Jetpack installed but
not connected. It also runs only in `full`, where the skill creates it too. For one you created yourself, run:

```bash
.maestro/scripts/setup-jn-store.sh --jetpack-not-connected-site your-third-site.jurassic.ninja
```

Jurassic Ninja sites expire after 7 days of inactivity. Re-run the script or the skill
against a new site when that happens; the WordPress.com account already in `.env.local`
is reused.

### Which APK to run against

The runner requires `--apk <path>`: a production release APK of `com.woocommerce.android`. Pass one of these:

- A published, draft, or release-candidate release. List releases with `gh release list --repo woocommerce/woocommerce-android --limit 10` (drafts and
  RCs show up when `gh` is authenticated with `gh auth login`), skipping Wear OS releases (their tags end in `w`), then download the phone universal APK:

  ```bash
  mkdir -p build/maestro-release-apk
  gh release download <tag> --repo woocommerce/woocommerce-android --pattern 'WooCommerce-<tag>-universal.apk' --dir build/maestro-release-apk --clobber
  ```

- The current checkout, for example while a branch adds test tags that the last release does not have yet:

  ```bash
  ./gradlew :WooCommerce:assembleVanillaRelease
  .maestro/scripts/run-smoke-tests.sh --apk WooCommerce/build/outputs/apk/vanilla/release/WooCommerce-vanilla-release.apk
  ```

Only the Vanilla release variant passes the package and debuggable checks described under "The runner" below.

Whenever the runner installs an APK, it validates it
with `aapt` first, so `aapt` has to be on `PATH` or under `build-tools` in
`ANDROID_HOME` or `ANDROID_SDK_ROOT`.

### Store data prerequisites

`orders_create` selects the first existing customer and edits only the customer copy attached to the order draft.
The app creates that `Order.Customer` in `OrderCreateEditCustomerAddFragment` and
`OrderCreateEditViewModel.onCustomerEdited` replaces only `orderDraft.customer`; it does not update the store customer.
The configured store must have at least one existing customer with an email address.

## Running

Default local run: `smoke_core` only, quarantine excluded, each flow against its own store.

```bash
.maestro/scripts/run-smoke-tests.sh --apk path/to/WooCommerce.apk
```

Common variants:

```bash
.maestro/scripts/run-smoke-tests.sh --profile core --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --plan --profile full
.maestro/scripts/run-smoke-tests.sh --profile full --device emulator-5554 --pos-device Pixel_Tablet_API_35 --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --profile pos --device Pixel_Tablet_API_35 --apk path/to/WooCommerce.apk
.maestro/scripts/doctor.sh --profile full --device emulator-5554 --pos-device emulator-5556
.maestro/scripts/run-smoke-tests.sh --device emulator-5554 --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --include-tags smoke_extended --include-quarantine --seed --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --include-tags quarantine --seed .maestro/flows/orders_create.yaml --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --store shared --include-tags smoke_core --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --repeat 3 --store lab --include-tags smoke_core --apk path/to/WooCommerce.apk
.maestro/scripts/run-smoke-tests.sh --profile full --device emulator-5554 --pos-device emulator-5556 --rerun-failed ~/woocommerce-maestro-output/20260708141815/report.xml --apk path/to/WooCommerce.apk
```

Profiles are copy/paste-safe presets:

- `core`: the `smoke_core` flows, with quarantine and Android system surfaces excluded.
- `full`: every flow except the quarantined ones, for release smoke testing. The phone flows run on `--device` and the
  POS flows on the tablet passed with `--pos-device`, at the same time, in one run with one seed, cleanup and report.
  The phone needs to be an English Pixel Launcher AVD on Android 16 or later, with the production app discoverable as
  `Woo` in the app drawer, for the `android_system` flows. They rely on that launcher: the app shortcuts flow waits for
  the "All apps" header in the app drawer, and the home widget flow taps the widget picker's Add button. Older launchers
  have neither, so these flows fail there even when the app works.
- `pos`: the POS flows only, quarantine excluded, on the tablet passed with `--device`.

`full` and `pos` seed their fixtures without `--seed`, because they include destructive flows. A selection that mixes
phone and POS flows needs `--pos-device`. A selection of only POS flows runs on `--pos-device` when it is given.
`--device` and `--pos-device` take an AVD name too. The runner starts an AVD that isn't running.

When a run has phone and POS flows, it runs them in two lanes at once, one flow on each device. The output says so,
and each line starts with the lane it comes from:

```
--- Running 2 flows in parallel: one on the phone, one on the POS tablet
phone │ 35 flow(s) x 1 on emulator-5556
pos   │ 2 flow(s) x 1 on emulator-5554
phone │ [1/35] login_not_wp_site (repeat 1/1)
pos   │ [1/2] pos_search_and_coupons (repeat 1/1)
```

The report keeps the run order. If one lane stops early, the other one finishes its flows, and the summary names the
lane and the flows left to run. Both lanes use the lab store, and the POS cash payment creates an order there while
the phone flows run. Pass `--no-parallel` to run the POS flows after the phone flows instead, for example while
investigating a failure that could come from that overlap. With `--no-parallel` the runner starts a tablet AVD only
when the POS flows begin, stopping the phone it started first.

Use `--plan` with a profile or tag selection to print the exact store, repeat count, filters, and ordered flow list.
Planning is side-effect-free: it does not load credentials, create output directories, or call Maestro/ADB.
Without `--exclude-tags`, `quarantine` stays excluded unless `--include-quarantine` is passed
or `--include-tags` names it. An explicit `--exclude-tags` list
replaces that default, so add `quarantine` to it to keep quarantined flows out. A zero-flow
selection is an error in both the runner and doctor.

`--rerun-failed report.xml` reads failed/flaky JUnit test cases and runs only those flow files. It still honors
store, device, APK, repeat, and profile options.

When something stops the run part way, such as a device running out of storage, a POS emulator that never boots, a
device that disconnects mid-flow or Ctrl-C, the runner prints what stopped it and where, then the command to finish the run:

```
--- Run interrupted
Stopped at: [30/37] install_upgrade
Cause:      the upgrade could not be set up, and putting the --apk build back on emulator-5556 failed: adb: failed to install ...: Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: ...]
Finished:   29 of 37 flow executions (27 passed, 2 failed)
Report:     ~/woocommerce-maestro-output/<timestamp>/report.html (partial)
Fix the cause, then run the 8 flow(s) that didn't finish:
  .maestro/scripts/run-smoke-tests.sh --rerun-failed ~/woocommerce-maestro-output/<timestamp>/remaining.xml ...
```

`remaining.xml` lists the flow that was running and every flow that never started. The partial report keeps the
finished flows and marks the rest interrupted or not run, and `tmp/results.log` records each flow's result as it
finishes. The command runs each remaining flow once, even when the run used `--repeat`. A run that stops before its
first flow prints the cause and the same command to run again.

The runner:

- requires `--apk <path>`, checks with `aapt` that it is the non-debuggable production package
  (`com.woocommerce.android`), and rejects dev or debuggable builds. It uninstalls the app before it installs the
  APK, so every run starts from a fresh install;
- sets the app language to German for the localization flow and resets it afterwards;
- installs the newest published release, logs in and installs the `--apk` build over it for the upgrade flow, so that build has to be signed with the release key;
- selects one connected device automatically, or prompts when several are attached, and runs the POS flows on
  `--pos-device`;
- captures and restores animation settings;
- turns off the device's autofill service during the run, so password save sheets cannot cover the app, and restores
  it afterwards;
- seeds deterministic fixtures through the WooCommerce REST API with `--seed`, which destructive flows require;
- writes created entity IDs to `run-manifest.json` when seeding;
- deletes those manifest IDs, and entities that carry the run ID, during cleanup;
- deletes the images the flows upload to run-owned products, signing in with the lab admin
  username and application password that `setup-jn-store.sh` writes;
- performs a guarded stale-orphan sweep for `SUITE-<date>-<hash>` entities older than 48h when seeding;
- retries each failed non-destructive flow once and records pass-on-retry as a passing flaky result;
- preserves flaky status in HTML/JUnit reports and `--rerun-failed` selection without failing the runner;
- never blindly retries a failed destructive mutation; cleanup runs first and the failure remains visible;
- when a failed flow's screen shows a WordPress.com verification challenge (an email code for a flagged account, or a 2FA code),
  skips the retry and the remaining WordPress.com flows on that store, and reports the cause in the run;
- redacts `MAESTRO_WOO_*` values from logs;
- stores artifacts outside the repo under `$HOME/woocommerce-maestro-output/<timestamp>/`;
- writes copy/paste commands into the HTML report for rerunning the same selection, rerunning failed flows, and running
  the doctor.

## Tags

- `smoke_core`: stable non-destructive release signal paths.
- `smoke_extended`: broader P2 coverage.
- `pos_tablet`: POS flows, tablet AVD required.
- `android_system`: launcher/system-surface flows, English Pixel Launcher AVD on Android 16 or later required.
- `app_locale_de`: the runner logs in and sets the app language to German first.
- `home_widget`: the runner removes Woo widgets from the home screen before and after the flow.
- `push_new_order`: the runner logs in and creates an order first, and passes its number and total to the flow. Needs `--seed`.
- `no_jetpack_store`: the runner resets the store without Jetpack first, over SSH: it uninstalls Jetpack and removes the WordPress.com connection.
- `jetpack_not_connected`: the runner disconnects Jetpack on the store with Jetpack not connected first, over SSH.
- `system_surface`: flow enters Android-owned UI; assertions stop at the documented handoff boundary.
- `destructive`: mutates store data.
- `store_shared`: runs against the shared store unless `--store` is passed; never combined with `destructive`.
- `app_upgrade`: the runner installs the newest published release, logs in and installs the `--apk` build over it first. Needs
  an `--apk` signed with the release key.
- `quarantine`: failing flows kept out of runs until they are fixed, excluded unless `--include-quarantine` is passed
  or `--include-tags` names it.

## Coverage

Traceability is committed in `.maestro/smoke-coverage.yaml`. Each flow declares covered checklist items in a `# p2:` header.

Validate offline:

```bash
.maestro/scripts/check-smoke-coverage.py
```

Regenerate strings env after copy changes:

```bash
.maestro/scripts/generate-strings-env.py --check-flow-references
```

## Documentation

The self-contained system guide lives at `.maestro/docs/index.html`.
