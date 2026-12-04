# 배포와 전환 점검표

**Goal:** 백엔드를 Railway에 띄우고, 프론트엔드를 목 모드에서 실제 서버로 옮긴다.

**Spec:** `docs/renewal-design-backend.md` 10장. 코드 일은 `docs/renewal-plan-backend.md`(백엔드)와 프론트엔드 저장소의 `docs/renewal-plan-8-backend-connect.md`에 있다.

## 원칙

- **사용자**라고 적힌 단계는 사용자가 직접 한다: 가입, 결제, 카카오 앱 등록, 비밀 값 넣기. 어시스턴트는 그 값을 받지도 적지도 않는다.
- 비밀 값은 Railway·Vercel 화면에만 넣는다. 저장소, 문서, 대화에 적지 않는다.
- 운영 DB에서 무엇을 지우기 전에는 지울 목록을 사용자에게 보이고 확인받는다.
- 화면 이름과 변수 이름은 그때의 Railway·Vercel·카카오 화면과 공식 문서로 확인한다. 이 문서의 이름과 다르면 화면이 맞다.

## 0. 시작 전

- [ ] 백엔드 PR 1~4가 포크의 `develop`에 합쳐져 있다. CI가 통과한다.
- [ ] 프론트엔드 `feat/backend-connect`(작업 1~6)가 `develop`에 합쳐져 있다. 운영 화면은 아직 목 모드다.

## 1. Railway 준비

- [ ] **사용자:** Railway에 가입하고 Hobby 요금제를 결제한다.
- [ ] **사용자:** 프로젝트를 만들고, GitHub의 `ppre1ude/TEAM17_BE`를 Railway가 읽을 수 있게 연결한다.
- [ ] 지역을 고른다: 고를 수 있는 지역 중 한국에서 가장 가까운 곳. 고른 지역을 적어 둔다(처리방침의 "국외 이전"에 쓴다).

## 2. Railway 서비스 세 개

- [ ] MySQL: Railway의 MySQL 템플릿으로 만든다. 버전을 확인해서 백엔드 테스트의 이미지(`mysql:8.4`)와 다르면 `TestcontainersConfig`의 이미지를 맞추는 PR을 낸다.
- [ ] Bucket: Storage Bucket을 만든다.
- [ ] api: 포크 저장소를 연결하고 브랜치는 `develop`, 빌드는 `Dockerfile`. 배포 설정에서 "CI를 기다림"을 켠다.
- [ ] **사용자:** api 서비스에 설정값을 넣는다.

| 이름                     | 값이 오는 곳                                                             |
| ------------------------ | ------------------------------------------------------------------------ |
| `SPRING_PROFILES_ACTIVE` | `prod`                                                                   |
| `DB_URL`                 | MySQL 서비스의 참조 변수로 만든 `jdbc:mysql://호스트:포트/DB이름`          |
| `DB_USERNAME`, `DB_PASSWORD` | MySQL 서비스의 참조 변수                                              |
| `JWT_SECRET`             | 새로 만든 임의 값(Base64, 48바이트 이상). 예: `openssl rand -base64 48`    |
| `STORAGE_ENDPOINT`, `STORAGE_REGION`, `STORAGE_BUCKET`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` | Bucket의 참조 변수 |
| `STORAGE_PATH_STYLE`     | 넣지 않는다. Bucket의 Credentials 탭이 path-style 주소를 쓰라고 할 때만 `true`           |
| `FRONTEND_URL`           | 운영 화면 주소(끝에 `/` 없음)                                             |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_ADMIN_KEY`, `KAKAO_REDIRECT_URI` | 5단계에서 넣는다               |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | 운영 계정으로 로그인할 이메일과 비밀번호. 사용자가 정한다             |

- [ ] api 서비스에 공개 주소를 만든다.
- [ ] 확인: `GET <api 주소>/actuator/health`가 `UP`. `GET <api 주소>/api/starterPack/packs`의 `packs`가 17개이고 작성자가 "장비빨"이다.
- [ ] 확인: `<api 주소>/admin/login`에서 운영 계정으로 들어가진다.

## 3. 사진 저장소 CORS

- [ ] Bucket에 CORS를 건다: 운영 화면 주소와 미리보기 주소에서 오는 `PUT`을 허용하고, 허용 헤더에 `Content-Type`을 넣는다. 거는 방법(화면 또는 S3 API의 `PutBucketCors`)은 Railway 공식 문서로 확인한다.

## 4. 미리보기에서 실제 서버로 확인

- [ ] 프론트엔드 계획의 작업 7(`vercel.json`의 `/api` 넘기기)을 PR로 낸다.
- [ ] **사용자:** Vercel의 Preview 환경에 `VITE_USE_MOCK=false`를 넣는다(`VITE_API_URL`은 비워 둔다).
- [ ] 미리보기 배포에서 데모 계정과 확인용 이메일 계정 하나로 확인한다(크롬, 사파리). 이 확인은 운영 DB에 쓰인다.
  - 가입, 이메일 로그인, 데모 로그인, 로그아웃
  - 팩 올리기·고치기·지우기(사진 포함), 저장, 좋아요
  - 후기 쓰기·고치기·지우기(사진 포함), 지운 팩의 후기에 "삭제된 팩이에요"
  - 댓글 쓰기와 좋아요
  - 마이페이지 세 탭
  - 회원 탈퇴(확인용 계정을 하나 더 만들어 탈퇴해 본다)
  - 개인정보 처리방침 화면
  - 30분 넘게 둔 뒤 새로 고쳐도 로그인이 유지된다
- [ ] 카카오 로그인은 여기서 확인하지 못한다(등록한 운영 도메인에서만 된다).

## 5. 카카오 로그인

- [ ] **사용자:** 카카오 개발자 사이트에서 앱을 만들고 카카오 로그인을 켠다.
  - Redirect URI: `<운영 화면 주소>/api/auth/kakao/callback`
  - 동의 항목: 닉네임, 프로필 사진만
  - Client Secret을 켠다
- [ ] **사용자:** Railway에 `KAKAO_CLIENT_ID`(REST API 키), `KAKAO_CLIENT_SECRET`, `KAKAO_ADMIN_KEY`(Admin 키), `KAKAO_REDIRECT_URI`(위 Redirect URI)를 넣는다.
- [ ] **사용자:** Vercel의 Production 환경에 `VITE_KAKAO_CLIENT_ID`, `VITE_KAKAO_REDIRECT_URI`를 넣는다.

## 6. 운영 전환

- [ ] 확인하면서 만든 확인용 계정과 그 글의 목록을 사용자에게 보이고, 확인받은 뒤 지운다.
- [ ] **사용자:** Vercel의 Production 환경에 `VITE_USE_MOCK=false`를 넣는다.
- [ ] `develop`의 `/api` 넘기기 PR을 합치고 운영에 배포한다.
- [ ] 운영 화면에서 4단계의 확인 목록을 한 번 더 하고, 카카오 로그인(처음 가입, 다시 로그인, 로그인 전 가려던 곳으로 돌아오기, 탈퇴 뒤 다시 가입)을 확인한다. 크롬과 사파리.
- [ ] 다음 날 04:00 뒤에 데모 계정으로 만든 팩과 후기가 지워졌는지 본다.

## 7. 마무리

- [ ] 설계 문서의 구성도·ERD·흐름 그림이 배포된 것과 같은지 본다. GitHub에서 Mermaid가 그려지는지 확인한다.
- [ ] 처리방침의 "국외 이전"에 1단계에서 고른 지역이 적혀 있는지 본다.

## 되돌리기

- 화면: Vercel의 Production 환경에서 `VITE_USE_MOCK=true`로 바꾸고 다시 배포하면 목 모드로 돌아간다. 실제 서버의 데이터는 그대로 남는다.
- 서버: Railway에서 앞 배포로 되돌린다. DB 구조를 바꾼 배포(Flyway 새 버전)는 되돌리기 전에 그 버전이 무엇을 바꿨는지 본다.
