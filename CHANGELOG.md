# SkyCore 更新日志 / Changelog

## 0.2.0 — 2026-12-30

Anvil 存档适配（读档段数组）。

- coremod 新增目标 `net.minecraft.world.chunk.storage.AnvilChunkLoader`：
  `readChunkFromNBT` 里的 `new ExtendedBlockStorage[16]` → `sectionCount()`（此前与 64 段长度不符，`setStorageArrays` 不拷贝 → 读档区块变空）
- 版本号 0.2.0

> ⚠️ 0.2.0 仍不能进游戏：网络包 `SPacketChunkData`（32 位段位图）还没适配（0.4.0）。

## 0.1.0 — 2026-12-30

> ⚠️ 0.1.0 不能用于实际游戏：网络包与 Anvil 存档补丁未做（会崩/丢区块数据）。

Chunk 段存储扩展（64 段 = 1024 高）—— 第一个 coremod 版本。

### coremod（IFMLLoadingPlugin + ASM，无 Mixin 依赖）

- **Chunk**
  - 构造函数：`storageArrays` / `entityLists` 从 16 段扩到 `SkyCoreHooks.sectionCount()`（默认 64）
  - `relightBlock`：去掉 `heightMap[...] & 255` 掩码（顶面高度可 >255）
  - `isEmptyBetween`：`256/255` → `maxY()/maxY()-1`
- **World**
  - `isOutsideBuildHeight`（func_189509_E）的 256 → `maxY()`
  - private `isAreaLoaded(int×6,boolean)` 的 256 → `maxY()`
  - `getLight(BlockPos)` / `getLight(BlockPos,boolean)` 的 256/255 → `maxY()/maxY()-1`
  - Forge 的 `canBlockFreezeBody` / `canSnowAtBody` 的 256 → `maxY()`
- **WorldProvider**
  - `getHeight()` / `getActualHeight()` 的 256 → `maxY()`（Forge 的 `World.getHeight()` 转发到这里）
- **ChunkCache**
  - `getBlockState` / `getLightForExt` / `getBlockLightOpacity` 等 3 处 256 → `maxY()`
- Cleanroom 0.7.0+：coremod 阶段直接跳过（不补齐字节码），和 LoaderGate 一致

### 配置

- `min_world_y` 固定 0（0.1.x 不支持负数，预留后续）
- `max_world_y` 默认 1024（64 段）；允许 256..2048

## 0.0.1 — 2026-12-29

- 骨架：配置 + WorldHeightAPI + `/skycore info` 命令 + LoaderGate（Cleanroom 0.7.0+ 无法启用）
- LICENSE：SKYCORE LICENSE 1.1（SKYCORE-1.1，改编自 RTGPCT-1.1）
