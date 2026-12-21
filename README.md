# 모찌캠 (MochiCam) 🍡

실시간 카메라 필터 앱 — Kotlin + Jetpack Compose + CameraX + AGSL(RuntimeShader).

## 기능 (MVP)
- 실시간 카메라 미리보기에 필터가 **실시간**으로 적용됨 (RenderEffect + AGSL 셰이더)
- 감성 필터 **36종**: 오리지널, 내추럴 글로우, 필름 400, 빈티지, 클래식 흑백, 느와르, 세피아, 따뜻한 햇살, 골든아워, 쿨 블루, 시네마틱 틸/오렌지, 시네마 블루, 파스텔, 페이드 필름, 일본 필름, 여름 청량, 겨울 감성, 카페 라떼, 로즈, 라벤더, 포레스트, 레트로 70s, 폴라로이드, 네온 나이트, 드림 글로우, 소프트 뷰티, 뷰티 글로우, 모찌 핑크/밀크/피치, 시트러스, 미드나잇, 선셋, 클린 화이트
- 필터 강도 슬라이더 (0~100%) — 전체 필터에 1.22x 펀치 + 매 변경마다 셰이더를 새로 적용해 강도 변화가 확실히 보임
- 필터 칩에 **고정 모찌떡 사진 썸네일**로 각 필터의 느낌을 미리 보여줌 (`res/drawable-nodpi/mochi_sample.jpg`)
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
- 필터 썸네일 샘플 사진: Wikimedia Commons `Mochi Ice Cream.jpg` (Public domain)
