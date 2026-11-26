# SmartCam: AI 자동 세팅 카메라 (v0.2)

> 바로 설치: [`apk/SmartCam-v0.2.apk`](apk/SmartCam-v0.2.apk) · 변경 내역과 개선 계획: [IMPROVEMENTS.md](IMPROVEMENTS.md)

Gemini가 장면을 보고 촬영 세팅을 자동으로 맞추고, 찍은 사진의 색감 보정값을 추천해 주는 안드로이드 카메라 앱입니다.

## 기능
1. **AI 분석 버튼**: 현재 프리뷰를 Gemini로 보내 장면(인물/음식/풍경/야경/역광 등)을 판별하고
   - 노출 보정(EV), 화이트밸런스, 플래시를 **카메라에 자동 적용**
   - 이 장면에 맞는 구도 팁을 최대 3개 표시
2. **화면 가이드**: 추천 위치 테두리(노란색), 현재 피사체(흰 점선), 이동 화살표, 사람이면 추천 포즈 선 인형 + 3분할 격자
3. **촬영 기능**: 핀치 줌 + 0.5×~10× 프리셋, AI 추천 줌, 탭 초점, 전/후면 전환, 플래시(AI/자동/켬/끔), 타이머 3·10초, 격자
4. **촬영 후 AI 색감 보정**: 촬영 직후 밝기·대비·채도·색온도 추천값이 자동 적용되고, 슬라이더로 미세 조정 가능
   - 사진을 길게 누르면 원본과 비교
   - 저장 위치: 갤러리 `Pictures/SmartCam`

## 실행 방법
1. Android Studio에서 `SmartCam` 폴더 열기 (Gradle Sync 자동 진행)
2. 실기기 연결 후 Run (에뮬레이터 카메라로는 분석 품질이 떨어집니다)
3. 앱을 처음 켜면 **설정 화면**이 나옵니다 → Gemini API 키 입력 후 저장
   - 키 발급: https://aistudio.google.com/apikey
   - 이후에는 촬영 화면 좌측 상단 **설정** 버튼으로 키·모델·내 사진 취향 변경 가능
   - (선택) 개발자용: `local.properties`에 `GEMINI_API_KEY=` 를 넣으면 기본값으로 사용됨

요구사항: Android 10(API 29) 이상, JDK 17

## 구조
```
ai/GeminiClient.kt       Gemini REST 호출 (이미지 → JSON, responseSchema, 모델 목록, 연결 테스트)
ai/GeminiParser.kt       응답 파싱·오류 분류 (단위 테스트: app/src/test)
ai/Schemas.kt            응답 JSON 스키마
ai/Prompts.kt            장면 분석 / 색감 보정 프롬프트  ← 결과가 마음에 안 들면 여기를 수정
camera/CameraSettings.kt 분석 결과를 CameraX(노출·WB·플래시)에 적용
edit/ColorAdjust.kt      컬러 매트릭스 보정 + 갤러리 저장
ui/CameraScreen.kt       촬영 화면
ui/EditScreen.kt         보정 화면
ui/SettingsScreen.kt     앱 내 설정 (API 키, 모델, 사진 취향)
settings/AppSettings.kt  설정 저장 (휴대폰 내부)
settings/SecureKeyStore.kt API 키 Keystore 암호화
ui/CamViewModel.kt       상태 관리
```

## 다음 단계 아이디어
- 실시간 구도 가이드 (ML Kit 온디바이스: 피사체 위치, 수평계)
- 수동 ISO·셔터스피드 (Camera2 수동 노출)
- 일정 간격 자동 분석 모드
- 필터 프리셋 저장
