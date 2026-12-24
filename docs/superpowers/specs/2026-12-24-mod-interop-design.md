# 다른 모드 연동 1단계 (무기 분류표 · 버프 스킬 · 팀)

사용자 결정 (2026-12-24): 다른 모드의 무기·동작·태그·버프를 적극 활용하고, 호환·최적화·멀티의 방향을 열어 둔다. 1단계 승인.

## 원칙
- **ID로 부른다.** 설치된 모드의 동작·버프·태그·아이템을 ID로 참조하고, 파일은 복사하지 않는다. 모드가 없으면 그 항목만 건너뛴다.
- 저장소가 공개 상태라 파일 복사는 재배포가 된다. 코드 인용은 MIT처럼 허용된 것만 출처와 라이선스를 적고 쓴다. Epic Fight 코드는 GPL-3.0, 동작·그림은 All Rights Reserved이고, Weapons of Miracles·EF-Extra·Epic Knights도 All Rights Reserved다.

## 검토한 방식
| 방식 | 장단점 | 결정 |
|---|---|---|
| A. JSON으로 ID 연결 | 모드가 바뀌어도 줄만 고침 | **선택** |
| B. 모드마다 전용 코드 | 깊은 연동, 업데이트에 약함 | FTB Teams 팀 확인에만 |
| C. 우리 모드에 복사 | 라이선스 문제 | 제외 |

## 만드는 것
1. **무기 분류표** `data/goddessrpg/weapon_fields/*.json` (이름순으로 읽어 합침). 항목은 `sword`(Epic Fight 무기 종류), `#모드:태그`, `모드:아이템`. 우선순위는 아이템 > 태그 > 종류.
   - `fields`: 숙련 분야. `none`은 숙련도 없음.
   - `groups`: 패시브의 `requires`에 쓰는 무기 묶음 (예: `sword`).
   - 아이템·태그로 찾은 결과는 기억해 두고, `/reload`와 태그 갱신 때 비운다.
2. **버프 스킬** 효과 종류 `mob_effect`: `effect`(ID), `duration_sec`, `amplifier`(0부터), `target`, `radius`.
   - `self` 나 / `allies` 나와 반경 안 아군 / `enemies` 반경 안 적 / `hit` 이 스킬 동작으로 맞힌 적(`damage_mult` 사용 가능)
   - 버프를 주는 모드가 없으면 시전을 거절하고 비용과 재사용 대기를 쓰지 않는다.
3. **팀**: FTB Teams가 있으면 그 팀, 없으면 마인크래프트 기본 팀. 판정은 서버에서만 한다.
4. **검사**: 서버 시작 때와 `/goddessrpg check`가 없는 동작·버프·아이템 ID, 분류되지 않은 무기 종류를 알려 준다. 실제 모드를 넣은 시험은 `./gradlew runGameTestServer -PpackMods`.

## 하지 않는 일
새 스킬과 수치, 모드별 고유 능력 연동, 팀원 간 피해 규칙.
