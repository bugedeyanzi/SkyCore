package skycore.network;

import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.lang.reflect.Method;

/**
 * SkyCore 版 {@code Chunk.read(PacketBuffer, int, boolean)} 的实现。
 *
 * <p>buffer 的前 8 字节是 long 段掩码（由 SkyChunkPacket 写入），
 * 后面才是各段数据（与 biome）。</p>
 */
public final class ChunkNetHooks {

    private static Method generateHeightMap;

    private ChunkNetHooks() {
    }

    public static void readChunk(Chunk chunk, PacketBuffer buf, int availableSections, boolean groundUpContinuous) {
        boolean hasSky = chunk.getWorld().provider.hasSkyLight();
        long mask = buf.readLong();
        ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();

        for (int i = 0; i < storages.length; ++i) {
            ExtendedBlockStorage section = storages[i];
            if ((mask & (1L << i)) == 0L) {
                if (groundUpContinuous && section != Chunk.NULL_BLOCK_STORAGE) {
                    storages[i] = Chunk.NULL_BLOCK_STORAGE;
                }
            } else {
                if (section == Chunk.NULL_BLOCK_STORAGE) {
                    section = new ExtendedBlockStorage(i << 4, hasSky);
                    storages[i] = section;
                }
                section.getData().read(buf);
                buf.readBytes(section.getBlockLight().getData());
                if (hasSky) {
                    buf.readBytes(section.getSkyLight().getData());
                }
            }
        }

        if (groundUpContinuous) {
            buf.readBytes(chunk.getBiomeArray());
        }

        for (int j = 0; j < storages.length; ++j) {
            if (storages[j] != Chunk.NULL_BLOCK_STORAGE && (mask & (1L << j)) != 0L) {
                storages[j].recalculateRefCounts();
            }
        }

        chunk.setLightPopulated(true);
        chunk.setTerrainPopulated(true);
        invokeGenerateHeightMap(chunk);
        for (TileEntity tileentity : chunk.getTileEntityMap().values()) {
            tileentity.updateContainingBlockInfo();
        }
    }

    private static void invokeGenerateHeightMap(Chunk chunk) {
        try {
            Method method = generateHeightMap;
            if (method == null) {
                for (String name : new String[]{"func_76590_a", "generateHeightMap"}) {
                    try {
                        method = Chunk.class.getDeclaredMethod(name);
                        method.setAccessible(true);
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                generateHeightMap = method;
            }
            if (method != null) {
                method.invoke(chunk);
            }
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }
}
