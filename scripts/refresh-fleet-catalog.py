#!/usr/bin/env python3
"""Refresh VictorLaunch's bundled fleet catalog snapshot from the public fleet feed.

Source of truth: the live feed published by Victorious93/fleet-manifest
(https://victorious93.github.io/fleet-manifest/fleet-manifest.json).

Privacy: an entry is kept only when its GitHub repo is confirmed PUBLIC without
any credentials (an unauthenticated API call; private repos answer 404 there).
Team Victorious (Victorious93/TeamVictorious, com.victorious.teamvictorious) and
the standalone apps (MatchVictorious, VictoryPed, Akbar Academy) are always left out.
If any repo's visibility can't be checked, nothing is written.

Usage:
  scripts/refresh-fleet-catalog.py            # rewrite the snapshot
  scripts/refresh-fleet-catalog.py --check    # exit 1 if the snapshot is out of date
Only public data is read, so no token is needed (GITHUB_TOKEN is ignored on purpose).
"""
import argparse
import json
import os
import sys
import urllib.error
import urllib.request

FEED_URL = "https://victorious93.github.io/fleet-manifest/fleet-manifest.json"
OWNER = "Victorious93"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "core", "src", "main", "resources",
                   "com", "victorious", "launch", "core", "fleet", "fleet-catalog.json")
ALWAYS_EXCLUDED_REPOS = {"teamvictorious"}
ALWAYS_EXCLUDED_PACKAGES = {
    "com.victorious.teamvictorious",
    # Standalone apps, not fleet apps (Victorious, Dec 2026).
    "com.victorious.match", "com.victorious.victoryped", "com.victorious.akbaracademy",
}
KEEP = ["id", "name", "repo", "applicationId", "versionName", "versionCode", "debugBuild",
        "releaseTag", "publishedAt", "certSha256", "assets"]


def get_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "victorlaunch-catalog-refresh",
                                               "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def repo_name(repo):
    repo = (repo or "").strip()
    if "/" in repo:
        owner, name = repo.split("/", 1)
        if owner.lower() != OWNER.lower():
            return None
        return name
    return repo or None


def is_public(name, cache={}):
    """True/False when GitHub answers; raises when the answer is unknown (rate limit, network)."""
    if name in cache:
        return cache[name]
    try:
        d = get_json(f"https://api.github.com/repos/{OWNER}/{name}")
        cache[name] = (d.get("private") is False) and d.get("visibility", "public") == "public"
    except urllib.error.HTTPError as e:
        if e.code == 404:
            cache[name] = False  # private, deleted or renamed: not confirmed public
        else:
            raise
    return cache[name]


def build(feed):
    if feed.get("schemaVersion") != 1:
        sys.exit("unsupported schemaVersion in feed")
    apps, dropped = [], []
    for a in feed.get("apps", []):
        pkg = a.get("applicationId", "")
        name = repo_name(a.get("repo"))
        if not pkg or name is None:
            dropped.append((a.get("name", pkg), "no repo under " + OWNER))
            continue
        if name.lower() in ALWAYS_EXCLUDED_REPOS or pkg in ALWAYS_EXCLUDED_PACKAGES:
            dropped.append((a.get("name", pkg), "excluded"))
            continue
        if not is_public(name):
            dropped.append((a.get("name", pkg), "repo not confirmed public"))
            continue
        if not a.get("assets"):
            dropped.append((a.get("name", pkg), "no download"))
            continue
        apps.append({k: a[k] for k in KEEP if k in a})
    apps.sort(key=lambda a: a["name"].lower())
    snap = {
        "schemaVersion": 1,
        "generatedAt": feed.get("generatedAt", ""),
        "source": FEED_URL,
        "apps": apps,
    }
    return snap, dropped


def render(snap):
    return json.dumps(snap, indent=2, ensure_ascii=False) + "\n"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--feed", help="read the feed from a local file instead of the live URL")
    args = ap.parse_args()
    feed = json.load(open(args.feed)) if args.feed else get_json(FEED_URL)
    snap, dropped = build(feed)
    for n, why in dropped:
        print(f"left out: {n} ({why})", file=sys.stderr)
    text = render(snap)
    out = os.path.normpath(OUT)
    old = open(out).read() if os.path.exists(out) else None
    if args.check:
        if old != text:
            print("snapshot is out of date; run scripts/refresh-fleet-catalog.py", file=sys.stderr)
            sys.exit(1)
        print("snapshot is current")
        return
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w") as f:
        f.write(text)
    print(f"wrote {out}: {len(snap['apps'])} public apps, feed generated {snap['generatedAt']}")


if __name__ == "__main__":
    main()
