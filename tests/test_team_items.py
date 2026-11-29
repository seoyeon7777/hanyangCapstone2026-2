"""tools/team_tagging.py, tools/build_team_items.py (실제 상품 데이터 없이 지어낸 문구로 확인)"""
import json
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))

import build_team_items as tool  # noqa: E402
import matching  # noqa: E402
from team_tagging import team_tags  # noqa: E402

RULES = matching.load_rules()


def shape(name, fit="", kind="outer"):
    return {t for t in team_tags(name, fit, kind, RULES) if t.startswith(("sil:", "len:", "item:", "fit:"))}


@pytest.mark.parametrize("name, kind, expected", [
    ("시험색 H라인 스커트", "skirt", {"sil:IH"}),
    ("시험색 테일러드 견본 재킷", "outer", {"item:tailored_jacket"}),
    ("시험색 테일러드 견본 견본 자켓", "outer", {"item:tailored_jacket"}),
    ("시험색 롱 견본 코트", "outer", {"len:long"}),
    ("시험색 롱 플레어 스커트", "skirt", {"len:long", "sil:A"}),
    ("시험색 크롭 견본 슬랙스", "pants", set()),              # 바지의 크롭은 발목 길이
    ("시험색 크롭 견본 재킷", "outer", {"len:crop"}),         # 상의·아우터의 크롭은 그대로
    ("시험색 세미 와이드 견본 바지", "pants", set()),
    ("시험색 와이드카라 견본 재킷", "outer", set()),          # 옷깃의 모양
    ("시험색 롱 와이드 견본 바지", "pants", {"sil:wide"}),    # 바지에는 긴 기장 태그를 새로 붙이지 않는다
    ("시험색 롱슬리브 견본 상의", "top", set()),
])
def test_name_rules(name, kind, expected):
    assert shape(name, kind=kind) == expected


def test_fit_column_is_read_but_regular_adds_nothing():
    assert shape("시험색 견본 상의", "슬림핏", "top") == {"fit:slim"}
    assert shape("시험색 견본 상의", "와이드핏", "top") == {"sil:wide"}
    assert shape("시험색 견본 상의", "레귤러핏", "top") == set()


def test_description_becomes_haeyo_or_nothing():
    assert tool.to_haeyo("시험색 색상의 견본 상의. 루즈 실루엣이 특징인 상품.") == \
        "시험색 색상의 견본 상의예요. 루즈 실루엣이 특징이에요."
    assert tool.to_haeyo("다른 모양의 설명 상품") == ""


HEAD = "상품 ID,상품명,카테고리,추천 체형,가격,소재,색상,핏,상품 설명,체형별 추천 이유,이미지 경로\n"
ROW = ('T007,시험색 A라인 견본 스커트,하의,스트레이트,12345,합성가죽,시험색,플레어핏,'
       '시험색 색상의 A라인 견본 스커트. 플레어 실루엣이 특징인 상품.,여유 있는 실루엣,images/a/T007.jpg\n')


def prepare(tmp_path, text, *extra):
    src = tmp_path / "src"
    (src / "images" / "a").mkdir(parents=True)
    (src / "images" / "a" / "T007.jpg").write_bytes(b"photo")
    (src / "products.csv").write_text(text, encoding="utf-8-sig")
    out = tmp_path / "out"
    return tool.main(["x", str(src), str(out), *extra]), out


def test_builds_server_items_without_label_or_estimated_columns(tmp_path):
    code, out = prepare(tmp_path, HEAD + ROW)
    assert code == 0
    item = json.loads((out / "products.json").read_text(encoding="utf-8"))["items"][0]
    assert (item["product_id"], item["clothing_type"], item["price"], item["image_file"]) == ("T007", "skirt", 12345, "T007.jpg")
    assert (out / "images" / "T007.jpg").read_bytes() == b"photo"      # 사진은 그대로 복사
    # 추천 체형(스트레이트)·추천 이유(여유 있는 실루엣)·가상 소재(합성가죽)는 태그에 영향이 없다
    assert set(item["tags"]) == {"sil:A"}
    assert item["brand"] == tool.BRANDS[7 % len(tool.BRANDS)]           # 지어낸 브랜드를 상품 번호로 나눠 넣는다
    assert "data_source" not in item                                   # ETRI 데이터가 아니므로 ETRI 출처를 붙이지 않는다
    assert item["is_new"] is True and item["colors"][0] == "시험색" and len(item["colors"]) == 4
    assert "추천 체형" not in json.dumps(item, ensure_ascii=False) and "스트레이트" not in item["description"]


def test_errors_are_reported_and_nothing_written(tmp_path, capsys):
    code, out = prepare(tmp_path, HEAD + ROW.replace("12345", "0") + ROW.replace("T007,", "T008,").replace("T007.jpg", "none.jpg"))
    assert code == 1 and not out.exists()
    printed = capsys.readouterr().err
    assert "가격은 1 이상" in printed and "T008: 사진 파일이 없습니다" in printed


def test_refuses_to_write_inside_repository():
    assert tool.main(["x", "src", str(tool.ROOT / "recommend" / "data" / "team")]) == 2


def test_name_fixes_change_name_description_type_and_tags(tmp_path):
    fixes = tmp_path / "fix.csv"
    fixes.write_text("상품 ID,상품명\nT007,시험색 H라인 견본 팬츠\n", encoding="utf-8-sig")
    code, out = prepare(tmp_path, HEAD + ROW, str(fixes))
    assert code == 0
    item = json.loads((out / "products.json").read_text(encoding="utf-8"))["items"][0]
    assert item["product_name"] == "시험색 H라인 견본 팬츠" and item["clothing_type"] == "pants"
    assert "H라인 견본 팬츠" in item["description"] and "A라인" not in item["description"]
    assert "sil:IH" in item["tags"]          # 새 이름의 H라인 (플레어핏 열의 sil:A는 그대로)


def test_name_fix_for_unknown_product_is_an_error(tmp_path, capsys):
    fixes = tmp_path / "fix.csv"
    fixes.write_text("상품 ID,상품명\nT999,시험색 견본 스커트\n", encoding="utf-8-sig")
    code, out = prepare(tmp_path, HEAD + ROW, str(fixes))
    assert code == 1 and not out.exists()
    assert "T999" in capsys.readouterr().err


def test_size_table_keeps_order_and_is_not_used_for_tags(tmp_path):
    table = '"{""S"": {""허리둘레"": 11, ""총장"": 21}, ""M"": {""허리둘레"": 12, ""총장"": 22}}"'
    text = HEAD.replace("이미지 경로", "이미지 경로,사이즈별 상세 치수") + ROW.rstrip("\n") + "," + table + "\n"
    code, out = prepare(tmp_path, text)
    assert code == 0
    item = json.loads((out / "products.json").read_text(encoding="utf-8"))["items"][0]
    assert item["size_table"] == {"sizes": ["S", "M"], "rows": [
        {"name": "허리둘레", "values": [11, 12]}, {"name": "총장", "values": [21, 22]}]}
    assert set(item["tags"]) == {"sil:A"}


@pytest.mark.parametrize("text", [
    "{not json", "[]", "{}", '{"S": {}}', '{"S": {"허리둘레": 11}, "M": {"총장": 22}}',
    '{"S": {"허리둘레": "11"}}', '{"S": {"허리둘레": 0}}', '{"S": 11}',
])
def test_wrong_size_table_is_rejected(text):
    with pytest.raises(ValueError):
        tool.size_table(text)


def test_empty_size_table_is_left_out():
    assert tool.size_table("") == {}


def test_sleeveless_zero_row_is_left_out_but_partial_zero_is_rejected():
    table = tool.size_table('{"S": {"가슴둘레": 11, "소매길이": 0}, "M": {"가슴둘레": 12, "소매길이": 0}}')
    assert table["rows"] == [{"name": "가슴둘레", "values": [11, 12]}]
    with pytest.raises(ValueError):
        tool.size_table('{"S": {"소매길이": 0, "총장": 21}, "M": {"소매길이": 11, "총장": 22}}')


def banner_file(tmp_path, text):
    path = tmp_path / "banner.csv"
    path.write_text("상품 ID,배너\n" + text, encoding="utf-8-sig")
    return str(path)


def test_banner_list_marks_only_listed_items(tmp_path):
    code, out = prepare(tmp_path, HEAD + ROW, "-", banner_file(tmp_path, "T007,outer\n"))
    assert code == 0
    item = json.loads((out / "products.json").read_text(encoding="utf-8"))["items"][0]
    assert item["banner"] == "outer" and item["product_name"] == "시험색 A라인 견본 스커트"


@pytest.mark.parametrize("text", ["T007,top\n", "T007,outer\nT008,outer\n", "T007,outer\nT007,new\n", "T999,outer\n"])
def test_wrong_banner_list_writes_nothing(tmp_path, text):
    code, out = prepare(tmp_path, HEAD + ROW, "-", banner_file(tmp_path, text))
    assert code == 1 and not out.exists()
