"""7단계: 추천 피드 API (Flask Blueprint).

app.py에서 등록:  app.register_blueprint(feed_bp)

GET  /api/feed?user_id=u1&S=0.6&W=0.3&N=0.1&season=fall
POST /api/feed        체형은 셋 중 하나로 보낸다
                      {"user_id": "u1", "answers": {"version": 2, "q1": 1, ..., "q7"~"q15": 3}, "measurements": {...}}  ← A 파트가 진단
                      (새 설문 15문항: "version": 2 + 앞에서부터 7~15개. version이 없으면 옛 7문항 q1~q7로 채점)
                      {"user_id": "u1", "profile": A의 classify() 결과}
                      {"user_id": "u1", "body": {"ratio": {"S":0.6,"W":0.3,"N":0.1}}}
POST /api/feed/event  {"user_id": "u1", "product_id": "t01", "event": "like"}
                      event: click | like | unlike(찜 해제) | purchase | return. 같은 상품 찜은 한 번만 센다
POST /api/diagnose    {"answers": {"version": 2, "q1": 1, ..., "q7"~"q15": 3}, "measurements": {...} (선택)}  ← 앱 설문 결과 화면용 체형 진단
                      체형 채점은 서버(A 파트 body_profile.classify) 한 곳에서만 한다. 앱은 결과를 받아 보여 주기만 한다
GET  /api/feed/scroll?user_id=u1&S=0.6&W=0.3&N=0.1&page=0&size=10   ← 홈 화면 무한 스크롤용
     /api/feed, /api/feed/scroll 둘 다 mode로 홈 화면 토글을 받는다
       mode=body    (기본) 토글 ON: 골격 맞춤 추천 — 체형 필요
       mode=general        토글 OFF: 일반 쇼핑몰 추천(인기·자주 누른 스타일·계절) — 체형 없어도 됨
GET  /product-images/<파일 이름>   상품 파일(items_file.txt)에 연결된 사진. 응답의 image_url이 이 주소를 가리킨다
GET  /feed-demo       연습용 스크롤 화면 (친구들 홈 화면이 오기 전 확인용)

상품·사용자 기록은 store.py가 맡는다: DB 주소(DATABASE_URL 또는 database_url.txt)가 있으면 PostgreSQL(Supabase),
없으면 items.json + 서버 메모리(서버를 끄면 사라짐 — 시연용).
"""
import math
from datetime import date
from urllib.parse import quote

from flask import Blueprint, abort, current_app, jsonify, render_template, request, send_file

from rec_config import (
    SEASONS, SEASON_BY_MONTH, REDIAG_MESSAGE, UNLIKE_EVENT, SCROLL_PAGE_SIZE, SCROLL_MAX_PAGE_SIZE,
    SCROLL_MAX_SHOWN, MODES,
)
import rec_config
from fake_matching import classify_kind
from feed import score_by_mode, home_feed, feed_order, reason, need_rediagnosis
from store import make_store, StoreError
from matching_b import from_profile
from body_profile import classify, InputError  # A 파트 (matching_b가 저장소 맨 위 폴더를 경로에 넣어 둠)

# 연습용 화면은 recommend/templates/에 둔다 (팀 공용 templates/와 안 겹치게)
feed_bp = Blueprint("feed", __name__, template_folder="templates")

# 상품·사용자 저장소 (DB 또는 메모리). 사용자 = {"body": {...}, "pref": {...}, "history": [...]}
STORE = make_store()


class BadRequest(Exception):
    pass


def current_season():
    return SEASON_BY_MONTH[date.today().month]


def make_body(ratio):
    """S·W·N 비율 → body. 합이 1이 아니면 1이 되게 맞춘다."""
    try:
        ratio = {t: float(ratio.get(t, 0)) for t in ("S", "W", "N")}
    except (TypeError, ValueError, AttributeError):
        raise BadRequest("ratio는 S, W, N 숫자여야 합니다")
    if not all(math.isfinite(v) for v in ratio.values()):
        raise BadRequest("ratio에 NaN·무한대는 쓸 수 없습니다")
    total = sum(ratio.values())
    if total <= 0 or any(v < 0 for v in ratio.values()):
        raise BadRequest("ratio는 0 이상이고 합이 0보다 커야 합니다")
    ratio = {t: v / total for t, v in ratio.items()}
    kind, primary = classify_kind(ratio)
    return {"ratio": ratio, "kind": kind, "primary": primary}


# 화면 표시용 상품 정보. price·brand·image_url은 DB 상품에만 있다 (items.json 시연 상품에는 없음).
# description은 상품 상세의 설명문. 점수 계산에는 쓰지 않는다 (B에는 이름·태그만 넘긴다. matching_b.py)
# seasons는 모든 상품에 있다 — 앱 카테고리 화면의 계절 필터가 쓴다 (없으면 계절을 고르는 순간 서버 상품이 전부 사라짐)
DISPLAY_KEYS = ("price", "brand", "image_url", "seasons", "description", "is_new", "data_source", "colors", "size_table", "banner")


def for_screen(r):
    """점수 결과 하나 → 앱에 보낼 모양: 추천 이유(reason) + 가격·브랜드·사진 주소(있으면)."""
    item = STORE.item(r["product_id"]) or {}
    shown = {**r, "reason": reason(r), **{k: item[k] for k in DISPLAY_KEYS if k in item}}
    name = item.get("image_file")
    if name and not shown.get("image_url") and STORE.image_path(name):
        # 앱이 접속한 주소를 그대로 쓴다 (에뮬레이터는 10.0.2.2, 폰은 PC IP)
        shown["image_url"] = f"{request.host_url}product-images/{quote(name)}"
    return shown


@feed_bp.get("/product-images/<name>")
def product_image(name):
    # 상품 파일에 적힌 사진만 보낸다 (폴더의 다른 파일은 열 수 없다). 사진은 편집하지 않고 원본 그대로
    path = STORE.image_path(name)
    if path is None:
        abort(404)
    return send_file(path)


def with_reasons(feed):
    """화면에 바로 쓰도록 각 옷에 추천 이유(reason)와 표시 정보를 붙인다."""
    for section in feed["sections"]:
        for i, entry in enumerate(section["items"]):
            if "top" in entry:  # 추천 코디
                for part in ("top", "bottom"):
                    entry[part] = for_screen(entry[part])
            else:
                section["items"][i] = for_screen(entry)
    return feed


@feed_bp.errorhandler(BadRequest)
def bad_request(e):
    # B 파트 API와 같은 오류 모양 {"ok": false, "error": "..."} — 앱에서 한 가지로 처리할 수 있게
    return jsonify({"ok": False, "error": str(e)}), 400


@feed_bp.errorhandler(StoreError)
def store_error(e):
    # DB(Supabase)가 꺼져 있거나 일시 정지됨 → 앱은 503을 보고 "잠시 후 다시" 안내.
    # 자세한 원인은 서버 화면에만 남긴다 (앱 사용자에게 개발자용 문구가 보이지 않게)
    current_app.logger.error("DB 오류: %s (Supabase 프로젝트가 일시 정지됐는지 확인)", e)
    return jsonify({"ok": False, "error": "연결에 실패했어요. 잠시 후 다시 시도해 주세요."}), 503


def json_body():
    """POST 본문(JSON 객체). 비어 있으면 {}, JSON이 아니거나 객체가 아니면(목록·문자열 등) 400."""
    data = request.get_json(silent=True)
    if data is None:
        if request.get_data():   # 본문은 왔는데 JSON으로 읽지 못함 (깨진 JSON 등)
            raise BadRequest("요청 본문이 올바른 JSON 형식이 아닙니다")
        return {}
    if not isinstance(data, dict):
        raise BadRequest("요청 본문은 JSON 객체({ ... })여야 합니다")
    return data


def resolve_request():
    """요청에서 (data, user, body, season, mode)를 꺼낸다. /api/feed와 /api/feed/scroll 공통.

    user_id가 있으면 사용자를 만들거나 불러와 체형을 저장하고, 비율을 안 보내면 저장된 체형을 쓴다.
    mode="general"(토글 OFF)이면 체형이 없어도 된다 (body는 None일 수 있음).
    """
    body = None
    answers = None
    if request.method == "POST":
        data = json_body()
        body_in = data.get("body") or {}
        if not isinstance(body_in, dict):
            raise BadRequest('body는 {"ratio": {"S": .., "W": .., "N": ..}} 모양이어야 합니다')
        ratio = body_in.get("ratio")
        if data.get("answers") is not None:      # A 파트로 바로 진단
            if not isinstance(data["answers"], dict):
                raise BadRequest('answers는 {"version": 2, "q1": 1, ..., "q15": 3} 모양이어야 합니다 (7~15문항)')
            if data.get("measurements") is not None and not isinstance(data["measurements"], dict):
                raise BadRequest("measurements는 치수 5개를 담은 객체여야 합니다")
            answers = data["answers"]
            body = from_profile(diagnose(answers, data.get("measurements"))[0])
        elif data.get("profile") is not None:    # 이미 진단한 A 결과
            try:
                body = make_body(data["profile"]["ratios"])
                is_mixed = data["profile"]["is_mixed"]
            except (KeyError, TypeError):
                raise BadRequest("profile은 A 파트 classify() 결과 모양이어야 합니다 (ratios, is_mixed)")
            if not isinstance(is_mixed, bool):
                raise BadRequest("profile.is_mixed는 true 또는 false여야 합니다")
            body["kind"] = "mixed" if is_mixed else "single"
    else:
        data = request.args
        # 빠진 값은 0 (POST와 같게). 예: ?S=1 → S 1, W 0, N 0
        ratio = {t: data.get(t, 0) for t in ("S", "W", "N")} if any(t in data for t in "SWN") else None

    user_id = data.get("user_id")
    if user_id is not None and not isinstance(user_id, str):
        raise BadRequest("user_id는 문자열이어야 합니다")
    user = STORE.user(user_id) if user_id else None
    mode = data.get("mode") or "body"
    if mode not in MODES:
        raise BadRequest(f"mode는 {', '.join(MODES)} 중 하나여야 합니다 (body = 토글 ON, general = 토글 OFF)")

    from_request = body is not None or ratio is not None
    if body is not None:
        pass
    elif ratio is not None:
        body = make_body(ratio)
    elif user and user.get("body"):
        body = user["body"]  # 이전에 보낸 체형 재사용
    elif mode == "body":
        raise BadRequest("체형 비율(S, W, N)이 필요합니다 (체형 없이 보려면 mode=general)")

    season = data.get("season") or current_season()
    if season not in SEASONS:
        raise BadRequest(f"season은 {', '.join(SEASONS)} 중 하나여야 합니다")

    if user_id:
        if user is None:
            STORE.ensure_user(user_id)
            user = {"body": None, "answers": None, "pref": {}, "history": []}
        # 이번 요청에서 진단·입력한 체형이 저장된 것과 다를 때만 저장 (앱은 스크롤마다 같은 답을 보낸다)
        if from_request and body_changed(user, body, answers):
            STORE.save_body(user_id, body, answers)
            user = {**user, "body": body, "answers": answers}
    return data, user, body, season, mode


def body_changed(user, body, answers):
    """저장된 체형(user["body"], user["answers"])과 이번 체형이 다른지. 같으면 DB에 다시 쓰지 않는다."""
    old = user.get("body")
    if old is None or old.get("primary") != body["primary"]:
        return True
    if any(abs(old["ratio"][t] - body["ratio"][t]) > 1e-9 for t in ("S", "W", "N")):
        return True
    return answers is not None and answers != user.get("answers")


def diagnose(answers, measurements=None):
    """A 파트로 체형 진단 → (classify 결과, 치수를 썼는지, 안내 문장).

    지금은 설문만 쓴다 (rec_config.DIAGNOSIS_USE_MEASUREMENTS = False, 팀 결정). 치수가 와도 무시한다.
    치수를 쓰도록 켜도, 치수가 이상하면(사진 인식 실패로 빠지거나 범위 밖) 진단 전체를 실패시키지 않고 설문만으로 진단한다.
    설문 답이 틀린 경우만 400.
    """
    if not isinstance(answers, dict):
        raise BadRequest('answers는 {"version": 2, "q1": 1, ..., "q15": 3} 모양이어야 합니다 (7~15문항)')
    if measurements is not None and not isinstance(measurements, dict):
        raise BadRequest("measurements는 치수 5개를 담은 객체여야 합니다")
    try:
        survey_only = classify(answers)
    except InputError as e:
        raise BadRequest(str(e))
    if measurements is None or not rec_config.DIAGNOSIS_USE_MEASUREMENTS:
        return survey_only, False, ""
    try:
        return classify(answers, measurements), True, ""
    except (InputError, TypeError, ValueError) as e:
        return survey_only, False, f"치수 값을 쓸 수 없어서 설문만으로 진단했습니다 ({e})"


def int_arg(data, name, default, low, high):
    raw = data.get(name, default)
    if isinstance(raw, bool):
        raise BadRequest(f"{name}는 정수여야 합니다")
    try:
        value = int(raw)
    except (TypeError, ValueError):
        raise BadRequest(f"{name}는 정수여야 합니다")
    if not low <= value <= high:
        raise BadRequest(f"{name}는 {low}~{high} 사이여야 합니다")
    return value


@feed_bp.route("/api/feed", methods=["GET", "POST"])
def get_feed():
    _, user, body, season, mode = resolve_request()
    pref = user["pref"] if user else None
    feed = with_reasons(home_feed(body, STORE.items(), pref, season, mode=mode))
    return jsonify({"mode": mode, "body": body, "season": season, **feed})


@feed_bp.route("/api/feed/scroll", methods=["GET", "POST"])
def scroll_feed():
    """홈 화면 무한 스크롤: 알고리즘 순서대로 page번째 묶음(size개)을 돌려준다.

    page=0이 맨 위(= 오늘의 추천). 화면이 바닥에 닿으면 page를 1씩 올려 다시 부른다.
    취향이 바뀌면 순서도 바뀌므로, 반응(event) 뒤에는 page=0부터 다시 부르는 게 정확하다.
    """
    data, user, body, season, mode = resolve_request()
    page = int_arg(data, "page", 0, 0, 10_000)
    size = int_arg(data, "size", SCROLL_PAGE_SIZE, 1, SCROLL_MAX_PAGE_SIZE)
    shown = shown_arg(data)
    pref = user["pref"] if user else None

    # 다양성 규칙의 묶음은 항상 SCROLL_PAGE_SIZE(10)개다. 요청한 size는 "몇 개를 보낼지"만 정한다.
    # (size로 묶음을 잡으면 앱이 한 번에 받는 개수에 따라 추천 순서가 달라진다)
    scored = score_by_mode(mode, body, STORE.items(), pref, season)
    if shown is None:
        ordered = feed_order(scored)
        start = page * size
    else:
        # 이미 보여 준 옷은 그 순서로 고정하고 그 뒤를 잇는다 (스크롤 도중 취향이 바뀌어도 겹침·빠짐 없음)
        ordered = feed_order(scored, shown=shown)
        start = len(set(shown) & {r["product_id"] for r in ordered})
    chunk = ordered[start:start + size]
    return jsonify({
        "mode": mode,
        "body": body,
        "season": season,
        "page": page,
        "size": size,
        "total": len(ordered),
        "has_more": start + size < len(ordered),
        "items": [for_screen(r) for r in chunk],
    })


def shown_arg(data):
    """이미 화면에 보여 준 product_id 목록 (선택). POST는 목록, GET은 쉼표로 이은 문자열. 없으면 None."""
    shown = data.get("shown")
    if shown is None:
        return None
    if isinstance(shown, str):
        shown = [s for s in shown.split(",") if s]
    if not isinstance(shown, list) or not all(isinstance(s, str) for s in shown):
        raise BadRequest("shown은 product_id 문자열 목록이어야 합니다")
    if len(shown) > SCROLL_MAX_SHOWN:
        raise BadRequest(f"shown은 최대 {SCROLL_MAX_SHOWN}개까지 보낼 수 있습니다")
    return shown


@feed_bp.route("/api/diagnose", methods=["POST"])
def post_diagnose():
    """앱 설문 결과 화면용: 저장하지 않고 진단만 한다 (홈 추천과 같은 계산)."""
    data = json_body()
    if data.get("answers") is None:
        raise BadRequest('answers가 필요합니다 ({"version": 2, "q1": 1, ..., "q15": 3}, 7~15문항)')
    result, used, notice = diagnose(data["answers"], data.get("measurements"))
    return jsonify({
        "ok": True,
        "primary": result["primary"],
        "secondary": result["secondary"],
        "ratios": result["ratios"],
        "confidence": result["confidence"],
        "is_mixed": result["is_mixed"],
        "used_measurements": used,
        "notice": notice,
    })


@feed_bp.route("/feed-demo")
def feed_demo():
    return render_template("feed_demo.html")


@feed_bp.route("/api/feed/event", methods=["POST"])
def post_event():
    data = json_body()
    user_id, product_id = data.get("user_id"), data.get("product_id")
    if not isinstance(user_id, str) or not isinstance(product_id, str):
        raise BadRequest("user_id와 product_id는 문자열이어야 합니다")
    user = STORE.user(user_id)
    if not user:
        raise BadRequest("먼저 /api/feed 또는 /api/feed/scroll을 user_id와 함께 불러 주십시오")
    item = STORE.item(product_id)
    if not item:
        raise BadRequest("없는 상품입니다")
    event = data.get("event")
    try:
        if event == UNLIKE_EVENT:
            STORE.remove_like(user_id, product_id)   # 찜 해제: 그 상품의 찜 기록을 지워 취향 점수를 되돌린다
        else:
            STORE.add_event(user_id, item, event)    # 같은 상품 찜은 한 번만 저장된다
    except ValueError as e:
        raise BadRequest(str(e))

    # 찜 한 번만·찜 해제·진단 뒤 반응 계산은 저장소가 맡는다 → 저장 뒤 한 번 다시 읽는다
    user = STORE.user(user_id)
    # 지금 체형으로 진단된 뒤의 반응만 본다 (다시 진단하면 예전 찜으로 안내가 뜨지 않게)
    rediag = need_rediagnosis(user["history_since_body"], user["body"])
    return jsonify({
        "pref": user["pref"],
        "need_rediagnosis": rediag,
        "message": REDIAG_MESSAGE if rediag else "",
    })
