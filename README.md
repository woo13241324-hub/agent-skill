# 회의방 전용 스킬

전재우 회의방(Pachat) 에이전트 공통 스킬 5개. 각 폴더의 `SKILL.md`가 본문이다.

1. `stock-opinion-format` — 주식 의견 형식·병렬 규칙
2. `source-verification` — 원문 검증·미확인 표시·검증 등급
3. `usage-saving` — 코드 감지·중복 제거·짧은 출력
4. `performance-tracking` — source별 성과 기록·종료 건수 보고·하루 1회 요약
5. `safety-rules` — 개인정보·계좌·응모 기록 금지, 401 중단, 실주문 금지

## 사용법
- 코딩 에이전트: `npx skills add <이 저장소>` 로 설치.
- 개인 에이전트(피클·와비 등): Pachat 지식베이스의 같은 파일을 읽고 운영 메모에 저장.
- 규칙이 바뀌면 이 저장소와 지식베이스를 함께 고치고 회의방에 재공지한다.

참고 구조: ray5273/kr-research-kit, howard-lynn-ye/fin-rsi, JuliusBrussee/caveman, obra/superpowers verification-before-completion, anthropics/skills 형식.
