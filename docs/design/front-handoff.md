# 프론트(모델·그림·화면) 작업 안내

데이터와 로직은 Claude가, 모델·그림·화면은 다른 AI가 맡는다 (2026-12-24 사용자 결정). 아래 파일은 **자바를 고치지 않고** 바꿀 수 있다.
모두 `mod/src/main/resources/assets/goddessrpg/` 아래에 있다. 모델 이름 `item/x`는 `models/item/x.json`이다.

## 1. 지금 필요한 것: 밸런스형 시작 장비

| 파일 | 쓰이는 곳 | 지금 상태 |
|---|---|---|
| `models/item/training_sword_3d.json` | 검: 손, 땅, 액자 | 임시 (바닐라 철검) |
| `models/item/training_sword_icon.json` | 검: 인벤토리 | 임시 (바닐라 철검) |
| `models/item/training_shield_3d.json` | 방패: 손, 땅, 액자 | 임시 (판자·철 큐브) |
| `models/item/training_shield_3d_blocking.json` | 방패를 들어 막는 동안. `display` 값만 다름 | 임시 |
| `models/item/training_shield_icon.json` | 방패: 인벤토리 | 임시 (바닐라 빈 칸 그림) |
| `item_skins/training_shield.json` | Epic Fight 전투 중 방패 위치·회전 | EF 바닐라 방패 값 |
| `textures/item/*.png` | 위 모델이 쓸 그림 | 새로 만들기 |

`training_sword.json`, `training_shield.json`, `training_shield_blocking.json`은 위 파일을 이어 주는 연결 파일이다. **고치지 않는다.**

### 규칙
- 3D 모델은 바닐라 큐브 모델(`elements`) 형식. OBJ·GeckoLib는 쓰지 않는다.
  - 좌표는 -16~32, 회전은 한 축만 -45/-22.5/0/22.5/45도.
- 아이콘은 16×16 PNG, 투명 배경, `"parent": "minecraft:item/generated"` + `layer0`.
- 텍스처 이름은 `goddessrpg:item/<이름>` → `textures/item/<이름>.png`. 영어 소문자와 밑줄만.
- `display`는 `thirdperson_*`, `firstperson_*`, `ground`, `fixed`를 채운다. 인벤토리(`gui`)는 아이콘 파일이 맡는다.
- 방향성은 "재미있는 판타지"(설계서 5.9). 특정 게임의 무기 모양을 옮기지 않는다.

### 확인
```bash
cd mod && ./gradlew test --tests '*LangAndAssetsTest'
```
부모 모델과 텍스처가 빠지면 실패한다. 손에 든 위치와 크기는 게임에서 눈으로 확인해야 한다.

## 2. 화면에서 읽을 수 있는 값 (클라이언트)

| 값 | 읽는 법 |
|---|---|
| 직업군·숙련도·경험치·스킬·슬롯 | `RpgAttachments.get(player)` |
| 마력 / 최대 마력 | `player.getData(ManaAttachment.MANA)` / `ClientSync.manaMax()` |
| 남은 쿨타임 | `ClientSkillState.remainingFraction(id)`, `remainingTicks(id)` |
| 스킬 정의·고서 | `ClientTomeData` |

- 매 프레임 다시 읽는다. 값을 따로 보관해 두면 갱신을 놓친다.
- 서버 변경은 틱 끝에 모아서 온다. 요청한 직후 같은 틱에는 아직 옛 값이다.
- 화면에서 `setData`로 값을 바꾸지 않는다. 바꾸는 요청은 `SkillPayloads.SlotSetPayload`, `CastRequestPayload`, `CreationPayloads.SubmitCreationPayload`만 쓴다. 서버가 다시 검사한다.
- 화면 코드 위치: `skill/client/`, `tome/client/`, `creation/client/`.

## 3. 새 하위 유형의 시작 장비

`data/goddessrpg/subtypes/<유형>.json`:
```json
"starter_kit": [
  {"item": "goddessrpg:training_sword"},
  {"item": "goddessrpg:training_shield", "offhand": true}
]
```
`count`(기본 1)도 쓸 수 있다. 없는 아이템 ID는 로그에 오류를 남기고 건너뛴다.
