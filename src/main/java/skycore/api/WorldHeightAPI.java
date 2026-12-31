package skycore.api;

import skycore.SkyCoreConfig;

/**
 * 面向其他 mod 的公开 API（0.0.1 只有查询接口）。
 *
 * <p>0.0.1 里这些值只表示"配置意图"；真正的 Chunk 段存储 / 网络 / 渲染扩展
 * 会在后续版本接上。</p>
 */
public final class WorldHeightAPI {

    /** 预留的最大段数：128（2048 格）。 */
    public static final int RESERVED_MAX_SECTIONS = SkyCoreConfig.RESERVED_MAX_SECTIONS;
    /** 预留的最大世界高度：2048。 */
    public static final int RESERVED_MAX_Y = SkyCoreConfig.RESERVED_MAX_Y;
    /** 默认最大世界高度：1024。 */
    public static final int DEFAULT_MAX_Y = SkyCoreConfig.DEFAULT_MAX_Y;

    private WorldHeightAPI() {
    }

    public static int getMinY() {
        return SkyCoreConfig.getMinWorldY();
    }

    public static int getMaxY() {
        return SkyCoreConfig.getMaxWorldY();
    }

    /** 当前高度范围占用的段数（16 格一段）。 */
    public static int getSectionCount() {
        return (getMaxY() - getMinY()) >> 4;
    }

    /** y 所在的段索引（相对 minY）。 */
    public static int sectionIndex(int y) {
        return (y - getMinY()) >> 4;
    }

    /** y 是否在当前世界高度范围内。 */
    public static boolean isInsideHeight(int y) {
        return y >= getMinY() && y < getMaxY();
    }

    /** 段索引 → 该段最低的世界 Y（minY + section * 16）。 */
    public static int sectionStartY(int sectionIndex) {
        return getMinY() + (sectionIndex << 4);
    }

    /** 段索引是否在当前高度范围内。 */
    public static boolean isSectionInRange(int sectionIndex) {
        return sectionIndex >= 0 && sectionIndex < getSectionCount();
    }

    /** 把 y 夹到 [minY, maxY - 1]。 */
    public static int clampY(int y) {
        if (y < getMinY()) {
            return getMinY();
        }
        return Math.min(y, getMaxY() - 1);
    }
}
