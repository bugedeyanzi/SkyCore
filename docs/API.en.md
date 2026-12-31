# SkyCore Generation API

Public surface for other mods (package `skycore.api`), since 0.7.0.

> Intended for the **chunk-generation phase** (inside `IChunkGenerator.generateChunk` / before populate).
> For runtime edits after generation, just use `world.setBlockState` (SkyCore already widens it past 256).

## 1. Height queries — `WorldHeightAPI`

```java
import skycore.api.WorldHeightAPI;

int minY = WorldHeightAPI.getMinY();             // 0 (fixed in 0.7.0)
int maxY = WorldHeightAPI.getMaxY();             // default 1024
int sections = WorldHeightAPI.getSectionCount(); // default 64

WorldHeightAPI.isInsideHeight(y);
WorldHeightAPI.sectionIndex(y);
WorldHeightAPI.sectionStartY(section);
WorldHeightAPI.isSectionInRange(section);
WorldHeightAPI.clampY(y);

WorldHeightAPI.RESERVED_MAX_Y;  // 2048
WorldHeightAPI.DEFAULT_MAX_Y;   // 1024
```

Values follow `config/skycore.cfg` (`min_world_y` / `max_world_y`).

## 2. Writing above 256 — `ChunkHeightAPI`

```java
import skycore.api.ChunkHeightAPI;

IBlockState old = ChunkHeightAPI.setBlockState(chunk, x, y, z, state); // y may be >= 256
IBlockState cur = ChunkHeightAPI.getBlockState(chunk, x, y, z);        // out-of-range -> air

ChunkHeightAPI.refreshHeightMap(chunk);     // generateHeightMap
ChunkHeightAPI.refreshSkylightMap(chunk);   // generateSkylightMap
```

- `x`/`z` are 0..15 chunk-local; `y` is world Y
- creates the `ExtendedBlockStorage` section lazily
- out-of-range y throws `IndexOutOfBoundsException`

## 3. Vanilla APIs SkyCore already widens

| API | note |
|---|---|
| `World.setBlockState` / `getBlockState` | readable/writable across 0..maxY |
| `World.getHeight(x, z)` | heightMap may return >255 |
| `Chunk.getBlockState(x, y, z)` | 0..maxY |
| `World.isOutsideBuildHeight(pos)` | uses maxY |
| `/fill` `/clone` `/setblock` `/testforblocks` | Y limits raised to maxY |
| spawning above 256 | `Entity.preparePlayerToSpawn` no longer clamps |

## 4. Not guaranteed in 0.7.0

- negative minY (fixed `min_world_y = 0` in 0.1.x–0.7.0)
- > 1024 (2048 reserved, untested in game)
- OptiFine / Nothirium and other render mods
- in-game testing: the whole chain is still untested in a running client

## 5. CaveBiomesAPI

SkyCore is **not** a fork of CaveBiomesAPI and **must not** be installed together with it.
