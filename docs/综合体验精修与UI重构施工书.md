# LenSouls 综合体验精修与 UI 重构施工书

> 状态：执行中（基于 1.8.395 → 1.8.396）
> 范围：主仓库 `lensouls-template-1.21.1/` + 实例侧两项已批准资产更新（`kubejs/assets/confluence/`、`config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt`）。
> 原则：不 revert/删除既有未提交改动；不主动 commit / push；改动后统一校验、升版、构建并删旧换新部署至实例 `mods/`。

---

## 问题清单与定稿方案

| # | 问题（对应截图） | 根因 | 定稿方案 | 主要涉及文件 |
|---|---|---|---|---|
| 1 | 弹幕前英文实体名 `【Snow Queen】`（图 1） | `old_bosses_catchup.json` 全部 59 条 `lines[0]` 硬编码英文实体名，渲染未本地化 | 统一替换为 `【{entity}】`，`PhotographEffectRegistry` Tooltip 与图鉴搜索文本实时替换为当前语言实体译名 | `data/lensouls/photo_defs/old_bosses_catchup.json`、`PhotographEffectRegistry.java` |
| 2 | 悬停重复两行「补给测绘」+ 改名（图 2） | `gacha.json` 的 `tooltip` 重复填了按钮自身 langKey | 删除 `gacha.json` 中重复 `tooltip`；全量改名为「蓝雾补给」/ `Azure Mist Supply` | `sidebar_buttons/gacha.json`、`lang/zh_cn.json`、`lang/en_us.json`、`LensoulsCommand.java` |
| 3 | 汇流生物照片纹理缺失（图 4） | 之前精简汇流时从 JAR 删掉了 291 个刷怪蛋模型与 225 张贴图，且 `confluence_magic_lib` 把 `missingno` 改为青白条纹 | **方案 A**：从桌面原包无损提取全部 519 个刷怪蛋资源至实例 `kubejs/assets/confluence/`；同时在 `PhotoBadgeIcon` 加缺模型校验与自制双色兜底蛋 | 实例 `kubejs/assets/confluence/`、`PhotoBadgeIcon.java`、`ItemRendererMixin.java`、`LenSoulsClient.java` |
| 4 | 任务书泰拉击杀 BOSS 图标（图 5） | `39a3ef1816dd2d63.snbt` 中 9 个汇流节点显式写了 `icon: { id: "confluence:*_relic" }` | 删除 9 个节点的 `icon` 块，走 FTB Quests 默认图标 | 实例 `config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt` |
| 5 | 武器标签未显示在 Tooltip | `ElementFusionHelper` 已有系别/类型判定但未接入 `ElementActivityTooltipHandler` | **方案 A**：武器单行汇总显示 `浪人系 · 近战 · 火 5`（修正 TaCZ 误判边界） | `ElementFusionHelper.java`、`ElementActivityTooltipHandler.java` |
| 6 | 白雾测绘 UI 整体偏小 | `SurveyUiKit.UiViewport` 默认 `targetVirtualHeight = 432f`（1080p GUI4 下缩至 0.625×） | 回调默认 `targetVirtualHeight = 340f`、最小宽保护 `520f` | `SurveyUiKit.java` |
| 7 | 蓝雾补给页违规元素与网页感（图 3 / 图 9） | 左上角硬写 `SUPPLY`、默认锁定 0 号格画蓝框、悬停白框、三栏表格式高密度排版 | **方案 A**：删 `SUPPLY`；取消固定蓝框和悬停白框，改图鉴 `/sx` 同款无框悬停底色动画；重排去网页感陈列台（大图标、分段切换、双刻度保底、唯一群青主按钮） | `GachaSurveyScreen.java` |
| 8 | 图鉴搜索列表短、无扶手、截断、词条少 | `MAX_ROWS=6`、无滚动条、40 条硬截断、不过滤、窄框无省略号、预设词条仅 9 个 | 拉长至 `MAX_ROWS=11`（按高度封顶）、加可拖拽 `4px` 滚动扶手、宽度放宽并省略号防硬切、去 40 条上限并实时过滤、大幅扩充预设词条索引 | `PhotoGallerySearchWidget.java`、`PhotoGalleryScreen.java` |
| 9 | 职业重选缺少入口 | 仅支持登录提示与 `/lensouls_origin` 命令 | **方案 A**：新增 `OriginOpenRequestPacket`（C2S）、快捷键 `U`（可改键）、并在图鉴「快捷」面板加「重新选择职业」入口 | `OriginOpenRequestPacket.java`、`PacketHandler.java`、`KeyBindings.java`、`PhotoGalleryShortcutPanel.java`、`lang/*.json` |
| 10 | 虚与实 UI 悬停突兀、模型局部、标签与流光（图 6 / 图 7） | `hoverRed > 0.2f` 硬阈值与瞬切 `renderSlotHighlight`；固定 `24f` 缩放裁切；冗余文案；缺少常态沿边流光 | 指数平滑全链路插值；`BakedModel` 包围盒自适应缩放与自定义模型适配；删 `红攻·蓝守` 与底部胶囊，右上角加图鉴 `/sx` 风格「前往教学」直达 `XUYUSHI_PARRY` 教学关；`xuyushi_panel.fsh` 重写红蓝菱框常态双向流光 | `XuYuShiScreen.java`、`xuyushi_panel.fsh`、`lang/*.json` |
| 11 | 轮盘空槽横线圆角过重（图 8） | 绘制全角破折号 `"—"`，在 ModernUI 下成圆角小横杠 | 改用 MC 原版像素风格 `"_"`（核对 ModernUI 后确保锐利像素观感） | `XuYuShiRadialScreen.java` |
| 12 | 所有手持物均无法 Q 丢弃 | 静态 `suppressDropUntilTick` 跨维/重生不重置且不判主手是否为虚与实 | 废除 tick 上限改为 120ms 真实时钟且登出/切维清零；`XuYuShiData.isQProtected` 精确界定（切出武器永久占 Q 防丢，本体有装刀时占 Q 防误丢，空本体及其他物品全放行）；`onKeyInput` 提至 `HIGHEST` 优先级 | `XuYuShiData.java`、`KeyBindings.java`、`XuYuShiHandler.java`、`LenSoulsClient.java` |
| 13 | 剑技连续长按抽搐 / 精力不掉 / 0 精力白嫖 | `consumeClick()` 未过滤 `GLFW_REPEAT`；Paraglider 扣精力未设 `recoveryDelay`；无入势精力门控与短冷却、无死亡/切维清理 | **方案 A**：边沿检测屏蔽 `GLFW_REPEAT`，长按 `R` 稳定蓄力/松手释放（亦支持左键提前释放）；`ParagliderStamina` 调 `setRecoveryDelay(10)`；加 `>= 10%` 精力门控与 `0.35s` 短冷却、死亡/重生/切维清理；客户端维度判断教学授权 | `ParagliderStamina.java`、`KeyBindings.java`、`RoninSwordArtsHandler.java`、`RoninClientHud.java` |
| 14 | 剑技蓄力条简陋 | 纯单色矩形 `fill`，20Hz 步进，丢弃 `justEnteredPerfect` | **方案 A**：新增终末地工业大色块 × 文镜水墨流锋 GLSL 150 核心着色器 `ronin_charge_bar`，含力击完美金域/双菱形刻度/爆闪与迅击三段速区，客户端高帧率插值 + 降级回退 | `ronin_charge_bar.{json,vsh,fsh}`、`XuYuShiShaders.java`、`RoninClientHud.java` |
| 15 | 虚与实切刀 / 剑技响度过低 | 源文件均值 `-24.6 ~ -12 dB`、`vol` 参数偏低（`0.55~0.90`）、世界坐标 16m 衰减 | `ffmpeg` 归一化偏轻 `.ogg`（目标均值 `-10 dB`、峰值 `<= -0.8 dB`）；提高 `CombatArtsFxPacket` 音量；施放者本人贴身音改为 `Attenuation.NONE` 无衰减播放 | `assets/lensouls/sounds/**/*.ogg`、`sounds.json`、`CombatArtsFxPacket.java` |
| 16 | 迅击轻颤 & 虚与实跟随特效顿挫 | `WorldFxPass` 未传 `partialTick` 且无单帧防重入；跟随锚点用无参 20Hz `position()`/`getLookAngle()`；飘带按索引突变；手部动画读 20Hz 进度且站立 `runBob` | `WorldFxPass` 加 `beginFrame`/`drawnThisFrame` 并传入 `partialTick`；全量贴身特效改用插值锚点/视角 + 指数平滑 + 传送断链；迅击风带头节点实时贴合腰位、按存活年龄连续渐细渐变；手部动画读插值进度且静止归零 `runBob` | `WorldFxPass.java`、`GameRendererFrameEndMixin.java`、`CombatArtsWorldRenderer.java`、`CombatHandAnimator.java`、`LenSoulsClient.java` |

---

## 验收口径

1. **静态校验**：GLSL 150 内置名/保留字自检 0 命中；JSON（`zh_cn.json`、`en_us.json`、`gacha.json`、`old_bosses_catchup.json`）合法且键对齐；`old_bosses_catchup.json` 59 条 `【{entity}】` 且无硬编码英文；`kubejs/assets/confluence/` 刷怪蛋资源 519 个齐全；`39a3ef1816dd2d63.snbt` 无残留 `_relic` 且括号配平。
2. **构建部署**：`mod_version` 递增至 `1.8.396`，`.\gradlew.bat build` 通过；复制进实例 `mods/` 并校验 SHA256 后删旧换新（仅留唯一 `lensouls-1.8.396.jar`）。
