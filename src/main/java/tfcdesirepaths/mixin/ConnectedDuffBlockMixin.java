package tfcdesirepaths.mixin;

import net.dries007.tfc.common.blocks.plant.PlantRegrowth;
import net.dries007.tfc.common.blocks.soil.ConnectedDuffBlock;
import net.dries007.tfc.common.blocks.soil.ConnectedGrassBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tfcdesirepaths.Config;
import tfcdesirepaths.GrassDynamics;

/**
 * ConnectedDuffBlock overrides randomTick and never calls super, so the grass mixin does not see it.
 * Duff does not spread. It still places a rising rock when it can remain grass.
 */
@Mixin(ConnectedDuffBlock.class)
public abstract class ConnectedDuffBlockMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void tfcdesirepaths$randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!Config.TOGGLE_DYNAMIC_GRASS.get()) {
            return;
        }
        ConnectedGrassBlock block = (ConnectedGrassBlock) (Object) this;
        if (GrassDynamics.tickBase(block, state, level, pos)) {
            PlantRegrowth.placeRisingRock(level, pos.above(), random);
        }
        ci.cancel();
    }
}
