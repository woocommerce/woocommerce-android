from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


SCRIPT_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(SCRIPT_DIR))

import ensure_release_app as release_app  # noqa: E402


class EnsureReleaseAppTests(unittest.TestCase):
    def test_latest_stable_release_selects_the_verified_universal_apk(self) -> None:
        asset = release_app.parse_release_asset(
            {
                "tag_name": "25.4",
                "draft": False,
                "prerelease": False,
                "assets": [
                    {
                        "name": "WooCommerce-25.4.aab",
                        "browser_download_url": "https://github.com/example/app.aab",
                        "size": 12,
                        "digest": "sha256:" + "1" * 64,
                    },
                    {
                        "name": "WooCommerce-25.4-universal.apk",
                        "browser_download_url": "https://github.com/example/app.apk",
                        "size": 42,
                        "digest": "sha256:" + "a" * 64,
                    },
                ],
            }
        )

        self.assertEqual(asset.tag, "25.4")
        self.assertEqual(asset.name, "WooCommerce-25.4-universal.apk")
        self.assertEqual(asset.sha256, "a" * 64)

    def test_release_asset_without_a_sha256_digest_is_rejected(self) -> None:
        with self.assertRaisesRegex(release_app.ReleaseAppError, "SHA-256"):
            release_app.parse_release_asset(
                {
                    "tag_name": "25.4",
                    "draft": False,
                    "prerelease": False,
                    "assets": [
                        {
                            "name": "WooCommerce-25.4-universal.apk",
                            "browser_download_url": "https://github.com/example/app.apk",
                            "size": 42,
                            "digest": None,
                        }
                    ],
                }
            )

    def test_latest_phone_release_skips_prereleases_and_wear_releases(self) -> None:
        def release(tag: str, apk: str, prerelease: bool = False) -> dict:
            return {"tag_name": tag, "draft": False, "prerelease": prerelease, "assets": [{"name": apk}]}

        selected = release_app.latest_phone_release(
            [
                release("26.0-rc-1", "WooCommerce-26.0-rc-1-universal.apk", prerelease=True),
                release("25.9w", "WooCommerce-Wear-25.9-universal.apk"),
                release("25.9", "WooCommerce-25.9-universal.apk"),
                release("25.8", "WooCommerce-25.8-universal.apk"),
            ]
        )

        self.assertEqual(selected["tag_name"], "25.9")

    def test_no_stable_phone_release_is_rejected(self) -> None:
        with self.assertRaisesRegex(release_app.ReleaseAppError, "no stable"):
            release_app.latest_phone_release(
                [{"tag_name": "25.9w", "assets": [{"name": "WooCommerce-Wear-25.9-universal.apk"}]}]
            )

    def test_production_apk_badging_must_not_be_debuggable(self) -> None:
        metadata = release_app.parse_apk_badging(
            "package: name='com.woocommerce.android' versionCode='778' versionName='25.4'\n"
        )

        self.assertEqual(metadata.package_name, "com.woocommerce.android")
        self.assertEqual(metadata.version_name, "25.4")
        self.assertFalse(metadata.debuggable)

        debuggable = release_app.parse_apk_badging(
            "package: name='com.woocommerce.android' versionCode='778' versionName='25.4'\n"
            "application-debuggable\n"
        )
        self.assertTrue(debuggable.debuggable)

    def test_dev_apk_is_rejected(self) -> None:
        badging = release_app.subprocess.CompletedProcess(
            args=[],
            returncode=0,
            stdout=(
                "package: name='com.woocommerce.android.dev' "
                "versionCode='778' versionName='25.4-rc-1'\n"
            ),
            stderr="",
        )

        with tempfile.TemporaryDirectory() as temporary_directory:
            apk = Path(temporary_directory) / "WooCommerce-wasabi-release.apk"
            apk.touch()
            with patch.object(release_app, "find_aapt", return_value=Path("/fake/aapt")), patch.object(
                release_app, "run_command", return_value=badging
            ):
                with self.assertRaisesRegex(release_app.ReleaseAppError, "expected production package"):
                    release_app.validate_release_apk(apk)

    def test_installed_debuggable_production_package_is_identified(self) -> None:
        metadata = release_app.parse_installed_package_dump(
            "  versionName=25.4\n  flags=[ DEBUGGABLE HAS_CODE ]\n"
        )

        self.assertEqual(metadata.version_name, "25.4")
        self.assertTrue(metadata.debuggable)

    def test_latest_release_downloads_verifies_and_installs_latest_stable_apk(self) -> None:
        asset = release_app.ReleaseAsset(
            "25.4",
            "WooCommerce-25.4-universal.apk",
            "https://github.com/example/app.apk",
            42,
            "a" * 64,
        )
        metadata = release_app.ApkMetadata("com.woocommerce.android", "25.4", False)

        with tempfile.TemporaryDirectory() as temporary_directory:
            apk = Path(temporary_directory) / asset.name
            apk.touch()
            with patch.object(release_app, "installed_release", return_value=metadata), patch.object(
                release_app, "latest_release_asset", return_value=asset
            ), patch.object(release_app, "download_release_asset", return_value=apk), patch.object(
                release_app, "validate_release_apk", return_value=metadata
            ), patch.object(release_app, "install_release_apk") as install:
                result = release_app.install_latest_release(
                    "emulator-5554",
                    cache_dir=Path(temporary_directory),
                )

        self.assertTrue(result.installed_now)
        self.assertEqual(result.source, "GitHub release 25.4")
        install.assert_called_once_with("emulator-5554", apk)

    def install(self, install_result):
        uninstall_result = release_app.subprocess.CompletedProcess([], 0, "Success\n", "")
        with patch.object(release_app, "adb", side_effect=[uninstall_result, install_result]):
            release_app.install_release_apk("emulator-5554", Path("WooCommerce-26.2-rc-1-universal.apk"))

    def test_install_failure_shows_the_failure_line_not_the_progress_line(self) -> None:
        # adb prints its progress on stdout and the failure on stderr.
        result = release_app.subprocess.CompletedProcess(
            [],
            1,
            "Performing Streamed Install\n",
            "adb: failed to install WooCommerce-26.2-rc-1-universal.apk: "
            "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: Failed to override installation location]\n",
        )

        with self.assertRaisesRegex(release_app.ReleaseAppError, "INSTALL_FAILED_INSUFFICIENT_STORAGE"):
            self.install(result)

    def test_install_failure_without_a_failure_line_shows_the_last_error_line(self) -> None:
        result = release_app.subprocess.CompletedProcess([], 1, "Performing Streamed Install\n", "adb: device offline\n")

        with self.assertRaisesRegex(release_app.ReleaseAppError, "adb: device offline"):
            self.install(result)

    def upgrade(self, install_result, installed_version="25.8"):
        metadata = release_app.ApkMetadata("com.woocommerce.android", "25.8", False)
        installed = release_app.ApkMetadata("com.woocommerce.android", installed_version, False)
        with patch.object(release_app, "validate_release_apk", return_value=metadata), patch.object(
            release_app, "adb", return_value=install_result
        ) as adb, patch.object(release_app, "installed_release", return_value=installed):
            try:
                return release_app.upgrade_to_apk("emulator-5554", Path("WooCommerce-25.8-universal.apk"))
            finally:
                self.adb_calls = adb.call_args_list

    def test_upgrade_installs_over_the_release_without_uninstalling(self) -> None:
        result = self.upgrade(release_app.subprocess.CompletedProcess([], 0, "Success\n", ""))

        self.assertEqual(result.version_name, "25.8")
        self.assertEqual(len(self.adb_calls), 1)
        self.assertEqual(self.adb_calls[0].args[1], "install")

    def test_upgrade_with_a_differently_signed_apk_names_the_signing_key(self) -> None:
        output = "Performing Streamed Install\nadb: failed to install: Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]\n"

        with self.assertRaisesRegex(release_app.ReleaseAppError, "not signed with the same key"):
            self.upgrade(release_app.subprocess.CompletedProcess([], 1, output, ""))

    def test_upgrade_failure_shows_the_last_failure_line(self) -> None:
        output = "Performing Streamed Install\nadb: failed to install: Failure [INSTALL_FAILED_VERSION_DOWNGRADE]\n"

        with self.assertRaisesRegex(release_app.ReleaseAppError, "INSTALL_FAILED_VERSION_DOWNGRADE"):
            self.upgrade(release_app.subprocess.CompletedProcess([], 1, output, ""))

    def test_upgrade_failure_without_a_failure_line_shows_the_last_error_line(self) -> None:
        output = release_app.subprocess.CompletedProcess(
            [], 1, "Performing Streamed Install\n", "adb: device offline\n"
        )

        with self.assertRaisesRegex(release_app.ReleaseAppError, "adb: device offline"):
            self.upgrade(output)

    def test_upgrade_that_leaves_another_version_installed_fails(self) -> None:
        with self.assertRaisesRegex(release_app.ReleaseAppError, "does not match supplied APK 25.8"):
            self.upgrade(release_app.subprocess.CompletedProcess([], 0, "Success\n", ""), installed_version="25.7")


if __name__ == "__main__":
    unittest.main()
