package tfcdesirepaths.common.recipes;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.dries007.tfc.common.blocks.SnowPileBlock;
import net.dries007.tfc.common.recipes.INoopInputRecipe;
import net.dries007.tfc.common.recipes.ingredients.BlockIngredient;
import net.dries007.tfc.util.Helpers;
import net.dries007.tfc.world.chunkdata.ChunkData;
import net.dries007.tfc.world.settings.RockSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import tfcdesirepaths.Config;
import tfcdesirepaths.TFCDesirePaths;
import tfcdesirepaths.common.DPTags;

/**
 * In-world compaction. A mud recipe is chosen ahead of other matches while it is raining,
 * so dirt can become mud in the rain and local gravel when it is dry.
 */
public final class CompactionRecipe implements INoopInputRecipe {
    private static final Codec<BlockState> BLOCK_STATE_CODEC = BuiltInRegistries.BLOCK.byNameCodec().xmap(Block::defaultBlockState, BlockState::getBlock);
    private static final StreamCodec<RegistryFriendlyByteBuf, Block> BLOCK_STREAM = ByteBufCodecs.registry(Registries.BLOCK);

    public static final MapCodec<CompactionRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        BlockIngredient.CODEC.fieldOf("ingredient").forGetter(recipe -> recipe.ingredient),
        BLOCK_STATE_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
        Codec.BOOL.optionalFieldOf("mud", false).forGetter(recipe -> recipe.mud),
        Codec.INT.optionalFieldOf("chance", 0).forGetter(recipe -> recipe.chance),
        Codec.INT.optionalFieldOf("chance_factor", 0).forGetter(recipe -> recipe.chanceFactor),
        Codec.BOOL.optionalFieldOf("use_local_rock", false).forGetter(recipe -> recipe.useLocalRock),
        Codec.BOOL.optionalFieldOf("rock", false).forGetter(recipe -> recipe.rock),
        Codec.BOOL.optionalFieldOf("is_snow", false).forGetter(recipe -> recipe.snow)
    ).apply(instance, CompactionRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CompactionRecipe> STREAM_CODEC = StreamCodec.of(
        (buffer, recipe) -> {
            BlockIngredient.STREAM_CODEC.encode(buffer, recipe.ingredient);
            BLOCK_STREAM.encode(buffer, recipe.output.getBlock());
            buffer.writeBoolean(recipe.mud);
            buffer.writeVarInt(recipe.chance);
            buffer.writeVarInt(recipe.chanceFactor);
            buffer.writeBoolean(recipe.useLocalRock);
            buffer.writeBoolean(recipe.rock);
            buffer.writeBoolean(recipe.snow);
        },
        buffer -> new CompactionRecipe(
            BlockIngredient.STREAM_CODEC.decode(buffer),
            BLOCK_STREAM.decode(buffer).defaultBlockState(),
            buffer.readBoolean(),
            buffer.readVarInt(),
            buffer.readVarInt(),
            buffer.readBoolean(),
            buffer.readBoolean(),
            buffer.readBoolean()
        )
    );

    public static final RecipeSerializer<CompactionRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public MapCodec<CompactionRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CompactionRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    };

    private static RecipeManager cachedManager;
    private static boolean dirty = true;
    private static Map<Block, List<CompactionRecipe>> byBlock = new IdentityHashMap<>();

    private final BlockIngredient ingredient;
    private final BlockState output;
    private final boolean mud;
    private final int chance;
    private final int chanceFactor;
    private final boolean useLocalRock;
    private final boolean rock;
    private final boolean snow;

    public CompactionRecipe(BlockIngredient ingredient, BlockState output, boolean mud, int chance, int chanceFactor, boolean useLocalRock, boolean rock, boolean snow) {
        this.ingredient = ingredient;
        this.output = output;
        this.mud = mud;
        this.chance = chance;
        this.chanceFactor = chanceFactor;
        this.useLocalRock = useLocalRock;
        this.rock = rock;
        this.snow = snow;
    }

    public static void invalidate() {
        dirty = true;
    }

    public static void index(RecipeManager manager) {
        rebuild(manager);
    }

    public int chance() {
        return chance;
    }

    public int chanceFactor() {
        return chanceFactor;
    }

    public boolean snow() {
        return snow;
    }

    public boolean matches(BlockState state) {
        return ingredient.test(state);
    }

    /**
     * @return the recipe that should run at this position, or null when nothing matches
     */
    @Nullable
    public static CompactionRecipe select(ServerLevel level, BlockPos pos, BlockState state) {
        List<CompactionRecipe> matches = lookup(level, state.getBlock());
        CompactionRecipe mudRecipe = null;
        CompactionRecipe other = null;
        for (CompactionRecipe recipe : matches) {
            if (!recipe.matches(state)) {
                continue;
            }
            if (recipe.mud && mudRecipe == null) {
                mudRecipe = recipe;
            } else if (!recipe.mud && other == null) {
                other = recipe;
            }
        }
        if (mudRecipe != null && level.isRainingAt(pos)) {
            return mudRecipe;
        }
        return other != null ? other : mudRecipe;
    }

    /**
     * Rolls {@code chance} and replaces the block. Grass stages call this only after degradation is already at 5.
     * @return true when the block changed
     */
    public boolean apply(ServerLevel level, BlockPos pos, BlockState state, double chance) {
        if (!Config.TOGGLE_ROCK_BLOCKS.get() && (rock || Helpers.isBlock(state, DPTags.Blocks.ROCK_WEAR))) {
            return false;
        }
        if (level.random.nextInt(1 + Mth.floor(chance)) != 0) {
            return false;
        }
        if (snow) {
            SnowPileBlock.removePileOrSnow(level, pos, state);
            return true;
        }
        if (useLocalRock) {
            BlockState local = localGravel(level, pos);
            if (local != null) {
                level.setBlockAndUpdate(pos, local);
                return true;
            }
        }
        if (!mud || level.isRainingAt(pos)) {
            level.setBlockAndUpdate(pos, output);
            return true;
        }
        return false;
    }

    @Nullable
    private static BlockState localGravel(ServerLevel level, BlockPos pos) {
        ChunkData data = ChunkData.get(level, pos);
        if (data.status() != ChunkData.Status.FULL) {
            return null;
        }
        RockSettings rock = data.getRockData().getRock(pos);
        Block gravel = rock.gravel();
        return gravel == null ? null : gravel.defaultBlockState();
    }

    private static List<CompactionRecipe> lookup(ServerLevel level, Block block) {
        RecipeManager manager = level.getRecipeManager();
        if (dirty || manager != cachedManager) {
            rebuild(manager);
        }
        List<CompactionRecipe> recipes = byBlock.get(block);
        return recipes == null ? List.of() : recipes;
    }

    private static void rebuild(RecipeManager manager) {
        Map<Block, List<CompactionRecipe>> next = new IdentityHashMap<>();
        for (RecipeHolder<CompactionRecipe> holder : manager.getAllRecipesFor(DPRecipeTypes.COMPACT.get())) {
            CompactionRecipe recipe = holder.value();
            for (Block block : recipe.ingredient.blocks()) {
                next.computeIfAbsent(block, key -> new ArrayList<>()).add(recipe);
            }
        }
        byBlock = next;
        cachedManager = manager;
        dirty = false;
        TFCDesirePaths.LOGGER.debug("Indexed {} compaction ingredients", next.size());
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(output.getBlock());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return DPRecipeSerializers.COMPACT.get();
    }

    @Override
    public RecipeType<?> getType() {
        return DPRecipeTypes.COMPACT.get();
    }
}
