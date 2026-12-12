import urllib.request, json, re
from datetime import datetime, timezone, timedelta

JST = timezone(timedelta(hours=9))
HEADERS = {"User-Agent": "Mozilla/5.0"}

def fetch_json(u):
    return json.loads(urllib.request.urlopen(urllib.request.Request(u, headers=HEADERS), timeout=10).read().decode("utf-8"))

# JR West lines
JRW_LINES = {
    "kyoto": "kyoto",
    "hokurikubiwako": "hokurikubiwako",
    "kobesanyo": "kobesanyo",
    "osakaloop": "osakaloop",
    "takarazuka": "takarazuka",
    "yamatoji": "yamatoji",
    "hanwa": "hanwakuko",
}

lines_out = {}
try:
    tinfo = fetch_json("https://www.train-guide.westjr.co.jp/api/v3/area_kinki_trafficinfo.json")
    for k, v in tinfo.get("lines", {}).items():
        lines_out[k] = {
            "status": v.get("status", ""),
            "cause": v.get("cause", ""),
            "section": f"{v.get('section',{}).get('from','')}〜{v.get('section',{}).get('to','')}",
            "maxDelay": 0,
            "delaysByDest": {}
        }
except Exception as e:
    print("trafficinfo err:", e)

for key, api_name in JRW_LINES.items():
    try:
        d = fetch_json(f"https://www.train-guide.westjr.co.jp/api/v3/{api_name}.json")
        trains = d.get("trains", [])
        delayed = [t for t in trains if (t.get("delayMinutes") or 0) > 0]
        if delayed:
            max_d = max(t["delayMinutes"] for t in delayed)
            by_dest = {}
            for t in delayed:
                dst = (t.get("dest") or {}).get("text", "")
                dm = t.get("delayMinutes", 0)
                if dst and dm > by_dest.get(dst, 0):
                    by_dest[dst] = dm
            entry = lines_out.setdefault(key, {"status": "遅延", "cause": "", "section": "", "maxDelay": 0, "delaysByDest": {}})
            entry["maxDelay"] = max(entry["maxDelay"], max_d)
            entry["avgDelay"] = round(sum(t["delayMinutes"] for t in delayed) / len(delayed))
            entry["delayedCount"] = len(delayed)
            entry["delaysByDest"].update(by_dest)
    except Exception as e:
        pass

# JR East traffic info (Kanto)
try:
    h = urllib.request.urlopen(urllib.request.Request("https://traininfo.jreast.co.jp/train_info/kanto.aspx", headers=HEADERS), timeout=10).read().decode("utf-8", "ignore")
    for ln_name, ln_key in [("山手線", "yamanote"), ("中央線快速", "chuo_rapid"), ("中央・総武各駅停車", "sobu_local"), ("埼京線", "saikyo"), ("湘南新宿ライン", "shonan_shinjuku"), ("京浜東北線", "keihin_tohoku"), ("東海道線", "tokaido_east")]:
        m = re.search(re.escape(ln_name) + r".{0,400}?(平常運転|遅延|運転見合わせ|運転再開)", h, re.S)
        if m and m.group(1) != "平常運転":
            lines_out[ln_key] = {"status": m.group(1), "cause": "JR東日本運行情報", "section": "", "maxDelay": 10, "avgDelay": 5, "delaysByDest": {}}
except Exception as e:
    print("jreast err:", e)

out = {
    "updated": datetime.now(JST).strftime("%Y-%m-%d %H:%M:%S JST"),
    "lines": lines_out
}
with open("train-rollsign/delay.json", "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, indent=2)
print("Generated delay.json:", json.dumps(out, ensure_ascii=False)[:500])
