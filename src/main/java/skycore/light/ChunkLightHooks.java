package skycore.light;

import net.minecraft.block.material.Material;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import skycore.core.SkyCoreHooks;

import java.lang.reflect.Field;

/**
 * SkyCore 光照钩子：{@code Chunk.enqueueRelightChecks} 的扩展版。
 *
 * <p>原版上限写死 4096（16 段 × 16 × 16），只覆盖 Y 0..255。
 * SkyCore 版按 {@code sectionCount * 256} 覆盖全部段。</p>
 */
public final class ChunkLightHooks {

    private static Field queuedField;

    private ChunkLightHooks() {
    }

    public static void enqueueRelightChecks(Chunk chunk) {
        int queued = getQueued(chunk);
        int sections = chunk.getBlockStorageArray().length;
        int total = sections * 256;
        if (queued >= total) {
            return;
        }
        ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
        BlockPos base = new BlockPos(chunk.x << 4, 0, chunk.z << 4);

        for (int i = 0; i < 8; ++i) {
            if (queued >= total) {
                break;
            }
            int section = queued % sections;
            int k = queued / sections % 16;
            int l = queued / (sections * 16);
            ++queued;

            for (int i1 = 0; i1 < 16; ++i1) {
                BlockPos pos = base.add(k, (section << 4) + i1, l);
                boolean edge = i1 == 0 || i1 == 15 || k == 0 || k == 15 || l == 0 || l == 15;

                if (storages[section] == Chunk.NULL_BLOCK_STORAGE && edge
                        || storages[section] != Chunk.NULL_BLOCK_STORAGE
                        && storages[section].get(k, i1, l).getMaterial() == Material.AIR) {
                    for (EnumFacing facing : EnumFacing.values()) {
                        BlockPos np = pos.offset(facing);
                        if (chunk.getWorld().getBlockState(np).getLightValue() > 0) {
                            chunk.getWorld().checkLight(np);
                        }
                    }
                    chunk.getWorld().checkLight(pos);
                }
            }
        }
        setQueued(chunk, queued);
    }

    private static Field field() {
        Field f = queuedField;
        if (f == null) {
            for (String name : new String[]{"queuedLightChecks", "field_76649_t"}) {
                try {
                    f = Chunk.class.getDeclaredField(name);
                    f.setAccessible(true);
                    break;
                } catch (NoSuchFieldException ignored) {
                }
            }
            if (f == null) {
                throw new IllegalStateException("SkyCore: cannot find Chunk.queuedLightChecks");
            }
            queuedField = f;
        }
        return f;
    }

    private static int getQueued(Chunk chunk) {
        try {
            return field().getInt(chunk);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setQueued(Chunk chunk, int value) {
        try {
            field().setInt(chunk, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }
}
