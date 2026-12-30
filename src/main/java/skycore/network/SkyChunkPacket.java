package skycore.network;

import com.google.common.collect.Lists;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.INetHandlerPlayClient;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * SkyCore 版 SPacketChunkData 替代实现。
 *
 * <p>由 {@code SkyCoreTransformer} 在类加载时把类名改写成
 * {@code net.minecraft.network.play.server.SPacketChunkData} 并改方法名为 SRG 名。
 * 公开 API 与 1.12.2 原版一致，内部把 32 位段位图（int）改成 64 位（long）。</p>
 *
 * <p>线格式（SkyCore 双侧）：chunkX int、chunkZ int、fullChunk bool、
 * sectionMask long、bufferLen varint、buffer bytes、tileEntityTags；
 * 其中 buffer 的前 8 字节又是一个 long sectionMask（给 {@code Chunk.read} 用）。</p>
 */
public class SkyChunkPacket implements Packet<INetHandlerPlayClient> {

    private int chunkX;
    private int chunkZ;
    private long sectionMask;
    private byte[] buffer;
    private List<NBTTagCompound> tileEntityTags;
    private boolean fullChunk;

    public SkyChunkPacket() {
    }

    public SkyChunkPacket(Chunk chunkIn, int changedSectionFilter) {
        this.chunkX = chunkIn.x;
        this.chunkZ = chunkIn.z;
        this.fullChunk = changedSectionFilter == 65535;
        boolean flag = chunkIn.getWorld().provider.hasSkyLight();
        ExtendedBlockStorage[] array = chunkIn.getBlockStorageArray();

        long mask = 0L;
        int size = 0;
        for (int j = 0; j < array.length; ++j) {
            ExtendedBlockStorage section = array[j];
            if (section == Chunk.NULL_BLOCK_STORAGE) {
                continue;
            }
            boolean include;
            if (this.fullChunk) {
                include = !section.isEmpty();
            } else {
                include = j < 32 && (changedSectionFilter & (1 << j)) != 0;
            }
            if (!include) {
                continue;
            }
            mask |= 1L << j;
            size += section.getData().getSerializedSize();
            size += section.getBlockLight().getData().length;
            if (flag) {
                size += section.getSkyLight().getData().length;
            }
        }
        if (this.fullChunk) {
            size += chunkIn.getBiomeArray().length;
        }

        this.sectionMask = mask;
        this.buffer = new byte[size + 8];
        ByteBuf raw = Unpooled.wrappedBuffer(this.buffer);
        raw.writerIndex(0);
        PacketBuffer out = new PacketBuffer(raw);
        out.writeLong(mask);
        for (int j = 0; j < array.length; ++j) {
            if ((mask & (1L << j)) == 0L) {
                continue;
            }
            ExtendedBlockStorage section = array[j];
            section.getData().write(out);
            out.writeBytes(section.getBlockLight().getData());
            if (flag) {
                out.writeBytes(section.getSkyLight().getData());
            }
        }
        if (this.fullChunk) {
            out.writeBytes(chunkIn.getBiomeArray());
        }

        this.tileEntityTags = Lists.newArrayList();
        for (Map.Entry<BlockPos, TileEntity> entry : chunkIn.getTileEntityMap().entrySet()) {
            BlockPos blockpos = entry.getKey();
            int sectionIndex = blockpos.getY() >> 4;
            if (this.fullChunk || (sectionIndex < 64 && (mask & (1L << sectionIndex)) != 0L)) {
                NBTTagCompound tag = entry.getValue().getUpdateTag();
                this.tileEntityTags.add(tag);
            }
        }
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        this.chunkX = buf.readInt();
        this.chunkZ = buf.readInt();
        this.fullChunk = buf.readBoolean();
        this.sectionMask = buf.readLong();
        int i = buf.readVarInt();
        if (i > 2097152) {
            throw new RuntimeException("Chunk Packet trying to allocate too much memory on read.");
        }
        this.buffer = new byte[i];
        buf.readBytes(this.buffer);
        int j = buf.readVarInt();
        this.tileEntityTags = Lists.newArrayList();
        for (int k = 0; k < j; ++k) {
            this.tileEntityTags.add(buf.readCompoundTag());
        }
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeInt(this.chunkX);
        buf.writeInt(this.chunkZ);
        buf.writeBoolean(this.fullChunk);
        buf.writeLong(this.sectionMask);
        buf.writeVarInt(this.buffer.length);
        buf.writeBytes(this.buffer);
        buf.writeVarInt(this.tileEntityTags.size());
        for (NBTTagCompound tag : this.tileEntityTags) {
            buf.writeCompoundTag(tag);
        }
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        SkyNetHooks.dispatchChunkData(handler, this);
    }

    public PacketBuffer getReadBuffer() {
        return new PacketBuffer(Unpooled.wrappedBuffer(this.buffer));
    }

    public int getChunkX() {
        return this.chunkX;
    }

    public int getChunkZ() {
        return this.chunkZ;
    }

    public int getExtractedSize() {
        return (int) this.sectionMask;
    }

    public boolean isFullChunk() {
        return this.fullChunk;
    }

    public List<NBTTagCompound> getTileEntityTags() {
        return this.tileEntityTags;
    }
}
