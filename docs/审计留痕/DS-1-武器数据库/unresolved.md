# 未决项与待人工复核清单

> scan.py v2.0.0 自动生成。静态查不到的值一律为「待核」。

## 解析失败 / 缺失（2）

- [irons_artifice-1.21.1-1.2.0.jar] example_revolver — 有物品动画但语言键缺失，未列为武器
- [irons_artifice-1.21.1-1.2.0.jar] six_shooter_reversed — 有物品动画但语言键缺失，未列为武器

## 冲突（20）

- [embedded_default_vs_dir] -: mods/tacz-neoforge-1.21.1-1.2.0-hotfix2.jar!assets/tacz/custom/tacz_default_gun/ vs tacz/tacz_default_gun — 内嵌默认包与展开目录索引对比: 相同 70, 不同/缺失 0；tacz-pre.toml DefaultPackDebug=false 启动时内嵌覆盖默认包，运行时以哪个为准待实机核
- [identical_mirror] -: tacz/Cyber Armorer-1.1.5_for114-universal.zip vs tacz-converted/Cyber Armorer-1.1.5_for114-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计行
- [identical_mirror] -: tacz/T.R.O.L-The Roar Of Loong V4-universal.zip vs tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计行
- [identical_mirror] -: tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip vs tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计行
- [identical_mirror] -: tacz/[NPGP3.2]Release-universal.zip vs tacz-converted/[NPGP3.2]Release-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计行
- [identical_mirror] -: tacz/cataclysm_guns_1.0-universal.zip vs tacz-converted/cataclysm_guns_1.0-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计行
- [report_not_counted] -: tacz-converted/Cyber Armorer-1.1.5_for114-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/Cyber Armorer-1.1.5_for114-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/[NPGP3.2]Release-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/[NPGP3.2]Release-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/cataclysm_guns_1.0-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/cataclysm_guns_1.0-universal.report.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/tacz_default_gun-universal.report-1.json vs  — 转换报告不是枪包，不计入武器行
- [report_not_counted] -: tacz-converted/tacz_default_gun-universal.report.json vs  — 转换报告不是枪包，不计入武器行

## 静态覆盖边界

- 纯 Java 注册且既无 Better Combat weapon_attributes 也无武器标签的物品不在表内，需要进游戏注册表或 javap 才能确认。
- TaCZ 武器来自索引 JSON；模组武器来自武器标签与 Better Combat 属性；汇流候选来自标签与语言文件后缀匹配。
- 运行时加载顺序、生存可获得性、Lua 动态字符串拼接与脚本内条件注册无法静态确认，相关字段填「待核」。
- 多形态只登记 DS-1 已核反例（百机伞、新月玫瑰）；其它多 fire_mode 武器仅在 notes 标出，不猜测为多形态。
- 法杖/魔杖类归 faction_class=待核、weapon_type=待核。

