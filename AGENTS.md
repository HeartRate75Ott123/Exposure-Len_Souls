# AGENTS.md

镜魂（Len Souls）—— NeoForge 1.21.1 模组，Exposure 相机生态扩展。
**仓库根 `lensouls-template-1.21.1/`（git）；工作区根 `E:\volans\Documents\GitHub\lensouls\` 是多项目目录。**

这份文件只放四样东西：**我的偏好 / 资料在哪 / 红线 / 我纠正过的事**。
架构、机制、踩过的坑都不写在这里——代码是第一事实源，查不到的去「资料在哪」里翻。

## 偏好

- **先说结论，再给原因，用大白话**（我不看代码）。改完告诉我：动了哪几个文件、玩家会看到什么变化。
- **收口策略**：大部分时候（单会话）**优先尝试 `build`**（构建前先递增 `gradle.properties` 的 `mod_version`），构建完成后直接将产物替换进实例 `mods/`（删旧换新，不用备份旧版）；**多个 Agent 并行**（或存在其他会话未完成改动/进程导致构建受阻）时，**仅执行编译确认（`compileJava`）**并说明原因，不强行覆盖实例。
- **构建成功就停手待命**：不要主动 commit / push，等我说「提交/推送」再做。
- **测试我跑，日志你读**。交付时不要写「请你看日志里有没有 X」；我说「测了」你就自己去 grep。
- 构建失败、且工作区还有别的没做完的改动 → **停手报告**，不要一边改一边反复构建。
- 动手前先给方案（2~3 个 + 明确推荐 + 各自的代价与预期行为），我点头后再写码。
  例外：我说「评估可行性，然后去做」→ 先一小段给结论与代价，然后直接做完。
- **别用提问把流水线停住**：能自己决定的先做完，真正要拍板的集中在末尾一次问清。
- 我说「只改 X」就只改 X。顺带发现的漂移写在回复里报告，不要顺手落盘。
- 视觉调参：形态未定 → 2~4 个候选 + 离线预览图；形态已定 → 直接落地并附预览。
  预览必须还原**我点名的那个形态**（核心区、画幅要画出来当参照，别拿你优化过的形状交差）；
  过渡宁慢勿突，同一个变化宁可叠两种手法（形态推进 + 不透明度淡入）。
- 文案不要 AI 味（平实陈述，不写「完美/无缝/强大」）；阈值用符号写法（`精力值 <10%`）；
  「一次命中」写**单次**，「一次/一次性」只留给次数与批次。
- 我在意 token/费用：别开后台自动轮次，别整篇拉无关日志。

## 资料在哪

| 要查什么 | 去哪 |
|---|---|
| 代码 | `src/main/java/com/plumejade/lensouls/`；资源 `src/main/resources/`（`assets/lensouls/` 的 lang/shaders/textures/sounds、`data/lensouls/` 数据包）|
| 机制速查 + 跨模组坑 | `docs/机制与坑位.md` |
| 新增/调整 BOSS 的登记地图 | `docs/首领清单.md`（漏登记不报错，表现只是「没进系统」）|
| 某系统的设计 | `docs/` 索引见下 |
| 某个版本改了什么、为什么、推翻过什么 | `docs/档案/旧AGENTS-需求批次历史（1.4.91–1.8.89）.md` |
| 我过去的坑、口味、拍板过的决策 | 记忆库 `..\.dsh-meow\memory.db`（用 `memory_search` / `memory_project lensouls`）|
| 工作区里有哪些参考模组源码 | `docs/工作区地图.md` |
| 第三方 jar 的真实签名 | `javap -p -c -cp libs/xxx.jar <全限定类名>`。**源码树版本常常 ≠ 运行时 jar**，动手前必须核对 |
| 实机日志 | `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/logs/latest.log`、`debug.log` |
| 实例 mods 目录 | `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/` |
| 构建产物 | `build/libs/lensouls-<版本>.jar` |

`docs/` 现行文档（其余都在 `docs/档案/`，含被推翻的方案与逐版本记录）：

| 文档 | 讲什么 |
|---|---|
| `机制与坑位.md` | 照片注入管线、渲染、伤害绕过、配置、次元枪、合成/容器、音效、跨模组依赖 |
| `首领清单.md` | BOSS 唯一事实源 + 5 张不自动同步的平行表 + 新增登记顺序 |
| `先驱Boss-现状与局限.md` | 堕落的暮色先驱：已完成项、**换模型才能解决的真弯曲局限**、以及换模型的骨骼/动画对接约定 |
| `工作区地图.md` | 仓库内各目录、工作区里各参考项目源码在哪 |
| `诅咒系统-重设计方案.md` | 7 款羽系诅咒的权威对照表（条件、门控口径、文案来源）|
| `诅咒文案-当前版.md` | 玩家可见的诅咒文案（与 lang 同改）|
| `curses.json` + `gen_curse_json.py` | 诅咒数据导出与生成脚本，**只供开发参考，不进 jar** |
| `照片图鉴界面设计.md` | `/lensouls photos` 图鉴：数据层、网络层、版式实测 |
| `照片套装系统重构设计.md` | 套装词表（含 `dmg_element`/`dot_mult`/`speed_mult`/`convert_*`）、tooltip 版式、四元素抑制；数据是 53 套 |
| `照片饰品效果设计.md` | Boss 照片效果与触发框架（逐个 BOSS 的效果口径）|
| `强化界面-参考图规格.md` | 次元锤界面版式实测数据（配色、对齐约束、k 换算）|
| `特效重构方案-空间扭曲-回溯-夺魂-引力.md` | 特效底座（`client/fx/*`）与四项能力的特效口径（§0 的 API 已演进，CHANGELOG 停在 1.8.63）|
| `元素伤害系统.md` | 元素伤害：活性来源、公式、×0.1 匹配惩罚、数据包约定（2026-11 按代码重写）|
| `shader.md` / `渲染体系.md` | RenderType / CoreShader / FBO 参考（外部资料为主；后者是本地文件，不进仓库）|
| `GLSL不可用名索引.md` | GLSL 150 内置函数、保留字、保留前缀与 MC CoreShader 系统名速查（写着色器防编译冲突）|
| `phantom-system.md` | 幻灵表演系统与新增 BOSS 镜魂步骤（现行 13 只、30 秒、固定穿透 20/36/42/70/74）|
| `curseforge_modrinth.md` / `.en.md` | 发布页文案（中/英）——2026-07 版，8 能力/诅咒/图鉴/强化都还没写进去，**重写前别直接发** |
| `待处理-bossrise破刹卡阶段.md` | 待查线索：BossRise 三 BOSS 破刹卡阶段 |

## 红线

**不用问，直接做**：读代码 / 读日志 / 跑构建并替换实例 `mods/` 里的 `lensouls-*.jar` / 改文档 / 按已确认方案改代码 / `javap` 核对。

**先问我**：commit、push、删或覆盖我的非代码资料、改 `Config` 默认值（会影响玩家已生成的配置）、
换实例里除 lensouls 以外的模组 jar。

**绝对不做**：

- 不 commit、不 push（除非我明确说）。联网推送用系统 git，别用 DSH bash 自带的那份（凭据助手会卡住）。
- 不碰 `mods/` 里别的 jar；`mods/` 里只准有**一个** `lensouls-*.jar`，做完 `build` 后直接删除旧版并替换为新 jar，**不用备份旧版**（不留 `.jar.bak`，多留会报重复模组）。
- 不 `git checkout --` / `git reset --hard` / 删掉任何未提交的改动。
- 不改许可与署名：MIT；作者统一写 **Plume Jade**；mod 描述中英双语。
- 不把密码 / token / 密钥写进任何文件。
- 构建前先递增 `gradle.properties` 的 `mod_version`；产物除留在 `build/libs/` 并替换实例 `mods/` 外，不要复制到桌面；
  重启客户端/实例由我来，别替我杀进程。

## 纠正过的事

这些是我真的做错过、被你纠正过的。**别再犯**：

1. **真伤口径**：我做过「30% 概率整段免减伤」→ 错。正确的是**每次伤害按 30% 拆分**（三成真伤 + 七成照常吃韧性减伤）。
2. **mixin `@At` target 不能从 javap 输出复制**：`renderBeam:(...)` 带冒号 → `InvalidMemberDescriptorException`，
   整条 mixin 静默不生效。选择器一律手写：**方法不带冒号，字段才带**（`Lowner;name(args)ret` / `Lowner;name:Desc`）。
3. **第三方弹幕「不明显 / 没伤害」先怀疑实体选型与参数**（半径、caster 分支、版本差异），不要先调数值，
   也别拿「韧性减伤 80%」去解释——我当时就是这么误判的。
4. **源码树 ≠ 运行时 jar**：灾变源码是 3.33、实机 jar 是 3.32，同一个实体是两套实现。改第三方交互前先 `javap`。
5. **拍照能力缓存按 `exposureId` 存**，不要按玩家 UUID 队列——我用队列时切能力后出片错乱。
6. **滤镜形态是椭圆蒙版**：我交过「矩形裁切 + 小羽化」被否。核心区靠**长羽化自然让开**，不靠裁切；
   角部浓度、羽化力度这些参数要能被点名。
7. **诅咒回血门槛别顺手扩大**：我改成「无条件全拦」，被要求回退到「饱食度 <5 的门 + 原文案」。
   条件类改动只动点名的部分。
8. **改诅咒文案必须四处同改**：`lang/zh_cn.json`、`lang/en_us.json`（逐键对齐、键数相同）、
   `诅咒文案-当前版.md`、`诅咒系统-重设计方案.md`，再重跑 `gen_curse_json.py`。
   语言文件只**追加**键，改完用 `python -c "import json; json.load(...)"` 验。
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
