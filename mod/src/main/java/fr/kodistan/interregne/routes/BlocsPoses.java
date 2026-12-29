package fr.kodistan.interregne.routes;

import com.mojang.serialization.Codec;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
            final ChunkAccess chunk = level.getChunk(pos);
            chunk.getData(POSES.get()).put(cle(pos.getX(), pos.getY(), pos.getZ()), level.getBlockState(pos).getBlock());
            chunk.setUnsaved(true);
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
        return pose != null && (ici.is(pose) || terre(ici) && terre(pose.defaultBlockState()));
    }

    static boolean tient(final ServerLevel level, final BlockPos pos)
    {
        final Map<Integer, Block> poses = de(level.getChunk(pos));
        return !poses.isEmpty() && tient(poses, pos.getX(), pos.getY(), pos.getZ(), level.getBlockState(pos));
    }

    /** Whether a player's block stands in this column, at {@code bas} or above. */
    static boolean dansLaColonne(final ServerLevel level, final int x, final int z, final int bas)
    {
        final ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        final Map<Integer, Block> poses = de(chunk);
        if (poses.isEmpty())
        {
            return false;
        }
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15); y >= bas; y--)
        {
            if (tient(poses, x, y, z, chunk.getBlockState(pos.set(x, y, z))))
            {
                return true;
            }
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
