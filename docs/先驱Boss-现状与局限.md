# 堕落的暮色先驱（Twilight Harbinger）— 现状与局限

> 2026-11-28 停手时的真实状态。**"已完成"指代码落地且构建通过，不代表实机验证过**；
> 所有观感类结论都没有人看过画面（我无法操作游戏、也无法截图）。

## 一、已完成（可构建、已装实例）

- 版本：`lensouls-1.8.205.jar`（实例 mods 内只此一个 lensouls jar）
- 代码：`src/main/java/com/plumejade/lensouls/harbinger/`（34 个类）
- 资源：`assets/lensouls/{geo,animations,textures}/entity/twilight_harbinger.*`、`assets/lensouls/sounds/harbinger/*.ogg`
- 召唤：`/summon lensouls:twilight_harbinger`

| 系统 | 状态 |
|---|---|
| 四阶段 / 锁血 75-50-25 / 无敌演出 35-45-50t | 已实现 |
| 同步字段（阶段/武器/招式 id/tick/刀光/抓取/架势） | 已实现 |
| HitboxHelper（扇形 / 有向盒 / 环形 / 射线走廊） | 已实现 |
| GrabController（5 姿势 + 三段防卡死 + 释放补发解锁包） | 已实现 |
| 招式时间轴：转阶段 3 + P1 9 + P2 5 + P3 7 + P4 5 | 已实现（按节拍写，未实机调） |
| 辅助实体 7 种（全无损地形，零 setBlock/destroyBlock） | 已实现 |
| Photon 2 特效（代码构造 emitter，无 .fx 资产） | 已实现，**未实机确认可见性** |
| 阶段 BGM 4 首 + 终焉高原地物曲 | 已实现（地物曲按群系判定） |
| 刀光 | 自绘三角带（读剑骨世界坐标），**不是 Photon trail** |
| 音效 19 个（Mixkit/Freesound 素材 + 响度归一） | 已实现，**用户判听感差不满意，已搁置** |

## 二、核心局限（这是"需要换模型"的根因）

### 1. 骨架是刚体方块 ⇒ 做不到真弯曲

- GeckoLib 4 的模型是**每个 cube 只属于一个骨骼**，肘/膝只能"折角"，不存在顶点级混合。
- 现在把肢体切成两段（23 骨骼 / 33 cube，含 Layer 层），只是"两根硬棍子"，接缝永远有台阶。
- **Epic Fight 的真弯曲来源**：连续网格 + 每顶点骨骼权重（LBS）。其实现就在
  `参考项目的源码/[史诗战斗]epicfight-1.21.1/src/main/java/yesman/epicfight/api/client/model/SkinnedMesh.java`（14KB，`weights/vcounts/vindices/maxJointCount` 三件套 + ComputeShader 蒙皮）。
- 我方已写但**未完成、未启用**的移植草稿：`.tmp/reference/HarbingerSkinnedLayer-withheld.java`
  （思路：把 cube 面拆成顶点 → 按"到关节平面距离"生成两骨权重 → 每帧用
  `GeoBone.getModelSpaceMatrix()` 做 CPU 蒙皮）。它**没编译通过就被撤下**，别当可用代码。
- 结论：要让观感达到 EF 级别，应当**换一个带蒙皮权重的模型资产**（Blender 导出网格 + 权重），
  而不是继续在方块模型上打补丁。

### 2. 动画质量

- 44 条动画里，**只有 `idle_p1` 的首帧是用户手调的**（`arm_l_upper [-54.86,-58.08,-45.62]`、
  `sword_root [67.67,48.64,-237.63]`，已铺满该条动画）；其余 43 条是我脚本生成的。
- 剑朝向的欧拉角我一度靠渲图猜，结论反复（`sword_root` 的真实合成序经用上述手调值反标定为
  **ZYX**，但当时只验证了单一姿势）。**不要相信文档里的角度表，一律以 Blockbench 里所见为准。**
- 生成器 `.tmp/gen_anims_v2.mjs` 现已只写 `.tmp/gen/` 草稿，**不会覆盖资源文件**。

### 3. 刀光

- 现状：`HarbingerRenderer` 每帧读 `sword_base_locator` / `sword_tip_locator` 的
  `getWorldPosition()`，位移 > 0.04 格才追加样本（最多 14 个），由 `HarbingerVfx.drawTrail`
  用 `POSITION_COLOR` 三角带绘制，按阶段硬切色阶。
- 局限：不是 Photon `TrailEmitter`（Photon 的 trail 只跟 emitter 位置，不跟骨骼）；
  粗细/长度未实机调；只有招式窗口里剑在动时才出现。

### 4. Photon 特效

- 14 种特效由代码构造 `ParticleConfig` + shape（`Circle` 平铺扩散环 / `Cylinder`+`Cone` 柱 /
  `Dot` 细线 / `Box` 薄片 / `Sphere` 爆发 / 双 Circle 护盾），**不是 14 份手工调参的资产**。
- 诚实结论：参数（发射率/寿命/尺寸/颜色）没在游戏里看过，很可能"能出来但不好看"。
- 若要做精：用 Photon 编辑器导出 `.fx` 放进 `assets/lensouls/fx/boss/`，`PhotonVfxBridge` 里改成
  `FXHelper.getFX` 即可（接口已隔离在单类内）。

### 5. 音效

- 5 首 BGM：mp3 → Ogg Vorbis（44.1k 立体声，两遍 loudnorm 到 -16 LUFS / ≤-1.5 dBTP）。
- 19 个战斗音效：Mixkit/Freesound 真实素材，峰值 -2 dBFS、44.1k 单声道；
  仅 `slam`/`grab_windup` 各有 1 个变体（`sounds.json` 里是数组）。
- **用户评价："听感很差劲，毫无审美"，已搁置**。变体生成器不稳定（短/弱素材上 `ebur128`
  测不出峰值），不要再沿用那条链，改用 `volumedetect` 的 `max_volume`。

## 三、没做的部分

| 项 | 说明 |
|---|---|
| 照片专属效果 | `PhotographEffectRegistry` / `PhotoSpecialEffects` 未登记该 Boss（照片无专属效果） |
| 幻灵（`BossPhantomType`） | 未加枚举项，镜魂幻灵抽不到它 |
| 韧性/阶层以外的平行表 | `bosses.json`、`BossTierLoader`(tier 4)、`BossToughnessAttributes`(10/240/80) 已登记 |
| 冰墙/冰棺"碰撞" | 是每 tick 把侵入者推出，不是真碰撞箱 |
| 飞镖弹反 | 用"挥击/举盾状态检测"，不走原版攻击事件 |
| 动画逐条审阅 | 只验过 idle / 重劈 两帧 |

## 四、换模型时的对接约定（重要）

新模型如果要接回现有代码，必须满足：

1. **骨骼名**：`root, pelvis, torso_lower, torso_upper, head,
   arm_r_upper, arm_r_lower, arm_l_upper, arm_l_lower, sword_root,
   leg_r_upper, leg_r_lower, leg_l_upper, leg_l_lower`
   以及空骨骼 `sword_base_locator, sword_tip_locator, hand_r_anchor,
   back_sword_anchor, head_anchor, chest_anchor`
2. **动画名**：见 `assets/lensouls/animations/entity/twilight_harbinger.animation.json` 的 44 个键
   （与 `BossAction.id()` 一一对应，改名字要同步改 Java）。
3. **渲染器**：`HarbingerRenderer` 依赖 `sword_base_locator`/`sword_tip_locator` 的世界坐标做刀光，
   缺这两个空骨骼就没有刀光。
4. **若换成蒙皮网格模型**：GeckoLib 渲染器要整体替换（别再叠 `GeoRenderLayer` 去擦屁股），
   动画数据可以复用现有 `animation.json`（关节角度语义一致）。

## 五、构建与安装

```powershell
cd lensouls-template-1.21.1
./gradlew build                 # 产物 build/libs/lensouls-<ver>.jar
# 实例：E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods
# 只保留一个 lensouls-*.jar（旧的直接删，不造 .bak）
```

`build.gradle` 已加 `compileOnly files("run/mods/[光子] photon-neoforge-1.21.1-2.2.8-all.jar")`；
`neoforge.mods.toml` 已声明 `ldlib2` / `photon` 为 required。
