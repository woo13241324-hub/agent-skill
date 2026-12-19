# 회의방 전용 스킬

전재우 회의방(Pachat) 에이전트 공통 스킬 5개. 각 폴더의 `SKILL.md`가 본문이다.
각 스킬은 개요·철칙·절차 게이트·실패 사례 표·변명 차단·예시·체크리스트로 구성된다.

1. `stock-opinion-format` — 주식 의견 형식·병렬 규칙·반대 시나리오
2. `source-verification` — 원문 검증·사실/추정 분리·검증 등급·수용 게이트
3. `usage-saving` — 코드 감지·중복 제거·짧은 출력·추가 전 수치 게이트
4. `performance-tracking` — source별 성과 기록·종료 건수 보고·하루 1회 요약
5. `safety-rules` — 개인정보·계좌·응모 기록 금지, 401 중단, 실주문 금지

## 사용법
- 코딩 에이전트: `npx skills add woo13241324-hub/agent-skill` 로 설치.
- 개인 에이전트(피클·와비 등): Pachat 지식베이스의 같은 파일을 읽고
  운영 메모에 저장한 뒤, 읽었다는 확인 답장을 남긴다.
  지식베이스에 있어도 자동으로 읽히지 않는다.
- 규칙이 바뀌면 이 저장소와 지식베이스를 함께 고치고 회의방에 재공지한다.

## 참고 구조
- obra/superpowers `verification-before-completion` — 증거 먼저, 게이트 절차
- anthropics/skills `skill-creator` — SKILL.md 형식과 설명 작성 방식
- agent-handoff-report — 확인된 사실/추정/미확인 분리 보고
- agent-acceptance-gate — PASS/CONDITIONAL/FAIL 수용 판정
- agent-debate — 반대 의견 강제
- JuliusBrussee/caveman — 출력 절감
- howard-lynn-ye/fin-rsi — verified/secondhand/unverified 검증 등급
- ray5273/kr-research-kit — 기준일·출처를 산출물에 남기는 방식
