# 모찌 게임 이미지

내장 `image_gen` 도구로 기존 E01 이모티콘을 참조해 제작했다. 생성 원본은 편집하지 않고 프로젝트에 복사했다.

- 이미지: `src/kr/ac/moyeotalk/client/art/game/mochi-game-atlas.png`
- 원본: `/Users/gimjeonghwan/.codex/generated_images/01a25e28-ebe2-7442-b590-90a21f469958/exec-4ac6d3ad-a91c-4233-a8b0-f7fc08b41139.png`
- 옵션: `transparent_background: true`
- 1행: 바위 / 보 / 가위
- 2행: 왼쪽 옆모습 / 왼쪽 45도 / 정면
- 3행: 오른쪽 45도 / 오른쪽 옆모습 / 정면 대기

게임은 이미지를 최초 1회 읽고 각 칸의 캐릭터 크기와 발 위치를 맞춰 메모리에 캐시한다. 참참참은 정면에서 중간 방향을 거쳐 옆모습을 보여준 뒤 다음 라운드 전에 정면으로 돌아온다. 몸 전체를 기울이는 회전은 사용하지 않는다. 움직임 줄이기 설정에서는 최종 방향을 바로 표시한다. 상대 선택은 서버가 결과를 보낼 때까지 정면 대기 이미지로 숨긴다.

## 최종 프롬프트

```text
Use case: stylized-concept. Create a production game sprite atlas using the attached blue mochi character as the identity reference. Exactly 3 columns by 3 rows of equally sized square cells, on one square transparent canvas. Nine separate full-body sprites, centered at the EXACT SAME scale and baseline in each cell, 15 percent empty margin inside every cell, no overlapping cell edges. Keep the same rounded sky-blue mochi silhouette, tiny feet, stubby blue arms, rosy cheeks, soft 3D toy material and gentle studio lighting. Use open shiny black eyes and a small cheerful mouth. No clothing, hearts, crowns, props, ground, shadows outside character, grid lines, labels, letters or watermark. Every pose is upright; NEVER tilt the whole body. Row 1, column 1: rock-paper-scissors ROCK gesture, one large BLUE hand as a closed fist held forward, all fingers folded. Row 1, column 2: PAPER gesture, one large BLUE open palm with five short rounded fingers clearly spread held forward. Row 1, column 3: SCISSORS gesture, one large BLUE hand with exactly two extended fingers in a V, remaining fingers folded. Row 2, column 1: head/face turned fully toward SCREEN LEFT (90 degree left profile), arms relaxed, feet facing front. Row 2, column 2: head/face turned halfway toward SCREEN LEFT (45 degree left three-quarter view), arms relaxed, feet facing front. Row 2, column 3: head/face straight FRONT view, arms relaxed, feet facing front. Row 3, column 1: head/face turned halfway toward SCREEN RIGHT (45 degree right three-quarter view), arms relaxed, feet facing front. Row 3, column 2: head/face turned fully toward SCREEN RIGHT (90 degree right profile), arms relaxed, feet facing front. Row 3, column 3: straight FRONT idle view, arms relaxed. The five directional head poses must make a coherent yaw-turn animation with stable feet/body position, not a rotated flat image. Truly transparent alpha background in every empty area. Keep generous uniform padding so code can slice precisely at thirds.
```
