# CLAUDE.md — 한양여대 캡스톤 2026-2 (골격 맞춤 추천)

AI 코딩 도구가 이 파일만 읽고 작업을 이어갈 수 있게 정리한 문서다.
작업을 시작하기 전에 끝까지 읽고, 단계를 끝낼 때마다 **9. 진행 체크리스트**를 갱신한다.

## 1. 프로젝트 한눈에 보기

사용자가 키·몸무게·설문을 입력하면 두 가지를 해 준다.

1. **가상 피팅**: 옷 치수·소재를 받아 Blender로 S/M/L 아바타에 입혀 보고 실루엣 이미지와 총평을 보여 준다. → **다른 저장소**(`seoyeon7777/hanyangCapstone2026`)에 있다.
2. **골격 맞춤 추천**: 사용자의 골격(스트레이트 S / 웨이브 W / 내추럴 N)에 맞는 옷을 점수로 골라 피드로 보여 준다. → **이 저장소**.

| 파트 | 담당 브랜치 | 파일 |
|---|---|---|
| A 체형 분류 | feature/jihyun | `body_profile.py` (classify), `evaluate.py`, `try_classify.py`, `sample.csv` |
| B 옷 매칭 | feature/yeonoh (10/16 최신, 한때 yeonoh) | `matching.py`(점수·이유·코디), `tagging.py`(태그 붙이기, 10/16 분리), `server.py`(B API), `data/*.json`(가중치·문장·코디 규칙), `tests/`(pytest 240개), `tools/`·`reports/`(실험·근거 문서), `README_B.md`(B 설명) |
| C 추천·홈 피드 | feature/seoyeon | `recommend/` |

세 파트는 feature/integration 브랜치에서 처음 통합했다. 통합 서버는 맨 위 `app.py`다.
**화면은 친구들이 안드로이드 스튜디오(안드로이드 앱)로 만든다.** 앱 프로젝트는 `android/`(Java)에 있다. 화면 대부분은 친구들 몫이고, 홈 피드 서버 연결(아래 4-10)만 C(서연)가 맡았다. 앱 연결법은 `recommend/안드로이드_연결가이드.md`.
C 파트는 원래 hanyangCapstone2026 저장소에서 만들었고, 이 저장소로 복사해 왔다.

## 2. 폴더 구조

```
README.md               저장소 소개
android/                안드로이드 앱 (Android Studio로 이 폴더를 연다. 친구들 담당)
requirements.txt        flask (API·서버용), psycopg (DB용. 알고리즘과 테스트 대부분은 표준 라이브러리만)
db/                     DB 담당: db.sql (PostgreSQL 표 32개, Supabase에 그대로 실행), README.md (표 설명)
database_url.txt        (깃에 없음) DB 접속 주소 한 줄. 있으면 서버가 Supabase를 쓴다
app.py                  ★ 통합 서버 (B server.create_app + C feed_bp). python app.py → 0.0.0.0:5000 (에뮬레이터 10.0.2.2, 폰은 PC IP)
                        모든 오류를 JSON {"ok": false, "error"}로. HOST·PORT·FLASK_DEBUG 환경변수
body_profile.py …       A 파트
matching.py, server.py, data/   B 파트 (B의 data/는 recommend/data/와 다른 폴더)
recommend/              ★ C 파트 (추천 피드) — 이 폴더에서 작업
  rec_config.py         비중·태그 표 등 숫자 모음. 숫자는 여기서만 바꾼다
  matching_b.py         B 파트 연결: C 약속 모양(match_score, outfit_bonus)으로 B를 감싼다. from_profile/to_profile로 A↔C 이름 변환
  fake_matching.py      임시 매칭 (match_score, outfit_bonus, classify_kind). 이제 test_feed.py 손계산 테스트에서만 쓴다
  feed.py               C 파트 본체 (final_score, score_all, rank, feed_order, home_feed, outfits, reason, update_pref, need_rediagnosis)
  feed_api.py           7·8단계 API (Flask Blueprint)
  store.py              11단계 저장소: DB 주소가 있으면 PgStore(PostgreSQL), 없으면 MemoryStore(items.json + 메모리)
  seed_db.py            시연 상품 30개를 DB에 넣는 스크립트 (여러 번 실행해도 됨)
  DB_연결가이드.md       Supabase 만들기 → 주소 넣기 → 확인 (팀원용)
  templates/feed_demo.html  8단계 연습용 무한 스크롤 화면 (/feed-demo). 팀 공용 templates/와 분리
  안드로이드_연결가이드.md  앱 담당용: 서버 주소, 요청·응답 모양, Kotlin(Retrofit) 무한 스크롤·토글·찜 예시
  홈화면_연결가이드.md   웹(JavaScript) 버전 사용법 — 연습 화면용
  test_feed.py          C 로직 정답 테스트 (임시 매칭 + items_fake.json, 표준 라이브러리만)
  test_integration.py   A+B+C 연결 테스트 (표준 라이브러리만)
  test_api.py           API 테스트 (Flask 필요, 맨 위 app.py를 불러옴. 항상 메모리 저장소)
  test_db.py            DB 저장소 테스트 (로컬 PostgreSQL에 임시 DB를 만들어 확인. TEST_DATABASE_URL 없으면 건너뜀)
  data/items.json       시연용 가짜 상품 30개 — B 태그 이름(fit:slim, sil:IH …)
  data/items_fake.json  같은 30개의 옛 태그 버전 — test_feed.py 전용
```

주의: 설정 파일 이름은 `rec_config.py`다. 원래 저장소에서는 `.gitignore`가 `config.py`를 막고 Blender 쪽 `config.py`와 import가 겹쳐서 이렇게 정했다. 나중에 가상 피팅 서버와 합칠 수 있으니 `config.py`로 바꾸지 말 것.

## 3. 팀 약속 (함수 모양 — 바꾸지 말 것)

전체 흐름: 입력 → ① 체형 분류(A) → ② 옷 속성 태그 → ③ 체형 적합도(B) → ④ 최종 순위(C) → ⑤ 코디 조합(C) → ⑥ 추천 이유·학습(C)

### A 파트 출력 = body (체형 분류 결과)
```python
body = {
    "ratio":   {"S": 0.62, "W": 0.25, "N": 0.13},  # 합 1.0
    "kind":    "single",                            # 1·2위 격차 ≥ 0.10 → single, 아니면 mixed
    "primary": "S",                                 # 1위 타입
}
```
A 파트 계산 규칙 (참고): 아바타 점수표는 타입마다 최대점이 다르다(S 7 / W 9 / N 6).
원점수를 그대로 합치면 W가 항상 유리하므로, **타입별 최대점으로 나눈 뒤 세 타입 합이 1이 되게 비율로 바꾸고**,
그다음 `설문 비율 0.6 + 아바타 비율 0.4`로 합친다. 그래야 격차 10%p 규칙이 맞게 계산된다.

### B 파트 함수 = match_score(body, item)
```python
match_score(body, item) -> {
    "score": 0.0~1.0,        # 체형 적합도
    "excluded": bool,        # 단일형 + 1위 타입 피해야 할 태그 있음 → True
    "good_tags": [...],      # 1위 타입 기준 어울림 태그
    "avoid_tags": [...],     # 1위 타입 기준 피해야 함 태그
}
```
**실제 연결 (통합 후)**: B의 `matching.py`는 이름이 다르다(`match_item(item, profile, rules)` → `body_fit`, `reasons` …).
그래서 `recommend/matching_b.py`가 위 모양으로 바꿔 준다. `feed.py`는 `from matching_b import match_score, outfit_bonus` 한 줄로 B를 쓴다.
- score = B의 body_fit, excluded = B가 None을 주면 True
- good_tags/avoid_tags = 1위 타입 가중치(B의 data/tag_weight.json)가 양수/음수인 태그. good_tags는 가중치 큰 순
- 추가 키 `reasons` = B가 만든 추천 이유 문장 목록
- `outfit_bonus(body, top_tags, bottom_tags)` = B의 balance_adjustment (data/balance.json)
- A의 classify() 결과(ratios, is_mixed)는 B의 profile과 같은 모양이다. C의 body(ratio, kind)와는 `from_profile`/`to_profile`로 바꾼다
- B 설정 `exclude_no_info: true` (10/16 추가): 가중치표 태그가 하나도 없고 핏 표기도 못 읽은 상품은 추천에서 빠진다 (C에서는 excluded). 시연 상품 30개는 모두 태그가 있어 영향 없음
- B 설정(data/config.json)이 지금 `avoid_mode: penalty`라서 **제외되는 옷이 없다**(피해야 할 옷은 점수만 낮아짐).
  제외하려면 `avoid_mode: "exclude"`와 함께 **`avoid_threshold`를 -1로** 바꿔야 한다 (가중치 최솟값이 -1이라 지금 기준 -3으로는 아무것도 제외 안 됨 — `matching.validate_rules`가 경고함). 그러면 C도 자동으로 따른다

### item (상품) 형식
```json
{"product_id": "t01", "product_name": "칼라 셔츠", "clothing_type": "top|outer|pants|skirt|dress",
 "tags": ["fit:slim", "mat:cotton"],
 "seasons": ["spring", "fall"], "popularity": 0.8}
```

## 4. C 파트 알고리즘 명세

### 4-1. 체형 적합도 — B 파트가 계산 (아래는 test_feed.py용 임시 매칭 규칙)
- 실제 계산: B의 body_fit = Σ 태그 Σ 타입 비율 × 가중치 / 태그 수 → 0~1로 변환, 태그가 적으면 중립 쪽으로 당김 (matching.py 참고)
- 임시 매칭 규칙:
- 태그 점수: 골격별로 어울림 태그 +2, 피해야 함 태그 −3 (`rec_config.STYLE_TAGS`)
- 가중합 = Σ ratio[t] × 태그점수[t]
- body = clamp(0.5 + 가중합 / 16, 0, 1)
- 단일형이면 1위 타입의 피해야 함 태그가 하나라도 있는 옷은 **제외**. 혼합형이면 제외하지 않고 가중합으로 점수만 깎인다.

### 4-2. 최종 점수 `final_score` (2단계, 완료)
- 최종 = 0.60 × 체형 + 0.25 × 취향 + 0.15 × 트렌드
- 취향 = 아이템 태그 중 pref(태그→−1~1)에 있는 값들의 평균을 0.5 + 평균/2로 변환. 기록이 없으면 0.5
- 트렌드 = 0.5 × (지금 계절이면 1 아니면 0) + 0.5 × popularity
- 제외된 옷은 score 0.0, excluded True

### 4-3. 정렬 + 다양성 `rank(scored, top_n=10)` (3단계, 완료)
- 입력은 score_all() 결과, 반환은 상위 top_n개 목록
- 제외된 옷을 빼고 score 내림차순
- 같은 종류(clothing_type을 `rec_config.OUTFIT_GROUP`으로 묶은 값: 바지·치마는 하의 하나)가 3개 연속으로 나오지 않게 한다 (연속 최대 2개). 바꿀 후보가 없으면 그대로 둔다
- 상위 top_n 안에서 같은 대표 태그(good_tags 첫 번째)는 최대 3개. 넘는 옷은 상위권에서 빠진다. good_tags가 비면 제한 없음
- 방법: 점수순 후보에서 두 규칙을 지키는 가장 높은 옷을 하나씩 고른다. 둘 다 지키는 옷이 없으면 종류 연속 규칙만 포기
- 점수가 같으면 product_id 오름차순 (결과가 항상 같아야 테스트할 수 있다)

### 4-4. 홈 섹션 `home_feed(body, items, pref=None, season="fall")` (4단계, 완료)
- 섹션 순서: "오늘의 추천" → "상의" → "하의" → "아우터" → "원피스" → "추천 코디"
- "오늘의 추천": rank 상위 10개
- 카테고리별 상위 4개: 제외 빼고 점수순(다양성 규칙 없음)
- "추천 코디": outfits 상위 3세트. 이 섹션의 items는 옷이 아니라 코디 세트 `{"top", "bottom", "score", "bonus"}`
- 반환: `{"sections": [{"title": str, "items": [...]}, ...]}`

### 4-5. 코디 조합 `outfits(body, items, pref=None, season="fall", top_n=3)` (5단계, 완료)
- 제외되지 않은 상의 × 하의 모든 조합. 점수 = (상의 + 하의) / 2 + 보너스
- 보너스 +0.10 (1위 타입 기준, 둘 다 만족할 때):
  - S: 상의 collar 또는 slim_fit + 하의 straight_leg·center_press·h_line 중 하나
  - W: 상의 cropped + 하의 high_waist
  - N: 상의 oversized·boxy·loose_fit 중 하나 + 하의 wide
- 규칙 판단은 각 옷의 good_tags(1위 타입 기준)로 한다
- 같은 상의는 결과에 최대 1번만 (하의는 겹칠 수 있음). 동점이면 (상의 id, 하의 id) 순
- 반환: `[{"top": 결과, "bottom": 결과, "score": float, "bonus": float}, ...]`

### 4-6. 추천 이유 + 피드백 학습 (6단계, 완료)
- `reason(r)`: good_tags 앞 2개를 한국어 문장으로. 예: "칼라가 목선을 세워 주고, 몸에 맞는 핏이 라인을 정돈해 줍니다." (태그→문장 표는 rec_config.REASON_TEXT, 어울림 태그 전부 있음). good_tags가 없으면 기본 문장, 제외된 옷은 제외 문장
- `update_pref(pref, item, event)`: 아이템 태그마다 click +0.05, like +0.10, purchase +0.20, return −0.20 더하고 −1~1로 자른다. 새 dict를 돌려주고 원본은 안 바꾼다. 모르는 event는 ValueError
- `pref_from_history(history)`: 사용자 취향 = **최근 반응 PREF_WINDOW(50)개**만 차례로 update_pref에 넣은 값. 메모리·DB 저장소 둘 다 이걸로 계산한다 (예전 관심이 영원히 남아 추천이 한쪽에 고정되던 문제 수정)
- `need_rediagnosis(history, body)`: 최근 긍정 반응(like·purchase) 20개 중 1위 타입 피해야 함 태그가 붙은 옷이 50% 이상이면 True → "체형을 다시 진단해 보시겠습니까?" 안내
  - history 형식: `[{"item": 상품, "event": "like"}, ...]` (오래된 것 → 최근 순)
  - 추가 규칙: 긍정 반응이 10개(REDIAG_MIN_EVENTS) 미만이면 판단하지 않고 False (찜 1~2개로 안내가 뜨는 것 방지)
  - API는 **지금 체형으로 진단된 뒤의 반응만** 넘긴다 (`store.user()`의 `history_since_body`). 진단이 바뀌면(비율·1위·설문 답) 예전 찜으로는 안내가 안 뜬다. 같은 답을 다시 보내는 것(스크롤마다)은 재진단이 아니다. 취향 학습(pref)은 전체 기록을 그대로 쓴다
- 찜은 상품마다 한 번만 센다 (같은 상품 like는 저장 안 함). 하트를 끄면 앱이 `unlike`(rec_config.UNLIKE_EVENT)를 보내고 서버는 그 상품의 like 기록을 지운다 → 취향 점수가 찜 전으로 돌아간다. DB user_events의 event 종류(click·like·purchase·return)는 그대로 (`store.remove_like`)

### 4-7. API (7단계, 완료) — `recommend/feed_api.py`
- `GET /api/feed?user_id=u1&S=0.6&W=0.3&N=0.1&season=fall` 또는 `POST /api/feed` `{"user_id", "body": {"ratio": {...}}, "season"}`
  - 비율 합이 1이 아니면 1로 맞추고, kind·primary는 classify_kind로 계산
  - season을 안 보내면 오늘 날짜의 계절. user_id가 있으면 저장된 pref를 쓰고, 비율을 안 보내면 저장된 체형을 재사용
  - 응답: `{"body", "season", "sections"}`. 모든 옷(코디의 top·bottom 포함)에 `reason` 추가
- `POST /api/feed/event` `{"user_id", "product_id", "event"}` → `{"pref", "need_rediagnosis", "message"}` (event: click·like·unlike·purchase·return)
- 잘못된 입력은 400 + `{"ok": false, "error": 한국어 메시지}` (B와 같은 모양). 본문이 JSON 객체가 아니거나, body·answers·measurements·user_id·product_id 모양이 틀려도 400 (500이 나지 않게 막음)
- app.py가 404·405·예상 못 한 500도 JSON으로 돌려준다 (안드로이드 앱이 HTML 오류 화면을 받지 않게)
- GET에서 S·W·N 중 빠진 값은 0 (POST와 같음)
- 사용자 데이터(USERS)는 서버 메모리에만 저장 → 서버를 끄면 사라짐 (시연용. 실제 서비스는 DB 필요)
- 맨 위 `app.py`가 B의 create_app()에 feed_bp를 등록한다 (B와 C의 API가 한 서버에서 돈다)
- `POST /api/feed`는 체형을 세 가지로 받는다: `answers`(+`measurements`) → A의 classify로 진단 / `profile`(A 결과) / `body.ratio`
  - A의 InputError(설문 빠짐 등)는 400과 A의 오류 문장으로 돌려준다
- 가상 피팅 서버(hanyangCapstone2026의 app.py)에 붙일 때: app.py에서 recommend 폴더를 sys.path에 넣고 `from feed_api import feed_bp` → `app.register_blueprint(feed_bp)`. 원래 저장소의 작업 브랜치 `claude/skeleton-type-style-guide-q1kpfc`에 이렇게 붙인 예가 있다

### 4-8. 홈 화면 무한 스크롤 (8단계, 완료)
- 요구사항: 홈 화면(친구들이 만드는 중, 아직 저장소에 없음)에서 스크롤하면 알고리즘 순서대로 상품이 계속 나와야 한다
- `feed_order(scored, page_size=10)`: 제외 안 된 옷 전체를 순서대로. rank와 같은 규칙을 10개 묶음마다 적용
  - 같은 종류 연속 최대 2개는 전체에 걸쳐 적용, 대표 태그 최대 3개는 묶음마다 다시 셈
  - 태그 제한에 걸린 옷은 버리지 않고 다음 묶음으로 미룸. 미룰 곳이 없으면 그냥 보여 줌
  - 첫 묶음 = rank(scored) = "오늘의 추천"
  - rank와 feed_order는 내부 함수 `_pick_in_order`를 같이 쓴다
- `GET/POST /api/feed/scroll` (`/api/feed`와 같은 체형·user_id 입력 + `page`(0~), `size`(1~50, 기본 10), `shown`(선택))
  - 다양성 묶음은 size와 상관없이 항상 10개(SCROLL_PAGE_SIZE). size는 한 번에 보낼 개수만 정한다 → 몇 개씩 받든 이어 붙인 순서가 같다
  - `shown` = 앱이 이미 보여 준 product_id 순서(최대 SCROLL_MAX_SHOWN). 주면 `feed_order(scored, shown=...)`가 그 옷들을 그대로 맨 앞에 두고(다양성 개수도 이어서 셈) 나머지를 고르고, 응답은 그 다음 size개. page는 순서에 안 쓴다
    - 이유: page만 쓰면 스크롤 사이에 클릭·찜으로 취향이 바뀔 때 순서가 바뀌어, 이미 본 상품이 또 나오거나 못 본 상품이 빠졌다 (가상 사용자 40명 중 29~34명). shown을 쓰면 0명
    - 앱(`RecommendApi.loadFeed`)은 홈에 있는 서버 상품 id를 항상 shown으로 보낸다. 스크롤 도중 실패하면 멈추지 않고 5초 뒤 다시 시도(안내 토스트는 한 번만)
  → `{"body", "season", "page", "size", "total", "has_more", "items"}` (items에 reason 포함)
- `/feed-demo`: 연습 화면. 친구들 홈 화면이 오면 그 화면에서 `/api/feed/scroll`을 부르게 연결하고, 연습 화면은 지워도 된다

### 4-9. 홈 화면 토글 ON/OFF (9단계, 완료)
- 요구사항: 홈 화면 토글을 켜면 골격 맞춤 추천, 끄면 일반 쇼핑몰 방식(인기·사용자가 자주 누른 것) 추천
- `mode` = `"body"`(ON, 기본) | `"general"`(OFF) — `rec_config.MODES`
- `general_score(item, pref, season)`: 체형을 안 본다. 점수 = 인기 0.5 + 취향(pref_score) 0.3 + 계절 0.2
  - final_score와 같은 모양(body는 None, excluded False, good_tags 빈 목록)이라 rank·feed_order를 그대로 쓴다
  - 이유 문장: 취향 ≥ 0.65(GENERAL_PREF_MIN, 찜 3번·클릭 6번쯤. 0.55일 때는 찜 1번에도 붙었음) → "자주 본 스타일과 비슷합니다", 인기 ≥ 0.75 → "요즘 많이 찾는 인기 상품입니다", 제철 → "지금 계절에 입기 좋습니다" (앞에서 2개)
- `score_by_mode(mode, body, items, pref, season)`: 토글에 맞는 점수 목록. home_feed·outfits에 `mode` 인자 추가 (OFF면 코디 보정 0)
- 취향(pref)과 반응 기록은 두 모드가 같이 쓴다. need_rediagnosis는 body가 None이면 False
- API: `/api/feed`, `/api/feed/scroll`에 `mode` 추가, 응답에 `"mode"`. `mode=general`이면 체형 없이도 된다 (`mode=body`는 여전히 체형 필요 → 400)
- `/feed-demo`에 토글 스위치

### 4-10. 안드로이드 앱 홈 연결 (10단계)
- `android/app/src/main/java/com/example/capstone/data/RecommendApi.java`: `BASE_URL`(= `BuildConfig.RECOMMEND_BASE_URL`. `android/local.properties`의 `recommend.baseUrl`, 없으면 에뮬레이터 `http://10.0.2.2:5000`. 폰은 PC IP를 넣고 다시 빌드), `loadFeed(context, mode, page, shown, callback)` → `POST /api/feed/scroll` (shown = 홈에 이미 있는 서버 상품 id), `sendEvent(context, product, event)` → `POST /api/feed/event`
  - 외부 라이브러리 없이 `HttpURLConnection` + `org.json`. 백그라운드 스레드에서 보내고 결과는 메인 스레드
  - user_id = 로그인 계정마다 만든 `app-<UUID>` (SharedPreferences "recommend"). 최근 설문·user_id·찜은 `data/AccountPrefs`가 `키@계정`(계정 = `BodyProfileStore.accountKey`, 비로그인은 guest)으로 나눠 저장한다. 예전 기기 단위 값은 처음 연 계정으로 한 번 옮기고, 로그인하면 guest 기록이 비어 있는 계정으로 넘어가며, 이메일·전화번호를 바꾸면 같이 옮긴다
  - 설문 답(`BodyTypeActivity.lastSurveyAnswers`)을 매 요청에 `answers`로 같이 보냄 → 서버를 다시 켜도 진단이 바로 됨
- `MainActivity` 홈: DummyData 대신 서버 순서. 바닥 600dp 전에 다음 묶음, 토글 `switchBodyMode`(ON body / OFF general), 제목 "○○ 체형 맞춤 추천"
  - 토글 ON인데 400(진단 없음) → 안내 후 OFF로 바꿔 다시 부름. 서버 연결 실패 → DummyData를 보여 줌
  - 설문을 새로 하고 돌아오면(`lastSurveyTime` 변화) 다시 부름
- `ProductAdapter`: 서버 상품 클릭 → click, 찜 → like, 찜 해제 → unlike. 카드에 추천 이유(`textReason`), 가격 0이면 숨김
- 요청 줄: 홈 불러오기(`FEED_IO`)와 클릭·찜 기록(`EVENT_IO`, 3초 제한)을 다른 스레드로 보낸다. 서버에 연결하지 못하면 30초 동안 기록을 보내지 않는다 (`RecommendTiming.isOffline`)
- 재진단 안내 토스트는 한 번 보이면 3일 동안 다시 안 띄운다. 그 사이 설문을 다시 하면 다시 띄울 수 있다 (`RecommendTiming.shouldShowRediagNotice`, SharedPreferences `rediag_notice_shown_at`). 단위 테스트 `RecommendTimingTest`
- 구매·반품: 주문 완료(`OrderActivity`) → `RecommendApi.recordPurchase(context, orderNo, serverIds)`(**이번에 주문한** 서버 상품마다 purchase, 주문번호별 상품 id를 기기에 저장), 반품 신청(`OrderListActivity`) → `recordReturn`(그 주문 상품마다 return)
- 서버 상품을 다시 받을 때마다 이름·브랜드·가격을 새 값으로 바꾼다 (`Product.updateServerDetails`). 찜·장바구니 상태는 유지, 찜한 상품은 찜 탭용 저장 정보도 갱신
- `Product`: `serverId`·`reason` 추가 (서버 상품은 id −1)
- 찜(서버 상품): `RecommendApi.saveLike` — 찜 상태를 계정별(SharedPreferences "recommend"의 `liked_products@계정`)로 저장 + 찜할 때 like 전송. 서버 상품 Product는 product_id마다 하나만 만들어 다시 불러와도 하트 유지
  - 찜 탭(`WishActivity`)은 DummyData + `RecommendApi.likedServerProducts`를 보여 줌. 상세 화면은 `server_product_id`로 서버 상품을 찾아 하트만 동작 (옵션·장바구니는 아직 DummyData 상품만)
- 확인: 여기서는 Android SDK를 받을 수 없어 androidx 대체 클래스로 javac 컴파일 검사 + 같은 요청을 curl로 서버에 보내 응답 확인까지만 했다. 실제 실행은 Android Studio에서 확인할 것

### 4-11. DB 저장 (Supabase, 11단계)
- 팀 결정: DB는 Supabase(무료 PostgreSQL). 표는 DB 담당의 `db/db.sql` 그대로. 연결 방법은 `recommend/DB_연결가이드.md`
- `store.make_store()`: `DATABASE_URL` 환경 변수 → 맨 위 `database_url.txt` 순으로 주소를 찾고, 없으면 MemoryStore (지금까지와 같음)
- 함수: `items()`, `item(id)`, `user(id)` → `{"body","answers","pref","history"}` 또는 None, `ensure_user`, `save_body(id, body, answers)`, `add_event(id, item, event)`
- PgStore
  - 상품: products + categories + product_tags (+ brands) 조인. 판매중·삭제 안 됨·태그 있음·`clothing_type`이 OUTFIT_GROUP에 있는 것(jumpsuit 제외). `DB_ITEMS_CACHE_SECONDS`(60초) 캐시
  - 앱 user_id(`app-…`)가 처음 오면 users 행을 만든다 (이름 `DB_DEMO_USER_NAME`, 비밀번호 빈칸, role user)
  - 체형: body_profiles. 비율·답이 같으면 새 행 안 만듦(앱이 스크롤마다 같은 답을 보냄), 바뀌면 이전 행 is_current=false. confidence·is_mixed는 A의 MIX_GAP 기준(db.sql 제약과 같음)
  - 반응: user_events에 쌓기만. pref는 저장하지 않고 기록을 pref_from_history(최근 50개)로 다시 계산 → 메모리 저장소와 결과가 같다
  - 연결 실패 → StoreError → API 503 `{"ok": false, "error": "DB에 잠시 연결할 수 없습니다. 잠시 후 다시 시도해 주십시오"}` (자세한 원인은 서버 로그에만). psycopg는 `prepare_threshold=None`(Supabase 풀러 대응)
  - 연결 풀: 연결을 최대 `DB_POOL_SIZE`(4)개 열어 두고 요청마다 빌려 씀 (예전에는 하나를 모두가 차례로 써서 동시 6명이면 3.4초 → 지금 0.3초, 왕복 80ms 가정). 끊긴 연결은 버리고 새 연결로 한 번 다시
  - DB 왕복 줄이기: 읽기는 트랜잭션 없이, 사용자+현재 체형은 한 쿼리. API는 체형이 바뀌었을 때만 save_body하고 저장 뒤 사용자를 다시 읽지 않는다(event도 응답 pref를 직접 계산) → 스크롤 13번 → 2번, 찜 13번 → 3번 (PostgreSQL 로그로 셈)
- 응답 상품에 DB의 `price`, `brand`, `image_url`과 모든 상품의 `seasons`·`description`을 더해 보낸다 (`feed_api.for_screen`). feed.py 결과 모양은 그대로
  - `description`(11/25)은 상품 상세에 보여 줄 설명문이다. 점수 계산에는 쓰지 않는다. 시연 상품 30개는 `items.json`에 가짜 설명이 있고, DB에는 `seed_db.py`를 다시 실행해야 들어간다. 앱은 상품 상세의 "상품 정보" 아래에 보여 주고, 값이 없으면(내장 상품) 그 칸을 숨긴다 (`Product.getDescription`)
  - `seasons`는 11/03 추가: 앱 카테고리 화면의 계절 필터가 상품의 seasons로 거르는데, 서버가 안 보내서 계절을 고르면 서버 상품이 전부 사라졌다 (`test_items_carry_seasons_for_app_filter`)
- 앱(RecommendApi.toProduct)은 응답의 price·brand를 카드에 쓴다 (없으면 가격 숨김·브랜드 자리에 종류). image_url은 아직 안 씀 (사진 불러오기 라이브러리 필요)

### 4-33. 시연 상품은 저장소 밖 상품 파일로 (11/25)
- 팀원 결정(연오): 시연용이라 ETRI 상품 300개는 Supabase 대신 **저장소 밖 JSON 파일**로 넣는다. DB 코드는 그대로 두었고 `database_url.txt`가 있으면 DB가 우선
- `ITEMS_FILE` 환경 변수 → 맨 위 `items_file.txt`(깃 제외)의 경로 → 없으면 `items.json`(시연 30개). 적어 둔 파일이 없으면 서버가 오류를 낸다. 테스트(`test_api.py`)는 항상 `items.json`
- 파일 모양: `{"image_dir": 사진 폴더(파일 기준 상대 경로 가능), "items": [상품 + price·brand·description·is_new·image_file]}`. 만드는 법은 `tools/build_demo_items.py`와 `recommend/data/README.md` "상품 파일로 넣기". 결과 파일은 저장소에 넣지 않는다(스크립트가 저장소 안 경로를 거부)
- 사진: `GET /product-images/<이름>`이 상품 파일에 적힌 사진만 원본 그대로 보내고, 응답의 `image_url`은 앱이 접속한 주소로 만든다. 응답에 `is_new`도 싣는다(앱 신상 표시는 아직)
- 태그: `tools/etri_tagging.py`가 부위를 꾸미는 모양 낱말("일자형 소매", "와이드 커프스")을 지우고 띄어 쓴 키워드("A 라인", "하이 웨이스트")를 붙인 뒤 `tagging.py`에 넣는다. `tagging.py`·`data/*.json`은 바꾸지 않음. 전후 수치는 README 4-1
- 상품명: 비우면 "색 + 무늬 + 세부 종류"(`etri_describe.product_name`)
- 데님(`etri_describe.is_denim`: 소재 줄이나 자기 옷 이름 줄에 데님. 코디 설명·장식은 제외): 파란 데님 바지는 "청바지", 다른 색은 "그레이 데님 바지", 파란 데님 상의·치마 등은 "데님 셔츠"
- 설명·상품명의 일본식 표현은 우리말로(`etri_describe.PLAIN_WORDS`: 소라색→하늘색, 시보리→고무단, 카라→칼라). 색 이름 "스카이블루"도 하늘색으로 통일
- 신상: 서버 상품은 `is_new`를 따른다(`Product.isNewArrival`, `DummyData.isNew`). NEW 표시·신상 탭·카테고리 최신순·신상품 쿠폰에 같이 적용. 메인 신상 탭은 서버 신상(카탈로그 순서) 다음에 내장 신상
- 베스트: 바꾸지 않음(general 순서). 같은 종류 연속 제한 때문에 인기도 순과 몇 자리 다를 수 있다
- 장바구니에도 상품 사진을 보여 준다. 주문 화면들은 원래 사진 칸이 없다
- 옵션 색상: 상품에 `colors`가 있으면 그것만(**임시:** ETRI 상품은 사진 속 색 + 블랙·화이트·그레이·네이비 중에서 4가지. `build_demo_items.demo_colors`. 실제 판매 색이 아니고 사진은 바뀌지 않음), 빈 목록이면 색상 칸을 숨기고 사이즈만, `colors`가 없는 상품(내장·시연 30개·DB)은 공통 4색. 틀린 색은 목록 CSV의 `colors` 열로 고친다
- 앱 상품 카드·상세 사진은 `centerCrop` → `fitCenter` (ETRI 이용 조건: 사진을 자르거나 편집하지 않는다)
- 출처 문구(`data/DataCredit.ETRI`, README 2장 문장): 공지사항 맨 위 "상품 이미지와 정보의 출처" + 상품 상세 맨 아래. 상세는 상품 파일의 `data_source`가 `etri`인 상품에만 (내장 상품·시연 30개에는 안 붙임)

### 4-34. 상품 300개 시험과 홈 화면 수정 (11/25)
- 후보에서 임시 300개(체형별 100개)를 저장소 밖에 만들어 시험. 서버: 모드·체형별로 300개 스크롤이 겹침·빠짐 없음, 요청당 10ms 안쪽, 상위 20개 겹침 S·W 3 / S·N 2 / W·N 0
- **수정 1 (앱 종료)**: 홈 요청을 기다리는 동안 다른 탭으로 가면, 늦게 온 응답이 바뀐 목록에 추가를 알려 `IndexOutOfBoundsException: Inconsistency detected`로 꺼졌다(11-16 종료 기록과 같은 오류). `updateProducts`가 홈을 벗어날 때 `homeRequestId++`. 응답을 6초 늦춘 서버로 재현 → 수정 후 3번 모두 정상
- **수정 2 (홈 스크롤 걸림)**: 바닥 근처에서 상품이 붙으면 아래로 스크롤이 안 됐다(위로 올렸다 내리면 풀림). `homeScrollView`의 `overScrollMode="never"`. 에뮬레이터에서 반응 없는 스와이프 34/40 → 2/40, 300개 끝까지 도달. 실제 폰에서는 확인하지 않았다(에뮬레이터는 화면 갱신이 멈추는 모습도 있었다)
- 남은 점: 홈·신상·베스트는 불러온 카드를 모두 들고 있다(300개에서 메모리 약 190~300MB, 시험 중 종료는 없었음). 탭을 눌렀을 때 화면이 멈추는 시간은 재지 못했다
- **팀 결정 필요 (C)**: `MAX_SAME_REP_TAG = 3`이면 좋은 상품이 대표 태그 2~3개에 몰려, 첫 10개 중 점수 0.6 이상이 S 6 / W 8 / N 9개뿐이고 나머지는 약한 상품이 채운다. 5로 계산하면 셋 다 10개. 값은 바꾸지 않았다(정답 테스트가 3 기준)

### 4-35. 태그 규칙 ①~③, 직접 모은 상품용 도구, 사진 표시, 옷 치수표 (11/26)
- ETRI 전처리(`tools/etri_tagging.py`)에 규칙 ①~③ 적용 (README_B의 수치와 일치)
- 직접 모은 상품(ETRI 아님)용 도구: `tools/team_tagging.py`(상품명+핏 태깅) + `tools/build_team_items.py`(상품 파일 만들기). 사람이 정한 체형 분류·추천 이유 열은 읽지 않는다. 선택 인자인 이름 수정 목록으로 상품명을 고칠 수 있다. 출력에 `data_source`가 없어 ETRI 출처가 붙지 않는다. **이런 상품의 파일·사진·상품별 내용(상품명·번호·설명·분석)은 저장소와 커밋에 넣지 않는다**
- 원본에 브랜드가 없으면 지어낸 이름(`build_team_items.BRANDS`, 영어 8개·한글 4개)을 나눠 넣는다. 웹 검색만 했고 상표 조회는 안 함
- `tagging.py` 오류 수정: "민소매·반소매·7부 소매 + 루즈핏"의 오버핏이 지워지던 것
- 옷 치수표: 상품 파일의 `size_table`(`{"sizes", "rows":[{"name","values"}]}`, 순서를 지키려고 목록)을 서버(`DISPLAY_KEYS`)가 내려주면 상품 상세의 "상품 정보" 아래에 표로 보여 준다. 화면에 "시연용 가상 치수예요. 사이즈 추천에는 반영되지 않아요."를 함께 보여 주고, **태그·점수·사이즈 추천(몸 치수 KS 기준)에는 쓰지 않는다.** 모든 사이즈가 0인 항목(민소매의 소매길이)은 표에서 뺀다
- 사진 표시(위 4-33의 fitCenter를 바꿈): 목록 카드·장바구니는 `centerCrop`으로 칸을 꽉 채움(원본 파일은 그대로, 화면에서만 가려짐), 상품 상세는 `ProductImages.bindWhole`로 사진 전체를 화면 폭에 맞추고 칸 높이를 비율대로. `data_source`가 `etri`인 상품은 목록에서도 `fitCenter`
- 많은 카드가 한 번에 사진을 요청해 2·3열 전환 뒤 빈칸이 1분 넘게 남던 문제: 사라졌거나 다른 상품에 쓰이는 칸의 대기 요청은 건너뜀 (`onViewRecycled` → `ProductImages.cancel`)
- 카드 결제·사진 체형 분석·한글 검색어 입력·실제 휴대폰은 이 변경 뒤에 확인하지 않음

- 홈 배너: `ui/HomeBanner` 3장(아우터 목록·신상 탭·상의 니트 목록으로 이동), 4초마다 전환. 상품 파일에 `banner`(outer·new·knit)가 있으면 그 상품 사진을 쓴다(`build_team_items.py`의 다섯 번째 인자 배너.csv, 저장소 밖). 사진은 앱에 넣지 않고 서버 상품 목록에서 조건에 맞는 것을 골라 확대해 채운 뒤 글자를 얹는다(`ProductImages.fill`). `data_source`가 `etri`인 상품은 이용 조건(자르기·편집 금지) 때문에 배너에 쓰지 않는다(그때는 진한 배경과 글자만). 없는 할인·행사는 적지 않는다

- 주문 목록·주문 상세·취소/반품 신청·리뷰 작성 카드에 상품 사진(`mypage/OrderPhoto`): 사진 주소는 저장하지 않고 주문의 서버 상품 번호로 지금 상품 목록에서 찾는다. 서버 목록이 없으면 글자 칸. 리뷰 작성 카드는 화면으로 확인하지 않음

- **키·몸무게·나이는 따로 저장하지 않는다** (아래 4-26·4-29의 계정별 저장·입력창 미리 채우기·설문 카드에 키 복사는 이 항목으로 바뀜). `BodyInput`은 사진 분석 동안만 메모리에 두고 체형을 저장하면 지운다. 입력창은 항상 빈칸. 앱을 켤 때 예전에 저장한 값과 설문 키를 지운다(`purgeStored`). 키·몸무게는 저장한 측정 카드에만 남고, 사이즈 추천은 카드에 저장된 치수를 그대로 쓴다(설문만 한 계정에는 추천 사이즈가 안 나온다). 설문 카드에는 키를 표시하지 않는다

### 4-36. 앱 기본 상품 40개 삭제 (11/26)
- `DummyData`의 내장 상품(사진 없음)을 지움. 앱의 상품 목록은 추천 서버에서 받은 것만 (클래스 이름은 그대로). 신상은 서버 `is_new`만. 아래 4-10·4-14·4-17·4-33의 "DummyData·내장 상품" 설명은 이 항목으로 바뀜
- 서버에 연결하지 못하면 홈에 연결 실패 안내와 "다시 시도" (토글은 끄지 않음)
- 예전 장바구니에 남은 삭제 상품은 저장한 이름·가격으로 보이고, 누르면 "상품 정보를 찾을 수 없어요" 뒤 상세를 닫음 (이 동작은 화면으로 확인하지 않음)

### 4-11. 안드로이드 카메라·치수 변경 (10/21)
- 관절 인식: ML Kit Pose → **MediaPipe Pose Landmarker** (`android/.../camera/MediaPipePoseDetector.java`, 모델 `assets/models/pose_landmarker_full.task` 약 9MB는 저장소에 포함). `camera/Pose`·`PoseLandmark`는 ML Kit와 같은 이름·번호(33개)라 치수 계산 코드는 그대로다. 윤곽 분리(selfie segmentation)는 ML Kit 유지
  - MediaPipe의 회전 옵션은 ML Kit와 방향이 반대라 **비트맵을 직접 돌려서** 넘긴다 (안 그러면 골격이 누워서 나옴)
  - 신뢰도는 `presence`를 쓴다 (`visibility`는 옷·가림으로 낮게 나와 기존 기준 0.4~0.5로 거르면 대부분 탈락)
- MediaPipe는 `tasks-vision:0.10.33`. 0.10.21은 x86_64 라이브러리가 없고 16KB 페이지 기기에서 `program alignment (4096) cannot be smaller than system page size` 로 앱이 꺼졌다 (에뮬레이터에서 카메라 화면을 열면 홈으로 튕김). 0.10.33은 둘 다 해결
- **카메라 보조 지표 (논문 기준)**: 박선미·정은영(2024) 「신체 유형별 골격진단 요소의 정량화 연구」(여성 20~60대, 사이즈코리아 8차) Table 6의 두 요소만 쓴다. 가슴두께(cm, 옆면 두께=측정선 조정 화면의 "두께")와 어깨 경사각(도, 정면 윤곽에서 `camera/BodyShapeFeatures`가 추정). 나머지(목길이·목둘레·무릎뼈·쇄골)는 카메라로 못 재서 쓰지 않고, 설문(q2·q3·q4)이 맡는다
  - A: `body_profile.py`의 `chest_depth`·`shoulder_slope`·`age`(선택) 치수 → `score_camera_shape`가 `score_avatar`에 더한다 (`W_CHEST_DEPTH`·`W_SHOULDER_SLOPE` 각 0.5, 논문 구간 중간값 사이를 선형으로 나눔, 나이 없으면 30대). 값이 없거나 범위 밖(가슴두께 10~40cm, 경사각 5~50도)이면 무시 → 키 없을 땐 이전과 결과가 똑같다 (무작위 6000건 비교로 확인). 테스트 `tests/test_a_camera_shape.py`
  - 앱: 측정선 조정에서 가슴두께·어깨 경사각을 같이 구해 프로필 `parts`에 `CHEST_DEPTH`·`SHOULDER_SLOPE`로 저장하고(`MeasurementResultActivity`, 키 이름은 `BodyProfileStore.PART_CHEST_DEPTH`·`PART_SHOULDER_SLOPE`). **10/27 변경: 체형은 설문으로만 진단, 카메라는 치수용**
  - 한계: 두 값 모두 옷·머리카락·자세에 민감한 추정이고, 논문 구간이 실제 진단과 맞는지는 검증된 적 없다. 어깨 경사각은 어깨 끝이 아니라 어깨 관절을 쓰므로 실제보다 작게 나올 수 있다. `sample.csv`에 이 두 값이 없어 정확도 변화는 아직 못 쟀다
- 자동 촬영: 3초 카운트다운 없이 가이드에 맞는 프레임이 0.15초 이어지면 바로 촬영. 측면은 안내창을 닫은 뒤 3초 대기
- `CapstoneApp`이 모든 화면에서 하단 내비게이션 바를 숨긴다
- **3D 아바타 삭제** (정확도 낮음): `AvatarPreviewActivity`, `avatar/` 패키지, `avatar.glb`·morph json, Filament 의존성 제거. 체형은 측정 결과 화면(`MeasurementResultActivity`)에서 바로 저장한다. 3D용으로 만들었던 치수 직접 수정 화면(`BodyEditActivity`)과 개발용 데모 체형(`DemoBodySamples`, `DemoSampleActivity`, 피팅 화면의 데모 버튼)은 더 쓰지 않아 삭제했다. `BodyMeasurementContract`에는 키 전달용 `EXTRA_USER_HEIGHT_CM`만 남았다
- **측정 위치 조정** (`MeasurementAdjustActivity` + `camera/MeasureLineView` + `camera/MeasurementSession`): 정면·측면 촬영 뒤, 사진 위의 가슴·허리·골반 선을 위아래로 끌어 맞추면 폭·두께·둘레가 바로 다시 계산된다. 선 높이는 몸 높이 대비 비율(기본 29/43/52%)이고 정면·옆면이 같은 값을 쓴다. 윤곽 마스크는 줄마다 몸의 좌우 끝만 요약해 메모리(`MeasurementSession`)에 둔다. 카메라 촬영(`BodyMeasurementActivity`)과 앨범 선택(`PhotoMeasurementActivity`, 카메라 화면의 "앨범에서 선택" 버튼) 두 흐름 모두 이 화면을 거친다. 두께÷폭 비율이 0.40~0.95를 벗어나면(다른 사람 사진, 같은 사진 두 번 등) 빨간 경고와 확인창을 띄운다. 목·팔·허벅지·종아리 둘레는 "몸 전체 폭"을 읽는 방식이라 틀려서 더 이상 계산하지 않는다 (`camera/BodySilhouetteAnalyzer`는 쓰이지 않는 옛 코드). 윤곽 요약은 `camera/SilhouetteBuilder`
- **윤곽에서 몸 덩어리 고르기·너무 작게 찍히면 촬영 안 함** (앱·웹 공통): 윤곽 마스크에는 배경 물건(선반·침대·옷더미)도 사람처럼 잡혀 폭·두께가 크게 틀리는 일이 있었다 (예: 가슴 폭 63cm / 두께 2.7cm). 이제 정면·옆면 사진 모두 관절로 몸의 중심선(어깨·엉덩이 평균 x, 코~발목으로 짐작한 몸 키)을 구하고(`BodyShapeFeatures.bodyAxis`), `SilhouetteBuilder`가 그 중심선이 지나는 덩어리를 몸으로 고른다. 중심선 좌우 몸 키의 16%(160cm 기준 ±26cm) 밖은 보지 않고, 중심선에서 12%(약 19cm)보다 먼 덩어리만 있는 줄은 몸이 없는 줄로 본다. 위·아래 끝도 고른 덩어리가 있는 줄로 정한다. 관절을 못 찾으면 예전처럼 화면 가운데 기준. 또 전신(코~발목)이 화면 높이의 62% 미만이면 "조금 더 가까이 와서…"를 띄우고 촬영하지 않는다 (전에는 48%). 테스트 `SilhouetteBuilderTest`
- 옷차림 안내: 설문 결과 "예" → 카메라 직전에 안내 창(몸에 붙는 옷·관절이 보이는 옷·팔 벌리기, "다시 보지 않기" 체크 시 `measure_tips/skip_clothes_tip`으로 건너뜀), 카메라 화면 상단에 "몸에 붙는 옷을 입으면 더 정확합니다" 한 줄 (`textClothesTip`)
- 사이즈 알림(`SizeFitChecker`)이 쓰는 치수: 가슴·어깨·허리·골반·허벅지
- 사진 확인 대화상자: 세로 사진이 버튼을 화면 밖으로 밀어내던 문제를 사진 높이를 화면 55%로 제한해 해결
- 웹 테스트 버전: `web/` (아이폰 Safari용, 같은 계산식). 사용법은 `web/README.md`
- 알려진 한계(미수정): 길이 환산이 발목 기준이라 약 5% 크게 나올 수 있음, 정면 가슴 폭에 팔이 섞일 수 있음, 측면 사진이 옆모습인지 검사 안 함

### 4-14. 앱 상품 목록·사진 정리 (11/1)
- 서버 상품: `RecommendApi.loadCatalog`가 `/api/feed/scroll`(general 전체 + 체형이 있으면 body)로 전체 순서를 받아 `DummyData.getProducts()`에 합친다 → 카테고리·검색·신상·베스트에도 나온다. 서버 상품 id는 1000번대. 베스트=general 순서, 카테고리 추천순·홈 "전체보기"=body 순서
- 사진: `data/ProductImages` — `image_url`이 있으면 불러오고, 없으면 종류별 색 카드
- 상품 상세: "바로 구매"(11/03부터 장바구니를 거치지 않고 바로 결제 화면으로, 4-15), 사이즈 추천 문구. 주문·쿠폰·계정은 feature/jihyun-merge(4-13) 쪽 구현, 장바구니 저장은 4-15
- 카메라 화면은 11/1 커밋에서 삭제됨(사진 선택만). CAMERA 권한·CameraX 의존성·`BodySilhouetteAnalyzer` 제거

### 4-15. 장바구니 저장 (11/03)
- 요구사항(서연): 장바구니는 앱을 꺼도 남고, 계정마다 따로 저장되고, 같은 상품도 옵션이 다르면 따로 담긴다. 배송비는 전부 무료
- `data/CartStore`: 한 줄 = 상품 + 사이즈·색상 + 수량 + 체크. SharedPreferences `cart_store`의 `cart@계정`(계정 = `BodyProfileStore.accountKey`, 비로그인 guest)에 JSON으로 저장
  - 같은 상품·같은 옵션을 또 담으면 그 줄 수량을 더하고, 옵션이 다르면 새 줄. 옵션 변경으로 같은 옵션이 되면 한 줄로 합친다. 수량 1~99
  - 비로그인으로 담은 장바구니는 로그인한 계정 장바구니에 합친다. 전화번호 형식 통일(`LoginSession.adoptOldPhoneData`)·이메일/전화 변경(`EditProfileActivity`) 때 장바구니도 옮긴다
  - 화면에는 줄마다 만든 `Product` 복사본(`Product.copyForCart`, `getCartLineId`)을 준다. 다시 켤 때는 상품 목록(DummyData·서버 상품)에서 찾아 복원하고, 못 찾으면 저장해 둔 이름·가격으로 보여 준다
  - 예전 방식(상품 객체에 inCart 표시, `DummyData.removeOrderedFromCart`)은 없앴다 — 혜림이 만든 ShopStore를 jihyun-merge와 겹친다고 뺀 뒤로 장바구니가 저장되지 않았다
- 주문: 장바구니 → 결제 화면에 **주문하는 줄 번호**(`OrderActivity.EXTRA_CART_LINE_IDS`)를 넘긴다. 결제를 마치면 그 줄만 장바구니에서 빼고, 그 줄의 서버 상품만 purchase로 보낸다 (전에는 체크 안 한 장바구니 상품까지 purchase로 보냈음). 사이즈 경고도 그 줄만
- 바로 구매: 장바구니를 건드리지 않고 결제 화면으로 간다 (서버 상품이면 `EXTRA_BUY_NOW_SERVER_ID`로 purchase)
- 배송비: 결제 화면에 "무료", 결제 금액 = 상품 금액 − 쿠폰 (배송비 계산 없음)
- 단위 테스트 `CartStoreTest` 8개 (다시 켜도 남음·옵션별 줄·계정별·비로그인 합치기·옵션 변경 합치기·주문한 줄만 빼기·계정 이름 변경·수량 범위)

### 4-16. 설문만 해도 체형 저장 (11/05)
- 문제(테스트 보고): 설문만 하면 '내 체형 관리'는 "저장된 체형 0개"인데, 피드백 화면·홈 추천은 설문 체형으로 나왔다. 체형 카드는 사진 측정(`MeasurementResultActivity`)에서만 만들어졌기 때문
- `BodyProfileStore.saveSurvey(context, answers, bodyType, heightCm)`: **설문만 한 카드**(parts 비어 있음, `Profile.isSurveyOnly()`)를 새로 만든다
- (11/06 변경) **체형 여러 개 저장 + 현재 체형 선택** (배송지 관리처럼): 설문 저장·사진 측정 저장 모두 매번 새 카드(최대 `BodyProfileStore.MAX_PROFILES` 10개, 넘으면 안내). 예전 카드는 그대로. 새 카드는 설정 "새 체형을 현재 체형으로 자동 선택"(`SETTING_AUTO_ACTIVE`, 기본 켬)을 따른다. '내 체형 관리'에서 카드를 누르거나 "현재 체형으로 선택" → `setActive` → 홈 추천·사이즈 확인이 그 체형으로. 화면 문구 "대표" → "현재 체형". 기본 이름은 "내 체형 N" 중 안 쓴 번호
- (11/06 변경) 설문 결과 화면(`BodyTypeResultActivity`)에서 고른다: **사진으로 정밀 분석하기**(`btnYes`) / **이대로 저장하기**(`btnSaveSurvey` → `BodyTypeActivity.saveSurveyProfile` → 저장 완료 화면) / **저장하지 않고 나가기**(`btnNo`, 뒤로가기도 같음, 확인 창). 진단만으로는 저장하지 않는다
  - 저장은 로그인했을 때만. 비로그인이 "이대로 저장하기" → 로그인 안내 → `markSurveySavePending` → 로그인하면 `LoginSession.login`의 `adoptSurveyOnLogin`이 그 설문을 카드로 저장(24시간 안). "나가기"를 고른 설문은 로그인해도 카드로 안 만든다
  - 홈 추천·피드백(`BodyTypeActivity.homeSurveyAnswers`, `FittingActivity.showFeedback`): 로그인했으면 저장한 대표 카드만 쓰고, 대표 카드가 없으면 골격 맞춤 없음. 비로그인은 최근 설문을 쓴다 → '내 체형 관리'와 홈·피드백 체형이 항상 같다
- 내 체형 관리: 설문 카드는 "체형 ○○ (설문)", 치수 칸에 "사진 측정 전". 피팅 화면 "내 체형 피드백"은 대표 카드가 있으면 항상 그 카드로 연다
- 비로그인 설문은 **24시간 안의 것만** 로그인 계정으로 옮긴다 (`AccountPrefs.GUEST_SURVEY_ADOPT_MS`). 전에는 같은 기기에서 예전에 해 본 비로그인 설문이 방금 가입한 계정으로 넘어와 "가입하자마자 내 체형이 있음"으로 보였다
- 신체 정밀 측정(`PhotoMeasurementActivity`): 제목 옆 나가기 버튼(`btnPhotoBack`). "신체 분석 시작하기"는 사진 두 장 전에는 꺼져 있었지만 검은색이라 켜진 것처럼 보였다 → 꺼지면 회색(`color/analyze_button_tint`)
- 단위 테스트 `BodyProfileSurveyTest` 12개
- (11/06) 마이페이지의 "내 체형관리" 메뉴를 없애고 **하단 "체형분석" 탭 = 내 체형관리 화면(`MyBodyActivity`)** 으로 바꿨다 (`BottomMenu.TAB_FITTING`). 마이페이지에서 보던 것과 같은 목록·현재 체형 선택·이름 변경·삭제·설정에 하단 메뉴가 붙고 뒤로 버튼은 숨김. 맨 위 **"+ 새 체형 추가하기"** → `FittingActivity`(제목 "새 체형 추가", 뒤로 버튼): 설문 시작 → 결과 화면에서 정밀 분석/이대로 저장/나가기. (11/21 변경: 키·몸무게·나이는 설문 앞이 아니라 사진 분석 직전에 받는다, 4-29) 비로그인은 목록 자리에 로그인 안내
  - 저장한 체형이 없으면(처음 가입·비로그인) 체형분석 탭은 바로 분석 화면(`FittingActivity`, `EXTRA_AS_TAB`: 제목 "체형 분석", 뒤로 버튼 숨김). 판단은 `BottomMenu.hasSavedBody`
  - 설문만 한 카드에는 "사진 분석 이어서 하기 ›" → `PhotoMeasurementActivity.continueIntent`(카드 id, 카드의 키) → `MeasurementSession.continueProfileId` → 측정 결과 저장 때 **그 카드에 치수를 채움**(이름·골격·설문 답은 카드 것, 새 카드 안 생김). 치수가 이미 있는 카드면 새 카드
  - 새 체형 분석 화면(`FittingActivity`)에서 "이전 설문 불러오기"·"내 체형 피드백 보기" 버튼 삭제 (피드백은 체형 카드의 "피드백 보기")
- (11/06) 카테고리 화면(`CategoryActivity`, 모든 카테고리·탭이 이 화면): 필터 줄에 "☰ 필터"만 남기고 색상·사이즈·가격·상세옵션 칩 삭제. 필터 창(`dialog_category_filter`)의 키/몸무게 입력은 숨김(id는 코드가 써서 뷰는 남김)
- (11/06) ✕·뒤로 버튼이 한 번에 안 눌리던 문제: targetSdk 35 앱은 Android 15에서 화면이 상태바 밑까지 그려져(edge-to-edge 강제) 맨 위 제목 줄이 상태바와 겹쳤다. `values-v35/themes.xml`의 `windowOptOutEdgeToEdgeEnforcement`로 API 34 이하처럼 상태바 아래에서 시작. targetSdk를 36으로 올리면 이 옵션이 안 먹으니 그때는 화면마다 여백(insets)을 줘야 한다. ✕ 버튼들에 눌림 표시, 검색 지우기 ×는 30→40dp

### 4-17. 홈·찜·상품 상세 정리 (11/06, 혜림)
- 찜: 찜 탭이 전체 상품(서버 상품 포함)에 찜한 서버 상품을 또 붙여 서버 상품이 2개로 보이던 문제 수정. 편집 버튼 삭제, 찜 해제 즉시 개수·빈 화면 갱신, 찜 필터 "치마" → "스커트"(상품 분류 이름과 같게)
- 내장 상품 찜 저장: `data/LocalLikes` (SharedPreferences "recommend"의 `liked_local_products@계정`). `CapstoneApp`이 화면이 열릴 때마다 `LocalLikes.refresh`·`RecommendApi.refreshLikes`로 지금 계정 기준 하트를 맞춘다. 테스트 `LocalLikesTest`
- 상품 상세 추천 사이즈: 팝업 없이 글자만. 설문·대표 체형(`hasBodyInput`)과 치수가 모두 있을 때만 사이즈를 보여 주고, 아니면 체형분석 화면 바로가기. 바로 구매 사이즈 경고는 `Action.ORDER` 문구
- 옵션 창은 장바구니에 담을 때마다 뜬다 (다른 옵션도 담을 수 있게 일부러 유지)
- 홈 상단 탭은 홈·신상·베스트만 (옷 종류는 카테고리 메뉴). 신상 탭은 `DummyData.isNew`만 (서버 상품은 신상 정보가 없어 지금은 내장 상품 6개)
- 체형 맞춤 토글: 로그인 + 서버 진단 결과(`RecommendApi.hasDiagnosis`, 답만 저장된 설문은 아님)일 때만 켜짐. 아니면 회색이고, 누르면 로그인 또는 체형 진단 안내 창. 추천 제목 문구는 그대로
- 전체보기("전체 상품")는 서버 상품 목록만. 서버 목록이 없으면 "서버에 연결할 수 없습니다"와 다시 시도 버튼. 다른 탭은 서버가 꺼져도 내장 상품이 보인다
- 이동: 하단 홈 버튼은 항상 홈 탭으로(`MainActivity.showHomeTab`, `onNewIntent`). 신상·베스트·전체 상품에서 뒤로가기는 홈 탭으로, 홈 탭에서는 2초 안에 두 번 눌러야 종료
- 확인: javac 컴파일 + 앱 단위 테스트까지 여기서 확인. 실제 실행은 Android Studio에서 확인할 것

### 4-18. 옵션 창·장바구니·찜 정리 (11/06, 혜림)
- 상품 상세: "선택 완료" 단계를 없애고 옵션 창에서 바로 구매·장바구니 담기. 옵션 줄은 `옵션 ›`만. 담기 완료 창은 사이즈·색상·수량만
- 추천 사이즈·경고창 추천 줄: 서버 진단 결과(`RecommendApi.hasDiagnosis`)가 있을 때만. 치수가 없으면 "내 치수 사이즈 확인하러 가기 ›"
- 상세·장바구니 `onResume`에서 `BodyProfileStore.syncActiveProfile`: 로그인·계정 전환 직후에도 지금 계정 치수를 쓴다. 측정만 하고 저장 안 한 치수는 쇼핑 화면에서 쓰지 않는다
- 가격 0원 상품: 상세의 옵션 줄·바로 구매·담기를 흐리게 막는다(안내 문구 없음). 이미 담긴 줄은 그대로 주문된다. `seed_db.py`가 시연 상품 가격을 0으로 넣으므로, DB에 가격이 없으면 서버 상품은 담기·구매가 막힌다
- 수량 상한은 `CartStore.MAX_QUANTITY`(99) 하나. 담기·옵션 변경으로 합쳐 넘으면 안내만 하고 실행하지 않는다
- 장바구니 상품을 누르면 상세로 이동. 서버 상품은 서버 ID로만 찾는다(서버 상품 번호는 앱을 켤 때마다 달라져, 예전 번호로 찾으면 다른 상품이 열릴 수 있음). 목록에 없으면 장바구니 저장값으로 만든 상품을 상세 화면 안에서만 쓰고 공용 상품 목록에는 넣지 않는다
- 로그인: 찜·장바구니 화면은 비로그인이면 `LoginRequiredView`(하단 메뉴 유지), 하트는 로그인 화면으로 이동. 비로그인 담기·바로 구매는 허용(팀 결정)이었으나 11/21에 **담기·바로 구매·주문 모두 로그인 필요**로 통일했다(4-28)
- 찜 제목은 `찜 N`, 상단 탭은 3등분, 장바구니 체크박스는 `app:buttonTint`·`app:buttonIconTint`(Material3에서 `android:buttonTint`는 전체가 칠해짐)
- 확인: 서버 상품 번호 겹침은 서버 없이 에뮬레이터에 테스트 데이터를 넣어 확인. 서버를 켠 동작은 아직 확인 못 함
- 단위 테스트: 51개 중 `CartStoreTest`·`LocalLikesTest` 11개 실패. `org.json`이 테스트 환경에 없어서 나는 오류(`not mocked`)이고 앱 동작 문제는 아니다. 해결하려면 `build.gradle.kts`에 테스트 의존성 추가 필요(팀 공용 파일)
### 4-19. 로그인·계정별 기록 (11/05, 로그인/계정 담당)
- 로그인 화면은 한 장 (`LoginMainActivity`: 아이디·비밀번호 입력, 로그인, 아이디 찾기 | 비밀번호 찾기, 소셜 아이콘, 회원가입). 옛 `LoginEmailActivity`와 "반가웁니다! 회원가입하기" 화면(`SigninMainActivity`)은 없앴고, 회원가입 버튼은 바로 `PhoneVerifyActivity`(휴대전화 인증)로 간다
- 로그인 화면은 한 장 (`LoginMainActivity`: 아이디·비밀번호 입력, 로그인, 아이디 찾기 | 비밀번호 찾기, 회원가입. 소셜 로그인 아이콘은 동작하지 않아 11/06에 뺐다). 옛 `LoginEmailActivity`와 "반가웁니다! 회원가입하기" 화면(`SigninMainActivity`)은 없앴고, 회원가입 버튼은 바로 `PhoneVerifyActivity`(휴대전화 인증)로 간다
- 로그인은 **아이디 + 비밀번호**만 (인증 없음, `LocalAccounts.loginWithId`). 가입은 아이디를 따로 받고 휴대전화는 가입 때 인증한 번호(수정 불가), 이메일은 선택(넣으려면 인증). 로그인 화면의 "핸드폰 번호로 로그인"·"이메일 확인" 버튼은 뺐다 (`LoginPhoneActivity`는 어디서도 열리지 않음)
- 계정(아이디) 찾기 (`FindIdActivity`): "휴대전화로 찾기"/"이메일로 찾기" 중 골라 입력 → 그 번호·이메일로 가입한 계정이 있으면 인증번호 발송, 없으면 "가입된 계정이 없습니다" → 인증번호가 맞으면 아이디를 보여 준다
- 비밀번호 재설정 (`ResetPwMainActivity` → `ResetPwActivity`): 인증 방식(휴대전화/이메일)을 고르고 **아이디**를 입력 → 없는 아이디면 막고, 있으면 그 계정에 등록된 번호·이메일(가려서 표시)로 인증번호 발송 → 맞으면 새 비밀번호 설정 (새 비밀번호 규칙은 프로필 수정의 비밀번호 변경과 같은 `data/PasswordRule`: 영문·숫자·특수문자를 모두 포함해 8~20자. 회원가입 화면은 따로 검사하며 8자 이상만 확인한다)
- 인증번호 (`login/AuthCode`): 4자리, 5분 유효, 받은 연락처와 확인할 때 연락처가 같아야 통과. 문자·메일을 실제로 보낼 수 없어 **안내 창(닫기 X만 있는 모달)에 인증번호를 보여 준다 (시연용)**. 실제 발송이 생기면 `AuthCode.issue`의 show만 빼면 된다. 인증번호 입력칸 옆에 남은 시간(mm:ss)이 줄어들고, "재전송"은 시간과 상관없이 언제든 눌러 새 번호를 받으며 시간이 5분으로 처음부터 시작한다. 인증번호를 맞게 넣으면 타이머는 사라진다 (`AuthCode.hideTimer`). 로그인·비밀번호 재설정의 아이디 칸은 영문 키보드로 시작하고(`setImeHintLocales`, 한글로 바꿀 수는 있음) 자동 수정은 끈다
- `MyPageStore`(주문·리뷰·반품/교환·배송지·결제 카드·환불 계좌·문의·받은 쿠폰·간편결제 연결)를 계정별로 저장: `capstone_order_review_store`의 `data@계정`(JSON 하나). 계정 = `BodyProfileStore.accountKey` (11/15부터 **아이디**, 4-25 참고). 예전에 계정 구분 없이 저장한 `orders`·`reviews`는 처음 불러오는 로그인 계정으로 한 번 옮기고 지운다
- `MyPageStore.init(context)`는 계정이 바뀌었을 때만 메모리를 비우고 새 계정 것을 읽는다. `LoginSession.reloadAccountData`(앱 시작·로그인)와 `LoginSession.logout`이 부른다. 로그인 때 더미/서버 상품의 찜 표시도 끄고 그 계정 찜을 다시 읽는다 (`DummyData.clearLikes`, `RecommendApi.refreshLikes`)
- 이메일·전화번호가 바뀌면 `MyPageStore.moveAccount`로 기록을 새 이름으로 옮긴다 (`EditProfileActivity`)
- 비회원일 때 만든 체형·설문·찜을 로그인한 계정이 이어받던 `AccountPrefs.adoptGuest` 호출을 뺐다 (새 계정은 비어서 시작). 비회원 장바구니를 로그인 계정에 합치는 동작(`CartStore`)은 그대로
- 비회원 제한 (`login/LoginGate.require`): 찜(카드·상세 하트), 장바구니 담기, 바로 구매, 하단 찜·장바구니 탭과 장바구니 아이콘은 로그인해야 한다. 비회원이면 "로그인이 필요합니다 / 로그인하러 가기" 모달 → 로그인(또는 회원가입)을 마치면 로그인 화면들을 닫고 원래 화면으로 돌아와 하려던 동작을 이어서 한다 (`CapstoneApp`이 화면 onResume마다 `LoginGate.onActivityResumed`를 부름, `LoginMainActivity.goToMyPage`는 이어서 할 동작이 있으면 마이페이지로 안 감). 로그인 없이 돌아오면 동작은 취소. 둘러보기·상품 상세 보기는 비회원도 된다
- 휴대전화 번호: 저장·비교는 숫자만, 입력칸(`login/PhoneInput`)은 하이픈을 자동으로 붙여 보여 주고 저장 직전에 `normalizePhone`으로 숫자만 남긴다. 앱을 켤 때 `LoginSession.migrateStoredPhones`가 예전(하이픈 포함)으로 저장된 회원 번호와, 그 번호를 계정 이름으로 쓴 기록(체형·설문·찜·장바구니·주문·사진)을 숫자만 이름으로 옮긴다 (여러 번 실행해도 같음, 새 이름에 기록이 있으면 안 덮음). 배송지 연락처에 이미 저장된 하이픈 번호는 그대로 두고 화면에서 `formatPhone`으로 맞춰 보여 준다
- 프로필 수정(`EditProfileActivity`, 11/06부터 로그인/계정 담당 범위): 아이디는 **변경 불가**. 휴대폰 번호와 이메일은 새 값을 **인증받아야** 바뀐다 — 공용 창 `dialog_contact_verify`(`showVerifyDialog`)에서 입력 → 인증받기(`AuthCode` 모달·타이머·재전송) → 인증번호 4자리를 맞게 넣어야 저장 (현재와 같은 값·이미 가입된 값은 인증번호를 보내기 전에 막음, 이메일 도메인 제한 없음, 번호 입력칸은 `PhoneInput`). 이메일은 선택이라 등록 후 "삭제"로 없앨 수 있다. (11/15 변경: 기록을 나누는 이름이 아이디라서 이메일·번호를 바꿔도 기록을 옮길 일이 없다. 아이디를 모르는 옛 계정만 예전처럼 이메일·번호 이름을 쓰고 이때는 `MyPageStore.moveAccount` 등이 기록을 따라 옮긴다)
- 설문 결과를 내 체형으로 저장 (마이페이지 2번, 11/06): 설문을 마치고 서버 진단이 오면 `BodyProfileStore.saveFromSurvey`가 로그인한 사용자의 체형으로 저장한다 (대표 체형이 이미 있으면 그 카드의 설문 답·골격만 바꾸고, 없으면 "내 체형 N"을 새로 만들어 대표로 지정). 치수는 비워 두고, 사진 측정을 저장하면 별도의 체형으로 저장된다 (설문 체형에 치수를 채워 하나로 합치는 것은 사진 모델을 고친 뒤에 정한다). 그래서 내 체형 관리·내 체형 피드백·홈 체형 맞춤 추천이 같은 기록을 본다. 비회원이 체형 분석을 시작하면 먼저 "결과는 앱을 실행하는 동안에만 저장됩니다" 안내 모달이 뜬다(로그인하기 / 그대로 진행, "다시 보지 않기" 체크 가능, `FittingActivity.showGuestNotice`; 로그인하기는 로그인 뒤 설문 시작으로 이어짐). 비회원은 설문 결과를 **기기에 저장하지 않고 앱이 켜져 있는 동안만 메모리에 둔다**(`data/GuestSurvey`): 그동안 홈 체형 맞춤 추천·내 체형 피드백에 쓰이고, 앱을 끄거나 로그인·로그아웃하면 사라진다(다시 보려면 다시 설문). 결과 화면에는 "결과는 저장되지 않습니다. 로그인해야 내 체형으로 저장됩니다" 안내가 뜬다. 비회원은 추천 서버에도 사용자 ID·클릭 기록을 보내지 않아 서버에 체형·반응이 남지 않는다(`RecommendApi.putUserId`). 결과 화면에는 로그인 버튼이 없고, "사진으로 치수 측정(예)"를 누를 때만 로그인해야 한다: 비회원이면 "로그인하면 방금 한 설문 결과도 내 체형으로 저장됩니다" 모달 → 로그인하면 **그 방금 한 설문을 계정의 내 체형으로 저장**하고 사진 측정으로 이어간다(이 경로에서만 비회원 때 한 설문이 저장되고, 마이 탭 등 다른 경로로 로그인하면 저장되지 않는다). 예전 버전이 남긴 비회원 설문 기록은 앱을 켤 때 지운다 (`AccountPrefs.clearGuestSurvey`). 치수 없는 체형은 내 체형 관리에서 치수 칸 대신 "치수는 사진을 찍으면 저장됩니다"를 보여 준다
- 회원 탈퇴 (마이페이지 1번, 11/06): 탈퇴하면 회원 정보(`LocalAccounts.delete`)와 **그 계정 이름으로 기기에 쌓인 기록을 지우되, 주문·반품 기록은 보관한다** (`data/AccountData.deleteAll`). 지우는 것: 배송지·카드·환불 계좌·문의·리뷰·쿠폰(`MyPageStore.deleteAccount`), 장바구니(`CartStore`), 저장한 체형·대표 체형·체형 설정(`BodyProfileStore`), 설문·키·추천 사용자 ID·찜(`AccountPrefs`), 프로필 사진, 판매자 브랜드, 마케팅 수신 설정, 입력해 둔 키·몸무게·나이(`BodyInput.clear`), 주문번호별 서버 상품 기록. **주문·반품 기록은 법령상 보관해야 하므로** 이름·번호·주소·반품 사유 같은 개인정보와 계정 연결을 뺀 거래 내용(주문번호·날짜·브랜드·상품·옵션·수량·금액·상태, 반품은 번호·종류·날짜·상태)만 `capstone_order_review_store`의 `archived_orders`에 남긴다. 이 기록은 어느 계정에도 연결되지 않고 화면에서 읽지 않으며, 같은 아이디·번호로 재가입해도 나타나지 않는다. 탈퇴 확인 창 문구: "탈퇴하면 배송지, 쿠폰, 찜, 체형 등 모든 정보가 삭제되며 복구할 수 없습니다. 단, 주문 내역은 관련 법령에 따라 일정 기간 보관됩니다." 이메일을 지웠다 넣은 경우나 예전 형식(하이픈) 번호로 남은 것도 함께 지우도록 이메일·번호·하이픈 번호 이름을 모두 처리한다. 같은 아이디·번호로 다시 가입하면 완전히 새 계정이다 (탈퇴한 아이디도 다시 쓸 수 있다). 한계: 추천 서버에 쌓인 반응 기록은 앱에서 지울 수 없다 (서버·DB 쪽 일). 지금 보관 기록은 이 기기에만 있고 판매자나 서버는 읽지 못한다 (실제 서비스는 주문을 서버에 법정 기간 보관한다)
- 한계: 더미 상품(DummyData)의 찜은 앱을 끄면 사라진다 (원래 저장 안 됨). `CartStoreTest`는 `org.json`이 단위 테스트에서 비어 있어 main에서도 실패한다

### 4-20. 11/08 통합 (develop 브랜치)
- 종합 수정본은 **`develop`** 브랜치에 계속 쌓는다 (main은 버전 0.1 그대로, 팀이 정하면 올림)
- 합친 것: feature/seoyeon(4-16) + feature/hyerim(4-17·4-18) + feature/jihyun-merge(회원가입 본인확인·프로필 이메일 인증·약관·문의 상세) + feature/yeonoh 11/05~06 커밋 중 판매자 기능을 뺀 것(4-19) + feature/yubin-update 11/06 업로드(배송 요청사항을 주문 화면으로, 같은 배송지 중복 막기, FAQ 문구)
- 겹친 부분 결정
  - 체형 저장: 서연 방식(결과 화면 3가지 선택, 체형 여러 개·현재 체형, 마이페이지에 내 체형 메뉴 없음) 유지. 연오의 "설문 끝나면 자동 저장(`saveFromSurvey`)"은 빼고, 비회원 설문은 메모리에만(`GuestSurvey`)·탈퇴 시 기록 삭제·비회원 안내 창은 그대로. 비회원이 결과 화면에서 "이대로 저장하기"/"사진으로 정밀 분석하기" → `LoginGate` 로그인 → 들고 있던 답을 계정으로 옮김(`persistSurvey`). 4-19의 "설문을 마치면 저장"·4-16의 `markSurveySavePending`·24시간 설명은 이 결정으로 바뀜
  - 회원가입 본인확인 화면(`PhoneVerifyActivity`): 지현 버전(010 + 4 + 4칸)
  - 프로필 수정의 휴대폰·이메일 변경: 지현 버전(이메일 인증 메일). 연오의 `dialog_contact_verify` 방식은 넣지 않음
  - 비밀번호 규칙: 가입·변경·재설정 모두 지현 규칙(2가지 이상 8~16자). `PasswordRule`은 `LocalAccounts.isValidPassword`를 부름
  - 장바구니 담기·바로 구매: 혜림 4-18 "비로그인 허용(팀 결정)" 유지였으나 11/21에 로그인 필요로 바꿈(4-28). 찜·하단 찜/장바구니 탭은 연오 `LoginGate`로 로그인 필요
  - 1:1 문의: 이메일 칸 없음(지현)
- (11/08) **체형도 로그인해야 이용** (찜과 같게): 하단 체형 탭은 비로그인이면 `LoginGate` 로그인 안내 → 로그인 뒤 그 탭으로(`BottomMenu`). 다른 길(상품 상세 "측정하러 가기" 등)로 `MyBodyActivity`·`FittingActivity`에 와도 `LoginRequiredView`로 "체형 분석은 로그인 후 이용할 수 있습니다"만 보여 준다. 그래서 비회원 설문 관련 코드(`GuestSurvey`, 비회원 안내 창, 결과 화면 로그인 이어가기)는 지금은 거의 쓰이지 않는다
- `RecommendApi`의 메인 스레드 핸들러를 처음 쓸 때 만들도록 바꿈 (로그인 때 `refreshLikes`가 불리면서 단위 테스트가 깨지던 문제)
- 확인: javac 컴파일 오류 0, 앱 단위 테스트 75개 통과, test_feed 41·test_integration 8·test_api 29 통과, pytest 262 통과(2개는 원래 실패하던 B 쪽). 실제 화면은 Android Studio에서 확인 필요

### 4-21. 1109 UI 수정 (11/09, 혜림)
- 노션 "1109 UI수정사항" 반영 (결제 체크박스는 다른 담당). develop을 feature/hyerim에 받아온 뒤 작업
- 상단바 기준: 높이 48dp + 위 12dp, 좌우 12dp, 가운데 18sp 제목, 40dp 칸 안 22dp 그림 아이콘(`ic_back`·`ic_close`·`ic_search`·`ic_shopping_bag`, 안쪽 여백 9dp). 모든 화면 스크롤 밖 고정, 아래 회색 줄 없음. 마이페이지 하위는 `view_mypage_toolbar`, 리뷰·카테고리 메뉴는 Java에서 같은 값
  - 메인 홈은 로고 왼쪽 16dp, 검색은 그림 아이콘(장바구니 쪽으로 −6dp, 위 10dp/아래 8dp로 높이 맞춤). 카테고리 화면도 같은 값
  - 찜·내 체형관리·체형 분석·카테고리 메뉴에도 뒤로 가기. 로그인 계열(화면 여백 20dp)은 상단바만 −8dp 넓힘
- 필터: 메인·검색은 "☰ 필터" 둥근 칩(`bg_filter_chip`, 고르면 `bg_filter_chip_active`, `ui/FilterChip`). 카테고리 상품 목록은 추천순 오른쪽
- 2·3열 보기: `ui/GridColumns`(SharedPreferences `ui_prefs`의 `grid_columns`, 격자 아이콘 `ic_grid_2`/`ic_grid_3`). 메인(신상·베스트·전체), 검색 결과(필터 옆, 검색 전 숨김), 찜(칩 아래 줄, 찜 없으면 숨김). 3열이면 `ProductAdapter`가 사진 높이를 폭에 맞춤
- 검색: X는 작은 그림 버튼, 검색 전에는 결과·필터 줄 숨김, 인기 검색어 세로 목록
- 장바구니·찜 빈 화면 같은 모양(아이콘·굵은 문구·회색 설명·둘러보기). 빈 장바구니 추천 칸은 숨김
- 로그인: 비밀번호 보기 아이콘 벡터로 교체(`ic_eye_on`/`ic_eye_off`), "핸드폰·휴대전화·전화번호" → "휴대폰"
- 결제수단 관리: 카카오페이·네이버페이 칸 삭제(MyPageStore 값은 남김). 결제 화면: 배송지 등록 박스를 배송지 제목 아래로, 배송 요청사항 여백
- 마이페이지: 1dp 구분선, 쿠폰함은 쇼핑 활동, 로그아웃·회원 탈퇴 빨간 글씨, 메뉴 이름 "주문 조회"·"취소·반품 내역"·"고객센터", 이메일 없으면 줄 숨김. 프로필 수정도 1dp 구분선
- 쿠폰: 받기 탭 개수 표시 삭제, 보유 0개면 가운데 안내 + "쿠폰 받으러 가기"
- 확인: 빌드 + 에뮬레이터로 주요 화면 확인. 단위 테스트 75개 중 20개 실패는 `org.json`·`Log` 테스트 환경 문제(이번 수정과 무관)

### 4-21. 11/10 통합 (develop)
- 합친 것: feature/yeonoh 36cb82c(마이페이지·주문·고객센터 화면 정리, 공지사항 메뉴, 배송 요청사항 "직접 입력", 체형분석 문의 문구) + feature/hyerim 20746b2·fdb815d(1109 UI: 상단바 통일·고정, 아이콘, 필터 칩, 2·3열 보기, 검색·찜·장바구니·마이페이지·쿠폰·결제 화면, 휴대폰 표기, 간편결제 삭제) + feature/jihyun-merge 00b45fb·d7f720f(생년월일 오늘까지, 옵션 칩 색, 카드 결제 화면 `CardPaymentActivity`, 계좌이체 안내, 비로그인 찜·장바구니 화면은 팝업 없이 열림, 카카오 주소 검색 `AddressSearchActivity`)
- 겹친 부분: 뒤로가기 버튼·상단바는 혜림 버전(상단바 통일 담당). 결제 화면은 혜림 배치 + 연오의 요청사항 직접 입력칸(`etOrderRequest`). 마이페이지 공지사항 메뉴(`menuNoticeBoard`, 연오)는 유지. 장바구니 상단 버튼은 혜림 크기
- 하단 탭 로그인: 체형·장바구니 탭은 로그인 안내(`BottomMenu`), 찜 탭과 장바구니 아이콘은 비로그인도 열리고 화면 안에서 로그인 안내(지현 11/10)
- 확인: javac 컴파일 오류 0, 앱 단위 테스트 76개 통과, test_feed 41·test_integration 8·test_api 29, pytest 262 통과(2개는 원래 실패하던 B 쪽). 실제 화면은 Android Studio에서 확인 필요

### 4-22. 사진은 기기 안에서만 분석하고 끝나면 바로 지운다 (11/10)
- 원칙(팀): 사용자의 사진은 서버에 보내지 않고 기기에서만 돌린다(관절·윤곽·사진 모델 모두 기기 안). 체형 분석이 끝나면 앱이 들고 있던 사진을 바로 지운다. 앨범 속 원본 사진은 앱이 지우지 않는다
- `PhotoMeasurementActivity`: 앨범 사진 읽기 권한을 오래 붙들던 `takePersistableUriPermission`을 뺐다(화면이 열려 있는 동안만 읽음). 결과 화면을 열면 `releasePhotos()`가 고른 사진 주소·미리보기·관절·윤곽·남아 있던 앨범 읽기 권한을 모두 놓고, 화면을 닫을 때(`onDestroy`)도 같다. 다시 분석하려면 사진을 새로 골라야 한다
- `MeasurementSession`: 사진 파일·주소 필드를 없앴다(윤곽 요약만 있고 `MeasurementResultLauncher.open`이 intent에 담은 뒤 `clear()`). 결과 화면(`MeasurementResultActivity`)은 사진을 더 이상 보여 주지 않는다(intent에 사진 주소 없음)
- `BodyPhotoPipeline.prepareOne`: 읽은 이미지(원본·회전본·잘라낸 것)를 쓰자마자 `recycle()`
- 확인: 빌드 + 단위 테스트 컴파일까지. 사람 사진이 있는 기기에서 분석 → 결과 → 뒤로 가기(사진이 비어 있는지)는 실제로 확인하지 못했다
- 사진을 파일로 저장하는 코드는 프로필 사진(`ProfilePhotoStore`)뿐이고, 체형 분석 사진과 무관하다

### 4-23. 사진 모델: 출력 4개(허벅지 포함), 입력 오차 2.0 (11/10)
- 사진(정면·옆면)으로 둘레를 맞히는 모델 `assets/models/body_photo.onnx`(ResNet-18, 기준선 대비 잔차)를 **출력 4개(가슴·허리·엉덩이·허벅지)** 로 바꿨다. 학습 때 키·몸무게에 섞는 입력 오차는 2.5에서 **2.0** 으로 낮췄다(입력이 정확할 때 가슴이 기준선보다 나빴던 문제와 틀린 입력에서의 안전을 맞춘 값, 비교표는 `training/README.md` 9-9). 허벅지는 모델 값이라 "(추정)" 표시가 없다
- `BodyPhotoModel`: meta(`body_photo_meta.json`)의 mu·sd 길이(3 또는 4)만큼 출력을 읽는다. `MeasurementSession.modelCirc`는 길이 4, 결과 화면에는 `DL_THIGH`로 넘어가 `BodyPrior.reconcile`이 모델 값으로 믿는다(기준선과 `MODEL_MAX_DIFF_CM` 넘게 다르면 기준선). 저장된 체형은 `PHOTO_MODEL`이 있고 `EST_PARTS`에 THIGH가 없을 때만 허벅지를 모델 값으로 믿는다
- 학습·재학습: 저장소 `training/`의 `make_inputs.py`, `train_photo_model.py`, `run_compare.py`, `summarize_runs.py`. Windows에서 `torch`가 Smart App Control에 막히면 WSL2에서 돌린다(`training/README.md` 7장). 학습 데이터·모델 파일은 저장소 밖(`D:\workspace\Capstone\데이터`)
- 확인: 빌드, 에뮬레이터에서 학습에 안 쓴 한 명(F016)으로 분석 → 결과(허벅지 포함 4개) → 뒤로 가기에서 사진이 지워지는 것까지. 정확도는 점검용 35명 기준이고 폰 사진은 확인하지 못했다. 남은 모델 작업: 사이즈표(판매자 치수 방식)
- 기준선 범위: 성인 키 어림 범위를 135~190cm에서 **130~200cm**로 넓혔다(`BodyPrior.ADULT_KEY_MIN/MAX`). 확인한 범위(135~190cm, `ADULT_KEY_CHECKED_*`) 밖과 80세 이상은 `Result.reference`(참고용). 몸무게(35~120kg)·10대·어린이 범위는 그대로. 어림 불가 입력은 체형 분석 시작과 결과 화면에서 안내한다. 근거·한계는 `training/README.md` 9-10

### 4-24. 사이즈표를 KS K 0051:2025 기준으로 교체 (11/11)
- 근거: KS K 0051:2025 「성인 여성복의 치수」. **원문 표는 저작권상(상업적 활용 금지) 저장소에 복사하지 않고** 숫자와 출처만 `SizeChart.java` 주석에 적었다. 표 3(피트성이 필요하지 않은 옷은 5cm 간격, 각 호칭이 ±2.5cm를 덮음), 표 4(일상복은 부위 하나로 호칭을 정함), 표 8·9(상의·원피스·재킷·코트는 가슴둘레), 표 10(캐주얼 바지·스커트는 허리둘레)
- 상의: **가슴둘레만** S 82.5~87.5 / M 87.5~92.5 / L 92.5~97.5 (호칭 85/90/95). 하의: **허리둘레만** S 67.5~72.5 / M 72.5~77.5 / L 77.5~82.5 (호칭 70/75/80). 어깨너비·엉덩이둘레·허벅지둘레는 사이즈 기준이 아니라서 판정에서 뺐다(옛 표는 상의 어깨 40cm 이상을 기준으로 해서 앱이 재는 어깨 약 31cm와 맞지 않아 상의는 항상 경고가 떴다)
- S/M/L ↔ 호칭 대응은 규격 표에 없는 **관행·추정**이다: 가슴 85/90/95는 관행 표기 55/66/77, 하의 허리 호칭은 표 9의 참고 허리둘레(가슴 85/90/95일 때 70.9/76.2/81.9cm)에 가장 가까운 70/75/80. XS(가슴 80)·XL(100)은 앱의 사이즈 선택이 S/M/L뿐이라 넣지 않았다. 정장처럼 몸에 맞게 짓는 옷(표 2, 3cm 간격 ±1.5cm)은 따로 다루지 않는다
- 판정 방식(`SizeFitChecker`)은 그대로: 표 바깥으로 나간 거리에서 여유(측정값 3cm, 어림값 5cm)를 빼고 5 이상이면 경고. 표에 없는 부위(`NOT_USED`)는 건너뛴다
- 실측 여성 499명(평균 49세)으로 비교: 상의 추천 S/M/L이 63/28/9% → 48/26/25%(옛 표는 한 사이즈쯤 크게 잡혀 L이 거의 안 나왔음), 하의 47/43/10% → 42/23/35%
- 단위 테스트 `SizeFitCheckerEstimateTest`를 새 표에 맞췄고 어깨 무시·하의 허리만·표 범위 테스트를 추가했다. **상품 데이터는 판매자 입력이 아니라 네이버 API로 가져오기로 했다(팀 결정, 11/11).** 네이버 쇼핑 검색 API는 제 기억으로 제목·링크·이미지·가격·몰 이름·브랜드·카테고리를 주고 사이즈·옷 치수는 주지 않으므로(공식 문서는 열어 보지 못해 확인 필요), 상품별 옷 치수와 비교하는 방식은 하지 않고 이 KS 호칭표 기준을 유지한다. DB의 `top_measurements` 등 치수 표(사이즈 열 없음)는 쓰지 않는다

### 4-25. 전체 점검 후 수정 (11/15)
- 점검: 앱 화면·서버(`app.py`·`feed_api.py`·`server.py`·`email_verify.py`)·카메라·`BodyPrior`를 읽고 고칠 곳을 찾았다. 주문·반품·쿠폰·리뷰는 다른 팀원이 고치는 중이라 `MyPageStore`는 건드리지 않았다(반품 7일 제한·주문 상태 자동 진행·쿠폰 사용 처리는 그쪽 수정이 합쳐진 뒤 다시 본다). 상품 데이터(가격 0원 등)는 API 연결 담당 몫
- **세로 고정**: 모든 화면 `screenOrientation="portrait"`. 전에는 폰을 눕히면 화면이 새로 만들어져 설문이 1번으로 돌아가고 결제 화면 선택이 사라졌다 (에뮬레이터로 확인)
- **홈 필터의 "체형" 항목 숨김**: 고르면 "필터 N개 적용 중"으로 세지만 상품에 체형 정보가 없어 결과는 안 바뀌었다 (키·몸무게 항목처럼 뷰만 남기고 숨김)
- **회원가입**: 이메일 도메인 확인 중에 화면을 나가면 그 응답이 와서 가입을 이어가던 문제 → 화면이 닫혔으면 이어가지 않는다 (`SigninActivity`)
- **검색 기록 계정별**: `data/SearchHistory`, `search_history`의 `recent_terms@계정`. 이메일·번호가 바뀌면 옮기고(`EditProfileActivity`·`LoginSession.moveOldKeys`), 탈퇴하면 지운다(`AccountData`). 예전 공용 기록은 누구 것인지 몰라 검색 화면을 열 때 지운다
- **체형 삭제**: 현재 체형도 삭제할 수 있다(체형이 하나뿐이면 지울 방법이 없었다). 삭제하면 남은 첫 체형이 현재 체형이 되고, 없으면 비어 있다. 확인 창에 안내
- **체형 카드 저장 글자가 깨졌을 때**: 카드 하나가 깨져도 뒤의 카드까지 잃지 않게 그 카드만 건너뛰고, 전체가 깨졌으면 원본을 `profiles_corrupt_<계정>`에 남겨 다음 저장이 덮어써도 복구할 수 있다 (탈퇴하면 같이 지움)
- **사진 분석 연속 실행**: 분석을 한 번에 하나씩만 돌린다 (`BodyPhotoPipeline.RUN_LOCK`). 한쪽이 끝나며 모델을 닫아 다른 쪽이 실패하던 문제
- **추천 서버 통신(`RecommendApi.post`)**: 예상 밖 예외도 콜백을 부르고(홈 피드가 "불러오는 중"에서 멈추지 않게), 서버가 답했는데 JSON이 아니면 "연결할 수 없습니다" 대신 "일시적인 문제가 생겼습니다. 잠시 후 다시 시도해 주십시오"(코드 502)
- **인증번호 타이머**: 이메일 변경 창을 닫으면 타이머를 멈춘다 (5분 동안 화면을 붙잡던 문제)
- **아이디 찾기·비밀번호 재설정**: 인증번호를 받은 뒤 번호·이메일·아이디를 고치면 처음부터 다시 (처음 요청한 계정이 그대로 인증되던 문제)
- **사이즈 경고창**: 떠 있는 창을 약한 참조로 들고 있는다. **장바구니 삭제**: 확인 창을 한 번 거친다
- **백업 규칙(안전장치)**: 매니페스트에 처음부터 `allowBackup="false"`가 있어 클라우드 자동 백업은 원래 꺼져 있었다(`backup_rules.xml`·`data_extraction_rules.xml`은 안드로이드 스튜디오 샘플이라 비어 있었음). 그 위에 두 파일에 앱 데이터 전부 제외 규칙을 명시해 두었다. Android 12+ 기기 간 전송에서 `allowBackup="false"`가 어디까지 막는지는 확인하지 못했고, 에뮬레이터는 백업 매니저가 꺼져 있어 백업·복원은 실제로 돌려 보지 못했다. 에뮬레이터에서 로그인이 그대로 남던 것은 백업이 아니라 APK를 지우지 않고 덮어 설치하면(업데이트로 취급) 데이터가 남는 Android 기본 동작이다(지우고 설치하거나 `adb shell pm clear com.example.capstone`이면 로그아웃 상태, 에뮬레이터로 확인)
- **계좌이체 완료 화면 가림 (11/15)**: 이체 안내의 예금주는 `홍길동 → 홍*동`, 계좌번호는 숫자 앞 4자리·뒤 4자리만 남기고 `*`로 가린다(`ui/MaskText`, 단위 테스트 `MaskTextTest` 5개). 예금주 `OOO` 자리표시자를 시연용 `홍길동`으로 바꿨다. 계좌번호를 가리면 실제로는 이체할 수 없으므로, 실제 서비스가 되면 전체 번호를 보여 주거나 복사 버튼을 달아야 한다(시연용). 에뮬레이터에서 화면 확인
- **배송 요청사항 표시·계정별 저장 (11/15)**: 결제 때 고른 요청사항을 저장만 하고 어디에도 보여 주지 않았고 계정 구분도 없었다. 이제 주문 내역(`OrderListActivity`)의 각 주문에 "배송 요청사항: …"을 보여 주고(없으면 줄 숨김), `data/DeliveryRequests`가 SharedPreferences `order_delivery_requests`의 `계정|주문번호`로 계정별 저장한다. 이메일·번호 변경 시 옮기고(`EditProfileActivity`·`LoginSession.moveOldKeys`) 탈퇴하면 지운다(`AccountData`). 예전 방식(주문번호만 키)으로 저장된 것은 처음 읽을 때 지금 계정으로 옮긴다. 에뮬레이터에 주문·요청사항을 직접 넣어 확인
- **FAQ 문구**: "문의 답변은 언제 받을 수 있습니까?"의 "입력하신 이메일과"를 뺐다(1:1 문의에는 이메일 칸이 없음). "회원 탈퇴는 어떻게 합니까?"는 "주문 내역 … 모든 정보가 삭제"라고 적혀 있었는데 실제로는 주문·반품 기록을 보관하므로, 탈퇴 확인 창과 같게 "단, 주문 내역은 관련 법령에 따라 일정 기간 보관됩니다"를 덧붙였다
- **기록을 나누는 이름을 아이디로 (11/15)**: 체형·장바구니·주문·배송지·검색 기록·요청사항·찜·추천 사용자 ID·프로필 사진·마케팅 설정 같은 계정별 기록은 `BodyProfileStore.accountKey`가 정한 이름으로 저장된다. 전에는 이메일(없으면 번호)이라 이메일·번호를 바꿀 때마다 모든 저장소가 기록을 새 이름으로 옮겨야 했고 하나라도 빠지면 기록이 사라진 것처럼 보였다(검색 기록·요청사항이 그랬다). 이제 **아이디**(`LoginSession.getUserId`)를 쓴다(`data/AccountKey.choose`: 아이디 → 없으면 이메일 → 번호 → guest, 단위 테스트 `AccountKeyTest` 5개). 아이디는 바꿀 수 없어서 이메일·번호를 바꿔도 옮길 일이 없다. 아이디 규칙(영문 소문자·숫자를 모두 포함해 4~16자)상 `guest`·전화번호·이메일과 같아질 수 없어 다른 이름과 겹치지 않는다
  - 기존 기록 옮기기: 앱을 켤 때(`LoginSession.migrateToUserId`)와 로그인할 때(`doLogin`의 `adoptOldNames`) 그 회원의 이메일·번호(하이픈 있는 것·없는 것) 이름으로 저장된 기록을 아이디 이름으로 옮긴다. 아이디 이름에 이미 기록이 있는 항목은 옮기지 않아 여러 번 해도 결과가 같다. 마케팅 수신 설정도 같이 옮긴다(`EditProfileActivity.adoptMarketingSettings`). 로그인 때 아이디를 기록 이름보다 늦게 저장하던 순서도 고쳤다(아이디를 먼저 저장)
  - 아이디를 모르는 옛 계정(`LoginSession.login` 4개 인자 방식)은 예전처럼 이메일, 없으면 번호를 쓴다. 이 경우 이메일·번호를 바꾸면 기존처럼 `EditProfileActivity.saveProfile`이 기록을 옮긴다
  - 확인: 에뮬레이터에서 이메일 이름으로 저장한 검색 기록·체형·주문(3건)·배송 요청사항·마케팅 설정·추천 사용자 ID를 만들어 두고 새 앱을 덮어 설치하니 모두 아이디 이름으로 옮겨졌고 주문 내역 화면에서 그대로 보였다. 단위 테스트 91개 중 20개 실패는 이전과 같은 `org.json` 환경 문제. 새 계정별 저장소를 만들면 `LoginSession.adoptEverything`에 `adoptAccount`를 꼭 넣을 것(빠지면 예전 기록이 안 보인다)
- **서버**: B의 `ValueError → 400` 처리에서 서버 화면에 로그를 남긴다(코드 버그로 난 ValueError도 원인을 찾을 수 있게). `app.py` 시작 문구의 `—`를 `-`로 (출력을 파일로 돌리면 cp949에서 `UnicodeEncodeError`로 서버가 안 켜졌다). `tests/test_a_connection.py`의 상품 필드 이름을 서버가 쓰는 이름(`product_id`·`clothing_type`·`product_name`)으로 고쳐 pytest 264개 모두 통과
- 하지 않은 것: 인증 메일을 같은 주소로 동시에 두 통 보내는 문제(지금 앱은 서버 메일 대신 화면에 인증번호를 보여 줘서 해당 없음), 로그인하러 갔다 화면이 다시 만들어질 때 동작이 취소되는 문제(세로 고정으로 거의 사라짐), 1:1 문의 답변(관리자 기능이 없어 시연 범위 밖)
- 확인: javac 컴파일, 앱 단위 테스트 81개 중 20개 실패(수정 전과 같은 `org.json` 환경 문제, 실패 목록이 같음), pytest 264·test_feed 41·test_integration 8·test_api 29 통과. 에뮬레이터로 회전 시 설문 유지, 검색 기록 계정별 키, 하나뿐인 현재 체형 삭제, 필터 창에서 체형 항목 없음을 확인. 장바구니 삭제 확인 창·회원가입 중 이탈·인증 타이머·아이디 찾기 재설정은 코드로만 확인(실행 안 함)

### 4-26. 주문·반품·쿠폰·리뷰 정리 (11/15, 혜림)
- 노션 "1111 기능적 수정" 반영. develop(11/14)을 feature/hyerim에 받아온 뒤 작업
- 체형: 키·몸무게·나이(`BodyInput`)를 계정별로 저장(`AccountPrefs` 설문 키와 같이 → 탈퇴 삭제·계정 이름 변경 이동). 비로그인 체형 탭은 팝업 없이 화면 안 로그인 안내(찜과 같음). 설문 화면 폰 이전 버튼 = 앞 문항(1번 문항에서만 그만두기 창)
- 검색: 띄어쓰기·대소문자 무시 (`SearchActivity.searchKey`)
- 주문 저장(`OrderActivity.completeOrder`): 상품마다 주문 1건(`orderNo`=`그룹번호-1`…, `groupNo` 공유), 배송지·결제 수단(`payMethod` card/bank, 카드사·할부)·요청사항·쿠폰명·상품 번호(`productId`, `serverProductId`)·실제 결제 금액(`paidAmount`, 쿠폰 할인은 상품 금액 비율로 나눔)을 `MyPageStore.Order`에 저장. 계좌이체는 주문접수(STATUS_PENDING)로 저장. 예전 `order_delivery_requests` 저장은 없앰. 결제 화면 사이즈 경고 없앰(장바구니 주문하기·상세 바로 구매에서만)
- 주문 내역: 같은 `groupNo`는 날짜 줄 한 번만, "주문 N건" 대신 기간 선택(`RECENT_MONTHS` 3개월 기본), 칩에 주문접수, 상품 누르면 상품 상세(`OrderDetailActivity.openProduct`, 예전 주문은 이름으로 찾음), 리뷰 쓰기 버튼 없음(내가 쓴 리뷰에서 작성). 마이페이지 주문 개수는 최근 3개월 + 주문접수 칸
- 주문 상세: 새 화면 `mypage/OrderDetailActivity` (상품·배송 정보(이름·번호 일부 가림)·결제 내역)
- 취소·반품·교환: 팝업 대신 새 화면 `mypage/ClaimRequestActivity` (사유 직접 입력 필수, 환불 계좌 카드 목록 + "+ 새 환불 계좌 등록"). 계좌이체·예전 주문은 환불 계좌 필수(`MyPageStore.needsRefundAccount`), 카드 주문은 계좌를 고르면 계좌·안 고르면 카드 취소, 입금 전 주문은 환불 없음. 고른 환불 정보는 `Claim.refund`로 저장해 취소·반품 내역에 표시. 환불 계좌 예금주는 직접 입력(회원 이름과 달라도 됨)
- 쿠폰: 결제하면 사용함(`MyPageStore.useCoupon`, 저장 키 `usedCoupons`), 주문 상품이 모두 취소되면 돌려줌. 쿠폰 종류(`CheckoutCoupons.TYPE_*`) 칩, 처음 3장 + "전체보기", 맨 아래 "완료 / 만료" → `login/CouponHistoryActivity`
- 리뷰: 별점 0.5 단위, 작성 가능한 리뷰 카드 크게
- 팝업: `AppDialog.choose`(목록 고르기)·`AppDialog.custom` 추가. 주문 내역 기간·카테고리 정렬/사이즈·카드사 더보기·사진 측정 경고·옷차림 안내를 앱 팝업 모양으로. 카테고리 대분류 제목 화살표 없앰. `dialog_claim_request.xml` 삭제
- 확인: 빌드 + 에뮬레이터로 주요 화면 확인. 단위 테스트 76개 중 20개 실패는 `org.json`·`Log` 테스트 환경 문제(이번 수정과 무관)
- (11/17) 리뷰를 쓰면 그 상품 리뷰(`capstone_reviews`)에도 저장, 수정·삭제도 같이 반영 (`data/ProductReviews`, 키는 내장 상품 `reviews_product_번호`·서버 상품 `reviews_server_서버번호`). 상품 리뷰 화면 별은 0.5 단위 그림 별(RatingBar), 상품 상세 "리뷰 보기"에 리뷰 수·평균 별점. 주문 내역 카드의 "배송 요청사항" 줄은 숨김(주문 상세에만 표시)

### 4-27. 11/16 통합 (develop)
- 합친 것: feature/hyerim 11/15(4-26 주문·반품·쿠폰·리뷰) + feature/jihyun-merge cb14154(새 15문항 설문, 4-12 참고) + feature/yeonoh 11/10~15(4-22~4-25: 사진 기기 안 처리, 사진 모델 출력 4개, KS 사이즈표, 전체 점검·세로 고정·아이디 기준 기록. 판매자 기능 없음) + feature/yubin-update 11/15 업로드(설문 결과 화면에 체형 그림 `body_*.jpg`·"피드백 보기" 버튼 `btnSurveyFeedback`, 내 체형 피드백 화면 새 디자인·스타일 그림 `style_*`)
- 겹친 부분
  - 매니페스트: 연오 세로 고정을 혜림 새 화면(주문 상세·취소/반품 신청·쿠폰 내역)에도
  - 배송 요청사항: 혜림 방식(주문 `Order.deliveryRequest`에 같이 저장)을 쓰고, 주문 내역은 값이 없을 때만 연오 `DeliveryRequests`(예전 주문)를 읽는다. 결제 때 `DeliveryRequests.save`는 부르지 않는다
  - 사진 측정 경고창: 혜림 `AppDialog` 모양 + 연오 "결과를 열면 사진 해제"(`openResultAndRelease`)
  - 유빈 업로드는 파일 통째로라 옛 버전(결과 화면 ef8e5da, 피드백 c5d5ea5) 기준으로 유빈이 바꾼 줄만 얹었다. 피드백 화면 상단바는 혜림 통일 버전 유지(유빈의 "CAPSTONE" 상단바는 안 씀)
- 확인: javac 컴파일 오류 0, 앱 단위 테스트 91개 통과(여기 검사 환경은 org.json이 들어 있어 20개 실패가 안 남), pytest 264·test_feed 41·test_integration 8·test_api 29 통과. 실제 화면은 Android Studio에서 확인 필요

### 4-28. 앱 전체 점검 후 수정 (11/21)
- 점검: 서버 테스트 전부 통과(pytest 264·test_feed 41·test_integration 8·test_api 29), 앱 빌드 성공, Pixel 6 에뮬레이터(API 35)로 홈·검색·카테고리·상품·옵션·장바구니·가입·주문(카드/계좌이체)·취소·마이페이지·체형 설문·사진 분석·서버 끊김을 직접 확인
- **주소 검색**: `assets/postcode.html`이 `t1.daumcdn.net`을 불러오는데, Kakao가 이 도메인을 2026-11-30에 종료한다고 공지한다 → `t1.kakaocdn.net`으로 바꿈
- **서버가 꺼졌을 때 홈**: 기본(더미) 상품을 보여 줄 때 체형 맞춤 토글이 켜진 채 "체형 맞춤 추천" 제목이 남던 것을, 토글을 자동으로 끄고 제목도 "취향 저격 추천"으로 바꾸고 토스트에 "체형 맞춤을 잠시 껐습니다"를 덧붙임
- **결제 화면 이메일 칸**: 쓰이지 않던 입력이라 "전자영수증 받을 이메일 (선택)"으로 이름을 바꾸고, 넣었으면 형식을 검사(`Patterns.EMAIL_ADDRESS`). 메일 발송은 아직 없어서 칸 아래에 "메일 발송은 준비 중이라 지금은 보내지 않습니다"를 적음
- **주문 취소·반품 신청**: 확인 창("신청하면 되돌릴 수 없습니다")을 거친다(`ClaimRequestActivity.sendClaim`)
- **장바구니**: 제목 숫자와 하단 "선택 상품 N개"를 "전체 선택 (n/m)"과 같은 기준(담은 줄 수·선택한 줄 수)으로 맞춤(수량은 총 상품 금액에 반영). 주문하기는 선택 확인을 먼저, 로그인 확인을 그다음에 한다
- **장바구니 담기도 로그인 필요**(찜·바로 구매와 통일, `ProductDetailActivity`). 로그인하면 원래 상품 화면으로 돌아오고 담기는 다시 눌러야 한다
- **설문 안내 문구**: 남은 문항 수에 맞게("설문 3번/2번만 더") 보이고, 15번에서는 "마지막 문항입니다! 답하고 결과를 확인해 보십시오"
- **문구 정리**: 체형 분석 화면 "15가지 질문", FAQ "15개 설문", 저장 완료 화면 "하단 체형 탭에서 확인", "골반둘레"를 모두 "엉덩이둘레"로(결과 화면·사이즈 경고·FAQ). FAQ에 남아 있던 측정선 조정 안내(화면은 삭제됨)도 지움
- **이메일 검증 통일**: 입력 위치마다 달랐던 검증(아이디 찾기·결제는 형식만, 가입은 서버 도메인 확인만, 프로필 변경은 없음)을 공용 `ui/EmailCheck`로 맞췄다. 형식(앞부분@도메인.최상위, 한글·공백·@ 두 개 거절) → 서버 `/api/email/check`로 도메인 확인 순서이고, 서버에 연결이 안 되거나 5xx면 막지 않는다. 회원가입·프로필 이메일 변경·아이디 찾기(이메일)·결제 영수증이 같이 쓴다. 선택 입력(가입 이메일·영수증 이메일)은 값을 넣었을 때만 검증한다. 단위 테스트 `EmailCheckTest`. 에뮬레이터가 멈춰 화면에서는 확인하지 못했다(빌드·단위 테스트만)
- **휴대폰 번호 입력칸 통일**: 직접 입력하는 번호칸은 회원가입 본인확인과 같은 "010 고정 + 가운데 4자리 + 끝 4자리" 칸으로 맞춘다. 공용 `login/PhoneFields`(+ `view_phone_fields.xml`)를 배송지 연락처(`AddressEditActivity`)와 아이디 찾기의 휴대폰 입력(`FindIdActivity`, 이메일로 찾을 때는 기존 한 칸)에 쓴다. 가운데 칸을 채우면 끝 칸으로 넘어가고, 끝 칸을 비운 채 지우면 가운데 칸으로 돌아간다. 010이 아닌 예전 배송지 번호는 수정 화면에서 비어 보인다. 프로필의 번호처럼 보이기만 하는 곳은 그대로. 회원가입 본인확인(`PhoneVerifyActivity`)은 기존 코드를 그대로 둠
- **찜 화면 레이아웃**: `btnWishBack` id가 두 번 있던 것(lint 오류)을 지움. 코드는 처음부터 앞의 ImageButton만 썼다
- **단위 테스트 20개 실패 해결**: PC에서 도는 JVM 테스트에는 안드로이드의 `org.json`·`Log`가 비어 있어서 실패하던 것(앱 동작과 무관). `app/build.gradle.kts`에 `testImplementation("org.json:json:20231013")`와 `testOptions { unitTests.isReturnDefaultValues = true }`를 넣어 91개 모두 통과. 이전 항목들에 적힌 "20개 실패는 org.json 환경 문제"는 이 수정 이후 해당 없음
- **서버**: 깨진 JSON 본문을 보내면 "체형 비율이 필요합니다" 대신 "요청 본문이 올바른 JSON 형식이 아닙니다"(400). `test_api.py` 1개 추가(30개)
- **공지사항**: 항상 비어 있던 목록에 공지 4개를 `MyPageStore.notices`에 직접 넣음(11/21 업데이트·사진은 기기 안 처리·이용 방법·시연용 안내). 공지 서버가 생기면 이 목록을 서버에서 받도록 바꿀 것
- 안 한 것: lint 경고(`ContentDescription` 33곳·`Autofill` 55곳 등. 앱 동작과 무관한 접근성·자동완성 개선이라 미룸)
- 추가 확인(11/21, 에뮬레이터): 주소 검색은 `kakaocdn`으로 바꾼 뒤에도 검색→결과 선택→우편번호·도로명 자동 입력→배송지 저장까지 동작(한글 입력이 안 돼 영문 건물명 "pangyo"로 검색). 사이즈 경고 팝업은 학습에 안 쓴 사람(F053, 키 156·몸무게 73·나이 50, 사진 분석 결과 허리 89.7cm)이 바지 S를 고르면 "허리둘레 89.7cm · 권장 67.5~72.5cm (작을 수 있음)"·추천 L 경고가 뜨고, 추천 L은 경고 없이 진행, 설정 "사이즈 경고 팝업"을 끄면 안 뜬다. 재진단 안내는 서버에 긍정 반응 10건(S 체형에서 피해야 할 옷 찜 6·구매 4)을 쌓고 앱에서 1건을 더 찜하면 "최근 고른 옷이 진단 결과와 많이 다릅니다. 체형을 다시 진단해 보시겠습니까?" 토스트가 뜬다. **실제 폰은 기기가 없어 확인하지 못했다**(폰은 `local.properties`의 `recommend.baseUrl`에 PC IP를 넣고 다시 빌드)

### 4-29. 키·몸무게·나이는 사진 분석 직전에 받는다 (11/21)
- 이유: 설문(골격 체형 진단)은 답(`answers`)만 서버로 보내고 키·몸무게·나이를 쓰지 않는다(`DIAGNOSIS_USE_MEASUREMENTS = False`). 이 값은 사진으로 치수를 어림할 때 기준선(`BodyPrior`)에만 쓰이는데, 설문만 하는 사람도 맨 앞에서 입력해야 했다
- `FittingActivity`(체형 분석 시작 화면): 입력칸 3개와 검증을 지우고 "설문 시작하기"만 남김. 분석 과정 안내는 3단계(체형 자가진단 → 정밀 체형 측정(선택, 키·몸무게·나이 입력 + 사진) → 체형 저장·맞춤 추천)
- 새 `ui/BodyInputDialog`(+ `dialog_body_input.xml`): 키(100~230)·몸무게(25~150)·나이(`BodyPrior.INPUT_AGE_MIN~MAX`)를 받고 `BodyInput`에 저장한 뒤 `syncActiveProfile`을 부른다. 지난번 값이 있으면 미리 채운다. 범위 밖이면 이전처럼 "어림 불가/참고용" 토스트. 쓰는 곳 3곳: 설문 결과 화면 "사진으로 정밀 분석하기"(`BodyTypeResultActivity`), 설문 카드의 "사진 분석 이어서 하기"(`MyBodyActivity.continuePhoto`), 피드백 화면의 정밀 분석(`BodyFeedbackActivity.openCameraFitting`)
- 설문만 저장한 카드는 키가 없을 수 있다: 카드 요약과 `lastSurveySummary`는 키가 없으면 "키 …" 부분을 뺀다. `BodyProfileStore.syncActiveProfile`은 카드 키가 없으면 지난번에 넣은 키(`BodyInput`)를 쓴다
- FAQ·공지의 "키·몸무게·나이를 입력하고 설문에 답하면"을 새 순서로 고침
- 확인: 단위 테스트 92개 통과(`surveyOnlyCardWorksWithoutHeight` 추가). 에뮬레이터에서 키 없이 설문 → 이대로 저장 → 카드 요약(키 없음) → 사진 분석 이어서 하기 → 입력 창(빈 칸, 검증 토스트) → 사진 화면에 입력한 키 표시, 설문 → 사진으로 정밀 분석(미리 채워진 값) → 사진 분석 결과까지 확인

### 4-30. 남아 있던 문제 5건 수정 (11/21)
- **(임시) 결제 후 3일이 지나면 자동 배송완료**: 배송 서버가 없어 주문이 계속 결제완료로 남아 반품·교환 신청과 리뷰 작성(배송완료만 가능)에 갈 수 없었다. `MyPageStore.advanceDeliveries`가 주문 목록·개수·검색·리뷰 대상을 읽을 때 결제완료·상품준비중·배송중 주문 중 주문일로부터 `DELIVERY_DAYS`(3)일이 지난 것을 배송완료로 바꿔 저장한다(주문접수·취소·반품/교환 중은 안 건드림). 실제 배송 연동이 생기면 이 처리를 지우고 서버 상태를 쓴다
- **반품·교환은 배송완료 후 7일 이내**: 배송완료일(= 주문일 + 3일)부터 센다(`MyPageStore.RETURN_DAYS`, `isReturnPeriodOver`). 지나면 "반품·교환 기간이 지났습니다" 안내. FAQ도 "배송완료 후"로
- **쿠폰 적용 범위**(`CheckoutCoupons`): 뉴베러 신상품 쿠폰 = 신상품(`DummyData.isNew`), 겨울·가을 긴소매 쿠폰 = 상의 중 반팔·민소매가 아닌 것, 전상품 5% = 전체. 할인은 쓸 수 있는 상품 금액만으로 계산하고, 쓸 수 없으면 "이 주문 상품에는 쓸 수 없습니다"로 표시(`OrderActivity.couponLines`)
- **체형 카드에 몸무게도 저장·표시**: 카드에는 키와 저장 날짜만 있어서 측정 당시의 몸무게를 알 수 없었고, 몸무게가 변했는지 비교할 수 없었다. `Profile.weightKg`를 추가해 사진 측정 저장 때 입력한 몸무게(`BodyInput`)를 카드에 남기고 '내 체형 관리' 카드 요약에 "키 · 몸무게 · 체형 · 날짜"로 보여 준다(설문만 한 카드·예전 카드는 값이 없어 생략). 나이는 몇 해에 한 번 바뀌는 값이라 카드에 저장하지 않는다(입력 창과 치수 어림에는 그대로 쓴다). 이름 변경 같은 저장은 기존 값을 그대로 둔다. 다시 분석하면 새 값으로 바뀐다. 단위 테스트 `cardKeepsWeightUntilRemeasured`
- **사진 다시 분석하기**: 치수까지 측정한 체형 카드에 "사진 다시 분석하기 ›" 추가(`MyBodyActivity.remeasurePhoto`). 확인 → 키·몸무게·나이 입력 창 → 사진 분석 → 저장하면 그 카드의 이름·설문·골격은 그대로 두고 키·치수만 새 값으로 덮어쓴다(`MeasurementSession.remeasure`, `PhotoMeasurementActivity.remeasureIntent`). 설문만 한 카드의 "사진 분석 이어서 하기"와 구분
- 확인: pytest 264·test_api 30·test_feed 41·test_integration 8, 앱 단위 테스트 102개 통과(`CheckoutCouponsTest`·`ReturnPeriodTest` 추가). 에뮬레이터에서 배송완료 후 7일 지난 주문 반품 막힘/1일 지난 주문은 신청 화면, 쿠폰(바지는 둘 다 사용 불가·신상 스커트는 신상 쿠폰만 −12,300원), 사진 다시 분석(같은 카드 유지·키 156→160·치수 교체)을 확인. 긴소매 상의(베이직 셔츠 19,000원)는 겨울 긴소매 쿠폰 "이번 주문 할인 -5,700원"·신상품 쿠폰 "이 주문 상품에는 쓸 수 없습니다"로 보이고 적용됨을 에뮬레이터에서 확인

### 4-31. 11/23 통합 (develop)
- 합친 것: feature/hyerim 11/17(리뷰를 상품 리뷰에 연결, 4-26) + feature/jihyun-merge 11/16(서버 설문 채점 새 15문항 `SURVEY15`·`"version": 2`, 4-12) + feature/yeonoh 11/19~22(4-28~4-30: 앱 전체 점검, 문구 말투, 키·몸무게·나이를 사진 분석 직전에, 반품 7일·쿠폰 범위·사진 다시 분석, 체형 카드 몸무게, 오류 안내 문구) + feature/yubin-update 11/18~22 업로드
- 겹친 부분
  - 서버 설문 채점: 연오는 같은 작업을 했다가 "A 담당에게 맡긴다"며 되돌렸으므로 **지현 버전**(`body_profile.SURVEY15`)을 쓴다. 앱도 지현 방식대로 answers에 `"version": 2`를 붙인다. 서버 오류 문구는 개발자용이라 합쇼체
  - FAQ "체형 분석은 어떻게 하나요?": 연오 순서(설문 뒤에 키·몸무게·나이) + 지현 "7번부터 여기까지 하고 결과보기" 안내
  - `BodyProfileSurveyTest`: 테스트가 설문 저장을 흉내 낼 때 설문 버전(`AccountPrefs.SURVEY_VERSION`)도 저장하도록 고침(지현의 "버전 없는 옛 답은 읽지 않음" 때문에 8개 실패하던 것)
  - 유빈 업로드는 파일 통째로라 가장 가까운 옛 버전 기준으로 바뀐 줄만 얹었다: 사이즈 경고 **팝업을 없애고** 상품 상세에 안내 문구(`textSizeFitNotice`, 추천 사이즈 빨간 글씨)를 항상 보여 줌, 장바구니 주문하기의 사이즈 경고 팝업 삭제, 체형 설정의 "사이즈 경고 팝업" 줄 숨김, FAQ 문구, 내 체형 피드백의 추천 인물 사진(`celebrity_*` 9장, 약 19MB). 유빈 코드에서 빠졌던 "추천 사이즈 표시" 설정 확인은 다시 넣었고, 새 안내 문구는 해요체로 맞춤
  - 추천 인물 사진 칸(`imgCelebrity1~3`, "나와 비슷한 체형의 스타일 아이콘")이 든 `activity_body_feedback.xml`은 유빈이 11/22에 **main**에 올렸다(61dfea9). develop에 같은 내용을 얹었고 main은 그대로 둠
  - 주의: 실제 연예인 사진이라 초상권·저작권을 확인해야 하고, 9장이 19MB라 앱 크기가 커진다
- 확인: javac 컴파일 오류 0, 앱 단위 테스트 102개 통과, pytest 274·test_feed 41·test_integration 8·test_api 30 통과. 실제 화면은 Android Studio에서 확인 필요

### 4-32. 사용자 관점 점검 후 화면 정리 (11/23)
- 점검: 새로 설치한 사용자처럼 전 기능을 따라가며 아쉬운 점 18개를 정리했다. 상품 정보 부족(데이터)과 배송지 빈 폼(원래 동작)은 제외하고 아래를 고쳤다. 에뮬레이터(Pixel 6, API 35)로 화면 확인
- **주문 완료**(`OrderCompleteActivity`): 주문번호·주문 상품(옵션·수량)·배송지를 보여 주고 "주문 상세 보기" 버튼(`OrderDetailActivity.newIntent`)을 둠. 주문을 못 찾으면 요약은 숨김
- **체형 결과**(`BodyTypeResultActivity`): "이 결과를 어떻게 할까요?"(정밀 분석·이대로 저장·나가기)를 "다시 검사하기" 위로 올림. 상단 뒤로 가기(`btnResultBack`)는 나가기와 같은 확인 창
- **회원가입 인증번호**(`PhoneVerifyActivity`): 화면 문구 대신 아이디 찾기·프로필과 같은 `AuthCode` 안내 창 + 입력칸 오른쪽 남은 시간 + "재전송"으로 통일. 번호를 고치면 인증을 처음부터. 회원가입 폼의 휴대폰은 010-0000-0000으로 표시(저장은 숫자만)
- **회원가입 폼**: 약관 블록을 맨 위로 올림(`activity_signin.xml`). 생년월일·성별 저장은 보류(서비스가 여성 전제라 성별 칸 정리와 함께 나중에)
- **뒤로 가기는 ‹ 아이콘(`ic_back`) 하나로 통일**: 카드 결제(`activity_card_payment.xml`)와 로그인 안내(`view_login_required.xml`)가 글자 "‹"(36sp)를 쓰던 것을 `ImageButton`으로 교체, 카드 결제 상단바는 다른 화면과 같은 48dp + 위 12dp
- **비밀번호 변경**(`ChangePasswordActivity`): 상단바와 겹치던 본문 제목·"변경하지 않으려면 비워두세요" 삭제, 안내를 "현재 비밀번호를 확인한 뒤 새 비밀번호로 바꿔요."로. 칸을 비우고 저장하면 조용히 닫히던 것을 "현재/새 비밀번호를 입력해 주세요" 안내로 바꿈(바꾸지 않으려면 뒤로 가기)
- **휴대폰 번호 변경 허용**(`EditProfileActivity.editPhone`, `dialog_phone_change.xml`): 예전엔 번호가 아이디 역할이라 수정 불가였지만 지금은 아이디가 따로 있고 기록 이름도 아이디(4-25)라 바꿔도 옮길 것이 없다. 프로필의 "변경" → 새 번호(`PhoneFields`) → 인증번호 받기(안내 창·타이머·재전송) → 인증확인. 지금 번호와 같거나 다른 회원이 쓰는 번호는 인증번호를 보내기 전에 막고, 번호를 고치면 인증을 처음부터. 4-13·4-19의 "휴대폰 번호는 바꿀 수 없음" 설명은 이 항목으로 바뀜
- **측정 결과**(`MeasurementResultActivity`): 입력한 몸무게를 "키" 아래에 "몸무게 N kg"로 표시(값이 없으면 줄 숨김)
- **사진 분석 실패 문구**(`PhotoMeasurementActivity`): 전신이 아닌 사진을 넣으면 "정면 사진 분석 오류: 사람을 찾지 못했습니다."처럼 개발자용 합쇼체 문구가 그대로 보였다. 이제 사용자에게는 "정면 사진에서 사람을 찾지 못했어요. 머리부터 발끝까지 보이는 전신 사진을 골라 주세요."(다른 실패는 "…분석하지 못했어요. 다른 사진으로 다시 시도해 주세요.")로 보이고, 원인은 로그(`PhotoMeasurement`)에만 남긴다
- **문구 정리**: ① "해주세요"를 "해 주세요"로 통일(앱 화면 문구 전체, 약관 제외) ② 긴 비밀번호 규칙 안내가 토스트에서 잘리던 것을 "영문·숫자·특수문자 중 2가지 이상으로 8~16자를 입력해 주세요."로 줄임(`PasswordRule`·가입·비밀번호 변경) ③ 취소·반품 안내: 주문 취소는 주문접수·결제완료 상태에서 가능하다고 맞춤(`MyPageStore.canCancel`). "단순 변심 반품/교환은 왕복 배송비가 부과돼요" 문구는 그대로 둔다 — 반품 배송비를 사용자가 낼지 판매자가 낼지는 아직 정하지 않아 보류(지금 앱은 배송비를 받지 않고 환불 금액도 상품 금액 그대로라 문구와 동작이 다르다. 정해지면 문구와 환불 계산을 같이 고칠 것) ④ 알림 설정 토스트 "수신에 동의했어요/수신을 거부했어요"
- **비로그인 장바구니**(`CartActivity.showCartProducts`): 찜 화면처럼 `LoginRequiredView`("장바구니는 로그인 후 이용할 수 있어요.")를 보여 주고 제목 글씨·하단 주문 버튼은 숨김. 담기·바로 구매가 로그인 필요라 비로그인에는 보여 줄 장바구니가 없다. 로그인했을 때 화면은 그대로
- 찜 카드는 원래도 눌러서 상품 상세로 이동한다(`ProductAdapter`가 찜·검색·카테고리 모두 같은 클릭 처리). 서버 상품이 가격 0원이면 찜 카드에 가격이 안 보이는 것은 데이터 문제
- 확인: javac 컴파일·앱 단위 테스트 통과. 에뮬레이터에서 위 화면을 직접 확인. 측정 결과의 몸무게 표시는 사진 분석을 돌리지 못해 코드로만 확인했다

### 4-37. 시연 상품 270개를 저장소에 넣음 (12/10)
- 사용자 결정(연오): `recommend/data/demo270/`(products.json + ETRI 사진 270장, 약 25MB)을 커밋한다. 4-33·4-35의 "저장소에 넣지 않는다"는 이 폴더에 한해 바뀜
- 사진은 모두 ETRI 원본 그대로(`data_source: etri`). 상품 정보는 시연용으로 만든 것이고 사진은 비슷한 것을 골라 붙여 모양·색이 다를 수 있다
- ETRI 데이터 페이지의 라이선스 표시는 CC BY-NC-ND(12/10 확인): 출처를 밝히고 비영리로, 고치지 않고 나누는 것은 허용. 사진 속 쇼핑몰의 권리는 페이지에 없음(미확인)
- 쓰는 법: `items_file.txt`에 그 `products.json` 경로를 적는다

### 4-12. 체형 채점은 서버 한 곳 (12단계)
- 팀 결정(10/24): 설문 채점을 **서버(A 파트 `body_profile.classify`) 하나**로 통일. 앱(`BodyTypeActivity`)의 자체 채점(문항별 1점·q6·q7 2배)은 삭제
  - 이유: 같은 답인데 앱 결과 화면과 서버 진단(홈 추천)이 달랐다 — 답 조합 2,187개 중 578개(26%), `sample.csv` 30명 중 6명. 정확도도 서버가 높았다(30명 기준 설문만 83% vs 앱 77%, 표본이 작아 확정은 아님)
- `POST /api/diagnose` `{"answers", "measurements"(선택)}` → `{"ok", "primary", "secondary", "ratios", "confidence", "is_mixed", "used_measurements", "notice"}`. 저장하지 않는다
- `feed_api.diagnose()`: /api/diagnose와 /api/feed·/api/feed/scroll이 같이 쓴다. **치수가 이상하면(범위 밖·빠짐) 400 대신 설문만으로 진단**하고 notice에 이유. 설문 답이 틀린 경우만 400. 치수가 객체가 아니면 400
- 앱: 설문 마지막 "결과 확인" → `RecommendApi.diagnose`(답 + `cameraMeasurements`) → 서버 결과로 `BodyTypeResultActivity` (체형 + 비율 % + 혼합형 안내). 서버에 못 붙으면 답만 저장하고 "다시 시도/나중에" 창
- (11/15, 지현) **앱 설문을 새 15문항(A·B·C 글자 보기, 사진 없음)으로 바꿈**. 질문 위 "n / 15" + 게이지(1~9 검정·10~12 초록·13~14 주황·15 노랑) + "%", 10~12번 "조금만 더 하면 설문이 완성돼요!", 13~15번 "설문 3번만 더 하시면…". 7~14번에 "여기까지 하고 결과보기"(그 문항까지 답한 7~14개로 진단), 15번은 "결과 확인". 저장된 답은 7~15개(`BodyProfileStore.SURVEY_MIN/MAX_ANSWERS`)
  - 서버 채점(11/15 추가): 앱이 answers에 `"version": 2`를 붙여 보내면 `body_profile.SURVEY15`로 채점, 없으면 옛 7문항 `SURVEY` 그대로(sample.csv·evaluate.py·기존 테스트 영향 없음). A=S·B=W·C=N 2점, 가중치 Q3 어깨·Q14 전체 실루엣 1.5(옛 Q1·Q6처럼), **Q15 어울리는 옷 0.5**(몸이 아니라 취향으로 답할 수 있어서), 나머지 1.0. 답한 문항(7~15개, 앞에서부터 이어서)의 최고점으로 나눔. 동점이면 Q14 → Q3 → 마지막 문항부터 거꾸로 본 답 순 → 무작위 답에서 세 체형이 1/3씩(7문항 전 조합 729·729·729). 테스트 `tests/test_a_survey15.py` 10개
  - 앱은 버전 없는 예전 답(옛 7문항)을 읽지 않는다(`BodyProfileStore` 카드의 `surveyVersion`, `AccountPrefs.SURVEY_VERSION`) → 예전 카드는 저장된 골격 이름 100%로 추천
  - 가중치는 임시값. 새 문항 정답 데이터(sample.csv 같은 것)가 아직 없어 정확도는 못 쟀다
  - `lastSurveyType`은 이제 서버 진단 결과만 저장 (진단 전이면 없음 → `lastSurveySummary`는 "진단 전"). `MeasurementResultActivity`의 `finalBodyType`도 `/api/diagnose`를 쓴다
- **팀 결정(10/24): 카메라 치수는 진단에 섞지 않고 설문만** — `rec_config.DIAGNOSIS_USE_MEASUREMENTS = False`. 서버는 치수가 와도 무시하고(`used_measurements` false), 앱도 안 보낸다(`loadFeed`·`diagnose`·`finalBodyType`). `RecommendApi.cameraMeasurements`는 다시 켤 때를 위해 남김
  - 이유(10/24 분석): 치수 점수만으로는 sample.csv 내추럴 1/10, 애매한 설문에 치수를 더하면 웨이브 32→49%·내추럴 33→19%로 쏠림. 내추럴용 치수 지표가 약하고(최대점 N 1.1 / W 2.25), 기준 구간이 좁아(상체÷다리 0.5511~0.5639) 1cm 오차로 뒤집힘
  - 설문만 정확도(sample.csv 30명): 튜닝 21명 81.0%, 테스트 9명 88.9%, 전체 83.3% (S 8/10 · W 9/10 · N 8/10). 답 습관에 따른 쏠림은 아래 '보기 순서' 참고
- 홈 체형 입력(`RecommendApi.bodyInput`, 10/31 통합): ① 대표 체형 카드에 저장한 설문 답(`BodyProfileStore.Profile.surveyAnswers`, 혜림) → 서버가 진단 ② 옛 카드라 답이 없으면 카드의 골격 이름 100% ③ 대표 체형이 없으면 최근 설문 답
  - 설문을 다시 해서 서버 진단이 오면 `BodyProfileStore.updateActiveSurvey`가 대표 카드의 설문 답·골격 이름도 바꾼다 → 결과 화면과 홈 체형이 항상 같다 (전에는 카드가 측정 저장 때 값에 고정돼 홈이 예전 체형을 보였음)
  - 서버에 연결이 안 되면 결과 화면은 앱 채점으로 대신하지 않고 "다시 시도/나중에" 창 (팀 결정 그대로. 혜림 브랜치의 앱 채점 대체는 합칠 때 뺐음)

### 4-13. 앱 계정·주문·쿠폰 (11/01)
- 휴대폰 번호는 `LocalAccounts.normalizePhone`으로 010-0000-0000 모양 하나로 저장 → 하이픈 유무와 상관없이 같은 계정. 다른 형식으로 저장된 체형·설문·찜·사진은 로그인·앱 시작 때, 지금 계정에 기록이 없을 때만 옮긴다 (`LoginSession.adoptOldPhoneData`)
- 로그인은 가입한 비밀번호만 통과: `data/LocalAccounts`가 회원을 기기(SharedPreferences `local_accounts`)에 PBKDF2 해시로 저장. **가입한 기기에서만 로그인된다.** 서버 users 표와 연결되면 대체할 임시 저장소. 가입을 마치면 바로 로그인된다. 가입 화면(11/06): 본인확인은 `010`-XXXX-XXXX + 화면에 보여 주는 4자리 인증번호(문자 발송 서비스가 없어서), 맞아야 "다음". 아이디 = 영문 소문자+숫자 4~16자, 비밀번호 = 영문·숫자·특수문자(`LocalAccounts.PASSWORD_SPECIALS`만) 중 2가지 이상 8~16자 — `LocalAccounts.isValidId/isValidPassword`로 가입·마이페이지 비밀번호 변경이 같이 검사. 이메일 선택 입력, 생년월일은 1940~올해 드롭다운 + 그 달에 있는 날만, 성별은 여성만. 프로필 수정(11/07): 휴대폰 번호는 바꿀 수 없음(변경 버튼 없음), 이메일 변경은 `[앞부분]@[도메인]`(`ui/EmailDomainInput`, 가입 화면과 같이 씀) → 인증 메일 → 메일 속 링크 클릭 → "인증확인"이어야 저장. 서버 `email_verify.py`(POST /api/email/send·status, GET /api/email/confirm, 기록은 메모리, 테스트 `tests/test_email_verify.py`). 메일 계정은 맨 위 `email_smtp.txt`(깃에 없음) 또는 SMTP_ 환경변수 — 없으면 503. 이메일 도메인 존재 확인: 서버가 DNS(MX, 없으면 A)로 @ 뒤 도메인이 있는지 본다 — 가입 이메일(선택)은 POST /api/email/check, 인증 메일 발송 전에도 같은 확인. 인터넷이 안 돼 확인 못 하면 막지 않는다. 1:1 문의는 답변 받을 이메일 칸 없음(답변은 앱 문의내역), 문의내역을 누르면 상세 창. 약관 5개 "내용보기" → `TermsActivity`(내용은 `res/raw/terms_*.txt`, 임시 문안이라 실제 서비스 전 검토 필요) 생년월일·성별은 아직 저장하지 않는다. 이메일 로그인은 프로필에 이메일을 등록한 뒤에 된다. 비밀번호 재설정은 핸드폰 번호·이메일 중 고르는 화면(`ResetPwMainActivity`) → 입력 화면(`ResetPwActivity`, `EXTRA_BY_PHONE`). 인증번호는 아직 가짜(4자리면 통과)
- 휴대폰 번호는 `LocalAccounts.normalizePhone`으로 **숫자만(01012345678)** 하나로 저장 → 하이픈 유무와 상관없이 같은 계정 (11/06에 하이픈 포함에서 숫자만으로 바꿈. 화면에는 `LocalAccounts.formatPhone`으로 010-0000-0000 모양을 보여 줌). 다른 형식으로 저장된 체형·설문·찜·사진은 로그인·앱 시작 때, 지금 계정에 기록이 없을 때만 옮긴다 (`LoginSession.adoptOldPhoneData`)
- 로그인은 가입한 비밀번호만 통과: `data/LocalAccounts`가 회원을 기기(SharedPreferences `local_accounts`)에 PBKDF2 해시로 저장. **가입한 기기에서만 로그인된다.** 서버 users 표와 연결되면 대체할 임시 저장소. 가입을 마치면 바로 로그인된다. 생년월일·성별은 아직 저장하지 않는다. 이메일 로그인은 프로필에 이메일을 등록한 뒤에 된다. 비밀번호 재설정은 핸드폰 번호·이메일 중 고르는 화면(`ResetPwMainActivity`) → 입력 화면(`ResetPwActivity`, `EXTRA_BY_PHONE`). 인증번호는 아직 가짜(4자리면 통과)
- 결제 완료 → 체크한 상품만 장바구니에서 뺀다 (`DummyData.removeOrderedFromCart`). 주문 화면·주문 내역 옵션은 고른 값 그대로 (`Product.getOptionLabel`, 여러 상품이면 `이름: L / NAVY, …`)
- 기간 지난 쿠폰은 보유 탭에서 빠지고 받기 버튼은 "기간만료" (`CouponExpiry`). 레이아웃의 가짜 보유 쿠폰 카드 3장 삭제. 받기 쿠폰 중 뉴베러 신상품(2026.12.30까지)·겨울 긴소매(2026.11.30까지)는 받을 수 있고 전상품 5%는 만료 상태

## 5. 정답 테스트 (반드시 통과)

`python -m pytest` (맨 위에서) — 386개 모두 통과 (pytest.ini가 tests/만 모은다. recommend/ 테스트는 아래처럼 따로 실행).
`cd recommend && python test_feed.py` — 현재 41개 통과 (C 로직, 임시 매칭 기준 손계산. 토글 OFF 6개 포함).
`cd recommend && python test_integration.py` — 현재 8개 통과 (A+B+C 연결).
`cd recommend && python test_api.py` — 현재 32개 통과 (Flask 필요: `pip install -r requirements.txt`).
`TEST_DATABASE_URL=postgresql://postgres@127.0.0.1:5432/postgres python recommend/test_db.py` — 현재 10개 통과 (로컬 PostgreSQL. **Supabase 주소 넣지 말 것**).

아래 표의 숫자는 **임시 매칭 기준**이다 (test_feed.py). 실제 B 연결 값은 B의 가중치를 따르므로 test_integration.py가 "C 결과 = B 결과"인지로 확인한다.

| 테스트 | 정답 |
|---|---|
| 스트레이트(S 1.0, 단일형) 칼라 셔츠, 가을 | 체형 0.875, 트렌드 0.9, 최종 **0.785** |
| 스트레이트 단일형 러플 블라우스 | **제외** (avoid_tags = ["ruffle"]) |
| 혼합형(S 0.5/W 0.45/N 0.05) 러플 블라우스, 가을 | 제외 안 됨, 체형 0.51875, 최종 **0.48125** |
| 칼라 셔츠 + pref {"collar": 1.0} | 최종 **0.91** |
| 스트레이트 상위 8개 | 칼라 셔츠·센터프레스 슬랙스·H라인 스커트 포함 |
| rank: 상의 a·b·c + 하의 d | a, b, **d**, c (상의 3연속 방지) |
| rank: collar 대표 태그 5개 + 다른 1개 | collar 3개 + 다른 1개만 |
| 스트레이트(S 1.0) 홈 "상의" 섹션 | t01 0.785, t02 0.77, t03 0.7025, t04 0.63125 |
| 스트레이트(S 1.0) 추천 코디 | t01+b02 0.883125, t02+b02 0.875625, t03+b02 0.841875 |
| 웨이브(W 1.0) 추천 코디 1위 | t04 크롭 니트 + b04 하이웨이스트 슬림 팬츠 0.804375 |
| 칼라 셔츠 추천 이유 | "칼라가 목선을 세워 주고, 몸에 맞는 핏이 라인을 정돈해 줍니다." |
| 크롭 니트 구매 5번 | 최종 점수 +0.125 |
| 재진단 | 긍정 20개 중 피해야 할 옷 10개 → True, 9개 → False, 긍정 9개 이하 → False |
| 스크롤 첫 묶음 | rank 결과와 같음 |
| 스크롤 collar 5개 + 다른 1개, 묶음 4 | c1 c2 c3 z / c4 c5 (밀린 옷은 다음 묶음) |
| 스크롤 끝까지 | 제외 안 된 옷이 전부 정확히 한 번씩 |
| 토글 OFF 칼라 셔츠, 가을, 기록 없음 | 0.5×0.8 + 0.3×0.5 + 0.2×1 = **0.75** |
| 토글 OFF + pref {"collar": 1.0} | **0.9** |
| 토글 OFF 순서 (가을, 기록 없음) | b03, t08, b06, t01, t11 … 30개 전부 (제외 없음) |
| 스크롤 shown = [c2, nope, c1] (collar 5개 + z, 묶음 4) | c2 c1 c3 z / c4 c5 (보여 준 순서 고정, 없는 id 무시) |
| 취향 창: 찜 10번(a) + 클릭 40번(b) / 클릭 50번(b) | {a 1.0, b 1.0} / {b 1.0} (a는 창 밖) |
| 토글 OFF "자주 본 스타일" | 취향 0.55(찜 1번) → 안 붙음, 0.65 → 붙음 |

새 단계를 만들면 그 단계의 정답 테스트를 손으로 계산해 `test_feed.py`에 추가한다. 기존 정답값은 고치지 않는다(사람이 명시적으로 요청한 경우만 예외).

## 6. 코딩 규칙

- 한 번에 한 단계만 만든다. 끝나면 `python test_feed.py` 통과를 확인한다
- 3장 함수 모양(이름·입력·출력 키)은 바꾸지 않는다
- 숫자(비중·보너스·임계값)는 `rec_config.py`에만 둔다
- 외부 라이브러리 없이 파이썬 표준 라이브러리만 쓴다 (Flask는 7단계 API에서만, psycopg는 store.py PgStore에서만 — DB 주소가 없으면 불러오지 않는다)
- 주석과 출력 메시지는 한국어
- 오류 안내(앱): 사용자에게는 "연결에 실패했어요. 잠시 후 다시 시도해 주세요."처럼 서버·DB·오류 코드 같은 내부 말 없이 실패했다는 것과 할 일만 알린다(`RecommendApi.MSG_*`). 서버가 400대 오류로 보내는 개발자용 문구는 화면에 쓰지 않고 "문제가 생겨 요청하지 못했어요…"로 바꿔 보여 준다(`userMessage`). 홈 스크롤 중 실패는 앱이 알아서 다시 불러오므로 "잠시만 기다려 주세요"
- 문구 말투: **사용자에게 보이는 문구(앱 화면·토스트·안내 창·FAQ·공지, 추천 이유, 사용자에게 가는 메일·안내)는 "~해요" 체**로 쓴다 (딱딱하지 않게). **개발자·관리자에게 보이는 문구(서버 로그·콘솔 출력, 예외·검증 오류 메시지, API 요청 오류, 앱 로그)는 "~입니다" 체(합쇼체)**로 쓴다 (전문적으로). 합쇼체의 요청은 "~해 주십시오", 질문은 "~합니까". 약관(`res/raw/terms_*.txt`)은 격식체 그대로 둔다
- 가상 피팅 코드는 다른 저장소에 있다. 이 저장소에서 그쪽 코드를 복사해 오지 않는다

## 7. 임시값 (나중에 다시 맞출 것)

치수 구간 기준, 비중 0.60/0.25/0.15, 태그 점수 +2/−3, BODY_SCALE 8, 코디 보너스 0.10, 학습 가중치는 모두 임시값이다.
실제 아바타·사용자 데이터를 모은 뒤 조정한다. 스타일 가이드는 통용 이론 기반이라 전문가 감수가 필요하다.

## 8. 발표 대비 핵심 함수

`final_score`(최종 점수), `rank`(정렬·다양성), `home_feed`(홈 구성) 세 개는 사람이 직접 설명할 수 있어야 한다.

## 9. 진행 체크리스트

- [x] 1단계: 가짜 상품 30개, rec_config.py, fake_matching.py
- [x] 2단계: final_score, score_all + 정답 테스트 9개
- [x] 3단계: rank (정렬 + 다양성) + 테스트 7개
- [x] 4단계: home_feed (홈 섹션, "추천 코디"는 5단계에서 채움) + 테스트 3개
- [x] 5단계: outfits (코디 조합) + 테스트 3개, home_feed "추천 코디" 채움
- [x] 6단계: reason, update_pref, need_rediagnosis + 테스트 6개
- [x] 7단계: Flask API (/api/feed, /api/feed/event) + test_api.py 6개
- [x] 8단계: 홈 화면 무한 스크롤 (feed_order, /api/feed/scroll, /feed-demo) + 테스트 7개
- [x] 안드로이드 연결 준비: app.py가 같은 네트워크에서 접속 허용, 오류 전부 JSON, 잘못된 입력 500 → 400, 안드로이드_연결가이드.md
- [x] 앱(안드로이드) 홈을 /api/feed/scroll·/api/feed/event에 연결 (4-10, feature/seoyeon-android-connect)
- [x] Android Studio 에뮬레이터에서 실제 실행 확인 (Pixel 6 API 35: 홈에 서버 상품·추천 이유·토글 표시)
  - API 37 에뮬레이터는 친구들 3D 라이브러리(Filament)가 16KB 페이지를 지원하지 않아 앱이 꺼진다 → API 35(16KB 아닌 이미지)로 실행
- [x] 서버 상품의 옵션·장바구니·바로 구매 (4-14). 사진은 image_url이 오면 표시 — DB에 사진 주소 넣기는 남음
- [x] 11단계: DB 저장 (store.py, Supabase) — 상품을 DB에서, 체형·반응을 body_profiles·user_events에. test_db.py 8개
- [x] Supabase 프로젝트(서연 계정, 조직 hanyang-capstone, 싱가포르) 만들고 db.sql 실행, seed_db.py로 시연 상품 30개 → 서버 "데이터 DB" 연결 확인
  - 접속 주소는 Session pooler(`aws-0-ap-southeast-1.pooler.supabase.com:5432`). 비밀번호는 각자 database_url.txt에만
- [x] 상단 탭·카테고리·검색·장바구니에 서버 상품 합침 (4-14). DummyData 40개는 그대로 같이 보임 — 뺄지는 팀 결정
- [ ] 로그인 사용자와 추천 user_id(app-…) 연결 (로그인이 서버·DB와 연결된 뒤)
- [ ] 실제 상품 데이터(products + product_tags) 넣기, popularity 산식 정하기
  - (11/14) 네이버 쇼핑 검색 API가 2026-07-31 종료 → 3명이 50개씩 직접 수집. 나눔은 `recommend/상품수집_가이드.md`, 양식은 `recommend/data/collect/상품수집_양식.xlsx`(팀원은 상품명·가격·링크·사진 주소·상품 설명만 붙여 넣음, 태그는 설명에서 자동). DB 넣는 스크립트는 아직
- [ ] B 파트 server.py의 상품 저장소는 아직 메모리 (B API를 쓸 때만 해당)
- [x] A·B·C 통합 (feature/integration): matching_b.py로 B 연결, app.py 통합 서버, /api/feed에 설문 answers 입력, 상품 태그를 B 이름으로, test_integration.py 8개
- [x] 9단계: 홈 화면 토글 ON(골격 맞춤)/OFF(일반 쇼핑몰) — general_score, mode 인자, 테스트 9개
- [x] 12단계: 체형 채점을 서버 하나로 (/api/diagnose, 앱 채점 삭제) + 카메라 치수는 진단에 안 씀(설문만) — test_api 3개 추가
- [x] 버그 수정(10/26, feature/seoyeon-bugfix): 스크롤 겹침·빠짐(shown), DB 연결 풀·왕복 줄이기, 취향 최근 50개, "자주 본" 기준 0.65, NaN 비율 400, 503 문구, 스크롤 실패 시 다시 시도, profile.is_mixed·page 입력 검사 — test_feed 3·test_api 3·test_db 1 추가
- [x] 10/31 통합(feature/integration-1031): main + feature/seoyeon + feature/jihyun-merge(찜 한 번만·재진단·구매반품·요청 줄·상품 정보 갱신) + feature/hyerim(장바구니·마이페이지·계정별 저장·서버 주소 설정·대표 카드 설문 답). 겹친 수정(NaN·DB 문구·스크롤 다시 시도)은 하나만 남김. 개발용 데모 체형·치수 수정 화면(BodyEditActivity) 삭제는 유지 — main에서도 데모 버튼으로만 열리던 화면
- [x] 11/03 통합(feature/integration-1103): feature/hyerim(서버 상품을 카테고리·검색에, 주문·결제·장바구니·찜) + feature/jihyun-merge(기기 계정·비밀번호 해시·쿠폰 기간·주문 옵션) + feature/yeonoh 중 판매자 기능을 뺀 수정(사진 모델 측정 뒤 메모리 해제, 사진 분석 실패 안내, 안드로이드 7 호환 tint·padding, 안내 문구). **판매자 센터·판매자 API·사진 올리기는 화면 설계 전이라 넣지 않음** (feature/yeonoh에 남아 있음). feature/yubin-update는 지현 장바구니와 내용이 같아 넣지 않음
- [x] 장바구니 저장(4-15): 앱을 꺼도 남음·계정별·옵션별 줄·주문한 줄만 빼기, 배송비 무료 — CartStoreTest 8개
- [x] 설문만 해도 체형 저장(4-16), 오래된 비로그인 설문은 새 계정으로 안 옮김, 측정 화면 나가기·시작 버튼 회색, 결과 화면 3가지 선택(정밀 분석·이대로 저장·나가기), 체형 여러 개 저장·현재 체형 선택, 체형분석 탭=내 체형관리, 설문 카드 사진 분석 이어서 하기 — BodyProfileSurveyTest 12개 (feature/seoyeon, main 아님)
- [x] 홈·찜·상품 상세 정리(4-17): 찜 중복, 내장 상품 찜 저장, 상단 탭 3개, 토글 조건, 전체 상품, 하단 홈·뒤로가기 — LocalLikesTest 4개
- [x] 옵션 창·장바구니·찜 정리(4-18): 옵션 창에서 바로 담기·구매, 찜·장바구니 로그인 화면, 수량 99개, 0원 차단, 장바구니 상품 상세 이동
- [x] 11/10 통합(4-21): 연오·혜림·지현 11/09~10 수정
- [x] 11/08 통합(4-20): develop 브랜치에 서연·혜림·지현·연오(판매자 제외)·유빈 합침
- [x] 1109 UI 수정(4-21): 상단바 통일·고정, 아이콘, 필터 칩, 2·3열 보기, 검색·찜·장바구니·마이페이지·쿠폰·결제 화면 정리
- [x] 주문·반품·쿠폰·리뷰 정리(4-26): 상품별 주문 저장, 주문 상세·취소/반품 화면, 환불 계좌, 쿠폰 사용 처리·완료/만료, 별점 0.5, 검색 띄어쓰기, 키·몸무게 계정별
- [x] 11/16 통합(4-27): 혜림 4-26, 지현 15문항 설문, 연오 4-22~4-25, 유빈 결과·피드백 화면
- [x] 서버 설문 채점을 새 15문항에 맞추기 (11/16, 지현) — `body_profile.SURVEY15`, `"version": 2`, Q15 가중치 0.5, 7~15문항, 세 체형 균형. 4-12 참고, 테스트 `tests/test_a_survey15.py` 10개
- [x] 11/23 통합(4-31): 혜림 리뷰 연결, 지현 서버 15문항 채점, 연오 11/19~22 점검, 유빈 사이즈 안내·추천 인물 사진
- [ ] 추천 인물 사진: 초상권·저작권 확인, 용량 줄이기 (유빈)
- [ ] main에 직접 올라간 유빈 업로드(61dfea9) 처리: main을 0.1로 되돌릴지 팀 결정 (내용은 develop에 반영됨)
- [ ] 설문 보기 순서 섞기 검토: 7문항 모두 ①=스트레이트라 '첫 보기' 습관이면 스트레이트로 쏠림 (①을 40%만 골라도 S 47.5%)
- [ ] Android Studio에서 설문 → 결과 화면(비율 표시) → 홈 추천 체형이 같은지 확인
- [ ] 팀 결정: B의 avoid_mode(penalty/exclude), mixed_strategy — 지금은 penalty·blend
