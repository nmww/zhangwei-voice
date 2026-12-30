#!/usr/bin/env python3
"""Update the STATS block in README.md / README.zh.md.

Data sources:
- GitHub Releases asset download_count (public API)
- GitHub Traffic views / clones (needs a token with push access)
- QuickForm usage registry submissions (public endpoint)

Token: STATS_TOKEN secret if present, otherwise GITHUB_TOKEN.
"""
import json
import os
import re
import sys
import urllib.request
from datetime import datetime, timezone

REPO = "nmww/zhangwei-voice"
QF_API = "https://modeai-quickform.ms.show/api/QCtyZxqV4GD/all"
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
)
TOKEN = os.environ.get("STATS_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""


def gh(path):
    req = urllib.request.Request(
        "https://api.github.com/repos/" + REPO + path,
        headers={
            "Authorization": "Bearer " + TOKEN,
            "Accept": "application/vnd.github+json",
            "User-Agent": UA,
        },
    )
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode("utf-8"))


def qf_count():
    try:
        req = urllib.request.Request(QF_API, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=30) as r:
            data = json.loads(r.read().decode("utf-8"))
        return len(data.get("submissions", []))
    except Exception as e:  # noqa: BLE001
        print("quickform failed:", e, file=sys.stderr)
        return None


def main():
    downloads = 0
    releases_ok = False
    try:
        rels = gh("/releases?per_page=100")
        for rel in rels:
            for asset in rel.get("assets", []):
                downloads += asset.get("download_count", 0)
        releases_ok = True
    except Exception as e:  # noqa: BLE001
        print("releases failed:", e, file=sys.stderr)

    views = uniques_views = clones = uniques_clones = None
    try:
        v = gh("/traffic/views?per=day")
        views = v.get("count", 0)
        uniques_views = v.get("uniques", 0)
        c = gh("/traffic/clones?per=day")
        clones = c.get("count", 0)
        uniques_clones = c.get("uniques", 0)
    except Exception as e:  # noqa: BLE001
        print("traffic failed (needs a token with push access):", e, file=sys.stderr)

    qf = qf_count()
    today = datetime.now(timezone.utc).strftime("%Y-%m-%d")

    en = ["<!-- STATS:START -->", f"_Updated {today}_", ""]
    if releases_ok:
        en.append(f"- **APK downloads:** {downloads}")
    else:
        en.append("- **APK downloads:** unavailable")
    if views is not None:
        en.append(f"- **Repository views (last 14 days):** {views} ({uniques_views} unique)")
        en.append(f"- **Clones (last 14 days):** {clones} ({uniques_clones} unique)")
    if qf is not None:
        en.append(f"- **Usage registry submissions:** {qf}")
    en.append("<!-- STATS:END -->")

    zh = ["<!-- STATS:START -->", f"_更新于 {today}_", ""]
    if releases_ok:
        zh.append(f"- **APK 下载：** {downloads}")
    else:
        zh.append("- **APK 下载：** 暂无数据")
    if views is not None:
        zh.append(f"- **仓库浏览（近 14 天）：** {views}（{uniques_views} 位独立访客）")
        zh.append(f"- **克隆（近 14 天）：** {clones}（{uniques_clones} 位独立克隆者）")
    if qf is not None:
        zh.append(f"- **使用登记提交：** {qf}")
    zh.append("<!-- STATS:END -->")

    update("README.md", "\n".join(en))
    update("README.zh.md", "\n".join(zh))
    print(
        "stats updated: downloads=%s views=%s clones=%s qf=%s"
        % (downloads, views, clones, qf)
    )


def update(path, block):
    with open(path, "r", encoding="utf-8") as f:
        text = f.read()
    new = re.sub(
        r"<!-- STATS:START -->.*?<!-- STATS:END -->", block, text, flags=re.S
    )
    if new != text:
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(new)


if __name__ == "__main__":
    main()
