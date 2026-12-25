"""Check tracked source files for common accidentally committed credentials."""
import base64
import json
import re
import subprocess
import sys
from pathlib import Path

patterns = [
    re.compile(rb"-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----"),
    re.compile(rb"sb_secret_[A-Za-z0-9_-]{20,}"),
    re.compile(rb"gh[pousr]_[A-Za-z0-9]{30,}"),
    re.compile(rb"AKIA[A-Z0-9]{16}"),
]
jwt = re.compile(rb"eyJ[A-Za-z0-9_-]+\.([A-Za-z0-9_-]+)\.[A-Za-z0-9_-]+")
paths = subprocess.check_output(["git", "ls-files", "-z"]).split(b"\0")
bad = []
for raw in filter(None, paths):
    path = Path(raw.decode("utf-8"))
    if path.suffix.lower() in {".jks", ".keystore", ".p12", ".p8"}:
        bad.append(str(path))
        continue
    if not path.is_file():
        continue
    data = path.read_bytes()
    # These two tests intentionally reject this exact, nonfunctional example.
    if path.as_posix() in {
        "android/app/src/test/java/com/vidangereminder/app/CloudSyncTest.kt",
        "ios/Tests/CloudTests.swift",
    }:
        data = data.replace(b"sb_" + b"secret_do-not-use-in-a-client", b"")
    found = any(pattern.search(data) for pattern in patterns)
    for match in jwt.finditer(data):
        try:
            payload = match.group(1)
            decoded = json.loads(base64.urlsafe_b64decode(payload + b"=" * (-len(payload) % 4)))
            found |= decoded.get("role") == "service_role"
        except (ValueError, UnicodeError, TypeError):
            pass
    if found:
        bad.append(str(path))
if bad:
    print("Potential private credentials in tracked files:", *bad, sep="\n")
    sys.exit(1)
print("Tracked source credential scan passed.")
