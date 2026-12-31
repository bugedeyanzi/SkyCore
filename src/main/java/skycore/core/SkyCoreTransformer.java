package skycore.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * SkyCore coremod：把 1.12.2 写死的 256 高度判断换成运行时上限（{@link SkyCoreHooks#maxY()}）。
 *
 * <p>改写的类：</p>
 * <ul>
 *   <li>{@code net.minecraft.world.chunk.Chunk} —— storageArrays / entityLists 扩到 64 段；
 *       relightBlock 去掉 &amp;255 掩码；isEmptyBetween 用 maxY</li>
 *   <li>{@code net.minecraft.world.World} —— isOutsideBuildHeight / isAreaLoaded /
 *       getLight / canBlockFreezeBody / canSnowAtBody 的 256 → maxY</li>
 *   <li>{@code net.minecraft.world.WorldProvider} —— getHeight / getActualHeight 的 256 → maxY
 *       （Forge 把 World.getHeight 转发到这里）</li>
 *   <li>{@code net.minecraft.world.ChunkCache} —— 三个高度判断的 256 → maxY</li>
 * </ul>
 *
 * <p>方法名：生产环境是 SRG 名（func_xxx），开发环境是 MCP 名 —— 两边都匹配。</p>
 *
 * <p>装了 Nothirium（客户端渲染 mod）时还会改它的类（见 {@link #patchNothirium}）；
 * OptiFine 不适配。</p>
 */
public final class SkyCoreTransformer implements IClassTransformer {

    private static final String HOOKS = "skycore/core/SkyCoreHooks";

    private static final String CHUNK = "net.minecraft.world.chunk.Chunk";
    private static final String WORLD = "net.minecraft.world.World";
    private static final String WORLD_PROVIDER = "net.minecraft.world.WorldProvider";
    private static final String CHUNK_CACHE = "net.minecraft.world.ChunkCache";
    private static final String ANVIL_CHUNK_LOADER = "net.minecraft.world.chunk.storage.AnvilChunkLoader";
    private static final String SPACKET_CHUNK_DATA = "net.minecraft.network.play.server.SPacketChunkData";
    private static final String NET_HANDLER_PLAY_CLIENT = "net.minecraft.client.network.NetHandlerPlayClient";
    private static final String PLAYER_CHUNK_MAP_ENTRY = "net.minecraft.server.management.PlayerChunkMapEntry";
    private static final String VIEW_FRUSTUM = "net.minecraft.client.renderer.ViewFrustum";
    private static final String RENDER_GLOBAL = "net.minecraft.client.renderer.RenderGlobal";
    private static final String COMMAND_BASE = "net.minecraft.command.CommandBase";
    private static final String COMMAND_FILL = "net.minecraft.command.CommandFill";
    private static final String COMMAND_CLONE = "net.minecraft.command.CommandClone";
    private static final String COMMAND_COMPARE = "net.minecraft.command.CommandCompare";
    private static final String ENTITY = "net.minecraft.entity.Entity";

    // Nothirium（可选客户端渲染 mod）：只有装了它这些类才会被加载
    private static final String NOTHIRIUM_WORLD_UTIL = "meldexun.nothirium.mc.util.WorldUtil";
    private static final String NOTHIRIUM_RENDER_CHUNK = "meldexun.nothirium.mc.renderer.chunk.RenderChunk";
    private static final String NOTHIRIUM_DIRECTION_DOWN = "meldexun.nothirium.util.Direction$1";
    private static final String NOTHIRIUM_CHUNK_RENDER_MANAGER = "meldexun.nothirium.mc.renderer.ChunkRenderManager";
    private static final String NOTHIRIUM_GET_SECTION_DESC =
            "(Lnet/minecraft/world/World;III)Lnet/minecraft/world/chunk/storage/ExtendedBlockStorage;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String target = transformedName != null ? transformedName : name;
        try {
            if (!SkyCoreHooks.shouldTransform()) {
                return basicClass;
            }
            if (isNothiriumTarget(target) || isNothiriumTarget(name)) {
                return patchNothirium(basicClass, isNothiriumTarget(target) ? target : name);
            }
            if (SPACKET_CHUNK_DATA.equals(target) || SPACKET_CHUNK_DATA.equals(name)) {
                byte[] replacement = chunkDataReplacement();
                return replacement != null ? replacement : basicClass;
            }
            boolean chunk = CHUNK.equals(target) || CHUNK.equals(name);
            boolean world = WORLD.equals(target) || WORLD.equals(name);
            boolean provider = WORLD_PROVIDER.equals(target) || WORLD_PROVIDER.equals(name);
            boolean cache = CHUNK_CACHE.equals(target) || CHUNK_CACHE.equals(name);
            boolean anvil = ANVIL_CHUNK_LOADER.equals(target) || ANVIL_CHUNK_LOADER.equals(name);
            boolean netHandler = NET_HANDLER_PLAY_CLIENT.equals(target) || NET_HANDLER_PLAY_CLIENT.equals(name);
            boolean chunkMapEntry = PLAYER_CHUNK_MAP_ENTRY.equals(target) || PLAYER_CHUNK_MAP_ENTRY.equals(name);
            boolean viewFrustum = VIEW_FRUSTUM.equals(target) || VIEW_FRUSTUM.equals(name);
            boolean renderGlobal = RENDER_GLOBAL.equals(target) || RENDER_GLOBAL.equals(name);
            boolean commandBase = COMMAND_BASE.equals(target) || COMMAND_BASE.equals(name);
            boolean commandFill = COMMAND_FILL.equals(target) || COMMAND_FILL.equals(name);
            boolean commandClone = COMMAND_CLONE.equals(target) || COMMAND_CLONE.equals(name);
            boolean commandCompare = COMMAND_COMPARE.equals(target) || COMMAND_COMPARE.equals(name);
            boolean entity = ENTITY.equals(target) || ENTITY.equals(name);
            if (!chunk && !world && !provider && !cache && !anvil && !netHandler && !chunkMapEntry
                    && !viewFrustum && !renderGlobal && !commandBase && !commandFill && !commandClone
                    && !commandCompare && !entity) {
                return basicClass;
            }

            ClassNode cn = new ClassNode(Opcodes.ASM5);
            new ClassReader(basicClass).accept(cn, 0);

            boolean changed = false;
            if (chunk) {
                changed |= patchChunk(cn);
            }
            if (world) {
                changed |= patchWorld(cn);
            }
            if (provider) {
                changed |= patchWorldProvider(cn);
            }
            if (cache) {
                changed |= patchChunkCache(cn);
            }
            if (anvil) {
                changed |= patchAnvilChunkLoader(cn);
            }
            if (netHandler) {
                changed |= patchNetHandler(cn);
            }
            if (chunkMapEntry) {
                changed |= patchPlayerChunkMapEntry(cn);
            }
            if (viewFrustum) {
                changed |= patchViewFrustum(cn);
            }
            if (renderGlobal) {
                changed |= patchRenderGlobal(cn);
            }
            if (commandBase) {
                changed |= patchCommandBase(cn);
            }
            if (commandFill || commandClone || commandCompare) {
                changed |= patchCommandExecute(cn);
            }
            if (entity) {
                changed |= patchEntity(cn);
            }
            if (!changed) {
                System.out.println("[SkyCore] " + target + ": no 256-site matched (nothing changed)");
                return basicClass;
            }

            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cn.accept(cw);
            System.out.println("[SkyCore] transformer patched " + target);
            return cw.toByteArray();
        } catch (Throwable t) {
            System.err.println("[SkyCore] transformer failed on " + target + ": " + t);
            t.printStackTrace();
            return basicClass;
        }
    }

    // ------------------------------------------------------------------ Chunk

    private static boolean patchChunk(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if ("<init>".equals(mn.name) && "(Lnet/minecraft/world/World;II)V".equals(mn.desc)) {
                changed |= patchChunkCtor(mn);
                changed |= replaceConst(mn, 4096, "lightCheckLimit");
            } else if (("func_76594_o".equals(mn.name) || "enqueueRelightChecks".equals(mn.name))
                    && "()V".equals(mn.desc)) {
                changed |= patchEnqueueRelightChecks(mn);
            } else if (("func_76615_h".equals(mn.name) || "relightBlock".equals(mn.name))
                    && "(III)V".equals(mn.desc)) {
                changed |= dropHeightMask(mn);
            } else if (("func_76606_c".equals(mn.name) || "isEmptyBetween".equals(mn.name))
                    && "(II)Z".equals(mn.desc)) {
                changed |= replaceConst(mn, 256, "maxY");
                changed |= replaceConst(mn, 255, "maxYMinus1");
            } else if ("(Lnet/minecraft/network/PacketBuffer;IZ)V".equals(mn.desc)) {
                changed |= patchChunkRead(mn);
            }
        }
        return changed;
    }

    /** Chunk.enqueueRelightChecks()：换成 ChunkLightHooks.enqueueRelightChecks（覆盖全部段）。 */
    private static boolean patchEnqueueRelightChecks(MethodNode mn) {
        mn.instructions.clear();
        mn.tryCatchBlocks.clear();
        if (mn.localVariables != null) {
            mn.localVariables.clear();
        }
        InsnList il = mn.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "skycore/light/ChunkLightHooks", "enqueueRelightChecks",
                "(Lnet/minecraft/world/chunk/Chunk;)V", false));
        il.add(new InsnNode(Opcodes.RETURN));
        mn.maxStack = 1;
        mn.maxLocals = 1;
        return true;
    }

    /** Chunk.read(PacketBuffer,int,boolean)：换成 ChunkNetHooks.readChunk（读 long 段掩码）。 */
    private static boolean patchChunkRead(MethodNode mn) {
        mn.instructions.clear();
        mn.tryCatchBlocks.clear();
        if (mn.localVariables != null) {
            mn.localVariables.clear();
        }
        InsnList il = mn.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new VarInsnNode(Opcodes.ALOAD, 1));
        il.add(new VarInsnNode(Opcodes.ILOAD, 2));
        il.add(new VarInsnNode(Opcodes.ILOAD, 3));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "skycore/network/ChunkNetHooks", "readChunk",
                "(Lnet/minecraft/world/chunk/Chunk;Lnet/minecraft/network/PacketBuffer;IZ)V", false));
        il.add(new InsnNode(Opcodes.RETURN));
        mn.maxStack = 4;
        mn.maxLocals = 4;
        return true;
    }

    /** 构造函数：new ExtendedBlockStorage[16] / new ClassInheritanceMultiMap[16] → sectionCount()。 */
    private static boolean patchChunkCtor(MethodNode mn) {
        boolean changed = false;
        changed |= patchArraySize(mn, "net/minecraft/world/chunk/storage/ExtendedBlockStorage");
        changed |= patchArraySize(mn, "net/minecraft/util/ClassInheritanceMultiMap");
        return changed;
    }

    /**
     * 把 {@code BIPUSH/SIPUSH 16; ANEWARRAY <arrayDesc>} 里的 16 换成
     * {@code INVOKESTATIC SkyCoreHooks.sectionCount()I}（栈效果一致，原有栈帧不变）。
     */
    private static boolean patchArraySize(MethodNode mn, String arrayDesc) {
        boolean changed = false;
        for (AbstractInsnNode insn : mn.instructions.toArray()) {
            if (!(insn instanceof IntInsnNode)) {
                continue;
            }
            IntInsnNode push = (IntInsnNode) insn;
            int op = push.getOpcode();
            if (op != Opcodes.BIPUSH && op != Opcodes.SIPUSH) {
                continue;
            }
            if (push.operand != 16) {
                continue;
            }
            AbstractInsnNode next = nextReal(push);
            if (!(next instanceof TypeInsnNode)) {
                continue;
            }
            TypeInsnNode arr = (TypeInsnNode) next;
            if (arr.getOpcode() != Opcodes.ANEWARRAY) {
                continue;
            }
            if (!arrayDesc.equals(arr.desc)) {
                continue;
            }
            mn.instructions.set(push,
                    new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "sectionCount", "()I", false));
            changed = true;
        }
        return changed;
    }

    /** relightBlock：heightMap[...] & 255 → & -1（去掉 8 位掩码，支持 >255 的顶面高度）。 */
    private static boolean dropHeightMask(MethodNode mn) {
        boolean changed = false;
        for (AbstractInsnNode insn : mn.instructions.toArray()) {
            if (!(insn instanceof IntInsnNode)) {
                continue;
            }
            IntInsnNode push = (IntInsnNode) insn;
            if (push.getOpcode() != Opcodes.SIPUSH || push.operand != 255) {
                continue;
            }
            AbstractInsnNode next = nextReal(push);
            if (next == null || next.getOpcode() != Opcodes.IAND) {
                continue;
            }
            mn.instructions.set(push, new InsnNode(Opcodes.ICONST_M1));
            changed = true;
        }
        return changed;
    }

    // ------------------------------------------------------------------ World

    private static boolean patchWorld(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            String n = mn.name;
            String d = mn.desc;
            if (("func_189509_E".equals(n) || "isOutsideBuildHeight".equals(n))
                    && "(Lnet/minecraft/util/math/BlockPos;)Z".equals(d)) {
                changed |= replaceConst(mn, 256, "maxY");
            } else if (("func_175721_c".equals(n) || "func_175699_k".equals(n) || "getLight".equals(n))
                    && d.startsWith("(Lnet/minecraft/util/math/BlockPos;") && d.endsWith(")I")) {
                changed |= replaceConst(mn, 256, "maxY");
                changed |= replaceConst(mn, 255, "maxYMinus1");
            } else if (("canBlockFreezeBody".equals(n) || "canSnowAtBody".equals(n))
                    && "(Lnet/minecraft/util/math/BlockPos;Z)Z".equals(d)) {
                changed |= replaceConst(mn, 256, "maxY");
            } else if ("(IIIIIIZ)Z".equals(d)) {
                // private isAreaLoaded(int,int,int,int,int,int,boolean)
                changed |= replaceConst(mn, 256, "maxY");
            }
        }
        return changed;
    }

    // ------------------------------------------------------------ WorldProvider

    private static boolean patchWorldProvider(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (("getHeight".equals(mn.name) || "getActualHeight".equals(mn.name))
                    && "()I".equals(mn.desc)) {
                changed |= replaceConst(mn, 256, "maxY");
            }
        }
        return changed;
    }

    // ---------------------------------------------------------------- ChunkCache

    private static boolean patchChunkCache(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            changed |= replaceConst(mn, 256, "maxY");
        }
        return changed;
    }

    // ---------------------------------------------------------- AnvilChunkLoader

    /** AnvilChunkLoader：读档时 new ExtendedBlockStorage[16] → sectionCount()（否则 setStorageArrays 长度不符，区块变空）。 */
    private static boolean patchAnvilChunkLoader(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            changed |= patchArraySize(mn, "net/minecraft/world/chunk/storage/ExtendedBlockStorage");
        }
        return changed;
    }

    // ------------------------------------------------------- commands / entity

    /** CommandBase.parseBlockPos：Y 参数范围 0..256 → 0..maxY。 */
    private static boolean patchCommandBase(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if ("func_175757_a".equals(mn.name) || "parseBlockPos".equals(mn.name)) {
                changed |= replaceConst(mn, 256, "maxY");
            }
        }
        return changed;
    }

    /** CommandFill / CommandClone / CommandCompare 的 execute：Y 边界 256 → maxY。 */
    private static boolean patchCommandExecute(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if ("func_184881_a".equals(mn.name) || "execute".equals(mn.name)) {
                changed |= replaceConst(mn, 256, "maxY");
            }
        }
        return changed;
    }

    /** Entity.preparePlayerToSpawn：posY &lt; 256.0D → &lt; maxYDouble()。 */
    private static boolean patchEntity(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if ("func_70065_x".equals(mn.name) || "preparePlayerToSpawn".equals(mn.name)) {
                changed |= replaceDoubleConst(mn, 256.0D, "maxYDouble");
            }
        }
        return changed;
    }

    // -------------------------------------------------- ViewFrustum (client)

    /** ViewFrustum.setCountChunksXYZ：countChunksY = 16 → sectionCount()（垂直渲染格 = 64 段）。 */
    private static boolean patchViewFrustum(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (("func_178159_a".equals(mn.name) || "setCountChunksXYZ".equals(mn.name))
                    && "(I)V".equals(mn.desc)) {
                changed |= replaceConst(mn, 16, "sectionCount");
            }
        }
        return changed;
    }

    // -------------------------------------------------- RenderGlobal (client)

    /** RenderGlobal：getRenderChunkOffset 的 256 → maxY；renderEntities 的 256.0 → maxY(double)。 */
    private static boolean patchRenderGlobal(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (("func_181562_a".equals(mn.name) || "getRenderChunkOffset".equals(mn.name))
                    && mn.desc.startsWith("(Lnet/minecraft/util/math/BlockPos;")) {
                changed |= replaceConst(mn, 256, "maxY");
            } else if ("func_180446_a".equals(mn.name) || "renderEntities".equals(mn.name)) {
                changed |= replaceDoubleConst(mn, 256.0D, "maxYDouble");
            }
        }
        return changed;
    }

    /** 把 LDC 的 double 常量换成 INVOKESTATIC SkyCoreHooks.&lt;hook&gt;()D。 */
    private static boolean replaceDoubleConst(MethodNode mn, double value, String hook) {
        boolean changed = false;
        for (AbstractInsnNode insn : mn.instructions.toArray()) {
            if (!(insn instanceof LdcInsnNode)) {
                continue;
            }
            LdcInsnNode ldc = (LdcInsnNode) insn;
            if (ldc.cst instanceof Double && ((Double) ldc.cst).doubleValue() == value) {
                mn.instructions.set(ldc,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "()D", false));
                changed = true;
            }
        }
        return changed;
    }

    // ------------------------------------------------------ PlayerChunkMapEntry

    /** PlayerChunkMapEntry：blockChanged(int,int,int) 与 update() 换 hook（高处增量更新）。 */
    private static boolean patchPlayerChunkMapEntry(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (("func_187265_a".equals(mn.name) || "blockChanged".equals(mn.name))
                    && "(III)V".equals(mn.desc)) {
                changed |= replaceBodyWithHook(mn, "skycore/management/ChunkMapEntryHooks", "blockChanged",
                        "(Ljava/lang/Object;III)V");
            } else if (("func_187280_d".equals(mn.name) || "update".equals(mn.name))
                    && "()V".equals(mn.desc)) {
                changed |= replaceBodyWithHook(mn, "skycore/management/ChunkMapEntryHooks", "update",
                        "(Ljava/lang/Object;)V");
            }
        }
        return changed;
    }

    /** 把实例方法体换成 this（+ 原参数）传给静态 hook 的调用。 */
    private static boolean replaceBodyWithHook(MethodNode mn, String hookOwner, String hookName, String hookDesc) {
        mn.instructions.clear();
        mn.tryCatchBlocks.clear();
        if (mn.localVariables != null) {
            mn.localVariables.clear();
        }
        InsnList il = mn.instructions;
        int slot = 0;
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        slot = 1;
        int i = mn.desc.indexOf('(') + 1;
        while (i < mn.desc.length() && mn.desc.charAt(i) != ')') {
            char c = mn.desc.charAt(i);
            if (c == 'I' || c == 'Z' || c == 'B' || c == 'S' || c == 'C') {
                il.add(new VarInsnNode(Opcodes.ILOAD, slot));
                slot += 1;
                i += 1;
            } else if (c == 'J') {
                il.add(new VarInsnNode(Opcodes.LLOAD, slot));
                slot += 2;
                i += 1;
            } else if (c == 'D') {
                il.add(new VarInsnNode(Opcodes.DLOAD, slot));
                slot += 2;
                i += 1;
            } else if (c == 'F') {
                il.add(new VarInsnNode(Opcodes.FLOAD, slot));
                slot += 1;
                i += 1;
            } else if (c == 'L') {
                il.add(new VarInsnNode(Opcodes.ALOAD, slot));
                slot += 1;
                i = mn.desc.indexOf(';', i) + 1;
            } else {
                i += 1;
            }
        }
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false));
        il.add(new InsnNode(Opcodes.RETURN));
        mn.maxStack = 8;
        mn.maxLocals = slot;
        return true;
    }

    // ------------------------------------------------------- NetHandlerPlayClient

    /** NetHandlerPlayClient.handleChunkData：两处 256 → maxY。 */
    private static boolean patchNetHandler(ClassNode cn) {
        boolean changed = false;
        for (MethodNode mn : cn.methods) {
            if (("func_147263_a".equals(mn.name) || "handleChunkData".equals(mn.name))
                    && "(Lnet/minecraft/network/play/server/SPacketChunkData;)V".equals(mn.desc)) {
                changed |= replaceConst(mn, 256, "maxY");
            }
        }
        return changed;
    }

    // --------------------------------------------------------- SPacketChunkData

    private static volatile byte[] chunkDataReplacementBytes;

    /** 用改名后的 SkyChunkPacket 代替原版 SPacketChunkData（方法名重映射到 SRG）。 */
    private static byte[] chunkDataReplacement() {
        byte[] cached = chunkDataReplacementBytes;
        if (cached != null) {
            return cached;
        }
        synchronized (SkyCoreTransformer.class) {
            if (chunkDataReplacementBytes != null) {
                return chunkDataReplacementBytes;
            }
            try {
                byte[] raw = readResource("/skycore/network/SkyChunkPacket.class");
                ClassReader cr = new ClassReader(raw);
                ClassWriter cw = new ClassWriter(0);
                cr.accept(new ClassRemapper(cw, new ChunkPacketRemapper()), 0);
                chunkDataReplacementBytes = cw.toByteArray();
                System.out.println("[SkyCore] built SPacketChunkData replacement");
                return chunkDataReplacementBytes;
            } catch (Throwable t) {
                System.err.println("[SkyCore] failed to build SPacketChunkData replacement: " + t);
                t.printStackTrace();
                return null;
            }
        }
    }

    private static byte[] readResource(String path) throws IOException {
        InputStream in = SkyCoreTransformer.class.getResourceAsStream(path);
        if (in == null) {
            throw new IOException("missing resource " + path);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static final class ChunkPacketRemapper extends Remapper {
        private static final String FROM = "skycore/network/SkyChunkPacket";
        private static final String TO = "net/minecraft/network/play/server/SPacketChunkData";

        @Override
        public String map(String internalName) {
            if (FROM.equals(internalName)) {
                return TO;
            }
            return internalName;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            if (FROM.equals(owner) || TO.equals(owner)) {
                if ("readPacketData".equals(name)) {
                    return "func_148837_a";
                }
                if ("writePacketData".equals(name)) {
                    return "func_148840_b";
                }
                if ("processPacket".equals(name)) {
                    return "func_148833_a";
                }
                if ("getChunkX".equals(name)) {
                    return "func_149273_e";
                }
                if ("getChunkZ".equals(name)) {
                    return "func_149271_f";
                }
                if ("isFullChunk".equals(name)) {
                    return "func_149274_i";
                }
                if ("getExtractedSize".equals(name)) {
                    return "func_149276_g";
                }
                if ("getTileEntityTags".equals(name)) {
                    return "func_189554_f";
                }
                if ("getReadBuffer".equals(name)) {
                    return "func_186946_a";
                }
            }
            return name;
        }
    }

    // -------------------------------------------------------------- Nothirium

    private static boolean isNothiriumTarget(String className) {
        return NOTHIRIUM_WORLD_UTIL.equals(className)
                || NOTHIRIUM_RENDER_CHUNK.equals(className)
                || NOTHIRIUM_DIRECTION_DOWN.equals(className)
                || NOTHIRIUM_CHUNK_RENDER_MANAGER.equals(className);
    }

    /**
     * Nothirium（客户端渲染 mod）适配：它用自己的区块渲染器替换了原版渲染，
     * 有几处写死了原版「16 段」——段号 ≥16 会被当成越界（Y 256 以上不画 / 不刷新）。
     * 把这几处的 16 换成 {@link SkyCoreHooks#sectionCount()}（maxY=256 时仍是 16）。
     *
     * <ul>
     *   <li>{@code WorldUtil.getSection(World,int,int,int)}：段号上限（≥16 返回 null）</li>
     *   <li>{@code RenderChunk.markDirty()}：段号上限（≥16 只 setAllVisible，不刷新）</li>
     *   <li>{@code Direction$1.isFaceCulled(...)}（DOWN）：段号 ≥16 就把底面剔除</li>
     *   <li>{@code ChunkRenderManager.totalSections()}：F3 统计里的 Math.min(r, 16)</li>
     * </ul>
     *
     * <p>注意 {@code Direction$2}（UP）里的 16 是 {@code getY() + 16} 的段高，不能动。</p>
     */
    private static byte[] patchNothirium(byte[] basicClass, String target) {
        try {
            ClassNode cn = new ClassNode(Opcodes.ASM5);
            new ClassReader(basicClass).accept(cn, 0);
            boolean changed = false;
            if (NOTHIRIUM_WORLD_UTIL.equals(target)) {
                for (MethodNode mn : cn.methods) {
                    if ("getSection".equals(mn.name) && NOTHIRIUM_GET_SECTION_DESC.equals(mn.desc)) {
                        changed |= replaceConst(mn, 16, "sectionCount");
                    }
                }
            } else if (NOTHIRIUM_RENDER_CHUNK.equals(target)) {
                for (MethodNode mn : cn.methods) {
                    if ("markDirty".equals(mn.name) && "()V".equals(mn.desc)) {
                        changed |= replaceConst(mn, 16, "sectionCount");
                    }
                }
            } else if (NOTHIRIUM_DIRECTION_DOWN.equals(target)) {
                for (MethodNode mn : cn.methods) {
                    if ("isFaceCulled".equals(mn.name)) {
                        changed |= replaceConst(mn, 16, "sectionCount");
                    }
                }
            } else if (NOTHIRIUM_CHUNK_RENDER_MANAGER.equals(target)) {
                for (MethodNode mn : cn.methods) {
                    if ("totalSections".equals(mn.name) && "()I".equals(mn.desc)) {
                        changed |= replaceConst(mn, 16, "sectionCount");
                    }
                }
            }
            if (!changed) {
                System.out.println("[SkyCore] " + target + ": no Nothirium 16-section site matched (nothing changed)");
                return basicClass;
            }
            ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cn.accept(cw);
            System.out.println("[SkyCore] transformer patched " + target + " (Nothirium)");
            return cw.toByteArray();
        } catch (Throwable t) {
            System.err.println("[SkyCore] Nothirium transformer failed on " + target + ": " + t);
            t.printStackTrace();
            return basicClass;
        }
    }

    // ------------------------------------------------------------------ helpers

    /** 把方法里的 int 常量（BIPUSH/SIPUSH/LDC）换成 INVOKESTATIC SkyCoreHooks.&lt;hook&gt;()I。 */
    private static boolean replaceConst(MethodNode mn, int value, String hook) {
        boolean changed = false;
        for (AbstractInsnNode insn : mn.instructions.toArray()) {
            int op = insn.getOpcode();
            if (insn instanceof IntInsnNode && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) {
                IntInsnNode push = (IntInsnNode) insn;
                if (push.operand == value) {
                    mn.instructions.set(push,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "()I", false));
                    changed = true;
                }
            } else if (insn instanceof LdcInsnNode) {
                LdcInsnNode ldc = (LdcInsnNode) insn;
                if (ldc.cst instanceof Integer && ((Integer) ldc.cst).intValue() == value) {
                    mn.instructions.set(ldc,
                            new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, "()I", false));
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode start) {
        for (AbstractInsnNode i = start.getNext(); i != null; i = i.getNext()) {
            if (i.getOpcode() >= 0) {
                return i;
            }
        }
        return null;
    }
}
