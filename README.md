<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="shopping/src/main/resources/static/img/logo.svg">
    <img src="shopping/src/main/resources/static/img/logo-on-light.svg" alt="devshop" height="56">
  </picture>
</p>

<p align="center">
  <b>개발자 책상 용품 입점형 쇼핑몰</b><br>
  <a href="https://github.com/ehdgn/devshop/actions/workflows/ci.yml"><img src="https://github.com/ehdgn/devshop/actions/workflows/ci.yml/badge.svg?branch=develop" alt="CI"></a>
</p>

> 4인 팀 프로젝트(2025.12 ~ 2026.01, 6주)로 만든 쇼핑몰을, 10개월 뒤 혼자 다시 열어 **전체 코드를 점검하고 보안·설계 문제를 고친 기록**입니다.
> 팀 단계에서 저는 **장바구니·주문·채팅**을 맡았고, 개선 단계에서는 다른 팀원이 만든 영역을 포함해 전 영역을 점검했습니다.

![메인 화면](docs/images/01-home.png)

## 핵심 3가지

**1. 동시에 결제해도 재고가 음수가 되지 않게** ([#4](https://github.com/ehdgn/devshop/pull/4))
재고를 확인하지 않고 빼던 코드를 `UPDATE … SET stock = stock - n WHERE id = ? AND stock >= n` 한 번으로 바꿔, 확인과 차감이 끼어들 틈 없이 한 번에 일어나게 했습니다. 바뀐 행이 0이면 재고 부족입니다. 또 결제사 승인 **전에** 재고부터 확보해, "돈은 빠져나갔는데 재고가 없는" 순서를 없앴습니다. 이후 결제사 승인(HTTP)은 트랜잭션 밖으로 빼서 재고 잠금이 UPDATE 한 번 동안만 잡히게 하고, 승인 뒤 주문 저장이 실패하면 결제를 자동 취소하고 재고를 되돌리게 했습니다. 재고 3개 상품에 20개 스레드가 동시에 차감을 보내 정확히 3건만 성공하고 재고가 0으로 끝나는 것을 실제 DB(H2) 테스트로 확인합니다 (조건을 빼면 이 테스트가 실패하는 것까지 확인).

**2. 결제 구조를 결제사와 맞게 다시 설계** ([#2](https://github.com/ehdgn/devshop/pull/2))
상품마다 결제가 한 건씩 생겨 결제사 기록(주문당 결제 1건)과 맞지 않았고, 상품 하나만 환불할 방법이 없었습니다. 주문 → 주문 상품 → 결제 → 환불로 나눠, 환불·구매 확정은 주문 상품 단위로, 돈은 결제 한 건에서 부분 취소되게 했습니다.

```mermaid
erDiagram
    ORDER ||--|{ ORDER_ITEM : "담긴 상품"
    ORDER ||--|| PAYMENT : "결제 1건"
    PAYMENT ||--o{ PAYMENT_REFUND : "부분 취소"
    ORDER_ITEM ||--o{ PAYMENT_REFUND : "환불 대상"
    ORDER {
        string orderNumber
    }
    ORDER_ITEM {
        string productName "주문 당시 이름"
        long price "주문 당시 가격"
        int quantity
        long amount
        enum status "PAID / CONFIRMED / REFUNDED"
    }
    PAYMENT {
        string paymentKey "결제사 키, 유일"
        long amount
        long refundedAmount "누적 환불액"
        enum status "SUCCESS / PARTIAL_REFUNDED / REFUNDED"
    }
    PAYMENT_REFUND {
        long amount
        enum status "REQUESTED / COMPLETED / FAILED"
    }
```

**3. 권한·보안 문제 14건** ([#1](https://github.com/ehdgn/devshop/pull/1) ~ [#8](https://github.com/ehdgn/devshop/pull/8), [#24](https://github.com/ehdgn/devshop/pull/24), [#31](https://github.com/ehdgn/devshop/pull/31), [#34](https://github.com/ehdgn/devshop/pull/34))
아무 비밀번호로나 로그인되던 문제, 남의 주문을 환불할 수 있던 문제, 업로드 경로 조작, 카카오 계정 탈취, 저장형 XSS, 이메일 인증 우회, 돈 없이 주문이 완료되던 모의 결제 등을 고쳤습니다. 공통 원인은 **"로그인했는지"만 보고 "누구 것인지"는 보지 않았던 것**과 **브라우저가 보낸 값을 그대로 믿은 것**이었습니다. 위험한 곳부터 테스트를 붙이고 CI로 자동 실행되게 했습니다.

## 한눈에 보기

| | |
|---|---|
| 서비스 | 회원(구매), 입점사(판매), 관리자(운영) 세 역할이 있는 입점형 쇼핑몰 |
| 기술 | Java 17, Spring Boot 3.5, Spring Data JPA, Mustache(서버 렌더링), WebSocket + STOMP(1:1 상담), MySQL / H2, Toast UI 편집기 |
| 외부 연동 | 토스페이먼츠(결제·부분 취소), 카카오 로그인, 도로명 주소 API, Gmail SMTP(이메일 인증) |
| 팀 단계 | 4명, 6주 |
| 개선 단계 | 혼자, PR 35개 ([#1](https://github.com/ehdgn/devshop/pull/1) ~ [#37](https://github.com/ehdgn/devshop/pull/37), 디자인 시안 2개는 닫음) |
| 테스트·CI | 테스트 69개 (단위 테스트 33개 + DB·웹 통합 테스트 33개 + 앱 기동 테스트 3개), PR·푸시마다 GitHub Actions로 자동 실행 |

## 내 역할

**팀 단계 (2025.12 ~ 2026.01)**
- 장바구니: 담기, 선택·전체 선택, 수량 변경, 선택 상품 삭제, 합계 계산
- 주문: 주문 생성, 주문 번호, 주문 목록·상세·검색
- 1:1 상담 채팅: 입점사와 관리자 사이의 WebSocket 채팅 화면과 권한
- 아쉬운 점: 장바구니 주소를 동사·POST로만 만들어 당시 README에 스스로 "수정 요망"으로 남겼고, 개선 단계에서 정리했습니다 ([#25](https://github.com/ehdgn/devshop/pull/25)).

**개선 단계 (2026.11 ~ 2026.12)**
- 전체 코드 보안·설계 점검과 수정 (다른 팀원이 만든 결제·로그인·업로드·리뷰 포함)
- 주문·결제 구조 재설계 (주문 → 주문 상품 → 결제 → 환불)
- 주소를 자원 중심으로, 동작을 HTTP 메서드로 정리
- 전 화면 디자인과 HTML 구조 개편, 예전 CSS 25개 정리, 로고 새로 제작, 상품 사진 교체([출처](docs/PHOTO-CREDITS.md))
- 테스트 전용 설정과 CI 구축

## 화면

| 상품 상세 | 상세 설명 |
|---|---|
| ![상품 상세](docs/images/02-product.png) | ![상세 설명과 보조 그림](docs/images/03-product-detail.png) |
| **장바구니** (헤더에 담긴 개수 배지) | **주문 내역** (구매 확정·결제 완료·환불) |
| ![장바구니](docs/images/05-cart.png) | ![주문 내역](docs/images/06-orders.png) |
| **판매자 센터** | **관리자 결제 내역** |
| ![판매자 센터](docs/images/07-seller.png) | ![관리자 결제 내역](docs/images/09-admin-payments.png) |

<p>
  <img src="docs/images/10-mobile-home.png" alt="모바일 메인" width="240">
  <img src="docs/images/11-mobile-product.png" alt="모바일 상품 상세" width="240">
</p>

## 개선 기록

팀 프로젝트가 끝난 뒤 코드를 다시 읽으며 찾은 문제 중 중요한 것들입니다. 모든 수정은 PR로 나눠 올렸고, PR마다 **확인한 것과 확인하지 못한 것**을 함께 적었습니다. 항목을 누르면 펼쳐집니다.

<details>
<summary><b>보안</b> 14건</summary>

| 문제 | 원인 | 해결 | 확인 | PR |
|---|---|---|---|---|
| 아무 비밀번호로나 로그인됨 | BCrypt 비밀번호 검증 코드가 주석 처리돼 있었음 | 검증 복구, 초기 데이터 비밀번호를 해시로 교체 | 실제 BCrypt 로 틀린 비밀번호·없는 아이디는 거부, 맞으면 로그인되는지 테스트 (검증 코드를 끄면 테스트가 실패하는 것까지 확인) | [#1](https://github.com/ehdgn/devshop/pull/1) |
| 남의 주문 환불·상세 조회, 남의 장바구니로 결제, 남의 상품 수정 | 로그인 여부만 보고 **누구 것인지는** 확인하지 않음 | 서비스 계층에서 소유자 확인, 아니면 403 | 다른 계정으로 요청해 403 확인, 단위 테스트 | [#1](https://github.com/ehdgn/devshop/pull/1), [#4](https://github.com/ehdgn/devshop/pull/4), [#21](https://github.com/ehdgn/devshop/pull/21) |
| 결제 금액을 바꿔 보내면 그 금액으로 결제됨 | 브라우저가 보낸 금액을 그대로 승인 요청 | 승인 전에 서버가 계산한 장바구니 합계와 비교 | 금액 조작 시 결제사 승인 요청 자체가 없음을 테스트로 확인 | [#1](https://github.com/ehdgn/devshop/pull/1) |
| 업로드 폴더 밖에 파일 저장, `.html` 파일을 이미지로 위장해 스크립트 실행 | 원래 파일명을 그대로 쓰고, 브라우저가 보낸 Content-Type만 믿음 | `UUID.확장자`로만 저장, 확장자와 Content-Type 모두 확인, 경로가 폴더 밖이면 거부 | `../../evil.png`, 위장 `.html` 업로드 테스트 | [#5](https://github.com/ehdgn/devshop/pull/5) |
| 카카오 로그인으로 다른 사람 계정에 들어감 | `닉네임_회원번호` 아이디로 기존 회원을 찾고, 모든 카카오 회원 비밀번호가 같은 값 | 카카오 회원번호(provider_id)로 찾고, 비밀번호는 무작위 해시 | 같은 아이디가 먼저 있어도 새 계정이 생기는지 테스트 | [#6](https://github.com/ehdgn/devshop/pull/6) |
| 방 번호만 알면 남의 상담을 엿보고 메시지 전송 | WebSocket 구독·전송에 권한 확인이 없었음. 막은 뒤에도 `/sub/**` 같은 패턴 구독이나 `/sub`로 직접 전송하면 우회됐음 | 방 주인과 관리자만 구독·전송 허용, 정해진 주소 외에는 모두 거절 | 실제 WebSocket으로 접속해 우회 구독·전송이 막히고 정상 대화는 되는지 테스트 | [#7](https://github.com/ehdgn/devshop/pull/7), [#33](https://github.com/ehdgn/devshop/pull/33) |
| 판매자가 상품 설명에 넣은 스크립트가 구매자·관리자 화면에서 실행 | 편집기 HTML을 이스케이프 없이 출력 | 저장할 때 jsoup으로 서식 태그만 남김 | `<script>`, `onerror` 등이 제거되는지 테스트 | [#8](https://github.com/ehdgn/devshop/pull/8) |
| 이메일 인증 없이 아무 이메일로 가입 | "인증 완료" 표시가 브라우저에만 있었음 | 인증 결과를 서버 세션에 남겨 가입 때 확인, 5번 틀리면 번호 폐기 | 인증 없이 가입 요청 시 400 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 돈 없이 주문이 완료됨 | 테스트용 모의 결제가 모든 환경에서 열려 있었음. 막은 뒤에도 토스 승인 주소에 `method=MOCK`을 넣으면 우회됐음 | 설정으로 켠 개발 환경에서만 허용하고, 승인 주소는 토스 결제만 받음 | 모의 결제를 끈 환경에서 우회 주문을 재현한 뒤, 거절되고 재고가 그대로인지 확인 | [#24](https://github.com/ehdgn/devshop/pull/24), [#31](https://github.com/ehdgn/devshop/pull/31) |
| 이메일 인증번호가 서버 로그에 남음 | 메일 디버그 출력이 켜져 있어 본문이 통째로 찍힘 | 디버그 출력을 끔 | 인증 메일을 보낸 뒤 로그에 본문이 없는 것 확인 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 정지된 입점사의 상품이 계속 팔림 | 상품 목록·결제가 입점사 상태를 보지 않음 | 정지·승인 대기 입점사 상품은 숨기고 장바구니·결제에서 차단 | 정지 시 목록에서 사라지고 상세 404, 해제하면 복구 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 로그인된 화면만 있으면 비밀번호를 바꿀 수 있음 | 내 정보 수정이 현재 비밀번호를 묻지 않음 | 현재 비밀번호가 맞아야 저장 (비밀번호가 없는 카카오 회원은 제외) | 현재 비밀번호가 틀리면 바뀌지 않는지 테스트 | [#34](https://github.com/ehdgn/devshop/pull/34) |
| 비밀번호를 계속 넣어 보며 맞힐 수 있음 | 로그인 시도 횟수에 제한이 없음 | 연속 5번 틀리면 5분 잠금. 횟수는 DB에 저장하고, 동시 시도에도 정확히 세도록 회원 행을 잠금 | 5번 틀린 뒤에는 맞는 비밀번호도 거절되고, 동시에 시도해도 5번까지만 확인하는지 테스트 | [#34](https://github.com/ehdgn/devshop/pull/34) |
| 삭제된 회원이 계속 로그인돼 있음 | 세션에 남은 로그인 당시 정보만 봄 | 요청마다 회원이 있는지 DB에서 확인하고, 없으면 세션을 끊음 | 회원을 삭제한 뒤 요청하면 로그인이 풀리는지 테스트 | [#34](https://github.com/ehdgn/devshop/pull/34) |

</details>

<details>
<summary><b>설계·동시성</b> 13건</summary>

| 문제 | 원인 | 해결 | 확인 | PR |
|---|---|---|---|---|
| 상품 하나만 환불할 수 없고, DB와 결제사 기록이 맞지 않음 | 상품마다 결제가 한 건씩 생기는 구조 (결제사는 주문당 한 건) | **주문 → 주문 상품 → 결제 → 환불**로 분리, 주문 상품 단위 부분 취소 | 2개 중 1개 환불 시 남은 금액·재고 복구 확인 | [#2](https://github.com/ehdgn/devshop/pull/2) |
| 두 사람이 동시에 마지막 재고를 사면 재고가 음수 | 재고를 확인하지 않고 차감 | `UPDATE … WHERE stock >= 수량` 한 번으로 확인과 차감, **결제 승인 전에** 재고부터 확보 | 재고 3개에 20개 스레드가 동시에 차감해 3건만 성공, 재고 0 (H2 동시성 테스트, 조건을 빼면 실패하는 것까지 확인) | [#4](https://github.com/ehdgn/devshop/pull/4) |
| 결제 안내 메일이 느리면 결제 전체가 느려짐 | 재고 행 잠금을 잡은 트랜잭션 안에서 메일 발송 | 주문이 커밋된 뒤, 별도 스레드에서 발송 (커밋 뒤로만 옮겼을 때는 잠금은 풀려도 구매자가 여전히 기다렸음) | 메일 서버를 4초 늦췄을 때 결제 응답이 4.2초 → 0.03초 | [#24](https://github.com/ehdgn/devshop/pull/24), [#31](https://github.com/ehdgn/devshop/pull/31) |
| 판매자가 상품을 수정하면 그사이 팔린 수량이 되살아남 | 수정 화면을 열었을 때의 재고를 그대로 저장 | 바뀐 만큼만 `UPDATE … SET stock = stock + 차이`로 반영 | 수정 중에 3개가 팔려도 재고가 유지되는지 DB 테스트 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 결제사 승인을 기다리는 동안 같은 상품의 다른 결제가 줄을 서고, 승인 뒤 주문 저장이 실패하면 돈만 빠져나감 | 재고 차감(행 잠금), 결제사 HTTP 호출, 주문 저장이 한 트랜잭션 | 재고 확보(짧은 트랜잭션) → 승인(트랜잭션 밖) → 주문 저장으로 나누고, 저장 실패 시 결제 전액 취소 + 재고 복구. 같은 클래스 안의 `@Transactional` 호출은 프록시를 거치지 않아 `TransactionTemplate`으로 구간을 나눔 | 승인 실패·저장 실패·자동 취소 실패 단위 테스트 (보상 코드를 끄면 세 테스트가 실패하는 것까지 확인) | [#29](https://github.com/ehdgn/devshop/pull/29) |
| 환불·취소로 재고를 되돌릴 때 그사이 다른 결제의 차감을 덮어쓸 수 있음 | 상품을 읽어 더한 값을 그대로 저장 | 차감처럼 `UPDATE … SET stock = stock + n` 한 번으로 | 단위 테스트 | [#29](https://github.com/ehdgn/devshop/pull/29) |
| 주소만 봐서는 무슨 요청인지 알기 어려움 (`POST /owner/products/{id}/delete`, `GET /user/logout` 등 50여 개) | 동사를 주소에 넣고 모두 GET·POST로 처리 | 자원 중심 주소와 HTTP 메서드로 정리: 전체 수정은 PUT, 일부 변경은 PATCH, 삭제는 DELETE. HTML 폼은 숨은 `_method` 값 사용, 로그아웃은 POST로 | 모든 화면의 링크 162개 순회해 깨진 곳 0, 로그인 없이 보호 주소 32개 접근 시 모두 차단 | [#25](https://github.com/ehdgn/devshop/pull/25) |
| 환불 결과를 기다리는 동안 DB 트랜잭션이 열려 있고, 그사이 같은 상품이 또 환불되거나 구매 확정될 수 있음 | 결제사 HTTP 호출이 트랜잭션 안에 있고, 상태 확인과 변경이 따로 일어남 | `환불 처리 중` 상태를 조건부 UPDATE로 먼저 커밋 → 결제사 취소(트랜잭션 밖) → 결과 저장. 응답을 못 받으면 이미 환불됐을 수 있어 다시 환불하지 못하게 막아 둠 | 결제사 응답을 기다리는 중에 온 환불·구매 확정이 거절되고, 한 결제의 두 상품을 동시에 환불해도 금액이 맞는지 DB 테스트 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 주문·상품이 늘수록 쿼리도 늘어남 (N+1) | 연관 데이터(상품, 결제, 입점사, 회원 권한)를 한 건씩 따로 조회 | fetch join과 `@EntityGraph`로 함께 조회 | 쿼리 로그로 비교: 결제 화면(상품 6개) 17번 → 3번, 주문 목록 14번 → 3번 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 없는 방의 채팅 메시지가 저장될 수 있음 | 채팅방·메시지가 번호만 갖고 외래키가 없음 | 회원·채팅방과 연관관계로 바꿔 외래키 추가 | 없는 방 번호로 저장하면 DB가 거절하는지 테스트 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 가입 도중 실패하면 장바구니 없는 회원이 남아 장바구니 화면이 404 | 회원 저장과 장바구니 생성이 서로 다른 트랜잭션 | 일반·판매자·카카오 가입 모두 한 트랜잭션에서 함께 저장 | 장바구니 저장이 실패하면 회원도 남지 않는지 세 가지 가입을 DB 테스트 (예전 코드에서는 실패) | [#36](https://github.com/ehdgn/devshop/pull/36) |
| 테스트가 가끔 실패하고 CI에서 돌릴 수 없음 | 테스트가 공용 개발 MySQL과 비밀 키를 그대로 씀 | 테스트 전용 설정(H2, 가짜 키)을 만들고 GitHub Actions로 PR·푸시마다 실행 | 비밀 키 없이 테스트 통과, GitHub에서 CI 통과 | [#26](https://github.com/ehdgn/devshop/pull/26) |
| 운영 설정으로는 앱이 시작되지 않고, 기본 설정으로 실행하면 MySQL 테이블이 지워짐 | 운영 프로필에 메일·DB 설정이 없고, 기본 프로필이 테이블을 새로 만드는 `dev`였음 | 운영은 값을 환경 변수에서 읽고 테이블은 확인만 함(`ddl-auto: validate`), 기본은 메모리 DB를 쓰는 `local`로 변경 | 임시 MySQL 8.0에서 재시작해도 데이터가 남고, 테이블이나 DB 주소가 없으면 시작을 멈추는지 확인 | [#35](https://github.com/ehdgn/devshop/pull/35) |

</details>

<details>
<summary><b>기능 오류</b> 8건</summary>

| 문제 | 원인 | 해결 | PR |
|---|---|---|---|
| 내 정보 수정 후 로그인이 안 됨 | 암호화된 비밀번호를 입력칸에 채워 보내, 저장할 때 다시 암호화 | 암호화된 값을 입력칸에 채우지 않음. 이후 현재 비밀번호와 새 비밀번호 칸을 나누고, 새 비밀번호를 비우면 그대로 유지 | [#17](https://github.com/ehdgn/devshop/pull/17), [#34](https://github.com/ehdgn/devshop/pull/34) |
| 상품 수정 때마다 카테고리가 첫 번째로 바뀜 | 수정 화면이 저장된 카테고리를 선택해 두지 않음 | 저장된 값 선택 | [#18](https://github.com/ehdgn/devshop/pull/18) |
| 리뷰 별점 0점, 150자 넘는 내용이 저장됨 | 검증 그룹이 DTO 클래스만 가리켜 **기본 그룹 검사가 하나도 실행되지 않음** | 기본 검증으로 변경, `@Max` → `@Size` | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 이름이 빈 카테고리와 재고가 음수인 상품이 저장되고, 값을 빼고 보내면 500 오류 | 검사 규칙이 없거나, 있어도 컨트롤러에 `@Valid`가 없어 실행되지 않음 | 규칙을 채우고 `@Valid` 적용, 실패는 400으로 응답 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 오류 응답의 모양이 상황마다 다르고, 일부 오류는 로그에 남지 않음 | 오류 코드가 없고, 주소가 없거나 값이 빠진 요청은 스프링 기본 응답이 나감 | JSON 응답을 `{"error": {"code", "message", "details"}}` 하나로 통일, 코드는 enum 한 곳에서 관리, 빠진 예외 로그 추가 | [#31](https://github.com/ehdgn/devshop/pull/31) |
| 사지 않은 상품에 리뷰를 여러 번 작성 | 구매 여부·중복 확인 없음 | 구매(환불 제외)한 상품에만, 상품당 한 번 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 주문번호만 보면 주문 시각을 잘못 읽게 됨 (14시 37분 05초가 `1405`) | 날짜 형식에 '분'이 빠짐 (`yyyyMMddHHss`) | `yyyyMMddHHmmss`로 수정 | [#36](https://github.com/ehdgn/devshop/pull/36) |
| 주소에 `&`·따옴표가 있으면 `&amp;` 로 보이고 저장할 때마다 바뀜 | 저장된 값을 JS 문자열에 넣어 다시 채움 | 입력칸 `value` 속성으로 채움 | [#24](https://github.com/ehdgn/devshop/pull/24) |

</details>

<details>
<summary><b>성능</b> 5건</summary>

| 문제 | 해결 | PR |
|---|---|---|
| 상품 별점 분포를 쿼리 6번으로 계산 | `GROUP BY` 한 번으로 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 입점사 목록에서 입점사마다 상품 수 쿼리 | 입점사별 개수를 한 번에 집계 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 모든 화면에서 헤더 카테고리 메뉴를 DB에서 다시 읽음 | 캐시하고 카테고리가 바뀔 때만 비움 | [#24](https://github.com/ehdgn/devshop/pull/24) |
| 관리자 운영 현황 숫자를 목록 전체를 불러와 셈 | `count` 쿼리로 | [#23](https://github.com/ehdgn/devshop/pull/23) |
| 모든 화면에서 쓰지 않는 스크립트까지 불러옴 | 쓰는 곳이 없는 jQuery·Bootstrap JS는 삭제, 채팅용 스크립트는 상담 화면에서만 불러옴 | [#37](https://github.com/ehdgn/devshop/pull/37) |

</details>

## AI 활용 방식

개선 단계에서 AI(Claude Code)를 코드 점검과 수정에 함께 썼습니다.

- **AI가 한 일:** 코드 탐색, 문제 후보 찾기, 수정 코드와 테스트 작성, 화면 개편과 그림 제작
- **제가 한 일:** 무엇을 먼저 고칠지 정하기, 수정 범위와 기준 결정, PR 단위 나누기, 결과 확인과 머지 판단

**제가 내린 결정과 이유**

| 결정 | 고른 것 | 이유 |
|---|---|---|
| 고치는 순서 | 보안 → 설계 → 화면 | 돈과 계정이 걸린 문제가 남아 있으면 화면을 다듬어도 의미가 없어서 |
| 주소 정리 범위 | 주소와 HTTP 메서드만 정리 (JSON API 분리는 하지 않음) | 서버가 HTML을 그리는 구조라 API 분리는 사실상 프론트엔드를 다시 짜는 일. 이 프로젝트는 개선 기록이 목적이라 범위를 좁힘 |
| PUT과 PATCH 기준 | 화면에서 전체를 다시 저장하면 PUT, 한 부분만 바꾸면 PATCH, 같은 요청을 두 번 보내 결과가 달라지면(수량 +1) PATCH | PUT은 멱등해야 하지만 PATCH는 그렇지 않아도 됨(RFC 5789). 새 자원을 만드는 게 아니라 기존 자원 일부를 바꾸는 요청이라 POST 대신 PATCH |
| 배포 | 이 프로젝트는 배포하지 않음 | 이 저장소는 코드 개선 기록에 집중하고, 배포·운영은 처음부터 설계하는 새 프로젝트에서 보여 주기로 |
| 머지 | 열린 작업을 모두 합친 상태로 테스트·전체 화면 점검을 한 뒤 순서대로 머지 | 각각은 통과해도 합쳤을 때 깨지는 경우를 막으려고 |

- **검증 방식:** 모든 수정을 로컬에서 직접 실행해 확인하고, PR에 확인한 것과 확인하지 못한 것을 나눠 적었습니다. AI 결과를 그대로 믿지 않은 사례:
  - **테스트가 진짜 버그를 잡는지 확인:** AI가 쓴 로그인 테스트가 통과해도, 비밀번호 검증 코드를 일부러 꺼서 테스트가 실패하는지 본 뒤 되돌렸습니다. 결제 보상 처리 테스트도 같은 방식으로 확인했습니다.
  - **수정의 부작용을 테스트로 발견:** 판매 불가 상품의 결제를 막는 로직을 넣자, 기존 결제 테스트의 가짜 상품이 기본값으로 '판매 불가'를 돌려줘 정상 결제 테스트가 실패했습니다. 원인을 확인해 기본값을 고치고, 차단되는 경우를 검증하는 테스트를 따로 추가했습니다.
  - **좁았던 수정을 다시 검토:** 결제 메일을 트랜잭션 밖으로 뺀 수정을 다시 읽다가, 더 느린 결제사 승인 호출이 아직 재고 잠금 안에 있는 것을 찾았습니다. 트랜잭션을 나누는 방식(지금 구조)과 결제 대기 주문 방식을 비교해 고쳤습니다.

## 돌아보며

**다시 한다면**
- 기능 개발 전에 "누가 이 데이터를 바꿀 수 있는가"를 표로 먼저 정하겠습니다.
- PR 리뷰와 CI(자동 테스트)를 첫 주에 갖추겠습니다.
- 결제처럼 돈이 오가는 흐름은 실패 시나리오(승인 후 저장 실패, 동시 결제)부터 테스트로 쓰겠습니다.

**남은 한계**
- 배포하지 않았습니다. 카카오 로그인 콜백 주소가 `localhost:8080`으로 고정돼 있습니다.
- 결제 보상 처리는 서버가 살아 있을 때만 동작합니다. 승인 직후 서버가 죽는 경우는 막지 못합니다. 승인 응답이 시간 초과되면 취소를 한 번 요청하지만, 그 취소까지 실패하면 사람이 확인해야 합니다. 결제 대기(PENDING) 주문을 먼저 만들고 결제사에 결제 상태를 조회해 맞춰 보는 작업(대사)이 다음 단계입니다.
- 결제사 응답을 받지 못한 환불은 `환불 처리 중`으로 남고, 결제사 기록을 조회해 자동으로 맞추는 기능은 없습니다. 사람이 확인해야 합니다.
- 로그인 세션이 서버 메모리에 있어, 서버를 여러 대로 늘리려면 Redis 같은 공용 저장소로 옮겨야 합니다.
- 토스 실결제와 실제 인증 메일 수신은 확인하지 못했습니다 (모의 결제·로컬 확인만).
- 서버가 HTML을 그리는 구조라, JSON으로 주고받는 REST API는 아닙니다. 주소와 HTTP 메서드만 자원 중심으로 정리했습니다.

## 실행 방법

**필요한 것:** JDK 17

**1. 외부 연동 설정 파일 만들기**

키 값은 저장소에 올리지 않습니다. `shopping/src/main/resources/application-secret.yml`을 만들고, 값은 환경 변수에서 읽게 합니다.

```yaml
oauth:
  kakao:
    client-id: ${KAKAO_CLIENT_ID}
    client-secret: ${KAKAO_SECRET}
payment:
  toss:
    secret-key: ${TOSS_SECRET}
    client-key: ${TOSS_CLIENT}
    base-url: ${TOSS_BASE_URL}
address:
  juso:
    key: ${JUSO_KEY}
```

**2. 환경 변수 넣기**

`KAKAO_CLIENT_ID`, `KAKAO_SECRET`, `TOSS_CLIENT`, `TOSS_SECRET`, `TOSS_BASE_URL`, `JUSO_KEY`, `MAIL_PASSWORD`, `FILE_UPLOAD_PATH`(이미지 저장 폴더)

값이 하나라도 비어 있으면 앱이 시작되지 않습니다. 실제 키가 없으면 아무 값이나 넣어도 시작되고, 그 기능(결제·카카오 로그인·주소 검색·메일)만 동작하지 않습니다. MySQL을 쓰는 `dev` 프로필은 `DB_USERNAME`, `DB_PASSWORD`도 필요합니다.

**3. 실행**

```bash
cd shopping
./gradlew bootRun --args='--spring.profiles.active=local,secret'
```

- `local` 프로필은 메모리 DB(H2)를 쓰고, 시작할 때 `db/data.sql`로 데모 데이터를 넣습니다. 모의 결제(돈 없이 주문 완료)는 `local`·`dev` 프로필에서만 켜집니다.
- 접속: http://localhost:8080

**MySQL로 실행할 때**

- 개발: `dev,secret` 프로필. `localhost:3306`의 `shopping` DB를 쓰고, **켤 때마다 테이블을 지우고 새로 만듭니다.**
- 운영: `prod,secret` 프로필. 위 환경 변수에 더해 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_ALLOWED_ORIGINS`(상담 채팅을 허용할 사이트 주소)가 필요합니다. 데모 데이터와 모의 결제는 없습니다.
- 운영은 테이블을 확인만 하므로, 첫 실행과 테이블·열을 추가했을 때만 `SPRING_JPA_HIBERNATE_DDL_AUTO=update`를 넣어 한 번 실행합니다. 관리자 권한은 가입한 뒤 DB에서 직접 줘야 합니다.

**데모 계정** (`local`·`dev`, 비밀번호는 모두 `12341234`)

| 아이디 | 역할 |
|---|---|
| user01 | 관리자 |
| user02 | 입점사 |
| user03 | 일반 회원 |
| user04 | 입점사 |

**테스트**

```bash
cd shopping
./gradlew test
```

테스트는 전용 설정(`src/test/resources/application-test.yml`: H2, 가짜 키)을 써서 위 설정 파일이나 환경 변수 없이도 돌아갑니다. GitHub Actions도 같은 방식으로 PR·푸시마다 실행합니다.

## 프로젝트 구조

```
shopping/src/main/java/org/example/shopping/
├── _core/        공통: 설정, 예외 처리, 인터셉터(로그인·판매자·관리자), 유틸
├── cart/         장바구니          ├── order/      주문
├── cartItem/     장바구니 상품     ├── orderItem/  주문 상품 (환불·구매 확정 단위)
├── payment/      결제·환불, 결제사 연동(PaymentGateway: 토스·모의)
├── product/      상품              ├── category/   카테고리 (2단계)
├── review/       리뷰              ├── chat/       1:1 상담 (WebSocket)
└── users/        회원·입점사·관리자, 카카오 로그인, 이메일 인증
```
