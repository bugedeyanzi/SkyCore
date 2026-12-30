package skycore.core;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SkyCore 运行时钩子：coremod 改写的字节码会调用这里的静态方法。
 *
 * <p>配置读取前用默认值 0..1024（64 段）；{@code SkyCore.preInit} 读配置后
 * 调用 {@link #setRange(int, int)} 更新。</p>
 *
 * <p>本类处于 coremod 包内（{@code skycore.core.} 在 TransformerExclusions 里），
 * 不会被任何 transformer 改写。</p>
 */
public final class SkyCoreHooks {

    private static final Pattern TRIPLE = Pattern.compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");

    private static volatile int minY = 0;
    private static volatile int maxY = 1024;

    private static volatile Boolean transformAllowed;

    private SkyCoreHooks() {
    }

    public static int minY() {
        return minY;
    }

    public static int maxY() {
        return maxY;
    }

    public static int maxYMinus1() {
        return maxY - 1;
    }

    /** maxY 作为 double（渲染代码里 entity.posY 比较用）。 */
    public static double maxYDouble() {
        return maxY;
    }

    public static int sectionCount() {
        return (maxY - minY) >> 4;
    }

    /** 光照检查队列上限：每段 256 个位置（16 x 16）。原版写死 4096 = 16 段。 */
    public static int lightCheckLimit() {
        return sectionCount() * 256;
    }

    public static void setRange(int min, int max) {
        minY = min;
        maxY = max;
    }

    /**
     * 该不该改字节码：Cleanroom 0.7.0 及以后不能启用（与 {@code LoaderGate} 判定一致）。
     * 只用反射读版本号，不碰 FML Loader，coremod 阶段也能调用。
     */
    public static boolean shouldTransform() {
        Boolean cached = transformAllowed;
        if (cached != null) {
            return cached;
        }
        synchronized (SkyCoreHooks.class) {
            if (transformAllowed == null) {
                transformAllowed = computeAllowed();
            }
            return transformAllowed;
        }
    }

    private static boolean computeAllowed() {
        try {
            String cr = staticString("com.cleanroommc.common.CleanroomVersion", "getVersion");
            if (cr != null && cleanroomBlocked(cr)) {
                return false;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    /** Cleanroom 0.7.0 及以后 → true（不能用）。 */
    private static boolean cleanroomBlocked(String version) {
        Matcher m = TRIPLE.matcher(version.trim());
        if (!m.find()) {
            return false;
        }
        try {
            int major = Integer.parseInt(m.group(1));
            int minor = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (major > 0) {
                return true;
            }
            return minor >= 7;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String staticString(String className, String methodName) {
        try {
            Class<?> type = Class.forName(className, false, SkyCoreHooks.class.getClassLoader());
            Method method = type.getMethod(methodName);
            Object value = method.invoke(null);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
