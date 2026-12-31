# 独特武装 · Gemini 枪包精简施工书

摄影奇境 / Minecraft 1.21.1 / NeoForge / TaCZ 1.2.0 hotfix2。名单已确定。本任务仅制作独特武装 16 把版，原包永久留存。当前文档附带的是原包只读核查结果，尚未制作、加载或分发精简包。

## 0. 给 Gemini 的首轮指令（可直接复制）

> 在本机 E:/volans/Documents/GitHub/lensouls 下读取两级 AGENTS.md 与 lensouls-template-1.21.1/docs/独特武装·Gemini枪包精简施工书.md。按本文 16 个 ID 执行，不重选。先做 A 批只读核对，给出输入哈希、依赖清单和 B 批方案。按仓库要求确认后再写工具。已确认实施时，先备份并验证原包，再从只读输入正向生成独立候选 ZIP。优先保证共享资源、工作台、脚本与全部武器功能，严禁在原包上删文件。交付候选、保留理由表、排除表、未解析清单和可重跑的验收结果。未确认的动态依赖先调查，不能擅自删，也不能把原包整份塞回去。不要改活动实例、用户存档、其他枪包、汇流或镜魂代码，不上传付费资源。完成离线验收后等用户实测。只报告已实际完成的结果。

后续续接指令：读取上次运行的清单、源包哈希、未决项和最近一批验收结果。只修复未通过项，从原包重新生成到新的输出目录，复跑全部静态检查，列出本轮新增、减少及改变的文件。禁止从上次精简包继续剪。

## 1. 边界、目录和原包保护

- 用户已指定仅此付费包最多保留 16 把。本表 16 个独立武器 ID 均应保留，不能把升级版、变体或备用武器藏进脚本、兼容层或其他包。共享依赖不能额外注册第 17 把。作者对双持、多形态、再打包和交付对象的具体要求，以实际授权为准；存在冲突时列出受影响的 ID 并暂停对外发布，不擅改名单。
- 其他 TaCZ 枪包、T.R.O.L 的复合弓、Iron 武备、KubeJS、FTB、用户按键和汇流精简均不在改动范围。不得改作者信息、标识、许可、武器 ID、玩法、数值或皮肤。元素列供后续镜魂登记，本轮不向枪包硬写元素。
- 如果经 Gemini Bridge 工作，先用 file_access_scope 看目录权限，分开检查仓库、实例和本地输出目录。pending 时列出路径、命令与影响，等本机审批后用 approval_status 取原请求。不要通过公网传包。用本机工具分析文件，交接只需 ID、路径、哈希、状态和短摘要。
- 主仓库：E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1。实例：E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer。源包相对实例的路径如下。

~~~text
tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip
字节数 32667894
SHA-256 fc4ad28f8b3848145ab568e19b1729fb7641ae3253a855f7e5057336fa0d1e95
~~~

建议在用户本地非同步、非仓库、非实例、非发行目录划独立工作目录。可使用 %LOCALAPPDATA%/PhotoWanderer/EA16。目录不可用时先说明，禁止改用实例的 tacz 或 tacz-converted 暂存。工具只写指定目录，不修改 Gradle 配置或运行整合包构建。

~~~text
EA16/
  originals/<原包SHA256>/<原文件名>      原始字节留存，仅首次复制，永不作为输出覆盖
  tools/                               本地分析、生成与验证工具
  runs/<独立批次号>/reports/             版本、表格、校验结果、未决项与测试记录
  runs/<独立批次号>/candidate/           只有一个候选 ZIP，不含任何备份和报告
~~~

A 批只读，不写入实例。B 批开始先把原包按字节复制到 originals，验证源和副本 SHA-256 一致；已有同哈希副本先复核，绝不覆盖。以已验证副本只读打开，从空的输出清单生成候选。输入哈希不同、路径重叠、写入重名或副本校验失败时停止生成。运行结束再次验证源包和留存副本。本次不把原包移出实例，不把候选放入活动目录。

## 2. 固定白名单

下表路径统一加前缀 exception_armorer:。顺序只用来对表。[选留表](独特武装·16把授权选留表.md)记录全部 50 项，差集即应排除的 34 个 ID。下表与用户最终决定一致，若工具读出的两份清单不符，先报差异。

| 元素 | 武器 | 唯一路径 | 主数据弹药/占位 | 原包允许配件规则（# 表示标签） |
| --- | --- | --- | --- | --- |
| 土 | 百机伞 | `centumbrella_mk1` | `core_centumbrella` | 未见专属表 |
| 土 | 碎骨棍 | `cruncher_mk1` | `melee` | `#melee_book`、`book_cleave`、`book_cleave_2`、`#trinket` |
| 土 | 断面剑 | `composite_sword_mk1` | `melee` | `#melee_book`、`book_cleave_2` |
| 土 | 突破（霰弹炮） | `breakthrough_mk1` | `grenade_small` | `sound_mod`、`#trinket`、`#range_book` |
| 水 | 流电步枪 | `galvanic_rifle` | `rifle_bullet` | `#trinket` |
| 水 | 电弧槌 | `arc_maul` | `core_centumbrella` | `#melee_book`、`book_cleave`、`book_cleave_2`、`#trinket` |
| 水 | 过载型霰弹枪 | `pump_shotgun_mk1` | `electrical_buckshot` | `#range_book` |
| 水 | 十文字枪 | `jumonji_yari_mk1` | `melee` | `#melee_book`、`book_cleave`、`book_cleave_2` |
| 火 | 肩扛式火箭弹发射器 | `losat_mk1` | `rocket` | 未见专属表 |
| 火 | 热能武士刀 | `thermal_katana_mk1` | `melee` | `book_ap`、`book_ap_2`、`book_dmg`、`book_dmg_2`、`book_speed`、`book_speed_2`、`book_knockback`、`book_zenith`、`book_cleave`、`book_cleave_2` |
| 火 | 炙焰力场巨剑 | `blaze_force_greatsword` | `core_centumbrella` | `#melee_book`、`book_cleave`、`book_cleave_2`、`#trinket` |
| 火 | 喷火器 | `flame_thrower_mk1` | `fuel_tank` | `#extended_soul_capacity`、`#range_book`、`book_burn`、`#trinket` |
| 末影 | 新月玫瑰 | `crescent_rose` | `core_centumbrella` | 未见专属表 |
| 末影 | 双持超声战刀 | `paired_transonic_blades` | `core_centumbrella` | `#melee_book`、`book_cleave`、`book_cleave_2`、`#trinket` |
| 末影 | 双联重机枪 | `twin_linked_hmg` | `hmg_ammo` | `#trinket` |
| 末影 | 战术弓 | `tactical_bow` | `arrow` | `#range_book`、`book_fire`、`skill_book_1` |

以下 16 行可直接作为本地工具清单输入。整个资源位置精确比对，禁止按前缀或子串选中其他型号。

~~~text
exception_armorer:centumbrella_mk1
exception_armorer:cruncher_mk1
exception_armorer:composite_sword_mk1
exception_armorer:breakthrough_mk1
exception_armorer:galvanic_rifle
exception_armorer:arc_maul
exception_armorer:pump_shotgun_mk1
exception_armorer:jumonji_yari_mk1
exception_armorer:losat_mk1
exception_armorer:thermal_katana_mk1
exception_armorer:blaze_force_greatsword
exception_armorer:flame_thrower_mk1
exception_armorer:crescent_rose
exception_armorer:paired_transonic_blades
exception_armorer:twin_linked_hmg
exception_armorer:tactical_bow
~~~

未见专属表指该版本没有对应 allow_attachments 文件，不能推断完全不能用配件。刀剑与弓仍占名额，战术弓的原始 type 为 rifle。新月玫瑰和百机伞切换形态不拆成新 ID。三根法杖及其专用入口均排除，共用资源需要另判。

## 3. A 批 · 输入清点与原包基线

只读查看 ZIP 中央目录。检查 CRC、大小写归一后重名、重复条目、异常绝对路径、越界路径与嵌套压缩包。用 UTF-8 兼容 BOM，解析器要支持行注释、块注释和转义字符串。禁止对原包执行解压覆盖、原地更新或自动格式化。Lua 先静态检查，不要为了建立依赖关系直接执行包内脚本。

| 原包项目 | 本次核得 | 验收含义 |
| --- | ---: | --- |
| 非目录文件 | 1808 | JSON 672，Lua 89，PNG 314，OGG 733。仅对输入核数，不给输出设体积目标 |
| 武器索引 / 主数据 / 展示 | 50 / 50 / 50 | 索引字段决定目标，不能凭文件名推断所有权 |
| 基础武器配方 / 1.21.1 武器配方 | 51 / 51 | 两层分别统计，不能相加成 102 把 |
| 配件索引 / 弹药索引 | 30 / 14 | 与武器分别计数。配件可继续依赖其他配件、脚本和模型 |
| 配件规则 / 公共标签 | 47 / 6 | 共 53 份。选中的 16 把有 13 份专属规则 |
| 动画 / 模型 | 50 / 93 | 动画含默认资源，模型包括独立配件、弹体、弹壳及 LOD。数量不代表一一对应 |

先读 gunpack.meta.json。原包定义 compat_1_21_1 覆盖层；保留根元数据、命名空间、依赖、适用版本与目录层次。tacz-converted 中该包的报告显示因已有覆盖层而跳过转换，不能用这个报告证明游戏已验证。逐层构建基础视图和 1.21.1 合并视图，保留各层来源，核对实际 TaCZ 加载逻辑。不要把覆盖目录压平或改名，也不要生成一层同名外壳文件夹。

对原包先执行与候选完全相同的检查。输出每条依赖的引用方、字段或脚本行、目标资源类型、解析路径、是否存在、是否外部提供和最终去向。将原包已有异常与候选新增异常分栏，避免靠伪造空文件“通过”验证。

## 4. B 批 · 依赖追踪与防误删规则

### 4.1 以保留项为根，按引用向下走

以下 D 代表 data/exception_armorer，A 代表 assets/exception_armorer。节点键至少含所在层、命名空间、资源类型和相对路径。同一字符串在模型、动画、脚本、配件中可对应完全不同文件。

1. 从 D/index/guns/<ID>.json 读取 data、display、名称、提示和扩展字段。跟随主数据、客户端展示、两端脚本、配方和每枪配件规则。单独把包描述、作者声明、工作台、分类、配方过滤器、语言、公共回退资源作为系统入口。检查 D/recipe_filters 与 data/tacz/recipe_filters 两处。
2. 每发现一项就记录“谁通过哪个字段用它”，把未处理的目标加入队列。同一节点只展开一次，但所有来源都要保留。继续展开直到没有新引用。用访问集合处理循环标签和脚本互相引用。对全部 50 把也做一份反向索引，区分仅保留方使用、混用、仅排除方使用、无法确认。
3. 任一保留方、工作台或必需公共入口可达的资源都保留，即使文件名或目录属于被排除武器。反过来，资源里提到被排除 ID 时，不得沿引用自动恢复其武器索引或生产入口。先查是分支判断、资源借用、配方材料还是动态创建。需要改动共用行为时单独报告。
4. 对纯排除项，确认没有隐式、外部或默认引用后才从输出集合去掉。疑似共用且无法判断的文件进入人工复核表，保留在原包，阻止未确认的候选被标为可发布。禁止按文件名前缀、同目录、未命中文字或“文件未直接被 16 个索引引用”批删。
5. JSON、Lua、动画事件、粒子、语言、兼容层和跨包资源都要检查。遇到 tacz、minecraft 或外部命名空间，登记提供方和实际可用性，不能复制其他包进来。外包反向引用已排除武器时列出受影响功能，不能替用户改外包。

### 4.2 必查资源映射

| 来源 | 继续查到哪里 | 容易漏掉什么 |
| --- | --- | --- |
| D/data/guns | ammo、配件槽、logic、射击模式、抛射物与特殊动作 | 占位弹药也可能是脚本条件。检查 D/scripts 下的 Lua 和扩展参数 |
| A/display/guns | model、texture、lod、slot、hud、animation、state_machine、sounds | 第一人称和第三人称不同，瞄具、弹壳、枪口光、镜片、图标、投射物与替换模型未必同名 |
| 模型与贴图 | A/geo_models、A/textures，含 gun、attachment、ammo_entity、shell 与 misc | 检查同目录伴生纹理，如 _s、_n、发光层及材质约定。保留已有伴生文件，不为缺少的附图造假 |
| 动画与脚本 | A/animations/*.animation.json、A/scripts、D/scripts | 状态机调用、默认动画、事件时间线、动画内声音、按键状态、动态拼接和模式切换。不要只找 JSON 字段 |
| 音效与粒子 | A/tacz_sounds、A/particle_definitions、脚本、动画和展示定义 | 近远声、第一与第三人称、换弹分段、空击、弹尽、拉栓、命中、检视、随机变体、挂件装卸。保持原文件字节、路径与大小写 |
| 配件和挂饰 | D/tacz_tags/attachments、D/index/attachments、D/data/attachments、A/display/attachments | 递归展开 #标签，检查兼容槽、互斥、默认装配、配件自己的配方、贴图、声音和动画。移除排除武器的专属表不能带走公共标签 |
| 弹药与工位 | D/index/ammo、主数据、展示、模型、工位、弹药配方和兼容层 | 既检查可获得，也检查实际装填、弹体渲染和第三人称。展示文件数与索引数并不相等 |
| 本地化与分类 | A/lang 两份语言文件、A/gunpack_info.json、工作台和分类过滤器 | 保留作者、包名、通用词条、提示、配件与弹药键，清理孤立菜单入口。禁止全局字符串替换 |

### 4.3 本包已核到的回归样例

- **突破系列**：保留 breakthrough_mk1 霰弹炮，排除 breakthrough_mk2 榴弹炮。两者共享 A/animations/breakthrough.animation.json、A/scripts/breakthrough_state_machine.lua、D/scripts/breakthrough_logic.lua，均须保留。核对 A/tacz_sounds/breakthrough_mk1/shoot_3p.ogg，必须有人在旁边听第三人称枪声。枪盾激活要核对 GunsmithLib，不能为了消除异常关闭功能。
- **闪光与伴生贴图**：过载型霰弹枪、双联重机枪都用 A/textures/misc/pixel_flash.png。战术弓的 tactical_bow_s.png 与基础纹理都要保留。当前选中武器里还发现 arc_maul、centumbrella_mk1、composite_sword_mk1、flame_thrower_mk1、jumonji_yari_mk1、pump_shotgun_mk1、thermal_katana_mk1 的同类 _s.png。
- **已有的空引用**：多个展示文件出现 exception_armorer:misc/empty，原 ZIP 未见对应 misc/empty.ogg。战术弓等 11 把在常规 LOD 路径下未找到同名模型和贴图，详见本节末尾。先核对 TaCZ 回退方式及原包远景表现。不要把这些判断成新删错，也不要因此忽略其他新丢失的资源。
- **弹药**：16 把主数据合计引用 9 个索引。core_centumbrella 有 5 把入选武器使用；melee 有 4 把。即使名字看起来像某一把的专用件，也必须按反向引用处理。
- **配件**：13 份专属允许表按直接 ID 和共用标签展开，当前得到 27 个不同配件索引。未覆盖的 scope_small_infantry_laser_sight、scope_large_infantry_laser_sight、book_explode 仍需查脚本、工位、默认槽位和外部引用，不能直接判删。原包的 #melee_book、#range_book、#trinket、#extended_soul_capacity 都有保留方使用。战术弓还直接列出 book_fire 与 skill_book_1。
- **脚本与模型**：保留模型的骨骼名、脚本状态名和动画片段名。禁止从共用文件逐段裁骨骼、拼接动画或重命名状态。不为了减体积压缩贴图、重编码声音或改采样率。

按同名常规路径核对，原包中能同时找到 LOD 模型与贴图的 5 把为断面剑、突破（霰弹炮）、过载型霰弹枪、十文字枪、双持超声战刀。其余 11 把以原包基线为准。

## 5. C 批 · 配方、入口与候选生成

### 配方判断

- 同时处理基础目录 data/exception_armorer/recipes/gun 和 compat_1_21_1/data/exception_armorer/recipe/gun。注意 recipes 与 recipe 的单复数。两层分别以产出物为准。解析 result 的 type、id、物品组件、自定义数据或旧式 NBT 中的 GunId。不能凭配方文件名、通用底物或第一次出现的 ID 判定。
- 百机伞武器名是 centumbrella_mk1，配方文件却是 centrumbrella_mk1.json，两个目录都要保留对应配方。竹竿 bamboo_mk1 排除，两份 bamboo_mk1_recipe_1、bamboo_mk1_recipe_2 都必须在两层中排除。若其余映射与本次基线一致，预期每层 16 份武器配方、移出 35 份，合并加载后不能出现双份制作按钮。
- 保留配件、挂饰、弹药与武器工作台所需配方和兼容数据。检查其他命名空间的过滤器、合成材料、脚本奖励、预设配装、可切换形态或解锁入口。只匹配输出会漏掉作为原料的已排除武器。出现悬空材料时报告，不擅自免费化、不恢复第 17 把。
- 检查本机相关 KJS、FTB、数据包、其他枪包引用及可能存有旧枪的玩家与库存。已存在的排除项不得通过删除玩家数据解决，涉及旧档迁移另交方案。验证使用全新测试档，旧档只测用户提供的副本。

### 生成与保护

1. 在写 ZIP 前先交付 dry-run 清单，列出每个文件最终状态、字节数、SHA-256、引用方和理由。共享资源要能追溯到至少一个保留方或系统功能。遇到不识别的动态构造要列具体文件和调用点，禁止把全部未识别文件视为垃圾。
2. 在新批次的 candidate 内从空 ZIP 开始只写确认的条目，建议命名 ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip。ZIP 根直接是 gunpack.meta.json、assets、data、compat_1_21_1 等，不能多包一层文件夹。保留路径大小写和原文件字节。确需编辑的共享清单仅最小改动并记录字段级差异，禁止改动武器核心参数、脚本与资产以掩盖缺引用。
3. 原完整 ZIP、未裁剪备份、解压目录、转换副本、临时文件、工具、报告、原作者额外付费内容不得混入候选或发行目录。不得以 .disabled 或改名压缩包替代真实排除。只能本地交付，不自动上传、发布或部署。
4. 生成后关闭 ZIP 并重新打开，以最终内容重新解析，不沿用生成阶段的内存清单。检查所有只读复制项逐文件哈希、ZIP 完整性、重复路径、两层视图、排除项残留及外部依赖。原包和备份最后再各算一次 SHA-256。输出哈希单独登记。

## 6. D 批 · 离线验收与留痕

| 检查 | 通过标准 |
| --- | --- |
| 原包留存 | 活动源文件、独立 originals 副本与本书指定哈希三者一致；工作目录中没有覆写上轮产物 |
| 精确集合 | 基础和 1.21.1 生效视图均为指定 16 个武器 ID，缺失、额外、重复注册均为 0。各自的主数据和展示均可达 |
| 生产入口 | 两层配方分别复核武器产出，百机伞存在、竹竿两配方消失；无额外变体、备用包或可恢复排除项的入口 |
| 共享资源 | 上述四类公共配件标签、27 个直接可达配件、9 个主弹药索引、13 份原有专属规则完整。核实真实额外依赖，不为凑固定数量删资源 |
| 路径与内容 | 同一保留调用点在原包可找到的文件，候选仍能找到且应原样复制的文件哈希相同。已排除专属资产不能无理由残留 |
| 新增缺失 | 对比保留项基线，新增悬空引用、原可用路径变失效、未解释的动态依赖均为 0。按引用方、字段、目标逐条比较，不能只比错误总数 |
| 可交付性 | 明确记录授权计数、外部依赖与未测项。静态通过只允许进入隔离实测，不等于已获分发许可或实机通过 |

报告至少包括 manifest.csv（每文件来源、状态、哈希、理由）、refs.csv（引用边及位置）、weapons.csv（16 个保留及 34 个排除）、recipes.csv（两层配方产出及原料）、baseline-vs-candidate.md（原有异常、新增异常、待核项目）、checksums.txt 和 playtest.md。报告留在本地，不粘贴付费脚本、模型或媒体内容。

## 7. E 批 · 隔离试装与逐把验收

用户负责启动游戏，实施者读相应时段的日志。使用隔离测试实例或用户明确授权的测试副本。两次加载各自只含一个独特武装包，其他依赖版本、资源包、光影和设置相同。原包不能和候选同时加载，否则缺失资源可能被原包补齐。检查测试环境中 tacz-converted、服务器同步、资源包和重复目录的实际来源，不能清除用户全局缓存。先用原版包记录基线，再完全重启到候选包。

**每把共同检查**：工作台只出现预期条目，检查制作、弹药补给、配件装卸和存取。看物品栏、手持、地面、展示框、第一人称、第三人称和远距离切换。对比贴图、法线或材质层、蓄力、攻击、换弹、切枪、检视、空仓、声音和特效。两人联机用旁观者核对远端动作、音效和伤害。保存重进后武器 ID、附件、模式和弹药符合原包行为。不支持的动作记录为不适用，不能按通过计。

| 武器 | 额外验收点 |
| --- | --- |
| 百机伞 | G、R 各种形态循环，检视和切枪后模型、手持位置、消耗与音效 |
| 碎骨棍 | 短按、长蓄力、提前取消与命中反馈 |
| 断面剑 | 远端命中、挥击轨迹及远景 LOD |
| 突破（霰弹炮） | 枪盾、换弹中近战、开火和第三人称声音。确认榴弹炮不出现 |
| 流电步枪 | 首发、连续射击、换弹后首发行为 |
| 电弧槌 | 常态积蓄、激发态、轻重击和能量耗尽 |
| 过载型霰弹枪 | 两次充能、消耗、枪口闪光和切枪清空充能 |
| 十文字枪 | 轻重击组合、长柄姿势与远景 |
| 肩扛式火箭弹发射器 | 单发和齐射、弹体、爆炸表现及远端声音 |
| 热能武士刀 | 弹反、受击反馈、连击与材质贴图 |
| 炙焰力场巨剑 | 命中积热、强化斩击和状态恢复 |
| 喷火器 | 持续喷射、松开停止、燃料耗尽、粒子和循环声终止 |
| 新月玫瑰 | G 切近战、R 进出远程、近战重击、射击、切换后骨骼和弹药 |
| 双持超声战刀 | 双手模型、轻重击与模式切换 |
| 双联重机枪 | 亚空间能量、弹匣切换、火光与持续射击声音 |
| 战术弓 | 装箭、右键蓄力、左键发射、取消、远景、配件和箭矢命中 |

反向验收：抽查法杖、突破榴弹炮、竹竿和同系列变体在工作台、创造栏、JEI、升级路径中均不可作为有效独特武装武器取得。另抽查默认 TaCZ、T.R.O.L 复合弓及其他包配件，避免全局过滤器误伤。查 logs/latest.log、TaCZ 转换报告和必要的客户端、服务端日志，记录实际时间、包版本、错误出处。声音、动画与 LOD 必须看实际触发，不能仅以日志无报错代替。

## 8. 回退和交接

若某项失败，按“武器 → 动作 → 状态机 / 配方 / 规则 → 实际资源路径”定位。恢复最小必要共享依赖，从留存原包重新生成到新批次，复测受影响的每把武器，并复跑精确 16 项集合检查。不能通过把完整原包加载回来让测试变绿。

本轮原实例一直保留原包，无需回退。以后若另获部署授权，先确认独立原包可读、哈希正确、用户已处理旧档物品、游戏已退出。只让一个版本进入加载路径。若需恢复，仅在本地获准环境中恢复原包和对应测试前存档，不把完整付费包带回公开发行物。

交付摘要写明：原包路径和复核值、保留副本位置、候选路径与哈希、16 项集合比对结果、原有与新增异常、共享资源举证、动态引用未决项、已做实测、待做实测、是否部署。未制作时写“仅审计”，不要虚报完成。
