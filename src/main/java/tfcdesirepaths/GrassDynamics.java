package tfcdesirepaths;

import net.dries007.tfc.common.blocks.soil.ConnectedGrassBlock;
import net.dries007.tfc.util.calendar.Calendars;
import net.dries007.tfc.util.calendar.Month;
import net.dries007.tfc.util.calendar.Season;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Light and season changes for connected grass and duff.
 * The month is the absolute calendar month: 1.3 used one global month, and TFC 4 names that {@code getAbsoluteCalendarMonthOfYear}.
 */
public final class GrassDynamics {
    private GrassDynamics() {}

    /**
     * Applies the 1/64 light tick and the "cannot be grass" decay.
     * @return true when the original state can still be grass, so the caller may spread or place a rising rock
     */
    public static boolean tickBase(ConnectedGrassBlock block, BlockState state, ServerLevel level, BlockPos pos) {
        int potential = potential(level, pos);
        if (state.hasProperty(PathEvent.DEGRADATION) && potential != state.getValue(PathEvent.DEGRADATION) && level.random.nextInt(64) == 0) {
            Month month = Calendars.get(level).getAbsoluteCalendarMonthOfYear();
            int current = state.getValue(PathEvent.DEGRADATION);
            if (month.getSeason() != Season.WINTER && current > 0 && potential < current) {
                level.setBlockAndUpdate(pos, state.setValue(PathEvent.DEGRADATION, current - 1));
            }
            if (potential > current) {
                raise(level, pos, state, block.getDirt());
            }
        }

        if (!block.canBeGrass(state, level, pos)) {
            if (level.isAreaLoaded(pos, 3)) {
                if (state.hasProperty(PathEvent.DEGRADATION)) {
                    if (potential > state.getValue(PathEvent.DEGRADATION)) {
                        raise(level, pos, state, block.getDirt());
                    }
                } else {
                    level.setBlockAndUpdate(pos, block.getDirt());
                }
            }
            return false;
        }
        return true;
    }

    public static int potential(ServerLevel level, BlockPos pos) {
        int light = level.getBrightness(LightLayer.SKY, pos.above());
        if (light <= 7) {
            return 6;
        } else if (light <= 8) {
            return 5;
        } else if (light <= 9) {
            return 4;
        } else if (light <= 10) {
            return 3;
        } else if (light <= 11) {
            return 2;
        } else if (light <= 12) {
            return 1;
        }
        return 0;
    }

    private static void raise(ServerLevel level, BlockPos pos, BlockState state, BlockState dirt) {
        int next = state.getValue(PathEvent.DEGRADATION) + 1;
        if (next > 5) {
            level.setBlockAndUpdate(pos, dirt);
        } else {
            level.setBlockAndUpdate(pos, state.setValue(PathEvent.DEGRADATION, next));
        }
    }
}
