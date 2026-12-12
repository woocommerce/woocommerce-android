---
name: setup-test-stores
description: Walk a developer through setting up .maestro/.env.local for the Maestro smoke suite, step by step. Tells them which values to fill in themselves and where each one comes from, then provisions disposable Jurassic Ninja stores, connects Jetpack to their own WordPress.com test account, creates WooCommerce API keys, and writes the rest of the file. Use when the Maestro env file is missing or incomplete, when the doctor reports missing variables, when .env.local points at an expired store, or when a clean store is wanted.
user-invocable: true
allowed-tools: "Bash, Read, mcp__context-a8c__context-a8c-load-provider, mcp__context-a8c__context-a8c-execute-tool"
argument-hint: "[--profile core|full|pos] [--fresh]"
---

# Set up the Maestro env file and test stores

`.maestro/env.example` marks who fills in each value:

- **[P2]**: the developer copies it from the WooMobile P2 smoke testing page.
- **[you]**: the developer's own WordPress.com test account.
- **[setup]**: written by `.maestro/scripts/setup-jn-store.sh`.

The developer fills in the [P2] and [you] values. This skill creates the Jurassic Ninja (JN)
sites and runs the script for the [setup] values. Sites can only be created through the
`jurassic-ninja` ContextA8C MCP. Everything after "the site exists and its password is
known" is done by the script, which a developer can also run by hand against a site created
in a browser.

Never read `.env.local` or print a value from it. Check it only with `lint-env.py`, the
doctor and the probe in step 5, which report variable names or status codes. Never ask the
developer to paste a value into the conversation, and never pass a password as a
command-line argument.

## Prerequisites for the [setup] values

- ContextA8C MCP with the `jurassic-ninja` provider. Without it, point the developer to
  "Provisioning a lab store" in `.maestro/README.md` to create the sites in a browser and
  run the script by hand.
- `wc.oauth.app_id` and `wc.oauth.app_secret` in `secrets.properties` (see Environment
  Setup in `AGENTS.md`).
- `expect` on PATH (ships with macOS) for password-based SSH.

## Steps

1. **Create the file.** If `.maestro/.env.local` doesn't exist, copy it from the example:

   ```bash
   cp .maestro/env.example .maestro/.env.local
   ```

2. **Pick the profile.** Use `--profile` when given. Otherwise ask which profile the
   developer plans to run: `core` (the default run), `full` (every flow, on a phone and a
   tablet) or `pos` (the tablet flows only). The profile decides which variables are
   required and which sites step 7 creates.

3. **Check the file.**

   ```bash
   .maestro/scripts/lint-env.py
   source .maestro/scripts/configure-toolchain.sh && .maestro/scripts/doctor.sh --profile <profile>
   ```

   Ignore the doctor's device checks; the `smoke-tests` skill handles those. Sort
   every variable the doctor reports as missing by the tag above it in
   `.maestro/env.example`. If the lint fails, give the developer the line number and the fix
   it names, usually wrapping the value in single quotes.

4. **Ask for the [P2] and [you] values.** If the lint failed or any of them are missing,
   list what needs fixing in one message, grouped by where the values come from:

   - **[P2]**: the variable names, and the WooMobile P2 smoke testing page as the source.
   - **[you]**: `MAESTRO_WOO_LAB_WPCOM_EMAIL` and `MAESTRO_WOO_LAB_WPCOM_PASSWORD`, for a
     WordPress.com test account the developer owns. Two-factor authentication must be off,
     because the script connects Jetpack with an OAuth password grant that can't answer a
     2FA challenge. It must not be their personal account or the shared store's account:
     the lab stores get connected to it, and `login_wrong_account.yaml` needs an account
     without access to the wrong-account store.

   Tell them to wrap passwords in single quotes, and to leave the [setup] values empty
   because this skill fills them in. Ask them to edit the file and say when they're done,
   then run step 3 again. Repeat until the lint passes and no [P2] or [you] value is
   missing. Don't go on to step 5 before then, because step 5 loads the file in bash.

5. **Check which sites still work.** `core` and `pos` need only the lab store. `full` also
   needs a WooCommerce site without Jetpack (`no_jetpack.yaml`, `push_no_jetpack.yaml`) and
   one with Jetpack installed but not connected (`jetpack_not_connected.yaml`). Probe them
   in one bash call that sources the file, so no credential is read into the chat:

   ```bash
   ( set -a; . .maestro/.env.local; set +a
     probe() { if [ -n "$1" ]; then curl -s --max-time 15 -o /dev/null -w '%{http_code}' -u "$2:$3" "${1%/}/wp-json/wc/v3/products?per_page=1"; else echo unset; fi; }
     echo "lab: $(probe "$MAESTRO_WOO_LAB_JETPACK_STORE_URL" "$MAESTRO_WOO_LAB_CONSUMER_KEY" "$MAESTRO_WOO_LAB_CONSUMER_SECRET")"
     echo "no-jetpack: $(probe "$MAESTRO_WOO_NO_JETPACK_SITE_URL" "$MAESTRO_WOO_NO_JETPACK_CONSUMER_KEY" "$MAESTRO_WOO_NO_JETPACK_CONSUMER_SECRET")"
     echo "jetpack-not-connected: $(probe "$MAESTRO_WOO_JETPACK_NOT_CONNECTED_SITE_URL" "$MAESTRO_WOO_JETPACK_NOT_CONNECTED_CONSUMER_KEY" "$MAESTRO_WOO_JETPACK_NOT_CONNECTED_CONSUMER_SECRET")" )
   ```

   A site the profile needs has to be created when its probe prints `unset`, prints
   anything other than `200` (it expired, since JN sites expire separately), or the doctor
   reported one of its [setup] variables missing. With `--fresh`, create every site the
   profile needs. If none has to be created, go to step 10.

6. **Check the prerequisites, then confirm.** Before asking, make sure the `jurassic-ninja`
   provider loads and `expect` is on PATH. When the lab store has to be created, also check
   that `secrets.properties` exists, without reading it:

   ```bash
   test -f "$HOME/.a8c-secrets/$(cat .a8c-secrets/repo-id)/secrets.properties" && echo found
   ```

   If something is missing, tell the developer how to fix it (see Prerequisites) and stop
   before creating anything. Otherwise tell them which sites you'll create and that JN
   sites expire after 7 days without activity, then wait for their yes.

7. **Create the sites.** Run only the ones step 6 confirmed, and note each returned domain:

   ```
   lab store:                provision-site  features: {"woocommerce":"true","woocommerce-import-sample-data":"true","jetpack":"true"}
   without Jetpack:          provision-site  features: {"woocommerce":"true","jetpack":"false"}
   Jetpack not connected:    provision-site  features: {"woocommerce":"true","jetpack":"true"}
   ```

8. **Fetch their passwords.** For each site:

   ```
   list-sites  domain: <domain>, include_passwords: true, include_config: true
   ```

   `JN_PASSWORD` in the returned config is both the wp-admin and the SSH password. The admin
   username is `demo`. Do not echo these values in your reply.

9. **Configure the sites.** Pass each password through the environment so it never lands in
   `ps` output:

   ```bash
   JN_SSH_PASS='<lab JN_PASSWORD>' .maestro/scripts/setup-jn-store.sh --site <lab domain>
   JN_SSH_PASS='<no-Jetpack JN_PASSWORD>' .maestro/scripts/setup-jn-store.sh --no-jetpack-site <no-Jetpack domain>
   JN_SSH_PASS='<third JN_PASSWORD>' .maestro/scripts/setup-jn-store.sh --jetpack-not-connected-site <third domain>
   ```

   The script waits for JN to finish provisioning (it answers HTTP before its plugins
   finish installing), connects Jetpack to the [you] account, creates the API keys, and
   writes the [setup] values into `.maestro/.env.local`.

10. **Check again and hand off.** Run step 3 again. Report the URLs of the sites you
    configured, the lab store's blog ID if you configured it, and any variable still
    missing; never a credential. To run the suite, use the `smoke-tests` skill, which prepares the APK, picks
    the devices and prints the run command.

## What the provisioned store supports

A fresh store has the WooCommerce sample products. The script tops it up to 100 products
and 100 completed orders, and adds one customer and a `maestro10` coupon, so the product,
order and dashboard flows run against it.

The site without Jetpack gets the same orders and products as the lab store, and the site
with Jetpack not connected only gets API keys. Their flows log in with the site credentials,
and the runner resets each one before its flow runs.

## Notes

- JN sites expire after 7 days of inactivity. Re-run this skill when a store stops
  responding; it reuses the WordPress.com account already in `.env.local`.
- If the script can't connect Jetpack because WordPress.com answers `needs_2fa` with `email`
  as the only entry in `two_step_supported_auth_types`, 2FA is probably not the cause:
  WordPress.com has likely flagged the account. Ask the developer to check the account and
  clear the flag, then run step 9 again for the same site; a second run on an
  already-registered site works.
- Only test stores and test accounts. Destructive flows publish and delete real data.
- The previous `.env.local` is backed up outside the repository, because `.gitignore`
  matches `.env.local` exactly and a sibling backup file would not be ignored.
