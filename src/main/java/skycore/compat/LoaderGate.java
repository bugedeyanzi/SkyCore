package skycore.compat;

import net.minecraftforge.common.ForgeVersion;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import org.apache.logging.log4j.Logger;
import skycore.SkyCore;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SkyCore —— 运行环境闸门。
 *
 * <p>支持范围（与 README 的「支持的版本」一致）：
 * <ul>
 *   <li>原版 Forge 1.12.2 —— 支持</li>
 *   <li>Outlands —— 支持</li>
 *   <li>Cleanroom 0.7.0 之前 —— 支持</li>
 *   <li>Cleanroom 0.7.0 及以后 —— <b>无法启用</b>：不注册命令、不读配置、不订阅事件，
 *       只在日志里打 4 行说明，游戏照常运行，<b>不会崩</b>。</li>
 * </ul>
 *
 * <p>为什么用反射：Outlands 的 {@code net.minecraftforge.common.LoaderVersion} 和
 * Cleanroom 的 {@code com.cleanroommc.common.CleanroomVersion} 只在各自的加载器里存在，
 * 编译期不能直接引用，否则在另一方直接 NoClassDefFoundError。</p>
 */
public final class LoaderGate {

    /** Cleanroom 从这个版本开始无法启用（含）：0.7.0。 */
    private static final int[] CLEANROOM_BLOCK_FROM = {0, 7, 0};
    public static final String CLEANROOM_BLOCK_TEXT = "0.7.0";

    private static final Pattern TRIPLE_PATTERN = Pattern.compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");

    public enum Kind {
        OUTLANDS,
        CLEANROOM,
        FORGE
    }

    public static final class Info {

        public final Kind kind;
        /** 加载器自己报出来的版本串，原样保留。 */
        public final String version;
        public final boolean supported;

        Info(final Kind kind, final String version, final boolean supported) {
            this.kind = kind;
            this.version = version;
            this.supported = supported;
        }

        public String describe() {
            switch (kind) {
                case OUTLANDS:
                    return "Outlands " + version;
                case CLEANROOM:
                    return "Cleanroom " + version;
                default:
                    return "Forge " + version;
            }
        }
    }

    private static Info info;

    private LoaderGate() {
    }

    /** 检测一次，之后走缓存。 */
    public static synchronized Info info() {
        if (info == null) {
            info = detect();
        }
        return info;
    }

    /** 当前环境是否在支持范围内。false 时无法启用此 mod。 */
    public static boolean isSupported() {
        return info().supported;
    }

    /**
     * 无法启用时的说明。固定 4 行（中英各一遍），不要增删。
     */
    public static void logUnsupported() {
        final Logger log = SkyCore.logger();
        final Info i = info();

        log.warn("SkyCore 无法启用：{} 不在支持范围内。 / SkyCore cannot be enabled: {} is not supported.",
                i.describe(), i.describe());

        log.warn("支持的版本：Forge 1.12.2、Outlands、Cleanroom {} 之前；Cleanroom {} 及以后不能。 / Supported: Forge 1.12.2, Outlands, Cleanroom before {}; Cleanroom {} and later is not supported.",
                CLEANROOM_BLOCK_TEXT, CLEANROOM_BLOCK_TEXT, CLEANROOM_BLOCK_TEXT, CLEANROOM_BLOCK_TEXT);

        log.warn("本模组不注册命令、不读配置、不订阅事件，没有改动任何东西。 / The mod registers no command, loads no config and hooks no event; nothing was changed.");

        log.warn("游戏会照常运行，这不是崩溃。 / The game keeps running normally - this is not a crash.");
    }

    private static Info detect() {

        // 1) Outlands：net.minecraftforge.common.LoaderVersion（构建号形如 2026.12.14-1）
        final String outlands = firstNonNull(
                staticString("net.minecraftforge.common.LoaderVersion", "getBuildVersion"),
                modVersion("outlands"));
        if (outlands != null) {
            return new Info(Kind.OUTLANDS, outlands, true);
        }

        // 2) Cleanroom：com.cleanroommc.common.CleanroomVersion（0.6.13 / 0.7.20-alpha ...）
        final String cleanroom = firstNonNull(
                staticString("com.cleanroommc.common.CleanroomVersion", "getVersion"),
                modVersion("cleanroom"));
        if (cleanroom != null) {
            return new Info(Kind.CLEANROOM, cleanroom, cleanroomSupported(cleanroom));
        }

        // 3) 其它（原版 Forge 1.12.2）：放行
        return new Info(Kind.FORGE, ForgeVersion.getVersion(), true);
    }

    /** Cleanroom 版本判定：0.7.0 之前支持；0.7.0 及以后不支持。 */
    private static boolean cleanroomSupported(final String version) {
        final Matcher matcher = TRIPLE_PATTERN.matcher(version.trim());
        if (!matcher.find()) {
            return true;
        }
        try {
            final int[] v = {
                    Integer.parseInt(matcher.group(1)),
                    matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2)),
                    matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3))
            };
            return compare(v, CLEANROOM_BLOCK_FROM) < 0;
        } catch (NumberFormatException ignored) {
            return true;
        }
    }

    private static int compare(final int[] a, final int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] < b[i] ? -1 : 1;
            }
        }
        return 0;
    }

    private static String staticString(final String className, final String methodName) {
        try {
            final Class<?> type = Class.forName(className, false, LoaderGate.class.getClassLoader());
            final Method method = type.getMethod(methodName);
            final Object value = method.invoke(null);
            return value instanceof String ? (String) value : null;
        } catch (Exception | LinkageError ignored) {
            return null;
        }
    }

    private static String modVersion(final String modId) {
        try {
            final ModContainer container = Loader.instance().getIndexedModList().get(modId);
            return container == null ? null : container.getVersion();
        } catch (Exception | LinkageError ignored) {
            return null;
        }
    }

    private static String firstNonNull(final String a, final String b) {
        return a != null ? a : b;
    }
}
