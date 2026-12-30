package skycore.network;

import net.minecraft.network.play.INetHandlerPlayClient;

import java.lang.reflect.Method;

/**
 * SkyCore 网络钩子（客户端包处理分发）。
 *
 * <p>{@code SkyChunkPacket.processPacket} 编译期还不能引用改名后的类型，
 * 所以用反射调 {@code INetHandlerPlayClient.handleChunkData(SPacketChunkData)}。</p>
 */
public final class SkyNetHooks {

    private static Method chunkDataHandler;

    private SkyNetHooks() {
    }

    public static void dispatchChunkData(INetHandlerPlayClient handler, Object packet) {
        try {
            Method method = chunkDataHandler;
            if (method == null) {
                Class<?> packetClass = Class.forName("net.minecraft.network.play.server.SPacketChunkData");
                for (String name : new String[]{"func_147263_a", "handleChunkData"}) {
                    try {
                        method = INetHandlerPlayClient.class.getMethod(name, packetClass);
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                if (method == null) {
                    throw new NoSuchMethodException("handleChunkData");
                }
                chunkDataHandler = method;
            }
            method.invoke(handler, packet);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }
}
