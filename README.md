# Style for You — 골격 맞춤 의류 추천 (금박이주방 캡스톤)

설문으로 골격 유형(스트레이트 / 웨이브 / 내추럴)을 진단하고, 그 체형에 맞는 옷을 골라 보여 주는 안드로이드 쇼핑 앱과 추천 서버입니다.

## 화면

### 골격 진단과 맞춤 추천

| 골격 설문 | 진단 결과 | 맞춤 추천 홈 | 상품 상세 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/survey.png" width="200" alt="골격 설문"> | <img src="docs/images/result.png" width="200" alt="설문 진단 결과"> | <img src="docs/images/home.png" width="200" alt="체형 맞춤 추천 홈"> | <img src="docs/images/detail.png" width="200" alt="상품 상세와 추천 사이즈"> |

### 사진 치수 측정

| 사진 선택 | 측정 결과 | 저장한 체형 |
|:---:|:---:|:---:|
| <img src="docs/images/photo.png" width="200" alt="정면·옆면 사진 선택"> | <img src="docs/images/measure-result.png" width="200" alt="신체 측정 결과"> | <img src="docs/images/measure.png" width="200" alt="저장한 체형과 치수"> |

키·몸무게·치수는 시연용으로 넣은 값입니다. 화면 속 상품 사진 출처: ETRI ([데이터 출처](#데이터-출처))

## 주요 기능

- **골격 진단**: 설문 15문항(7문항부터 결과 확인 가능)
- **맞춤 추천 홈**: 체형 적합도·취향·계절과 인기로 순서를 정하고, 추천 이유를 함께 보여 줍니다. 토글을 끄면 인기·취향 순서로 바뀝니다.
- **사진 치수 측정**: 정면·옆면 사진과 키·몸무게·나이로 가슴·허리·엉덩이·허벅지 둘레를 어림해 사이즈를 추천합니다. 사진은 기기 안에서만 처리하고 분석이 끝나면 앱에서 지웁니다.
- **쇼핑 흐름**: 검색, 카테고리, 찜, 장바구니, 주문, 취소·반품, 쿠폰, 리뷰 (결제와 배송은 시연용으로 실제 처리하지 않습니다)

## 구성

```mermaid
flowchart LR
    S[설문 15문항] --> A[A. 체형 분류<br>골격 비율]
    A --> B[B. 옷 매칭<br>체형 적합도]
    B --> C[C. 추천<br>순위·코디·추천 이유]
    C --> App[안드로이드 앱]
    App -- 클릭·찜·구매 --> C
```

| 부분 | 내용 | 위치 |
|---|---|---|
| A | 체형 분류 | `body_profile.py` |
| B | 태그 붙이기, 체형 적합도, 추천 이유, 코디 보정 | `matching.py`, `tagging.py`, `server.py`, `data/` |
| C | 최종 점수, 순위, 홈 피드, 취향 학습 | `recommend/` |
| 통합 서버 | B와 C의 API를 한 서버에서 실행 | `app.py` |
| 앱 | 안드로이드(Java) | `android/` |
| DB | PostgreSQL(Supabase) 표 정의 | `db/` |
| 사진 모델 | 치수 어림 모델 학습 코드 | `training/` |

## 실행

### 1. 서버

Python 3.12 기준입니다. 저장소 맨 위에서 실행합니다.

```bat
pip install -r requirements.txt
```

시연 상품 270개를 쓰려면 상품 파일 경로를 한 번 적어 둡니다. 적지 않으면 사진 없는 기본 상품 30개가 나옵니다.

```bat
echo recommend/data/demo270/products.json> items_file.txt
```

```bat
python app.py
```

`database_url.txt`나 `DATABASE_URL`이 있으면 상품 파일 대신 DB를 씁니다 (`recommend/DB_연결가이드.md`).

### 2. 안드로이드 앱

1. Android Studio에서 `android/` 폴더를 엽니다.
2. 에뮬레이터는 그대로 실행하면 `http://10.0.2.2:5000`에 접속합니다.
3. 실제 휴대폰은 `android/local.properties`에 `recommend.baseUrl=http://<PC IP>:5000`을 넣고 다시 빌드합니다.

## 테스트

```bat
python -m pytest
```

```bat
cd recommend && python test_feed.py && python test_integration.py && python test_api.py
```

## 데이터 출처

시연 상품(`recommend/data/demo270/`)의 사진은 **한국전자통신연구원(ETRI)** 의 「자율성장 인공지능 기술검증(PoC)을 위한 패션 코디 데이터셋」을 이용했습니다.

- DOI: [10.22648/ETRI.2022.D.83](https://doi.org/10.22648/ETRI.2022.D.83)
- 데이터 안내: https://edr.etri.re.kr/data/b16e936b-1549-43a9-9490-c273b4bcf9a0
- 저작권: 한국전자통신연구원(ETRI)
- 라이선스: CC BY-NC-ND (저작자표시-비영리-변경금지) — 데이터 안내 페이지의 표시 (2026-12-10 확인)

졸업 과제 시연용이며 비영리로만 사용합니다. 사진은 자르거나 편집하지 않은 원본입니다. 이 사진을 다시 쓸 때도 출처를 밝히고, 영리 목적으로 쓰거나 고쳐서 배포하지 않아야 합니다. 사진 속 상품을 판매한 쇼핑몰의 권리는 데이터 안내 페이지에 나와 있지 않습니다.

상품명·브랜드·가격·설명·치수표·색상 선택지는 시연을 위해 만든 정보이며 실제 판매 상품이 아닙니다. 사진은 상품 정보와 비슷한 것을 골라 붙여 모양이나 색이 다를 수 있습니다.

## 문서

- `CLAUDE.md`: 전체 명세와 작업 기록
- `README_B.md`: 옷 매칭(B) 설명
- `recommend/안드로이드_연결가이드.md`: 앱과 서버 연결
- `recommend/C파트_쉬운설명.md`: 추천 알고리즘 설명
