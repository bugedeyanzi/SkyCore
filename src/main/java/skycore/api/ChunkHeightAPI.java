package skycore.api;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.lang.reflect.Method;

/**
 * SkyCore 生成用 API：让地形 mod 在区块生成阶段写入 256 格以上的方块。
 *
 * <p>典型用法（列式地形生成器）：</p>
 * <pre>
 *   ChunkHeightAPI.setBlockState(chunk, x, y, z, state);
 * </pre>
 *
 * <p>注意：</p>
 * <ul>
 *   <li>只建议在区块生成阶段（写入区块、发往客户端 / 存档之前）使用</li>
 *   <li>{@code x}/{@code z} 是区块内 0..15 的局部坐标；{@code y} 是 0..maxY 的世界 Y</li>
 *   <li>y 超出段数组范围时抛 {@link IndexOutOfBoundsException}</li>
 *   <li>写入不会自动重算光照；生成完毕后由原版流程统一处理，
 *       需要时调 {@link #refreshHeightMap(Chunk)} / {@link #refreshSkylightMap(Chunk)}</li>
 * </ul>
 */
public final class ChunkHeightAPI {

    private static Method heightMapMethod;
    private static Method skylightMethod;

    private ChunkHeightAPI() {
    }

    /** 读区块里某格的方块状态（越界返回空气）。 */
    public static IBlockState getBlockState(Chunk chunk, int x, int y, int z) {
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        int section = y >> 4;
        if (section < 0 || section >= sections.length) {
            return Blocks.AIR.getDefaultState();
        }
        ExtendedBlockStorage storage = sections[section];
        if (storage == Chunk.NULL_BLOCK_STORAGE) {
            return Blocks.AIR.getDefaultState();
        }
        return storage.get(x & 15, y & 15, z & 15);
    }

    /**
     * 直接在区块里写一格方块（可为 256 以上），必要时创建对应段。
     *
     * @return 原来的方块状态
     */
    public static IBlockState setBlockState(Chunk chunk, int x, int y, int z, IBlockState state) {
        if (state == null) {
            state = Blocks.AIR.getDefaultState();
        }
        int section = y >> 4;
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        if (section < 0 || section >= sections.length) {
            throw new IndexOutOfBoundsException(
                    "SkyCore: y=" + y + " is outside the section array (0.." + (sections.length * 16 - 1) + ")");
        }
        ExtendedBlockStorage storage = sections[section];
        IBlockState old = Blocks.AIR.getDefaultState();
        if (storage == Chunk.NULL_BLOCK_STORAGE) {
            if (state.getBlock() == Blocks.AIR) {
                return old;
            }
            storage = new ExtendedBlockStorage(section << 4, chunk.getWorld().provider.hasSkyLight());
            sections[section] = storage;
        } else {
            old = storage.get(x & 15, y & 15, z & 15);
        }
        storage.set(x & 15, y & 15, z & 15, state);
        chunk.markDirty();
        return old;
    }

    /** 重算区块高度图（Chunk.generateHeightMap，protected → 反射）。 */
    public static void refreshHeightMap(Chunk chunk) {
        if (heightMapMethod == null) {
            heightMapMethod = findChunkMethod("func_76590_a", "generateHeightMap");
        }
        invoke(heightMapMethod, chunk);
    }

    /** 重算区块的天空光照图（Chunk.generateSkylightMap）。 */
    public static void refreshSkylightMap(Chunk chunk) {
        if (skylightMethod == null) {
            skylightMethod = findChunkMethod("func_76603_b", "generateSkylightMap");
        }
        invoke(skylightMethod, chunk);
    }

    private static Method findChunkMethod(String srg, String mcp) {
        for (String name : new String[]{srg, mcp}) {
            try {
                Method m = Chunk.class.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new IllegalStateException("SkyCore: cannot find Chunk." + mcp);
    }

    private static void invoke(Method m, Chunk chunk) {
        try {
            m.invoke(chunk);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
