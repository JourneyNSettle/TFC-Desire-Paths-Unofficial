package tfcdesirepaths.mixin;

import net.dries007.tfc.common.blocks.plant.PlantRegrowth;
import net.dries007.tfc.common.blocks.soil.ConnectedGrassBlock;
import net.dries007.tfc.common.blocks.soil.IDirtBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tfcdesirepaths.Config;
import tfcdesirepaths.GrassDynamics;
import tfcdesirepaths.PathEvent;

@Mixin(ConnectedGrassBlock.class)
public abstract class ConnectedGrassBlockMixin {
    @Shadow
    protected abstract BlockState updateStateFromNeighbors(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state);

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"))
    private void tfcdesirepaths$addDegradation(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(PathEvent.DEGRADATION);
    }

    /**
     * Duff overrides randomTick and does not call super, so this inject does not run for duff.
     */
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void tfcdesirepaths$randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!Config.TOGGLE_DYNAMIC_GRASS.get()) {
            return;
        }
        ConnectedGrassBlock block = (ConnectedGrassBlock) (Object) this;
        if (!GrassDynamics.tickBase(block, state, level, pos)) {
            ci.cancel();
            return;
        }

        BlockPos.MutableBlockPos cursor = pos.mutable();
        cursor.move(0, 1, 0);
        if (level.getMaxLocalRawBrightness(cursor) >= 9) {
            for (int i = 0; i < 4; i++) {
                cursor.setWithOffset(pos, random.nextInt(3) - 1, random.nextInt(5) - 3, random.nextInt(3) - 1);
                BlockState stateAt = level.getBlockState(cursor);
                if (stateAt.getBlock() instanceof IDirtBlock dirt) {
                    BlockState grassState = dirt.getGrass();
                    if (grassState.hasProperty(PathEvent.DEGRADATION)) {
                        if (block.canPropagate(grassState, level, cursor) && GrassDynamics.potential(level, cursor) < 6) {
                            level.setBlockAndUpdate(cursor, updateStateFromNeighbors(level, cursor, grassState.setValue(PathEvent.DEGRADATION, 5)));
                        }
                    } else {
                        level.setBlockAndUpdate(cursor, updateStateFromNeighbors(level, cursor, grassState));
                    }
                }
            }
        }
        PlantRegrowth.placeRisingRock(level, pos.above(), random);
        ci.cancel();
    }
}
