package skycore.core;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import java.util.Map;

/**
 * SkyCore coremod 入口（Forge 1.12.2 IFMLLoadingPlugin）。
 *
 * <p>在 manifest 里登记：{@code FMLCorePlugin: skycore.core.SkyCorePlugin}、
 * {@code FMLCorePluginContainsFMLMod: true}。</p>
 */
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions({"skycore.core."})
public final class SkyCorePlugin implements IFMLLoadingPlugin {

    @Override
    public String[] getASMTransformerClass() {
        return new String[]{SkyCoreTransformer.class.getName()};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
