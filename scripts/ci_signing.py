"""Configure trusted CI release signing from GitHub Actions secrets. Never prints secrets."""
import argparse
import base64
import os
from pathlib import Path
import tempfile

SECRET_NAMES = (
    "UPSTREAM_KEYSTORE_BASE64",
    "UPSTREAM_KEYSTORE_PASSWORD",
    "UPSTREAM_KEY_ALIAS",
    "UPSTREAM_KEY_PASSWORD",
)


def _escape_prop(value: str) -> str:
    return (
        value.replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("=", "\\=")
        .replace(":", "\\:")
        .replace(" ", "\\ ")
    )


def configure(require_release: bool) -> None:
    root = Path(__file__).resolve().parent.parent
    values = [os.environ.get(name, "") for name in SECRET_NAMES]
    if require_release and not all(values):
        raise SystemExit("Persistent release signing secrets are required. Refusing to generate a replacement key.")
    if any(values) and not all(values):
        raise SystemExit("Release signing secrets are incomplete.")
    if not all(values):
        return

    private = Path(tempfile.mkdtemp(prefix="upstream-signing-"))
    private.chmod(0o700)
    key = private / "release.jks"
    key.write_bytes(base64.b64decode(values[0], validate=True))
    key.chmod(0o600)

    props = {
        "storeFile": key.as_posix(),
        "storePassword": values[1],
        "keyAlias": values[2],
        "keyPassword": values[3],
    }
    props_file = root / "keystore.properties"
    props_file.write_text("".join(f"{k}={_escape_prop(v)}\n" for k, v in props.items()), encoding="utf-8")
    props_file.chmod(0o600)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--require-release", action="store_true")
    configure(parser.parse_args().require_release)
