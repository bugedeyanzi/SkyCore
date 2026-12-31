# SkyCore 生成 API / Generation API

SkyCore 0.7.0 起提供给其他 mod 的公开接口。包名：`skycore.api`。

> 只建议在**区块生成阶段**（`IChunkGenerator.generateChunk` / `populate` 之前）调用。
> 生成完成后的运行期方块修改请用 `world.setBlockState`（SkyCore 已把 256+ 打通）。

## 1. 高度查询 — `WorldHeightAPI`

```java
import skycore.api.WorldHeightAPI;

int minY = WorldHeightAPI.getMinY();        // 当前最小 Y（0.7.0 固定 0）
int maxY = WorldHeightAPI.getMaxY();        // 当前最大 Y（默认 1024）
int sections = WorldHeightAPI.getSectionCount(); // 段数（默认 64）

WorldHeightAPI.isInsideHeight(y);           // y 是否在 [minY, maxY)
WorldHeightAPI.sectionIndex(y);             // y 所在段索引
WorldHeightAPI.sectionStartY(section);      // 段的起始 Y
WorldHeightAPI.isSectionInRange(section);   // 段是否在范围内
WorldHeightAPI.clampY(y);                   // 夹到 [minY, maxY-1]

WorldHeightAPI.RESERVED_MAX_Y;              // 2048（预留上限）
WorldHeightAPI.DEFAULT_MAX_Y;               // 1024（默认）
```

> 值来自 `config/skycore.cfg`（`min_world_y` / `max_world_y`），运行时读的是当前配置。

## 2. 写高处方块 — `ChunkHeightAPI`

```java
import skycore.api.ChunkHeightAPI;

// 在区块里写一格方块（y 可以是 0..maxY-1，包括 256 以上）
IBlockState old = ChunkHeightAPI.setBlockState(chunk, x, y, z, state);
IBlockState cur = ChunkHeightAPI.getBlockState(chunk, x, y, z);  // 越界返回空气

// 需要时手动重算（一般生成流程会自动做）：
ChunkHeightAPI.refreshHeightMap(chunk);     // generateHeightMap
ChunkHeightAPI.refreshSkylightMap(chunk);   // generateSkylightMap
```

- `x`/`z`：区块内局部坐标 0..15；`y`：世界 Y
- `setBlockState` 会在目标段为空时创建 `ExtendedBlockStorage`
- 越界 y（< 0 或 ≥ 段数 × 16）会抛 `IndexOutOfBoundsException`

### 一个最小的列式地形例子

```java
public void generateSurface(World world, Chunk chunk, int chunkX, int chunkZ) {
    for (int x = 0; x < 16; x++) {
        for (int z = 0; z < 16; z++) {
            int height = myNoiseHeight(chunkX * 16 + x, chunkZ * 16 + z); // 可到 900
            for (int y = 60; y < height; y++) {
                ChunkHeightAPI.setBlockState(chunk, x, y, z, Blocks.STONE.getDefaultState());
            }
        }
    }
    ChunkHeightAPI.refreshHeightMap(chunk);
}
```

## 3. 已由 SkyCore 打通、mod 可直接用的原版接口

| 接口 | 说明 |
|---|---|
| `World.setBlockState` / `getBlockState` | 0..maxY 都可读写 |
| `World.getHeight(x, z)` | 返回 heightMap 顶面高度（可 >255） |
| `Chunk.getBlockState(x, y, z)` | 0..maxY 都可读（越界返回空气） |
| `World.isOutsideBuildHeight(pos)` | 已改用 maxY |
| `/fill` `/clone` `/setblock` `/testforblocks` | 坐标 Y 上限已改 maxY |
| 玩家在 >256 出生 | `Entity.preparePlayerToSpawn` 不再钳到 256 |

## 4. 不保证的东西（0.7.0）

- **负的 minY**（0.1.x–0.7.0 固定 `min_world_y = 0`）
- **> 1024**（2048 预留但未实机验证）
- OptiFine / Nothirium 等其他渲染 mod
- 未实机验证：整条链路（存储 → 存档 → 网络 → 光照 → 渲染）都还没在游戏里跑过

## 5. 与 CaveBiomesAPI 的兼容

SkyCore **不是** CaveBiomesAPI 的 fork，两者**不能同时安装**（同一功能）。
