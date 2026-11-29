"""팀원이 직접 모은 상품(상품명 + 핏 표기)에 태그를 붙이기 전의 전처리.

tagging.py의 키워드를 그대로 쓰되, 짧은 상품명에서 "같은 뜻인데 놓치는 말"과 "다른 뜻인데 읽히는 말"만 고친다.
태그 종류와 가중치(data/*.json)는 바꾸지 않는다. 상품에 적힌 추천 체형·추천 이유는 태그를 만드는 데 쓰지 않는다.
"""
import re

from tagging import tag_item_full

# 옷 전체의 핏이 아니라 부위의 모양: "와이드 카라", "와이드카라", "와이드 벨트"
_PART_SHAPE = re.compile(r"(?:와이드|슬림|루즈|오버)\s*(?=카라|칼라|라펠|넥|소매|슬리브|커프스|벨트)")
# 세미 와이드는 와이드보다 좁다 (tagging.py가 "세미 오버"를 오버핏에서 빼는 것과 같은 판단)
_SEMI_WIDE = re.compile(r"세미\s*-?\s*와이드")
# H라인 = 위아래 폭이 같은 일자 실루엣
_H_LINE = re.compile(r"(?<![A-Za-z])[Hh]\s*라인")
# "테일러드 ○○ 재킷"처럼 사이에 꾸미는 말이 있어도 테일러드 재킷이다
_TAILORED_JACKET = re.compile(r"테일러드(?:\s+\S+){0,3}?\s*(?:재킷|자켓)")
# "롱 플레어 스커트"처럼 사이에 말이 있어도 긴 기장이다. 아우터·스커트만 (ETRI 규칙 ③과 같은 범위)
_LONG_NAME = re.compile(r"(?<![가-힣])롱(?:\s+\S+){0,3}?\s*(?:스커트|코트|원피스)|맥시")
# 바지의 "크롭"은 발목 위 길이를 말한다. 짧은 상의를 뜻하는 크롭 태그를 붙이지 않는다
_CROP = re.compile(r"크롭(?:트|드)?|crop(?:ped)?", re.IGNORECASE)

RULES_ON = ("h_line", "tailored", "long_name", "pants_crop", "part_shape", "semi_wide")


def prepare_name(name: str, clothing_type: str, rules_on=RULES_ON):
    """→ (다듬은 이름, 덧붙일 키워드 목록)"""
    extra = []
    if "part_shape" in rules_on:
        name = _PART_SHAPE.sub(" ", name)
    if "semi_wide" in rules_on:
        name = _SEMI_WIDE.sub(" ", name)
    if "pants_crop" in rules_on and clothing_type == "pants":
        name = _CROP.sub(" ", name)
    if "h_line" in rules_on and _H_LINE.search(name):
        extra.append("일자")
    if "tailored" in rules_on and _TAILORED_JACKET.search(name):
        extra.append("테일러드 재킷")
    if "long_name" in rules_on and clothing_type in ("outer", "skirt", "dress") and _LONG_NAME.search(name):
        extra.append("맥시")
    return name, extra


def team_tags(name: str, fit: str, clothing_type: str, rules, rules_on=RULES_ON) -> list:
    """상품명과 핏 표기("슬림핏" 등) → 태그 목록"""
    prepared, extra = prepare_name(name, clothing_type, rules_on)
    # 핏 열은 설명 자리에 넣는다. "부츠컷핏·레귤러핏"처럼 대응하는 태그가 없는 말은 그대로 태그가 안 붙는다
    return tag_item_full(prepared, " ".join([fit] + extra).strip(), rules)["tags"]
