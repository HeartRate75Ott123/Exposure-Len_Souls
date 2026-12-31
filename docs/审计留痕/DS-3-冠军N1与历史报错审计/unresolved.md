# DS-3 未决项（unresolved）

生成时间：2026-12-31T22:32:56+08:00；扫描脚本：scan.py v1.1.0。

## 读取/解析失败留痕（禁止静默吞报错）
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\[越肩视角重制] ShoulderSurfing-NeoForge-1.21.1-5.0.10.jar!assets/shouldersurfing/lang/en_us.json (lang json) -> JSONDecodeError: Invalid control character at: line 376 column 100 (char 35143)
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\[越肩视角重制] ShoulderSurfing-NeoForge-1.21.1-5.0.10.jar!assets/shouldersurfing/lang/zh_cn.json (lang json) -> JSONDecodeError: Invalid control character at: line 370 column 84 (char 26724)
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\fancytoasts-neoforge-1.21.1-1.4.7.jar!assets/fancytoasts/lang/en_us.json (lang json) -> JSONDecodeError: Expecting property name enclosed in double quotes: line 2 column 3 (char 5)
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\fancytoasts-neoforge-1.21.1-1.4.7.jar!assets/fancytoasts/lang/zh_cn.json (lang json) -> JSONDecodeError: Expecting property name enclosed in double quotes: line 2 column 3 (char 5)
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\ParticleEffects-1.5.0+1.21.1+neoforge.jar!assets/particle_effects/lang/en_us.json (lang json) -> JSONDecodeError: Invalid control character at: line 4 column 165 (char 385)
- E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer\mods\ParticleEffects-1.5.0+1.21.1+neoforge.jar!assets/particle_effects/lang/zh_cn.json (lang json) -> JSONDecodeError: Invalid control character at: line 4 column 132 (char 288)

## 规范文件
- 已读 DS-0-总纲与审计留痕规范.md、DS-3-Champions只读诊断与历史报错大扫除施工书.md（两份文件于 22:22 落盘后补读并按其列名/枚举重新生成产物）。
- 已读 武器套装与生物数值·施工指南.md 第 5 节 N1。

## 需运行时复验（静态无法证明）
- 冠军实体 ID 是否真实注册：静态只比对 mods 命名空间与实体语言键，最终以运行时实体注册表 BuiltInRegistries.ENTITY_TYPE / getOptional 求差为准；日志 latest.log:L4044 有 1 条 Champions Invalid identifier，具体命中项待运行时确认。
- 任务书物品/实体/结构/进度 ID：静态来源为 mods jar 与原版 jar 的资源路径及 en_us/zh_cn 语言键，动态注册（KubeJS/数据驱动）ID 可能误报或漏报，需运行时注册表复验。
- 按键：options.txt 记录的是当前生效绑定（含默认值），模组默认键位未从字节码反编译；冲突以游戏内按键界面为准。
- 配方错误行已尽力追溯来源文件；未命中的配方 ID（KubeJS 动态生成或 jar 内非标准路径）需运行时 /reload 或 KubeJS 日志复验。
- 汇流精简已解绑 12 项的口径：options.txt 当前 confluence.* 未绑定条目共 14 项（见 AUDIT.md 速览表），与「12 项」基线不一致，待核。

## 未覆盖范围
- 未读取 .dsh-meow/memory.db（红线）。
- 未修改任何实例文件、未改包、未部署、未 commit/push。
- 未分析旧日志（logs/*.log.gz、debug.log）与 crash-reports 内容，仅记录文件名与时间。
- 未反编译模组 jar 求默认按键，未对运行时实体属性/血量做求值（N1 静态范围）。

## 统计快照
- inputs_files: 687
- mods_jars: 238
- vanilla_jars: 2
- champions_rows: 63
- champions_full_rows: 224
- entities_total: 224
- range_inverted: 42
- duplicate_entity: 1
- possible_missing: 4
- champions_refs: 14
- log_rows: 838
- log_lines: 4957
- log_raw_events: 3811
- log_selected: 1286
- raw_error_warn: 1257
- raw_error: 505
- raw_warn: 752
- raw_fatal: 0
- info_parse: 29
- occurrence_sum: 1286
- log_by_cat: {'不影响运行的警告': 240, '第三方模组自身问题': 378, '已删除模组残留': 38, '配方格式错误': 181, '明确失效的旧 ID': 1}
- log_raw_by_cat: {'不影响运行的警告': 245, '已删除模组残留': 38, '明确失效的旧 ID': 1, '第三方模组自身问题': 821, '配方格式错误': 181}
- ftb_rows: 179
- ftb_files: 28
- ftb_refs: 1647
- ftb_ok: 物品=1415, 进度=17, 实体=35, 结构=1
- ftb_chapter_rows: 178
- ftb_table_rows: 1
- key_rows: 97
- bindings_total: 286
- non_unknown: 160
- unknown_binds: 126
- duplicate_groups: 40
- key_priority_single: 6
- key_ledger: 41
- key_stale: 9
- confluence_unknown: 14
