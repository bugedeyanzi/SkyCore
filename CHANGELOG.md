# SkyCore 更新日志 / Changelog

## 0.8.0 — 2026-12-31

Nothirium 渲染适配（OptiFine 不适配）。

- Nothirium 适配（coremod 改 Nothirium 自己的类；没装 Nothirium 时完全不生效）
  - `meldexun.nothirium.mc.util.WorldUtil.getSection(World,int,int,int)`：段号上限 `16` → `sectionCount()`（≥16 段不再返回 null）
  - `meldexun.nothirium.mc.renderer.chunk.RenderChunk.markDirty()`：段号上限 `16` → `sectionCount()`
  - `meldexun.nothirium.util.Direction$1.isFaceCulled(...)`（DOWN）：`sectionY >= 16` → `>= sectionCount()`
  - `meldexun.nothirium.mc.renderer.ChunkRenderManager.totalSections()`：F3 统计 `Math.min(r, 16)` → `Math.min(r, sectionCount())`
  - `Direction$2`（UP）里的 16 是 `getY() + 16`（段高），不动
- `SkyCore.preInit`：检测到 Nothirium 打一行 info；检测到 OptiFine 打一行 warn（OptiFine 不适配）
- 版本号 0.8.0

> ⚠️ 仍未实机；Nothirium 适配同样还没实机验证。

## 0.7.0 — 2026-12-31

生成 API + 文档。

- 新增 `skycore.api.ChunkHeightAPI`（给地形 mod 在生成阶段写高处方块）：
  - `setBlockState(chunk, x, y, z, state)` / `getBlockState(chunk, x, y, z)`（y 可 ≥ 256，段为空时自动创建）
  - `refreshHeightMap(chunk)` / `refreshSkylightMap(chunk)`（反射调 generateHeightMap / generateSkylightMap）
- `skycore.api.WorldHeightAPI` 扩展：`sectionStartY(int)`、`isSectionInRange(int)`、`clampY(int)`
- 文档：`docs/API.md`（中文）、`docs/API.en.md`（英文）
- 版本号 0.7.0

> ⚠️ 仍未实机；OptiFine / Nothirium 未适配。

## 0.6.1 — 2026-12-31

世界边界 / 杂项：把剩余写死 256 的地方接到 maxY。

- `CommandBase.parseBlockPos`（func_175757_a）：Y 参数范围 0..256 → 0..maxY（/fill /clone /testforblocks 等所有用坐标的命令都能填到高处）
- `CommandFill` / `CommandClone` / `CommandCompare` 的 execute（func_184881_a）：`< 256` → `< maxY()`
- `Entity.preparePlayerToSpawn`（func_70065_x）：`posY < 256.0D` → `< maxYDouble()`（出生点在高处的玩家不被钳到 256）
- 版本号 0.6.1（0.6.0 已发布，本批改动按补丁位走 0.6.1）

## 0.6.0 — 2026-12-31

渲染：客户端垂直渲染格 16 段 → 64 段。

- `ViewFrustum.setCountChunksXYZ`：`countChunksY = 16` → `SkyCoreHooks.sectionCount()`（64）
  - 垂直渲染格从 16 行(Grid) 变为 64 行，覆盖 Y 0..1023
  - min_world_y 固定 0，不需要原点偏移（0.1.x 只支持 min=0）
- `RenderGlobal`：
  - `getRenderChunkOffset`：`blockpos.getY() < 256` → `< maxY()`（渲染遍历不再截断在 256）
  - `renderEntities`：`entity.posY >= 256.0D` → `>= maxY()`（高空实体的渲染过滤）
- `SkyCoreHooks.maxYDouble()`：`maxY` 的 double 版
- 版本号 0.6.0

> ⚠️ 仍未实机；OptiFine/Nothirium 等其他渲染 mod 未适配。下一步：0.5.1 世界边界 / 杂项。

## 0.5.0 — 2026-12-30

服务端增量更新：高处方块改动（section ≥ 32）。

- 新增 `skycore.management.ChunkMapEntryHooks`：替换 `PlayerChunkMapEntry.blockChanged(int,int,int)` 与 `update()`
  - 原版 `changedBlocks` 是 `short[]`（x<<12 | z<<8 | y，y 只有 8 位）→ 只能表示 0..255
  - 原版 `changedSectionFilter` 是 int（1 << (y>>4)）→ 只覆盖 0..31 段
  - SkyCore：section ≥ 32 的改动直接发整块 chunk 全量包 `SPacketChunkData(chunk, 65535)` 并清空 pending；
    0..31 段仍走原版 `short` 短包路径（高处方块不再出现幽灵块）
  - update()：changes == 1 → `SPacketBlockChange`；≥ 64 → 部分 chunk 包；其余 → `SPacketMultiBlockChange`
  - 字段/方法全用反射（SRG/MCP 双名）
- 版本号 0.5.0

> ⚠️ 仍未实机验证；渲染（RenderChunk/ViewFrustum 段数）还没做。

## 0.4.0 — 2026-12-30

光照：按段数扩展（不再写死 16 段）。

- 新增 `skycore.light.ChunkLightHooks`：`Chunk.enqueueRelightChecks()` 的扩展版
  - 原版写死 4096（16 段 × 256），只覆盖 Y 0..255；SkyCore 版按 `sectionCount * 256` 覆盖全部段
  - `queuedLightChecks` 通过反射读写（`queuedLightChecks` / `field_76649_t`）
- `SkyCoreHooks.lightCheckLimit()`：`sectionCount() * 256`
- `SkyCoreTransformer`：
  - `Chunk.<init>(World,int,int)` 里的 `4096` → `lightCheckLimit()`
  - `Chunk.enqueueRelightChecks()` → `ChunkLightHooks.enqueueRelightChecks`
- 版本号 0.4.0

> ⚠️ 仍未实机验证；`PlayerChunkMapEntry` 高处增量更新（8 位 y）与渲染还没做。

## 0.3.0 — 2026-12-30

网络：段位图 int → long（64 段）。

- 新增 `skycore.network.SkyChunkPacket`：SkyCore 版 SPacketChunkData 替代实现（由 transformer 改名替换）
  - 线格式：chunkX、chunkZ、fullChunk、sectionMask(long)、bufferLen(varint)、buffer、tileEntityTags
  - buffer 前 8 字节 = long sectionMask（给 Chunk.read 用）
  - 全量包（filter == 65535）发送全部 64 段；部分包（int filter）只映射 0..31 段
- `SkyCoreTransformer`：
  - 加载 `SPacketChunkData` 时整包替换
  - `Chunk.read(PacketBuffer,int,boolean)` 换成 `skycore.network.ChunkNetHooks.readChunk`（读 long 掩码）
  - `NetHandlerPlayClient.handleChunkData` 两处 256 → maxY
- `SkyNetHooks.dispatchChunkData`（反射调 `handleChunkData`）
- 版本号 0.3.0

> ⚠️ 已知未做：`PlayerChunkMapEntry` 的 `changedSectionFilter` / `changedBlocks`（short，y 只有 8 位）还是旧编码 →
> 高处方块的**增量更新**位置会错（幽灵块）。渲染 / 光照 / 边界也还没适配，别实机。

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
