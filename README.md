# 🔬 로또 연구소

> 로또 번호를 **기록하고, 가설을 세우고, 숫자로 검증하는** 개인 분석 도구입니다.
> “이 방법이 정말 우연보다 잘 맞을까?”를 무작위 기대치와 비교해서 확인해 봅니다.

**🌐 운영 중인 사이트: [lottoyeonguso.kr](https://lottoyeonguso.kr)**

![Java](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![Vite](https://img.shields.io/badge/Vite-8-646CFF?logo=vite&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)


---

## 어떤 프로젝트인가요?

로또 번호별 출현 횟수는 회차가 쌓이면 대부분 평균 근처에 모입니다. 이 점에서 출발해
**“평균 근처의 평범한 번호(가운데 번호)를 중심으로 당첨 번호가 나오지 않을까?”** 라는 가설을 세우고,
그 가설이 지난 회차에서 우연보다 얼마나 잘 맞았는지를 통계로 확인하는 서비스입니다.

핵심 원칙은 두 가지입니다.

1. **미래를 엿보지 않는다.** 각 회차는 그 회차 *직전까지의* 데이터만으로 판정합니다. (look-ahead 방지)
2. **무작위와 비교한다.** 적중 횟수가 아니라 무작위 기대 횟수와의 차이, p-값으로 판단합니다.

### 가운데 번호 정하기

```
번호별 출현 횟수 = 당첨 번호 6개 + 보너스 번호 1개를 모두 누적
평균            = 회차 수 × 7 ÷ 45
가운데 번호      = 출현 횟수가  평균 ± z × 표준편차  안에 드는 번호   (기본 신뢰구간 60% → z = 0.842)
```

번호 45개를 *직전 회차 번호 / 가운데 번호 / 많은 양끝 번호 / 적은 양끝 번호* 로 나누고,
당첨 번호 6개가 각 묶음을 몇 개씩 포함하는지에 따라 **아홉 가지 가설**로 구분합니다.

## 주요 기능

| 구분 | 기능 |
|---|---|
| 📊 **분석** | 9개 가설 판정, 무작위 기대치 비교, p-값, 정규분포 시각화, 직전 회차 반복 출현 통계, 후보 조합 수와 1~5등 조합 수 계산 |
| 🎟️ **회차 데이터** | 회차별 당첨 번호 조회, 관리자 직접 입력, **엑셀 업로드**(Apache POI), 새 회차 **실시간 알림**(SSE) |
| 👤 **회원** | 아이디·비밀번호 가입(BCrypt), 닉네임, 탈퇴, 약관 버전 관리와 재동의, 만 19세 이상 확인 |
| 🧾 **마이페이지** | 가설 기반·무작위 번호 생성, 구매 번호 기록, 당첨 결과 확인 |
| 💬 **커뮤니티** | 글쓰기, 최신 100개 보관, 관리자 모더레이션, 실시간 갱신 |
| 🏆 **소통** | 당첨 회원 ↔ 관리자 1:1 채팅, 미니게임 순위 |
| 📚 **가이드** | 사용법·확률·가설 검증 방법을 설명하는 글 |
| 🛡️ **운영** | 관리자 화면(회원·글·회차 관리), 로그인·가입 **시도 횟수 제한**, 세션 쿠키 + CSRF, AdSense 연동(선택) |

## 기술 스택

- **Backend** — Java 17, Spring Boot 4.1, Spring Web MVC, Spring Security, Spring Data JPA, Gradle
- **Database** — H2 (파일 DB, 운영에서는 Docker 볼륨에 보관)
- **Frontend** — React 19, React Router 7, Vite 8 (SPA)
- **Realtime** — Server-Sent Events (회차·채팅·커뮤니티·게임)
- **Infra** — Docker 멀티 스테이지 빌드, Docker Compose, Caddy(자동 HTTPS), AWS Lightsail

## 구조

```
브라우저 ──HTTPS──▶ Caddy ──▶ Spring Boot (API + 빌드된 React 정적 파일) ──▶ H2 (Docker 볼륨)
```

```
lotto/
├─ src/main/java/com/example/lotto/   Spring Boot (API, 분석, 보안, 실시간 허브)
├─ src/test/java/com/example/lotto/   테스트
├─ frontend/                          React + Vite
│  └─ src/pages, components, guides   화면, 공통 컴포넌트, 가이드 글
├─ deploy/backup.sh                   DB 백업 스크립트
├─ Dockerfile                         프론트 빌드 → 백엔드 빌드 → 실행 이미지
├─ docker-compose.yml                 app + caddy
└─ Caddyfile                          HTTPS 리버스 프록시
```

