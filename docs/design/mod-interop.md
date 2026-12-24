# 다른 모드 연동 데이터 쓰는 법

자바를 고치지 않고 JSON만으로 다른 모드의 무기·동작·버프를 쓴다. 배경과 결정은 [설계서](../superpowers/specs/2026-12-24-mod-interop-design.md).
경로는 `mod/src/main/resources/` 기준이다.

## 무기를 숙련 분야에 연결
`data/goddessrpg/weapon_fields/<이름>.json`. 모드마다 파일 하나를 권한다.
```json
{
  "fields": {
    "sword": ["antitheus", "#some_mod:blades", "some_mod:odd_sword"],
    "none": ["some_mod:toy_sword"]
  },
  "groups": {"sword": ["#some_mod:blades"]}
}
```
- 항목: `이름`은 Epic Fight 무기 종류, `#모드:태그`는 아이템 태그, `모드:아이템`은 아이템 하나. 아이템 > 태그 > 종류 순으로 이긴다.
- 분야: `sword`, `defense`, `archery`, `elemental`, `summoning`, `relic`, `none`(숙련도 없음).
- `groups`의 이름은 패시브 스킬의 `requires`에 쓴다.
- Epic Fight는 맨손과 모르는 아이템을 모두 `fist`로 본다. 지금 `fist`는 검술이라 막대기로 때려도 검술이 오른다.

## 스킬에 다른 모드의 동작과 버프 쓰기
`data/goddessrpg/skills/<이름>.json`에서:
```json
"animation": "epicfightx:biped/combat/sword_dash",
"effect": {"type": "mob_effect", "effect": "simplyswords:resilience",
           "duration_sec": 8, "amplifier": 0, "target": "allies", "radius": 8}
```
- `target`: `self` 나 / `allies` 나와 주변 아군 / `enemies` 주변의 적 / `hit` 이 동작으로 맞힌 적(`damage_mult` 사용 가능)
- `amplifier` 0이 I단계다. `radius` 기본값은 8칸.
- 버프를 주는 모드가 없으면 스킬이 나가지 않고 비용도 들지 않는다.
- 아군은 FTB Teams 팀이다. 그 모드가 없으면 마인크래프트 기본 팀(`/team`)을 쓴다.

## 확인
- 게임: `/goddessrpg check` (관리자). 서버를 켤 때도 로그에 `Interop:`으로 남는다.
- 실제 모드를 넣은 시험:
```bash
cd mod && ./gradlew runGameTestServer -PpackMods
```

## 인용 규칙
저장소가 공개 상태다. **다른 모드의 파일(동작·모델·그림·소리)을 복사해 넣지 않는다.** ID로 부르는 것만 한다. 코드는 MIT처럼 허용된 것만 출처와 라이선스를 적고 가져온다.
