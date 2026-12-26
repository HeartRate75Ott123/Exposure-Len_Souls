# N 公司 2 级员工动作重制交接 · 2026-12-26

## 现场与边界

- 主仓库为 lensouls-template-1.21.1。反重力对话《N公司2级员工重制方案》，第 55 步明确了撤步、闪步、滑步、瞬移和攻击前移。原作参考为 D 盘视频目录下的 2026-12-25 20-02-20.mp4，重点看 12.90～14.27 秒和 26.65～27.87 秒。尚无本版 Minecraft 实录。
- 工作区已有大量其他改动，包括员工动画、实体、特效及版本文件。只做 compileJava，不升级版本、不覆盖实例、不提交。不要对整个工作区执行恢复或全量提交。
- 通过项目 Blockbench Studio 桥接 3005 热推，桌面项目显示 staff，选中 flash_right。回读 12 组、17 段动画、1 张贴图。以当前游戏资源和 BB 最新手改为准。再次推送前先拉取现场并比较。
- 本机 .tmp/staffBefore.bbmodel 是推送前副本，.tmp/staff.bbmodel 是推送稿，.tmp/staffLive.bbmodel 是回读稿。临时目录未纳入版本控制。不要直接重跑 .tmp 下的一次性修改脚本，会覆盖后续手改。

## 动作关键点

资源位于 src/main/resources/assets/lensouls 下的 geo/entity 和 animations/entity，文件前缀 level2_staff_boss。原 idle 数据保持一致。all 控制上下起伏，腿部 position 补偿压踏，水平移动交给服务端。真实横移距离受碰撞、延迟和目标距离影响。Grip 位于右臂和 chest 之间，Impact 与 Lens 是包体子骨骼。更换包体几何后同步调整 Level2StaffFx.sampleCase 的局部采样点。

| 动作 | 总 tick | 关注时刻 |
|---|---:|---|
| strafe_left/right/back | 28 | 5～22 缓速调整 |
| flash_left/right | 14 | 1 压踏，3～4 爆发，6 接地，8～12 回弹 |
| slide_left/right | 12 | 4 速度峰值，低重心制动 |
| dash_pursuit | 14 | 3～6 前冲，近身限速 |
| corner_point | 30 | 8、20 横扫与反击 |
| weighted_bash | 46 | 10 下砸，23 横扫，34 回旋命中，根骨骼保持 -360° 至片尾 |
| enframe_subject | 59 | 7 横扫，11 后撤，47 快门 |
| snapshot_counter | 23 | 9 快门 |

## 代码与复查顺序

1. Level2StaffBossAnimations 管理共享速度曲线和攻击锁向区间。Level2StaffBossEntity 与 Level2StaffCloneEntity 在第 9 tick 起允许落地近身转攻击，NCorpCoopDirector 调整了攻击权超时。假身出场保留 19 tick。注意检查双人交叉快门和连续侧闪后的转向。
2. 两个 Renderer 从 chest 骨骼采样，跳过 Iris 阴影遍。NCorpVfxPacket 的挥击 extraId 低两位为样式，其余为实体 ID。Level2StaffFx 保存近期包底轨迹，采样不足回退预设弧光。快门锥原点优先取镜头，缺样回退服务端位置。
3. 先在 BB 以 0.25 倍速检查左右侧闪、落地、横扫和回旋接撤步，再进游戏以正常速度检查近墙、变向、目标绕背和多人延迟。BB 只显示局部动画，无法验证服务端水平位移、判定和 Iris。
4. 17 段首帧逐骨核对 Idle。BB 回读基础审计 0 问题，地面容差 0.9 像素，原 Idle 最低约 -0.87 像素。未做全骨骼两两碰撞证明。重击第 23 tick 的 Impact 正运动学采样约为前方 1.39 格、右侧 0.11 格、高 1.21 格。近战沿用技能范围并增加朝向、视线和高度检查，仍需实测判定与手感。
5. 命中停势烘焙在时间轴里，挥空同样停势。收势按距离提前衔接，未新增每个招式组合的专用过渡动画。优先检查极近距离换招、低帧率拖尾和被打断后的整圈回转。
6. 本机 Gradle 默认缓存路径与外部 jar 关闭权限受限。使用 Gradle 9.2.1、项目 build/gradle332 作为 GRADLE_USER_HOME，执行 compileJava -I .tmp/staff.gradle --offline --no-configuration-cache。临时 init 脚本仅将外部编译依赖复制到 build/staff-check，未改仓库构建配置。日志见 .tmp/staff_compile.log。
