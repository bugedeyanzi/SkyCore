package skycore.management;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * SkyCore 版 PlayerChunkMapEntry 增量更新钩子。
 *
 * <p>原版两条限制：</p>
 * <ul>
 *   <li>{@code changedBlocks} 是 {@code short[]}，编码 {@code x << 12 | z << 8 | y}——y 只有 8 位（0..255）</li>
 *   <li>{@code changedSectionFilter |= 1 << (y >> 4)} 是 int——只覆盖 0..31 段</li>
 * </ul>
 *
 * <p>SkyCore 版策略：section ≥ 32 的方块改动 → 当场发一整块 chunk 全量包
 * （{@code SPacketChunkData(chunk, 65535)}，客户端整块重建），然后清零 pending；
 * section 0..31 仍走原版短包路径。</p>
 *
 * <p>由 transformer 把 {@code PlayerChunkMapEntry.blockChanged(int,int,int)} 与
 * {@code update()} 的方法体替换为调用这里。字段全用反射（SRG/MCP 双名）。</p>
 */
public final class ChunkMapEntryHooks {

    private static final int LOW_SECTIONS = 32;

    private static Field fChangedBlocks;
    private static Field fChanges;
    private static Field fFilter;
    private static Field fSentToPlayers;
    private static Field fChunk;
    private static Field fPlayers;
    private static Field fPos;
    private static Field fMap;
    private static Method mEntryChanged;
    private static Method mGetWorldServer;

    private ChunkMapEntryHooks() {
    }

    /** 替换 PlayerChunkMapEntry.blockChanged(int x, int y, int z)。 */
    public static void blockChanged(Object entry, int x, int y, int z) {
        try {
            if (!(Boolean) sentToPlayers().get(entry)) {
                return;
            }
            int changes = changes().getInt(entry);
            if (changes == 0) {
                PlayerChunkMap map = (PlayerChunkMap) map().get(entry);
                entryChanged(map, entry);
            }
            int section = y >> 4;
            if (section >= LOW_SECTIONS || y < 0) {
                // 高处（≥512 格）：发整块 chunk 全量包，客户端整块重建
                sendFullChunk(entry);
                return;
            }
            filter().setInt(entry, filter().getInt(entry) | (1 << section));
            short[] blocks = (short[]) changedBlocks().get(entry);
            short encoded = (short) (x << 12 | z << 8 | y);
            for (int i = 0; i < changes; ++i) {
                if (blocks[i] == encoded) {
                    return;
                }
            }
            if (changes == blocks.length) {
                blocks = Arrays.copyOf(blocks, blocks.length << 1);
                changedBlocks().set(entry, blocks);
            }
            blocks[changes] = encoded;
            changes().setInt(entry, changes + 1);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    /** 替换 PlayerChunkMapEntry.update()。 */
    public static void update(Object entry) {
        try {
            if (!(Boolean) sentToPlayers().get(entry)) {
                return;
            }
            Chunk chunk = (Chunk) chunk().get(entry);
            if (chunk == null) {
                return;
            }
            int changes = changes().getInt(entry);
            if (changes == 0) {
                return;
            }
            ChunkPos pos = (ChunkPos) pos().get(entry);
            short[] blocks = (short[]) changedBlocks().get(entry);
            WorldServer world = getWorldServer((PlayerChunkMap) map().get(entry));

            if (changes == 1) {
                int x = (blocks[0] >> 12 & 15) + pos.x * 16;
                int y = blocks[0] & 255;
                int z = (blocks[0] >> 8 & 15) + pos.z * 16;
                BlockPos bp = new BlockPos(x, y, z);
                sendPacket(entry, new SPacketBlockChange(world, bp));
                IBlockState state = world.getBlockState(bp);
                if (state.getBlock().hasTileEntity(state)) {
                    sendBlockEntity(entry, world, bp);
                }
            } else if (changes >= 64) {
                // 大量改动（原版 64 / Forge clumpingThreshold 分支）：整块 chunk 部分包
                sendPacket(entry, new SPacketChunkData(chunk, filter().getInt(entry)));
            } else {
                sendPacket(entry, new SPacketMultiBlockChange(changes, blocks, chunk));
                for (int i = 0; i < changes; ++i) {
                    int x = (blocks[i] >> 12 & 15) + pos.x * 16;
                    int y = blocks[i] & 255;
                    int z = (blocks[i] >> 8 & 15) + pos.z * 16;
                    BlockPos bp = new BlockPos(x, y, z);
                    IBlockState state = world.getBlockState(bp);
                    if (state.getBlock().hasTileEntity(state)) {
                        sendBlockEntity(entry, world, bp);
                    }
                }
            }
            changes().setInt(entry, 0);
            filter().setInt(entry, 0);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static void sendFullChunk(Object entry) throws Exception {
        Chunk chunk = (Chunk) chunk().get(entry);
        if (chunk == null) {
            return;
        }
        Packet<?> packet = new SPacketChunkData(chunk, 65535);
        sendPacket(entry, packet);
        changes().setInt(entry, 0);
        filter().setInt(entry, 0);
    }

    private static void sendPacket(Object entry, Packet<?> packet) throws Exception {
        if (!(Boolean) sentToPlayers().get(entry)) {
            return;
        }
        List<?> players = (List<?>) players().get(entry);
        for (int i = 0; i < players.size(); ++i) {
            ((EntityPlayerMP) players.get(i)).connection.sendPacket(packet);
        }
    }

    private static void sendBlockEntity(Object entry, WorldServer world, BlockPos pos) throws Exception {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            return;
        }
        Packet<?> packet = te.getUpdatePacket();
        if (packet != null) {
            sendPacket(entry, packet);
        }
    }

    private static void entryChanged(PlayerChunkMap map, Object entry) throws Exception {
        if (mEntryChanged == null) {
            mEntryChanged = findMethod(PlayerChunkMap.class, "entryChanged", "func_187304_a",
                    PlayerChunkMapEntryType.type());
        }
        mEntryChanged.invoke(map, entry);
    }

    private static WorldServer getWorldServer(PlayerChunkMap map) throws Exception {
        if (mGetWorldServer == null) {
            mGetWorldServer = findMethod(PlayerChunkMap.class, "getWorldServer", "func_72688_a");
        }
        return (WorldServer) mGetWorldServer.invoke(map);
    }

    /** PlayerChunkMapEntry 的 Class（编译期直接引用即可，类名不混淆）。 */
    private static final class PlayerChunkMapEntryType {
        static Class<?> type() {
            return net.minecraft.server.management.PlayerChunkMapEntry.class;
        }
    }

    private static Method findMethod(Class<?> cls, String mcp, String srg, Class<?>... args) throws Exception {
        for (String name : new String[]{mcp, srg}) {
            try {
                Method m = cls.getMethod(name, args);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException("SkyCore: cannot find " + cls.getName() + "." + mcp);
    }

    // ---- reflection caches -------------------------------------------------

    private static Field changedBlocks() throws Exception {
        if (fChangedBlocks == null) {
            fChangedBlocks = findField("changedBlocks", "field_187285_e");
        }
        return fChangedBlocks;
    }

    private static Field changes() throws Exception {
        if (fChanges == null) {
            fChanges = findField("changes", "field_187287_g");
        }
        return fChanges;
    }

    private static Field filter() throws Exception {
        if (fFilter == null) {
            fFilter = findField("changedSectionFilter", "field_187288_h");
        }
        return fFilter;
    }

    private static Field sentToPlayers() throws Exception {
        if (fSentToPlayers == null) {
            fSentToPlayers = findField("sentToPlayers", "field_187290_j");
        }
        return fSentToPlayers;
    }

    private static Field chunk() throws Exception {
        if (fChunk == null) {
            fChunk = findField("chunk", "field_187286_f");
        }
        return fChunk;
    }

    private static Field players() throws Exception {
        if (fPlayers == null) {
            fPlayers = findField("players", "field_187283_c");
        }
        return fPlayers;
    }

    private static Field pos() throws Exception {
        if (fPos == null) {
            fPos = findField("pos", "field_187284_d");
        }
        return fPos;
    }

    private static Field map() throws Exception {
        if (fMap == null) {
            fMap = findField("playerChunkMap", "field_187282_b");
        }
        return fMap;
    }

    private static Field findField(String mcp, String srg) throws Exception {
        Class<?> cls = net.minecraft.server.management.PlayerChunkMapEntry.class;
        for (String name : new String[]{mcp, srg}) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException("SkyCore: cannot find PlayerChunkMapEntry." + mcp);
    }
}
