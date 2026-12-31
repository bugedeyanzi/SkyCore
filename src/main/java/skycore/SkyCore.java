package skycore;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import org.apache.logging.log4j.Logger;
import skycore.api.WorldHeightAPI;
import skycore.command.CommandSkyCore;
import skycore.compat.LoaderGate;
import skycore.core.SkyCoreHooks;

@Mod(
        modid = SkyCore.MOD_ID,
        name = SkyCore.MOD_NAME,
        version = SkyCore.VERSION,
        acceptableRemoteVersions = "*"
)
public final class SkyCore {

    public static final String MOD_ID = "skycore";
    public static final String MOD_NAME = "SkyCore";
    public static final String VERSION = "0.8.0";

    private static Logger logger;

    public static Logger logger() {
        return logger;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        if (!LoaderGate.isSupported()) {
            // Cleanroom 0.7.0 及以后：无法启用 —— 不读配置、不注册任何东西，只打 4 行说明。
            LoaderGate.logUnsupported();
            return;
        }
        SkyCoreConfig.load(event.getSuggestedConfigurationFile());
        SkyCoreHooks.setRange(SkyCoreConfig.getMinWorldY(), SkyCoreConfig.getMaxWorldY());
        logger.info("[SkyCore] {} loaded: world height {}..{} ({} sections); reserved max {} ({} sections).",
                VERSION,
                WorldHeightAPI.getMinY(), WorldHeightAPI.getMaxY(), WorldHeightAPI.getSectionCount(),
                WorldHeightAPI.RESERVED_MAX_Y, WorldHeightAPI.RESERVED_MAX_SECTIONS);
        if (Loader.isModLoaded("nothirium")) {
            logger.info("[SkyCore] Nothirium detected: Nothirium rendering adapter is active (section limits -> {}).",
                    WorldHeightAPI.getSectionCount());
        }
        if (Loader.isModLoaded("optifine")) {
            logger.warn("[SkyCore] OptiFine detected: SkyCore does NOT adapt OptiFine; rendering above the vanilla height range may be broken.");
        }
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        if (!LoaderGate.isSupported()) {
            return;
        }
        event.registerServerCommand(new CommandSkyCore());
    }
}
