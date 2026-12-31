# 摄影奇境 · 汇流精简实施书

适用 Minecraft 1.21.1、NeoForge 21.1.268、汇流来世 1.2.15。交给 Gemini 分批实施。当前只完成盘点与设计，尚未执行任何精简。每轮先看本页、上次交付记录、当批涉及的表格。未经实测的项目保留“待实测”。

## 0. 首轮派单，可直接复制

> 在本机 lensouls 项目中读工作区与主仓库两份 AGENTS.md，再读 lensouls-template-1.21.1/docs/汇流精简·Gemini实施书.md。先核对文件权限、工作树、实例版本和原包 SHA-256。首轮执行 A 基线盘点，并提出 B 界面恢复的两种实施路径，写出优先方案、逐项差异、预计影响与回退方式。把可复查结果放到主仓库 docs/汇流精简/ 下。先按仓库约定等我确认方案再写码。我已确认的批次直接做，不重复确认。不修改第三方原包、现有存档或未授权的实例配置，不启动游戏，不提交或推送。仅报告真实完成的操作、验证结果和下一批入口。若路径不可读，列出缺失项，继续处理可读部分，不把历史快照当做实时结果。

后续派单模板

> 继续《汇流精简实施书》第 __ 批，按上轮已确认方案实施，只修改当批范围。先复核基线与未提交改动，按本批验收表自查并更新交付记录。任何阻塞具体到类、方法、资源 ID 或配置行。不得以删除整类事件、整包数据或隐藏 JEI 代替精简。未获准改动的实例文件只交付建议差异。

## 1. 决策边界

### 用户已定

- 保留有价值的 Boss、专属群系、战场、结构、关联小怪与战利品。玩家按《泰拉瑞亚》原版进度依次接触泰拉 Boss。
- 移除钱币经济、独立成长、向导等城镇玩法、鞭子和法杖等明显偏离本包武器体系的工具与武器、汇流的整套界面改造，包括存档树标。
- 汇流精简优先于“一切唯心”。指南针、矮人王国、虚与实和剑技不在本次开发范围。派蒙之怒 JAR 保持原样。用户提过以后可以考虑改汇流 JAR，尚未确认直接替换。
- 以玩家能看到、获得、使用的内容和真实运行行为验收。旧存档中存在的物品、容器和方块必须有明确处置方式，禁止直接清除。

### 默认实施建议，确认后执行

1. 保持汇流本体和依赖完整加载，优先通过配置、数据包、现有 KJS 和镜魂可选兼容层收口。先让不需要的内容停止工作和产出，后评估物理裁剪。保留注册但禁用玩法的项目标明残留。
2. 优先恢复安装汇流前的摄影奇境体验。原有 FancyMenu、镜魂 BossBar、伤害数字、护盾、TaCZ、Iron 武备、Better Combat、FTB 和 KJS 继续工作。保留内置 TerraCurio，避免再次引入独立副本。
3. 不允许一人杀 Boss 导致全服强制转阶段、腐化蔓延或地形转换。确需战斗局部视觉变化时只覆盖遭遇区域，战斗结束或玩家离开后恢复。
4. 未定内容先留定义和证据，不替用户决定掉落概率、最终数值、哪些支线必打、全服进度、普通刀剑护甲去留、装饰建筑与事件的最终名单。

### 阅读顺序与依据

- [影响清单](汇流精简·影响清单.md) 解释触发链。[实例核对表](汇流精简·实例核对表.md) 收录配置、结构、群系、掉落、混入和内置文件。两份均为盘点快照。
- [流程重做](流程重做.md) 负责玩家路线。[近期纲领](摄影奇境·近期开发纲领.md) 负责周计划。新决定优先于旧候选表。
- 本机 JAR 与当前配置决定实际行为。检索不到某个英文名时先查注册表、语言文件、标签、任务与战利品。不能仅凭译名、类名或目录存在认定能玩。

## 2. 工作环境与保护

| 用途 | 路径 |
| --- | --- |
| 工作区 | E:/volans/Documents/GitHub/lensouls |
| 主仓库 | E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1 |
| 实例 | E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer |
| 汇流 | 实例/mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar |
| 本次 SHA-256 | 0b8335a9d0ec8bbb18efd2458311d559d29584501080f808969b6833e37c386e |

若使用 Gemini Bridge，先 file_access_scope，之后用 git_read、list_directory、search_files、read_lines 查询。工作区与实例是两个目录，确认各自权限。修改已有文件前拿最新哈希，用 apply_patch 带 expected_sha256。新报告用 write_file。长命令用 command_status 跟踪。pending 时说明具体路径或命令，审批后用 approval_status 取回原请求，不重复提交。没有 Bridge 时使用本机被授权的等价工具。

以下 PowerShell 只读，包含方括号的文件名必须用 LiteralPath。核对一个方法时仅截取相关片段，别把整份反编译和启动日志塞进对话。

~~~powershell
Set-Location 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1'
git status --short
$inst = 'E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer'
$jar = Join-Path $inst 'mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar'
Get-FileHash -LiteralPath $jar -Algorithm SHA256
Get-ChildItem -LiteralPath "$inst/config" -Filter 'confluence*.toml'
jar tf "$jar" | Select-String 'BossEntities.class|KillBoard.class|HardmodeConvertor.class'
javap -p -s -cp "$jar" org.confluence.mod.common.init.entity.BossEntities
javap -p -c -cp "$jar" org.confluence.mod.common.data.saved.KillBoard |
    Select-String 'isFleshDefeated|updateProgressFromKills|prepareHardmode' -Context 2,6
~~~

若指纹变化，重新核对当批目标的签名、配置路径、原有注入点和资源名。禁止把历史字节码偏移当稳定定位。不要改用户缓存、手删锁、覆盖未提交工作或直接编辑已有 level.dat。修改默认配置、替换其他 JAR、删除非代码资料、提交或推送按 AGENTS.md 先问。测试由玩家启动，代理看对应时间段日志。

## 3. 战斗顺序与保留清单

[原版 Boss 进度参考](https://terraria.wiki.gg/wiki/Bosses)。原版有可选挑战和同档分支。下表是推荐揭示顺序，含汇流扩展的映射。沿用阶段一史莱姆王、荒原与派蒙之后克眼的两个摄影节点。其余战斗允许穿插其他模组内容，不把后期全部塞入阶段二。

| 档位 | 战斗与定位线索 | 首先核对的依赖 | 通过条件 |
| --- | --- | --- | --- |
| 01 | 史莱姆王 king_slime | 王冠、凝胶、皇冠、召唤子体，史莱姆雨另查 | 关闭全局事件后仍有单独入口 |
| 02 | 克苏鲁之眼 eye_of_cthulhu | 可疑眼球、晶状体、夜间和仆从 | 禁止自动袭击后仍可主动开战 |
| 03 | 世界吞噬怪 eater_of_worlds ／克苏鲁之脑 brain_of_cthulhu | 腐化、猩红、虫体分节、幻象、血腥脊椎与材料 | 分支同档。各自可入场，不给两者强加先后 |
| 04 | 蜂王 queen_bee | 蜂巢、召唤触发物、蜜蜂与巢室 | 去掉无关地下结构后蜂巢可生成且能开战 |
| 05 | 骷髅王 skeletron | 地牢、老人交互、昼夜、双手与守卫 | 先接替老人的召唤入口，再关 NPC。验证进入地牢规则 |
| 06 | 独眼巨鹿 deerclops | 雪地、天气、自然生成与主动入口 | 可选，取消随机刷新后仍能挑战 |
| 07 | 血肉墙 wall_of_flesh ／血肉山 hill_of_flesh | 下界、巫毒娃娃双形态、移动方向、眼口子体 | 同档。原版只有墙。两者都要验证战后和重启 |
| 08 | 史莱姆皇后 queen_slime | 神圣生态、召唤物、飞行与子体 | 不开全局困难模式仍有材料与场地 |
| 09 | 毁灭者 the_destroyer、双子魔眼 retinazer 与 spazmatism、机械骷髅王 skeletron_prime | 分节、探针、双实体、机械臂、夜间条件 | 三王同档，自由顺序。双子单体死亡不得误算完整胜利 |
| 10 | 世纪之花 plantera | 丛林、花苞、触手、锚点、阶段判断 | 按原版三王齐破后开放。给出无困难世界转换的入口 |
| 11 | 猪龙鱼公爵 duke_fishron | 海洋、饵料、钓鱼、鲨鱼与龙卷风 | 原版可提前挑战，推荐花后。恢复原版钓鱼前先保留或替代触发 |
| 12 | 拜月教邪教徒 lunatic_cultist | 地牢入口、分身、幻影龙、前置条件 | 对应原版石巨人之后的进度。先确认本包是否有可用前置，缺失时列为待映射 |

补充勘误：宝藏袋只有 15 个目录。BossEntities 另有 DUKE_FISHRON 注册字段与中文名，不能因此漏查猪龙鱼公爵，也不能仅凭字段承诺可完整游玩。PRIME_ENDER_DRAGON 另列为汇流扩展，不擅自替换原版末影龙。没有从该类确认石巨人战斗，GamePhase 常量不足以证明实体存在。不要新加缺失模组填空。

每战逐项登记：真实实体 ID、入口物品或方块、配方和替代来源、时间维度群系、自然触发、场地、召唤权限、子实体与特效、伤害归属、结束清理、击杀标志、奖励表、多人分配、拍摄与重复挑战。倒查非预期提前遭遇，如破坏地物、钓鱼、结构生成、夜间检查和事件计数。首次揭示与战后重打分开，不用顺序表硬锁所有可选支线。

## 4. 实施顺序

每批独立留差异与回退点。建议 A → B → C → D → E → F → G → H。若一个子项依赖后批，先标“保留至替代入口验证”，其余独立项继续。以下类名相对于 org.confluence.mod，目标为核查入口，不是可直接粘贴的 Mixin 选择器。

### A · 建立基线，首轮只读

- 核对活动实例、游戏版本、JAR 指纹、配置修改时间、加载日志和已启用资源包。分清主包、九个内置文件、其他独立模组。检查是否有旧 TerraCurio、ParticleStorm 或其他同 ID 副本。
- 从 confluence.mixins.json 找到声明并读其插件条件，核对 NeoForge 事件注册、运行端、执行顺序。筛选涉及屏幕、库存、软核询问、阶段、自然事件的实现。每个判断写源文件或 JAR 内路径及可复查方法。
- 在 docs/汇流精简/ 建立 基线.md、变更清单.csv、战斗依赖.csv、验收记录.md。已有文件先读后增量更新。生成表格避免复制大段第三方源码或资源。不要把整个实例拷入仓库。
- 每条变更记录含编号、批次、用户决定或建议、对象 ID、现状、直接依赖、反向引用、实施层、预期行为、旧档风险、回退动作、验证证据。状态采用待核实、待确认、已实施待测、通过、阻塞、暂留。
- 交付 B 的两个选择。推荐先用现有开关加少量精确客户端补丁，优点是反馈快，代价是额外栏仍需后续处理。另一条路径是同步迁移额外栏再统一隐藏界面，代价是先解决旧物品访问与同步。明确两者都不触碰世界。

### B · 恢复界面与输入

| 编号 | 现状和建议差异 | 关键检查 |
| --- | --- | --- |
| B01 | confluence-client.toml 中 HUD.Health.terraStyleHealth、HUD.Food.terraStyleFood、HUD.Armor.terraStyleArmor 改为 false；HUD.Boss.bossBarStyle 试 VANILLA | GameClientEvents.renderGuiOverlay$Pre 是否停止取消原版层，AppleSkin、镜魂自定义 BossBar 能否正常接手 |
| B02 | GUI.ItemTooltips.sellPriceDisplay 试 NEVER。定位魔力、灵魂、快捷轮盘、追踪、货币与冗余提示的独立绘制入口 | LEGACY 和 OVERLAY 都是样式，不能当作禁用。保留镜魂元素、装备提示和原有任务 UI |
| B03 | mixin.client.gui.screens.worldselection.WorldSelectionList$WorldListEntryMixin 的 loadSecretFlag、renderSecretFlagIcon | 只阻止汇流树标及专用读取。原版缩略图、存档名、其他模组图标及 level.dat 不受影响。创建世界页保留原有其他选项 |
| B04 | 核对 InventoryScreenMixin、EffectRenderingInventoryScreenMixin、GameClientEvents、按键注册和鼠标事件 | 先列出额外槽、钱币、弹药栏和虚空收纳里的物品去向。未迁移前必须保留取回入口。控件隐藏后不可仍吞键或拦截鼠标 |
| B05 | 独立排查 TheTrackers、DataTip、OpalLight，检查汇流的天气叠层、武器动画和音效 | 分清挂在 Boss 身上的局部效果与全局效果。其他模组共用的库不得整库删除 |

注意：反编译见到的 renderSecretFlagIcon 属于汇流自己的混入类。不能把它当成原版类里天然存在的方法直接注入。先确认合并顺序和最终调用点。可先验证资源层隐藏，但仍读取存档就只算部分完成。不要改写存档的 secretFlag，也别用全屏遮盖。

验收场景：存档列表有普通存档和特殊存档，创建世界、Esc、背包、Curios、JEI、FTB、聊天、死亡界面、骑乘、吸收血量、多排血量、护甲值变化、两种 GUI 缩放、资源重载。验证普通怪与 Boss 头顶信息，检查镜魂飘字、FancyMenu 模糊、原版弓、TaCZ 和 Iron 装填。

### C · 隔离全局进度与不可逆世界变化

这一批在任何血肉战实机验收之前完成或隔离到一次性新测试档。

1. 分别追踪 common.data.saved.KillBoard 的 defeat、isFleshDefeated、updateProgressFromKills 和 ServerEvents.serverStarted。当前判定中山或墙任一个即可触发。保留单次胜负、宝藏袋、战斗结束清理与摄影识别。
2. 跟踪 util.ModUtils.prepareHardmode。它会修改标记、同步、显现叶绿矿并调 HardmodeConvertor.start。要在首个不希望的副作用之前控制。仅取消转换事件可能已写入困难标记。仅设 instantlyHardmodeConversion=false 仍可能调度转换。
3. 查找其他入口，包括转换物品、命令、读档、区块加载、TickEvents.levelTick$Post 的 scheduleRefill、环境机器、传播方块和陨石生成。把新建任务、已存队列恢复、随机刻传播分三项验收。已有转换任务先只读记录，不清空存档或反向改地形。
4. 分开识别世界 GamePhase、原版难度、玩家个人进度、单场战斗阶段。不能全局伪造 isHardmode 的真假。查出每个后期 Boss、材料与战利品依赖的条件，逐个设计只服务目标玩法的替代入口。禁止一刀切取消 KillBoard 或整段世界 Tick。
5. BossDelaySpawner、GameEventSystem、LevelEvents.modifyCustomSpawners 检查提前刷怪与事件。第一轮建议关 eyeOfCthulhuNatureSpawning、deerclopsNatureSpawning、doMeteoriteSpawning，其他事件逐个检查触发与终止。不能把频率直接填 0，先看取模、随机数范围和配置下限。

验收：两个相同种子的新世界分别只打山和只打墙。保存重启后检查世界标记、转换任务、抽样区块变化、奖励、击杀状态和下一战可达性。第二名玩家分别在同维度远处和其他维度。额外验证已记录击败但未转阶段的旧测试档副本。不得用真实主存档作反复转换试验。

### D · 恢复生存规则，拆经济与城镇

- 软核提示先核对 Gameplay.stopAskForSoftcore=true。核查 PlayerUtils.askForSoftcore 和 AskForSoftcorePacket.c2s 两端。保留世界已有 keepInventory 值，分别用 true、false 测试。不得自动设回 false。
- 建议差异逐条列出。enemyDropsMoney、playerDropsMoney、showMoneyDrops、dropsTombstone 关闭。核对货币拾取、物品售价、交易、死亡额外数据包、掉落表及宝藏袋。已有钱币留存取渠道并提出转换选项，不直接清包。复活计时查 PlayerUtils.getRespawnWaitTime 与 DeathScreenMixin，避免通过总取消死亡包导致其他同步丢失。
- 逐项验证 terraStyleExplosion、terraStyleFireDamage、villagerInvulnerableToPlayer、preventEnemyFriendlyFire、dragonChargePlayer、doWind、sandstormPushesEntities、blizzardPushesEntities、terraStyleLightningBolt 的关闭效果。保留其他模组的伤害、天气与难度设定。检查原版火焰下自然回血、雷击、村民、末影龙、钓鱼、矿车、耕地、制箭台与酿造。
- 关向导、入住、幸福度、商店与城镇刷怪抑制前，先完成下方两处入口验证。核对 doNPCSpawning、npcAutoRespawn、broadcastNpcMsg、broadcastNpcDeathMsg、townSuppressesEnemySpawning 及 NPCSpawner.tickDungeonResidents。关闭新生成后还要查旧 NPC、寻路、房屋与定时任务。不得阻断原版村民、矮人王国或其他模组商人。
- 骷髅王候选入口是地牢祭坛。沿 SummonSkeletronPacketC2S → OldManNPC.canSummonSkeletron / summonSkeletron → BossSummons.summon 对照时段、同场检查、位置、朝向、标记和结算。先在测试环境证明能替代，禁止直接删老人导致断路。
- 向导巫毒娃娃沿 common.item.accessory.GuideVooDooDollItem 的 finishUsingItem、onDestroyed、isWall、summon 核对形态、方向、下界与熔岩条件。若不依赖活向导可保留机制并换物品来源。替代方案要得到用户认可，不自动增加剧情人物。

验收：从新档到第一次死亡、复活、重登和开箱，无额外问询、货币、墓碑或无关遭遇。两人同时触发同一祭坛只开启一场，有效触发才扣一次物品，失败与重试不吞物。仅对本包新增的召唤触发实施此扣物约束。

### E · 装备、槽位与独立成长

1. 从注册类型、继承关系、消耗资源、输入方式、配方与掉落反向生成逐物品表。先标记明确排除的鞭子、法杖和相应职业资源。悠悠球、连枷、枪弹、采掘工具、魔法书、召唤器、钩爪、坐骑等做同类审查。普通刀剑、弓、护甲与特色饰品逐件给理由。不能靠名称关键字批量删除，Boss 弹幕可能引用同一物品模型。
2. 查 InventoryMixin.initPrefix、PrefixUtils、ItemEvents、LivingEntityEvents、PlayerEvents、TickEvents.playerTick$Post。跟踪前缀、永久生命与魔力、魂师技能、套装加成、额外槽、额外属性和同步。分离玩家成长和 Boss 技能共用的伤害、召唤、标记与免疫。不要让停用玩家成长同时破坏战斗。
3. 旧档玩家先盘点来源明确的属性修改器和物品组件。避免无来源地减血、清属性或覆盖玩家 NBT。测试迁移必须可重复运行，不重复补偿。背包满、断线、跨维、死亡、Curios 换槽均不能吞物或复制。
4. 对淘汰物品逐项关生存来源、实际使用和冗余维护，再处理 JEI、创造栏和工具提示。优先保留旧 ID，管理员命令可否取得记录为残余行为。保留 Boss 奖励中的有用材料，不能出现只有售价或只能给已删除职业使用的通关奖励。

泰拉饰品单独验收。内置包 ID 为 terra_curio。检查 config/gytrinket 中 163 项界面映射、terra_curio:star_cloak、来源包 org.confluence.terra_curio、gnetum、reliable_remover、FTB 章节和奖励，以及 kubejs/server_scripts 下 recipes.js、loot_modifications.js、terra_curio_acquisition.js。验证光点护盾、落星、蜂群与镜魂点射，不把被动弹射物复制，不擅自把命名空间改成 confluence。

### F · 战场、生态与世界生成

按战斗建立一张依赖表。每一行从 Boss 出发，连接实体与子体、战场、结构定义、结构组、模板池、模板方块、战利品、群系及群系标签、生成条件、关联小怪、材料、召唤条件。所有反向引用也列出。推荐使用以下判断顺序。

| 核查对象 | 处理建议 | 失败征兆 |
| --- | --- | --- |
| 猩红、腐化、神圣、蜂巢、地牢 | 先保证所选战斗的区域可达，限定自然分布，传播放到 C 单独处理 | 有群系无场地、有场地无入口、地牢守卫永久封锁 |
| 雪地、丛林、海洋、下界 | 分清原版群系标签与汇流特有方块。能直接利用已有生态的，不强加多余世界阶段 | 满足天气和时段仍无法召唤 |
| 天空岛、地下小屋、矿井、家具、环境小生物 | 仅保留已选场地实际需要的内容。纯景观另列候选 | 模板缺块、容器空表、关联小怪不掉必需材料 |
| 矿物、植被、陷阱、微光、陨石 | 查 biome_modifier、placed_feature、configured_feature、事件和代码直放。保留必要材料或给出等价来源 | 物品看似被禁用但仍在野外生成，或奖励完全断供 |
| 末地、特殊预设、xen | 查地形混入、维度引用和已有存档，停止不需要的新生成前先说明兼容影响 | 旧档未知维度、传送失效、出生点异常、区块接缝 |

入口包括 ConfluenceBiomeInjector.install、MultiNoiseBiomeSourceMixin、TheEndBiomeSourceMixin、NoiseBasedChunkGeneratorMixin。不要仅拦截结构起点。只禁用确定不需要的新生成，优先保留已注册资源。不要移除整个原版命名空间或世界预设标签。开服与客户端需要同一套注册定义。

验收用固定种子、相同生成距离和同一配置复制两套新世界，对照正常出生、下界、末地和目标区域。逐个记录种子、坐标、结构或群系 ID、到达方式、碰撞、刷怪、战斗空间和撤离路线。定位命令找不到结果不等同于未注册。旧档副本验证已有建筑、箱子、维度与新区块边界。

### G · 奖励、配方与摄影流程

- 以每战最少一条可生存获得的有效奖励为起点。分开核对普通掉落、宝藏袋、难度分表、奖杯、纪念物、任务奖励、多人和重复挑战。双子、分节虫、子体、重召均应按完整遭遇计奖，防止子体无限刷奖励。
- 检查 data/neoforge/loot_modifiers/global_loot_modifiers.json、data/confluence/loot_modifiers、loot_table/with、treasure_bag、data_maps 和 data/minecraft/direct_drops。44 个修改器逐条判定，不覆盖其他模组贡献的全局列表。保留必要材料，控制无关原版箱子与生物的额外掉落。
- 2101 份配方是资源快照。优先查 358 份物品转化、38 份泰拉饰品工坊配方以及祭坛和困难工位。根据运行时配方列表核对标签、条件配方、JEI、酿造、宝箱、钓鱼、NPC、分解、KJS 和 FTB 奖励。给每种保留的关键材料标出到手章节，禁止后置工位才能做前置召唤物。
- 老人、向导、渔夫、独立图鉴和 NPC 商店退出后，用最少的新规则承接线索。FTB 先交章节映射与前置建议，未授权不重写整本任务书。不要依赖尚未上线的动态指南针。
- 验证拍立得记录、胶卷相机、镜魂首领识别、BossBar、元素、破韧、击杀归属、照片与召唤。缺失的深度联动单列后续需求，避免把本轮做成全面平衡。纯命令召唤只能证明战斗可运行。

### H · 回归、性能与可选物理裁剪

**先测量。** 同一实例、Java 参数、种子、视距、天气、光影和玩家数。分别采集空闲、日常移动、首次跑图、多人同场、Boss 连战、退出重进。记录预热与采样时长、服务端 MSPT 中位数和 P95、客户端帧时间与尖峰、实体数、已加载区块和日志异常。没有采样工具就保留待测，禁止凭类数量估算提升。

优先核对 TickEvents 的 levelTick$Post、playerTick$Post、entityTick$Post、serverTick$Post。区分空转、按条件执行与昂贵工作，分别统计 NPC 调度、寻路、风、事件、转换队列、虚空收纳、召唤缓存和实体免疫。关闭一条功能后确认对应工作不再执行，不能取消其他战斗共用的更新。

**若仍有必要改 JAR，另提方案。** 对比维护兼容层与定制包的成本、依赖、许可、署名和升级风险。经用户批准后才可制作，保留不可变原包、输入哈希、可重跑的变更脚本、修改清单和输出哈希，输出到独立目录。校验嵌套依赖、清单、注册引用和加载日志。指纹不匹配停止该变换，不能对未知版本照搬。不要把原包或改包提交进仓库，不得重打包派蒙之怒。分发前单独确认授权。

## 5. 每批实施和收口约定

### 修改顺序

1. 列出实际读取的文件、上轮快照差异与本轮目标。已获确认的操作不重复询问。未确认的默认值调整只提供原值、建议值、作用端、重载方式及回退值。
2. 先确认一个最小可复现场景，再改变一项行为。第三方交互用 javap -p -s -c 核对真实签名，需注解再用 -v。标出客户端或服务端、方法描述符、触发条件、其他模组共用路径。不要直接把类名猜成 Mixin 目标。
3. 用现有 LensoulsMixinPlugin 或仓库实际采用的可选模组机制隔离兼容。未装汇流时不得加载其类型。客户端类不可进入专服加载链。避免覆盖整方法，禁止全局拦截事件总线、库存、渲染或伤害来处理单一汇流行为。配方、配置、脚本尽量逐键和按明确 ID 改动。
4. 为关键注入提供可观测证据，开发环境仅启动时汇总一次命中与版本。测试目标存在却未命中算失败。正式运行不做每刻反射查找、全库存无条件扫描或重复日志。
5. 保留用户已有改动。纯文档不升版、不构建。镜魂单会话改代码或资源按 AGENTS.md 递增当前 mod_version，进入主仓库执行 Windows Wrapper 的 gradlew.bat build。先复制新版镜魂并比哈希，再删除旧版，仅剩一份 lensouls-*.jar。并行改同仓时只执行 gradlew.bat compileJava，不部署。构建失败按首条错误及仓库停手规则处理。不得改其他项目的 Gradle。
6. 每轮将改动分为仓库、实例、未落地建议三栏。可逆配置只回退本轮键，代码按本轮实际差异回退，不得重置工作树。涉及已生成地图或存档数据的变化只能依靠事先保留的测试副本回退，恢复配置无法还原地形。

### 最低验收矩阵

| 编号 | 观察点 | 失败就暂停的操作 |
| --- | --- | --- |
| T01 | 安装汇流与不安装汇流的隔离测试环境都能加载镜魂。专服无客户端类错误 | 暂停兼容补丁投产 |
| T02 | 新档、旧档副本、保存重进、资源重载、跨维，日志无新增缺失注册和网络异常 | 暂停删除定义和世界生成变更 |
| T03 | 主菜单、创建页、存档树标、HUD、物品提示、输入与背包，原有物品可取回 | 暂停隐藏额外栏 |
| T04 | 两种 keepInventory 值不被改写，普通死亡和 Boss 死亡遵循本包规则 | 暂停死亡与软核补丁 |
| T05 | 每场能取得材料、找到区域、触发、战胜、领奖、撤离、再挑战 | 暂停移除该战原生依赖 |
| T06 | 山和墙分别测试，击杀、重启、第二人加入后无意外全局转换 | 暂停血肉战开放 |
| T07 | 分支同档，双子单边不误结算，三王齐破才到花，未实现节点不引用空 ID | 暂停开放任务前置 |
| T08 | 光点护盾、泰拉饰品、镜魂、FTB、枪械、拍照联动无新增回归 | 暂停关联组件裁剪 |
| T09 | 关闭功能无持续副作用，保留技能与 AI 不失效，实测表现有可复查数据 | 未采样不宣称性能提升 |

每项写“通过 / 失败 / 待实测 / 不适用及原因”。玩家负责启动与操控，代理自行读实例 logs/latest.log、logs/kubejs/ 和必要的 crash-reports，先按时间与版本确认确属本轮。旧配方报错与新增异常分开记录。一次编译通过只能确认编译，不能覆盖游戏验收。

### 每次交付末尾复制以下记录

~~~text
批次与完成状态
基线 JAR 哈希、镜魂版本与工作树差异
玩家进入游戏后看见的变化
本次修改的仓库文件 / 实例文件 / 仅建议未改的键
关键类、签名或资源 ID 与证据
验证命令、退出码、日志时间、T01～T09 相关结果
遗留依赖、风险、下一步决策（只列必须拍板的）
回退本批的具体操作
下次从哪个文件、哪项编号继续
~~~

首轮结束应能凭变更清单定位一个表现的配置、代码入口、旧档风险和验收方法。下一轮只读当批变化及相邻依赖即可，不必每次重新扫描整包。
