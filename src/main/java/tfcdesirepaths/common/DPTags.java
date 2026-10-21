package tfcdesirepaths.common;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import tfcdesirepaths.TFCDesirePaths;

public final class DPTags {
    private DPTags() {}

    public static final class Blocks {
        public static final TagKey<Block> TRAMPLE_BLACKLIST = block("trample_blacklist");
        public static final TagKey<Block> TRAMPLE_WHITELIST = block("trample_whitelist");
        /** Gravel, cobble, and raw rock. Worn down only while toggleRockBlocks is on. */
        public static final TagKey<Block> ROCK_WEAR = block("rock_wear");

        private static TagKey<Block> block(String path) {
            return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TFCDesirePaths.MOD_ID, path));
        }

        private Blocks() {}
    }

    public static final class Entities {
        public static final TagKey<EntityType<?>> TRAMPLING_ENTITIES = entity("trampling_entities");
        public static final TagKey<EntityType<?>> ENTITY_BLACKLIST = entity("entity_blacklist");

        private static TagKey<EntityType<?>> entity(String path) {
            return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(TFCDesirePaths.MOD_ID, path));
        }

        private Entities() {}
    }
}
