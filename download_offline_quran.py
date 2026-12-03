import os
import urllib.request

TARGET = os.path.join("app", "src", "main", "assets", "quran_uthmani_full.json")
URL = "https://api.alquran.cloud/v1/quran/quran-uthmani"

os.makedirs(os.path.dirname(TARGET), exist_ok=True)
if os.path.exists(TARGET) and os.path.getsize(TARGET) > 1_000_000:
    print(f"Offline Quran already exists: {TARGET} ({os.path.getsize(TARGET)/1024/1024:.2f} MB)")
else:
    print(f"Downloading full Uthmani Quran (604 pages, 6,236 ayahs) from {URL}...")
    req = urllib.request.Request(URL, headers={"User-Agent": "MidrarAppBuilder/4.2"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = resp.read()
    with open(TARGET, "wb") as f:
        f.write(data)
    print(f"Saved offline Quran asset: {TARGET} ({len(data)/1024/1024:.2f} MB)")

# Also download authentic KFGQPC Uthman Taha Naskh Bold Mushaf font
try:
    import os as _os, urllib.request as _ur
    _fdir = _os.path.join("app", "src", "main", "assets", "fonts")
    _os.makedirs(_fdir, exist_ok=True)
    _fout = _os.path.join(_fdir, "UthmanTahaNaskhBold.ttf")
    if not _os.path.isfile(_fout):
        _ur.urlretrieve("https://cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/fonts/uthman-tn1-b-ver10.ttf", _fout)
        print("Downloaded KFGQPC Uthman Taha Naskh Bold font:", _fout)
except Exception as _e:
    print("Optional UthmanicHafs font download skipped (fallback bundled):", _e)
