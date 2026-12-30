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
 */
public final class SkyCoreTransformer implements IClassTransformer {

    private static final String HOOKS = "skycore/core/SkyCoreHooks";

    private static final String CHUNK = "net.minecraft.world.chunk.Chunk";
    private static final String WORLD = "net.minecraft.world.World";
    private static final String WORLD_PROVIDER = "net.minecraft.world.WorldProvider";
    private static final String CHUNK_CACHE = "net.minecraft.world.ChunkCache";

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
            boolean chunk = CHUNK.equals(target) || CHUNK.equals(name);
            boolean world = WORLD.equals(target) || WORLD.equals(name);
            boolean provider = WORLD_PROVIDER.equals(target) || WORLD_PROVIDER.equals(name);
            boolean cache = CHUNK_CACHE.equals(target) || CHUNK_CACHE.equals(name);
            if (!chunk && !world && !provider && !cache) {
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
            } else if (("func_76615_h".equals(mn.name) || "relightBlock".equals(mn.name))
                    && "(III)V".equals(mn.desc)) {
                changed |= dropHeightMask(mn);
            } else if (("func_76606_c".equals(mn.name) || "isEmptyBetween".equals(mn.name))
                    && "(II)Z".equals(mn.desc)) {
                changed |= replaceConst(mn, 256, "maxY");
                changed |= replaceConst(mn, 255, "maxYMinus1");
            }
        }
        return changed;
    }

    /** 构造函数：new ExtendedBlockStorage[16] / new ClassInheritanceMultiMap[16] → sectionCount()。 */
    private static boolean patchChunkCtor(MethodNode mn) {
        boolean changed = false;
        for (AbstractInsnNode insn : mn.instructions.toArray()) {
            if (!(insn instanceof IntInsnNode)) {
                continue;
            }
            IntInsnNode push = (IntInsnNode) insn;
            if (push.getOpcode() != Opcodes.BIPUSH || push.operand != 16) {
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
            if (!"net/minecraft/world/chunk/storage/ExtendedBlockStorage".equals(arr.desc)
                    && !"net/minecraft/util/ClassInheritanceMultiMap".equals(arr.desc)) {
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
