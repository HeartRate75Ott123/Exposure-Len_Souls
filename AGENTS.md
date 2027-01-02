# AGENTS.md

镜魂（Len Souls）—— NeoForge 1.21.1 模组，Exposure 相机生态扩展。
**仓库根 `lensouls-template-1.21.1/`（git）；工作区根 `E:\volans\Documents\GitHub\lensouls\` 是多项目目录。**

代码是第一事实源；详细 `docs/` 索引与 19 条历史踩坑清单已移至 `docs/AGENTS-索引与纠正清单.md`，**涉及对应系统或排错时按需读取**。

## 偏好

- **先说结论，再给原因，用大白话**（我不看代码）。改完告诉我：动了哪几个文件、玩家会看到什么变化。
- **构建与部署**：遵循工作区根 `AGENTS.md`（单会话先升 `mod_version` 再 `build` 并删旧换新替换 `mods/`；多 Agent 并行只跑 `compileJava`；纯文档改动无需构建）。
- **构建成功就停手待命**：不要主动 commit / push，等我说「提交/推送」再做。
- **测试我跑，日志你读**。交付时不要写「请你看日志里有没有 X」；我说「测了」你就自己去 grep。
- 构建失败、且工作区还有别的没做完的改动 → **停手报告**，不要一边改一边反复构建。
- 动手前先给方案（2~3 个 + 明确推荐 + 各自的代价与预期行为），我点头后再写码。例外：「评估可行性，然后去做」→ 先简要给结论与代价，再直接做完。
- **别用提问把流水线停住**：能自己决定的先做完，真正要拍板的集中在末尾一次问清。
- 我说「只改 X」就只改 X。顺带发现的漂移写在回复里报告，不要顺手落盘。
- 视觉调参：3D 世界特效直接看实机效果，不强制做离线 2D 预览图或固定数量候选；2D 图标/静态界面需要对照时再出预览图（还原点名形态，过渡宁慢勿突）。
- 文案不要 AI 味（平实陈述，不写「完美/无缝/强大」）；阈值用符号写法（`精力值 <10%`）；「一次命中」写**单次**。
- 我在意 token/费用：别开后台自动轮次，别整篇拉无关日志。

## 资料在哪

| 要查什么 | 去哪 |
|---|---|
| 代码 / 资源 | `src/main/java/com/plumejade/lensouls/`；`src/main/resources/` |
| 文档索引与 19 条历史纠正 | `docs/AGENTS-索引与纠正清单.md`（按需读，不常驻） |
| 机制速查 / BOSS 登记 | `docs/机制与坑位.md`、`docs/首领清单.md` |
| 第三方 jar 真实签名 | `javap -p -c -cp libs/xxx.jar <全限定类名>`（**源码树 ≠ 运行时 jar**） |
| 实机日志 / 实例 mods | `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/logs/` 与 `mods/` |
| 汇流精简排查 / 完整版归档 | 摄影奇境实例当前使用精简版。动手前先读[汇流精简防呆手册](docs/汇流精简/防呆手册.md)，按 SHA-256 区分实例包与项目归档的完整版。 |
| 剧情 / 世界观外部设定 | `C:\Users\volans\Desktop\杂项\剧情设定`（现行参考 `世界线相关.docx`；`旧设/` 内既有沿用设定，也有与当前实装/规划有出入的旧稿，使用前须对照现行文档与代码，明细见 `docs/AGENTS-索引与纠正清单.md`） |
| DSH 专用记忆库 | `E:\volans\Documents\GitHub\lensouls\.dsh-meow\memory.db`（相对主仓库 `..\.dsh-meow\memory.db`）——**仅供 DSH 环境使用；Antigravity（反重力）会话不要读取、检索或参考该记忆库，防止过时口径误导** |

## 红线

**不用问，直接做**：读代码 / 读日志 / 跑构建并替换实例 `mods/` 里的 `lensouls-*.jar` / 改文档 / 按已确认方案改代码 / `javap` 核对。

**先问我**：commit、push、删或覆盖非代码资料、改 `Config` 默认值、换实例里除 lensouls 以外的模组 jar。

**绝对不做**：
- 不 commit、不 push（除非我明确说）。联网推送用系统 git，别用 DSH bash 自带的那份。
- 不碰 `mods/` 里别的 jar；`mods/` 里只准有**一个** `lensouls-*.jar`，替换时删旧换新，不留 `.jar.bak`。
- 不 `git checkout --` / `git reset --hard` / 删掉任何未提交的改动。
- 不改许可与署名（MIT；作者 **Plume Jade**；mod 描述中英双语）；不把密钥/token 写进任何文件。
- 构建前先递增 `gradle.properties` 的 `mod_version`；重启客户端/实例由我来，别替我杀进程。

## 高频致命坑（其余 16 条见 `docs/AGENTS-索引与纠正清单.md`）

1. **Mixin `@At` target**：手写选择器，**方法不带冒号，字段才带**（别从 `javap` 直接粘）。
2. **第三方交互先 `javap`**：源码树版本常常 ≠ 运行时 jar。
3. **GLSL 150 着色器**：避开内置函数名与保留字（写前查 `docs/GLSL不可用名索引.md`，噪声函数加前缀）。
