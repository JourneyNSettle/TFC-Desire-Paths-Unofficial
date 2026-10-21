package tfcdesirepaths.common.recipes;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import tfcdesirepaths.TFCDesirePaths;

public final class DPRecipeTypes {
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, TFCDesirePaths.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<CompactionRecipe>> COMPACT = RECIPE_TYPES.register("compact", () -> new RecipeType<>() {
        @Override
        public String toString() {
            return "tfcdesirepaths:compact";
        }
    });

    private DPRecipeTypes() {}
}
