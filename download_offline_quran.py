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
