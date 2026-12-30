package tfcdesirepaths;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.comment(
            "Block compaction uses the tfcdesirepaths:compact recipe type.",
            "A datapack can add recipes and change the chance."
        );
        BUILDER.push("general");
    }

    public static final ModConfigSpec.BooleanValue ENABLE_DEBUG = BUILDER
        .comment("When enabled, prints debug values to the log.")
        .translation("tfcdesirepaths.config.general.enable_debug")
        .define("enableDebug", false);
    public static final ModConfigSpec.BooleanValue ALL_MOBS = BUILDER
        .comment("When enabled, animals create paths. This can be expensive with many entities.")
        .translation("tfcdesirepaths.config.general.all_mobs")
        .define("allMobs", true);
    public static final ModConfigSpec.BooleanValue TOGGLE_CARTS = BUILDER
        .comment("Should carts compact blocks? Also requires the cart mod and the trampling_entities tag.")
        .translation("tfcdesirepaths.config.general.toggle_carts")
        .define("toggleCarts", true);
    public static final ModConfigSpec.BooleanValue TOGGLE_ROCK_BLOCKS = BUILDER
        .comment("When enabled, gravel, cobble, and raw rock in the rock_wear tag can be worn down.")
        .translation("tfcdesirepaths.config.general.toggle_rock_blocks")
        .define("toggleRockBlocks", true);
    public static final ModConfigSpec.BooleanValue DESTROY_VEGETATION = BUILDER
        .comment("When enabled, vegetation such as tall grass is destroyed. Placed items and groundcover stay on the block.")
        .translation("tfcdesirepaths.config.general.destroy_vegetation")
        .define("destroyVegetation", true);
    public static final ModConfigSpec.BooleanValue TOGGLE_DYNAMIC_GRASS = BUILDER
        .comment("Grass and duff gain or lose degradation from sky light and the season. Trampling still runs when this is off, and then skips the intermediate stages.")
        .translation("tfcdesirepaths.config.general.toggle_dynamic_grass")
        .define("toggleDynamicGrass", true);
    public static final ModConfigSpec.DoubleValue PLAYER_SPEED_THRESHOLD = BUILDER
        .comment(
            "The minimum speed the player should move at, in order for blocks to compact.",
            "Player sneaking is about 0.06, walking is about 0.215 and sprinting is above 0.26."
        )
        .translation("tfcdesirepaths.config.general.player_speed_threshold")
        .defineInRange("playerSpeedThreshold", 0.15, 0.0, Double.MAX_VALUE);
    public static final ModConfigSpec.DoubleValue MOB_SPEED_THRESHOLD = BUILDER
        .comment("The minimum speed a mob should move at, in order for blocks to compact.")
        .translation("tfcdesirepaths.config.general.mob_speed_threshold")
        .defineInRange("mobSpeedThreshold", 0.15, 0.0, Double.MAX_VALUE);
    public static final ModConfigSpec.DoubleValue CART_SPEED_THRESHOLD = BUILDER
        .comment("The minimum speed a cart should move at, in order for blocks to compact.")
        .translation("tfcdesirepaths.config.general.cart_speed_threshold")
        .defineInRange("cartSpeedThreshold", 0.07, 0.0, Double.MAX_VALUE);
    public static final ModConfigSpec.DoubleValue CART_COMPACT_FACTOR = BUILDER
        .comment("Divides the cart compaction chance together with speed. A higher value makes a path less likely.")
        .translation("tfcdesirepaths.config.general.cart_compact_factor")
        .defineInRange("cartCompactFactor", 10.0, 1.0, Double.MAX_VALUE);

    public static final ModConfigSpec SPEC = BUILDER.pop().build();

    private Config() {}
}
