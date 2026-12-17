# Fit. 골격 맞춤 추천 — Spring Boot 웹 버전

우리 시스템(설문 체형 진단 A, 옷 매칭 B, 추천 피드 C)을 **그대로** Spring Boot 웹사이트로 옮긴 프로젝트예요.
파이썬 서버(`app.py`)와 안드로이드 앱은 건드리지 않았고, 이 `spring/` 폴더만 새로 만들었어요.

## 실행

```bash
cd spring
mvn spring-boot:run        # 또는: mvn package && java -jar target/fit-web-0.1.0.jar
```

- 브라우저에서 http://localhost:8080
- Java 21, Maven 3.9 이상 필요
- 상품 270개와 B 규칙은 저장소의 원본 파일을 그대로 읽어요 (`../recommend/data/demo270/products.json`, `../data/*.json`). 경로는 `application.properties`의 `app.items-file`, `app.data-dir`
- `spring` 폴더만 따로 압축해 제출해도 실행되도록 같은 파일의 복사본을 `demo-data/`에 넣어 두었어요 (저장소 원본이 없을 때만 씀). 원본을 고치면 복사본도 다시 복사해 주세요

## 화면

| 주소 | 내용 |
|---|---|
| `/` | 홈: 골격 맞춤 토글(ON 체형 / OFF 일반), 추천 코디 3세트, 무한 스크롤 추천 상품, 찜 |
| `/survey` | 체형 진단 15문항 (7번까지 답하면 결과 보기 가능) |
| `/result` | 진단 결과: S·W·N 비율, 단일형/혼합형 |
| `/products/{id}` | 상품 상세: 추천 이유, 점수 구성(체형·취향·계절·최종), 치수표 |
| `/likes` | 찜 목록 |

사용자는 쿠키(`fit_uid`)로 구분해요. 로그인은 없어요.

## MVC 구조

| 계층 | 파일 | 역할 |
|---|---|---|
| Model (Entity) | `domain/Product`, `AppUser`, `BodyProfile`, `UserEvent` | DB 표 |
| Model (값) | `domain/Body`, `Scored`, `Outfit` | 체형·점수 결과 |
| Repository | `repository/*Repository` | Spring Data JPA |
| Service | `DiagnosisService` (A 설문 채점), `MatchingService`+`MatchRules` (B 체형 적합도), `FeedService` (C 점수·정렬·코디·이유·학습), `RecommendService` (사용자 체형·반응 저장) | 비즈니스 로직 |
| Controller | `PageController` (화면), `FeedApiController` (REST), `ProductImageController` (사진) | 요청 처리 |
| View | `templates/*.html` (Thymeleaf), `static/js/app.js`, `static/css/style.css` | 화면 |

## REST API (파이썬 서버와 같은 모양)

| 메서드 | 주소 | 설명 |
|---|---|---|
| GET/POST | `/api/feed` | 홈 섹션 (오늘의 추천·카테고리별·추천 코디) |
| GET/POST | `/api/feed/scroll` | 무한 스크롤 (`page`, `size`, `shown`, `mode`) |
| POST | `/api/diagnose` | 설문 답 → 체형 비율 |
| POST | `/api/feed/event` | click·like·unlike·purchase·return 기록 → 취향·재진단 안내 |

잘못된 입력은 400 `{"ok": false, "error": "..."}`.

## DB

- H2 파일 DB (`spring/db/fitdb`, 깃 제외). 처음 켤 때 상품 270개를 넣어요 (`DataSeeder`)
- 표: products, app_users, body_profiles, user_events
- 확인: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./db/fitdb`, 사용자 `sa`, 비밀번호 없음)

## 테스트

```bash
cd spring && mvn test
```

- `PythonParityTest` (4개): 파이썬 원본(`body_profile.py`, `recommend/feed.py`, `matching_b.py`)으로 만든 `src/test/resources/expected.json`과 **점수·순서·추천 이유·코디·진단이 완전히 같은지** 비교해요. 파이썬 로직을 바꾸면 `python3 spring/tools/make_expected.py`(저장소 맨 위에서)로 다시 만들어요
- `FeedApiTest` (10개): API·화면·설문 흐름, 스크롤 겹침·빠짐 없음, 찜 한 번만, 재진단 안내 등

## 참고

- 과제의 상품 CRUD(등록·수정·삭제) 관리 기능은 넣지 않았어요 (서연 결정: 우리 시스템 그대로)
- 상품 사진: 한국전자통신연구원(ETRI) 제공 데이터 (CC BY-NC-ND). 원본 그대로, 비영리 시연용으로만 써요 (CSS `object-fit: contain`, 자르지 않음)
