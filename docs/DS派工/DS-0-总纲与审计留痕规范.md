# DS-0 · 总纲与审计留痕规范

本规范适用于所有交给 DS（大肥鱼）执行的只读数据审计、建表与静态排查任务（`DS-1` ～ `DS-4`）。**每一份任务都必须先读完本文再开工**。

## 1. 环境与路径基线

| 项目 | 绝对路径 / 事实 |
| --- | --- |
| 工作区根目录 | `E:/volans/Documents/GitHub/lensouls` |
| 镜魂主模组仓库（git） | `E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1` |
| 整合包实例根目录 | `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer` |
| 运行环境 | Minecraft `1.21.1` / NeoForge `21.1.268` / 当前 `mods/` 下约 `238` 个 JAR |
| 镜魂现行部署包 | `lensouls-1.8.372.jar`（汇流精简 B～H 批已部署，待玩家实机验收） |

**Windows 路径注意事项**：
- PowerShell 访问包含 `[` 或 `]` 的目录/文件名（例如 `[独特武装]Exception Armorer...`、`[探险者指南针]...`、`[灾变]...`）**必须使用 `-LiteralPath`**，否则会被当作通配符导致扫描结果为空。
- 推荐全部扫描逻辑直接用 Python 3 `pathlib` / `os` / `zipfile` 实现，天然规避 PowerShell 通配符与编码问题。

## 2. 绝对红线（违反任一条直接作废）

1. **严格只读**：禁止修改整合包实例内任何文件（`mods/`、`tacz/`、`tacz-converted/`、`config/`、`kubejs/`、`global_packs/`、`options.txt`、`logs/`、`saves/`）；禁止修改镜魂主仓库 Java/资源/构建文件；禁止修改 `gradle.properties`。
2. **输出目录隔离**：每个任务**只能写入**自己指定的 `E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/<任务目录>/`，不得改动已有文档或其他任务目录。
3. **禁止读取记忆库**：严禁读取、检索或参考 `E:/volans/Documents/GitHub/lensouls/.dsh-meow/memory.db`，以免过时口径误导。
4. **付费资源保护**：禁止把付费枪包「独特武装 Exception Armorer」的 Lua 脚本、模型 JSON、贴图、音频正文粘贴进任何报告或仓库。报告中只允许记录 ID、路径、字节数、SHA-256、计数、状态和简短摘要。
5. **版本控制与进程保护**：禁止 `git commit`、`git push`、`git checkout --`、`git reset --hard`；禁止启动/杀死 Minecraft 或 Java 游戏进程；禁止删除/清理 `.gradle/` 缓存。
6. **汇流精简口径**：汇流来世（`confluence`）目前处于实机验收中，后续名单仍可能调整。凡涉及 `confluence` / `terra_curio` 的条目，一律在相应标注列填 `候选(汇流)`，不得擅自拍板为终稿。
7. **文案规范**：平实陈述，不用「完美 / 无缝 / 强大」等词；阈值用符号写法（如 `maxHealth >= 200`）；「一次命中」写「单次」；严禁把静态推测写成「已实测通过」。

## 3. 强制留痕 5 件套（缺一项不算交卷）

每个任务目录必须同时交付以下 5 类产物：

### ① `scan.py`（可一键重跑的只读脚本）
- **仅使用 Python 3 标准库**（`zipfile`、`json`、`re`、`csv`、`hashlib`、`pathlib`、`subprocess`、`datetime`、`collections`、`tomllib` 等），不要引入第三方 pip 依赖。
- 必须支持命令行参数指定实例路径、仓库路径和输出目录，或自带明确顶部常量并可原样重跑。
- 输出必须**确定性排序**：所有 CSV 按主键字典序稳定排序，排除随机顺序，确保同一输入连续运行两次结果（除 `inputs.json` 时间戳外）字节一致。
- 解析 JSON 时需兼容 **UTF-8 BOM（`utf-8-sig`）** 以及 TaCZ 常见的 `//` 行注释与 `/* */` 块注释（注意不要误删字符串字面量里的 `//`）。

### ② `inputs.json`（输入指纹留痕）
记录本次扫描的全部源头指纹，供未来增删模组时精准对比差异：
```json
{
  "task_id": "DS-1",
  "script_version": "1.0.0",
  "scanned_at": "2026-12-31T22:30:00+08:00",
  "instance_root": "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer",
  "repo_root": "E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1",
  "files": [
    {
      "rel_path": "tacz/...",
      "size_bytes": 12345,
      "sha256": "...",
      "mtime_iso": "..."
    }
  ]
}
```
注：如果输入文件非常多（如 238 个 JAR），`inputs.json` 必须完整列出每个参与扫描的文件，禁止省略为「共 238 个文件」。

### ③ 结构化数据表 CSV（UTF-8-SIG）
- 编码统一为 **`utf-8-sig`**（带 BOM，方便 Excel 直接双击打开不乱码），换行符统一 LF 或 CRLF 但不得混用。
- **每行必须包含 `evidence_source` 列**，写明该行结论来自哪个具体文件 + 字段/行号/类名（例如 `tacz/[独特武装].../data/exception_armorer/data/guns/tactical_bow_data.json::ammo` 或 `BossTierLoader.java:42`）。
- 静态无法确认的值统一填 **`待核`**（或按表要求留空），**严禁凭中文翻译名、文件名前缀或常识猜测**。

### ④ `unresolved.md`（异常与待核清单）
单独记录所有：
- 读取或解析失败的文件（含路径与具体报错原因）
- 同 ID 重复定义或跨层冲突条目
- Lua 动态字符串拼接、反射调用或纯 Java 硬编码导致无法静态解析的条目
- **严禁 `try: ... except: pass` 静默吞报错。**

### ⑤ `AUDIT.md`（一页纸交接验收单）
必须包含以下 5 节：
1. **重跑命令与预期退出码**（完整 PowerShell 命令）。
2. **总数守恒核对**（例如：扫描输入总量 = 已分类数 + 排除数 + 未决数，逐项对账）。
3. **10 条人工抽检锚点**：挑选 10 条代表性记录（必须包含边界案例/反例），给出 `ID + 目标字段值 + 原文件精确位置`，方便审计员 3 分钟内用脚本或 `javap` 反查验真伪。
4. **已知静态局限**（例如：纯 Java 注册未声明标签的物品、需要进游戏注册表才能最终确认的实体 ID、未读取运行期 NBT）。
5. **已做 / 未做清单**：如实列清本轮做了什么、没有做什么，绝不虚报「全部覆盖」或「实机通过」。

## 4. 后期审计方式（DS 请按此自检）

审计员收卷后将按两步抽查：
1. 原样重跑 `scan.py`，对比输出 CSV 与 `AUDIT.md` 计数是否完全一致；
2. 沿 `AUDIT.md` 的 10 条锚点及随机抽样 5~10 行，对照真实 JAR/ZIP/TOML/JSON/`javap` 反查 `evidence_source`。

任何「脚本里没实现、表格里却手抄填了值」或「把待核猜成确定值」的情况都会在审计中被检出并退回。
