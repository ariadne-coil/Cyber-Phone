#!/usr/bin/env python3
"""Fails when a library inside the app has a known serious vulnerability.

GitHub's own alerts do not cover Gradle libraries, so this asks https://osv.dev instead.

Usage: ./gradlew -q :app:dependencies --configuration releaseRuntimeClasspath > deps.txt
       python3 scripts/check-vulnerable-libraries.py deps.txt
"""
import json
import re
import sys
import time
import urllib.request

API = "https://api.osv.dev/v1"
SERIOUS = {"HIGH", "CRITICAL"}
# Matches "+--- group:name:version", "group:name:asked -> used" and "group:name:{strictly x} -> used".
LIBRARY = re.compile(r"[+\\]--- ([\w.\-]+):([\w.\-]+):(?:\{[^}]*\} -> |[^ ]+ -> )?([^ \s]+)")


def fetch(url, body=None):
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return json.load(response)
        except OSError as error:
            if attempt == 3:
                sys.exit(f"::error::Could not check the libraries for vulnerabilities: {error}")
            time.sleep(5 * (attempt + 1))


def main(path):
    with open(path, encoding="utf-8", errors="replace") as report:
        libraries = sorted({match.groups() for match in map(LIBRARY.search, report) if match})
    if not libraries:
        sys.exit(f"::error::No libraries found in {path}")

    queries = [
        {"package": {"ecosystem": "Maven", "name": f"{group}:{name}"}, "version": version}
        for group, name, version in libraries
    ]
    results = []
    for start in range(0, len(queries), 500):
        results += fetch(f"{API}/querybatch", {"queries": queries[start:start + 500]})["results"]

    serious = 0
    for (group, name, version), result in zip(libraries, results):
        for found in result.get("vulns", []):
            details = fetch(f"{API}/vulns/{found['id']}")
            # An unrated vulnerability counts as serious until someone has looked at it.
            severity = details.get("database_specific", {}).get("severity", "UNRATED").upper()
            is_serious = severity in SERIOUS or severity == "UNRATED"
            serious += is_serious
            print(
                f"::{'error' if is_serious else 'warning'}::{group}:{name}:{version} "
                f"{severity} {found['id']} {details.get('summary', '')}"
            )
    print(f"Checked {len(libraries)} libraries, {serious} serious known vulnerabilities")
    sys.exit(1 if serious else 0)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
