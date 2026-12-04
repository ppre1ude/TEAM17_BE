# 백엔드 리팩토링 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 기존 Spring Boot 백엔드를 도메인 정의와 목 서버의 계약에 맞게 고쳐서, 프론트엔드가 목 모드를 끄기만 하면 그대로 붙는 서버로 만든다.

**Architecture:** 쓰지 않는 기능을 먼저 지우고, MySQL(Testcontainers)과 Flyway 위에 테스트 기반을 세운 뒤, 기능을 세로로 한 덩어리씩(로그인 → 사진 → 팩 → 댓글 → 후기 → 처음 데이터 → 데모 되돌리기) 고친다. 덩어리마다 Flyway `V1`과 엔티티를 함께 고친다. 응답 모양은 이 문서의 "계약" 표가 정답이고, 그 표는 프론트엔드 목 서버(`C:/TEAM17_FE/src/mocks/handlers/`)에서 옮긴 것이다.

**Tech Stack:** Spring Boot 3.5.4, Java 21, Spring Security, JPA(Hibernate), MySQL, Flyway, jjwt 0.11.5, AWS SDK v2 S3 2.20.26, Thymeleaf, JUnit 5 + MockMvc + Testcontainers.

**Spec:** `docs/renewal-design-backend.md` (같은 저장소). 프론트엔드 쪽 일은 프론트엔드 저장소의 `docs/renewal-plan-8-backend-connect.md`, 배포는 `docs/renewal-plan-deploy.md`.

## Global Constraints

- 저장소는 포크 `ppre1ude/TEAM17_BE`(`C:/TEAM17_BE`)다. 원래 저장소(`upstream`)에는 올리지 않는다.
- PR은 포크의 `develop`으로 보낸다. PR 위에 PR을 쌓지 않는다. 아래 "PR 묶음" 하나가 `develop`에 합쳐진 뒤 다음 묶음의 브랜치를 만든다.
- 커밋은 `타입: 한국어 설명`. 꼬리말(Co-Authored-By 등) 없음. 올리기(push)와 PR 만들기는 사용자 확인을 받는다.
- 공개 저장소다. 비밀 값(JWT 비밀 키, 카카오 키, DB·저장소 접속 정보, 운영 계정 이메일·비밀번호)을 코드·설정 파일·테스트에 적지 않는다. 테스트는 그 자리에서 만든 값을 쓴다.
- 바뀌는 동작마다 실패하는 테스트를 먼저 쓴다. DB에 닿는 테스트는 Testcontainers MySQL로 돌린다. **로컬에서 테스트를 돌리려면 Docker Desktop이 켜져 있어야 한다**(지금 꺼져 있다. 작업 3을 시작할 때 사용자에게 켜 달라고 한다).
- 목록 테스트는 "내가 만든 것이 들어 있다/빠졌다"로 단언한다. 작업 13부터 DB에 처음 데이터(팩 17개)가 들어 있다.
- 첫 배포 전까지는 Flyway `V1__schema.sql`을 고쳐 쓴다. `V2` 이후 파일은 작업 13과 배포 뒤에만 만든다.
- 표와 칸 이름은 설계 7.1의 ERD를 따른다(예: `pack.like_count`, `feed.member_id`). 엔티티의 `@Column` 이름을 여기에 맞춘다.
- 응답의 칸 이름·타입은 아래 "계약" 표와 같아야 한다. 성공 상태 코드는 2xx면 되고(만들기는 지금처럼 201), 오류 상태 코드(400·401·403·404·409)는 표대로다.
- 사용자에게 보이는 문구는 도메인 용어(팩, 구성품·품목, 후기, 댓글, 저장)를 쓴다.
- 각 작업 끝에 `./gradlew test`가 통과한다.

## PR 묶음

| PR  | 브랜치                        | 작업  |
| --- | ----------------------------- | ----- |
| 1   | `refactor/cleanup-foundation` | 1~4   |
| 2   | `feat/auth`                   | 5~8   |
| 3   | `feat/pack-review-contract`   | 9~12  |
| 4   | `feat/seed-demo-deploy`       | 13~15 |

## 계약

목 서버에서 옮긴 응답 모양이다. `""`, `0`, `[]`, `false`로 적힌 칸은 화면 계약에 남아 있어서 보내지만 값은 언제나 그 값이다.

**오류**: `{ "message": string }` (다른 칸이 더 있어도 된다).

**회원**(`GET /api/auth/me`, 가입 응답): `userId:number, email:string|null, nickname:string, profileImageUrl:string, provider:"EMAIL"|"KAKAO"|"DEMO"`

**팩**(목록 원소, 상세, 만들기·고치기 응답):

```
id:number, name:string, description:string, categoryId:number, categoryName:string,
price:number(품목 가격의 합), mainImageUrl:string(없으면 ""),
items:[{ name:string, linkUrl:string, price:number, description:"", imageUrl:"" }],
hashtags:[{ id:number, hashtagName:string }],
likeCount:number, bookmarkCount:number, commentCount:number, reviewCount:number,
authorNickname:string, authorProfileImageUrl:string(없으면 ""), memberId:number,
createdAt:string, updatedAt:string,
interactionStatusResponseDto:{ isLiked:boolean, isBookmarked:boolean }
```

- 목록 두 개(`/packs`, `/categories/{id}/packs`)는 `{ "packs": [팩, ...] }`.
- 팩 좋아요: `{ success:true, likeCount:number, isLiked:boolean }`. 팩 저장: `{ isBookmarked:boolean, bookmarkCount:number }`.

**댓글**(목록은 Spring `Page`, 원소와 만들기·고치기 응답):

```
id:number, parentId:number|null, content:string, isDeleted:boolean,
createdAt:string, updatedAt:string,
author:{ id:number, name:string(닉네임), profileImageUrl:string },
isMine:boolean, likeCount:number, isLiked:boolean
```

- 댓글 좋아요: `{ likeCount:number, isLiked:boolean }`.

**후기**(목록은 Spring `Page`, 원소와 만들기·고치기 응답). 예전의 `stats`·`interactionStatus` 묶음 없이 납작하다:

```
feedId:number, packId:number, description:string, imageUrl:string(없으면 ""),
feedType:"REVIEW", hashtags:[], likeCount:number, commentCount:0, bookmarkCount:0,
createdAt:string,
author:{ userId:number, name:string(닉네임), profileImageUrl:string },
category:{ categoryId:number, categoryName:string }(팩의 취미),
packDeleted:boolean, isLiked:boolean, isBookmarked:false
```

- 후기 좋아요: `{ success:true, likeCount:number, isLiked:boolean }`.

**사진 올릴 주소**: `[{ presignedUrl:string, fileUrl:string("/api/files/...") }]`

**쓰기 요청의 오류 순서**: CSRF 토큰 없음 403 → 로그인 안 함 401 → 대상 없음(지워진 팩 포함) 404 → 내 것이 아님 403. 입력 규칙 위반은 400.

## Review Focus

1. 다른 회원의 사진 주소를 내 팩·후기에 넣은 뒤 지워서 남의 사진 파일을 지우는 것 → 사진 주소에 올린 회원 번호를 넣고, 저장할 때 글 작성자와 같은지 본다(작업 9·10·12).
2. 리프레시 토큰을 `jwt_token` 쿠키 자리에 넣는 것 → 토큰 종류를 확인해 로그인으로 치지 않는다(작업 5).
3. 카카오 `state`에 `//evil.com`, `/\evil.com`, `https://evil.com`을 넣는 것 → `/`로 보낸다(작업 7).
4. 탈퇴했거나 비활성이 된 회원의, 아직 만료되지 않은 액세스 토큰(최대 30분) → 로그아웃 상태로 처리하고 쿠키를 지운다(작업 6·8).
5. 이메일이 없는 카카오 회원이 두 명 이상 가입하는 것 → 이메일을 빈 글자가 아니라 NULL로 저장해 유일 제약에 걸리지 않는다(작업 7).

---

### Task 1: 쓰지 않는 API와 코드 지우기

**Files** (`src/main/java/com/starterpack/` 아래):

- Delete: `product/**`, `linkpolicy/**`, `admin/product/**`, `admin/linkpolicy/**`, `member/controller/**`, `member/dto/MyPage*.java`, `member/dto/MemberUpdateRequestDto.java`, `category/controller/**`, `pack/service/PackRecommendService.java`, `pack/dto/PackRecommendDto.java`, `pack/dto/PackLikerResponseDto.java`, `feed/entity/FeedBookmark.java`, `feed/entity/FeedComment.java`, `feed/repository/FeedBookmarkRepository.java`, `feed/repository/FeedCommentRepository.java`, `feed/service/FeedCommentService.java`, `feed/dto/FeedBookmarkResponseDto.java`, `feed/dto/FeedComment*.java`, `feed/dto/FeedLikerResponseDto.java`, `feed/specification/**`
- Delete: `src/main/resources/templates/admin/products/**`, `templates/admin/link-policies/**`, `src/test/java/com/starterpack/linkpolicy/**`
- Modify: `pack/controller/PackController.java`(`/packs/{id}/likes`, `/packs/recommendations` 지움), `feed/controller/FeedController.java`(`GET /{feedId}`, `/{feedId}/likes`, 댓글 4개, `/{feedId}/bookmark` 지움), `pack/service/PackService.java`·`feed/service/FeedService.java`·`member/service/MemberService.java`(지운 것에만 쓰이던 메서드와 `ProductRepository` 의존 지움), `pack/repository/PackRepository.java`(추천 쿼리 지움), `exception/ErrorCode.java`(`PRODUCT_NOT_FOUND`, `URL_*`, `LINK_POLICY_NOT_FOUND` 지움), `config/WebConfig.java`(CORS 매핑 지움), `config/SecurityConfig.java`(`.cors(...)` 지움), `templates/admin/fragments/sidebar.html`(상품·링크 정책 메뉴 지움)
- Test: `src/test/java/com/starterpack/RemovedApiTest.java`

**Interfaces:**

- Produces: 남는 `/api/**` 매핑은 설계 8.1의 표에 있는 것뿐이다(새 API 4개는 뒤 작업에서 생긴다).

- [ ] **1단계: 실패하는 테스트.** `@SpringBootTest @ActiveProfiles("test")`에서 `RequestMappingHandlerMapping`을 주입받아 등록된 (메서드, 주소 패턴)을 `"GET /api/..."` 글자로 모은다.

```java
@Test void 지운_API는_등록되어_있지_않다() {
    assertThat(mappings()).noneMatch(m ->
        m.contains(" /api/products") || m.contains(" /api/link-policies")
        || m.contains(" /api/members") || m.contains(" /api/categories")
        || m.endsWith(" /api/starterPack/packs/recommendations")
        || m.endsWith(" /api/starterPack/packs/{id}/likes")
        || m.equals("GET /api/feeds/{feedId}")
        || m.contains("/api/feeds/{feedId}/likes") || m.contains("/api/feeds/{feedId}/comments")
        || m.contains(" /api/feeds/comments") || m.contains("/api/feeds/{feedId}/bookmark")
        || m.contains(" /admin/products") || m.contains(" /admin/link-policies"));
}
```

- [ ] **2단계:** `./gradlew test --tests RemovedApiTest` → FAIL(주소가 남아 있다).
- [ ] **3단계:** 위 파일을 지우고 고친다. 지운 뒤 아무 데서도 쓰이지 않게 된 클래스·메서드·import도 함께 지운다. 엔티티의 칸(`feed.bookmark_count` 등)은 아직 그대로 둔다.
- [ ] **4단계:** `./gradlew test` → PASS. `RepositorySmokeTest`가 지운 것을 쓰면 그 부분만 지운다.
- [ ] **5단계: 커밋** `refactor: 화면이 부르지 않는 API와 상품·링크 정책 코드를 지움`

### Task 2: 관리자 화면을 보기와 내리기로 줄이기

**Files:**

- Modify: `admin/pack/AdminPackController.java`, `admin/feed/AdminFeedController.java`, `admin/member/AdminMemberController.java`, `admin/category/AdminCategoryController.java`
- Modify: `templates/admin/packs/list.html`, `templates/admin/feed/list.html`, `templates/admin/members/list.html`, `templates/admin/categories/list.html`
- Delete: `templates/admin/packs/form.html`, `templates/admin/feed/form.html`, `templates/admin/feed/detail.html`, `templates/admin/members/form.html`, `templates/admin/members/detail.html`, `templates/admin/categories/form.html`
- Test: `src/test/java/com/starterpack/admin/AdminScreenTest.java`

**Interfaces:**

- Produces: 남는 관리자 주소는 `GET /admin`, `GET·POST /admin/login`, `GET /admin/packs`, `POST /admin/packs/{id}/delete`, `GET /admin/feeds`, `POST /admin/feeds/{id}/delete`, `GET /admin/members`, `POST /admin/members/{userId}/toggle-active`, `GET /admin/categories`뿐이다(모두 지금 있는 주소다). 내리기는 작성자 삭제와 같은 서비스 메서드(`PackService.delete`, `FeedService.deleteFeed`)를 관리자 회원으로 부른다.
- 회원 목록의 열은 번호, 닉네임, 이메일, 가입 방법, 역할, 활성 여부만 둔다(작업 5에서 다른 칸이 사라진다).

- [ ] **1단계: 실패하는 테스트.** MockMvc, ADMIN 회원의 실제 `jwt_token` 쿠키로 요청한다.

```java
@Test void 남는_관리자_주소만_등록되어_있다()      // /admin/** 의 (메서드, 주소) 집합이 위 목록과 정확히 같다
@Test void 팩을_내리면_API_목록에서_빠진다()        // POST /admin/packs/{id}/delete → GET /api/starterPack/packs 에 없음
@Test void 후기를_내리면_API_목록에서_빠진다()
@Test void 회원_활성을_끄고_다시_켠다()             // toggle-active 두 번, isActive false → true
@Test void 일반_회원은_관리자_화면에_못_들어간다()  // GET /admin/packs → 403
```

- [ ] **2단계:** `./gradlew test --tests AdminScreenTest` → FAIL(추가·수정 주소가 남아 있다).
- [ ] **3단계:** 컨트롤러에서 추가·수정·상세·필터·회원 삭제 메서드를 지우고, 목록 화면에서 그 링크와 버튼을 지운다. 취미 화면에는 목록만 남긴다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `refactor: 관리자 화면을 목록 보기와 내리기만 남김`

### Task 3: 테스트 기반 (MySQL, Flyway, 한국 시간, CI)

**Files:**

- Modify: `build.gradle`(추가: `org.flywaydb:flyway-core`, `org.flywaydb:flyway-mysql`, 테스트용 `spring-boot-testcontainers`, `org.testcontainers:junit-jupiter`, `org.testcontainers:mysql`, `spring-security-test`. 삭제: H2 세 줄)
- Create: `src/main/resources/db/migration/V1__schema.sql`(지금 남은 엔티티의 표를 설계 7.1의 이름으로)
- Modify: `src/main/resources/application.yml`(공통: `spring.jpa.hibernate.ddl-auto: validate`, `spring.jpa.open-in-view: false`, 값은 모두 환경 변수에서 읽음), `application-prod.yml`(운영에만 다른 것: `server.port: ${PORT}`, `server.forward-headers-strategy: native`, Swagger 끔. 잘못 들여쓴 `hibernate:` 블록 고침)
- Delete: `application-dev.yml`, `application-test.yml`, `schema-h2.sql`, `data-h2.sql`, `schema-mysql.sql`, `data.sql`
- Modify: `StarterPackApplication.java`(클래스가 읽힐 때 기본 시간대를 `Asia/Seoul`로)
- Create: `src/test/resources/application-test.yml`(테스트용 값: 그 자리에서 만든 JWT 키, 가짜 카카오·저장소 값, `app.frontend-url: http://localhost:5173`, `app.cookie.secure: false`)
- Create: `src/test/java/com/starterpack/support/TestcontainersConfig.java`, `IntegrationTest.java`, `Fixtures.java`, `ContractAssert.java`, `src/test/java/com/starterpack/TestStarterPackApplication.java`
- Create: `.github/workflows/ci.yml`
- Modify: `src/test/java/com/starterpack/StarterPackApplicationTests.java`, `RemovedApiTest.java`, `admin/AdminScreenTest.java`(새 기반으로 옮김). Delete: `repository/RepositorySmokeTest.java`

**Interfaces:**

- Produces:
  - `TestcontainersConfig`: `@Bean @ServiceConnection MySQLContainer<?> mysql()`(이미지 `mysql:8.4`. 배포 점검표에서 Railway의 MySQL 버전을 확인해 다르면 맞춘다).
  - `abstract class IntegrationTest`: `@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional @Import(TestcontainersConfig.class)`. `protected MockMvc mvc; protected Fixtures fx;`
  - `Fixtures`: `Member member(String nickname)`, `Member admin()`, `Pack pack(Member owner, int... itemPrices)`, `PackComment comment(Member author, Pack pack)`, `Feed review(Member author, Pack pack)`, `Cookie loginCookie(Member m)`(`jwt_token`). 뒤 작업이 엔티티를 바꾸면 `Fixtures`도 함께 고친다.
  - `ContractAssert.hasExactKeys(ResultActions result, String jsonPath, String... keys)`: 그 위치의 객체가 정확히 그 칸들만 가진다.
  - `TestStarterPackApplication.main`: `SpringApplication.from(StarterPackApplication::main).with(TestcontainersConfig.class)`를 `test` 프로필로 띄운다. 로컬 실행은 `./gradlew bootTestRun`.
  - 설정 키: `jwt.secret-key`(`JWT_SECRET`), `app.frontend-url`(`FRONTEND_URL`), `app.cookie.secure`(기본 `true`), `kakao.client-id`·`client-secret`·`admin-key`·`redirect-uri`(`KAKAO_*`), `storage.endpoint`·`region`·`bucket`·`access-key`·`secret-key`(`STORAGE_*`), `admin.email`·`admin.password`(`ADMIN_EMAIL`, `ADMIN_PASSWORD`), DB는 `DB_URL`·`DB_USERNAME`·`DB_PASSWORD`.

- [ ] **1단계: 실패하는 테스트** (`StarterPackApplicationTests extends IntegrationTest`)

```java
@Test void MySQL에서_Flyway가_만든_표가_엔티티와_맞는다() { }   // 컨텍스트가 뜨면 통과(ddl-auto: validate)
@Test void 기본_시간대는_한국_시간이다() {
    assertThat(TimeZone.getDefault().getID()).isEqualTo("Asia/Seoul");
}
@Test void Flyway_기록에_V1이_있다() {
    assertThat(jdbc.queryForObject(
        "select count(*) from flyway_schema_history where version='1'", Integer.class)).isEqualTo(1);
}
```

- [ ] **2단계:** `./gradlew test --tests StarterPackApplicationTests` → FAIL(Flyway 없음, 시간대가 시스템 값).
- [ ] **3단계:** 위 파일을 만들고 고친다. `V1__schema.sql`은 엔티티에서 뽑은 DDL을 정리해서 쓴다(외래 키, 유일 제약, `utf8mb4`). DB 기본값으로 시각을 채우지 않는다(시각은 애플리케이션이 한국 시간으로 넣는다).
- [ ] **4단계:** `./gradlew test` → PASS. `./gradlew bootTestRun`으로 서버가 뜨고 `GET http://localhost:8080/actuator/health`가 `UP`인지 본다.
- [ ] **5단계:** `ci.yml`: `pull_request`와 `develop` push에서 Temurin 21로 `./gradlew test`. `gradlew`에 실행 권한이 없으면 `git update-index --chmod=+x gradlew`.
- [ ] **6단계: 커밋** `build: MySQL·Flyway 테스트 기반과 CI를 더함`

### Task 4: 오류 본문과 보안 경로

**Files:**

- Modify: `exception/ErrorResponse.java`(`errorMessage` → `message`), `exception/GlobalExceptionHandler.java`, `auth/exception/CustomAuthenticationEntryPoint.java`, `auth/exception/CustomAccessDeniedHandler.java`
- Modify: `config/SecurityConfig.java`, `config/PlainTextCookieCsrfTokenRepository.java`
- Test: `src/test/java/com/starterpack/SecurityContractTest.java`

**Interfaces:**

- Produces:
  - 모든 오류 응답 본문에 `message`가 있다. 없는 주소는 404(`NoResourceFoundException`), 지원하지 않는 메서드는 405, 읽을 수 없는 본문은 400이다. 처리하지 못한 예외만 500이다.
  - 로그인 없이 열리는 것: `GET /api/auth/csrf-token`, `POST /api/auth/signup`·`login`·`demo`·`refresh`·`logout`, `GET /api/auth/kakao/callback`, `GET /api/starterPack/packs`, `GET /api/starterPack/packs/*`, `GET /api/starterPack/categories/*/packs`, `GET /api/starterPack/*/comments`, `GET /api/feeds`, `GET /api/files/**`, `/actuator/health`. 그 밖의 `/api/**`는 로그인이 필요하다.
  - CSRF 검사를 건너뛰는 것: `signup`, `login`, `demo`, `refresh`, `kakao/callback`, `csrf-token`. `XSRF-TOKEN` 쿠키는 `SameSite=Lax`, `Secure`는 `app.cookie.secure`, `Domain` 없음.

- [ ] **1단계: 실패하는 테스트** (`extends IntegrationTest`)

```java
@Test void 오류_본문에_message가_있다()            // GET /api/starterPack/packs/999999 → 404, $.message 존재, $.errorMessage 없음
@Test void 로그인이_필요한_API는_401과_message()    // POST /api/starterPack/packs (CSRF 있음, 쿠키 없음)
@Test void CSRF_토큰이_없으면_403()                // 로그인 쿠키 있음, X-XSRF-TOKEN 없음 → 403, $.message 존재
@Test void 실제_CSRF_흐름이_통과한다()             // GET csrf-token 의 헤더 값과 XSRF-TOKEN 쿠키로 POST → 403 이 아님
@Test void 없는_주소는_404()                       // 로그인한 회원이 GET /api/nope → 404
@Test void 공개_GET은_로그인_없이_200()            // /packs, /categories/2/packs, /{packId}/comments, /api/feeds
@Test void XSRF_쿠키는_Lax이고_Domain이_없다()
@Test void CORS_헤더를_주지_않는다()               // Origin 헤더를 붙여도 Access-Control-Allow-Origin 없음
@Test void API_응답은_캐시하지_않는다()            // GET /api/starterPack/packs 의 Cache-Control 에 no-store
```

- [ ] **2단계:** → FAIL(`errorMessage`, `SameSite=None`, 공개 경로 오타 `/api/api/...`).
- [ ] **3단계:** 구현한다. 공개 경로는 `SecurityConfig` 한 곳의 목록으로만 둔다(필터가 따로 목록을 갖지 않게 하는 일은 작업 6).
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `fix: 오류 본문의 칸 이름을 message로 바꾸고 공개 경로와 CSRF 쿠키를 고침`

### Task 5: 회원, 가입, 이메일·데모 로그인, 토큰과 쿠키

**Files:**

- Modify: `member/entity/Member.java`(지움: `name`, `birthDate`, `gender`, `phoneNumber`, `hobby`, `bio`, `refreshToken`, 기본 프로필 사진. `email` NULL 허용. `Provider`에 `DEMO`), `V1__schema.sql`(같은 변경). Delete: `member/entity/Gender.java`
- Modify: `member/service/MemberService.java`, `member/repository/MemberRepository.java`, `member/dto/MemberCreationRequestDto.java`. Delete: `member/dto/MemberResponseDto.java`
- Modify: `auth/dto/LocalSignUpRequestDto.java`, `auth/jwt/JwtTokenUtil.java`, `auth/service/AuthService.java`, `auth/controller/AuthController.java`, `auth/service/MemberDetailsServiceImpl.java`, `admin/login/AdminLoginController.java`, `templates/admin/members/list.html`
- Create: `auth/AuthCookies.java`, `auth/dto/MeResponseDto.java`
- Modify: `src/test/java/com/starterpack/support/Fixtures.java`(`Member demo()` 더함, `loginCookie`를 새 토큰으로)
- Test: `src/test/java/com/starterpack/auth/AuthApiTest.java`, `auth/JwtTokenUtilTest.java`

**Interfaces:**

- Produces:
  - `JwtTokenUtil`: `String createAccessToken(Long memberId, Role role)`, `String createRefreshToken(Long memberId)`, `Optional<Long> parseAccess(String token)`, `Optional<Long> parseRefresh(String token)`. 토큰에 종류(`typ`: `access`·`refresh`)를 담고, 종류가 다르거나 만료·위조면 빈 값이다. 만료는 액세스 30분, 리프레시 14일.
  - `AuthCookies`(빈): `ResponseCookie access(String token)`, `refresh(String token)`, `clearAccess()`, `clearRefresh()`. 이름 `jwt_token`·`refresh_token`, HttpOnly, `SameSite=Lax`, `Path=/`, `Secure`는 `app.cookie.secure`, `Domain` 없음.
  - `LocalSignUpRequestDto(String email, String password, String nickname)`: 이메일 형식·100자 이하, 비밀번호 8~72자, 닉네임 `^[가-힣a-zA-Z0-9]{2,20}$`.
  - `MeResponseDto(Long userId, String email, String nickname, String profileImageUrl, String provider)`. `profileImageUrl`이 없으면 `""`.
  - `MemberRepository.findFirstByProvider(Provider provider)`.
  - API: `POST /api/auth/signup` 201 + `MeResponseDto`(이메일 중복·닉네임 중복 409, 규칙 위반 400). `POST /api/auth/login` 200 본문 없음 + 쿠키 둘(틀리면 401, 비활성 회원·비밀번호 없는 회원도 401). `POST /api/auth/demo` 200 본문 없음 + 쿠키 둘(요청 본문 없음). `POST /api/auth/refresh` 200 `{}` + 새 `jwt_token`(리프레시 쿠키가 없거나 틀리면 401). `POST /api/auth/logout` 200 + 쿠키 둘 지움. `GET /api/auth/me` 200 `MeResponseDto`(로그인 안 했으면 401).

- [ ] **1단계: 실패하는 테스트**

```java
// JwtTokenUtilTest
@Test void 액세스_토큰에서_회원_번호를_읽는다()
@Test void 리프레시_토큰은_액세스로_읽히지_않는다()   // parseAccess(createRefreshToken(1L)) 가 빈 값  (Review Focus 2)
@Test void 만료된_토큰은_빈_값이다()

// AuthApiTest extends IntegrationTest
@Test void 이메일_비밀번호_닉네임으로_가입한다()       // 201, 계약의 회원 칸과 정확히 같음, provider "EMAIL"
@Test void 예전_칸을_보내도_무시하고_가입된다()        // name, birthDate 등이 와도 201
@Test void 닉네임_규칙이_틀리면_400()                  // "a", 21자, "탈퇴한 회원"(공백)
@Test void 같은_이메일은_409()
@Test void 같은_닉네임은_409()
@Test void 로그인하면_쿠키_둘이_Lax_HttpOnly로_온다()  // Max-Age 1800, 1209600. Domain 없음
@Test void 비밀번호가_틀리면_401()
@Test void 비활성_회원은_로그인_401()
@Test void 데모_로그인은_본문_없이_데모_회원으로_들어간다()      // 이어서 GET /me → nickname "데모 계정", provider "DEMO"
@Test void 두_사람이_같은_데모_계정에_들어가도_둘_다_유지된다()  // 로그인 두 번, 첫 쿠키로 refresh → 200
@Test void me는_로그인_안_하면_401()
@Test void refresh는_리프레시_쿠키로_새_액세스_쿠키를_준다()
@Test void logout은_쿠키_둘을_지운다()                 // Max-Age=0
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다. 로그인·가입·카카오·관리자 로그인이 쿠키를 만드는 곳은 모두 `AuthCookies`를 쓴다. `MemberDetailsServiceImpl`에 회원 번호로 찾는 `loadById(Long)`를 더한다. 관리자 화면의 이메일 로그인은 그대로 둔다. 리프레시 토큰을 DB에 저장하거나 비교하지 않는다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 가입을 이메일·비밀번호·닉네임으로 줄이고 데모 로그인을 더함`

### Task 6: 조용한 토큰 재발급

**Files:**

- Modify: `auth/jwt/JwtTokenFilter.java`, `auth/jwt/JwtTokenResolver.java`, `config/SecurityConfig.java`(필터를 빈으로, 공개 주소 목록을 필터에 넘기지 않음)
- Test: `src/test/java/com/starterpack/auth/SilentRefreshTest.java`

**Interfaces:**

- Consumes: `JwtTokenUtil.parseAccess`·`parseRefresh`, `AuthCookies`, `MemberDetailsServiceImpl.loadById`.
- Produces: 필터는 `/api/**`와 `/admin/**`의 모든 요청에서 돈다(공개 GET도 건너뛰지 않는다). 순서:
  1. `jwt_token`이 유효하고 회원이 활성이면 그 회원으로 처리한다.
  2. 아니고 `refresh_token`이 유효하고 회원이 활성이면 그 회원으로 처리하고, 응답에 새 `jwt_token` 쿠키를 붙인다.
  3. 쿠키가 하나라도 있었는데 1·2가 아니면 로그아웃 상태로 넘기고, 두 쿠키를 지우는 `Set-Cookie`를 붙인다.
  4. 쿠키가 없으면 아무것도 붙이지 않는다.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 공개_GET도_로그인한_회원_기준으로_답한다()              // 내가 저장한 팩: GET /packs 의 그 팩 isBookmarked true
@Test void 액세스_쿠키_없이_리프레시만_있으면_새_액세스_쿠키가_온다() // GET /packs → 200, Set-Cookie jwt_token, isBookmarked true
@Test void 리프레시만으로_로그인이_필요한_API도_통과한다()          // POST 팩 좋아요 → 200
@Test void 리프레시가_위조면_쿠키_둘을_지우고_공개는_200_보호는_401()
@Test void 비활성_회원의_유효한_액세스_토큰은_로그아웃_상태다()     // GET /me → 401, 쿠키 둘 Max-Age=0  (Review Focus 4)
@Test void 쿠키가_없으면_Set_Cookie를_붙이지_않는다()
```

- [ ] **2단계:** → FAIL(지금 필터는 공개 주소를 건너뛰고, 리프레시 쿠키를 보지 않는다).
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 액세스 토큰이 없으면 리프레시 쿠키로 조용히 다시 발급함`

### Task 7: 카카오 로그인

**Files:**

- Modify: `auth/kakao/KakaoApiClient.java`, `auth/dto/KakaoUserInfoResponseDto.java`, `auth/service/AuthService.java`, `auth/controller/AuthController.java`, `member/service/MemberService.java`, `member/service/NicknameService.java`
- Create: `auth/SafeRedirect.java`
- Test: `src/test/java/com/starterpack/auth/KakaoLoginTest.java`, `auth/SafeRedirectTest.java`

**Interfaces:**

- Produces:
  - `KakaoApiClient`: `String fetchAccessToken(String code)`(요청에 `client_secret`과 `kakao.redirect-uri`를 담는다), `KakaoUserInfoResponseDto fetchUserInfo(String accessToken)`(회원번호 `id`, `kakao_account.profile.nickname`, `kakao_account.profile.profile_image_url`만 읽는다).
  - `SafeRedirect.path(String state)`: `/`로 시작하고 둘째 글자가 `/`나 `\`가 아니며 제어 문자가 없으면 그대로, 아니면 `"/"`.
  - `NicknameService.uniqueFrom(String base)`: 쓰이지 않으면 그대로, 쓰이면 뒤에 2부터 숫자를 붙인다. `base`가 비었으면 지금의 임의 닉네임을 쓴다. 50자를 넘지 않게 자른다.
  - `GET /api/auth/kakao/callback?code&state`: 성공하면 쿠키 둘 + 302 `app.frontend-url + SafeRedirect.path(state)`. `code`가 없거나(사용자가 취소) 카카오 요청이 실패하거나 회원이 비활성이면 쿠키 없이 302 `app.frontend-url + "/login"`.
  - (전체 검토 뒤 더함) `state`는 `확인 값:경로`다. 확인 값이 `kakao_state` 쿠키와 같을 때만 진행하고 쿠키를 지운다. 다르거나 없으면 카카오를 부르지 않고 `/login`으로 보낸다(설계 9.3).
  - 회원 찾기는 `(KAKAO, provider_id)`로만 한다. 이메일은 받지 않고 NULL로 둔다.

- [ ] **1단계: 실패하는 테스트.** `KakaoApiClient`는 `@MockitoBean`으로 바꾼다.

```java
// SafeRedirectTest
@ParameterizedTest @ValueSource(strings = {"/starterpack/3", "/mypage?tab=mine"}) void 경로는_그대로(String s)
@ParameterizedTest @ValueSource(strings = {"//evil.com", "/\\evil.com", "https://evil.com", "evil", ""})
void 나머지는_루트(String s)                                        // Review Focus 3
@Test void null도_루트()

// KakaoLoginTest
@Test void 처음_온_카카오_회원은_가입되고_state_경로로_돌아간다()  // 302 Location http://localhost:5173/starterpack/3, 쿠키 둘
@Test void 다시_온_카카오_회원은_같은_회원이다()
@Test void 닉네임이_쓰이고_있으면_숫자를_붙인다()                 // "민수" 있음 → "민수2"
@Test void 이메일_없는_카카오_회원_두_명이_가입된다()             // Review Focus 5
@Test void 사용자가_취소하면_로그인_화면으로_돌아간다()            // ?error=access_denied → 302 .../login, 쿠키 없음
@Test void 카카오가_실패해도_500이_아니라_로그인_화면으로_간다()
@Test void 비활성_카카오_회원은_로그인되지_않는다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다. 지금 코드에 박혀 있는 `https://team-17-fe-theta.vercel.app`을 지운다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 카카오 로그인이 설정값과 state로 돌아갈 곳을 정함`

### Task 8: 회원 탈퇴

**Files:**

- Modify: `member/entity/Member.java`(`withdrawnAt` 더함, `withdraw()`, `displayName()`, `displayProfileImageUrl()`), `V1__schema.sql`(`member.withdrawn_at datetime null`)
- Modify: `auth/kakao/KakaoApiClient.java`(`unlink`), `auth/service/AuthService.java`, `auth/controller/AuthController.java`, `admin/member/AdminMemberController.java`
- Test: `src/test/java/com/starterpack/auth/WithdrawTest.java`

**Interfaces:**

- Produces:
  - `DELETE /api/auth/me`: 204 + 쿠키 둘 지움. 데모 계정(`provider == DEMO`)과 운영 계정(`role == ADMIN`)은 403.
  - `Member.withdraw()`: `isActive=false`, `withdrawnAt=지금`, `email`·`password`·`providerId`·`profileImageUrl`을 NULL로, `nickname`을 `"withdrawn-" + 임의 UUID`로(전체 검토 뒤 바꿈: 회원 번호면 남이 그 닉네임을 먼저 차지해 탈퇴를 막을 수 있다).
  - `Member.displayName()`: 탈퇴했으면 `"탈퇴한 회원"`, 아니면 닉네임. `Member.displayProfileImageUrl()`: 탈퇴했거나 없으면 `""`. 작업 10~12의 응답이 작성자를 넣을 때 이 둘만 쓴다.
  - `KakaoApiClient.unlink(String providerId)`: `POST https://kapi.kakao.com/v1/user/unlink`, 헤더 `Authorization: KakaoAK {kakao.admin-key}`, 본문 `target_id_type=user_id&target_id={providerId}`. 실패하면 로그만 남기고 탈퇴는 계속한다.
  - 관리자 화면의 `toggle-active`는 탈퇴한 회원을 되살리지 않는다(아무 일도 하지 않는다).

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 탈퇴하면_사람을_알아볼_칸이_지워진다()             // email, password, providerId, profileImageUrl null. nickname "withdrawn-{id}". isActive false
@Test void 탈퇴하면_쿠키가_지워지고_그_토큰으로_못_들어온다()  // 탈퇴 전 쿠키로 GET /me → 401  (Review Focus 4)
@Test void 같은_이메일로_다시_가입하면_새_회원이다()
@Test void 카카오_회원은_연결_끊기를_부른다()                 // verify(kakao).unlink("12345")
@Test void 연결_끊기가_실패해도_탈퇴된다()
@Test void 데모_계정은_403()
@Test void 운영_계정은_403()
@Test void 탈퇴한_회원의_displayName은_탈퇴한_회원이다()
@Test void 관리자가_탈퇴한_회원을_되살릴_수_없다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 회원 탈퇴를 더함`

### Task 9: 사진 저장소

**Files:**

- Modify: `config/S3Config.java`(`storage.*` 값으로, `endpointOverride`), `s3/service/S3Service.java`, `s3/controller/S3Controller.java`, `s3/dto/*.java`
- Create: `s3/controller/FileController.java`
- Test: `src/test/java/com/starterpack/s3/StorageTest.java`

**Interfaces:**

- Produces:
  - 파일 키: `{dir}/{올린 회원 번호}-{UUID}.{확장자}`. `dir`은 `packs`·`feed`만. 확장자는 `contentType`에서 정한다(`image/jpeg`→`jpg`, `image/png`→`png`, `image/webp`→`webp`, `image/gif`→`gif`). 요청의 `fileName`은 키에 쓰지 않는다.
  - `POST /api/s3/presigned-urls?dirName=`(로그인 필요): 계약의 "사진 올릴 주소". 모르는 `dirName`이나 `contentType`은 400. 올릴 주소는 10분, ACL을 붙이지 않고 `Content-Type`을 서명에 넣는다.
  - `GET /api/files/{dir}/{name}`(공개): 키가 위 모양이면 302로 1시간짜리 보기 주소, 헤더 `Cache-Control: private, max-age=1800`. 아니면 404.
  - `S3Service.isOwnFileUrl(String fileUrl, String dir, Long memberId)`: `/api/files/{dir}/{memberId}-...` 모양일 때만 참.
  - `S3Service.deleteByFileUrl(String fileUrl)`: 우리 주소 모양이 아니거나 비었으면 아무것도 하지 않는다. 저장소가 실패하면 로그만 남긴다(글 삭제는 실패하지 않는다).

- [ ] **1단계: 실패하는 테스트.** `S3Client`만 `@MockitoBean`. `S3Presigner`는 실제 것(서명은 네트워크 없이 계산된다).

```java
@Test void 올릴_주소와_fileUrl을_준다()           // fileUrl 이 ^/api/files/packs/{내 번호}-[0-9a-f-]{36}\.jpg$, presignedUrl 에 x-amz-acl 없음
@Test void 모르는_dirName은_400()                // "reviews", "../x"
@Test void 모르는_contentType은_400()            // "image/svg+xml", "text/html"
@Test void 로그인_안_하면_401()
@Test void 데모_계정도_올릴_주소를_받는다()
@Test void 보기_주소로_302_이동한다()             // Location 이 버킷 주소(storage.endpoint 의 호스트 앞에 버킷 이름)로 시작, Cache-Control private, max-age=1800
@Test void 모양이_틀린_키는_404()                // /api/files/packs/x.jpg, /api/files/other/1-{uuid}.jpg, /api/files/packs/1-{uuid}.svg
@Test void isOwnFileUrl은_남의_번호면_거짓()      // Review Focus 1
@Test void deleteByFileUrl은_우리_주소만_지운다() // 외부 주소·빈 값 → S3Client 호출 없음
@Test void 저장소가_실패해도_예외를_던지지_않는다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 사진을 비공개 저장소에 두고 /api/files 로 보여 줌`

### Task 10: 팩

**Files:**

- Modify: `pack/entity/Pack.java`(지움 `price`. 더함 `reviewCount`, `createdAt`, `updatedAt`, `deletedAt`. 취미 필수), `pack/entity/PackItem.java`(더함 `price`. 지움 `description`, `imageUrl`. 링크는 없으면 빈 글자), `category/entity/Category.java`(`src` 지움), `V1__schema.sql`
- Modify: `pack/dto/PackCreateRequestDto.java`, `PackUpdateRequestDto.java`, `PackItemDto.java`, `PackDetailResponseDto.java`, `PackLikeResponseDto.java`, `PackBookmarkResponseDto.java`. Delete: `PackResponseDto.java`
- Modify: `pack/repository/PackRepository.java`, `pack/service/PackService.java`, `pack/controller/PackController.java`, `admin/pack/AdminPackController.java`, `templates/admin/packs/list.html`
- Test: `src/test/java/com/starterpack/pack/PackApiTest.java`

**Interfaces:**

- Consumes: `S3Service.isOwnFileUrl`·`deleteByFileUrl`, `Member.displayName()`·`displayProfileImageUrl()`.
- Produces:
  - 요청 본문(만들기·고치기 같음): `{ categoryId, name, description, mainImageUrl, items:[{ name, linkUrl, price }], hashtagNames:[] }`. 본문의 `price`와 모르는 칸은 무시한다.
  - 입력 규칙(프론트엔드 `src/utils/packForm.ts`와 같다): 이름은 앞뒤 공백을 빼고 1~40자. 설명 200자 이하. 품목 1~30개, 품목 이름 1~60자, 품목 가격 0 이상 99,999,999 이하 정수, 링크는 비었거나 `http://`·`https://`로 시작하는 주소. 태그 10개 이하, 각 15자 이하, `^[가-힣a-zA-Z0-9]+$`. 취미는 있는 번호. `mainImageUrl`은 `""`이거나 작성자의 `packs` 사진 주소(`isOwnFileUrl`).
  - `PackRepository`: `Optional<Pack> findActiveById(Long id)`, `List<Pack> findAllActive()`, `List<Pack> findAllActiveByCategoryId(Long categoryId)`(모두 `deleted_at is null`, 최신순), `incrementReviewCount(Long id)`, `decrementReviewCount(Long id)`.
  - `PackService.delete(Long id, Member member)`: `deletedAt`을 채우고 `mainImageUrl`의 파일을 지운다. 204.
  - 지워진 팩은 상세·고치기·지우기·좋아요·저장이 모두 404다.
  - 고치면서 사진이 바뀌면 예전 파일을 지운다. 고쳐도 `createdAt`은 그대로다.
  - 응답은 계약의 "팩". 좋아요·저장 응답도 계약대로.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 목록은_packs로_감싸고_계약의_칸과_같다()     // hasExactKeys: $.packs[0], .items[0], .hashtags[0], .interactionStatusResponseDto
@Test void 합계는_품목_가격의_합이다()                 // 12000 + 8000 → price 20000. 본문에 price 999 를 보내도 20000
@Test void 만들면_작성_시각이_한국_시간이다()           // createdAt 이 LocalDateTime.now(Asia/Seoul) 과 1분 안
@Test void 사진이_없으면_mainImageUrl은_빈_글자다()
@Test void 품목이_없으면_400()
@Test void 품목_가격이_없으면_400()
@Test void 링크가_http가_아니면_400()                  // "javascript:alert(1)", "coupang.com/x"
@Test void 이름_41자는_400()
@Test void 태그_11개는_400()
@Test void 없는_취미는_400()
@Test void 남의_사진_주소를_넣으면_400()               // Review Focus 1
@Test void 바깥_주소를_사진으로_넣으면_400()           // https://evil.example/a.jpg
@Test void 남의_팩은_고치지도_지우지도_못한다_403()
@Test void 지우면_목록에서_빠지고_상세는_404()         // 행은 남는다: deleted_at not null
@Test void 지우면_사진_파일도_지운다()
@Test void 사진을_바꾸면_예전_파일을_지운다()
@Test void 지워진_팩에_좋아요와_저장은_404이고_세는_칸이_그대로다()
@Test void 좋아요를_두_번_누르면_켜졌다_꺼진다()       // { success:true, likeCount:1, isLiked:true } → { ..., 0, false }
@Test void 저장_응답에_bookmarkCount가_있다()
@Test void 취미별_목록은_그_취미의_팩만_준다()
@Test void 탈퇴한_회원의_팩은_작성자가_탈퇴한_회원이다()
@Test void 데모_계정은_운영_계정의_팩을_지울_수_없다_403()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다. 지워진 팩을 걸러 내는 조건은 저장소 메서드에만 둔다(엔티티 전체에 거는 `@SQLRestriction`은 쓰지 않는다. 후기가 지워진 팩의 취미를 읽어야 한다).
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 팩에 품목 가격과 작성 시각을 더하고 지우면 표시만 남김`

### Task 11: 댓글

**Files:**

- Modify: `pack/entity/PackComment.java`(`likeCount`), `V1__schema.sql`(`pack_comment.like_count`, 새 표 `pack_comment_like`)
- Create: `pack/entity/PackCommentLike.java`, `pack/repository/PackCommentLikeRepository.java`, `pack/dto/PackCommentLikeResponseDto.java`
- Modify: `pack/dto/PackCommentResponseDto.java`, `pack/repository/PackCommentRepository.java`, `pack/service/PackCommentService.java`, `pack/controller/PackController.java`
- Test: `src/test/java/com/starterpack/pack/PackCommentApiTest.java`

**Interfaces:**

- Produces:
  - `PackCommentService.getComments(Long packId, Member memberOrNull, Pageable pageable)`: 계약의 "댓글". 로그인 안 했으면 `isMine`·`isLiked`는 `false`.
  - `POST /api/starterPack/comments/{commentId}/like`(로그인 필요): `{ likeCount, isLiked }`. 없는 댓글, 지운 댓글, 지워진 팩의 댓글은 404.
  - 지워진 팩의 댓글 목록·쓰기는 404. 없는 댓글 지우기는 404(지금은 400).
  - `PackCommentService.clearLikes(Member member)`: 그 회원의 댓글 좋아요를 모두 지우고 세는 칸을 줄인다(작업 14가 쓴다).

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 목록_원소는_계약의_칸과_같다()               // hasExactKeys: $.content[0], $.content[0].author
@Test void 작성자_name은_닉네임이다()
@Test void 내_댓글은_isMine이_참이다()
@Test void 로그인_안_하면_isMine과_isLiked는_거짓이다()
@Test void 댓글_좋아요를_두_번_누르면_켜졌다_꺼진다()    // { likeCount:1, isLiked:true } → { 0, false }, pack_comment.like_count 도 같음
@Test void 지운_댓글에_좋아요는_404()
@Test void 지워진_팩의_댓글_목록은_404()
@Test void 댓글을_쓰면_팩의_commentCount가_늘고_지우면_준다()
@Test void 남의_댓글은_못_지운다_403()
@Test void 없는_댓글_지우기는_404()
@Test void 탈퇴한_회원의_댓글은_작성자가_탈퇴한_회원이다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 댓글 좋아요를 더하고 댓글 응답을 계약에 맞춤`

### Task 12: 후기

**Files:**

- Modify: `feed/entity/Feed.java`(더함 `pack` 필수. 지움 `category`, 해시태그, `bookmarkCount`, `commentCount`. 사진 선택, 글 필수 500자. 회원 칸 이름 `member_id`), `V1__schema.sql`(`feed` 변경. `feed_bookmark`·`feed_comment`·`feed_hashtag` 표 없음). Delete: `feed/entity/FeedHashtag.java`, `feed/dto/FeedStatsResponseDto.java`, `feed/dto/InteractionStatusResponseDto.java`
- Modify: `feed/dto/FeedCreateRequestDto.java`, `FeedUpdateRequestDto.java`, `FeedResponseDto.java`, `FeedLikeResponseDto.java`, `feed/repository/FeedRepository.java`, `feed/service/FeedService.java`, `feed/controller/FeedController.java`, `admin/feed/AdminFeedController.java`, `templates/admin/feed/list.html`, `hashtag/**`(후기에만 쓰이던 것 지움)
- Test: `src/test/java/com/starterpack/feed/FeedApiTest.java`

**Interfaces:**

- Consumes: `PackRepository.findActiveById`·`incrementReviewCount`·`decrementReviewCount`, `S3Service.isOwnFileUrl`·`deleteByFileUrl`.
- Produces:
  - `GET /api/feeds?page&size&packId&categoryId&memberId`: Spring `Page`, 언제나 최신순(`createdAt` 내림, 같으면 `id` 내림). 요청의 `sort`는 무시한다. `categoryId`는 팩의 취미로 거른다(지워진 팩의 후기도 그 취미에 나온다).
  - `POST /api/feeds` `{ packId, description, imageUrl? }`: 팩이 없거나 지워졌으면 404. 글은 앞뒤 공백을 빼고 1~500자(아니면 400). `imageUrl`은 없거나 `""`이거나 작성자의 `feed` 사진 주소. 본문의 취미·해시태그는 무시한다.
  - `PATCH /api/feeds/{feedId}` `{ description, imageUrl }`: 작성자만(403). `packId`는 바꾸지 않는다. 사진이 바뀌면 예전 파일을 지운다.
  - `DELETE /api/feeds/{feedId}`: 204, 사진 파일을 지우고 팩의 `review_count`를 줄인다.
  - 응답은 계약의 "후기". `packDeleted`는 팩의 `deletedAt`이 있으면 참.
  - `FeedService.clearLikes(Member member)`(작업 14가 쓴다).

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 목록_원소는_계약의_칸과_같고_납작하다()          // hasExactKeys: $.content[0], .author, .category. stats·interactionStatus 없음
@Test void packId로_거른다()
@Test void categoryId로_거른다()
@Test void memberId로_거른다()
@Test void 최신순이고_sort를_보내도_500이_아니다()          // ?sort=nope,asc → 200
@Test void 후기를_쓰면_팩의_reviewCount가_늘고_지우면_준다()
@Test void 없는_팩이나_지워진_팩에는_못_쓴다_404()
@Test void 글이_비었거나_501자면_400()
@Test void 사진_없이_쓸_수_있고_imageUrl은_빈_글자다()
@Test void 남의_사진_주소를_넣으면_400()                   // Review Focus 1
@Test void 팩을_지워도_후기는_남고_packDeleted가_참이다()   // category 는 지워진 팩의 취미
@Test void 남의_후기는_고치지도_지우지도_못한다_403()
@Test void 지우면_사진_파일도_지운다()
@Test void 좋아요를_두_번_누르면_켜졌다_꺼진다()            // { success:true, likeCount, isLiked }
@Test void 탈퇴한_회원의_후기는_작성자가_탈퇴한_회원이다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 후기가 팩을 가리키게 하고 응답을 계약에 맞춤`

### Task 13: 처음 데이터와 운영 계정

**Files:**

- Create: `scripts/seed-to-sql.mjs`(프론트엔드 `seed.json`을 읽어 SQL을 찍는다), `src/main/resources/db/migration/V2__seed.sql`(그 결과)
- Create: `src/main/java/com/starterpack/config/AdminAccountInitializer.java`
- Modify: `src/test/java/com/starterpack/support/Fixtures.java`(`admin()`·`demo()`가 시드의 회원을 찾아 준다)
- Test: `src/test/java/com/starterpack/SeedTest.java`

**Interfaces:**

- Produces:
  - `node scripts/seed-to-sql.mjs C:/TEAM17_FE/src/mocks/fixtures/seed.json > src/main/resources/db/migration/V2__seed.sql`.
  - `V2`의 내용: 취미 6개(번호와 이름은 시드 그대로: 1 베이킹, 2 캠핑, 3 러닝, 4 독서, 5 헬스, 6 요리). 회원 1번 닉네임 `장비빨`·`ADMIN`·`EMAIL`·이메일과 비밀번호 NULL, 회원 2번 닉네임 `데모 계정`·`USER`·`DEMO`. 팩 17개(번호·이름·설명·취미·작성 시각은 시드 그대로, 작성자는 회원 1번, 사진 없음, 세는 칸 0). 품목 83개(이름·링크·가격). 팩의 해시태그와 순서. 후기·댓글·좋아요·저장은 넣지 않는다.
  - `AdminAccountInitializer`(`ApplicationRunner`): `admin.email`과 `admin.password`가 둘 다 있으면 회원 1번의 이메일과 암호화한 비밀번호를 그 값으로 맞춘다. 하나라도 없으면 아무것도 하지 않는다(운영 계정으로 로그인할 수 없을 뿐 서버는 뜬다).

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 취미_6개가_프론트엔드와_같은_번호다()
@Test void 팩_17개와_품목_83개가_운영_계정의_글이다()   // 작성자 닉네임 "장비빨", 합계가 시드의 price 와 같음(1번 팩 228600)
@Test void 시드_팩의_작성_시각은_시드의_값이다()
@Test void 데모_계정이_있고_비밀번호가_없다()
@Test void 설정값이_있으면_운영_계정으로_로그인된다()   // admin.email/password 를 테스트 값으로 주고 POST /api/auth/login → 200
@Test void 설정값이_없으면_운영_계정의_이메일은_비어_있다()
@Test void 새로_만든_회원과_팩의_번호는_시드_뒤에_이어진다()
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 스크립트를 쓰고 `V2`를 만든다. 넣은 뒤 각 표의 `AUTO_INCREMENT`가 넣은 번호 다음부터 이어지는지 확인한다.
- [ ] **4단계:** `./gradlew test` → PASS(앞 작업의 목록 테스트가 시드와 함께 통과한다).
- [ ] **5단계: 커밋** `feat: 처음 데이터로 취미와 팩 17개, 운영·데모 계정을 넣음`

### Task 14: 데모 계정 매일 되돌리기

**Files:**

- Create: `src/main/java/com/starterpack/demo/DemoResetService.java`, `demo/DemoResetJob.java`
- Modify: `StarterPackApplication.java`(`@EnableScheduling`), `pack/service/PackService.java`(`clearInteractions(Member)`), 저장소들(회원으로 찾기)
- Test: `src/test/java/com/starterpack/demo/DemoResetTest.java`

**Interfaces:**

- Consumes: `PackService.delete`, `FeedService.deleteFeed`·`clearLikes`, `PackCommentService.deleteComment`·`clearLikes`, `MemberRepository.findFirstByProvider(DEMO)`.
- Produces:
  - `DemoResetService.reset()`(트랜잭션 하나): 데모 계정의 팩 지우기 → 후기 지우기 → 댓글 지우기 → 좋아요·저장 취소. 팩·후기·댓글은 사용자가 직접 지울 때와 같은 서비스 메서드를 쓴다.
  - `PackService.clearInteractions(Member member)`: 그 회원의 팩 좋아요·저장을 모두 지우고 세는 칸을 줄인다(지워진 팩의 것도 지운다).
  - `DemoResetJob`: `@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")`에서 `reset()`을 부른다. 예외는 로그로 남긴다.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 데모가_올린_팩은_지워지고_사진_파일도_지운다()
@Test void 데모가_쓴_후기는_지워지고_그_팩의_reviewCount가_준다()
@Test void 데모가_쓴_댓글은_지워지고_commentCount가_준다()
@Test void 데모의_좋아요와_저장은_취소되고_세는_칸이_준다()   // 팩 좋아요·저장, 댓글 좋아요, 후기 좋아요
@Test void 다른_회원이_데모의_팩에_쓴_후기는_남고_packDeleted가_참이다()
@Test void 운영_계정과_다른_회원의_글은_그대로다()            // 시드 팩 17개와 다른 회원의 팩·후기·댓글·좋아요
@Test void 두_번_돌려도_결과가_같다()
@Test void 예약은_매일_04시_한국_시간이다()                  // @Scheduled 의 cron 과 zone 값
```

- [ ] **2단계:** → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 데모 계정이 만든 것을 매일 04시에 지움`

### Task 15: 배포 설정과 계약 마무리

**Files:**

- Modify: `Dockerfile`(`-Dspring.profiles.active=prod` 줄 지움. 프로필은 `SPRING_PROFILES_ACTIVE`로 받는다), `railway.json`(그대로인지 확인)
- Create: `.env.example`(설정값의 이름만, 값 없음)
- Modify: `README.md`(로컬 실행 `./gradlew bootTestRun`, 테스트, 설정값 이름 표, 설계·계획 문서 링크)
- Modify: `src/test/java/com/starterpack/RemovedApiTest.java` → `ApiSurfaceTest.java`로 이름을 바꾸고 단언을 바꾼다
- Modify: `docs/renewal-design-backend.md`(그림을 최종 코드에 맞춤)

**Interfaces:**

- Produces: `/api/**`에 등록된 (메서드, 주소)의 집합이 설계 8.1의 표와 정확히 같다.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void API는_설계_8_1의_표와_정확히_같다() {
    assertThat(apiMappings()).containsExactlyInAnyOrder(
        "GET /api/auth/csrf-token", "POST /api/auth/signup", "POST /api/auth/login", "POST /api/auth/demo",
        "POST /api/auth/logout", "POST /api/auth/refresh", "GET /api/auth/me", "DELETE /api/auth/me",
        "GET /api/auth/kakao/callback",
        "GET /api/starterPack/packs", "GET /api/starterPack/categories/{categoryId}/packs",
        "GET /api/starterPack/packs/{id}", "POST /api/starterPack/packs", "PATCH /api/starterPack/packs/{id}",
        "DELETE /api/starterPack/packs/{id}", "POST /api/starterPack/packs/{id}/like",
        "POST /api/starterPack/packs/{id}/bookmark",
        "GET /api/starterPack/{packId}/comments", "POST /api/starterPack/{packId}/comments",
        "PUT /api/starterPack/comments/{commentId}", "DELETE /api/starterPack/comments/{commentId}",
        "POST /api/starterPack/comments/{commentId}/like",
        "GET /api/feeds", "POST /api/feeds", "PATCH /api/feeds/{feedId}", "DELETE /api/feeds/{feedId}",
        "POST /api/feeds/{feedId}/like",
        "POST /api/s3/presigned-urls", "GET /api/files/{dir}/{name}");
}
@Test void prod_프로필에서_Swagger_주소가_닫혀_있다()
```

- [ ] **2단계:** → FAIL이면 남은 주소를 지우거나 빠진 주소를 찾는다. 처음부터 PASS면 그대로 둔다(앞 작업이 이미 맞춘 것이다).
- [ ] **3단계:** `docker build -t jangbibbal-api .`가 끝까지 되는지 본다(Docker Desktop 필요).
- [ ] **4단계:** 설계 문서의 구성도·ERD·흐름 그림을 최종 코드와 한 줄씩 맞춰 본다. 다른 곳을 고친다.
- [ ] **5단계:** `./gradlew test` → PASS.
- [ ] **6단계: 커밋** `chore: 배포 설정을 환경 변수로 받고 문서를 최종 코드에 맞춤`
