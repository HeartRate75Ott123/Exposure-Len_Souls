# DS-7 武器面板与数值公式审计 · AUDIT

本文件由 `scan.py` 自动生成；所有计数与 CSV 同源，静态结论，未做实机验证。

## 1. 重跑命令与预期退出码

```powershell
python "E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-7-武器面板与数值公式审计/scan.py" --instance "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer" --repo "E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1" --out-dir "E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-7-武器面板与数值公式审计"
echo "exit=$LASTEXITCODE"  # 预期 exit=0
```

脚本仅依赖 Python 3 标准库与系统 `javap`；重复运行时除 `inputs.json` 的 `scanned_at` 外，其余输出文件字节一致。

## 2. 总数守恒核对

### 武器（495 行）

- 来源：mod=247 / tacz=232 / minecraft=16
- 提取状态：完整=311 / 部分待核=4 / 全待核=180（合计 495）

### 防具（222 行）

- 提取状态：完整=76 / 部分待核=0 / 全待核=146（合计 222）

### 核心公式（扫描文件 20 个 = 18 Java + 2 JSON）

- 汇总条目=975；storage_layer：java_hardcoded=828 / config_default=37 / json_data=110
- 按系统：伤害结算=37; 借体伤害=17; 借体类型倍率=39; 元素伤害=8; 元素抑制=35; 双防减伤=14; 实体属性缩放=5; 弹幕流派=126; 强化=24; 强化材料=32; 旧弹幕/照片弹幕=250; 次元枪=78; 浪人剑技=70; 虚与实流派=67; 配置默认值=37; 阶段基线=78; 阶级压制=12; 饰品/照片=3; 首领治疗软上限=23; 魂系DOT=20

### 分阶段（S0–S5）真实静态 DPS 分布（sustained_dps_static）

| stage | 有效数 | P25 | 中位数 | P75 | 最小 | 最大 |
| --- | --- | --- | --- | --- | --- | --- |
| S0 | 37 | 35.09 | 45.90 | 85.83 | 11.05 | 902.89 |
| S1 | 60 | 16.11 | 41.38 | 60.70 | 5.60 | 859.19 |
| S2 | 56 | 26.67 | 52.70 | 111.60 | 2.94 | 2863.64 |
| S3 | 48 | 21.79 | 46.19 | 61.24 | 7.20 | 2400.00 |
| S4 | 42 | 34.35 | 49.40 | 117.10 | 8.38 | 777.33 |
| S5 | 68 | 8.00 | 9.55 | 36.74 | 3.60 | 4786.20 |

- 离群条目（sustained 最高 5 条）：trol:m870s(S5)=4786.20; pgp:mk1887(S2)=2863.64; cataclysm_guns:storm(S3)=2400.00; exception_armorer:centumbrella_mk1(S3)=2160.00; exception_armorer:breakthrough_mk1(S2)=1828.57
- 离群条目（sustained 最低 5 条）：tacz:m320(S2)=2.94; minecraft:mace(S5)=3.60; exception_armorer:tactical_bow(S2)=4.35; eternal_starlight:underminer(S5)=4.80; tacz:rpg7(S2)=5.56

## 3. 10 条人工抽检锚点

1. `tacz:aa12`：single_hit_damage=30, pellet_count=10, rate_per_sec=5.8333, mag_size=8, reload_sec=3.65, armor_ignore_or_pen=0, crit_or_headshot_mult=1.33, burst_dps=1750, sustained_dps=477.9516；evidence=tacz/tacz_default_gun!data/tacz/data/guns/aa12_data.json::bullet.damage
2. `exception_armorer:arc_maul`：single_hit_damage=10, pellet_count=8, rate_per_sec=3, mag_size=1000, reload_sec=0, armor_ignore_or_pen=0.2, crit_or_headshot_mult=1.5, burst_dps=240, sustained_dps=240（付费资源：仅数值与路径，未输出脚本/模型/贴图/音频正文）；evidence=tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/arc_maul_data.json::bullet.damage
3. `trol:compound_bow`：single_hit_damage=9, pellet_count=5, rate_per_sec=0.8333, mag_size=1, reload_sec=0.5, armor_ignore_or_pen=0.25, crit_or_headshot_mult=1.5, burst_dps=37.5, sustained_dps=26.4706（5 把 index/melee 的解析状态见 unresolved.md）；evidence=tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/compound_bow_data.json::bullet.damage
4. `cataclysm:ancient_spear`：single_hit_damage=8.5, pellet_count=1, rate_per_sec=1.4, mag_size=, reload_sec=, armor_ignore_or_pen=0, crit_or_headshot_mult=1, burst_dps=11.9, sustained_dps=11.9；evidence=mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$171 :: createAttributes(8.5,-2.6)
5. `eternal_starlight:amaramber_axe`：single_hit_damage=8, pellet_count=1, rate_per_sec=0.8, mag_size=, reload_sec=, armor_ignore_or_pen=0, crit_or_headshot_mult=1, burst_dps=6.4, sustained_dps=6.4；evidence=mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$757 :: createAttributes(Tier,6,...)+tierBonus=2
6. `legendary_monsters:axe_of_lightning`：single_hit_damage=待核, pellet_count=待核, rate_per_sec=待核, mag_size=, reload_sec=, armor_ignore_or_pen=待核, crit_or_headshot_mult=待核, burst_dps=待核, sustained_dps=待核；evidence=mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$61 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.Axe_Of_LightningItem#getDefaultAttributeModifiers): 12*ModConfig$MobConfig.AxeOfLightningDamageMultiplier,-2.8*ModConfig$MobConfig.AxeOfLightningSpeedMultiplier; ctor_refs=ModToolTiers.Lightning
7. `l2archery:eagle_bow`：single_hit_damage=待核, pellet_count=待核, rate_per_sec=待核, mag_size=, reload_sec=, armor_ignore_or_pen=待核, crit_or_headshot_mult=待核, burst_dps=待核, sustained_dps=待核；evidence=mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$6 :: ctor_refs=LangData.FEATURE_PIERCE_ARMOR
8. `irons_artifice:arquebus`：single_hit_damage=待核, pellet_count=待核, rate_per_sec=待核, mag_size=, reload_sec=, armor_ignore_or_pen=待核, crit_or_headshot_mult=待核, burst_dps=待核, sustained_dps=待核；evidence=mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$5 :: ctor_refs=Guns.ARQUEBUS
9. `confluence:bee_keeper`：single_hit_damage=待核, pellet_count=待核, rate_per_sec=待核, mag_size=, reload_sec=, armor_ignore_or_pen=待核, crit_or_headshot_mult=待核, burst_dps=待核, sustained_dps=待核，confluence_candidate=候选(汇流)；evidence=mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.item.sword.BeeKeeperItem.<init> :: ctor_refs=LibEffects.CONFUSED,ModTiers.UNBREAKABLE
10. 护甲/魔抗常数（K_A / K_T，实际由 Config 读取）：DualDefenseHandler.java 70: float mult = (float) (kA / (kA + effA)); | 91: return (float) (kT / (kT + effT));；Config.java 默认值: 292: .defineInRange("armorCurveK", 40.0, 5.0, 200.0); ; 296: .defineInRange("toughnessCurveK", 30.0, 5.0, 200.0);

## 4. 已知静态局限

- 未计算游戏内附魔、药水、饰品、照片词条、弹道散布、距离衰减（TaCZ damage_adjust 仅在 notes 摘要）、护甲动态交互。
- TaCZ 带 Lua 脚本的武器：数值取 JSON 静态面板，脚本正文未读取/未执行，运行期可能改写；明细见 unresolved.md。
- 模组武器/防具依赖 `javap` 静态字节码解析；动态公式、外部表未命中或找不到注册项的条目标 `待核`。
- 原版数值按 MC 1.21.1 标准表填写，未在实例客户端 JAR 上逐项 `javap` 复核。
- 护甲套装/被动效果仅静态可见部分，未填的为 `待核`/空。

## 5. 已做 / 未做清单

已做：读取 weapons_master.csv(495) 与 armors_master.csv(222)；解析 7 个 TaCZ 源（232 行）并比对 tacz-converted 5 个镜像 zip（SHA-256 与原包相同，无差异）；用 javap 静态解析 247 个模组武器与 222 个防具的注册/材质字节码（可还原的写入数值，其余填 待核）；weapons_master 的 lensouls-1.8.378.jar 不存在，按实例实际部署 lensouls-1.8.393.jar 解析；登记 18 Java + 2 JSON 的数值常数/公式；输出 3 张 CSV、inputs.json、unresolved.md、本文件。

未做：未修改任何源码/数据/实例文件；未运行 Gradle；未做 git commit/push；未启动客户端做实机验证；未读取记忆库。
