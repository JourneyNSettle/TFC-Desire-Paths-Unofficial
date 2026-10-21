package tfcdesirepaths;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import tfcdesirepaths.common.recipes.DPRecipeSerializers;
import tfcdesirepaths.common.recipes.DPRecipeTypes;

@Mod(TFCDesirePaths.MOD_ID)
public class TFCDesirePaths {
    public static final String MOD_ID = "tfcdesirepaths";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TFCDesirePaths(IEventBus modBus, ModContainer container) {
        DPRecipeTypes.RECIPE_TYPES.register(modBus);
        DPRecipeSerializers.SERIALIZERS.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, Config.SPEC);
        NeoForge.EVENT_BUS.addListener(PathEvent::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PathEvent::onEntityTick);
        NeoForge.EVENT_BUS.addListener(PathEvent::onTagsUpdated);
        NeoForge.EVENT_BUS.addListener(PathEvent::onServerStarted);
    }
}
