package tfcdesirepaths;

import net.dries007.tfc.common.TFCTags;
import net.dries007.tfc.common.blocks.GroundcoverBlock;
import net.dries007.tfc.common.blocks.devices.PlacedItemBlock;
import net.dries007.tfc.common.blocks.soil.ConnectedGrassBlock;
import net.dries007.tfc.util.Helpers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import tfcdesirepaths.common.DPTags;
import tfcdesirepaths.common.recipes.CompactionRecipe;

public final class PathEvent {
    public static final IntegerProperty DEGRADATION = IntegerProperty.create("degradation", 0, 5);

    /** Last non-zero horizontal speed. Standing still keeps it, matching 1.3. Shared by players and mobs. */
    private static double speed = 0.001;
    private static int playerDebugCooldown = 100;
    private static int mobDebugCooldown = 1000;

    private PathEvent() {}

    public static void onTagsUpdated(TagsUpdatedEvent event) {
        CompactionRecipe.invalidate();
    }

    public static void onServerStarted(ServerStartedEvent event) {
        CompactionRecipe.index(event.getServer().getRecipeManager());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        BlockPos pos = player.blockPosition();
        double moved = horizontalSpeed(player);
        if (moved > 0.0) {
            speed = moved;
        }
        debugPlayer(pos);
        if (player.isShiftKeyDown() || player.isSpectator() || !(player.level() instanceof ServerLevel level) || speed <= Config.PLAYER_SPEED_THRESHOLD.get()) {
            return;
        }

        CompactionRecipe atFeet = CompactionRecipe.select(level, pos, level.getBlockState(pos));
        if (atFeet != null && atFeet.snow()) {
            compact(level, pos, player, atFeet, playerChance(player, atFeet));
        } else {
            BlockPos below = pos.below();
            CompactionRecipe recipe = CompactionRecipe.select(level, below, level.getBlockState(below));
            compact(level, below, player, recipe, recipe == null ? 0.0 : playerChance(player, recipe));
        }
    }

    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!Config.ALL_MOBS.get() || !(event.getEntity() instanceof LivingEntity entity) || entity instanceof Player) {
            return;
        }
        if (entity.level().isClientSide() || Helpers.isEntity(entity, DPTags.Entities.ENTITY_BLACKLIST)) {
            return;
        }
        BlockPos pos = entity.blockPosition();
        double moved = horizontalSpeed(entity);
        if (moved > 0.0) {
            speed = moved;
        }
        debugMob(pos);
        if (!(entity.level() instanceof ServerLevel level) || speed <= Config.MOB_SPEED_THRESHOLD.get()) {
            return;
        }

        CompactionRecipe atFeet = CompactionRecipe.select(level, pos, level.getBlockState(pos));
        if (atFeet != null && atFeet.snow()) {
            compact(level, pos, entity, atFeet, atFeet.chance());
        } else {
            BlockPos below = pos.below();
            CompactionRecipe recipe = CompactionRecipe.select(level, below, level.getBlockState(below));
            compact(level, below, entity, recipe, recipe == null ? 0.0 : recipe.chance());
        }
    }

    /**
     * Cart compaction. Chance follows the 1.3 cart formula.
     */
    public static void compactCart(ServerLevel level, BlockPos pos, Entity cart, @Nullable CompactionRecipe recipe, double cartSpeed) {
        if (recipe == null) {
            return;
        }
        double chance = (1.0 + recipe.chance() + recipe.chanceFactor()) / (cartSpeed + Config.CART_COMPACT_FACTOR.get());
        if (Config.DESTROY_VEGETATION.get() && level.random.nextInt(1 + Mth.floor(chance)) == 0) {
            trampleVegetation(level, pos, cart);
        }
        wear(level, pos, recipe, chance);
    }

    /**
     * Blocks per tick. The connection zeroes {@code xo} immediately before {@code ServerPlayer.doTick()},
     * so a player has to use the movement packet stored in {@link ServerPlayer#getKnownMovement()}.
     */
    public static double horizontalSpeed(Entity entity) {
        if (entity instanceof ServerPlayer player) {
            Vec3 known = player.getKnownMovement();
            return Math.sqrt(known.x * known.x + known.z * known.z);
        }
        double dx = entity.getX() - entity.xo;
        double dz = entity.getZ() - entity.zo;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void compact(ServerLevel level, BlockPos pos, Entity entity, @Nullable CompactionRecipe recipe, double chance) {
        if (recipe == null) {
            return;
        }
        if (Config.DESTROY_VEGETATION.get() && level.random.nextInt(1 + recipe.chance()) == 0) {
            trampleVegetation(level, pos, entity);
        }
        wear(level, pos, recipe, chance);
    }

    private static void wear(ServerLevel level, BlockPos pos, CompactionRecipe recipe, double chance) {
        BlockState state = level.getBlockState(pos);
        if (Config.TOGGLE_DYNAMIC_GRASS.get() && state.getBlock() instanceof ConnectedGrassBlock && state.hasProperty(DEGRADATION)) {
            if (level.random.nextInt(1 + Mth.floor(chance)) == 0) {
                int current = state.getValue(DEGRADATION);
                if (current < 5) {
                    level.setBlockAndUpdate(pos, state.setValue(DEGRADATION, current + 1));
                } else {
                    recipe.apply(level, pos, state, chance);
                }
            }
        } else {
            recipe.apply(level, pos, state, chance);
        }
    }

    private static void trampleVegetation(ServerLevel level, BlockPos pos, Entity entity) {
        int height = Mth.ceil(entity.getBbHeight());
        for (int y = 0; y <= height; y++) {
            BlockPos above = pos.above(1 + y);
            Block block = level.getBlockState(above).getBlock();
            // Placed items and groundcover stay lying on the path. Breaking them would drop the stacks.
            if (block instanceof PlacedItemBlock || block instanceof GroundcoverBlock) {
                continue;
            }
            boolean replaceable = block instanceof BushBlock
                || Helpers.isBlock(block, TFCTags.Blocks.SINGLE_BLOCK_REPLACEABLE)
                || Helpers.isBlock(block, DPTags.Blocks.TRAMPLE_WHITELIST);
            if (replaceable && !Helpers.isBlock(block, DPTags.Blocks.TRAMPLE_BLACKLIST)) {
                level.destroyBlock(above, true);
            }
        }
    }

    private static double playerChance(Player player, CompactionRecipe recipe) {
        double sprint = player.isSprinting() ? Mth.clamp(0.1 + speed * 8.0, 1.0, 25.0) : 1.0;
        return (1.0 + recipe.chance() + recipe.chanceFactor()) / sprint;
    }

    private static void debugPlayer(BlockPos pos) {
        if (!Config.ENABLE_DEBUG.get()) {
            return;
        }
        if (playerDebugCooldown == 0) {
            TFCDesirePaths.LOGGER.debug("[Player] Pos Y: {}", pos.below().getY());
            TFCDesirePaths.LOGGER.debug("[Player] Speed: {}", speed);
            playerDebugCooldown = 100;
        } else {
            playerDebugCooldown--;
        }
    }

    private static void debugMob(BlockPos pos) {
        if (!Config.ENABLE_DEBUG.get()) {
            return;
        }
        if (mobDebugCooldown == 0) {
            TFCDesirePaths.LOGGER.debug("[Mob] Pos Y: {}", pos.getY());
            TFCDesirePaths.LOGGER.debug("[Mob] Speed: {}", speed);
            mobDebugCooldown = 100;
        } else {
            mobDebugCooldown--;
        }
    }
}
