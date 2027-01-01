# 武器 / 护甲只读扫描报告（阶段 D-1 底座）

> 工具 tools/weapon-registry/scan_weapons.py v1.0.0；只读实例，未构建、未改 Java。

## 统计

- 武器行: 495（唯一 activity key 495）
- 按来源: minecraft=16, mod=247, tacz=232
- 按系别: 机兵=232, 浪人=263
- 按玩法类型: 多形态=2, 弓箭=42, 枪械=227, 近战=224
- 按阶段: S0=45, S1=87, S2=81, S3=94, S4=84, S5=104
- 按档位: 低白板高元素=163, 均衡=164, 高白板低元素=168
- 按元素等级: 1=47, 2=98, 3=171, 4=115, 5=64
- 武器元素分布: fire=121 (24.4%), water=138 (27.9%), earth=127 (25.7%), ender=109 (22.0%)
- 剑技资格(是): 210
- 护甲生成行: 209；vanilla_defaults 保留 13 条；CSV 护甲行 222；原始重叠键 0
- 护甲元素分布: fire=41 (19.6%), water=51 (24.4%), earth=59 (28.2%), ender=58 (27.8%)
- 护甲阶段: S0=21, S1=32, S2=27, S3=44, S4=41, S5=44
- 护甲等级: 1=53, 2=71, 3=85
- 活跃 JAR: 240；.disabled: 7；weapon_attributes: 142
- ReliableRemover 过滤: 汇流白名单 82 条；剔除已删汇流武器 333 / 护甲 342；通用黑名单跳过 0
- 生成 JSON: 武器 495 键，护甲 209 键；与 vanilla_defaults 重键 0

## 枪包 SHA-256 与转换目录

- tacz/Cyber Armorer-1.1.5_for114-universal.zip | sha256=4509e90c80f171c9695d1754284c9d9e29dbf86e4682ac2a415307fac2d91108 | pack {'base_guns': 35, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip | sha256=926dc6ee44b3685333dc752522d202cfd0d32d96e28129bb0d7be55388de077a | pack {'base_guns': 16, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz/T.R.O.L-The Roar Of Loong V4-universal.zip | sha256=14bdce8ef6527128d9549af18cd003bc09ff04faa1907a2e64b23228d3c58f5f | pack {'base_guns': 61, 'overlay_guns': 0, 'melee': 5, 'missing_data': 0}
- tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip | sha256=986b818b46345fa17c0e329cd141934851d2c784c5208ca58655fca9f92a4e7d | pack {'base_guns': 19, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz/[NPGP3.2]Release-universal.zip | sha256=8f4936ccc33a79a5bda67a0ac7f41fbd76b568bdcb577400743e243d9a404591 | pack {'base_guns': 18, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz/cataclysm_guns_1.0-universal.zip | sha256=1ff80130a16748061003d3ed3d426d5fc9451e089a1e5006badd3e2fe2ffeb53 | pack {'base_guns': 8, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz/tacz_default_gun | sha256=3c74ca86ab8c25e0f9047974662d0f49ee9f54046dc1703ed9188853b35b8c8d | pack {'base_guns': 70, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- tacz-converted/Cyber Armorer-1.1.5_for114-universal.report-1.json | sha256=c9ec7aa9b5f4489b66f3217ab66d49cf93ab8cf6676e616a01721ea708761909 | report
- tacz-converted/Cyber Armorer-1.1.5_for114-universal.report.json | sha256=5df5f52405670b7646e04a6e153c45426ad12479523aae751a8852f7906d8536 | report
- tacz-converted/Cyber Armorer-1.1.5_for114-universal.zip | sha256=4509e90c80f171c9695d1754284c9d9e29dbf86e4682ac2a415307fac2d91108 | converted
- tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report-1.json | sha256=ded2902412be10ddaeb72c8ba53a5660cd4600e7ace68d48cbe4ee00ea7440e9 | report
- tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report.json | sha256=40fba568b23d8de7caedac1f410badb4720333b2b0620da4a51902d997f52691 | report
- tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.zip | sha256=14bdce8ef6527128d9549af18cd003bc09ff04faa1907a2e64b23228d3c58f5f | converted
- tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report-1.json | sha256=b62f747a219796fc1704a8a07f68995f38d767b5ce18d62a37c424f634bebfd8 | report
- tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report.json | sha256=93bb6ddf42175b7fb3826fcbaa006543a7d931202c5b162a2611172f782106bd | report
- tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip | sha256=986b818b46345fa17c0e329cd141934851d2c784c5208ca58655fca9f92a4e7d | converted
- tacz-converted/[NPGP3.2]Release-universal.report-1.json | sha256=1a9a998602e131451afe2ae831a9d140db602c79413e3651f8fb6cf0a63b6759 | report
- tacz-converted/[NPGP3.2]Release-universal.report.json | sha256=aae1b4757f3e30bcc7e869c85966366828be42796905a3a813afd4bfb684fa97 | report
- tacz-converted/[NPGP3.2]Release-universal.zip | sha256=8f4936ccc33a79a5bda67a0ac7f41fbd76b568bdcb577400743e243d9a404591 | converted
- tacz-converted/cataclysm_guns_1.0-universal.report-1.json | sha256=f07eef06f3514f85d4d1c821d47f9124095001ac3b3c543439089546ad90844d | report
- tacz-converted/cataclysm_guns_1.0-universal.report.json | sha256=0acfa117cfeae1ff19bdf40e02ccc58a22368a010cbf3e331e21f4271aaf2361 | report
- tacz-converted/cataclysm_guns_1.0-universal.zip | sha256=1ff80130a16748061003d3ed3d426d5fc9451e089a1e5006badd3e2fe2ffeb53 | converted
- tacz-converted/tacz_default_gun-universal.report-1.json | sha256=6020e76dd0d59626c92a317a020bdfa8a32932e7e31b70720c0053de1a484230 | report
- tacz-converted/tacz_default_gun-universal.report.json | sha256=6020e76dd0d59626c92a317a020bdfa8a32932e7e31b70720c0053de1a484230 | report

## 冲突 / 未决（65）

- [report_not_counted] -: tacz-converted/Cyber Armorer-1.1.5_for114-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/Cyber Armorer-1.1.5_for114-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [identical_mirror] -: tacz/[同名原包] vs tacz-converted/Cyber Armorer-1.1.5_for114-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计数 (sha256=4509e90c80f171c9695d1754284c9d9e29dbf86e4682ac2a415307fac2d91108)
- [report_not_counted] -: tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [identical_mirror] -: tacz/[同名原包] vs tacz-converted/T.R.O.L-The Roar Of Loong V4-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计数 (sha256=14bdce8ef6527128d9549af18cd003bc09ff04faa1907a2e64b23228d3c58f5f)
- [report_not_counted] -: tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [identical_mirror] -: tacz/[同名原包] vs tacz-converted/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计数 (sha256=986b818b46345fa17c0e329cd141934851d2c784c5208ca58655fca9f92a4e7d)
- [report_not_counted] -: tacz-converted/[NPGP3.2]Release-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/[NPGP3.2]Release-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [identical_mirror] -: tacz/[同名原包] vs tacz-converted/[NPGP3.2]Release-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计数 (sha256=8f4936ccc33a79a5bda67a0ac7f41fbd76b568bdcb577400743e243d9a404591)
- [report_not_counted] -: tacz-converted/cataclysm_guns_1.0-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/cataclysm_guns_1.0-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [identical_mirror] -: tacz/[同名原包] vs tacz-converted/cataclysm_guns_1.0-universal.zip — 与 tacz 原包 SHA-256 相同，镜像副本，不重复计数 (sha256=1ff80130a16748061003d3ed3d426d5fc9451e089a1e5006badd3e2fe2ffeb53)
- [report_not_counted] -: tacz-converted/tacz_default_gun-universal.report-1.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [report_not_counted] -: tacz-converted/tacz_default_gun-universal.report.json vs - — 转换报告不是枪包，不计入武器行 (文件名含 .report)
- [duplicate_item_across_jars] kaleidoscope_cookery:baozi: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:beef_meatball_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:beef_noodle: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:borscht: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:braised_beef: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:braised_beef_rice_bowl: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:braised_beef_with_potatoes: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:caterpillar: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:chicken_and_mushroom_stew: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_cow_offal: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_cut_small_meats: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_lamb_chops: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_meatball: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_pork_belly: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:cooked_rice: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:donkey_burger: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:dumpling: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:egg_fried_rice: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:fearsome_thick_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:fish_flavored_shredded_pork: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:fish_flavored_shredded_pork_rice_bowl: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:fried_egg: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:green_chili: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:hui_noodle: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:lamb_and_radish_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:lettuce: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:mantou: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:meat_pie: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:pork_bone_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:pufferfish_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:raw_cow_offal: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:raw_cut_small_meats: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:raw_lamb_chops: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:raw_meatball: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:raw_pork_belly: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:red_chili: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:samsa: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:sashimi: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:scramble_egg_with_tomatoes: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:scramble_egg_with_tomatoes_rice_bowl: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:seafood_miso_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:stir_fried_pork_with_peppers: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:stir_fried_pork_with_peppers_rice_bowl: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:sweet_and_sour_pork: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:sweet_and_sour_pork_rice_bowl: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:tomato: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:udon_noodle: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)
- [duplicate_item_across_jars] kaleidoscope_cookery:wild_mushroom_rabbit_soup: [森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar;[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar vs - — 同一物品 ID 出现在多个模组 JAR，只计一行 (models/item)

## 分配口径

- 阶段 S0-S5：优先物品 ID/中文名关键词（材质/主题），无命中时按 SHA-256 稳定桶加权分布（15/20/20/18/15/12%）。这是待人工复核的占位阶段，不是游戏内获取进度。
- 档位：SHA-256 稳定三分（高白板低元素 / 均衡 / 低白板高元素）；名义白板系数 1.10 / 1.00 / 0.90，元素等级按阶段取 (1,2,3)/(1,2,3)/(2,3,4)/(2,3,4)/(3,4,5)/(3,4,5)。
- 反超校验：弱点 0.5 且抑制 3 级(×1.45)时，低白板高元素相对高白板低元素为 +34.3%(1 vs 3)、+34.8%(2 vs 4)、+34.4%(3 vs 5)，落在 25%-35% 区间。
- 元素：SHA-256 稳定分桶，单元素达到 40% 时按稳定排序迁移到最少元素；武器等级 1-5，护甲单件 1-3。
- 排除：法杖/魔杖/鞭子/溜溜球/回旋镖/箭矢/弹药/手雷/标枪/镐铲锄等投掷与工具；护甲排除纹饰变体(_trim)与马/狼盔甲。
- 静态边界：纯 Java 注册且无标签/无模型的物品无法静态识别；中文名缺失为 待核。

