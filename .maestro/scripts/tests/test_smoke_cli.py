#!/usr/bin/env python3
"""Public CLI contract tests for the Android Maestro smoke runner."""

from __future__ import annotations

import json
import os
import signal
import subprocess
import tempfile
import time
import unittest
from pathlib import Path


SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent.parent
RUNNER = REPO_ROOT / ".maestro" / "scripts" / "run-smoke-tests.sh"
DOCTOR = REPO_ROOT / ".maestro" / "scripts" / "doctor.py"
GOLDEN_DIR = SCRIPT_DIR / "golden"
GOOGLE_AUTOFILL_SERVICE = "com.google.android.gms/.autofill.service.AutofillService"
LOGIN_NOT_WP_SITE_FLOW = REPO_ROOT / ".maestro" / "flows" / "login_not_wp_site.yaml"
LAB_STORE_ENV = {
    "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
    "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
    "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "selected-password",
}


INSUFFICIENT_STORAGE_ERROR = (
    "adb: failed to install WooCommerce.apk: "
    "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: Failed to override installation location]"
)


def release_app_stub(directory: Path, record: Path, failure: str = "") -> Path:
    """Stand in for ensure_release_app.py so runner tests never call GitHub or install anything.

    failure "install" fails every --apk install; "upgrade" fails the upgrade setup and then
    the --apk install that puts the build back, as a device without free space does.
    """
    stub = directory / "ensure-release-app"
    upgrade_marker = directory / "upgrade-attempted"
    body = (
        "#!/usr/bin/env python3\n"
        "import pathlib, sys\n"
        f"with open({str(record)!r}, 'a', encoding='utf-8') as handle:\n"
        "    handle.write('RELEASE_APP:' + ' '.join(sys.argv[1:]) + '\\n')\n"
        f"failure = {failure!r}\n"
        f"marker = pathlib.Path({str(upgrade_marker)!r})\n"
        "def fail():\n"
        f"    print('Production release app check failed: ' + {INSUFFICIENT_STORAGE_ERROR!r}, file=sys.stderr)\n"
        "    sys.exit(1)\n"
        "if failure == 'install' and '--apk' in sys.argv:\n"
        "    fail()\n"
        "if failure == 'upgrade' and '--latest-release' in sys.argv:\n"
        "    marker.touch()\n"
        "    fail()\n"
        "if failure == 'upgrade' and '--apk' in sys.argv and marker.exists():\n"
        "    fail()\n"
    )
    stub.write_text(body)
    stub.chmod(0o755)
    return stub


def hierarchy_snippets(temporary_path: Path, hierarchies: dict[str, dict[str, str]]) -> str:
    """Fake Maestro writes these screen hierarchies and fails when the flow argument matches."""
    snippets = ""
    for match_index, (match, files) in enumerate(hierarchies.items()):
        commands = ""
        for file_index, (relative, text) in enumerate(files.items()):
            fixture = temporary_path / f"hierarchy-{match_index}-{file_index}.json"
            fixture.write_text(text)
            commands += (
                f'  mkdir -p "$(dirname "$debug_out/{relative}")"\n'
                f"  cp '{fixture}' \"$debug_out/{relative}\"\n"
            )
        snippets += (
            f'case "$*" in *{match}*)\n'
            "  debug_out=\n  prev=\n"
            "  for arg in \"$@\"; do\n"
            '    if [ "$prev" = --debug-output ]; then debug_out=$arg; fi\n'
            "    prev=$arg\n"
            "  done\n"
            + commands
            + "  exit 1 ;;\n"
            "esac\n"
        )
    return snippets


CLEAN_HIERARCHY = json.dumps({"text": "Order list"})
EMAIL_CODE_HIERARCHY = json.dumps(
    {"text": "Check your email for a verification code from WordPress.com, then enter it to continue."}
)
TWO_FACTOR_HIERARCHY = json.dumps({"resource-id": "com.woocommerce.android:id/login_2fa_row"})
SHARED_STORE_ENV = {
    "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://shared.example.com",
    "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
    "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "secret",
    "MAESTRO_WOO_SHARED_WPCOM_USERNAME": "shared",
    "MAESTRO_WOO_WRONG_ACCOUNT_STORE_URL": "https://wrong-account.example.com",
    "MAESTRO_WOO_NOT_A_WOO_STORE_URL": "https://not-woo.example.com",
    "MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_USERNAME": "admin",
    "MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_PASSWORD": "secret",
}


def run_and_interrupt(
    command: list[str], env: dict[str, str], markers: tuple[str, ...]
) -> subprocess.CompletedProcess[str]:
    """Runs the runner and, once every marker has been printed, sends SIGINT to its whole
    process group, as Ctrl-C in a terminal does."""
    with tempfile.TemporaryFile(mode="w+", encoding="utf-8") as stderr:
        process = subprocess.Popen(
            command,
            cwd=REPO_ROOT,
            env=env,
            stdout=subprocess.PIPE,
            stderr=stderr,
            stdin=subprocess.DEVNULL,
            text=True,
            start_new_session=True,
        )
        assert process.stdout is not None
        output = []
        pending = list(markers)
        for line in process.stdout:
            output.append(line)
            pending = [marker for marker in pending if marker not in line]
            if not pending:
                # Lets Maestro get going in the flow before the Ctrl-C.
                time.sleep(2)
                os.killpg(process.pid, signal.SIGINT)
                break
        output.append(process.stdout.read())
        process.stdout.close()
        process.wait(timeout=120)
        stderr.seek(0)
        return subprocess.CompletedProcess(command, process.returncode, "".join(output), stderr.read())


def maestro_runs(maestro_args: str, flow: str) -> list[str]:
    return [line for line in maestro_args.splitlines() if line.startswith("ARGS:") and flow in line]


def report_texts(output: Path) -> dict[str, str]:
    return {path.name: path.read_text(encoding="utf-8") for path in output.rglob("report.*")}


class SmokeCliContractTest(unittest.TestCase):
    def test_not_wp_site_flow_verifies_recovery_preserves_the_entered_address(self) -> None:
        source = LOGIN_NOT_WP_SITE_FLOW.read_text(encoding="utf-8")

        recovery = source.index('- tapOn:\n    text: "Try another store"')
        preserved_address = source.index(
            '- assertVisible:\n'
            '    id: "input"\n'
            '    text: "google.com"\n'
            '    label: "Verify the last entered site address is preserved"'
        )
        self.assertLess(recovery, preserved_address)

    def test_device_media_fixture_is_prepared_only_for_the_media_flow(self) -> None:
        source = RUNNER.read_text(encoding="utf-8")

        self.assertIn('"$(basename "$flow")" == "products_media_upload.yaml"', source)
        self.assertIn('if [[ ! -f "$MEDIA_FIXTURE" ]]; then', source)
        self.assertIn('adb -s "$DEVICE_SERIAL" push "$MEDIA_FIXTURE"', source)
        self.assertLess(
            source.index("prepare_device_media_fixture\n"),
            source.index('echo "--- Stale automation orphan sweep"'),
        )

    def test_device_locale_is_checked_before_release_app_setup(self) -> None:
        runner_source = RUNNER.read_text(encoding="utf-8")
        doctor_source = DOCTOR.read_text(encoding="utf-8")

        self.assertLess(
            runner_source.index('python3 "$CHECK_DEVICE_LOCALE_SCRIPT" --device "$serial"'),
            runner_source.index('echo "--- Ensuring production release app"'),
        )
        self.assertIn("ensure_english_device_locale(device)", doctor_source)

    def test_cleanup_finishes_before_reports_and_participates_in_exit_status(self) -> None:
        source = RUNNER.read_text(encoding="utf-8")

        self.assertLess(
            source.index('echo "--- Cleaning run-owned fixtures"'),
            source.index('echo "--- Generating reports"'),
        )
        self.assertIn('|| "$CLEANUP_FAILED" -gt 0', source)
        self.assertNotIn('cleanup --manifest "$MANIFEST_FILE" --store "$STORE" || true', source)

    def test_destructive_flows_are_not_blindly_retried(self) -> None:
        source = RUNNER.read_text(encoding="utf-8")

        self.assertIn('if flow_has_any_tag "$flow" destructive; then', source)
        self.assertIn('echo "  destructive flow failed; automatic retry is disabled"', source)

    def run_runner(self, *args: str) -> tuple[subprocess.CompletedProcess[str], Path]:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        output_root = Path(temporary_directory.name) / "output"
        env = {
            **os.environ,
            "PATH": "/usr/bin:/bin",
            "WOO_MAESTRO_ENV_FILE": str(Path(temporary_directory.name) / "missing.env"),
            "WOO_MAESTRO_OUTPUT_DIR": str(output_root),
            "WOO_MAESTRO_ENSURE_RELEASE_APP_SCRIPT": str(
                release_app_stub(Path(temporary_directory.name), Path(temporary_directory.name) / "release-app")
            ),
        }
        result = subprocess.run(
            [str(RUNNER), "--no-open", *args],
            cwd=REPO_ROOT,
            env=env,
            capture_output=True,
            text=True,
            check=False,
        )
        return result, output_root

    def run_with_fake_device_tools(
        self,
        *args: str,
        env_overrides: dict[str, str] | None = None,
        maestro_version: str = "2.9.0",
        attached_devices: tuple[str, ...] = (),
        include_default_apk: bool = True,
    ) -> tuple[subprocess.CompletedProcess[str], Path]:
        if include_default_apk and "--apk" not in args:
            args = ("--apk", "/tmp/fake-release.apk", *args)
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        temporary_path = Path(temporary_directory.name)
        fake_bin = temporary_path / "bin"
        fake_bin.mkdir()
        adb_marker = temporary_path / "adb-invoked"

        maestro = fake_bin / "maestro"
        maestro.write_text(
            "#!/bin/sh\n"
            "if [ \"${1:-}\" = --version ]; then\n"
            f"  printf '%s\\n' '{maestro_version}'\n"
            "fi\n"
        )
        maestro.chmod(0o755)
        java = fake_bin / "java"
        java.write_text("#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n")
        java.chmod(0o755)
        adb = fake_bin / "adb"
        adb.write_text(
            "#!/bin/sh\n"
            f": > '{adb_marker}'\n"
            "printf 'List of devices attached\\n'\n"
            + "".join(f"printf '%s\\tdevice\\n' '{serial}'\n" for serial in attached_devices)
        )
        adb.chmod(0o755)

        env = {key: value for key, value in os.environ.items() if not key.startswith("MAESTRO_WOO_")}
        env.update(
            {
                "HOME": str(temporary_path),
                "PATH": f"{fake_bin}:/usr/bin:/bin",
                "WOO_MAESTRO_ENV_FILE": str(temporary_path / "missing.env"),
                "WOO_MAESTRO_OUTPUT_DIR": str(temporary_path / "output"),
            }
        )
        stub = release_app_stub(temporary_path, temporary_path / "release-app")
        env["WOO_MAESTRO_ENSURE_RELEASE_APP_SCRIPT"] = str(stub)
        env.update(env_overrides or {})
        result = subprocess.run(
            [str(RUNNER), "--no-open", *args],
            cwd=REPO_ROOT,
            env=env,
            capture_output=True,
            text=True,
            check=False,
        )
        return result, adb_marker

    def run_with_order_recording_tools(
        self,
        *args: str,
        env_overrides: dict[str, str],
    ) -> tuple[subprocess.CompletedProcess[str], list[str]]:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        temporary_path = Path(temporary_directory.name)
        fake_bin = temporary_path / "bin"
        fake_bin.mkdir()
        events = temporary_path / "events"

        maestro = fake_bin / "maestro"
        maestro.write_text(
            "#!/bin/sh\n"
            "if [ \"${1:-}\" = --version ]; then printf '%s\\n' '2.9.0'; fi\n"
        )
        maestro.chmod(0o755)
        java = fake_bin / "java"
        java.write_text("#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n")
        java.chmod(0o755)
        adb = fake_bin / "adb"
        adb.write_text(
            "#!/bin/sh\n"
            f"printf 'adb\\n' >> '{events}'\n"
            "printf 'List of devices attached\\n'\n"
        )
        adb.chmod(0o755)
        seed_script = temporary_path / "seed-fixtures"
        seed_script.write_text(
            "#!/bin/sh\n"
            "command=$1\n"
            f"printf '%s\\n' \"$command\" >> '{events}'\n"
        )
        seed_script.chmod(0o755)

        env = {key: value for key, value in os.environ.items() if not key.startswith("MAESTRO_WOO_")}
        env.update(
            {
                "HOME": str(temporary_path),
                "PATH": f"{fake_bin}:/usr/bin:/bin",
                "WOO_MAESTRO_ENV_FILE": str(temporary_path / "missing.env"),
                "WOO_MAESTRO_OUTPUT_DIR": str(temporary_path / "output"),
                "WOO_MAESTRO_SEED_SCRIPT": str(seed_script),
                "WOO_MAESTRO_ENSURE_RELEASE_APP_SCRIPT": str(
                    release_app_stub(temporary_path, temporary_path / "release-app")
                ),
                **env_overrides,
            }
        )
        result = subprocess.run(
            [str(RUNNER), "--no-open", *args],
            cwd=REPO_ROOT,
            env=env,
            capture_output=True,
            text=True,
            check=False,
        )
        recorded_events = events.read_text().splitlines() if events.exists() else []
        return result, recorded_events

    def run_with_recorded_maestro_args(
        self,
        *args: str,
        env_overrides: dict[str, str],
        fail_first_attempt: bool = False,
        device_locale: str = "en-US",
        screenshot_names: tuple[str, ...] = (),
        device_store_host: str = "",
        failing_flows: tuple[str, ...] = (),
        attached_devices: tuple[str, ...] = ("emulator-5554",),
        hierarchies: dict[str, dict[str, str]] | None = None,
        release_app_failure: str = "",
        failing_adb_command: str = "",
        lost_device_flow: str = "",
        lost_device_adb_command: str = "",
        maestro_seconds: float = 0,
        started_avd: str = "",
        maestro_output_line: str = "",
        lost_device_serial: str = "",
        interrupt_on: tuple[str, ...] = (),
    ) -> tuple[subprocess.CompletedProcess[str], str, Path]:
        if "--apk" not in args:
            args = ("--apk", "/tmp/fake-release.apk", *args)
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        temporary_path = Path(temporary_directory.name)
        fake_bin = temporary_path / "bin"
        fake_bin.mkdir()
        maestro_args = temporary_path / "maestro-args"
        store_marker = temporary_path / "store-marker"
        if device_store_host:
            store_marker.write_text(device_store_host + "\n")
        first_attempt_marker = temporary_path / "first-attempt-failed"
        # Once this exists, the device is gone: adb no longer lists it and every other adb
        # command fails, as with an emulator that was killed.
        device_lost_marker = temporary_path / "device-lost"

        maestro = fake_bin / "maestro"
        maestro.write_text(
            "#!/bin/sh\n"
            "if [ \"${1:-}\" = --version ]; then printf '%s\\n' '2.9.0'; exit 0; fi\n"
            + (f"printf '%s\\n' '{maestro_output_line}'\n" if maestro_output_line else "")
            + f"printf 'ARGS:%s\\n' \"$*\" >> '{maestro_args}'\n"
            f"env | grep -E '^(MAESTRO_)?WOO_' | sort >> '{maestro_args}'\n"
            # A flow that takes a while shows whether another flow started meanwhile.
            + (f"sleep {maestro_seconds}\nprintf 'DONE:%s\\n' \"$*\" >> '{maestro_args}'\n" if maestro_seconds else "")
            + hierarchy_snippets(temporary_path, hierarchies or {})
            # Maestro 2.9.0 writes named screenshots under --debug-output, in a
            # directory named after the flow, never into the working directory.
            + (
                "debug_out=\nprev=\n"
                "for arg in \"$@\"; do\n"
                "  if [ \"$prev\" = --debug-output ]; then debug_out=$arg; fi\n"
                "  prev=$arg\n"
                "done\n"
                "if [ -n \"$debug_out\" ]; then\n"
                "  mkdir -p \"$debug_out/Flow name with spaces/takeScreenshot\"\n"
                + "".join(
                    f"  : > \"$debug_out/Flow name with spaces/takeScreenshot/{name}.png\"\n"
                    for name in screenshot_names
                )
                + "fi\n"
                if screenshot_names
                else ""
            )
            + "".join(f"case \"$*\" in *{name}.yaml*) exit 1 ;; esac\n" for name in failing_flows)
            + (
                f"case \"$*\" in *{lost_device_flow}.yaml*) : > '{device_lost_marker}'; exit 1 ;; esac\n"
                if lost_device_flow
                else ""
            )
            + (
                f"if [ ! -f '{first_attempt_marker}' ]; then\n"
                f"  : > '{first_attempt_marker}'\n"
                "  exit 1\n"
                "fi\n"
                if fail_first_attempt
                else ""
            )
        )
        maestro.chmod(0o755)
        java = fake_bin / "java"
        java.write_text("#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n")
        java.chmod(0o755)
        android_home = temporary_path / "android-sdk"
        avd_booted_marker = temporary_path / "avd-booted"
        if started_avd:
            # The runner starts this AVD itself; it boots as the first attached serial.
            (android_home / "emulator").mkdir(parents=True)
            emulator = android_home / "emulator" / "emulator"
            emulator.write_text(
                "#!/bin/sh\n"
                f"if [ \"${{1:-}}\" = -list-avds ]; then printf '%s\\n' '{started_avd}'; else : > '{avd_booted_marker}'; fi\n"
                "exit 0\n"
            )
            emulator.chmod(0o755)
        adb = fake_bin / "adb"
        adb.write_text(
            "#!/bin/sh\n"
            + (
                # Shutting the emulator down makes adb stop listing it, like the real one.
                f"case \"$*\" in devices) printf 'List of devices attached\\n'; "
                f"if [ -f '{avd_booted_marker}' ] && [ ! -f '{device_lost_marker}' ]; then printf 'emulator-5554\\tdevice\\n'; fi; exit 0 ;; "
                f"*'emu kill'*) : > '{device_lost_marker}'; exit 0 ;; "
                f"*'emu avd name'*) printf '%s\\n' '{started_avd}'; exit 0 ;; "
                "*'getprop sys.boot_completed'*) printf '1\\n'; exit 0 ;; esac\n"
                if started_avd
                else ""
            )
            + (
                f"if printf '%s\\n' \"$*\" | grep -q '{lost_device_adb_command}'; then : > '{device_lost_marker}'; fi\n"
                if lost_device_adb_command
                else ""
            )
            + (
                # Only that device is gone: the other one keeps working.
                f"if [ -f '{device_lost_marker}' ]; then\n"
                "  if [ \"${1:-}\" = devices ]; then\n"
                "    printf 'List of devices attached\\n'\n"
                + "".join(
                    f"    printf '%s\\tdevice\\n' '{serial}'\n"
                    for serial in attached_devices
                    if serial != lost_device_serial
                )
                + "    exit 0\n"
                "  fi\n"
                f"  case \" $* \" in *' -s {lost_device_serial} '*) echo \"error: device not found\" >&2; exit 1 ;; esac\n"
                "fi\n"
                if lost_device_serial
                else f"if [ -f '{device_lost_marker}' ]; then\n"
                "  if [ \"${1:-}\" = devices ]; then printf 'List of devices attached\\n'; exit 0; fi\n"
                "  echo \"error: device not found\" >&2\n"
                "  exit 1\n"
                "fi\n"
            )
            + (
                f"if printf '%s\\n' \"$*\" | grep -q '{failing_adb_command}'; then\n"
                "  echo 'error: device offline' >&2\n"
                "  exit 1\n"
                "fi\n"
                if failing_adb_command
                else ""
            )
            + "if printf '%s\\n' \"$*\" | grep -q 'cat /data/local/tmp/woo-maestro-store'; then\n"
            f"  cat '{store_marker}' 2>/dev/null\n"
            "  exit 0\n"
            "fi\n"
            "if printf '%s\\n' \"$*\" | grep -q '> /data/local/tmp/woo-maestro-store'; then\n"
            f"  printf '%s\\n' \"$*\" | sed -E \"s/.*echo '([^']*)'.*/\\1/\" > '{store_marker}'\n"
            "  exit 0\n"
            "fi\n"
            "if printf '%s\\n' \"$*\" | grep -q 'rm -f /data/local/tmp/woo-maestro-store'; then\n"
            f"  rm -f '{store_marker}'\n"
            "  exit 0\n"
            "fi\n"
            "if printf '%s\\n' \"$*\" | grep -qE 'secure autofill_service|pm clear'; then\n"
            f"  printf 'ADB:%s\\n' \"$*\" >> '{maestro_args}'\n"
            "fi\n"
            "if [ \"${1:-}\" = devices ]; then\n"
            "  printf 'List of devices attached\\n'\n"
            + "".join(f"  printf '%s\\tdevice\\n' '{serial}'\n" for serial in attached_devices)
            + "elif printf '%s\\n' \"$*\" | grep -q 'settings get secure autofill_service'; then\n"
            f"  printf '%s\\n' '{GOOGLE_AUTOFILL_SERVICE}'\n"
            "elif printf '%s\\n' \"$*\" | grep -q 'shell cmd locale get-device-locale'; then\n"
            f"  printf '%s\\n' '{device_locale}'\n"
            "elif printf '%s\\n' \"$*\" | grep -q 'shell pm path com.woocommerce.android'; then\n"
            "  printf 'package:/data/app/com.woocommerce.android/base.apk\\n'\n"
            "elif printf '%s\\n' \"$*\" | grep -q 'shell dumpsys package com.woocommerce.android'; then\n"
            "  printf '  versionName=25.4\\n  flags=[ HAS_CODE ]\\n'\n"
            "elif printf '%s\\n' \"$*\" | grep -q 'settings get global'; then\n"
            "  printf '1\\n'\n"
            # A pull lands the recording on the host, like the real adb does.
            "elif printf '%s\\n' \"$*\" | grep -q ' pull '; then\n"
            "  : > \"$(printf '%s\\n' \"$*\" | awk '{print $NF}')\"\n"
            "fi\n"
        )
        adb.chmod(0o755)

        seed_script = temporary_path / "seed-fixtures"
        seed_script.write_text(f"#!/bin/sh\nprintf 'SEED:%s\\n' \"$1\" >> '{maestro_args}'\n")
        seed_script.chmod(0o755)

        env = {key: value for key, value in os.environ.items() if not key.startswith("MAESTRO_WOO_")}
        env.update(
            {
                "HOME": str(temporary_path),
                "PATH": f"{fake_bin}:/usr/bin:/bin",
                "WOO_MAESTRO_ENV_FILE": str(temporary_path / "missing.env"),
                "WOO_MAESTRO_OUTPUT_DIR": str(temporary_path / "output"),
                "WOO_MAESTRO_SEED_SCRIPT": str(seed_script),
                "WOO_MAESTRO_ENSURE_RELEASE_APP_SCRIPT": str(
                    release_app_stub(temporary_path, maestro_args, release_app_failure)
                ),
                "ANDROID_HOME": str(android_home),
                **env_overrides,
            }
        )
        if interrupt_on:
            result = run_and_interrupt([str(RUNNER), "--no-open", *args], env, interrupt_on)
        else:
            result = subprocess.run(
                [str(RUNNER), "--no-open", *args],
                cwd=REPO_ROOT,
                env=env,
                capture_output=True,
                text=True,
                check=False,
                stdin=subprocess.DEVNULL,
            )
        return (
            result,
            maestro_args.read_text(encoding="utf-8") if maestro_args.exists() else "",
            temporary_path / "output",
        )

    def run_login_successful_with_recorded_maestro_args(
        self,
    ) -> tuple[subprocess.CompletedProcess[str], str, Path]:
        return self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "selected-password",
                "MAESTRO_WOO_LAB_CONSUMER_SECRET": "selected-rest-secret",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "other-store-secret",
            },
        )

    def assert_golden(self, result: subprocess.CompletedProcess[str], name: str) -> None:
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(result.stderr, "")
        self.assertEqual(result.stdout, (GOLDEN_DIR / name).read_text())

    def test_upgrade_checks_the_published_baseline_before_installing_the_build(self) -> None:
        result, maestro_args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--apk",
            "/tmp/WooCommerce-vanilla-release.apk",
            ".maestro/flows/install_upgrade.yaml",
            env_overrides=LAB_STORE_ENV,
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        lines = maestro_args.splitlines()
        latest = lines.index("RELEASE_APP:--device emulator-5554 --latest-release")
        upgrade = lines.index("RELEASE_APP:--device emulator-5554 --upgrade-to /tmp/WooCommerce-vanilla-release.apk")
        self.assertLess(latest, upgrade)

    def flow_list(self, *names: str) -> str:
        """A JUnit report that makes --rerun-failed run these flows in this order."""
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "flows.xml"
        report.write_text(
            "<testsuite>"
            + "".join(f'<testcase name="{name}"><failure message="failed" /></testcase>' for name in names)
            + "</testsuite>",
            encoding="utf-8",
        )
        return str(report)

    def test_interrupted_run_names_the_cause_and_how_to_finish_the_remaining_flows(self) -> None:
        flows = self.flow_list("dashboard_stats", "install_upgrade", "orders_list_and_search")

        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            "--rerun-failed",
            flows,
            env_overrides=LAB_STORE_ENV,
            release_app_failure="upgrade",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(maestro_runs(maestro_args, "dashboard_stats.yaml")), 1, maestro_args)
        self.assertEqual(maestro_runs(maestro_args, "orders_list_and_search.yaml"), [], maestro_args)
        self.assertIn("--- Run interrupted", result.stdout)
        self.assertIn("Stopped at: [2/3] install_upgrade", result.stdout)
        self.assertIn(
            "Cause:      the upgrade could not be set up, and putting the --apk build back on emulator-5554 failed: "
            + INSUFFICIENT_STORAGE_ERROR,
            result.stdout,
        )
        self.assertIn("Finished:   1 of 3 flow executions (1 passed, 0 failed)", result.stdout)

        run_dir = next(output.iterdir())
        remaining = run_dir / "remaining.xml"
        self.assertIn(f"  .maestro/scripts/run-smoke-tests.sh --rerun-failed {remaining} ", result.stdout)
        self.assertIn("--repeat 1 ", result.stdout)
        remaining_text = remaining.read_text(encoding="utf-8")
        self.assertLess(remaining_text.index('name="install_upgrade"'), remaining_text.index('name="orders_list_and_search"'))
        self.assertNotIn("dashboard_stats", remaining_text)

        reports = report_texts(output)
        self.assertIn('<testcase classname="maestro.1" name="dashboard_stats"', reports["report.xml"])
        self.assertIn('<error message="INTERRUPTED">', reports["report.xml"])
        self.assertIn('errors="1" skipped="1"', reports["report.xml"])
        self.assertIn("INSUFFICIENT_STORAGE", reports["report.html"])
        self.assertIn("Run interrupted", reports["report.html"])
        self.assertIn("PASS|1|dashboard_stats|", (run_dir / "tmp" / "results.log").read_text(encoding="utf-8"))

    def test_unexpected_command_failure_is_reported_with_its_location(self) -> None:
        result, _, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            failing_adb_command="pm clear",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Stopped at: [1/1] dashboard_stats", result.stdout)
        self.assertRegex(
            result.stdout,
            r"Cause: +command failed with exit status 1 \(run-smoke-tests\.sh:\d+, in switch_store\): adb .*pm clear",
        )
        self.assertFalse((next(output.iterdir()) / "remaining.xml").read_text(encoding="utf-8") == "")

    def test_unexpected_failure_on_an_emulator_the_runner_started_names_the_command(self) -> None:
        # Cleanup shuts that emulator down before the summary, which must not read as lost.
        result, _, _ = self.run_with_recorded_maestro_args(
            "--device",
            "Test_Phone_AVD",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            failing_adb_command="pm clear",
            attached_devices=(),
            started_avd="Test_Phone_AVD",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("--- Starting the Test_Phone_AVD emulator", result.stdout)
        self.assertRegex(
            result.stdout,
            r"Cause: +command failed with exit status 1 \(run-smoke-tests\.sh:\d+, in switch_store\): adb .*pm clear",
        )
        self.assertNotIn("lost the connection", result.stdout)

    def test_device_lost_mid_flow_stops_the_run_and_keeps_that_flow_for_the_resume(self) -> None:
        flows = self.flow_list("dashboard_stats", "orders_list_and_search", "products_list_and_sort")

        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            "--rerun-failed",
            flows,
            env_overrides=LAB_STORE_ENV,
            lost_device_flow="orders_list_and_search",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(maestro_runs(maestro_args, "orders_list_and_search.yaml")), 1, maestro_args)
        self.assertNotIn("retrying once", result.stdout)
        self.assertEqual(maestro_runs(maestro_args, "products_list_and_sort.yaml"), [], maestro_args)
        self.assertIn("Stopped at: [2/3] orders_list_and_search", result.stdout)
        self.assertIn("Cause:      lost the connection to emulator-5554 during the flow", result.stdout)
        self.assertIn("Finished:   1 of 3 flow executions (1 passed, 0 failed)", result.stdout)
        run_dir = next(output.iterdir())
        remaining_text = (run_dir / "remaining.xml").read_text(encoding="utf-8")
        self.assertIn('name="orders_list_and_search"', remaining_text)
        self.assertIn('name="products_list_and_sort"', remaining_text)
        self.assertNotIn("dashboard_stats", remaining_text)
        self.assertNotIn("orders_list_and_search", (run_dir / "tmp" / "results.log").read_text(encoding="utf-8"))

    def test_device_lost_during_the_last_flow_still_reports_the_interruption(self) -> None:
        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            lost_device_flow="dashboard_stats",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(len(maestro_runs(maestro_args, "dashboard_stats.yaml")), 1, maestro_args)
        self.assertIn("Stopped at: [1/1] dashboard_stats", result.stdout)
        self.assertIn("Cause:      lost the connection to emulator-5554 during the flow", result.stdout)
        self.assertIn('name="dashboard_stats"', (next(output.iterdir()) / "remaining.xml").read_text(encoding="utf-8"))

    def test_device_lost_between_flows_is_named_instead_of_the_adb_command(self) -> None:
        result, _, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            lost_device_adb_command="pm clear",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Stopped at: [1/1] dashboard_stats", result.stdout)
        self.assertIn("Cause:      lost the connection to emulator-5554\n", result.stdout)

    def test_resume_command_keeps_the_output_dir(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        output_root = Path(temporary_directory.name) / "custom output"

        result, _, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            "--output-dir",
            str(output_root),
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            lost_device_flow="dashboard_stats",
        )

        self.assertNotEqual(result.returncode, 0)
        remaining = next(output_root.iterdir()) / "remaining.xml"
        self.assertIn(
            f"--rerun-failed '{remaining}' ",
            result.stdout,
        )
        self.assertIn(f"--output-dir '{output_root}' ", result.stdout)

    def test_run_that_stops_before_the_first_flow_says_to_run_the_same_command_again(self) -> None:
        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            release_app_failure="install",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(maestro_runs(maestro_args, "dashboard_stats.yaml"), [])
        self.assertIn("--- Run stopped before the first flow", result.stdout)
        self.assertIn(
            "Cause: could not install the --apk build on emulator-5554: " + INSUFFICIENT_STORAGE_ERROR, result.stdout
        )
        self.assertIn("  .maestro/scripts/run-smoke-tests.sh .maestro/flows/dashboard_stats.yaml", result.stdout)
        self.assertFalse((next(output.iterdir()) / "remaining.xml").exists())

    def test_completed_run_does_not_report_an_interruption(self) -> None:
        result, _, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            failing_flows=("dashboard_stats",),
        )

        self.assertEqual(result.returncode, 1, result.stderr)
        self.assertNotIn("interrupted", result.stdout.lower())
        self.assertNotIn("Run stopped", result.stdout)
        self.assertFalse((next(output.iterdir()) / "remaining.xml").exists())
        self.assertNotIn("Run interrupted", report_texts(output)["report.html"])

    def test_wpcom_email_verification_skips_retry_and_remaining_same_store_flows(self) -> None:
        shared = ("login_not_woo_store", "hub_menu_admin_and_store", "google_for_woo")
        hierarchies = {
            f"{name}.yaml": {
                f"{name}/screen-hierarchy/step-002-wait.json": CLEAN_HIERARCHY,
                f"{name}/screen-hierarchy/step-010-assert.json": EMAIL_CODE_HIERARCHY,
            }
            for name in shared
        }

        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--include-tags",
            "hub_menu,smoke_core",
            "--exclude-tags",
            "quarantine,destructive",
            "--no-record",
            env_overrides={**LAB_STORE_ENV, **SHARED_STORE_ENV},
            hierarchies=hierarchies,
        )

        shared_runs = [run for name in shared for run in maestro_runs(maestro_args, f"{name}.yaml")]
        self.assertEqual(len(shared_runs), 1, result.stdout + result.stderr)
        self.assertEqual(len(maestro_runs(maestro_args, "login_successful.yaml")), 1, result.stdout)
        self.assertIn("skipping retry", result.stdout)
        self.assertIn("(skipped: WordPress.com requested an email verification code", result.stdout)
        for name, text in report_texts(output).items():
            with self.subTest(report=name):
                self.assertIn("requested an email verification code for the shared store account", text)

    def test_wpcom_verification_in_preflow_login_marks_store_blocked_and_skips_flow(self) -> None:
        hierarchies = {
            "ensure_logged_in.yaml": {"ensure_logged_in/screen-hierarchy/step-005-assert.json": TWO_FACTOR_HIERARCHY}
        }

        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--include-tags",
            "app_locale_de,dashboard",
            "--repeat",
            "2",
            "--no-record",
            env_overrides=LAB_STORE_ENV,
            hierarchies=hierarchies,
        )

        self.assertEqual(maestro_runs(maestro_args, "other_localization.yaml"), [], maestro_args)
        self.assertEqual(len(maestro_runs(maestro_args, "ensure_logged_in.yaml")), 1, maestro_args)
        self.assertEqual(len(maestro_runs(maestro_args, "dashboard_stats.yaml")), 1, maestro_args)
        self.assertIn("(skipped: WordPress.com requested a 2FA verification code for the lab store account", result.stdout)
        report = report_texts(output)["report.xml"]
        self.assertIn("requested a 2FA verification code for the lab store account", report)
        self.assertIn("logs/other_localization_login_before_flow.log", report_texts(output)["report.html"])

    def test_highest_step_hierarchy_clean_does_not_false_positive_on_earlier_step(self) -> None:
        hierarchies = {
            "dashboard_stats.yaml": {
                "dashboard_stats/screen-hierarchy/step-2-wait.json": TWO_FACTOR_HIERARCHY,
                "dashboard_stats/screen-hierarchy/step-10-assert.json": CLEAN_HIERARCHY,
            }
        }

        result, maestro_args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--include-tags",
            "dashboard",
            "--no-record",
            env_overrides=LAB_STORE_ENV,
            hierarchies=hierarchies,
        )

        self.assertEqual(len(maestro_runs(maestro_args, "dashboard_stats.yaml")), 2, maestro_args)
        self.assertIn("first attempt failed; retrying once", result.stdout)
        self.assertNotIn("verification challenge detected", result.stdout)
        for name, text in report_texts(output).items():
            with self.subTest(report=name):
                self.assertNotIn("verification code", text)

    def test_run_requires_apk_unless_planning(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--device", "emulator-5554", ".maestro/flows/login_successful.yaml", include_default_apk=False
        )

        self.assertEqual(result.returncode, 2, result.stderr)
        self.assertIn("--apk is required", result.stderr)
        self.assertFalse(adb_marker.exists())

        plan, output_root = self.run_runner("--plan", "--profile", "core")
        self.assertEqual(plan.returncode, 0, plan.stderr)
        self.assertFalse(output_root.exists())

        help_result, _ = self.run_runner("--help")
        self.assertEqual(help_result.returncode, 0, help_result.stderr)

        missing, missing_output = self.run_runner(".maestro/flows/login_successful.yaml")
        self.assertEqual(missing.returncode, 2, missing.stderr)
        self.assertFalse(missing_output.exists())

    def test_core_plan_is_side_effect_free(self) -> None:
        result, output_root = self.run_runner("--plan", "--profile", "core")

        self.assert_golden(result, "core-plan.txt")
        self.assertFalse(output_root.exists())

    def test_full_plan_skips_quarantine_and_runs_pos_flows_last(self) -> None:
        result, _ = self.run_runner("--plan", "--profile", "full")

        self.assert_golden(result, "full-plan.txt")

    def test_pos_plan_skips_quarantine(self) -> None:
        result, _ = self.run_runner("--plan", "--profile", "pos")

        self.assert_golden(result, "pos-plan.txt")

    def test_extended_plan_requires_explicit_quarantine_opt_in(self) -> None:
        result, _ = self.run_runner(
            "--plan",
            "--include-tags",
            "smoke_extended",
            "--include-quarantine",
            "--store",
            "lab",
        )

        self.assert_golden(result, "smoke-extended-plan.txt")

    def test_doctor_treats_zero_selected_flows_as_fatal(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            temporary_path = Path(temporary_directory)
            fake_bin = temporary_path / "bin"
            fake_bin.mkdir()
            for name, body in {
                "maestro": "#!/bin/sh\nprintf '%s\\n' '2.9.0'\n",
                "java": "#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n",
                "adb": "#!/bin/sh\nprintf 'List of devices attached\\n'\n",
            }.items():
                executable = fake_bin / name
                executable.write_text(body)
                executable.chmod(0o755)

            env = {
                **os.environ,
                "PATH": f"{fake_bin}:/usr/bin:/bin",
            }
            result = subprocess.run(
                [
                    str(DOCTOR),
                    "--profile",
                    "core",
                    "--include-tags",
                    "does_not_exist",
                    "--env-file",
                    str(temporary_path / "missing.env"),
                ],
                cwd=REPO_ROOT,
                env=env,
                capture_output=True,
                text=True,
                check=False,
            )

        self.assertEqual(result.returncode, 1)
        self.assertIn("[FAIL] 0 flow(s) selected for profile core", result.stdout)

    def test_doctor_reports_destructive_selections_the_runner_refuses(self) -> None:
        cases = [
            (
                ["--include-tags", "destructive"],
                "[FAIL] destructive flows are selected, so the run needs --seed",
            ),
            (
                ["--profile", "full", "--store", "shared"],
                "[FAIL] destructive flows are refused on the shared store",
            ),
        ]
        with tempfile.TemporaryDirectory() as temporary_directory:
            temporary_path = Path(temporary_directory)
            fake_bin = temporary_path / "bin"
            fake_bin.mkdir()
            for name, body in {
                "maestro": "#!/bin/sh\nprintf '%s\\n' '2.9.0'\n",
                "java": "#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n",
                "adb": "#!/bin/sh\nprintf 'List of devices attached\\n'\n",
            }.items():
                executable = fake_bin / name
                executable.write_text(body)
                executable.chmod(0o755)
            env = {**os.environ, "PATH": f"{fake_bin}:/usr/bin:/bin"}
            for args, expected in cases:
                with self.subTest(args=args):
                    result = subprocess.run(
                        [str(DOCTOR), *args, "--env-file", str(temporary_path / "missing.env")],
                        cwd=REPO_ROOT,
                        env=env,
                        capture_output=True,
                        text=True,
                        check=False,
                    )

                    self.assertEqual(result.returncode, 1)
                    self.assertIn(expected, result.stdout)

    def test_doctor_reports_a_toolchain_mismatch(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            temporary_path = Path(temporary_directory)
            fake_bin = temporary_path / "bin"
            fake_bin.mkdir()
            for name, body in {
                "maestro": "#!/bin/sh\nprintf '%s\\n' '2.7.0'\n",
                "java": "#!/bin/sh\nprintf '%s\\n' 'openjdk version \"21.0.8\"' >&2\n",
                "adb": "#!/bin/sh\nprintf 'List of devices attached\\n'\n",
            }.items():
                executable = fake_bin / name
                executable.write_text(body)
                executable.chmod(0o755)

            env = {**os.environ, "PATH": f"{fake_bin}:/usr/bin:/bin"}
            result = subprocess.run(
                [
                    str(DOCTOR),
                    "--profile",
                    "core",
                    "--env-file",
                    str(temporary_path / "missing.env"),
                ],
                cwd=REPO_ROOT,
                env=env,
                capture_output=True,
                text=True,
                check=False,
            )

        self.assertEqual(result.returncode, 1)
        self.assertIn("[FAIL] Maestro version mismatch: expected 2.9.0, actual 2.7.0", result.stdout)

    def test_plan_treats_zero_selected_flows_as_fatal(self) -> None:
        result, output_root = self.run_runner(
            "--plan",
            "--include-tags",
            "no_flow_has_this_tag",
            "--store",
            "lab",
        )

        self.assertEqual(result.returncode, 1)
        self.assertEqual(result.stdout, "")
        self.assertEqual(result.stderr, "No flows matched the current filters.\n")
        self.assertFalse(output_root.exists())

    def test_shared_destructive_run_is_refused_before_adb(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--store",
            "shared",
            "--seed",
            ".maestro/flows/orders_create.yaml",
            env_overrides={
                "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://inpersonpayments.wpcomstaging.com/",
                "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "shared-password",
            },
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("Refusing to run destructive flows against the shared store.", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_destructive_pos_flow_on_the_shared_store_is_refused_before_adb(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--store",
            "shared",
            "--seed",
            "--pos-device",
            "emulator-5556",
            "--include-tags",
            "android_system,pos_tablet",
            env_overrides={
                "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://inpersonpayments.wpcomstaging.com/",
                "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "shared-password",
            },
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("Refusing to run destructive flows against the shared store.", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_destructive_run_without_seed_is_refused_before_adb(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(".maestro/flows/orders_create.yaml")

        self.assertEqual(result.returncode, 1)
        self.assertIn("Destructive flows need --seed", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_runtime_rejects_a_mismatched_maestro_before_adb(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--store",
            "lab",
            ".maestro/flows/login_successful.yaml",
            maestro_version="2.7.0",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("Maestro version mismatch: expected 2.9.0, actual 2.7.0", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_destructive_flows_are_not_repeated_on_one_seed(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--seed",
            "--repeat",
            "3",
            ".maestro/flows/orders_refund.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("run them once per run instead of with --repeat", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_a_single_physical_device_is_not_picked_without_device(self) -> None:
        result, _ = self.run_with_fake_device_tools(
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            attached_devices=("R5CT1234ABC",),
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("R5CT1234ABC is not an emulator. Pass --device R5CT1234ABC", result.stderr)

    def test_seed_request_does_not_create_unused_fixtures_without_destructive_flows(self) -> None:
        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--store",
            "shared",
            "--seed",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://inpersonpayments.wpcomstaging.com/",
                "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "shared-password",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("No destructive flows selected; skipping fixture seeding", result.stdout)
        self.assertIn("login_successful", args)
        self.assertNotIn("SEED:", args)

    def test_generic_credentials_cannot_satisfy_a_scoped_lab_selection(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools(
            "--store",
            "lab",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_WPCOM_PASSWORD": "lab-password",
            },
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("Missing required env var: MAESTRO_WOO_LAB_JETPACK_STORE_URL", result.stderr)
        self.assertFalse(adb_marker.exists())

    def test_maestro_cli_receives_only_selected_flow_values_and_no_rest_or_other_store_secrets(self) -> None:
        result, args, _ = self.run_login_successful_with_recorded_maestro_args()

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("-e APP_ID=", args)
        self.assertIn("MAESTRO_WOO_WPCOM_PASSWORD=selected-password", args)
        self.assertNotIn("\nWOO_WPCOM_PASSWORD=selected-password\n", args)
        for line in args.splitlines():
            if line.startswith("ARGS:"):
                self.assertNotIn("selected-password", line)
        self.assertNotIn("selected-rest-secret", args)
        self.assertNotIn("other-store-secret", args)

    def test_autofill_is_turned_off_for_the_run_and_restored(self) -> None:
        result, args, _ = self.run_login_successful_with_recorded_maestro_args()

        self.assertEqual(result.returncode, 0, result.stderr)
        events = [
            line for line in args.splitlines() if line.startswith("ARGS:") or "autofill_service" in line
        ]
        self.assertEqual(
            [
                "ADB:-s emulator-5554 shell settings get secure autofill_service",
                "ADB:-s emulator-5554 shell settings put secure autofill_service null",
            ],
            events[:2],
        )
        self.assertTrue(events[2].startswith("ARGS:"))
        self.assertEqual(
            f"ADB:-s emulator-5554 shell settings put secure autofill_service {GOOGLE_AUTOFILL_SERVICE}",
            events[-1],
        )

    def test_each_flow_runs_against_its_own_store(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase name="google_for_woo"><failure message="failed" /></testcase>'
            '<testcase name="hub_menu_settings"><failure message="failed" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )

        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--rerun-failed",
            str(report),
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
                "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://shared.example.com/",
                "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "shared-password",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        events = []
        for line in args.splitlines():
            if line.startswith("ADB:") and "pm clear" in line:
                events.append("clear app data")
            elif line.startswith("ARGS:"):
                events.append(Path(line.split()[-1]).stem)
            elif line.startswith("MAESTRO_WOO_WPCOM_EMAIL="):
                events.append(line.split("=", 1)[1])
        self.assertEqual(
            [
                "clear app data",
                "hub_menu_settings",
                "lab@example.com",
                "clear app data",
                "google_for_woo",
                "shared@example.com",
            ],
            events,
        )

    def test_a_selection_with_phone_and_pos_flows_needs_a_pos_device(self) -> None:
        result, adb_marker = self.run_with_fake_device_tools("--profile", "full")

        self.assertEqual(result.returncode, 2)
        self.assertIn("The selection has POS flows, which need a tablet. Pass --pos-device", result.stderr)
        self.assertFalse(adb_marker.exists())

    def run_phone_and_pos_flows(self, *extra_args: str, **harness: object):
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase name="pos_search_and_coupons"><failure message="failed" /></testcase>'
            '<testcase name="hub_menu_settings"><failure message="failed" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )
        return self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--pos-device",
            "emulator-5556",
            "--rerun-failed",
            str(report),
            *extra_args,
            env_overrides=LAB_STORE_ENV,
            attached_devices=("emulator-5554", "emulator-5556"),
            **harness,
        )

    def test_pos_flows_run_on_the_pos_device_at_the_same_time_as_the_phone_flows(self) -> None:
        result, args, output = self.run_phone_and_pos_flows(maestro_seconds=2)

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        events = [line for line in args.splitlines() if line.startswith(("ARGS:", "DONE:"))]
        self.assertEqual(4, len(events), args)
        # Both flows start before either one finishes.
        self.assertTrue(events[0].startswith("ARGS:") and events[1].startswith("ARGS:"), events)
        phone_run = next(line for line in events if line.startswith("ARGS:") and "hub_menu_settings.yaml" in line)
        pos_run = next(line for line in events if line.startswith("ARGS:") and "pos_search_and_coupons.yaml" in line)
        self.assertIn("--device emulator-5554", phone_run)
        self.assertIn("--device emulator-5556", pos_run)
        for serial in ("emulator-5554", "emulator-5556"):
            self.assertIn(f"ADB:-s {serial} shell settings put secure autofill_service null", args)
            self.assertIn(f"ADB:-s {serial} shell settings put secure autofill_service {GOOGLE_AUTOFILL_SERVICE}", args)

        self.assertIn("--- Running 2 flows in parallel: one on the phone, one on the POS tablet", result.stdout)
        self.assertIn("phone │ 1 flow(s) x 1 on emulator-5554", result.stdout)
        self.assertIn("pos   │ 1 flow(s) x 1 on emulator-5556", result.stdout)
        self.assertIn("phone │ [1/1] hub_menu_settings (repeat 1/1)", result.stdout)
        self.assertIn("pos   │ [1/1] pos_search_and_coupons (repeat 1/1)", result.stdout)
        self.assertIn("phone │ --- The phone lane finished: 1 passed (0 flaky), 0 failed", result.stdout)
        self.assertIn("Result: 2 passed (0 flaky), 0 failed out of 2 flow executions", result.stdout)
        # The report keeps run order, whichever lane finished first.
        report = report_texts(output)["report.xml"]
        self.assertLess(report.index('name="hub_menu_settings"'), report.index('name="pos_search_and_coupons"'))

    def test_no_parallel_runs_the_pos_flows_after_the_phone_flows(self) -> None:
        result, args, _ = self.run_phone_and_pos_flows("--no-parallel", maestro_seconds=1)

        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        events = [line for line in args.splitlines() if line.startswith(("ARGS:", "DONE:"))]
        self.assertEqual(4, len(events), args)
        self.assertTrue(events[0].startswith("ARGS:") and events[0].endswith("hub_menu_settings.yaml"), events)
        self.assertTrue(events[1].startswith("DONE:") and events[1].endswith("hub_menu_settings.yaml"), events)
        self.assertIn("--device emulator-5556", events[2])
        self.assertTrue(events[2].endswith("pos_search_and_coupons.yaml"), events)
        self.assertNotIn("in parallel", result.stdout)
        self.assertNotIn("│", result.stdout)
        self.assertIn("[phone 1/1] hub_menu_settings (repeat 1/1)", result.stdout)
        self.assertIn("--- Running the POS flows on emulator-5556", result.stdout)
        self.assertIn("[pos 1/1] pos_search_and_coupons (repeat 1/1)", result.stdout)

    def test_a_verification_challenge_in_the_phone_lane_skips_the_pos_lane_logins(self) -> None:
        hierarchies = {
            "hub_menu_settings.yaml": {
                "hub_menu_settings/screen-hierarchy/step-002-wait.json": CLEAN_HIERARCHY,
                "hub_menu_settings/screen-hierarchy/step-010-assert.json": EMAIL_CODE_HIERARCHY,
            }
        }

        result, args, _ = self.run_phone_and_pos_flows("--no-parallel", "--no-record", hierarchies=hierarchies)

        self.assertEqual(maestro_runs(args, "pos_search_and_coupons.yaml"), [], result.stdout)
        self.assertIn(
            "(skipped: WordPress.com requested an email verification code for the lab store account",
            result.stdout,
        )

    def test_ctrl_c_mid_flow_stops_the_run_and_keeps_that_flow_for_the_resume(self) -> None:
        flows = self.flow_list("dashboard_stats", "orders_list_and_search")

        result, args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            "--rerun-failed",
            flows,
            env_overrides=LAB_STORE_ENV,
            maestro_seconds=6,
            interrupt_on=("[1/2] dashboard_stats",),
        )

        self.assertEqual(result.returncode, 130, result.stdout + result.stderr)
        self.assertIn("Stopped at: [1/2] dashboard_stats", result.stdout)
        self.assertIn("Cause:      the run was stopped (SIGINT)", result.stdout)
        self.assertNotIn("DONE:", args)
        run_dir = next(output.iterdir())
        remaining_text = (run_dir / "remaining.xml").read_text(encoding="utf-8")
        self.assertIn('name="dashboard_stats"', remaining_text)
        self.assertIn('name="orders_list_and_search"', remaining_text)
        # Nothing failed before the stop, so only the resume command is offered.
        report_html = (run_dir / "report.html").read_text(encoding="utf-8")
        self.assertNotIn("Rerun failed or flaky flows", report_html)
        self.assertNotIn("Rerun failed flows", report_html)

    def test_ctrl_c_during_parallel_lanes_stops_both_lanes_and_their_flows(self) -> None:
        result, _, output = self.run_phone_and_pos_flows(
            "--no-record",
            maestro_seconds=6,
            interrupt_on=("phone │ [1/1] hub_menu_settings", "pos   │ [1/1] pos_search_and_coupons"),
        )

        self.assertEqual(result.returncode, 130, result.stdout + result.stderr)
        self.assertIn("Cause:      the run was stopped (SIGINT)", result.stdout)
        remaining_text = (next(output.iterdir()) / "remaining.xml").read_text(encoding="utf-8")
        self.assertIn('name="hub_menu_settings"', remaining_text)
        self.assertIn('name="pos_search_and_coupons"', remaining_text)
        # Background lanes ignore SIGINT; the run must stop their Maestro runs itself, or
        # they would finish after it exits.
        time.sleep(7)
        self.assertNotIn("DONE:", (output.parent / "maestro-args").read_text(encoding="utf-8"))

    def test_a_device_lost_in_one_lane_leaves_the_other_lane_to_finish(self) -> None:
        result, args, output = self.run_phone_and_pos_flows(
            "--no-record",
            maestro_seconds=1,
            lost_device_flow="pos_search_and_coupons",
            lost_device_serial="emulator-5556",
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertIn("DONE:", args)
        self.assertIn("phone │ --- The phone lane finished: 1 passed (0 flaky), 0 failed", result.stdout)
        self.assertIn("Cause:      lost the connection to emulator-5556 during the flow (in the pos lane)", result.stdout)
        remaining_text = (next(output.iterdir()) / "remaining.xml").read_text(encoding="utf-8")
        self.assertIn('name="pos_search_and_coupons"', remaining_text)
        self.assertNotIn("hub_menu_settings", remaining_text)

    def test_when_both_lanes_stop_both_causes_are_named(self) -> None:
        flows = self.flow_list("install_upgrade", "pos_search_and_coupons")

        result, _, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--pos-device",
            "emulator-5556",
            "--no-record",
            "--rerun-failed",
            flows,
            env_overrides=LAB_STORE_ENV,
            attached_devices=("emulator-5554", "emulator-5556"),
            release_app_failure="upgrade",
            lost_device_flow="pos_search_and_coupons",
            lost_device_serial="emulator-5556",
            maestro_seconds=1,
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertRegex(
            result.stdout,
            r"Cause: +the upgrade could not be set up.*\(in the phone lane\); "
            r"lost the connection to emulator-5556 during the flow \(in the pos lane\)",
        )

    def test_a_lane_that_stops_leaves_the_other_lane_to_finish_and_names_only_its_own_remaining_flows(self) -> None:
        flows = self.flow_list("install_upgrade", "hub_menu_settings", "pos_search_and_coupons")

        result, args, output = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--pos-device",
            "emulator-5556",
            "--no-record",
            "--rerun-failed",
            flows,
            env_overrides=LAB_STORE_ENV,
            attached_devices=("emulator-5554", "emulator-5556"),
            release_app_failure="upgrade",
            maestro_seconds=1,
        )

        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(maestro_runs(args, "hub_menu_settings.yaml"), [], args)
        self.assertEqual(len(maestro_runs(args, "pos_search_and_coupons.yaml")), 1, args)
        self.assertIn("--- Run interrupted", result.stdout)
        self.assertIn("Stopped at: [phone 1/2] install_upgrade", result.stdout)
        self.assertIn(
            "Cause:      the upgrade could not be set up, and putting the --apk build back on emulator-5554 failed: "
            + INSUFFICIENT_STORAGE_ERROR
            + " (in the phone lane)",
            result.stdout,
        )
        self.assertIn("Finished:   1 of 3 flow executions (1 passed, 0 failed)", result.stdout)
        self.assertIn("--pos-device emulator-5556", result.stdout)

        run_dir = next(output.iterdir())
        remaining_text = (run_dir / "remaining.xml").read_text(encoding="utf-8")
        self.assertIn('name="install_upgrade"', remaining_text)
        self.assertIn('name="hub_menu_settings"', remaining_text)
        self.assertNotIn("pos_search_and_coupons", remaining_text)
        report = report_texts(output)["report.xml"]
        self.assertIn('name="pos_search_and_coupons"', report)
        self.assertIn('<error message="INTERRUPTED">', report)

    def test_a_rerun_of_only_pos_flows_runs_them_on_the_pos_device(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase name="pos_search_and_coupons"><failure message="failed" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )

        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--pos-device",
            "emulator-5556",
            "--rerun-failed",
            str(report),
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            attached_devices=("emulator-5554", "emulator-5556"),
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        runs = [line for line in args.splitlines() if line.startswith("ARGS:")]
        self.assertEqual(1, len(runs))
        self.assertIn("--device emulator-5556", runs[0])
        self.assertTrue(runs[0].endswith("pos_search_and_coupons.yaml"))
        self.assertNotIn("ADB:-s emulator-5554 shell settings put", args)

    def test_app_data_is_kept_when_the_app_is_already_on_the_flow_store(self) -> None:
        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            device_store_host="lab.example.com",
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertNotIn("pm clear", args)

    def test_the_flow_after_a_login_flow_signs_in_again(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase name="login_successful"><failure message="failed" /></testcase>'
            '<testcase name="hub_menu_settings"><failure message="failed" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )

        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--rerun-failed",
            str(report),
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            device_store_host="lab.example.com",
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        events = [
            "clear app data" if "pm clear" in line else Path(line.split()[-1]).stem
            for line in args.splitlines()
            if line.startswith("ARGS:") or (line.startswith("ADB:") and "pm clear" in line)
        ]
        self.assertEqual(["login_successful", "clear app data", "hub_menu_settings"], events)

    def test_the_flow_after_a_failed_flow_signs_in_again(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase name="hub_menu_settings"><failure message="failed" /></testcase>'
            '<testcase name="hub_menu_payments"><failure message="failed" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )

        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--rerun-failed",
            str(report),
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            device_store_host="lab.example.com",
            failing_flows=("hub_menu_settings",),
        )

        self.assertEqual(result.returncode, 1, result.stderr)
        events = [
            "clear app data" if "pm clear" in line else Path(line.split()[-1]).stem
            for line in args.splitlines()
            if line.startswith("ARGS:") or (line.startswith("ADB:") and "pm clear" in line)
        ]
        self.assertEqual(["hub_menu_settings", "hub_menu_settings", "clear app data", "hub_menu_payments"], events)

    def test_report_commands_repeat_the_selection_that_ran(self) -> None:
        lab = {
            "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
            "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
            "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
        }
        cases = [
            (
                ("--include-tags", "smoke_core", "--include-quarantine", ".maestro/flows/login_successful.yaml"),
                ".maestro/scripts/run-smoke-tests.sh .maestro/flows/login_successful.yaml "
                "--include-tags smoke_core --include-quarantine --device emulator-5554",
            ),
            (
                ("--profile", "core", "--exclude-tags", "dashboard", ".maestro/flows/login_successful.yaml"),
                ".maestro/scripts/run-smoke-tests.sh .maestro/flows/login_successful.yaml "
                "--include-tags smoke_core --exclude-tags quarantine,android_system,dashboard --device emulator-5554",
            ),
        ]
        for args, expected in cases:
            with self.subTest(args=args):
                result, _, output = self.run_with_recorded_maestro_args(
                    "--device", "emulator-5554", *args, env_overrides=lab
                )

                self.assertEqual(result.returncode, 0, result.stderr)
                report = next(output.glob("*/report.html")).read_text(encoding="utf-8")
                self.assertIn(expected, report)
                self.assertNotIn("--exclude-tags &#39;", report)

    def test_rerun_skips_the_cleanup_testcase_and_fails_on_a_missing_report(self) -> None:
        temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(temporary_directory.cleanup)
        report = Path(temporary_directory.name) / "report.xml"
        report.write_text(
            '<testsuites><testsuite name="previous run">'
            '<testcase classname="maestro.1" name="hub_menu_settings"><failure message="failed" /></testcase>'
            '<testcase classname="maestro.teardown" name="fixture_cleanup"><failure message="SETUP_ERROR" /></testcase>'
            "</testsuite></testsuites>",
            encoding="utf-8",
        )
        lab = {
            "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
            "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
            "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
        }

        result, args, _ = self.run_with_recorded_maestro_args(
            "--device", "emulator-5554", "--rerun-failed", str(report), env_overrides=lab
        )
        missing, _, _ = self.run_with_recorded_maestro_args(
            "--device", "emulator-5554", "--rerun-failed", str(report.with_name("missing.xml")), env_overrides=lab
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(["hub_menu_settings"], [Path(line.split()[-1]).stem for line in args.splitlines() if line.startswith("ARGS:")])
        self.assertNotEqual(missing.returncode, 0)
        self.assertIn("JUnit report not found", missing.stderr)

    def test_non_english_device_locale_fails_before_maestro_runs(self) -> None:
        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
            },
            device_locale="es-ES",
        )

        self.assertEqual(result.returncode, 1)
        self.assertIn("primary locale is es-ES; Maestro flows require English", result.stderr)
        self.assertEqual(args, "")

    def test_pass_through_a_recovery_step_counts_as_passed_and_flaky(self) -> None:
        result, _, output_root = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/dashboard_stats.yaml",
            env_overrides=LAB_STORE_ENV,
            maestro_output_line="✅ Run recovery_dismiss_dialog.yaml",
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("1 passed (1 flaky), 0 failed", result.stdout)
        report = next(output_root.glob("*/report.xml")).read_text(encoding="utf-8")
        self.assertIn('<property name="maestro.status" value="FLAKY_RECOVERY"/>', report)

    def test_pass_on_retry_is_reported_as_flaky_without_failing_the_run(self) -> None:
        env = {
            "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
            "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
            "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "lab-password",
        }
        result, _, output_root = self.run_with_recorded_maestro_args(
            "--store",
            "lab",
            "--device",
            "emulator-5554",
            "--no-record",
            ".maestro/flows/login_successful.yaml",
            env_overrides=env,
            fail_first_attempt=True,
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("FLAKY", result.stdout)
        self.assertIn("1 passed (1 flaky), 0 failed", result.stdout)
        reports = list(output_root.glob("*/report.xml"))
        self.assertEqual(len(reports), 1)
        report = reports[0].read_text(encoding="utf-8")
        self.assertIn('tests="1" failures="0"', report)
        self.assertIn('<property name="maestro.status" value="FLAKY"/>', report)
        self.assertNotIn("<failure", report)

        rerun, rerun_args, _ = self.run_with_recorded_maestro_args(
            "--store",
            "lab",
            "--device",
            "emulator-5554",
            "--no-record",
            "--rerun-failed",
            str(reports[0]),
            env_overrides=env,
        )
        self.assertEqual(rerun.returncode, 0, rerun.stderr)
        self.assertIn("login_successful.yaml", rerun_args)

    def test_not_woo_store_forwards_site_admin_and_shared_wpcom_credentials(self) -> None:
        result, args, _ = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/login_not_woo_store.yaml",
            env_overrides={
                "MAESTRO_WOO_NOT_A_WOO_STORE_URL": "https://not-woo.wordpress.com/",
                "MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_USERNAME": "site-admin",
                "MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_PASSWORD": "site-password",
                "MAESTRO_WOO_SHARED_JETPACK_STORE_URL": "https://inpersonpayments.wpcomstaging.com/",
                "MAESTRO_WOO_SHARED_WPCOM_EMAIL": "shared@example.com",
                "MAESTRO_WOO_SHARED_WPCOM_PASSWORD": "shared-password",
                "MAESTRO_WOO_SHARED_WPCOM_USERNAME": "shared-user",
            },
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_USERNAME=site-admin", args)
        self.assertIn("MAESTRO_WOO_NOT_A_WOO_STORE_SITE_ADMIN_PASSWORD=site-password", args)
        self.assertIn("MAESTRO_WOO_WPCOM_EMAIL=shared@example.com", args)
        self.assertIn("MAESTRO_WOO_WPCOM_PASSWORD=shared-password", args)
        self.assertIn("MAESTRO_WOO_WPCOM_USERNAME=shared-user", args)

    def test_named_screenshots_are_collected_from_the_maestro_debug_output(self) -> None:
        result, args, output_root = self.run_with_recorded_maestro_args(
            "--device",
            "emulator-5554",
            ".maestro/flows/login_successful.yaml",
            env_overrides={
                "MAESTRO_WOO_LAB_JETPACK_STORE_URL": "https://lab.example.com/",
                "MAESTRO_WOO_LAB_WPCOM_EMAIL": "lab@example.com",
                "MAESTRO_WOO_LAB_WPCOM_PASSWORD": "selected-password",
            },
            screenshot_names=("login_done", "login_store_ready"),
        )

        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("--debug-output", args)
        self.assertIn("--flatten-debug-output", args)

        run_directory = next(path for path in output_root.iterdir() if path.is_dir())
        collected = sorted(run_directory.glob("screenshots/*/*.png"))
        self.assertEqual(
            ["login_done.png", "login_store_ready.png"],
            sorted(path.name for path in collected),
        )
        report = (run_directory / "report.html").read_text(encoding="utf-8")
        self.assertIn(f"screenshots/{collected[0].parent.name}/", report)

        # A clean pass keeps the screenshots as evidence but drops the recording,
        # and the report must not link the file it just removed.
        self.assertEqual([], list(run_directory.glob("recordings/*.mp4")))
        self.assertNotIn("recordings/", report)


if __name__ == "__main__":
    unittest.main()
