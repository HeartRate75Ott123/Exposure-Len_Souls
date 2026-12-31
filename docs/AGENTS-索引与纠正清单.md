# AGENTS 详细索引与历史纠正清单

本文承接 `AGENTS.md` 中的长表格与历史踩坑记录，供**按需查阅**，不常驻每轮上下文。

> **注意（记忆库范围）**：工作区根目录的 `e:\volans\Documents\GitHub\lensouls\.dsh-meow\memory.db`（相对主仓库 `..\.dsh-meow\memory.db`）**仅供 DSH 环境使用**。Antigravity（反重力）会话**不要读取、检索或参考该记忆库**，以免过时口径造成误导。

## `docs/` 现行文档索引

其余文档在 `docs/档案/`（含被推翻的方案与逐版本记录）。

| 文档 | 讲什么 |
|---|---|
| `机制与坑位.md` | 照片注入管线、渲染、伤害绕过、配置、次元枪、合成/容器、音效、跨模组依赖 |
| `首领清单.md` | BOSS 唯一事实源 + 5 张不自动同步的平行表 + 新增登记顺序 |
| `先驱Boss-现状与局限.md` | 堕落的暮色先驱：已完成项、**换模型才能解决的真弯曲局限**、以及换模型的骨骼/动画对接约定 |
| `工作区地图.md` | 仓库内各目录、工作区里各参考项目源码在哪 |
| `诅咒系统-重设计方案.md` | 7 款羽系诅咒的权威对照表（条件、门控口径、文案来源） |
| `诅咒文案-当前版.md` | 玩家可见的诅咒文案（与 lang 同改） |
| `curses.json` + `gen_curse_json.py` | 诅咒数据导出与生成脚本，**只供开发参考，不进 jar** |
| `照片图鉴界面设计.md` | `/lensouls photos` 图鉴：数据层、网络层、版式实测 |
| `照片套装系统重构设计.md` | 套装词表（含 `dmg_element`/`dot_mult`/`speed_mult`/`convert_*`）、tooltip 版式、四元素抑制；数据是 53 套 |
| `照片饰品效果设计.md` | Boss 照片效果与触发框架（逐个 BOSS 的效果口径） |
| `强化界面-参考图规格.md` | 次元锤界面版式实测数据（配色、对齐约束、k 换算） |
| `特效重构方案-空间扭曲-回溯-夺魂-引力.md` | 特效底座（`client/fx/*`）与四项能力的特效口径（§0 的 API 已演进，CHANGELOG 停在 1.8.63） |
| `元素伤害系统.md` | 元素伤害：活性来源、公式、×0.1 匹配惩罚、数据包约定（2026-11 按代码重写） |
| `shader.md` / `渲染体系.md` | RenderType / CoreShader / FBO 参考（外部资料为主；后者是本地文件，不进仓库） |
| `GLSL不可用名索引.md` | GLSL 150 内置函数、保留字、保留前缀与 MC CoreShader 系统名速查（写着色器防编译冲突） |
| `phantom-system.md` | 幻灵表演系统与新增 BOSS 镜魂步骤（现行 13 只、30 秒、固定穿透 20/36/42/70/74） |
| `curseforge_modrinth.md` / `.en.md` | 发布页文案（中/英）——2026-07 版，8 能力/诅咒/图鉴/强化都还没写进去，**重写前别直接发** |
| `待处理-bossrise破刹卡阶段.md` | 待查线索：BossRise 三 BOSS 破刹卡阶段 |

## 纠正过的事（历史踩坑，别再犯）

1. **真伤口径**：我做过「30% 概率整段免减伤」→ 错。正确的是**每次伤害按 30% 拆分**（三成真伤 + 七成照常吃韧性减伤）。
2. **mixin `@At` target 不能从 javap 输出复制**：`renderBeam:(...)` 带冒号 → `InvalidMemberDescriptorException`，整条 mixin 静默不生效。选择器一律手写：**方法不带冒号，字段才带**（`Lowner;name(args)ret` / `Lowner;name:Desc`）。
3. **第三方弹幕「不明显 / 没伤害」先怀疑实体选型与参数**（半径、caster 分支、版本差异），不要先调数值，也别拿「韧性减伤 80%」去解释——我当时就是这么误判的。
4. **源码树 ≠ 运行时 jar**：灾变源码是 3.33、实机 jar 是 3.32，同一个实体是两套实现。改第三方交互前先 `javap`。
5. **拍照能力缓存按 `exposureId` 存**，不要按玩家 UUID 队列——我用队列时切能力后出片错乱。
6. **滤镜形态是椭圆蒙版**：我交过「矩形裁切 + 小羽化」被否。核心区靠**长羽化自然让开**，不靠裁切；角部浓度、羽化力度这些参数要能被点名。
7. **诅咒回血门槛别顺手扩大**：我改成「无条件全拦」，被要求回退到「饱食度 <5 的门 + 原文案」。条件类改动只动点名的部分。
8. **改诅咒文案必须四处同改**：`lang/zh_cn.json`、`lang/en_us.json`（逐键对齐、键数相同）、`诅咒文案-当前版.md`、`诅咒系统-重设计方案.md`，再重跑 `gen_curse_json.py`。语言文件只**追加**键，改完用 `python -c "import json; json.load(...)"` 验。
9. **枚举新增值一律追加在末尾**（`AbilityType`、`BossPhantomType`）：ordinal 参与网络同步。
10. **自定义属性必须 `.setSyncable(true)`**：不开的话服务端生效、客户端永远显示基值，极难查。
11. **配方 `assemble` 输出数量必须是 1**：我写过「原堆数量」→ 各站台只扣 1 个原料却整份发货，恶性复制。
12. **可堆叠物品不要用原版 `DataComponents.DAMAGE`**（原版强制 stackSize=1，照片堆叠全废），耐久条自绘。
13. **`persistentData` 不随实体同步到客户端**：我用它当过客户端渲染判据，永远为 false。
14. **`CopyOnWriteArrayList` 不要 `iterator().remove()`**（必抛 `UnsupportedOperationException`，服务端 tick 直接崩）。
15. **别往原版实体的 `SynchedEntityData` 加槽**（幻翼崩）；要新状态用 NeoForge 附件。
16. **自定义音效别在服务端 `player.playSound()`**（实测无声），在客户端分支播。
17. **同一注入点多个 `@Inject` 不一定都跑**：`setReturnValue` 内部会 cancel，后面的回调被跳过。
18. **客户端开着时构建报 `AccessDeniedException ... locked`**：merged jar 被锁，不是代码问题（dev 客户端本身编译源码）。
19. **GLSL 150 着色器不能用内置函数名与保留字当自定义名**：我在 `dawn_core.fsh` 写了 `float noise2(vec2)`，与 GLSL 内置 `vec2 noise2(vec2)` 重名冲突，导致资源加载抛 `ShaderCompileException` 卡死进不去游戏。写 `.fsh/.vsh` 前先核对 `docs/GLSL不可用名索引.md`，噪声函数一律加前缀（`vnoise2 / fbm3 / hash21`）。
