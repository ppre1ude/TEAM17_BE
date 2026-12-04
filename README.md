# 🎒 실패 없는 취미 생활을 위한 장비 공유 커뮤니티 플랫폼 "장비빨"
<img width="255" height="118" alt="image" src="https://github.com/user-attachments/assets/ee147b2a-da9f-4469-a15e-d3d436115a2c" />

## 프로젝트 소개
> 장비빨은 취미 진입 장벽을 낮추기 위한 라이프스타일 커뮤니티 서비스입니다.<br/>
>현대인들은 새로운 취미를 시작하고 싶어 하지만, 수많은 장비 정보 속에서 선택의 피로를 느낍니다. <br/>
> 장비빨은 취미를 즐기는 유저들의 장비 조합과 생생한 활동 피드를 통해 확실한 구매 가이드를 제공할 수 있도록 합니다.


### 개발 기간 
>2025.08 ~ 2025.11 (4개월)
### 🛠 스택
<div align="left">
  <img src="https://img.shields.io/badge/Java-ED8B00?style=flat-square&logo=openjdk&logoColor=white" />
  <img src="https://img.shields.io/badge/Spring%20Boot-6DB33F?style=flat-square&logo=spring-boot&logoColor=white" />
  <img src="https://img.shields.io/badge/Spring%20Data%20JPA-6DB33F?style=flat-square&logo=spring&logoColor=white" />
  <img src="https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white" />
  <img src="https://img.shields.io/badge/Git-F05032?style=flat-square&logo=git&logoColor=white" />
  <img src="https://img.shields.io/badge/Swagger-85EA2D?style=flat-square&logo=swagger&logoColor=black" />
</div>
<br/>

### 아키텍쳐
<img width="915" height="285" alt="image" src="https://github.com/user-attachments/assets/e52be6dd-c0bf-4e2e-9d2b-170478062f38" />

### 팀 구성: Backend 4명
<img width="578" height="249" alt="image" src="https://github.com/user-attachments/assets/28ffdae0-0fc8-4960-8f60-fe8b85dba1fb" />

---

## 리뉴얼 (이 포크)

이 포크는 화면 리뉴얼에 맞춰 백엔드를 고친 것입니다. 위 내용은 원래 프로젝트의 소개입니다.

- 설계: [docs/renewal-design-backend.md](docs/renewal-design-backend.md) (구성도, ERD, 흐름 그림)
- 구현 계획: [docs/renewal-plan-backend.md](docs/renewal-plan-backend.md)
- 배포 점검표: [docs/renewal-plan-deploy.md](docs/renewal-plan-deploy.md)

### 로컬에서 실행

Docker가 켜져 있어야 합니다. MySQL은 Testcontainers가 띄웁니다. 설정값을 따로 넣지 않습니다.

```bash
./gradlew bootTestRun   # http://localhost:8080, 처음 데이터(취미 6개, 팩 17개)가 들어 있습니다
./gradlew test          # 테스트 전체. MySQL 8.4 위에서 돕니다
```

### 설정값

운영에서는 아래 이름의 환경 변수를 읽습니다. 이름만 모은 파일은 [.env.example](.env.example)입니다. 값은 저장소에 두지 않습니다.

| 이름 | 쓰는 곳 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | 운영에서는 `prod`. Docker 이미지의 기본값이다 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL |
| `JWT_SECRET` | 로그인 토큰 서명 키 |
| `FRONTEND_URL` | 화면 주소. 카카오 로그인 뒤 돌아갈 곳 |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_ADMIN_KEY`, `KAKAO_REDIRECT_URI` | 카카오 로그인 |
| `STORAGE_ENDPOINT`, `STORAGE_REGION`, `STORAGE_BUCKET`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY`, `STORAGE_PATH_STYLE` | 사진 저장소(S3 호환) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | 운영 계정. 서버가 뜰 때 이 값으로 맞춥니다. 둘 중 하나라도 비면 바꾸지 않습니다(앞에서 넣은 값은 DB에 남습니다). 비밀번호는 72바이트까지입니다 |

### 처음 데이터

`src/main/resources/db/migration/V2__seed.sql`은 화면 저장소의 목 시드에서 만듭니다. 직접 고치지 않습니다. **첫 배포 뒤에는 다시 만들지 않습니다.** 이미 적용된 파일이 바뀌면 Flyway가 서버를 띄우지 않습니다. 바뀐 값은 `V3`로 넣습니다.

```bash
node scripts/seed-to-sql.mjs <화면 저장소>/src/mocks/fixtures/seed.json > src/main/resources/db/migration/V2__seed.sql
```
