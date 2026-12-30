package fr.kodistan.interregne.routes;

import com.mojang.serialization.Codec;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * The blocks players placed by hand in the Overworld, kept with their chunk: earth somebody piled up is the same block as the
 * hill beside it, and a road took it for ground. A block that went another way than broken by a player stays written, and no
 * longer counts since another one stands there ({@link #tient}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class BlocsPoses
{
    private static final String NOM = "blocs_poses";
    /** On a falling block, that it is a player's. */
    private static final String CHUTE = "interregne_pose";
    /** Where a tree may come around its sapling: the widest and the tallest of the game's (2x2 jungle and spruce). */
    private static final int ARBRE = 8;
    private static final int LARGE = 2 * ARBRE + 1;
    private static final int HAUT = 34;
    private static final int REMONTEE = 32;

    /** By block, the positions within the chunk ({@link #cle}). */
    private static final Codec<Map<Integer, Block>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT_STREAM).xmap(BlocsPoses::lire, BlocsPoses::ecrire);

    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, InterregneMod.MODID);
    private static final java.util.function.Supplier<AttachmentType<Map<Integer, Block>>> POSES = TYPES.register(NOM,
      () -> AttachmentType.<Map<Integer, Block>>builder(() -> new HashMap<>()).serialize(CODEC, map -> !map.isEmpty()).build());

    private BlocsPoses()
    {
    }

    public static void register(final IEventBus modBus)
    {
        TYPES.register(modBus);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPose(final BlockEvent.EntityPlaceEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer) || event.getEntity() instanceof FakePlayer || !(event.getLevel() instanceof final ServerLevel level)
              || level != level.getServer().overworld())
        {
            return;
        }
        final List<BlockPos> poses = event instanceof final BlockEvent.EntityMultiPlaceEvent plusieurs
          ? plusieurs.getReplacedBlockSnapshots().stream().map(BlockSnapshot::getPos).toList() : List.of(event.getPos());
        for (final BlockPos pos : poses)
        {
            // Grass that bone meal brought up is nobody's build
            if (poses.size() == 1 || !level.getBlockState(pos).canBeReplaced())
            {
                noter(level, pos);
            }
        }
    }

    private static void noter(final ServerLevel level, final BlockPos pos)
    {
        final ChunkAccess chunk = level.getChunk(pos);
        final Block block = level.getBlockState(pos).getBlock();
        if (chunk.getData(POSES.get()).put(cle(pos.getX(), pos.getY(), pos.getZ()), block) != block)
        {
            chunk.setUnsaved(true);
        }
    }

    /** Sand or gravel a player placed starts to fall: it is still his where it lands. */
    @SubscribeEvent
    public static void onChute(final EntityJoinLevelEvent event)
    {
        if (event.getEntity() instanceof final FallingBlockEntity chute && !event.loadedFromDisk() && event.getLevel() instanceof final ServerLevel level
              && level == level.getServer().overworld())
        {
            final BlockPos pos = chute.blockPosition();
            final ChunkAccess chunk = level.getChunk(pos);
            final Map<Integer, Block> poses = chunk.getExistingDataOrNull(POSES.get());
            final int cle = cle(pos.getX(), pos.getY(), pos.getZ());
            if (poses != null && poses.get(cle) == chute.getBlockState().getBlock())
            {
                poses.remove(cle);
                chunk.setUnsaved(true);
                chute.getPersistentData().putBoolean(CHUTE, true);
            }
        }
    }

    @SubscribeEvent
    public static void onChuteFinie(final EntityLeaveLevelEvent event)
    {
        if (event.getEntity() instanceof final FallingBlockEntity chute && chute.getRemovalReason() == Entity.RemovalReason.DISCARDED
              && event.getLevel() instanceof final ServerLevel level && level == level.getServer().overworld() && chute.getPersistentData().getBoolean(CHUTE)
              && level.getBlockState(chute.blockPosition()).is(chute.getBlockState().getBlock()))
        {
            noter(level, chute.blockPosition());
        }
    }

    /** A player emptied a bucket here: no event of the game tells it. */
    public static void onSeau(final Player player, final Level world, final BlockPos pos)
    {
        if (player instanceof ServerPlayer && !(player instanceof FakePlayer) && world instanceof final ServerLevel level && level == level.getServer().overworld()
              && level.getBlockState(pos).getBlock() instanceof LiquidBlock)
        {
            noter(level, pos);
        }
    }

    /** The middle of a pond fills by itself from the buckets emptied around it: it is the player's as well. */
    @SubscribeEvent
    public static void onSource(final CreateFluidSourceEvent event)
    {
        if (!(event.getLevel() instanceof final ServerLevel level) || level != level.getServer().overworld())
        {
            return;
        }
        for (final Direction side : Direction.Plane.HORIZONTAL)
        {
            final BlockPos voisin = event.getPos().relative(side);
            if (level.isLoaded(voisin) && tient(level, voisin) && level.getFluidState(voisin).isSource())
            {
                noter(level, event.getPos());
                return;
            }
        }
    }

    /** Before a sapling grows: what stands where its tree may come, null when no player planted it. */
    @Nullable
    public static BlockState[] avantArbre(final ServerLevel level, final BlockPos pousse)
    {
        if (level != level.getServer().overworld() || !tient(level, pousse))
        {
            return null;
        }
        final BlockState[] out = new BlockState[LARGE * LARGE * HAUT];
        int i = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(pousse.offset(-ARBRE, 0, -ARBRE), pousse.offset(ARBRE, HAUT - 1, ARBRE)))
        {
            out[i++] = level.isLoaded(pos) ? level.getBlockState(pos) : null;
        }
        return out;
    }

    /** The tree has grown: its trunk and its leaves are the player's like the sapling was. */
    public static void apresArbre(final ServerLevel level, final BlockPos pousse, final BlockState[] avant)
    {
        int i = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(pousse.offset(-ARBRE, 0, -ARBRE), pousse.offset(ARBRE, HAUT - 1, ARBRE)))
        {
            final BlockState etait = avant[i++];
            if (etait != null && level.getBlockState(pos) != etait && !level.getBlockState(pos).canBeReplaced())
            {
                noter(level, pos);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCasse(final BlockEvent.BreakEvent event)
    {
        if (event.getLevel() instanceof final ServerLevel level)
        {
            final ChunkAccess chunk = level.getChunk(event.getPos());
            final Map<Integer, Block> poses = chunk.getExistingDataOrNull(POSES.get());
            if (poses != null && poses.remove(cle(event.getPos().getX(), event.getPos().getY(), event.getPos().getZ())) != null)
            {
                chunk.setUnsaved(true);
            }
        }
    }

    /** What players placed in this chunk. */
    static Map<Integer, Block> de(final ChunkAccess chunk)
    {
        final Map<Integer, Block> poses = chunk.getExistingDataOrNull(POSES.get());
        return poses == null ? Map.of() : poses;
    }

    /** Same, from the saved data of a chunk that is not loaded. */
    static Map<Integer, Block> de(final CompoundTag chunk)
    {
        final CompoundTag attaches = chunk.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        final String nom = InterregneMod.MODID + ":" + NOM;
        return attaches.contains(nom) ? CODEC.parse(NbtOps.INSTANCE, attaches.get(nom)).result().orElse(Map.of()) : Map.of();
    }

    /** Whether the block standing here is the one a player placed (earth turns to grass, to a path or to a field by itself). */
    static boolean tient(final Map<Integer, Block> poses, final int x, final int y, final int z, @Nullable final BlockState ici)
    {
        final Block pose = poses.isEmpty() || ici == null || ici.isAir() ? null : poses.get(cle(x, y, z));
        if (pose instanceof LiquidBlock && !ici.getFluidState().isSource())
        {
            return false;
        }
        return pose != null && (ici.is(pose) || terre(ici) && terre(pose.defaultBlockState()));
    }

    static boolean tient(final ServerLevel level, final BlockPos pos)
    {
        final Map<Integer, Block> poses = de(level.getChunk(pos));
        return !poses.isEmpty() && tient(poses, pos.getX(), pos.getY(), pos.getZ(), level.getBlockState(pos));
    }

    /**
     * Whether the water running here comes from a player's bucket, followed up to its source.
     *
     * @param blocs what stands somewhere, null where it is not known: water coming from there is left alone
     */
    static boolean coule(final Function<BlockPos, BlockState> blocs, final Predicate<BlockPos> posee, final BlockPos depuis)
    {
        BlockPos pos = depuis;
        for (int i = 0; i < REMONTEE; i++)
        {
            final BlockState ici = blocs.apply(pos);
            if (ici == null)
            {
                return true;
            }
            final FluidState eau = ici.getFluidState();
            if (eau.isEmpty() || eau.isSource())
            {
                return eau.isSource() && posee.test(pos);
            }
            final BlockState dessus = blocs.apply(pos.above());
            if (dessus != null && dessus.getFluidState().getType().isSame(eau.getType()))
            {
                pos = pos.above();
                continue;
            }
            BlockPos amont = null;
            int plus = eau.getAmount();
            boolean inconnu = false;
            for (final Direction side : Direction.Plane.HORIZONTAL)
            {
                final BlockState voisin = blocs.apply(pos.relative(side));
                inconnu |= voisin == null;
                if (voisin != null && voisin.getFluidState().getType().isSame(eau.getType()) && voisin.getFluidState().getAmount() > plus)
                {
                    plus = voisin.getFluidState().getAmount();
                    amont = pos.relative(side);
                }
            }
            if (amont == null)
            {
                return inconnu;
            }
            pos = amont;
        }
        return false;
    }

    private static boolean terre(final BlockState state)
    {
        return state.is(BlockTags.DIRT) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND);
    }

    private static int cle(final int x, final int y, final int z)
    {
        return x & 15 | (z & 15) << 4 | y + 2048 << 8;
    }

    private static Map<Integer, Block> lire(final Map<String, IntStream> saved)
    {
        final Map<Integer, Block> out = new HashMap<>();
        saved.forEach((nom, cles) -> {
            final ResourceLocation id = ResourceLocation.tryParse(nom);
            final Block block = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
            cles.forEach(cle -> out.put(cle, block));
        });
        return out;
    }

    private static Map<String, IntStream> ecrire(final Map<Integer, Block> poses)
    {
        final Map<String, List<Integer>> parBloc = new HashMap<>();
        poses.forEach((cle, block) -> parBloc.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(block).toString(), nom -> new ArrayList<>()).add(cle));
        final Map<String, IntStream> out = new HashMap<>();
        parBloc.forEach((nom, cles) -> out.put(nom, cles.stream().mapToInt(Integer::intValue)));
        return out;
    }
}
