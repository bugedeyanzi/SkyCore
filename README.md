# SkyCore

**SkyCore** — Minecraft 1.12.2 世界高度的底层核心 mod：把建筑高度从原版 256 提到 **1024**（64 段），架构预留到 **2048**（128 段）。

A from-scratch 1.12.2 world-height core mod. Default world height: **1024** blocks (64 sections); designed up to **2048** (128 sections, reserved).

**支持的版本 / Supported versions**

- ✅ Forge 1.12.2（原版 / vanilla Forge）
- ✅ Outlands
- ✅ Cleanroom 0.7.0 之前 / Cleanroom before 0.7.0
- ❌ Cleanroom 0.7.0 及以后 / Cleanroom 0.7.0 and later（无法启用：日志 4 行说明，游戏照常运行，不崩）

> ⚠️ 状态：**0.8.0** —— 段存储 + 高度判断 + 存档 + 网络 + 光照 + 服务端增量更新 + 客户端渲染 + 命令边界 + 生成 API + Nothirium 适配均已构建。**尚未实机验证**；OptiFine 不适配。

## 与 CaveBiomesAPI 的关系

- SkyCore 是**独立重写**，不是 CaveBiomesAPI 的 fork
- **不能与 CaveBiomesAPI 同时安装**（同一功能，后续版本会检测到并拒绝启动）
- 与 RTGP 无耦合

## 配置（`config/skycore.cfg`）

| 键 | 默认 | 说明 |
|---|---|---|
| `min_world_y` | `0` | 最小世界 Y（16 的倍数） |
| `max_world_y` | `1024` | 最大世界 Y（16 的倍数）；允许 256..2048，2048 为预留 |

## 命令

- `/skycore info` — 显示当前高度范围与段数

## 渲染 mod 兼容

- **Nothirium**：✅ 适配（0.8.0 起）。coremod 把 Nothirium 里写死原版「16 段」的 4 处换成运行时段数 `sectionCount()`：
  `WorldUtil.getSection`、`RenderChunk.markDirty`、`Direction$1.isFaceCulled`（DOWN）、`ChunkRenderManager.totalSections`。
  没装 Nothirium 时这些改写不会发生。
  - 注意：Nothirium 的竖向渲染窗口是「镜头所在段 ± 渲染距离（段）」（它自己的设计），站在低处时高过该窗口的部分要飞上去才看得到。
- **OptiFine**：❌ 不适配。检测到会在日志里打一行 warn。
- Celeritas 等其他渲染 mod：未适配。

## 路线图

| 阶段 | 内容 | 状态 |
|---|---|---|
| 0.0.1 | 骨架：配置 + API + 命令 + 加载器闸门 | ✅ |
| 0.1.0 | Chunk 段存储扩展（64 段，1024 高）+ coremod | ✅ |
| 0.2.0 | 存档（Anvil）扩展段 | ✅ |
| 0.3.0 | 网络：`SPacketChunkData` 段位图 int → long（整包替换） | ✅ |
| 0.4.0 | 光照扩展（enqueueRelightChecks 覆盖全部段） | ✅ |
| 0.5.0 | 服务端增量更新（PlayerChunkMapEntry 高处改动） | ✅ |
| 0.6.0 | 渲染（ViewFrustum 渲染格 16→64 段、RenderGlobal 256→maxY） | ✅ |
| 0.6.1 | 世界边界 / 杂项（命令 Y 限制、实体出生钳制） | ✅ |
| 0.7.0 | 生成 API（`ChunkHeightAPI`）+ 文档 | ✅ |
| 0.8.0 | 渲染 mod 适配：Nothirium（OptiFine 不适配） | ✅ |
| 1.0.0 | 2048 预留档（128 段） | ⏳ |

## 构建

GitHub Actions 自动构建（push 到 `main` 触发，产物在 Actions artifact）。构建环境是原版 Forge 1.12.2（Forge 14.23.5.2860，Java 8 字节码，Gradle 9.9.4 + RetroFuturaGradle 2.0.6）。

## API（给其他 mod）

见 [docs/API.md](docs/API.md)（中文）/ [docs/API.en.md](docs/API.en.md)（English）：
`WorldHeightAPI`（高度查询）与 `ChunkHeightAPI`（生成阶段写 256 以上方块）。

## 许可证

[SKYCORE LICENSE 1.1 (SKYCORE-1.1)](LICENSE.txt) —— 基于 GPL-3.0 骨架 + Section 2a（Excluded Parties，排除 Anthropic 等），不是 GNU GPL，也不是 OSI 开源许可（source-available）。
