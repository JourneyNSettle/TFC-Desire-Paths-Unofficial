package tfcdesirepaths.mixin;

import net.dries007.tfc.util.Helpers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tfcdesirepaths.Config;
import tfcdesirepaths.PathEvent;
import tfcdesirepaths.TFCDesirePaths;
import tfcdesirepaths.common.DPTags;
import tfcdesirepaths.common.recipes.CompactionRecipe;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Unique
    private static double tfcdesirepaths$speed = 0.001;
    @Unique
    private static int tfcdesirepaths$debugCooldown = 1000;

    @Inject(method = "tick", at = @At("TAIL"))
    private void tfcdesirepaths$tick(CallbackInfo ci) {
        if (!Config.TOGGLE_CARTS.get() || !ModList.get().isLoaded("astikorcarts")) {
            return;
        }
        Entity entity = (Entity) (Object) this;
        if (!Helpers.isEntity(entity, DPTags.Entities.TRAMPLING_ENTITIES)) {
            return;
        }

        BlockPos pos = entity.blockPosition();
        double moved = PathEvent.horizontalSpeed(entity);
        if (moved > 0.0) {
            tfcdesirepaths$speed = moved;
        }
        if (Config.ENABLE_DEBUG.get()) {
            if (tfcdesirepaths$debugCooldown == 0) {
                TFCDesirePaths.LOGGER.debug("[Cart] Pos Y: {}", pos.getY());
                TFCDesirePaths.LOGGER.debug("[Cart] Speed: {}", tfcdesirepaths$speed);
                tfcdesirepaths$debugCooldown = 100;
            } else {
                tfcdesirepaths$debugCooldown--;
            }
        }
        if (!(entity.level() instanceof ServerLevel level) || tfcdesirepaths$speed <= Config.CART_SPEED_THRESHOLD.get()) {
            return;
        }

        // Two points beside the cart, 1.7 blocks out, matching the 1.3 wheel offsets.
        for (int i = 0; i < 3; i++) {
            if (i == 1) {
                continue;
            }
            float offset = 38.0F - i * 38.0F;
            double x = entity.getX() + Math.sin(Math.toRadians(entity.getYRot() - offset)) * 1.7;
            double z = entity.getZ() - Math.cos(Math.toRadians(entity.getYRot() - offset)) * 1.7;
            BlockPos wheel = BlockPos.containing(new Vec3(x, pos.getY(), z));
            CompactionRecipe atWheel = CompactionRecipe.select(level, wheel, level.getBlockState(wheel));
            if (atWheel != null && atWheel.snow()) {
                PathEvent.compactCart(level, wheel, entity, atWheel, tfcdesirepaths$speed);
            } else {
                BlockPos below = wheel.below();
                CompactionRecipe recipe = CompactionRecipe.select(level, below, level.getBlockState(below));
                PathEvent.compactCart(level, below, entity, recipe, tfcdesirepaths$speed);
            }
        }
    }
}
