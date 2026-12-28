# 교보 sam 대시보드 (Android 2.3 · API 10)

2013년형 초기형 교보 sam(6인치 · 1024×758 가로 · 펌웨어 `0.0099` 이상 · `열린서재`/`OpenLib` 지원)을
날씨·미세먼지·환율·증시·비트코인 대시보드로 쓰기 위한 **네이티브 안드로이드 앱**(순수 Android SDK, AndroidX 없음)입니다.

미리보기: [`docs/preview-landscape-v2.1.png`](docs/preview-landscape-v2.1.png) (1024×758 가로 v2.1 정렬 레이아웃 — 왼쪽 투자 외 정보 / 오른쪽 투자 정보)

현재 버전: **v2.1** (`versionCode 12`, `android:screenOrientation="landscape"`) — 가로 1024×758 두 열 배치(v2.0)에서 **좌우 두 열이 같은 가로 그리드(행 제목·콘텐츠 높이·구분선 y)를 쓰도록 정렬한 UI 버전**입니다. 상단 헤더(제목·부제·배터리 아이콘+`%`·`새로고침`)와 터치 히트박스(`새로고침` 878..988×36..86, 설정 16..760×14..111), 세로 구분선(x=486, y 132..726), **왼쪽 열은 투자 외 정보**(날씨 → 미세먼지 → 4일 예보 → 환율 4종), **오른쪽 열은 투자 정보**(코스피·S&P 500 → 비트코인 시세·김프 → 크립토 공포·탐욕 게이지 → 비트코인 500일 룰) 구성은 v2.0 그대로이고, 각 행의 y좌표·카드 높이·글자 크기만 `tmp/sam-tools/render_v21_aligned_preview.py` / `downloads/sam-dashboard-preview-v2.1-aligned.png`(1024×758)에 1:1로 맞췄습니다. 공통 그리드: **Row 1** 제목 y=132, 콘텐츠 158..248(90px), 구분선 265.5 / **Row 2** 제목 y=281, 콘텐츠 309..399(90px, Row 1과 동일), 구분선 415.5 / **Row 3** 제목 y=431, 콘텐츠 457..533(76px), 구분선 549.5 / **Row 4** 제목 y=565, 콘텐츠 592..726(134px, 세로 구분선 하단 726과 일치). 지수·비트코인 카드는 모두 27px 값·동일 내부 오프셋(라벨 y1+13, 등락률 y1+8, 값 y1+43), 미세먼지 박스는 26px 값·라벨 y1+17·단위 y1+53·등급 배지 수직 중앙(cy±17), 김프 배지는 y 277..303(센터 281), 공포·탐욕은 cy3=495 기준, 500일 룰 내부는 y=607/631/646·구분선 686.5·하단 문구 696입니다. 배터리 아이콘은 v1.9의 각진 정수 픽셀 스타일(몸통 36×20·2px 테두리·단자 3×8·채움 28×12·번개표 9×14) 그대로이며 헤더 버튼 왼쪽(x=861 끝)에 놓입니다. 부제는 `서울 목동 · 업데이트 HH:MM · 30분 주기 갱신` 유지, 원화 `₩` 앞표기 유지, **권한 추가 없음**, TLS·딥슬립·30분 갱신·배터리 로직·`DashboardData` 변경 없음.

<details><summary>v2.0에서 바뀐 것 (이력)</summary>

세로 v6 화면을 **가로 1024×758 두 열 배치**로 바꾼 UI 버전입니다. 상단 헤더(제목·부제·배터리 아이콘+`%`·`새로고침`)는 그대로이고 그 아래를 세로 구분선(x=486)으로 나눠 **왼쪽 열은 투자 외 정보**(날씨 → 미세먼지 → 4일 예보 → 환율 4종), **오른쪽 열은 투자 정보**(코스피·S&P 500 → 비트코인 시세·김프 → 크립토 공포·탐욕 게이지 → 비트코인 500일 룰)를 둡니다. `android:screenOrientation="landscape"`로 고정하고 `DashboardData`에 가로용 조각 문자열 메서드 5개(`fngNowNumText()`·`fngLabelText()`·`fcRangeText(i)`·`baseHeadText(days)`·`baseNowText()`)를 추가했으며 4일 예보 카드 배경 채움을 뺐습니다. 좌우 행 높이·구분선이 서로 어긋나 있던 것(왼쪽 282.5/410.5/546.5, 오른쪽 263.5/412.5/545.5)을 v2.1에서 공통 그리드로 정렬했습니다.

</details>

<details><summary>v1.9까지의 변경 (이력)</summary>

**v1.4가 2013 교보 sam 실기에서 100% 성공**했고(8개 항목 전부 정상·오류 0·`갱신 중…` 고착 없음·15분 넘게 대기화면이 덮이지 않는 딥슬립까지 확인), **v1.5는 실기 설치 후 `10:19` 자동 갱신까지 정상 동작**했습니다. v1.9는 v1.8에서 약 70%로 줄여 둔 헤더 배터리 아이콘의 픽셀을 e-ink에 맞게 **정수 좌표로 다시 정렬**한 버전입니다 — 반올림되지 않고 남아 있던 `.5px` 좌표와 둥근 채움 막대(라운드 1.5)가 1x 화면에서 회색으로 번지며 "깨져" 보이던 부분을 없앴습니다. 몸통 **36×20**에 **2px 테두리**(바깥 경계 안쪽에 그려 정수 픽셀에만 찍힘, 모서리 각짐), 단자 **3×8**, 안쪽 채움은 **4px 인셋(2px 테두리 + 2px 흰 여백) → 최대 28×12**의 **각진 사각형**(`drawRect`, 폭 `round(28 × 잔량 / 100)`, 1% 이상이면 최소 2px). 충전 번개표는 **몸통 왼쪽 바깥 5px**에 **9×14** 정수 좌표 폴리곤으로 옮겨 어느 잔량에서도 채움 막대와 겹치지 않습니다(안티에일리어싱을 꺼서 회색 테두리 없음). 퍼센트 글자는 **16px 볼드**, 단자와 **6px** 간격, 오른쪽 끝 **x=600**(`새로고침` 버튼 14px 왼쪽), 세로 가운데 y=60. 부제 자동 축소 기준은 충전 중이면 번개표 왼쪽, 아니면 몸통 왼쪽 - 8px입니다. **권한은 하나도 추가하지 않았습니다**. 다른 색·글꼴·레이아웃·`₩` 표기·배터리 로직·TLS·딥슬립·30분 갱신 로직은 v1.8과 동일합니다.

</details>

<details><summary>v1.8에서 바뀐 것 (이력)</summary>

v1.7에서 헤더 `새로고침` 버튼 왼쪽에 더한 **배터리 잔량 아이콘 + `84%`** 를 **약 70% 크기로 아담하게** 줄인 버전입니다 — 몸통 **36×20**(테두리 2px·라운드 3, v1.7은 52×30·2.5px·4), 단자 **4×9**, 안쪽 채움 3.5px 인셋(29×13), 충전 번개표는 **8×12**로 같은 비율 축소(BG 헤일로 2.5px), 퍼센트 글자 **16px 볼드**(v1.7은 22px), 아이콘–글자 간격 **6px**(v1.7은 8px). 오른쪽 끝은 그대로 `새로고침` 버튼 14px 왼쪽(x=600), 세로 가운데 y=60 유지. 부제 자동 축소 기준은 배터리 왼쪽 - 8px 그대로라 여유가 더 늘었습니다.

</details>

<details><summary>v1.7에서 바뀐 것 (이력)</summary>

헤더의 `새로고침` 버튼 바로 **왼쪽**에 **배터리 잔량 아이콘 + `84%`** 를 추가한 버전입니다 — 검정 테두리 배터리 몸통(52×30)과 오른쪽 단자, 잔량만큼 채워지는 검정 막대, 오른쪽에 22px 볼드 `84%`(아이콘과 글자 모두 버튼 세로 가운데 y=60 에 맞춤). 충전 중(충전 또는 충전 완료)이면 몸통 안에 **번개표**가 나타나고, 막대 위에 겹치는 부분은 잔량 막대를 둥근 여백으로 파내어 어느 잔량에서도 또렷하게 보입니다. 부제(`서울 목동 · 업데이트 HH:MM · 30분 주기 갱신`)가 배터리 위젯 왼쪽 경계에 닿지 않도록 부제 글자 크기 자동 축소 기준을 배터리 아이콘 왼쪽으로 옮겼습니다. **권한은 하나도 추가하지 않았습니다** (안드로이드의 sticky `ACTION_BATTERY_CHANGED` 브로드캐스트를 `registerReceiver(null, …)`로 읽음).

</details>

<details><summary>v1.6에서 바뀐 것 (이력)</summary>

원화 금액 표기를 뒤 `원` 대신 **앞 `₩`(U+20A9)** 로 통일했습니다 — `1,332.78원` → **`₩1,332.78`**, `67,370,000원` → **`₩67,370,000`**, `기준 80,795,000원` → **`기준 ₩80,795,000`** 처럼 `$` 접두 표기와 같은 모양입니다(금액·줄바꿈·레이아웃·TLS·딥슬립 로직은 v1.5와 동일, `7,310만 원대` 같은 문장형 표현은 그대로).

</details>

<details><summary>v1.5에서 바뀐 것 (이력)</summary>

헤더 부제의 업데이트 시각 오른쪽에 **`· 30분 주기 갱신`** 문구만 추가했습니다(색·글꼴·레이아웃·TLS·딥슬립 로직은 v1.4와 동일). 부제가 길어져 오른쪽 `새로고침` 버튼에 닿지 않도록, 부제만 필요할 때 글자 크기를 자동으로 줄입니다(최소 12px).

</details>

<details><summary>v1.4에서 고친 것 (이력)</summary>

v1.3 실기에서 다시 요청 4건이 `TlsFatalAlertReceived: bad_record_mac(20)`로 실패하고 화면이 `갱신 중...`에 머문 문제를 고쳤습니다: 매니페스트에 **`android:vmSafeMode="true"`**(Android 2.3의 버그 많은 Dalvik JIT 컴파일러를 끔), CBC를 받아 주는 호스트는 **AES-128-CBC 우선**(GHASH/GCM 표를 아예 안 씀) + 거절되면 AES-128-GCM 자동 폴백, `bad_record_mac(20)`·`internal_error(80)` 재시도 **최대 1회(총 2번)**, 타임아웃 12초, **동시 갱신 중복 요청 차단 + `갱신 중…` 고착 방지**(finally 브로드캐스트·2분 stale 가드·onResume에서 잔여 마커 정리).

</details>

## 화면 구성 (가로 v2.1 · 1024×758)

| 영역 | 내용 |
| --- | --- |
| 헤더 | `YYYY년 MM월 DD일 (요일)`(32px 볼드) · `서울 목동 · 업데이트 HH:MM · 30분 주기 갱신`(16px) · **배터리 아이콘 + `84%`**(v1.9 스타일, `새로고침` 버튼 왼쪽) · **새로고침** 버튼(탭) — 상태가 있으면 부제 뒤에 `· 갱신 중…` / `· 일부 오류` 등이 붙고, 길면 부제 글자만 배터리 왼쪽까지 자동 축소 |
| **Row 1** (제목 y=132 · 콘텐츠 158..248 · 구분선 265.5) | 왼쪽 **날씨**: `목동 날씨 · 오늘` 라벨, 현재 기온 60px(y=153), 해 아이콘 중심 (274,193) r=13, 하늘 상태 26px(320,169), 습도·강수 15px(320,203), 최저/최고 16px(y=229) — 오른쪽 **지수**: `코스피 (KR)` · `S&P 500 (US)` 카드(14px 라벨 / 21px 볼드 `%` / **27px** 볼드 지수) |
| **Row 2** (제목 y=281 · 콘텐츠 309..399 · 구분선 415.5) | 왼쪽 **미세먼지**: `미세먼지 (목동)` 라벨, `PM10 미세` · `PM2.5 초미세` 카드(y 309..399, 라벨 y1+17, **26px** 수치 y1+41 + `µg/m³` y1+53, 검정 등급 배지 63×34를 세로 중앙 cy±17) — 오른쪽 **비트코인 시세**: `김프 ±X.XX%` 배지(y 277..303, 센터 281) · `업비트 BTC/KRW` `₩67,650,000` · `바이낸스 BTC/USDT` `$50,150.78`(Row 1과 동일한 90px 카드·27px 값) |
| **Row 3** (제목 y=431 · 콘텐츠 457..533 · 구분선 549.5) | 왼쪽 **4일 예보**: 카드 y 457..533, `12/27(일)` 날짜 · 하늘 상태 · `-10° / 2°` — 오른쪽 **크립토 공포·탐욕**: `0~100`, `어제 XX`, 박스 y 457..533, 36px 수치 + 19px 라벨 + 게이지 바(712..969×483..504)를 cy3=495 기준으로 수직 정렬 |
| **Row 4** (제목 y=565 · 콘텐츠 592..726) | 왼쪽 **환율 4종**: `row_top = 592 + i×34`(31px 배지, 마지막 배지 하단 725·테두리 726), `USD / KRW` `₩1,332.78` `-0.26%`(상승=검정 채움·하락=테두리) — 오른쪽 **비트코인 500일 룰**: 박스 y 592..726, `+N일째` 제목, 기준 `₩80,795,000 → ₩67,650,000`(y=631), 30px 등락률 + `저점 구간 하회`(y=646), 내부 구분선 y=686.5, `과거 3·4차 저점: +23~32일 (약 -9.5% · 7,310만 원대)`(y=696) |

- 세로 구분선 x=486(y 132..726), 섹션 사이 1px 회색 구분선(y=265.5 / 415.5 / 549.5 — **좌우 열 같은 y**), 얇은 회색 테두리(4일 예보)·2px 검정 테두리 카드로 나눕니다. 배경은 밝은 회백색(`#F4F3EF`) 그대로입니다.

- **배터리 잔량 (v1.7, v1.9 정수 픽셀 다듬기)** — 헤더 오른쪽, `새로고침` 버튼 왼쪽에 배터리 아이콘 + `%` 가 표시됩니다(v1.9: 몸통 36×20·2px 테두리(각짐), 단자 3×8, 4px 인셋의 각진 채움 28×12(폭 round(28×% / 100), 최소 2px), 충전 번개표 9×14는 몸통 왼쪽 바깥 5px, 글자 16px 볼드·간격 6px; 오른쪽 끝은 x=600 그대로·세로 가운데 y=60). 안드로이드의 sticky `ACTION_BATTERY_CHANGED` 브로드캐스트(`registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED))`)에서 `EXTRA_LEVEL`·`EXTRA_SCALE`·`EXTRA_STATUS`를 읽어 `Math.round(level * 100f / scale)` 로 계산하므로 **추가 권한이 없습니다**. 갱신 시점: (1) 앱 실행·화면이 켜질 때(`onCreate`/`onResume` → `loadCache`), (2) `RefreshService`가 30분마다 갱신을 마칠 때(`ACTION_REFRESHED` → `loadCache`, `RefreshService`도 마지막 배터리 값을 `SharedPreferences`에 저장해 sticky 브로드캐스트를 못 읽을 때의 대비값으로 둠), (3) 화면이 켜져 있는 동안에는 `ACTION_BATTERY_CHANGED` 리시버(`onResume`/`onPause` 등록·해제)로 충전기 연결·분리나 잔량 변화가 생기면 값을 달라지는 순간 바로 다시 그립니다(표시 값이 실제로 바뀔 때만 다시 그림). 충전 중(`BATTERY_STATUS_CHARGING` 또는 `FULL`)이면 배터리 몸통 왼쪽에 번개표가 붙습니다.
- **30분마다 자동 갱신** — `AlarmManager`(`ELAPSED_REALTIME_WAKEUP`)로 30분마다 깨어나 `RefreshService`가 갱신합니다. 화면이 꺼진 **딥슬립(절전) 상태에서도** 동작합니다(기본 ON).
- **절전 모드(딥슬립 허용)** 기본 ON: `FLAG_KEEP_SCREEN_ON`을 걸지 않아 화면이 정상적으로 꺼집니다. 설정에서 끄면 화면을 항상 켜 둡니다(sam 기본 화면보호기가 대시보드 위에 덮이는 경우의 대비책).
- **갱신 때만 와이파이 켜기** 기본 ON: 갱신할 때만 와이파이를 잠깐 켜서 받아오고, 끝나면 다시 끕니다.
- **새로고침 버튼**을 누르면 즉시 수동 갱신(같은 `RefreshService` 경로, 와이파이도 잠깐 켰다 꺼짐).
- **날짜/제목 부분을 탭**(또는 기기의 `메뉴` 버튼 → `설정 (절전 · PC 중계)`)하면 숨겨진 설정 창이 열립니다.
- 통신이 일부 실패해도 앱이 죽지 않고, 마지막 성공 값을 `SharedPreferences`에 캐시해 두고 헤더에 `일부 오류` · `오프라인 · 이전 값` 같은 작은 상태 문구를 표시합니다.

## 데이터 출처

| 항목 | API | 방식 |
| --- | --- | --- |
| 날씨·4일 예보 | `http://api.open-meteo.com/v1/forecast` (목동 37.526, 126.866) | 일반 HTTP |
| 미세먼지 | `http://air-quality-api.open-meteo.com/v1/air-quality` | 일반 HTTP |
| 환율 4종 + 전일 대비 % | Yahoo Finance `query1.finance.yahoo.com/v8/finance/chart/...` (`KRW=X`, `GBPKRW=X`, `GBPUSD=X`, `JPYKRW=X`) | HTTPS (TLS 1.2, BouncyCastle) |
| 코스피 / S&P 500 | Yahoo Finance (`^KS11`, `^GSPC`) | HTTPS (TLS 1.2) |
| 업비트 BTC | `https://api.upbit.com/v1/ticker?markets=KRW-BTC` | HTTPS (TLS 1.2) |
| 바이낸스 BTC | `https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT` | HTTPS (TLS 1.2) |
| 공포·탐욕 | `https://api.alternative.me/fng/?limit=2` | HTTPS (TLS 1.2, AES-128-GCM 우선 · 12초 타임아웃 · 1회 재시도) |
| 환율 대체(폴백) | `http://www.floatrates.com/daily/usd.json` | 일반 HTTP (Yahoo 실패 시, 등락률 없음) |

Yahoo Finance 요청 6개(환율 4 + 지수 2)는 **하나의 TLS 연결(keep-alive)** 로 묶어 보냅니다.

### Android 2.3의 TLS 1.2 처리

- Android 2.3은 TLS 1.2를 지원하지 않으므로, BouncyCastle `bcprov` + `bcutil` + `bctls` **1.77 (jdk15to18, Java 5 바이트코드)** 을 앱에 포함합니다.
- Android 2.3 시스템(부트 클래스패스)에 들어 있는 낡은 `org.bouncycastle.*` 와 충돌하지 않도록,
  `tools/relocate_bc.py` 가 클래스 패키지를 **`org.bouncycastle` → `sam.bc`** 로 바꿔치기하고 TLS 클라이언트에 필요한 클래스만 남깁니다(1121개, 의존성 누락 0).
- 인증서 체인 검증은 하지 않습니다(공개 읽기 전용 JSON 조회만 하며, Android 2.3의 시스템 CA 저장소는 오래되어 Let's Encrypt 계열 체인을 신뢰하지 못합니다).
- **암호군(cipher suite) 정책 (v1.2)**: 먼저 **AES-128-GCM-SHA256 계열 두 개**(`ECDHE-RSA-AES128-GCM-SHA256`, `ECDHE-ECDSA-AES128-GCM-SHA256`)만 제시하고, 서버가 TLS alert(`handshake_failure` 등)로 거절할 때만 넓은 목록(AES-256-GCM·CBC·RSA)으로 한 번 더 시도합니다.
  - 2013 sam 실기(v1.1)에서 AES-128-GCM-SHA256을 쓰는 Yahoo·업비트·바이낸스는 정상, **`api.alternative.me`만 실패**했는데 이 서버는 TLS 1.2 협상에서 `ECDHE-RSA-AES256-GCM-SHA384`를 고릅니다(서버 쪽 cipher preference가 켜져 있어 클라이언트 제시 순서와 무관하게 AES-256-GCM을 선택). AES-128-GCM만 제시하면 이 서버도 `ECDHE-RSA-AES128-GCM-SHA256`을 받아들입니다(openssl 및 앱 TLS 클라이언트로 확인).
  - 공포·탐욕 요청은 타임아웃 20초에 **1회 재시도**(400ms 간격)를 더합니다.
- **`internal_error(80)` 대응 (v1.3)**: BouncyCastle은 핸드셰이크/레코드 처리 중 `RuntimeException`이 나면 `TlsFatalAlert(AlertDescription.internal_error)`(80)로 감싸 던집니다. v1.2 실기에서 이것이 일부 호스트에서만 간헐적으로 나와(같은 실행에서 바이낸스·Yahoo 환율은 성공) 연결을 새 소켓으로 다시 맺어 **최대 2회 자동 재시도**합니다(`TlsHttpClient.get()`, 클라이언트(연결)당 재시도 예산 2회). 진짜 원인은 예외의 `getCause()`에 있으므로 설정 창 `상세:`에 `TlsFatalAlert: internal_error(80) [...] <- IllegalArgumentException: ... [...]`처럼 cause 사슬과 각 예외의 최상단 스택 프레임(`클래스.메서드:줄번호`)을 함께 표시합니다.
- **SecureRandom 공유 (v1.3)**: v1.2는 연결마다 `new SecureRandom()`을 만들었습니다. Android 2.3의 기본 SHA1PRNG는 첫 사용 때 시드를 모으므로, 프로세스당 한 번만 만들고 `/dev/urandom`으로 한 번 시드해 모든 핸드셰이크가 공유합니다.
- **Dalvik JIT `bad_record_mac(20)` 대응 (v1.4)**: v1.3 실기에서 앞선 요청(날씨·미세먼지·환율·바이낸스)은 성공한 뒤 나중 AES-GCM 요청들이 서버가 보낸 `TlsFatalAlertReceived: bad_record_mac(20)`으로 실패했습니다. 클라이언트가 만든 GCM 태그(레코드 MAC)가 Android 2.3 Dalvik JIT의 잘못된 컴파일로 깨진 전형적 증상입니다.
  - **`AndroidManifest.xml` `<application android:vmSafeMode="true">`** (API 8부터 지원) — 이 앱에 한해 Dalvik JIT 컴파일을 끄고 인터프리터로 실행합니다. 컴파일된 APK의 `aapt dump xmltree`에서 `android:vmSafeMode(0x010102b8)=(type 0x12)0xffffffff`로 확인됩니다.
  - **암호군 정책 (v1.4)** — 2026-12-26 같은 BouncyCastle 1.77 클라이언트로 4개 호스트를 직접 확인한 결과:
    | 호스트 | CBC(`ECDHE-*-AES128-CBC-*`) | 실제 협상 (앱 기본값) |
    | --- | --- | --- |
    | `query1.finance.yahoo.com` | 거절(`handshake_failure`) | `TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256` |
    | `api.upbit.com` | 거절(`handshake_failure`) | `TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256` |
    | `data-api.binance.vision` | **지원** | `TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA256` (**CBC 우선**) |
    | `api.alternative.me` | 지금은 지원 | `TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256` (v1.2/v1.3 검증 경로 유지, CBC는 폴백) |
    CBC를 받아 주는 **바이낸스만 `AES-128-CBC` 우선**으로 제시합니다(GHASH/GCM 표를 전혀 쓰지 않고 2013년 CPU에도 가벼움). 서버가 `handshake_failure` 등으로 거절하면 **다른 계열(AES-128-GCM 또는 CBC)로 자동 폴백**합니다. `AES-256-GCM-SHA384`는 v1.1/v1.2 실기에서 실패했으므로 어떤 목록에도 넣지 않습니다.
  - **재시도·타임아웃 축소**: `bad_record_mac(20)`·`internal_error(80)`(양방향 alert)은 새 소켓으로 **최대 1회 재시도(총 2번 시도)**만 합니다(v1.3은 2회 재시도=3번). 연결 타임아웃은 `12000ms`(공포탐욕 포함), 공포탐욕의 자체 재시도도 alert일 때는 겹치지 않게 1회만 합니다.
  - **`갱신 중…` 고착 방지**: 한 번에 **하나의 갱신만** 실행합니다(실행/대기 중 새 갱신 요청·새로고침 연타·알람은 버려짐). 성공·실패·예외와 무관하게 `finally`에서 진행 표시를 지우고 `ACTION_REFRESHED`를 브로드캐스트합니다. 진행 플래그가 `STALE_RUN_MS`(2분)보다 오래되면 "실행 중"으로 보지 않으며, `SharedPreferences`에 남은 진행 마커(`refresh_started_wall`)는 `DashboardActivity.onResume`에서 실제로 실행 중이 아닐 때 지워집니다.

## 폴더 구조

```
sam-dashboard/
├── AndroidManifest.xml               # package com.interlayernoise.samdashboard, minSdk/targetSdk 10,
│                                     #   application android:vmSafeMode="true"(v1.4: Dalvik JIT 끔),
│                                     #   권한: INTERNET, WAKE_LOCK, ACCESS_WIFI_STATE,
│                                     #         CHANGE_WIFI_STATE, ACCESS_NETWORK_STATE
├── build.sh                          # aapt + javac + d8 + zipalign + apksigner (Gradle 없음)
├── res/                              # 아이콘, 문자열, 테마(Theme.NoTitleBar.Fullscreen, 배경 #F4F3EF)
├── src/com/interlayernoise/samdashboard/
│   ├── DashboardActivity.java        # 화면·설정 창(절전 모드, 와이파이 토글, PC 중계 주소, 오류 상세), 캐시 표시, 메뉴,
│   │                                 #   v1.7: 배터리 sticky 브로드캐스트 읽기 + ACTION_BATTERY_CHANGED 리시버
│   ├── BatteryInfo.java              # v1.7: ACTION_BATTERY_CHANGED → 잔량 %·충전 여부 (권한 없음)
│   ├── RefreshService.java           # IntentService 갱신 워커: PARTIAL_WAKE_LOCK(90초 안전 타임아웃),
│   │                                 #   와이파이 잠깐 켜기/끄기, Wi-Fi 안정화 대기+TCP 확인(v1.3), Fetcher 실행,
│   │                                 #   캐시·오류·오류 상세 저장, 30분 알람 체인, 브로드캐스트,
│   │                                 #   v1.4: 중복 갱신 차단·진행 마커·2분 stale 가드·finally에서 항상 해제/브로드캐스트,
│   │                                 #   v1.7: 갱신 끝에 배터리 스냅샷 저장
│   ├── RefreshAlarmReceiver.java     # ELAPSED_REALTIME_WAKEUP 알람 수신 + AlarmManager.set 체인 스케줄러
│   ├── DashboardView.java            # 1024×758 가로 v2.1 레이아웃을 Canvas로 그리는 커스텀 뷰 (v2.0: 좌우 두 열 배치,
│   │                                 #   v2.1: 좌우 공통 가로 그리드(ROW1~4·DIV1~3) 정렬, v1.7~1.9: 헤더 배터리 아이콘+% — 각진 정수 픽셀 스타일 유지)
│   ├── DashboardData.java            # 값 파싱 + 모든 표시 문자열 포맷 (v1.6: 원화 금액 앞 `₩`, v1.5: 헤더 부제에 `· 30분 주기 갱신`,
│   │                                 #   v1.7: batteryPercent/batteryCharging·batteryText(), v2.0: 가로 v2 조각 문자열)
│   ├── Fetcher.java                  # 각 API 호출 → 표준 JSON 조각(부분 실패 허용), 실패 사유 문자열
│   ├── TlsHttpClient.java            # BouncyCastle TLS 1.2 기반 초소형 HTTPS/1.1 GET 클라이언트
│   │                                 #   (v1.4: 바이낸스 CBC 우선 + 계열 폴백, 128-GCM/CBC만, alert 재시도 1회, SecureRandom 공유)
│   └── JsonUtil.java                 # org.json null-safe 도우미 + 부분 병합(merge)
├── tools/relocate_bc.py              # BouncyCastle → sam.bc.* 재패키징 + 클래스 축소
├── relay/sam_relay.py                # (선택) PC 중계 서버 — PC가 대신 받아 http://PC:8080/data.json 제공
├── keystore/sam-dashboard.p12        # 고정 테스트 서명 키 (별칭/비번: samdashboard) — 업데이트 설치용
├── docs/preview-landscape-v2.1.png   # v2.1 미리보기 (1024×758 가로 정렬 레이아웃)
├── docs/preview-landscape-v2.0.png   # v2.0 미리보기 (이력, 1024×758 가로 두 열 배치)
└── docs/preview-portrait-v9.png      # v1.9 세로 미리보기 (이력; v6·v7·v8 원본도 별도 보관)
```

## 빌드 (GitHub Actions)

`Pickle GitHub App` 권한에는 `workflows`가 없어 워크플로 파일은 저장소에 자동 푸시하지 않았습니다.
GitHub 웹에서 새 파일 `.github/workflows/build-sam-apk.yml` 을 만들고 아래 내용을 그대로 붙여넣으면 됩니다.

```yaml
name: Build sam dashboard APK

on:
  workflow_dispatch:
  push:
    paths:
      - 'sam-dashboard/**'
      - '.github/workflows/build-sam-apk.yml'

permissions:
  contents: write

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Install Android SDK (platform 10 + build-tools 34.0.0)
        run: |
          SDK="$HOME/android-sdk"
          mkdir -p "$SDK/cmdline-tools"
          curl -fsSL -o /tmp/cmdline-tools.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
          unzip -q /tmp/cmdline-tools.zip -d "$SDK/cmdline-tools"
          mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
          yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses > /dev/null 2>&1 || true
          "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "platforms;android-10" "build-tools;34.0.0"
          echo "ANDROID_HOME=$SDK" >> "$GITHUB_ENV"
          echo "ANDROID_SDK_ROOT=$SDK" >> "$GITHUB_ENV"

      - name: Build APK
        run: bash sam-dashboard/build.sh

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: sam-dashboard-apk
          path: sam-dashboard/build/sam-dashboard.apk
          if-no-files-found: error

      - name: Publish APK to Release (sam-dashboard-latest)
        env:
          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}
        run: |
          TAG=sam-dashboard-latest
          gh release view "$TAG" > /dev/null 2>&1 || \
            gh release create "$TAG" --title "sam 대시보드 APK (최신)" --notes "교보 sam 대시보드 최신 빌드. sam-dashboard.apk 를 내려받아 sam의 OpenLib 폴더에 넣고 열린서재에서 설치하세요."
          gh release upload "$TAG" sam-dashboard/build/sam-dashboard.apk --clobber
```

빌드가 끝나면:

- **Actions 실행 페이지 → Artifacts → `sam-dashboard-apk`** 에서 다운로드
- 또는 **Release 고정 링크**:
  `https://github.com/interlayernoise/interlayernoise.github.io/releases/download/sam-dashboard-latest/sam-dashboard.apk`

> 빌드는 Android SDK Platform 10(`android.jar`)으로 컴파일합니다. API 11 이상의 메서드를 쓰면 컴파일 단계에서 바로 걸러집니다.
> `build.sh` 는 처음 실행할 때 Maven Central(또는 Google 미러)에서 BouncyCastle 1.77 jar 3개를 내려받아 `build/bc/sam-bc.jar` 로 재패키징합니다.
> 산출물은 `sam-dashboard/build/sam-dashboard.apk` (약 550 KB, classes.dex 약 1.4 MB, DEX 035).

### 로컬 빌드 (참고)

```bash
export JAVA_HOME=/경로/jdk-17
export ANDROID_HOME=/경로/android-sdk   # platforms;android-10, build-tools;34.0.0 필요
bash sam-dashboard/build.sh
```

## sam에 설치

1. PC에서 `sam-dashboard.apk` 를 내려받습니다.
2. sam을 PC에 USB로 연결하고 **`OpenLib` 폴더에 `sam-dashboard.apk` 를 복사**합니다. (기기 내부 저장소 루트의 `OpenLib` 폴더. 펌웨어 `0.0099` 이상)
3. sam 메뉴 → **`열린서재`** → 목록에서 `sam-dashboard.apk` 를 눌러 설치합니다.
4. 홈/라이브러리에서 **`sam 대시보드`** 앱을 엽니다.

## 사용법

- **새로고침**: 헤더 오른쪽 검정 `새로고침` 버튼 탭 (또는 메뉴 버튼 → `지금 새로고침`). 갱신을 즉시 요청하며, `갱신 때만 와이파이 켜기`가 켜져 있고 와이파이가 꺼져 있으면 잠깐 켰다가 받아온 뒤 다시 끕니다.
- **설정 창**: 헤더 왼쪽 날짜/제목 부분 탭 (또는 메뉴 버튼 → `설정 (절전 · PC 중계)`).
  설정 창에 마지막 시도 시각과 상태(정상 / 일부 실패 항목 / 모두 실패)가 함께 보이고, **실패한 항목이 있으면 그 아래 `상세:` 줄에 예외 이름·메시지·원인(cause) 사슬·최상단 스택 프레임이 최대 700자까지 표시됩니다(v1.3).**
  예: `공포탐욕: TlsFatalAlert: internal_error(80) [sam.bc.tls.TlsProtocol.safeReadRecord] <- IllegalArgumentException: ... [sam.bc...]` 아래 두 가지를 켜고 끌 수 있습니다.
  - **`절전 모드 (딥슬립 허용)`** — 기본 켜짐. 켜면 `FLAG_KEEP_SCREEN_ON`을 걸지 않아 화면이 꺼지고, 꺼진 동안에도 30분마다 알람으로 깨어나 갱신합니다. 끄면 화면이 항상 켜진 채로 유지됩니다(sam 펌웨어 기본 화면보호기가 대시보드 위에 덮이는 경우의 대비).
  - **`갱신 때만 와이파이 켜기`** — 기본 켜짐. 갱신할 때만 와이파이를 켰다가 끝나면 끕니다. 끄면 와이파이를 건드리지 않습니다.
- **PC 중계 주소**: 같은 설정 창의 입력 칸(기존과 동일). 비워 두면 기기에서 직접 https 로 연결합니다.
- **자동 갱신**: 30분마다 `AlarmManager` 알람이 깨어나 갱신합니다. 갱신이 끝날 때마다 다음 알람을 30분 뒤로 잇습니다.

### 절전 모드(딥슬립) · 30분 자동 갱신 구조 (API 10)

1. `AlarmManager.set(ELAPSED_REALTIME_WAKEUP, now + 30분, PendingIntent)` — `setExact`/`setWindow`/`setAndAllowWhileIdle` 은 API 10 에 없으므로 쓰지 않습니다.
2. 알람 → `RefreshAlarmReceiver` → `RefreshService`(`IntentService`).
3. `PARTIAL_WAKE_LOCK` 을 `acquire(90_000)` 로 잡고(안전 타임아웃 90초) `finally` 에서 해제합니다.
4. `갱신 때만 와이파이 켜기`가 켜져 있으면: 와이파이가 꺼져 있을 때 `setWifiEnabled(true)` 로 켜고, `ConnectivityManager` 로 최대 25초까지 연결을 기다립니다. 연결이 잡히면(v1.3) **1.5초 더 기다려 라우팅/DNS가 자리 잡게 한 뒤 `api.open-meteo.com:80`에 실제 TCP 연결이 열리는지 확인**하고, 안 열리면 25초 한도 안에서 0.5초 간격으로 다시 확인합니다.
5. `Fetcher` 로 갱신(PC 중계 우선 → 직접 연결) → `SharedPreferences` 캐시·상태 저장 → `ACTION_REFRESHED` 브로드캐스트로 화면 갱신 → 화면이 꺼져 있던 경우 다음에 켤 때(`onResume`) 캐시를 다시 읽어 표시. v1.4부터 갱신이 이미 실행/대기 중이면 새 요청(알람·버튼·앱 실행)은 겹쳐 쌓이지 않고 버려집니다.
6. `finally`: 진행 마커를 지우고, 와이파이를 다시 끄고(우리를 켰을 때, 또는 절전 모드 + 와이파이 토글이 켜져 있을 때), 다음 알람을 30분 뒤로 걸고, 웨이크 락을 해제한 뒤 `ACTION_REFRESHED`를 다시 브로드캐스트합니다(성공·실패·예외 모두 `갱신 중…`이 반드시 지워짐).

필요 권한: `INTERNET`, `WAKE_LOCK`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE`. (v1.7 배터리 표시는 권한 추가 없음 — `ACTION_BATTERY_CHANGED` 는 누구나 읽는 sticky 브로드캐스트입니다.)

### PC 중계 (선택)

2013년 CPU에서 BouncyCastle TLS 1.2 핸드셰이크가 느리거나 막힌 경우, 같은 Wi-Fi의 PC가 대신 받아오게 할 수 있습니다.

```bash
python3 sam-dashboard/relay/sam_relay.py            # 기본 포트 8080
# 실행하면 표시되는 주소 예: http://192.168.0.10:8080/data.json
```

그 주소를 sam 앱의 **PC 중계 주소** 칸에 넣고 `저장` 하면, 이후에는 PC가 모든 항목을 대신 받아 앱에는 JSON 하나로 전달합니다.
(중계가 실패하면 앱은 자동으로 기기 직접 연결로 되돌아갑니다. 칸을 비우고 `지우기`하면 직접 연결로 복귀.)

### 표준 JSON 형식 (앱 캐시 · PC 중계 공용)

```json
{
  "updated": "07:09",
  "weather": {"temp": -13.9, "humidity": 51, "precip": 0, "code": 0, "sky": "맑음", "tmin": -14, "tmax": -7},
  "forecast": [{"date": "12/27(일)", "sky": "약한 눈", "tmin": -10, "tmax": 2}],
  "air": {"pm10": 12.3, "grade10": "좋음", "pm25": 11.7, "grade25": "좋음"},
  "fx": {"source": "yahoo", "usd_krw": 1332.78, "usd_chg": -0.26, "gbp_krw": 1704.03, "gbp_krw_chg": 0.02,
         "gbp_usd": 1.2796, "gbp_usd_chg": 0.36, "jpy_krw_100": 821.0, "jpy_chg": -0.58},
  "stocks": {"kospi": 5246.43, "kospi_chg": 0.44, "sp500": 7430.93, "sp500_chg": 0.71},
  "crypto": {"upbit_krw": 67586000, "upbit_chg": 2.15, "binance_usd": 50088.34, "binance_chg": 1.57},
  "fng": {"now": 15, "label": "극단적 공포", "yesterday": 13}
}
```

## 알아 둘 점 / 한계

- **실기 검증**: v1.1은 2013 교보 sam 실기에서 날씨·미세먼지·4일 예보·환율 4종·코스피·S&P 500·업비트·바이낸스·김프·500일 룰이 모두 정상이고 `공포탐욕`만 실패했습니다. v1.2는 암호군을 AES-128-GCM만 제시하도록 바꿔 실기에서 바이낸스·Yahoo 환율은 성공했지만, 코스피·S&P 500·업비트·공포탐욕이 `TlsFatalAlert: internal_error(80)`로 실패했습니다(첫 실행 08:52는 Wi-Fi가 아직 라우팅되기 전이라 `Network is unreachable`). v1.3은 원인 진단(`상세:` cause 사슬)·`internal_error(80)` 재시도·공유 SecureRandom·Wi-Fi 안정화 대기+TCP 확인으로 대응했고, 실기에서 앞선 요청은 성공하지만 나중 AES-GCM 요청 4건이 `bad_record_mac(20)`으로 실패하며 화면이 `갱신 중...`에 머물렀습니다. v1.4는 그 원인(Dalvik JIT의 GCM 오염)에 맞춰 `vmSafeMode="true"`·CBC 우선/폴백·재시도 1회·타임아웃 12초·중복 차단·stale 가드로 대응했고, **2013 교보 sam 실기에서 100% 성공했습니다** — 8개 항목 전부 정상 표시(공포·탐욕까지), 오류 0, `갱신 중…` 고착 없음, 절전 들어간 뒤 15분이 지나도 대기화면이 덮이지 않았습니다. v1.5는 이 v1.4 위에 헤더 문구 `· 30분 주기 갱신`만 더한 버전으로, **실기 설치 후 `10:19` 자동 갱신이 정상 동작**했습니다. v1.6은 원화 금액 표기를 앞 `₩`로 통일한 UI 문구 변경 버전입니다. v1.7은 헤더에 배터리 아이콘+`%` 를 더한 UI 버전, v1.8은 그 배터리 위젯을 약 70% 크기(몸통 36×20·글자 16px)로 줄인 UI 버전, v1.9는 그 배터리 아이콘의 픽셀을 정수 좌표로 다듬고 충전 번개표를 몸통 왼쪽 바깥으로 옮긴 UI 버전입니다. v2.0은 화면을 1024×758 가로로 고정(`android:screenOrientation="landscape"`)하고 왼쪽(날씨·미세먼지·예보·환율)과 오른쪽(지수·비트코인·공포탐욕·500일 룰) 두 열로 나눈 배치 변경 버전입니다. v2.1은 그 가로 배치에서 좌우 두 열의 행 제목·콘텐츠 높이·구분선을 같은 가로 그리드로 정렬하고 카드 내부 여백·글자 크기를 맞춘 UI 버전입니다. v1.9 이후의 UI 변경은 모두 실기 확인은 설치 후 받으면 됩니다.
- **v1.1 실기 결과 없이 고친 부분**: `DashboardView.java`(v6 레이아웃·대비)는 사용자 확인("실제론 잘 보여")에 따라 v1.1과 한 글자도 바꾸지 않았습니다.
- **딥슬립 모드 참고**: (1) 알람은 앱을 한 번 실행해야 걸리며, 재부팅하면 풀립니다(다시 앱을 열면 `onResume` 에서 자동 재예약). (2) 화면이 꺼진 동안 알람이 갱신해도 E-Ink 화면은 다음에 전원을 켤 때(`onResume`) 새 값으로 그려집니다. (3) sam 펌웨어의 기본 화면보호기/절전 이미지가 대시보드 위에 덮인다면 설정에서 `절전 모드 (딥슬립 허용)`를 끄세요(대신 화면이 계속 켜짐). (4) 와이파이를 켜고 연결되는 데 최대 25초, 전체 갱신에 수십 초가 걸릴 수 있으며 그동안은 `PARTIAL_WAKE_LOCK`(최대 90초)이 CPU 를 깨워 둡니다.
- 첫 실행 직후 데이터가 들어오기 전에는 `—` 자리표시자가 보입니다. 첫 갱신은 기기 성능에 따라 수십 초 걸릴 수 있습니다(그동안 `불러오는 중…` 표시, 이전 데이터 유지).
- 인증서 체인 검증을 하지 않습니다(공개 읽기 전용 JSON 전용). 개인 정보나 로그인 정보를 다루지 않습니다.
- 서명 키(`keystore/sam-dashboard.p12`, 비밀번호 `samdashboard`)는 공개된 고정 테스트용 키입니다. 같은 키로 계속 서명하므로 새 APK를 덮어 설치할 수 있습니다.
- 미세먼지 단위 표기는 미리보기의 `㎍/㎥` 대신 Android 2.3 기본 글꼴에 확실히 있는 `µg/m³` 를 씁니다.
- 기기 기본 글꼴(Droid Sans / Droid Sans Fallback)이 미리보기의 Noto Sans와 달라 글자 폭·두께가 몇 픽셀 다를 수 있습니다(좌표·크기·굵기는 동일).
- 앱 업데이트 후 새 버전을 설치할 때는 같은 서명 키라 덮어 설치가 됩니다. 버전 표기는 `AndroidManifest.xml` 의 `versionName`/`versionCode` 로 올립니다.
