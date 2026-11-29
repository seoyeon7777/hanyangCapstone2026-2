"""팀원이 직접 모은 상품 묶음(products.csv + images/)으로 서버가 읽을 시연 상품 파일을 만든다.

    python tools/build_team_items.py <압축을 푼 폴더> <저장할 폴더(저장소 밖)> [이름수정.csv] [배너.csv]

배너.csv(상품 ID, 배너)는 홈 배너에 쓸 사진의 상품을 정한다. 배너 값은 outer · new · knit.
적지 않은 배너는 앱이 조건에 맞는 상품을 알아서 고른다. 이름을 고치지 않으려면 세 번째 자리에 "-"를 적는다.

이름수정.csv(상품 ID, 상품명)는 사진과 다른 상품명을 고치는 목록이다. 원본은 바꾸지 않는다.
설명문 속의 상품명(색을 뺀 부분)도 같이 바꾼다.

읽는 열: 상품 ID, 상품명, 카테고리(상의·하의·아우터), 가격, 색상, 핏, 상품 설명, 이미지 경로, 사이즈별 상세 치수
    치수는 원본이 "가상 추정값"이라고 적은 옷 치수다. 상품 상세에 보여 주기만 하고 태그·점수·사이즈 추천에는 쓰지 않는다
읽지 않는 열
    추천 체형, 체형별 추천 이유   사람이 정한 분류. 태그·점수에 쓰면 정답을 보고 추천하는 셈이 된다
    소재, 신축성, 두께감   원본이 "가상 추정값"이라고 적은 값
브랜드는 원본에 없어 지어낸 이름(BRANDS)을 상품 번호 순서로 나눠 넣는다 (점수에는 쓰이지 않는다).
인기도와 신상은 원본에 없어 상품 번호로 정한 시연용 임의 값을 넣는다 (여러 번 만들어도 같다).
색상 선택지는 상품의 색 + 시연용 색(build_demo_items.TEMP_COLORS)이다.
사진은 편집하지 않고 저장 폴더의 images/<상품 ID>.<확장자>로 복사한다.
상품 사진의 이용 권리를 확인하기 전까지 결과물은 저장소에 넣지 않는다.
"""
import csv
import json
import random
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(Path(__file__).resolve().parent))

import matching  # noqa: E402
from build_demo_items import COLOR_CHOICES, SEASONS, TEMP_COLORS  # noqa: E402
from etri_describe import ieyo, plain_korean  # noqa: E402
from team_tagging import team_tags  # noqa: E402

CATEGORIES = {"상의": "top", "하의": "pants", "아우터": "outer"}
# 시연용으로 지어낸 브랜드. 2026-11-26에 한 번씩 웹 검색해 같은 이름의 의류 브랜드를 찾지 못함 (상표 조회는 안 함)
BRANDS = ("MUTE HOURS", "하루겹", "DEAR VELLUM", "ODE TO PLAIN", "새벽결", "NOVEMBER LOOM",
          "HAZE & HEM", "여름단", "LOWDEN ROOM", "AFTER LINEN", "온결", "VELOUR NOTE")
NEW_EVERY = 7                      # 시연용: 상품 번호 7개 중 1개를 신상으로
TAIL = " 상품."                    # 원본 설명의 끝: "... 실루엣이 특징인 상품."


def clothing_type(category: str, name: str) -> str:
    kind = CATEGORIES[category]
    return "skirt" if kind == "pants" and "스커트" in name else kind


def to_haeyo(text: str) -> str:
    """"시험색 색상의 견본 상의. ○○ 실루엣이 특징인 상품." → "~상의예요. ○○ 실루엣이 특징이에요."
    정해진 모양이 아니면 빈 문자열 (명사로 끝나는 글을 화면에 그대로 내지 않는다)"""
    head, sep, tail = text.partition(". ")
    mark = "이 특징인" + TAIL
    if not sep or not tail.endswith(mark):
        return ""
    return plain_korean(f"{ieyo(head)}. {tail[:-len(mark)]}이 특징이에요.")


def option_choices(color: str) -> list[str]:
    colors = [color] if color else []
    colors += [c for c in TEMP_COLORS if c not in colors]
    return colors[:COLOR_CHOICES]


def rename(row: dict, new_name: str) -> dict:
    """상품명과 설명문 속의 이름(첫 낱말인 색을 뺀 부분)을 새 이름으로 바꾼 새 줄"""
    old_body = row["상품명"].partition(" ")[2]
    new_body = new_name.partition(" ")[2]
    if not new_body or not old_body or old_body not in row["상품 설명"]:
        raise ValueError("이름을 고칠 수 없습니다 (\"색 + 이름\" 모양이고 설명에 원래 이름이 있어야 합니다)")
    return {**row, "상품명": new_name, "상품 설명": row["상품 설명"].replace(old_body, new_body, 1)}


def read_fixes(path: str) -> dict:
    with open(path, encoding="utf-8-sig", newline="") as f:
        return {r["상품 ID"].strip(): r["상품명"].strip() for r in csv.DictReader(f)}


def size_table(text: str) -> dict:
    """{"S": {"가슴둘레": 108, ...}, "M": {...}} → {"sizes": ["S","M",..], "rows": [{"name": "가슴둘레", "values": [108, ..]}]}
    순서를 지키려고 목록으로 보낸다. 모든 사이즈가 0인 항목(민소매의 소매길이)은 표에서 뺀다.
    비어 있으면 빈 dict, 모양이 틀리면 오류"""
    if not (text or "").strip():
        return {}
    error = ValueError("사이즈별 상세 치수는 사이즈마다 같은 항목을 0 이상의 숫자로 적어야 합니다 (모두 0인 항목만 있을 수 없습니다)")
    try:
        data = json.loads(text)
        sizes = list(data)
        names = list(data[sizes[0]])
        if not names or any(set(data[s]) != set(names) for s in sizes):
            raise error
        rows = [{"name": n, "values": [data[s][n] for s in sizes]} for n in names]
    except (json.JSONDecodeError, TypeError, IndexError, KeyError) as e:
        raise error from e
    if any(type(v) not in (int, float) or v < 0 for r in rows for v in r["values"]):
        raise error
    if any(0 in r["values"] and any(r["values"]) for r in rows):   # 일부 사이즈만 0이면 빠진 값이다
        raise error
    rows = [r for r in rows if any(r["values"])]
    if not rows:
        raise error
    return {"sizes": sizes, "rows": rows}


BANNERS = ("outer", "new", "knit")      # 앱 ui/HomeBanner의 배너 칸 이름


def read_banners(path: str) -> dict:
    """→ {상품 ID: 배너 칸}. 칸 이름이 틀리거나 한 칸에 두 상품이면 오류"""
    with open(path, encoding="utf-8-sig", newline="") as f:
        pairs = [(r["상품 ID"].strip(), r["배너"].strip()) for r in csv.DictReader(f)]
    slots = [slot for _, slot in pairs]
    if any(slot not in BANNERS for slot in slots) or len(set(slots)) != len(slots) or len(dict(pairs)) != len(pairs):
        raise ValueError(f"배너 목록은 상품마다 {' · '.join(BANNERS)} 중 하나를 겹치지 않게 적어야 합니다")
    return dict(pairs)


def build_item(row: dict, suffix: str, rules) -> dict:
    item_id, name = row["상품 ID"], row["상품명"]
    if row["카테고리"] not in CATEGORIES:
        raise ValueError(f"카테고리는 {' · '.join(CATEGORIES)} 중 하나여야 합니다")
    try:
        price = int(row["가격"].replace(",", ""))
    except ValueError:
        price = 0
    if price <= 0:
        raise ValueError("가격은 1 이상의 숫자여야 합니다")
    kind = clothing_type(row["카테고리"], name)
    rng = random.Random(item_id)
    number = int("".join(ch for ch in item_id if ch.isdigit()) or 0)
    table = size_table(row.get("사이즈별 상세 치수", ""))
    return {
        **({"size_table": table} if table else {}),
        "product_id": item_id, "product_name": plain_korean(name), "clothing_type": kind,
        "tags": team_tags(name, row["핏"], kind, rules), "seasons": list(SEASONS),
        "popularity": round(rng.random(), 2), "price": price, "brand": BRANDS[number % len(BRANDS)],
        "is_new": number % NEW_EVERY == 0, "description": to_haeyo(row["상품 설명"]),
        "colors": option_choices(row["색상"]), "image_file": item_id + suffix,
    }


def main(argv: list[str]) -> int:
    if len(argv) not in (3, 4, 5):
        print("사용법: python tools/build_team_items.py <압축을 푼 폴더> <저장할 폴더> [이름수정.csv|-] [배너.csv]", file=sys.stderr)
        return 2
    source, out = Path(argv[1]).resolve(), Path(argv[2]).resolve()
    if out.is_relative_to(ROOT):
        print("상품 사진과 상품 파일은 저장소에 넣지 않습니다. 저장소 밖 폴더를 지정해 주십시오", file=sys.stderr)
        return 2
    with open(source / "products.csv", encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    rules = matching.load_rules()
    fixes = read_fixes(argv[3]) if len(argv) >= 4 and argv[3] != "-" else {}
    try:
        banners = read_banners(argv[4]) if len(argv) == 5 else {}
    except (ValueError, KeyError) as e:
        print(f"{e}\n파일을 만들지 않았습니다", file=sys.stderr)
        return 1
    items, copies, errors, seen = [], [], [], set()
    for number, row in enumerate(rows, start=2):
        item_id = (row.get("상품 ID") or "").strip()
        photo = (source / (row.get("이미지 경로") or "")).resolve()
        if not item_id or item_id in seen or not item_id.isalnum():
            errors.append(f"{number}번 줄: 상품 ID가 비었거나 겹치거나 영문·숫자가 아닙니다")
            continue
        seen.add(item_id)
        if not photo.is_relative_to(source) or not photo.is_file():
            errors.append(f"{number}번 줄 {item_id}: 사진 파일이 없습니다")
            continue
        try:
            if item_id in fixes:
                row = rename(row, fixes[item_id])
            item = build_item(row, photo.suffix.lower(), rules)
        except (ValueError, KeyError) as e:
            errors.append(f"{number}번 줄 {item_id}: {e}")
            continue
        if item_id in banners:
            item["banner"] = banners[item_id]
        items.append(item)
        copies.append((photo, item["image_file"]))
    errors += [f"이름 수정 목록의 {i}: 상품 목록에 없는 상품입니다" for i in sorted(set(fixes) - seen)]
    errors += [f"배너 목록의 {i}: 상품 목록에 없는 상품입니다" for i in sorted(set(banners) - seen)]
    if errors or not items:
        print("\n".join(errors) or "상품이 한 개도 없습니다", file=sys.stderr)
        print("파일을 만들지 않았습니다", file=sys.stderr)
        return 1
    (out / "images").mkdir(parents=True, exist_ok=True)
    for photo, name in copies:
        shutil.copyfile(photo, out / "images" / name)
    with open(out / "products.json", "w", encoding="utf-8") as f:
        json.dump({"image_dir": "images", "items": items}, f, ensure_ascii=False, indent=2)
    count = {}
    for item in items:
        count[item["clothing_type"]] = count.get(item["clothing_type"], 0) + 1
    print(f"상품 {len(items)}개를 저장했습니다: {out / 'products.json'}")
    print("  종류별: " + ", ".join(f"{k} {v}" for k, v in sorted(count.items())))
    print(f"  이름을 고친 상품 {len(fixes)}개")
    print(f"  점수 태그가 없는 상품 {sum(not [t for t in i['tags'] if t in rules.weights] for i in items)}개"
          f" · 설명이 없는 상품 {sum(not i['description'] for i in items)}개")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
