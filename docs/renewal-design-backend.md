# 장비빨 리뉴얼 백엔드 단계 설계

작성일 2026-12-03 · 프론트엔드 저장소 `docs/renewal-design-3-domain.md`(도메인 정의)를 따른다. 이 문서와 다르면 이 문서의 "도메인 문서와 달라지는 것"(3장)이 우선한다.

## 1. 의도

화면 구현(프론트엔드 #110~#118)은 목 서버를 상대로 끝났다. 지금 배포된 화면은 목 모드라서, 올린 팩과 후기가 그 브라우저에만 남는다.

이 단계는 기존 백엔드(Spring Boot)를 리팩토링해서 실제로 배포하고, 프론트엔드를 목 모드에서 실제 서버로 옮긴다. 도메인 정의가 정한 데이터 구조와, 목 서버가 흉내 내 온 API를 백엔드가 그대로 따르게 하는 것이 핵심이다.

## 2. 사용자와 정한 것 (2026-12-03)

1. **새로 만들지 않고 기존 백엔드를 리팩토링한다.** 프론트엔드가 쓰는 API 22개 중 21개가 이미 같은 주소로 있다.
2. **원래 저장소를 포크해서 작업한다.** 포크는 `ppre1ude/TEAM17_BE`이고, 원래 저장소에는 올리지 않는다.
3. **실제로 배포한다.** 서버와 DB와 사진 저장소는 Railway(Hobby 요금제)에 둔다.
4. **예전 운영 DB는 없다.** 데이터도 접근 방법도 남아 있지 않다. 그래서 새 DB로 시작한다.
5. **로그인은 이메일 가입, 데모 계정, 카카오 세 가지다.** 동작하지 않던 Google·네이버 버튼은 지운다.
6. **처음 데이터로 목 데이터의 팩 17개를 운영 계정(닉네임 "장비빨") 이름으로 넣는다.** 데모 계정은 누구나 쓰므로, 데모 계정이 만든 것은 매일 지운다.
7. **ERD, 시퀀스, 흐름도, 구성도 등 그림으로 정리할 수 있는 것은 모두 그림으로 남긴다.** 이 문서의 그림은 GitHub에서 바로 보이는 Mermaid로 그린다.
8. **회원 탈퇴와 개인정보 처리방침 화면을 더한다.** 실제 배포로 이메일과 카카오 회원 정보를 받게 되기 때문이다(9.7, 11장).

## 3. 도메인 문서와 달라지는 것

도메인 문서는 예전 운영 DB가 남아 있다고 보고 "칸과 표를 지우지 않는다"(7.4)를 정했다. 예전 DB가 없으므로(2장 4) 이 전제가 사라진다.

| 도메인 문서                                         | 이 문서                                                                               |
| --------------------------------------------------- | ------------------------------------------------------------------------------------- |
| 예전 피드는 팩 없이 남는다. 후기의 팩 칸은 비어도 된다 | 후기는 모두 팩을 가리킨다. 팩 칸은 필수다                                               |
| 예전 팩의 품목은 가격 없이 남는다                    | 품목 가격은 필수다                                                                    |
| 팩의 `price` 칸을 남기고 서버가 품목 합으로 채운다    | (어시스턴트 판단) 팩 표에 합계 칸을 두지 않고, 응답의 `price`를 품목 합으로 계산한다. 같은 사실을 두 곳에 저장하지 않는다(도메인 반목표) |
| 후기 저장·댓글, 상품 표는 예전 데이터를 위해 남긴다   | 표를 지운다                                                                           |
| 후기의 취미 칸과 해시태그는 예전 피드를 위해 남긴다    | 칸과 표를 지운다. 후기의 취미는 언제나 팩에서 읽는다                                     |

## 4. 목표, 비목표, 반목표

**목표**

- 배포된 화면에서 가입·로그인하고, 팩과 후기를 올리고, 다른 기기에서도 그대로 보인다.
- 백엔드의 응답이 목 서버의 응답과 같은 모양이다. 프론트엔드는 목 모드를 끄는 것 말고는 화면 코드를 고치지 않는다.
- 사파리에서도 로그인이 유지된다.
- 구조와 흐름을 그림으로 남긴다.

**비목표**

- 검색, 추천, 알림, 팔로우.
- 많은 사용자를 위한 확장(목록 나눠 받기, 캐시, 여러 서버). 지금 규모에서는 한 서버로 충분하다.
- 관리자 화면의 새 기능. 남기는 화면을 새 구조에 맞추기만 한다.

**반목표** (동작하더라도 이러면 실패다)

- 목 모드와 실제 모드의 응답 모양이 달라서, 한쪽에서만 화면이 깨진다.
- 로그인 쿠키가 제3자 쿠키가 되어 사파리에서 로그인이 풀린다.
- 데모 계정 사용자가 운영 계정의 팩이나 다른 회원의 글을 지울 수 있다.

## 5. 검토한 방법

**5.1 새로 만들기와 리팩토링**

| 방법             | 얻는 것                                             | 잃는 것                                       |
| ---------------- | --------------------------------------------------- | --------------------------------------------- |
| **리팩토링**     | API가 이미 거의 맞다. 보안·쿠키·카카오 로그인이 있다 | 지울 기능이 많고, 예전 코드의 결함을 함께 고쳐야 한다 |
| 새로 만들기      | 구조를 처음부터 고를 수 있다                          | 이미 있는 것을 다시 만든다                       |

**사용자 선택: 리팩토링.**

**5.2 배포처** (2026-12-03 공식 요금표 기준, 월 비용은 추정)

| 후보               | 월 비용             | 서버 상태                    | MySQL   |
| ------------------ | ------------------- | ---------------------------- | ------- |
| **Railway Hobby**  | 약 $10~17           | 항상 켜짐                    | 그대로  |
| AWS Lightsail      | $12~22              | 항상 켜짐                    | 그대로  |
| Oracle 상시 무료    | $0                  | 항상 켜짐, 사용률이 낮으면 회수될 수 있음 | 그대로  |

Render·Fly.io는 관리형 MySQL이 없고, Vercel에 서버를 함께 올리면 5분 동안 요청이 없을 때 꺼졌다가 다시 켜진다. **사용자 선택: Railway Hobby.** 기본료 월 $5에 $5어치 사용량이 포함되고, 넘는 만큼 더 낸다.

**5.3 사파리 쿠키 문제**

화면(Vercel)과 서버(Railway)의 도메인이 다르면 로그인 쿠키가 제3자 쿠키가 되고, 사파리는 이를 막는다.

| 방법                                | 내용                                                   | 잃는 것                                                             |
| ----------------------------------- | ------------------------------------------------------ | ------------------------------------------------------------------- |
| **Vercel rewrite**                  | 화면 주소의 `/api/*`를 Vercel이 서버로 넘긴다          | 프록시 요청은 120초 제한이 있다. 이 서비스의 요청은 모두 짧다          |
| 공용 도메인의 하위 도메인            | `app.` 과 `api.` 를 같은 도메인 아래에 둔다             | 도메인을 사야 한다. 사파리가 다른 호스팅의 하위 도메인 쿠키를 7일로 줄인다 |

(어시스턴트 판단) **Vercel rewrite.** 브라우저에는 주소가 하나만 보이므로 쿠키가 퍼스트파티가 되고, CORS도 필요 없어진다.

## 6. 구성

```mermaid
flowchart LR
  B[브라우저]
  subgraph Vercel
    FE[React 화면<br/>정적 파일]
    RW[rewrite<br/>/api/* 넘기기]
  end
  subgraph Railway
    API[Spring Boot<br/>api 서비스]
    DB[(MySQL)]
    BK[(Storage Bucket<br/>사진)]
  end
  K[카카오 로그인]

  B -->|화면| FE
  B -->|/api/*| RW --> API
  API --> DB
  API -->|올릴·볼 주소 발급| BK
  B -->|사진 올리기 PUT<br/>사진 보기 GET| BK
  B -->|로그인 동의| K -->|/api/auth/kakao/callback| RW
  API -->|토큰·회원 정보| K
```

- 브라우저가 서버를 부르는 주소는 언제나 화면과 같은 도메인의 `/api/...`다.
- 사진 파일만 브라우저가 저장소와 직접 주고받는다. 서버는 그 순간에만 쓸 수 있는 주소(presigned URL)를 만들어 준다.
- 관리자 화면(`/admin`)은 넘기지 않고 Railway 주소로 직접 연다.

## 7. 데이터

### 7.1 ERD

```mermaid
erDiagram
  member ||--o{ pack : "올린다"
  member ||--o{ feed : "후기를 쓴다"
  member ||--o{ pack_comment : "댓글을 쓴다"
  category ||--o{ pack : "취미"
  pack ||--|{ pack_item : "품목"
  pack ||--o{ feed : "후기"
  pack ||--o{ pack_comment : "댓글"
  pack ||--o{ pack_like : ""
  pack ||--o{ pack_bookmark : ""
  pack ||--o{ pack_hashtag : ""
  hashtag ||--o{ pack_hashtag : ""
  pack_comment ||--o{ pack_comment : "답글"
  pack_comment ||--o{ pack_comment_like : ""
  feed ||--o{ feed_like : ""
  member ||--o{ pack_like : ""
  member ||--o{ pack_bookmark : ""
  member ||--o{ pack_comment_like : ""
  member ||--o{ feed_like : ""

  member {
    bigint user_id PK
    varchar email UK "카카오 회원은 비어 있을 수 있음"
    varchar password "이메일 회원만"
    varchar nickname UK
    varchar provider "EMAIL, KAKAO, DEMO"
    varchar provider_id "카카오 회원 번호"
    varchar profile_image_url
    varchar bio "한 줄 소개, 50자"
    varchar role "USER, ADMIN"
    boolean is_active
    datetime withdrawn_at "탈퇴한 때"
    datetime created_at
    datetime updated_at
  }
  category {
    bigint id PK
    varchar name
  }
  pack {
    bigint id PK
    bigint member_id FK
    bigint category_id FK
    varchar name
    varchar description
    varchar main_image_url
    int like_count
    int bookmark_count
    int comment_count
    int review_count
    datetime created_at
    datetime updated_at
    datetime deleted_at "지워짐 표시"
  }
  pack_item {
    bigint id PK
    bigint pack_id FK
    varchar name
    varchar link_url
    int price "0 이상"
  }
  pack_comment {
    bigint id PK
    bigint pack_id FK
    bigint author_id FK
    bigint parent_id FK "답글이면 부모 댓글"
    varchar content
    int depth
    int like_count
    boolean is_deleted
    datetime deleted_at
    datetime created_at
    datetime updated_at
  }
  feed {
    bigint id PK
    bigint pack_id FK "필수"
    bigint member_id FK
    varchar description "필수"
    varchar image_url "선택"
    int like_count
    datetime created_at
    datetime updated_at
  }
  hashtag {
    bigint id PK
    varchar name UK
    bigint usage_count
    datetime created_at
    datetime updated_at
  }
```

좋아요·저장 표(`pack_like`, `pack_bookmark`, `pack_comment_like`, `feed_like`)는 모두 `(대상 id, member_id)`에 유일 제약과 `created_at`을 가진다. `pack_hashtag`는 `(pack_id, hashtag_id)` 유일 제약과 `tag_order`를 가진다.

### 7.2 지금 표에서 바뀌는 것

| 표                    | 변경                                                                                                               |
| --------------------- | ------------------------------------------------------------------------------------------------------------------ |
| `member`              | `name`, `birth_date`, `gender`, `phone_number`, `hobby`, `bio`, `refresh_token`을 지운다. `email`은 비어 있을 수 있다 |
| `category`            | 쓰지 않는 `src`를 지운다                                                                                            |
| `pack`                | `price`를 지우고 `review_count`, `created_at`, `updated_at`, `deleted_at`을 더한다. 취미는 필수다                    |
| `pack_item`           | `price`(필수)를 더하고 쓰지 않는 `description`, `image_url`을 지운다. 링크는 선택이다(없으면 빈 글자로 저장한다)                                   |
| `pack_comment`        | `like_count`를 더한다                                                                                              |
| `pack_comment_like`   | 새 표. 댓글 좋아요                                                                                                  |
| `feed`                | `pack_id`(필수)를 더하고 `category_id`, `bookmark_count`, `comment_count`를 지운다. 사진은 선택, 글은 필수다           |
| `feed_bookmark`, `feed_comment`, `feed_hashtag`, `product`, `link_policy` | 표를 지운다                                                                                    |

### 7.3 규칙

- **팩 합계는 품목 가격의 합이다.** 응답의 `price`는 서버가 계산한다. 요청에 `price`가 와도 받지 않는다.
- **팩은 지워도 행이 남는다.** 지우면 `deleted_at`을 채운다. 지워진 팩은 목록과 상세(404)에서 빠지고, 그 팩의 후기는 남아서 `packDeleted: true`로 보인다(그림 9.5). 지워진 팩의 댓글·좋아요·저장은 어디에도 나오지 않는다.
- **세는 칸(`*_count`)은 표의 실제 행 수와 같아야 한다.** 행을 더하고 지우는 같은 트랜잭션에서 고친다. 후기 수(`review_count`)도 같다. 팩·후기·댓글의 내용을 고칠 때는 바뀐 칸만 쓴다. 모든 칸을 쓰면 고치는 사이 다른 요청이 올린 세는 칸을 옛 값으로 덮는다.
- **(어시스턴트 판단) 회원 정보는 서비스가 쓰는 것만 받는다.** 생년월일·성별·전화번호는 화면 어디에서도 쓰지 않는데, 받아 두면 보관 책임과 개인정보 처리방침이 따라온다. 응답의 작성자 `name`에는 닉네임을 넣는다.
- **(어시스턴트 판단) 리프레시 토큰은 DB에 저장하지 않는다.** 지금은 회원 행에 하나만 저장해서, 다른 기기나 다른 사람이 같은 계정으로 로그인하면 앞 사람의 로그인이 30분 뒤 풀린다. 데모 계정은 여러 사람이 동시에 쓰므로 이 방식이 맞지 않는다. 서명과 만료, 회원 활성 여부로만 확인한다. 잃는 것: 훔친 리프레시 토큰을 만료(14일) 전에 무효로 만들 수 없다.
- **(어시스턴트 판단) 토큰에는 이메일 대신 회원 번호를 담는다.** 카카오 회원은 이메일이 없을 수 있다.
- **(어시스턴트 판단) 서버와 DB의 시간대는 한국 시간(Asia/Seoul)이다.** 응답 시각은 지금처럼 시간대 없는 `2026-11-30T09:00:00` 모양이고, 브라우저는 이를 한국 시간으로 읽는다. Railway 서버의 기본 시간대(UTC)를 그대로 두면 9시간 어긋난다.

### 7.4 처음 데이터

- 취미 6개: 베이킹, 캠핑, 러닝, 독서, 헬스, 요리. 번호는 프론트엔드 `src/constants/categories.ts`와 같게 둔다.
- 운영 계정(회원 1번): 닉네임 "장비빨", 역할 ADMIN. 관리자 화면에도 이 계정으로 들어간다. 로그인할 이메일과 비밀번호는 배포 설정(`ADMIN_EMAIL`, `ADMIN_PASSWORD`)으로 사용자가 넣는다. 공개 저장소에 적지 않는다. 서버가 뜰 때마다 그 값으로 맞춘다. 둘 중 하나라도 없거나, 그 이메일을 다른 회원이 쓰고 있거나, 비밀번호가 72바이트를 넘으면 바꾸지 않고 로그만 남긴다(서버는 뜬다). 바꾸지 않았을 때 앞 배포에서 넣은 이메일과 비밀번호는 DB에 남아 계속 로그인된다.
- 데모 계정(회원 2번): 닉네임 "데모 계정", provider `DEMO`, 비밀번호 없음. `POST /api/auth/demo`로만 들어간다.
- 팩 17개(품목 83개): 프론트엔드 `src/mocks/fixtures/seed.json`의 팩을 운영 계정의 글로 넣는다. 작성일은 시드의 값(가격을 확인한 날, 2026-11-30)을 그대로 쓴다. 사진은 없다. 좋아요·저장·댓글 수는 0에서 시작한다. 해시태그 39개와 팩마다의 순서도 시드 그대로 넣는다.
- 처음 데이터는 `scripts/seed-to-sql.mjs`가 시드에서 만든 `V2__seed.sql`이다. 직접 고치지 않는다.
- 후기는 넣지 않는다(도메인 문서 8장).

## 8. API

**계약은 목 서버다.** 프론트엔드 `src/mocks/handlers/`가 흉내 내는 요청과 응답이 백엔드의 정답이다. 같은 요청에 같은 칸 이름과 같은 타입으로 답하고, 오류일 때는 같은 상태 코드(400·401·403·404)로 답한다. 성공일 때는 2xx면 된다(백엔드는 만들기에 201을 주고, 화면은 둘을 가리지 않는다). 목 서버가 흉내 내지 않는 로그인 관련 API(CSRF 토큰, 가입, 카카오 콜백)는 이 장에서 정한다.

### 8.1 남기는 API

| API                                                     | 지금 백엔드와 다른 점                                                                                           |
| ------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| `GET /api/auth/csrf-token`                              | 그대로                                                                                                           |
| `POST /api/auth/signup`                                 | 이메일, 비밀번호, 닉네임만 받는다                                                                                 |
| `POST /api/auth/login`                                  | 쿠키 속성(8.3)                                                                                                   |
| `POST /api/auth/demo`                                   | 새 API. 데모 계정으로 로그인한다                                                                                  |
| `POST /api/auth/logout`, `POST /api/auth/refresh`        | 리프레시 토큰을 DB에서 찾지 않는다(7.3)                                                                           |
| `GET /api/auth/me`                                      | `userId`, `email`, `nickname`, `profileImageUrl`, `provider`, `bio`만 준다. `bio`(한 줄 소개)는 없으면 `""`이다. `provider`는 데모 계정에 탈퇴 버튼을 숨기는 데 쓴다. 목 서버도 이렇게 맞춘다 |
| `PATCH /api/auth/me`                                    | 새 API. 닉네임, 한 줄 소개(50자), 프로필 사진을 고치고 내 정보를 돌려준다. 셋 다 보낸다. 닉네임은 바뀔 때만 규칙과 겹침을 본다. 사진은 `""`(없앰), 지금 값, 내가 `profile`에 올린 주소만 받고, 바뀌면 전 파일을 지운다. 데모 계정과 운영 계정도 고칠 수 있다 |
| `DELETE /api/auth/me`                                   | 새 API. 회원 탈퇴(9.7). 목 서버에도 더한다                                                                          |
| `GET /api/members/{userId}`                             | 새 API. 로그인 없이 `userId`, `nickname`, `profileImageUrl`, `bio`만 준다. 이메일과 가입 방법은 주지 않는다. 없거나 탈퇴한 회원은 404, 관리자가 꺼 둔 회원은 200이다 |
| `GET /api/auth/kakao/callback`                          | 돌아갈 주소를 설정값과 `state`로 정한다. `state`의 확인 값을 쿠키와 맞춰 본다(9.3)                                                                      |
| `GET /api/starterPack/packs`, `GET /api/starterPack/categories/{id}/packs` | 지워진 팩을 뺀다. 응답에 `reviewCount`, `createdAt`, `updatedAt`, 품목 `price`를 더한다. 나눠 받지 않고 전부 준다 |
| `GET /api/starterPack/packs/{id}`                       | 지워진 팩은 404                                                                                                  |
| `POST /api/starterPack/packs`, `PATCH /api/starterPack/packs/{id}` | 품목마다 이름·가격 필수, 링크는 선택(프론트엔드 팩 작성 설계와 같다). 팩 `price`는 받지 않는다                                                    |
| `DELETE /api/starterPack/packs/{id}`                    | 행을 지우지 않고 `deleted_at`을 채운다                                                                            |
| `POST /api/starterPack/packs/{id}/like`, `.../bookmark`  | 그대로                                                                                                           |
| `GET`·`POST /api/starterPack/{packId}/comments`         | 작성자 `name`은 닉네임. `isMine`, `likeCount`, `isLiked`를 채운다. 목록은 먼저 쓴 순서이고 요청의 `sort`는 따르지 않는다. 내용은 쓴 그대로 저장한다. 지운 댓글은 살아 있는 답글이 있을 때만 `isDeleted: true`로 자리를 남기고, 그 밖에는 목록에서 빠진다 |
| `PUT`·`DELETE /api/starterPack/comments/{commentId}`     | 그대로                                                                                                           |
| `POST /api/starterPack/comments/{commentId}/like`       | 새 API. 댓글 좋아요                                                                                               |
| `GET /api/feeds`                                        | `packId`, `categoryId`, `memberId`로 거른다. 응답에 `packId`, `packDeleted`를 더하고 `category`는 팩의 취미로 채운다 |
| `POST /api/feeds`, `PATCH /api/feeds/{id}`               | `packId` 필수(수정 때는 바꾸지 않음). 취미와 해시태그는 받지 않는다                                                 |
| `DELETE /api/feeds/{id}`, `POST /api/feeds/{id}/like`    | 그대로                                                                                                           |
| `POST /api/s3/presigned-urls?dirName=`                  | Railway 저장소의 올릴 주소(10분)를 준다. 한 번에 10개까지. `fileUrl`은 `/api/files/{key}`(9.4)                      |
| `GET /api/files/{key}`                                  | 새 API. 그 순간에만 쓸 수 있는 보기 주소(1시간)로 302 이동한다. `{key}`는 `{dir}/{name}` 두 마디다                  |

오류 응답은 `{ "message": "..." }`다. 지금의 `errorMessage` 칸 이름을 `message`로 바꾼다. 프론트엔드가 `message`를 읽는다.

### 8.2 지우는 것

- API: 상품(`/api/products`), 링크 정책(`/api/link-policies`), 회원(`/api/members/**`, 마이페이지 포함), 취미 목록(`/api/categories`), 팩 추천, 팩 좋아요 누른 사람 목록, 후기 상세·댓글·저장·좋아요 누른 사람 목록. 프론트엔드가 부르지 않는다.
- 관리자 화면: 상품, 링크 정책 화면을 지운다.
- (어시스턴트 판단) 남는 관리자 화면은 **보기와 내리기만** 한다. 지금의 추가·수정 폼은 지운다. 새 구조(품목 가격, 후기의 팩)에 맞춰 폼을 다시 만들 만큼 쓸 일이 없다.

| 관리자 화면 | 할 수 있는 일                                                        |
| ----------- | -------------------------------------------------------------------- |
| 팩          | 목록 보기, 내리기(작성자 삭제와 같은 "지워짐" 표시)                   |
| 후기        | 목록 보기, 내리기(작성자 삭제와 같음)                                 |
| 회원        | 목록 보기, 비활성화와 되살리기                                       |
| 취미        | 목록 보기. 취미는 프론트엔드 상수(6개)와 맞아야 하므로 추가·삭제하지 않는다 |

- (어시스턴트 판단) 관리자 화면에 댓글 내리기는 이번에 만들지 않는다. 도메인 문서는 운영자가 댓글을 내릴 수 있다고 했지만 지금 화면이 없다. 필요해지면 따로 더한다.

### 8.3 쿠키와 보안

- 쿠키 `jwt_token`(30분), `refresh_token`(14일): HttpOnly, Secure, `SameSite=Lax`, `Domain` 없음(화면 도메인에만 붙는다).
- (어시스턴트 판단) **액세스 토큰이 없거나 만료됐으면 서버가 리프레시 쿠키로 조용히 새로 발급한다**(9.2). 로그인 없이 열리는 GET은 토큰이 만료돼도 401이 아니라 로그아웃 상태의 200을 주므로, 프론트엔드가 401을 보고 다시 받는 방식으로는 막지 못한다. 그러면 30분 뒤 저장한 팩이 비어 보이고, 저장 버튼이 꺼진 것처럼 보이다가 누르면 실제로는 저장이 풀린다.
- CSRF: 지금처럼 `XSRF-TOKEN` 쿠키와 `X-XSRF-TOKEN` 헤더를 쓴다.
- CORS 설정을 지운다. 운영에서는 같은 도메인이고, 로컬 개발은 Vite 개발 서버가 `/api`를 `localhost:8080`으로 넘긴다.
- 로그인 없이 열리는 것: 위 표의 GET API(`/api/auth/me` 제외)와 로그인 관련 POST, `/actuator/health`. 공개 경로 목록의 오타(`/api/api/...`)를 고친다.
- API 응답에는 `Cache-Control: no-store`가 붙는다(Spring Security 기본값). Vercel이 응답을 캐시하지 않게 한다. `/api/files/{key}`의 이동 응답만 예외로, 보기 주소의 만료보다 짧게 캐시한다.

## 9. 흐름

### 9.1 이메일·데모 로그인

```mermaid
sequenceDiagram
  participant B as 브라우저
  participant V as Vercel rewrite
  participant A as api 서비스
  participant D as MySQL
  B->>V: GET /api/auth/csrf-token
  V->>A: 그대로 넘김
  A-->>B: Set-Cookie XSRF-TOKEN
  B->>V: POST /api/auth/login (또는 /api/auth/demo)<br/>X-XSRF-TOKEN 헤더
  V->>A: 그대로 넘김
  A->>D: 회원 찾기, 비밀번호 확인(데모는 생략)
  A-->>B: Set-Cookie jwt_token, refresh_token<br/>본문 없음
  B->>V: GET /api/auth/me
  V->>A: 그대로 넘김
  A-->>B: 회원 정보
  Note over B: 쿠키의 주인은 화면 도메인이다
```

### 9.2 토큰 만료와 다시 받기

```mermaid
sequenceDiagram
  participant B as 브라우저
  participant F as 인증 필터
  participant C as 컨트롤러
  B->>F: GET /api/starterPack/packs<br/>(jwt_token 없음, refresh_token 있음)
  alt 리프레시 토큰 유효, 회원 활성
    F->>F: 새 액세스 토큰 만들기, 로그인한 회원으로 처리
    F->>C: 요청 넘김
    C-->>B: 200 (isBookmarked 등 회원 기준)<br/>Set-Cookie 새 jwt_token
  else 만료, 위조 또는 비활성
    F->>F: 두 쿠키를 지우는 Set-Cookie
    F->>C: 로그아웃 상태로 넘김
    C-->>B: 공개 API는 200, 로그인 필요한 API는 401
  end
```

- 지금 프론트엔드에는 토큰을 다시 받는 흐름이 없어서, 로그인 30분 뒤 로그아웃된 것처럼 보인다. 서버가 요청마다 처리하므로 프론트엔드는 고치지 않는다.
- `POST /api/auth/refresh`는 목 서버에 있으므로 남긴다.

### 9.3 카카오 로그인

```mermaid
sequenceDiagram
  participant B as 브라우저
  participant V as Vercel rewrite
  participant A as api 서비스
  participant K as 카카오
  B->>B: 임의 확인 값을 kakao_state 쿠키에 넣음
  B->>K: 카카오 로그인 화면<br/>redirect_uri = 화면 도메인/api/auth/kakao/callback<br/>state = 확인 값:돌아갈 경로
  K-->>B: 302 /api/auth/kakao/callback?code&state
  B->>V: GET /api/auth/kakao/callback
  V->>A: 그대로 넘김
  A->>A: state의 확인 값이 kakao_state 쿠키와 같은지 봄<br/>다르면 302 FRONTEND_URL/login
  A->>K: code로 토큰 받기, 회원 정보 받기
  A->>A: provider_id로 회원 찾기, 없으면 가입
  A-->>B: Set-Cookie jwt_token, refresh_token, kakao_state 지움<br/>302 FRONTEND_URL + 돌아갈 경로
```

- 카카오가 돌려보내는 주소가 화면 도메인의 `/api/...`이므로 프론트엔드에 콜백 화면이 필요 없다.
- `state`는 `확인 값:돌아갈 경로`다. 경로는 `/`로 시작하고 `//`로 시작하지 않는 것만 받는다. 아니면 `/`로 보낸다. 로그인 전에 가려던 곳으로 돌아오게 한다(도메인 문서 6장).
- (어시스턴트 판단) 화면은 카카오로 보내기 직전에 임의 값(`crypto.randomUUID()`)을 `kakao_state` 쿠키(`Path=/`, `Max-Age=600`, `SameSite=Lax`, 운영에서는 `Secure`)에 넣고 같은 값을 `state` 앞에 붙인다. 콜백은 둘이 같을 때만 로그인시키고 쿠키를 지운다. 다르거나 없으면 쿠키 없이 로그인 화면으로 보낸다. 이 확인이 없으면 남이 자기 카카오 계정의 인가 코드를 담은 링크를 보내, 누른 사람을 그 계정으로 로그인시킬 수 있다(누른 사람이 올린 글이 남의 계정에 쌓인다).
- 카카오 닉네임이 이미 쓰이고 있으면 뒤에 숫자를 붙인다. 동의 항목은 닉네임과 프로필 사진만 쓴다.
- 카카오 개발자 앱 등록과 키 발급은 사용자가 한다.

### 9.4 사진 올리기와 보기

```mermaid
sequenceDiagram
  participant B as 브라우저
  participant A as api 서비스
  participant S as Railway 저장소
  B->>A: POST /api/s3/presigned-urls?dirName=packs<br/>{files:[{fileName, contentType}]}
  A-->>B: [{presignedUrl, fileUrl: /api/files/packs/7-uuid.jpg}]
  B->>S: PUT presignedUrl (사진 파일)
  S-->>B: 200
  Note over B: 팩·후기 저장 요청에 fileUrl을 담는다
  B->>A: GET /api/files/packs/7-uuid.jpg (img src)
  A-->>B: 302 그 순간에만 쓸 수 있는 보기 주소
  B->>S: GET 보기 주소
  S-->>B: 사진
```

- Railway 저장소는 공개 설정이 없다. 그래서 DB에는 `/api/files/{key}`를 저장하고, 볼 때마다 서버가 보기 주소로 보낸다(Railway 공식 안내의 방식). 저장소에서 내려가는 트래픽은 무료다.
- 브라우저가 저장소에 바로 올리려면 저장소에 CORS(화면 도메인의 PUT 허용)를 설정한다.
- `dirName`은 프론트엔드가 보내는 `packs`, `feed`, `profile`(프로필 사진)만 받는다. `contentType`은 JPEG, PNG, WebP, GIF만 받는다. 올릴 주소는 10분 동안 쓸 수 있고 한 번에 10개까지 준다.
- 보기 주소는 1시간 동안 쓸 수 있고, 이동 응답은 브라우저가 30분 동안 기억한다(`Cache-Control: private, max-age=1800`).
- (어시스턴트 판단) 사진 주소에는 올린 회원의 번호가 들어가고(위 그림의 `7-`), 팩·후기에는 작성자가 올린 사진 주소만 넣을 수 있다. 남의 사진 주소를 내 글에 넣었다가 지워서 남의 사진 파일을 지우는 일을 막는다.
- 프론트엔드는 올릴 때 보내던 `x-amz-acl: public-read` 헤더를 지운다(11장).
- 팩·후기를 지우거나 사진을 바꾸면 서버가 예전 사진 파일도 지운다(목 서버와 같다). 팩은 "지워짐" 표시로 행이 남지만 화면에 다시 나오지 않으므로 사진은 지운다.
- (어시스턴트 판단) 데모 계정도 사진을 올릴 수 있다. 그래야 데모로 사진 기능을 확인할 수 있다. 매일 정리(9.6)에서 지우는 팩·후기의 사진도 함께 지워진다.
- (어시스턴트 판단) 올렸지만 팩·후기에 쓰지 않은 사진 파일은 지우지 않는다. 저장 요금이 GB당 월 $0.015라서 쌓여도 부담이 작다. 많이 쌓이면 정리 작업을 더한다. 같은 이유로 파일 크기 제한도 두지 않는다.

### 9.5 팩 삭제와 후기 표시

```mermaid
flowchart TD
  D[작성자가 팩 삭제] --> S[pack.deleted_at 채우기]
  S --> L[팩 목록·상세에서 빠짐<br/>상세는 404]
  S --> C[댓글·좋아요·저장은 어디에도 안 보임<br/>저장한 사람의 마이페이지에서도 빠짐]
  S --> R{그 팩의 후기}
  R --> R1[행은 남는다]
  R1 --> R2[응답 packDeleted: true<br/>category는 지워진 팩의 취미]
  R2 --> R3[화면: 팩 자리에 '삭제된 팩이에요']
```

### 9.6 데모 계정 매일 되돌리기

```mermaid
flowchart TD
  T[매일 04:00 KST<br/>서버 안의 예약 작업] --> P[데모 계정의 팩 지우기<br/>작성자 삭제와 같은 방법]
  P --> F[데모 계정의 후기 지우기]
  F --> M[데모 계정의 댓글 지우기<br/>답글이 있으면 '삭제된 댓글']
  M --> X[데모 계정의 좋아요·저장 취소]
  X --> E[끝: 운영 계정과 다른 회원의 글은 그대로]
```

- 사용자가 직접 지울 때와 같은 서비스 코드를 쓴다. 그래야 세는 칸과 "삭제된 팩이에요" 규칙이 그대로 지켜진다.
- 데모 계정의 팩에 다른 회원이 남긴 후기는 남고 "삭제된 팩이에요"로 보인다.
- 서버가 한 대라서 예약 작업이 두 번 돌 걱정은 없다.
- 되돌리기 전체가 트랜잭션 하나다. 중간에 실패하면 DB는 되돌아가고 로그에 남는다. 그날은 다시 시도하지 않고 다음 날 지운다. 그때 이미 지운 사진 파일은 돌아오지 않는다. 지워진 팩에 남아 있던 데모 계정의 좋아요·저장도 지운다.

### 9.7 회원 탈퇴

```mermaid
flowchart TD
  W[마이페이지 '회원 탈퇴'<br/>확인 창에서 한 번 더 누름] --> Q{어떤 계정}
  Q -->|데모·운영 계정| N[403, 탈퇴할 수 없음]
  Q -->|이메일·카카오 회원| K{카카오 회원}
  K -->|예| U[카카오 연결 끊기 요청<br/>실패해도 탈퇴는 계속]
  K -->|아니오| M
  U --> M[회원 행 비활성<br/>이메일·비밀번호·카카오 회원번호·프로필 사진 지움<br/>닉네임은 알아볼 수 없는 값으로 바꿈]
  M --> C[로그인 쿠키 지움]
  C --> P[올린 팩·후기·댓글은 남음<br/>작성자는 '탈퇴한 회원'으로 보임]
```

- 도메인 문서의 "탈퇴는 비활성 처리"(7.2)를 따르되, 사람을 알아볼 수 있는 칸은 지운다. 같은 이메일이나 같은 카카오 계정으로 다시 가입하면 새 회원이 된다.
- 탈퇴한 회원의 글에서 작성자 `name`은 "탈퇴한 회원", 프로필 사진은 빈 값이다. 탈퇴와 관리자의 비활성화를 가리려고 회원 행에 탈퇴한 때(`withdrawn_at`)를 적는다. 관리자가 비활성화한 회원의 글은 닉네임 그대로 보이고, 탈퇴한 회원은 관리자 화면에서 되살릴 수 없다.
- 카카오 연결 끊기는 카카오가 탈퇴 때 하도록 안내하는 절차다. 관리자 키(`KAKAO_ADMIN_KEY`)로 카카오 회원번호를 지정해 부른다.

## 10. 배포

### 10.1 Railway

| 서비스   | 내용                                                                   |
| -------- | ---------------------------------------------------------------------- |
| api      | 포크 저장소의 Dockerfile로 빌드. 프로필 기본값 `prod`, 메모리 상한 `-Xmx384m`, 상태 확인 `/actuator/health` |
| MySQL    | Railway MySQL 템플릿. api 서비스는 참조 변수로 접속 정보를 받는다           |
| Bucket   | Railway Storage Bucket. 사진                                             |

- DB 구조는 Flyway로 관리한다. `V1`이 7장의 표를 만들고 `V2`가 처음 데이터를 넣는다. JPA는 `ddl-auto: validate`로 표가 코드와 맞는지만 확인한다.
- (어시스턴트 판단) 포크의 `develop`에 합쳐지면 Railway가 배포한다. GitHub Actions의 테스트가 통과해야 배포한다(Railway의 "CI를 기다림" 설정).
- 설정값 이름: `SPRING_PROFILES_ACTIVE`, DB 접속 정보, `JWT_SECRET`, `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_ADMIN_KEY`, `KAKAO_REDIRECT_URI`, `FRONTEND_URL`, 저장소 접속 정보(`STORAGE_*`), `ADMIN_EMAIL`, `ADMIN_PASSWORD`. 이름 전체는 `.env.example`에 있다. 값은 사용자가 Railway 화면에서 넣는다. 저장소에 값을 올리지 않는다.
- (어시스턴트 판단) 서버·DB·저장소는 Railway에서 고를 수 있는 지역 중 한국에서 가장 가까운 곳에 둔다. 고른 지역은 처리방침의 "국외 이전"에 적는다.

### 10.2 Vercel

- `vercel.json`: `/api/:path*`를 api 서비스 주소로 넘기는 rewrite를 화면 경로 rewrite(`/(.*)` → `/`)보다 앞에 둔다.
- 운영 설정값: `VITE_USE_MOCK=false`, `VITE_API_URL`은 비움, `VITE_KAKAO_CLIENT_ID`, `VITE_KAKAO_REDIRECT_URI`(화면 도메인의 `/api/auth/kakao/callback`).
- 로컬 개발과 테스트는 지금처럼 목 모드가 기본이다.

### 10.3 배포 흐름

```mermaid
flowchart LR
  subgraph BE[백엔드 포크]
    P1[PR → develop] --> CI[GitHub Actions<br/>테스트]
    CI -->|통과| RW[Railway 배포]
  end
  subgraph FE[프론트엔드 저장소]
    P2[PR → develop] --> PV[Vercel 미리보기]
    PV --> PR[운영 배포]
  end
  RW -.->|/api/* rewrite| PR
```

### 10.4 옮기는 순서

1. 백엔드를 고치고 로컬에서 테스트한다(Testcontainers MySQL).
2. Railway에 백엔드만 띄우고 처음 데이터를 넣는다. 화면은 아직 목 모드다.
3. 프론트엔드 변경(11장)을 Vercel 미리보기 배포에서 실제 서버로 확인한다. 카카오 로그인은 등록한 운영 도메인에서만 확인할 수 있다. 서버가 하나라서 이 확인은 운영 DB에 쓰인다.
4. (어시스턴트 판단) 확인할 때는 데모 계정과 확인용 이메일 계정 하나만 쓰고, 운영 전환 직전에 확인용 계정과 그 글을 지운다. 운영 DB에서 지우는 일이므로 그때 사용자에게 지울 목록을 보이고 확인받는다.
5. 운영 설정값을 바꿔 목 모드를 끈다.
6. 구성도·ERD·흐름 그림을 최종 코드에 맞춰 `docs/`에 정리한다.

## 11. 프론트엔드에서 바뀌는 것

있는 화면의 모양은 그대로다. 실제 서버에 붙이는 데 필요한 것과, 탈퇴·처리방침(2장 8)만 더한다.

| 곳                         | 변경                                                                                     |
| -------------------------- | ---------------------------------------------------------------------------------------- |
| 로그인 화면                 | Google·네이버 버튼을 지운다. "데모 계정으로 시작"을 실제 모드에서도 보이고 `POST /api/auth/demo`를 부른다. 카카오 버튼은 `kakao_state` 쿠키에 확인 값을 넣고 `state`에 `확인 값:돌아갈 경로`를 담는다(9.3) |
| 회원가입                    | 이메일, 비밀번호, 비밀번호 확인, 닉네임 한 화면으로 줄인다. 생년월일·성별·전화번호를 지운다. (어시스턴트 판단) 닉네임은 한글·영문·숫자 2~20자다 |
| 사진 올리기                 | `x-amz-acl` 헤더를 지운다                                                                 |
| 목 서버                     | `POST /api/auth/demo`, `DELETE /api/auth/me`를 흉내 낸다. 목 모드의 데모 버튼도 같은 API를 부른다 |
| 마이페이지                  | 맨 아래 "회원 탈퇴". 확인 창에서 탈퇴하면 무엇이 지워지고 무엇이 남는지(9.7)를 보이고 한 번 더 누르게 한다. 데모 계정에는 보이지 않는다 |
| 개인정보 처리방침           | 새 화면 `/privacy`. 푸터와 회원가입 화면에 링크를 둔다(11.1)                                 |
| `vercel.json`, Vite 설정    | rewrite(10.2), 로컬 개발용 `/api` 넘기기(8.3)                                              |

### 11.1 개인정보 처리방침에 적을 것

방침의 문구는 이 문서에서 정한 사실로만 쓰고, 초안을 사용자에게 보인 뒤 올린다.

| 항목             | 내용                                                                                                   |
| ---------------- | ------------------------------------------------------------------------------------------------------ |
| 받는 항목        | 이메일 가입: 이메일, 비밀번호(암호화해 저장), 닉네임. 카카오 로그인: 카카오 회원번호, 닉네임, 프로필 사진. 공통: 한 줄 소개, 올린 글과 사진, 로그인 유지 쿠키 |
| 쓰는 곳          | 로그인, 글 작성자 표시                                                                                  |
| 보관 기간        | 탈퇴할 때까지. 탈퇴하면 9.7대로 지운다                                                                     |
| 맡기는 곳        | 서버·DB·사진 저장(Railway), 화면 배포(Vercel), 카카오 로그인(카카오)                                       |
| 국외 이전        | Railway, Vercel의 서버 지역(10.1에서 고른 지역)                                                            |
| 제3자 제공       | 없음                                                                                                   |
| 연락처           | 사용자가 정한다(15장)                                                                                    |

- (어시스턴트 판단) 가입 화면에 동의 체크박스는 두지 않는다. 서비스에 꼭 필요한 정보만 받으므로 처리방침 링크로 알린다(개인정보 보호법 제15조 제1항 제4호).

## 12. 검증

- 백엔드는 바뀌는 동작마다 실패하는 테스트를 먼저 쓴다. DB가 닿는 테스트는 Testcontainers의 MySQL로 돌린다(운영과 같은 DB).
- API마다 응답 칸 이름과 타입을 목 서버의 응답과 맞춰 보는 테스트를 둔다(8장의 계약).
- 프론트엔드 변경은 지금처럼 Vitest로 테스트한다.
- 배포 뒤 브라우저(크롬, 사파리)에서 확인한다: 가입, 이메일·데모·카카오 로그인, 30분 넘은 뒤에도 로그인 유지, 팩 올리기·고치기·지우기, 후기와 사진, 댓글과 좋아요, 마이페이지, 회원 탈퇴, 처리방침 화면.

## 13. 빌더에게 맡기는 것

- 표·칸·클래스의 정확한 이름(API 칸 이름은 목 서버를 따른다).
- 지울 코드를 지우는 순서와 작업 나누기.
- Flyway 파일의 세부, 시드 JSON을 SQL로 바꾸는 방법.
- 보기 주소의 만료 시간과 이동 응답의 캐시 시간(만료가 더 길기만 하면 된다).
- 저장소 CORS에 미리보기 도메인을 넣는 방법.
- 탈퇴한 회원의 닉네임을 바꿀 값(유일하고 사람을 알아볼 수 없으면 된다).

## 14. 어시스턴트가 정한 것

사용자와 정한 것이 아니라 어시스턴트가 정한 것이다. 사용자가 바꾸면 그대로 따른다.

1. 사파리 쿠키 문제는 Vercel rewrite로 푼다(5.3).
2. 팩 표에 합계 칸을 두지 않고 응답에서 품목 합으로 계산한다(3장).
3. 회원 가입은 이메일·비밀번호·닉네임만 받고, 쓰지 않는 개인정보 칸을 지운다(7.3).
4. 리프레시 토큰을 DB에 저장하지 않고, 토큰에는 회원 번호를 담는다. 서버와 DB는 한국 시간으로 돈다(7.3).
5. 사진은 Railway 저장소에 두고, 볼 때마다 서버가 보기 주소로 보낸다(9.4).
6. 프론트엔드가 부르지 않는 API와 상품·링크 정책 관리자 화면을 지운다. 남는 관리자 화면은 보기와 내리기만 하고, 댓글 내리기는 이번에 만들지 않는다(8.2).
7. CORS 설정을 지우고 로컬 개발은 Vite가 넘긴다. 액세스 토큰이 만료되면 서버가 리프레시 쿠키로 조용히 새로 발급한다(8.3).
8. 데모 계정은 매일 04:00에 데모가 만든 것만 지운다(9.6).
9. DB 구조는 Flyway로 관리하고, 포크의 `develop`에 합쳐지면 테스트를 통과한 뒤 Railway가 배포한다(10.1).
10. 팩 목록은 나눠 받지 않고 전부 준다. 지금 규모에서 충분하다(8.1).
11. 데모 계정도 사진을 올릴 수 있고, 팩·후기를 지우면 사진 파일도 지운다. 쓰지 않은 사진과 파일 크기는 제한하지 않는다(9.4).
12. 미리보기에서 확인할 때 만든 확인용 계정과 글은 운영 전환 직전에, 사용자 확인을 받고 지운다(10.4).
13. 탈퇴하면 사람을 알아볼 수 있는 칸을 지우고 카카오 연결을 끊는다. 데모·운영 계정은 탈퇴할 수 없다(9.7).
14. 서버 지역은 Railway에서 한국과 가장 가까운 곳이다. 가입 화면에 동의 체크박스는 두지 않는다(10.1, 11.1).
15. 가입할 때 닉네임은 한글·영문·숫자 2~20자다(11장). 카카오에서 온 닉네임은 이 규칙을 적용하지 않고 그대로 쓴다.
16. 팩·후기에는 작성자가 올린 사진 주소만 넣을 수 있다(9.4). 운영 계정의 로그인 이메일은 저장소가 아니라 배포 설정으로 받는다(7.4).

## 15. 사용자가 정할 것

1. **처리방침에 적을 연락처.** 처리방침에는 개인정보 문의를 받을 연락처가 들어가야 한다. 공개 저장소와 화면에 그대로 보이므로 어떤 연락처를 쓸지 사용자가 정한다. 처리방침 초안을 보일 때 함께 정한다.
