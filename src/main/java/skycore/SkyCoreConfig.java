package skycore;

import net.minecraftforge.common.config.Configuration;
import org.apache.logging.log4j.Logger;

import java.io.File;

/**
 * SkyCore 配置。
 *
 * <p>高度范围按 16 的倍数对齐；段数最多 {@link #RESERVED_MAX_SECTIONS}（128 段 = 2048 格）。
 * 0.1.x 只支持 min_world_y = 0（负的 minY 预留到后续版本）。</p>
 */
public final class SkyCoreConfig {

    /** 预留的最大段数：128 段 = 2048 格。 */
    public static final int RESERVED_MAX_SECTIONS = 128;
    public static final int RESERVED_MAX_Y = RESERVED_MAX_SECTIONS * 16;
    /** 默认最大高度：1024 格 = 64 段。 */
    public static final int DEFAULT_MAX_Y = 1024;

    private static volatile int minWorldY = 0;
    private static volatile int maxWorldY = DEFAULT_MAX_Y;

    private SkyCoreConfig() {
    }

    public static int getMinWorldY() {
        return minWorldY;
    }

    public static int getMaxWorldY() {
        return maxWorldY;
    }

    public static void load(File file) {
        Configuration cfg = new Configuration(file);
        cfg.load();

        // 0.1.x：min 固定 0；负的 min_world_y 预留到后续版本（需要带偏移的段索引）。
        int min = cfg.getInt("min_world_y", "world", 0, 0, 0,
                "Minimum world Y coordinate. Must be 0 in 0.1.x (negative values are reserved for a later version).");
        int max = cfg.getInt("max_world_y", "world", DEFAULT_MAX_Y, 256, RESERVED_MAX_Y,
                "Maximum world Y coordinate. Must be a multiple of 16. "
                        + DEFAULT_MAX_Y + " (64 sections) is the default; "
                        + RESERVED_MAX_Y + " (128 sections) is reserved.");

        min = Math.floorDiv(min, 16) * 16;
        max = Math.floorDiv(max, 16) * 16;

        if (max <= min) {
            logger().warn("[SkyCore] max_world_y ({}) <= min_world_y ({}); resetting to 0..256.", max, min);
            min = 0;
            max = 256;
        }
        int sections = (max - min) / 16;
        if (sections > RESERVED_MAX_SECTIONS) {
            int clamped = min + RESERVED_MAX_SECTIONS * 16;
            logger().warn("[SkyCore] world height {}..{} needs {} sections (> {}); clamping max_world_y to {}.",
                    min, max, sections, RESERVED_MAX_SECTIONS, clamped);
            max = clamped;
        }

        minWorldY = min;
        maxWorldY = max;
        if (cfg.hasChanged()) {
            cfg.save();
        }
    }

    private static Logger logger() {
        return SkyCore.logger();
    }
}
