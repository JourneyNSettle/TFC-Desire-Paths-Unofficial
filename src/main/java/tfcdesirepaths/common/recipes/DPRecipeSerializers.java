package tfcdesirepaths.common.recipes;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import tfcdesirepaths.TFCDesirePaths;

public final class DPRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, TFCDesirePaths.MOD_ID);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CompactionRecipe>> COMPACT = SERIALIZERS.register("compact", () -> CompactionRecipe.SERIALIZER);

    private DPRecipeSerializers() {}
}
