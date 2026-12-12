"""Adds the channel's newest public Shorts to docs/shorts.json (keeps the older ones)."""
import json, urllib.request, xml.etree.ElementTree as ET

CHANNEL = "UCUillVprX2OKTaSN5Ogj9pw"
FEEDS = [
    "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL,
    "https://www.youtube.com/feeds/videos.xml?playlist_id=PLWJ_iTRsmuis",
]
NS = {"a": "http://www.w3.org/2005/Atom", "yt": "http://www.youtube.com/xml/schemas/2015"}
PATH = "docs/shorts.json"

data = json.load(open(PATH, encoding="utf-8"))
known = {s["id"]: s for s in data["shorts"]}
added = 0
for url in FEEDS:
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        root = ET.fromstring(urllib.request.urlopen(req, timeout=20).read())
    except Exception as e:
        print("skip", url, e)
        continue
    for en in root.findall("a:entry", NS):
        vid = en.findtext("yt:videoId", namespaces=NS)
        title = en.findtext("a:title", namespaces=NS) or ""
        at = en.findtext("a:published", namespaces=NS)
        if not vid or "#shorts" not in title.lower():
            continue
        if vid not in known:
            known[vid] = {"id": vid, "title": title, "at": at}
            added += 1

if added:
    data["shorts"] = sorted(known.values(), key=lambda s: s.get("at") or "", reverse=True)
    from datetime import datetime, timezone
    data["updated"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    json.dump(data, open(PATH, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
print("added", added)
