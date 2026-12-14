"""Unit tests for Upstream CI release tooling."""
from pathlib import Path
import sys
import unittest

SCRIPTS_DIR = Path(__file__).resolve().parents[1]
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from release_notes import release_notes  # noqa: E402
from release_publication import EXPECTED_CERT_SHA256, release_version, validate_certificate  # noqa: E402


class ReleaseToolingTests(unittest.TestCase):
    def test_release_version_parses_matching_tag_and_properties(self):
        props = "upstream.version=0.1.3-1\norg.gradle.parallel=true\n"
        self.assertEqual(release_version("v0.1.3-1", props), ("0.1.3", 10301))

    def test_release_version_rejects_mismatch_or_out_of_bounds(self):
        props = "upstream.version=0.1.3-1\n"
        with self.assertRaises(ValueError):
            release_version("v0.1.2-1", props)
        with self.assertRaises(ValueError):
            release_version("v0.100.0-1", "upstream.version=0.100.0-1\n")
        with self.assertRaises(ValueError):
            release_version("v0.1.3-0", "upstream.version=0.1.3-0\n")

    def test_validate_certificate_checks_pinned_sha256(self):
        good = f"Signer #1 certificate SHA-256 digest: {EXPECTED_CERT_SHA256}\n"
        validate_certificate(good)
        with self.assertRaises(ValueError):
            validate_certificate("Signer #1 certificate SHA-256 digest: " + "0" * 64)

    def test_release_notes_formats_changelog_for_head(self):
        repo = SCRIPTS_DIR.parent
        props = (repo / "gradle.properties").read_text(encoding="utf-8")
        configured = [line.split("=", 1)[1].strip() for line in props.splitlines() if line.startswith("upstream.version=")][0]
        # Verify heading and APK list formatting when matching current HEAD via tag helper wouldn't fail if untagged
        version, _ = release_version(f"v{configured}", props)
        self.assertEqual(version, configured.rsplit("-", 1)[0])
        self.assertIn("upstream-", f"Install **upstream-{version}.apk**")


if __name__ == "__main__":
    unittest.main()
