"""파이썬 원본(body_profile·matching·feed)으로 정답 파일을 만든다.

자바(Spring) 이식이 원본과 같은 결과를 내는지 JUnit(PythonParityTest)이 이 파일로 확인한다.
실행: 저장소 맨 위에서  python spring/tools/make_expected.py
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(ROOT, "recommend"))
sys.path.insert(0, ROOT)

from body_profile import classify  # noqa: E402
from feed import score_by_mode, feed_order, outfits, home_feed, reason, pref_from_history, need_rediagnosis  # noqa: E402
from fake_matching import classify_kind  # noqa: E402
from matching_b import from_profile  # noqa: E402


def make_body(ratio):
    """feed_api.make_body와 같은 계산 (Flask 없이 돌리려고 옮겨 둠)"""
    ratio = {t: float(ratio.get(t, 0)) for t in ("S", "W", "N")}
    total = sum(ratio.values())
    ratio = {t: v / total for t, v in ratio.items()}
    kind, primary = classify_kind(ratio)
    return {"ratio": ratio, "kind": kind, "primary": primary}

with open(os.path.join(ROOT, "recommend", "data", "demo270", "products.json"), encoding="utf-8") as f:
    ITEMS = json.load(f)["items"]
BY_ID = {i["product_id"]: i for i in ITEMS}

ANSWERS = {
    "all_a": {"version": 2, **{f"q{i}": 1 for i in range(1, 16)}},
    "all_b_10": {"version": 2, **{f"q{i}": 2 for i in range(1, 11)}},
    "mixed": {"version": 2, "q1": 3, "q2": 1, "q3": 1, "q4": 3, "q5": 2, "q6": 1, "q7": 3,
              "q8": 2, "q9": 3, "q10": 1, "q11": 2, "q12": 3, "q13": 3, "q14": 3, "q15": 1},
    "tie_7": {"version": 2, "q1": 1, "q2": 2, "q3": 3, "q4": 1, "q5": 2, "q6": 3, "q7": 2},
}

# 취향 기록: 상품 몇 개에 클릭·찜·구매
HISTORY = ([{"item": BY_ID["P003"], "event": "like"}] * 1
           + [{"item": BY_ID[p], "event": "click"} for p in ("P010", "P020", "P030", "P040", "P050")]
           + [{"item": BY_ID["P100"], "event": "purchase"}, {"item": BY_ID["P101"], "event": "return"}])
PREF = pref_from_history(HISTORY)


def scored_view(rows):
    return [{"id": r["product_id"], "score": r["score"], "reason": reason(r)} for r in rows]


cases = []
bodies = {}
for name, ans in ANSWERS.items():
    res = classify(ans)
    bodies[name] = from_profile(res)
    cases.append({"kind": "diagnose", "name": name, "answers": ans,
                  "primary": res["primary"], "secondary": res["secondary"], "ratios": res["ratios"],
                  "confidence": res["confidence"], "is_mixed": res["is_mixed"]})
bodies["ratio_mixed"] = make_body({"S": 0.45, "W": 0.4, "N": 0.15})
bodies["ratio_n"] = make_body({"S": 1, "W": 1, "N": 3})

feeds = []
for bname, body in bodies.items():
    for mode in ("body", "general"):
        for season in ("fall", "winter"):
            for pname, pref in (("none", None), ("hist", PREF)):
                if mode == "general" and bname != "all_a":
                    continue
                scored = score_by_mode(mode, body, ITEMS, pref, season)
                order = feed_order(scored)
                shown = [r["product_id"] for r in order[:15]][::-1][:7]
                hf = home_feed(body, ITEMS, pref, season, mode=mode)
                feeds.append({
                    "body_name": bname, "body": body, "mode": mode, "season": season, "pref_name": pname,
                    "order": scored_view(order),
                    "order_shown": [r["product_id"] for r in feed_order(scored, shown=shown)],
                    "shown": shown,
                    "outfits": [{"top": c["top"]["product_id"], "bottom": c["bottom"]["product_id"],
                                 "score": c["score"], "bonus": c["bonus"]}
                                for c in outfits(body, ITEMS, pref, season, mode=mode)],
                    "sections": [{"title": s["title"],
                                  "ids": [(e["top"]["product_id"] + "+" + e["bottom"]["product_id"]) if "top" in e
                                          else e["product_id"] for e in s["items"]]}
                                 for s in hf["sections"]],
                })

rediag = []
for bname in ("all_a", "all_b_10"):
    body = bodies[bname]
    hist = [{"item": BY_ID[f"P{i:03d}"], "event": "like" if i % 2 else "purchase"} for i in range(1, 31)]
    rediag.append({"body_name": bname, "history": [[h["item"]["product_id"], h["event"]] for h in hist],
                   "result": need_rediagnosis(hist, body)})

out = {"history": [[h["item"]["product_id"], h["event"]] for h in HISTORY], "pref": PREF,
       "diagnose": cases, "feeds": feeds, "rediagnosis": rediag}
path = os.path.join(ROOT, "spring", "src", "test", "resources", "expected.json")
with open(path, "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, indent=1)
print("저장:", path, "피드", len(feeds), "개")
