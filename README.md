# 모찌캠 (MochiCam) 🍡

실시간 카메라 필터 앱 — Kotlin + Jetpack Compose + CameraX + AGSL(RuntimeShader).

## 기능 (MVP)
- 실시간 카메라 미리보기에 필터가 **실시간**으로 적용됨 (RenderEffect + AGSL 셰이더)
- 감성 필터 **49종** + 카테고리 탭(전체·인기·자연·필름·무드·시네마·뷰티) — Ulike/SODA 스타일로 분류
  - 자연: 오리지널, 퓨어, 내추럴 글로우, 데일리, 화사, 생기, 클린 화이트, 여름 청량
  - 뷰티: 벨, 00s 글로우, 물광, 콜라겐, 드림 글로우, 소프트 뷰티, 뷰티 글로우, 모찌 핑크/밀크/피치, 우유, 시럽, K-POP
  - 무드: 무드, 골든아워, 선셋, 따뜻한 햇살, 카페 라떼, 로즈, 라벤더, 포레스트, 파스텔, 쿨 블루, 겨울 감성, 시트러스, 시티팝
  - 필름: 필름 400, 일본 필름, 빈티지, 폴라로이드, 페이드 필름, 레트로 70s, 클래식 흑백, 세피아
  - 시네마: 시네마틱 틸/오렌지, 시네마 블루, 느와르, 미드나잇, 네온 나이트, Y2K
- 설정 패널(SharedPreferences 저장): 뷰티 보정(피부 보정·피부 광채·생기 웜톤), 사진 비율(원본·1:1·3:4·9:16 — **미리보기 프레이밍에도 실시간 반영**), 격자(3×3), 셀피 좌우 반전 저장, 워터마크, **고화질 저장(최대 4K)**
- 필터 강도 슬라이더 (0~100%) — 전체 필터에 1.22x 펀치 + 매 변경마다 셰이더를 새로 적용해 강도 변화가 확실히 보임
- 필터 칩에 **고정 샘플 사진(사용자 사진)**로 각 필터 느낌 미리보기 (`res/drawable-nodpi/filter_sample.jpg`)
- 핀치 줌 (확대/축소) + **초광각 0.5x** 전환 (기기에 초광각 렌즈가 있을 때) + 줌 배율 표시
- 뷰티 패널 (SODA 스타일, ML Kit 얼굴 인식 기반)
  - 피부: 매끈하게 / 광채 / 생기 (웜톤)
  - 얼굴: 얼굴 축소 / 눈 크기
  - 메이크업: 립 틴트(색 4종) / 블러셔 / 아이섀도
  - 얼굴이 화면에 잡혀야 얼굴·메이크업 항목이 적용됨 (Google Play services 필요)
- 인기 탭이 기본 — Ulike/SODA 유료 필터 느낌의 인기 필터 12종만 바로 노출
- 전/후면 전환, 손전등(토치) 토글
- 사진 촬영 → 필터 적용 → `Pictures/MochiCam`에 JPEG 저장 (MediaStore, 별도 저장 권한 불필요)
- 필터는 미리보기와 저장 사진에 **동일한 AGSL 셰이더** 사용 (미리보기 = PreviewView RenderEffect, 저장 = RenderNode + HardwareRenderer)

## 요구 사항
- Android 13 (API 33) 이상 — AGSL RuntimeShader 사용
- 카메라 권한

## APK 받기 (GitHub Actions)
1. 이 저장소의 **Actions** 탭 → `Build MochiCam APK` 워크플로 확인
2. 최신 성공 실행을 열고 아래 **Artifacts**에서 `MochiCam-debug-apk` 다운로드
3. 압축을 풀면 `app-debug.apk` — 폰에서 "출처를 알 수 없는 앱 설치" 허용 후 설치

## 직접 빌드
```bash
gradle :app:assembleDebug
# 결과: app/build/outputs/apk/debug/app-debug.apk
```
(JDK 17, Android SDK 35, Gradle 8.10.2)

## 구조
- `app/src/main/java/com/mochicam/app/filters/Filters.kt` — 필터 프리셋 36종 파라미터
- `app/src/main/java/com/mochicam/app/filters/FilterShader.kt` — AGSL 셰이더 + 미리보기/저장 렌더링
- `app/src/main/java/com/mochicam/app/ui/MochiCamScreen.kt` — 카메라 UI/촬영/저장
- `app/src/main/java/com/mochicam/app/ui/Theme.kt` — 모찌 테마
- `app/src/main/java/com/mochicam/app/util/PhotoSaver.kt` — MediaStore 저장

## 크레딧
- 필터 썸네일 샘플 사진: 사용자 제공 사진
