# 프로필 구현 계획 (백엔드)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 회원에 한 줄 소개를 더하고, 회원 한 명의 공개 정보를 주는 API와 내 닉네임·소개·프로필 사진을 고치는 API를 연다.

**Architecture:** 회원 표에 `bio` 칸 하나를 더한다(Flyway `V3`). 읽기는 새 `MemberController`의 `GET /api/members/{userId}`, 쓰기는 `AuthController`의 `PATCH /api/auth/me`다. 프로필 사진은 팩·후기 사진과 같은 저장소를 쓰고 폴더 `profile`만 더한다. 데모 되돌리기와 탈퇴가 프로필 사진 파일과 소개도 정리한다.

**Tech Stack:** Spring Boot 3.5.4, Java 21, Spring Security, JPA(Hibernate), MySQL, Flyway, AWS SDK v2 S3, JUnit 5 + MockMvc + Testcontainers.

**Spec:** 프론트엔드 저장소의 `docs/renewal-design-9-profile.md` 5.1(`C:/TEAM17_FE/docs/renewal-design-9-profile.md`). 서버의 나머지 규칙은 이 저장소의 `docs/renewal-design-backend.md`. 화면 쪽 일은 프론트엔드 저장소의 `docs/renewal-plan-9-profile.md`.

## Global Constraints

- 저장소는 포크 `ppre1ude/TEAM17_BE`(`C:/TEAM17_BE`)다. 원래 저장소(`upstream`)에는 올리지 않는다.
- 브랜치 `feat/profile`(포크의 `develop`에서). PR 하나로 포크의 `develop`에 보낸다. 올리기(push)와 PR 만들기는 사용자 확인을 받는다.
- 커밋은 `타입: 한국어 설명`. 꼬리말(Co-Authored-By 등) 없음.
- 공개 저장소다. 비밀 값을 코드·설정 파일·테스트에 적지 않는다.
- 바뀌는 동작마다 실패하는 테스트를 먼저 쓴다. 테스트는 `IntegrationTest`를 잇고 `Fixtures`로 회원을 만든다. **로컬에서 테스트를 돌리려면 Docker Desktop이 켜져 있어야 한다.**
- `/api` 쓰기 요청의 테스트는 `XSRF-TOKEN` 쿠키와 `X-XSRF-TOKEN` 헤더에 같은 값을 싣는다(`.with(csrf())`를 쓰지 않는다, `IntegrationTest`의 주석).
- 쓰기 요청의 오류 순서는 지금과 같다: CSRF 토큰 없음 403 → 로그인 안 함 401 → 입력 규칙 위반 400 → 닉네임 겹침 409.
- `V1__schema.sql`, `V2__seed.sql`은 고치지 않는다. 표가 바뀌는 것은 `V3`에 둔다.
- 오류 문구는 있는 것을 쓴다: 닉네임 규칙 "닉네임은 한글, 영문, 숫자 2~20자여야 합니다", 닉네임 겹침 "이미 사용 중인 닉네임입니다."(`MEMBER_NICKNAME_DUPLICATED`), 사진 주소 "사진 주소가 올바르지 않습니다.". 소개 규칙 위반만 새 문구 "소개는 한 줄로 50자까지 쓸 수 있습니다."를 쓴다.
- 각 작업 끝에 `./gradlew test`가 통과한다.

## 계약

**내 정보**(`GET /api/auth/me`, 가입 응답, `PATCH /api/auth/me` 응답): `userId:number, email:string|null, nickname:string, profileImageUrl:string(없으면 ""), provider:"EMAIL"|"KAKAO"|"DEMO", bio:string(없으면 "")`

**회원 한 명**(`GET /api/members/{userId}`, 로그인 없이): `userId:number, nickname:string, profileImageUrl:string(없으면 ""), bio:string(없으면 "")`. 이메일과 가입 방법은 주지 않는다. 없는 번호와 탈퇴한 회원은 404. 관리자가 비활성화한 회원은 200.

**내 정보 고치기**(`PATCH /api/auth/me`, 로그인 필요). 요청 `{ nickname:string, bio:string, profileImageUrl:string }`, 셋 다 있어야 한다(없으면 400).

| 칸                | 규칙                                                                                                                                                 |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------- |
| `nickname`        | 지금 닉네임과 글자가 똑같으면 검사하지 않는다. 다르면 `^[가-힣a-zA-Z0-9]{2,20}$`(아니면 400), **나를 뺀** 다른 회원이 쓰고 있으면 409                |
| `bio`             | 앞뒤 빈칸을 뗀다. 줄바꿈(`\n`, `\r`)이 있거나 50자(코드 포인트)를 넘으면 400. 빈 글자면 NULL로 저장한다                                              |
| `profileImageUrl` | `""`면 NULL로 저장한다. 지금 값과 같으면 그대로 둔다. 그 밖에는 `S3Service.isOwnFileUrl(값, "profile", 내 번호)`가 참이어야 한다(아니면 400)         |
| 전 사진           | 사진 값이 바뀌었고 전 값이 있으면 `S3Service.deleteByFileUrl(전 값)`을 부른다. 우리 주소가 아니면(카카오가 준 주소) 그 메서드가 아무것도 하지 않는다 |

**사진 올릴 주소**: `POST /api/s3/presigned-urls?dirName=profile`을 받는다. 키와 보기 주소(`/api/files/profile/{회원 번호}-{UUID}.{확장자}`)의 모양은 `packs`, `feed`와 같다.

## Review Focus

1. 남이 올린 `profile` 사진 주소나, 내가 `packs`에 올린 사진 주소를 프로필 사진으로 넣는 것 → 400이고 어떤 파일도 지우지 않는다(작업 3).
2. 닉네임에 빈칸이 있는 데모 계정("데모 계정")이나 카카오 회원이 닉네임을 그대로 두고 소개만 고치는 것 → 200(작업 3).
3. 닉네임의 대소문자만 바꾸는 것(`abc` → `ABC`). MySQL은 대소문자를 가리지 않고 비교해서, 나를 빼지 않으면 내 행과 겹친다고 나온다 → 200(작업 3).
4. 데모 계정이 닉네임을 바꿔 둔 사이에 카카오 회원이 닉네임 "데모 계정"으로 가입하는 것 → 숫자가 붙고, 그날 밤 데모 되돌리기가 유일 제약에 걸리지 않는다(작업 4, 5).
5. 탈퇴한 회원의 번호로 `GET /api/members/{userId}`를 부르는 것, 그리고 공개 응답에 이메일이 실리는 것 → 404, 응답에 `email`·`provider` 칸이 없다(작업 2).

---

### Task 1: 소개 칸과 내 정보 응답

**Files:**

- Create: `src/main/resources/db/migration/V3__member_bio.sql`
- Modify: `member/entity/Member.java`(`bio`, `withdraw()`), `auth/dto/MeResponseDto.java`
- Modify: `docs/renewal-design-backend.md`(7장 ERD의 `member`에 `bio`, 계약의 회원에 `bio`)
- Test: `src/test/java/com/starterpack/auth/AuthApiTest.java`, `auth/WithdrawTest.java`

**Interfaces:**

- Produces:
  - `member.bio varchar(50) null`. `Member.getBio()`/`setBio(String)`.
  - `MeResponseDto(userId, email, nickname, profileImageUrl, provider, bio)`. `bio`는 NULL이면 `""`.
  - `Member.withdraw()`가 `bio`도 NULL로 둔다.

- [ ] **1단계: 실패하는 테스트**

```java
// AuthApiTest
@Test void me는_bio를_준다()                 // bio 없는 회원 → jsonPath("$.bio").value("")
@Test void 가입_응답에_bio가_빈_글자로_있다()
// WithdrawTest
@Test void 탈퇴하면_소개도_지워진다()          // member.setBio("소개") 뒤 탈퇴 → reloaded(member).getBio() null
```

- [ ] **2단계:** `./gradlew test --tests '*AuthApiTest' --tests '*WithdrawTest'` → 새 테스트 FAIL.
- [ ] **3단계:** `V3__member_bio.sql`은 `alter table member add column bio varchar(50);` 한 줄. 엔티티의 칸은 `@Column(length = 50)`.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 회원에 한 줄 소개 칸을 더함`

### Task 2: 회원 한 명 받기

**Files:**

- Create: `member/controller/MemberController.java`, `member/dto/MemberProfileResponseDto.java`
- Modify: `member/service/MemberService.java`(`getProfile`), `config/SecurityConfig.java`(`PUBLIC_GET_URLS`에 `"/api/members/*"`)
- Modify: `src/test/java/com/starterpack/ApiSurfaceTest.java`(`"GET /api/members/{userId}"`), `docs/renewal-design-backend.md`(8.1 표에 한 줄)
- Test: `src/test/java/com/starterpack/member/MemberProfileApiTest.java`

**Interfaces:**

- Consumes: 작업 1의 `Member.getBio()`.
- Produces:
  - `MemberService.getProfile(Long userId): Member`. 없거나 `isWithdrawn()`이면 `BusinessException(ErrorCode.MEMBER_NOT_FOUND)`(404).
  - `MemberProfileResponseDto(Long userId, String nickname, String profileImageUrl, String bio)`와 `from(Member)`. 사진과 소개는 NULL이면 `""`.
  - `GET /api/members/{userId}` → 200 + 위 응답.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 로그인_없이_회원_한_명을_받는다()        // userId, nickname, profileImageUrl, bio 네 칸의 값
@Test void 사진과_소개가_없으면_빈_글자다()
@Test void 응답에_이메일과_가입_방법이_없다()       // jsonPath("$.email").doesNotExist(), "$.provider" 도  (Review Focus 5)
@Test void 없는_번호는_404()
@Test void 탈퇴한_회원은_404()                    // member.withdraw() 뒤  (Review Focus 5)
@Test void 관리자가_비활성화한_회원은_200()         // setIsActive(false), withdrawnAt 없음
```

- [ ] **2단계:** `./gradlew test --tests '*MemberProfileApiTest' --tests '*ApiSurfaceTest'` → FAIL.
- [ ] **3단계:** 구현한다. 컨트롤러는 `@RequestMapping("/api/members")`, 메서드 하나.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 회원 한 명의 공개 정보를 주는 API를 더함`

### Task 3: 내 정보 고치기와 프로필 사진 폴더

**Files:**

- Create: `auth/dto/ProfileUpdateRequestDto.java`
- Modify: `auth/controller/AuthController.java`(`PATCH /me`), `member/service/MemberService.java`(`updateProfile`), `member/repository/MemberRepository.java`(`existsByNicknameAndUserIdNot`), `s3/service/S3Service.java`(`KEY`, `DIR`에 `profile`)
- Modify: `src/test/java/com/starterpack/ApiSurfaceTest.java`(`"PATCH /api/auth/me"`)
- Modify: `docs/renewal-design-backend.md`(4장 비목표에서 "프로필 수정"을 뺌, 8.1 표에 한 줄, 9.4의 `dirName` 설명에 `profile`, 11.1 "받는 항목"의 공통에 "소개")
- Test: `src/test/java/com/starterpack/auth/ProfileUpdateTest.java`, `s3/StorageTest.java`

**Interfaces:**

- Consumes: 작업 1의 `MeResponseDto`(`bio` 포함), `S3Service.isOwnFileUrl`, `S3Service.deleteByFileUrl`.
- Produces:
  - `ProfileUpdateRequestDto(@NotNull String nickname, @NotNull String bio, @NotNull String profileImageUrl)`.
  - `MemberService.updateProfile(Long userId, String nickname, String bio, String profileImageUrl): Member`. 규칙은 위 "계약"의 표 그대로다. 규칙 위반은 `BusinessException(ErrorCode.INVALID_INPUT_VALUE, 문구)`.
  - `MemberRepository.existsByNicknameAndUserIdNot(String nickname, Long userId)`.
  - `PATCH /api/auth/me` → 200 + `MeResponseDto`. 데모 계정과 운영 계정도 고칠 수 있다.
  - `S3Service`가 `dirName=profile`을 받고 `/api/files/profile/...`을 보여 준다.

- [ ] **1단계: 실패하는 테스트.** `ProfileUpdateTest`의 도우미 `update(Member, nickname, bio, profileImageUrl)`는 `WithdrawTest.withdraw`와 같은 방식으로 쿠키를 싣는다. 내 사진 주소는 `"/api/files/profile/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg"`.

```java
// ProfileUpdateTest
@Test void 닉네임_소개_사진을_고치고_내_정보를_돌려준다()     // 응답과 DB 둘 다
@Test void 닉네임을_그대로_두면_규칙을_검사하지_않는다()      // fx.demo() 가 소개만 고침 → 200  (Review Focus 2)
@Test void 닉네임_규칙에_맞지_않으면_400()                  // "a", "빈 칸", 21자
@Test void 남이_쓰는_닉네임이면_409()                       // message "이미 사용 중인 닉네임입니다."
@Test void 대소문자만_바꿔도_저장된다()                     // "abc" → "ABC"  (Review Focus 3)
@Test void 소개는_앞뒤_빈칸을_떼고_빈_글자면_비운다()         // "  " → DB null, 응답 ""
@Test void 소개가_50자를_넘거나_줄바꿈이_있으면_400()        // 51자, "a\nb". 50자는 200
@Test void 사진을_비우면_전_파일을_지운다()                  // verify(s3).deleteObject(...)
@Test void 사진을_바꾸면_전_파일을_지운다()
@Test void 사진이_그대로면_파일을_지우지_않는다()             // 카카오가 준 바깥 주소를 그대로 보내도 200, deleteObject 호출 없음
@Test void 남의_사진_주소나_다른_폴더의_주소는_400()         // 남의 번호의 profile 주소, 내 번호의 packs 주소, 바깥 주소. deleteObject 호출 없음  (Review Focus 1)
@Test void 칸이_빠지면_400()                               // bio 없는 본문
@Test void CSRF_토큰이_없으면_403_로그인하지_않으면_401()
// StorageTest
@Test void profile_폴더의_올릴_주소와_보기_주소를_준다()      // fileUrl 이 ^/api/files/profile/{내 번호}-[0-9a-f-]{36}\.jpg$, 보기 주소 302
```

- [ ] **2단계:** `./gradlew test --tests '*ProfileUpdateTest' --tests '*StorageTest' --tests '*ApiSurfaceTest'` → FAIL.
- [ ] **3단계:** 구현한다. `updateProfile`은 회원을 번호로 다시 읽어 고친다(`@Login`으로 받은 객체를 고치지 않는다). 파일 지우기는 팩·후기와 같이 트랜잭션 안에서 부른다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 내 닉네임·소개·프로필 사진을 고치는 API를 더함`

### Task 4: 카카오 가입에서 막는 닉네임

**Files:**

- Modify: `member/service/NicknameService.java`(`uniqueFrom`), `member/entity/Member.java`(상수)
- Test: `src/test/java/com/starterpack/auth/KakaoLoginTest.java`

**Interfaces:**

- Produces:
  - `Member.WITHDRAWN_NAME = "탈퇴한 회원"`(`displayName()`이 이 상수를 쓴다), `Member.DEMO_NICKNAME = "데모 계정"`.
  - `NicknameService.uniqueFrom(base)`: 바라는 닉네임이 위 둘 중 하나면 이미 쓰이는 이름으로 다뤄서 뒤에 2부터 숫자를 붙인다("탈퇴한 회원2").

"탈퇴한 회원"은 화면이 이 이름으로 탈퇴한 회원을 가려서 막는다(설계 5.1의 8). "데모 계정"은 설계에 없고 이 계획에서 더했다: 데모 계정이 닉네임을 바꿔 둔 사이에 이 이름을 빼앗기면 작업 5의 되돌리기가 유일 제약에 걸려 통째로 실패한다. 가입과 고치기의 닉네임 규칙은 빈칸을 받지 않으므로 이 두 이름은 카카오 가입으로만 들어올 수 있다.

- [ ] **1단계: 실패하는 테스트**

```java
@Test void 카카오_닉네임이_탈퇴한_회원이면_숫자를_붙인다()    // 가입한 회원의 nickname "탈퇴한 회원2"
@Test void 카카오_닉네임이_데모_계정이면_숫자를_붙인다()      // 데모 계정의 닉네임을 "다른이름"으로 바꾼 뒤 가입 → "데모 계정2"  (Review Focus 4)
```

- [ ] **2단계:** `./gradlew test --tests '*KakaoLoginTest'` → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `fix: 카카오 가입에서 "탈퇴한 회원"과 "데모 계정" 닉네임을 막음`

### Task 5: 데모 되돌리기와 탈퇴가 프로필을 정리함

**Files:**

- Modify: `demo/DemoResetService.java`, `member/service/MemberService.java`(`withdraw`)
- Test: `src/test/java/com/starterpack/demo/DemoResetTest.java`, `auth/WithdrawTest.java`

**Interfaces:**

- Consumes: 작업 4의 `Member.DEMO_NICKNAME`, `S3Service.deleteByFileUrl`.
- Produces:
  - `DemoResetService.reset()`: 지금 하는 일 뒤에 데모 계정의 닉네임을 `Member.DEMO_NICKNAME`으로, 소개와 프로필 사진을 NULL로 두고, 전 사진 파일을 지운다. 지우는 메서드들이 영속성 컨텍스트를 비우므로 회원을 다시 읽어 고친다.
  - `MemberService.withdraw(Long userId)`: `Member.withdraw()`를 부르기 전에 프로필 사진 파일을 지운다.

- [ ] **1단계: 실패하는 테스트**

```java
// DemoResetTest
@Test void 데모의_닉네임_소개_사진이_처음_값으로_돌아간다()   // "바꾼이름", "소개", profile 주소 → "데모 계정", null, null
@Test void 데모가_올린_프로필_사진_파일을_지운다()            // verify(s3).deleteObject(...)
// WithdrawTest
@Test void 탈퇴하면_올린_프로필_사진_파일을_지운다()
@Test void 카카오가_준_사진_주소는_지우려_하지_않는다()        // deleteObject 호출 없음
```

- [ ] **2단계:** `./gradlew test --tests '*DemoResetTest' --tests '*WithdrawTest'` → FAIL.
- [ ] **3단계:** 구현한다.
- [ ] **4단계:** `./gradlew test` → PASS.
- [ ] **5단계: 커밋** `feat: 데모 되돌리기와 탈퇴가 프로필 사진과 소개를 정리함`
