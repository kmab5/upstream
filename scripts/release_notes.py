"""Generate release notes and changelog from commits since the preceding version tag."""
from pathlib import Path
import subprocess
import sys

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from release_publication import release_version  # noqa: E402


def _git(*args: str, cwd: Path | None = None, suppress_stderr: bool = False) -> str:
    return subprocess.check_output(
        ["git", *args],
        cwd=cwd,
        stderr=subprocess.DEVNULL if suppress_stderr else None,
        text=True,
        encoding="utf-8",
    ).strip()


def previous_release_tag(tag: str, version: str, cwd: Path | None = None) -> str | None:
    try:
        prev = _git(
            "describe",
            "--tags",
            "--abbrev=0",
            "--first-parent",
            "--match",
            "v[0-9]*.[0-9]*.[0-9]*-[0-9]*",
            "--exclude",
            f"v{version}-*",
            tag,
            cwd=cwd,
            suppress_stderr=True,
        )
        return prev if prev.startswith("v") else None
    except subprocess.CalledProcessError:
        return None


def release_notes(tag: str, root: Path | None = None) -> str:
    repo = root or SCRIPT_DIR.parent
    version, _ = release_version(tag, (repo / "gradle.properties").read_text(encoding="utf-8"))
    build = tag.rsplit("-", 1)[1]
    previous = previous_release_tag(tag, version, cwd=repo)
    span = f"{previous}..{tag}" if previous else tag
    changes = [line for line in _git("log", "--no-merges", "--format=%s (%h)", span, cwd=repo).splitlines() if line.strip()]
    lines = [
        f"## Upstream {version} · build {build}",
        "",
        f"Install **upstream-{version}.apk** (universal) for automatic compatibility, or choose the APK matching "
        "your device architecture (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). All five APKs share the Upstream release signing key.",
        "",
        "## Changelog",
        "",
        *(f"- {change}" for change in changes),
    ]
    if previous:
        lines.extend(["", f"[Full comparison](https://github.com/kmab5/upstream/compare/{previous}...{tag})"])
    return "\n".join(lines)


if __name__ == "__main__":
    print(release_notes(sys.argv[1]))
