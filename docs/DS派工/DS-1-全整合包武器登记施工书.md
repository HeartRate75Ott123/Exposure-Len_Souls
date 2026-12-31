# DS-1 · 全整合包武器登记工具施工书

执行前请先读 [DS-0 总纲与审计留痕规范](DS-0-总纲与审计留痕规范.md) 及 [武器套装与生物数值·施工指南](../武器套装与生物数值·施工指南.md) 第 2 节。

- **输出目录**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-1-武器数据库/`
- **目标**：编写只读可重跑的 `scan.py`，摸清整合包里到底有哪些武器、来自哪一层、属于什么系别/玩法类型，以及是否存在多源冲突或已禁用项。**元素等级、装备阶段、最终倍率全部留空**。

## 1. 扫描范围（严格只读）

1. **TaCZ 原枪包目录 `tacz/`**：
   - 文件夹：`tacz/tacz_default_gun/`（基线约 70 个枪械索引）
   - 压缩包（6 个，PowerShell 须 `-LiteralPath`）：
     - `tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip`（基线 50）
     - `tacz/T.R.O.L-The Roar Of Loong V4-universal.zip`（基线 61 枪械索引 + 5 近战索引）
     - `tacz/Cyber Armorer-1.1.5_for114-universal.zip`（基线 35）
     - `tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip`（基线 19）
     - `tacz/[NPGP3.2]Release-universal.zip`（基线 18）
     - `tacz/cataclysm_guns_1.0-universal.zip`（基线 8）
   - 每个包内分别识别**基础层**（`data/<ns>/index/guns`、`index/melee` 等）与 **`compat_1_21_1` 覆盖层**（`compat_1_21_1/data/<ns>/...`）。
2. **TaCZ 转换目录 `tacz-converted/`**：
   - 仅用于记录转换状态（是否有对应转换 ZIP、是否有 `.report.json` / `.report-1.json` 报告及报告摘要）。
   - **硬规则**：`.report.json` 是转换报告，不是第二个枪包，**绝对不能**计入武器总数。转换产物 ZIP 与原包同 ID 时在 `conflicts.csv` 或 `source_layer` 中说明来源差异，不能简单累加。
3. **全部模组 JAR（`mods/*.jar`，约 238 个）**：
   - `data/*/weapon_attributes/*.json`（Better Combat 武器属性配置，含 `two_handed`、攻击范围等）
   - `data/*/tags/item/` 与 `data/*/tags/items/` 下与武器相关的标签（文件名匹配 `sword|bow|crossbow|weapon|gun|firearm|axe|spear|dagger|katana|blade|scythe|hammer|halberd|pike|trident|staff|wand`）
   - 重点专项扫描：`irons_artifice-1.21.1-1.2.0.jar`（Iron 武备火器与近战）、`DwarfsTyranny`、`ConfluenceOtherworld`、`L_Ender's Cataclysm`、`legendary_monsters`、`twilightforest`、`l2weaponry`（若存在）等，同时读取对应 `assets/<ns>/lang/zh_cn.json`（及 `en_us.json` 兜底）补中文名。
   - **静态覆盖边界**：纯 Java 注册且既无 Better Combat 配置也无武器标签的物品，不得靠脑补编造，必须在 `unresolved.md` 与 `AUDIT.md` 明示静态扫描的覆盖边界。
4. **KubeJS 与精简/隐藏状态**：
   - `kubejs/server_scripts/recipes.js`
   - `kubejs/server_scripts/confluence_slimming.js`
   - `kubejs/client_scripts/confluence_jei_hide.js`
   - `kubejs/startup_scripts/items.js`
   - 标记是否被禁用配方或 JEI 隐藏（找不到确切匹配时填 `待核`，不要误标）。

## 2. 分类硬规则（严禁只看原始 `type`）

| 字段 | 枚举值 | 判定规则 |
| --- | --- | --- |
| `faction_class`（系别） | `机兵` / `浪人` / `待核` | 全部 TaCZ 枪包武器（含枪包里的弓与近战）及 `gunsmithlib` 归 `机兵`；Iron 武备火器、原版/模组近战与弓箭归 `浪人`；法杖/魔杖/无法明确归属的归 `待核` |
| `weapon_type`（玩法类型） | `近战` / `弓箭` / `枪械` / `多形态` / `待核` | 结合索引目录、`data` 内弹药（`ammo`）、攻击字段、`lang` 名称与已知规则判定；不得机械照抄 TaCZ 原始 `type` |

**必须正确识别的已核反例（建议写入 `AUDIT.md` 抽检锚点）**：
1. `trol:compound_bow`、`trol:compound_bow_lv1`、`trol:compound_bow_lv2`：位于 `index/guns`，基础版原始 `type=rpg`，实际为 `机兵` / `弓箭`，三个 ID **分开登记**，不占独特武装名额。
2. `exception_armorer:tactical_bow`：原始 `type=rifle`，弹药 `exception_armorer:arrow`，实际为 `机兵` / `弓箭`。
3. 独特武装中的刀剑/长柄/钝器（例如 `cruncher_mk1`、`composite_sword_mk1`、`arc_maul`、`jumonji_yari_mk1`、`thermal_katana_mk1`、`blaze_force_greatsword`、`paired_transonic_blades`）：虽然放在 `index/guns`，实际为 `机兵` / `近战`（可核查弹药占位 `melee` 或 `core_centumbrella`）。
4. `exception_armorer:centumbrella_mk1`（百机伞）与 `exception_armorer:crescent_rose`（新月玫瑰）：实际为 `机兵` / `多形态`（形态切换不拆成新 ID）。
5. `irons_artifice:*` 火器：非 TaCZ，实际为 `浪人` / `枪械`。
6. **严禁只写底物 ID**：TaCZ 武器必须同时记录 `base_item_id`（例如 `tacz:modern_kinetic_gun`）与 `actual_weapon_id`（例如 `exception_armorer:centumbrella_mk1`），主键使用 `(source_system, namespace, weapon_path)`。
7. **独特武装 16 把选留状态标注**：参考 `docs/独特武装·16把授权选留表.md`，在 `release_status` 中区分 `计划保留(EA16)` / `计划排除(EA16)` / `源包存在` / `待核`。

## 3. 输出文件与精确列名

输出目录：`docs/审计留痕/DS-1-武器数据库/`

除 `scan.py`、`inputs.json`、`unresolved.md`、`AUDIT.md` 外，必须产出以下 3 张 CSV（UTF-8-SIG）：

### ① `weapons.csv`
固定列顺序：
`source_system,namespace,weapon_path,base_item_id,actual_weapon_id,zh_cn_name,source_file,source_layer,faction_class,weapon_type,modes,raw_tacz_type,ammo_id,better_combat_supported,two_handed,attack_damage_static,attack_speed_static,has_independent_energy,disabled_or_hidden,release_status,confluence_candidate,element_placeholder,tier_placeholder,sword_art_eligible,void_real_eligible,evidence_source,notes`

- `element_placeholder` 与 `tier_placeholder` **必须留空**（不填数值/元素猜测）。
- `sword_art_eligible` 与 `void_real_eligible`：无明确规则证据的填 `待核`（不得默认填「是」）。
- `attack_damage_static` / `attack_speed_static`：仅在 JSON/数据文件中存在明确字段时填写，否则填 `待核`。
- `confluence_candidate`：来源模组为 `confluence` / `terra_curio` 的填 `候选(汇流)`，否则留空。

### ② `conflicts.csv`
`actual_weapon_id,conflict_type,source_a,source_b,detail,evidence_source`

### ③ `overrides_template.csv`
`source_system,namespace,weapon_path,faction_class_override,weapon_type_override,release_status_override,sword_art_eligible_override,void_real_eligible_override,reviewer_note`
- 若输出目录已存在人工编辑的 `overrides.csv`，`scan.py` 重跑时只能读取它、不得覆盖它。

## 4. 自检与红线提醒
- 严禁把 `Exception Armorer` 的脚本/模型/贴图/音频正文导出到报告或仓库。
- `AUDIT.md` 必须列出各 TaCZ 枪包的精确索引计数（核对是否与指南基线 70/50/61+5/35/19/18/8 一致，有差异需解释原因，如 `compat_1_21_1` 或 `index/melee`）。
- 10 条抽检锚点必须包含上述 5 类反例 + 至少 1 条 `confluence` 候选 + 1 条 `kubejs` 禁用/隐藏项。
