package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * The mound of gold of the Imperial Treasury (n° 4) follows the Empire's treasury: a tier of it stands only once the treasury
 * has earned it (see {@link Tresor#THRESHOLDS}), so that a rich Empire shows in the palace and a poor one shows its bare floor.
 * <p>
 * The palace's generation sets a marker block at a known place of the mound: {@link #register} remembers where, and which way
 * the palace was turned (the facing the marker was given). Every two seconds the tiers that should show are compared with those
 * that do; a mound whose chunk is not loaded waits for it. Only air and the mound's own blocks are ever replaced.
 * <p>
 * The mound is filled again after every restart and change of tier, so it is a living decor, never a mine: broken, its blocks
 * drop nothing, and an explosion leaves them (CIT-01: its gold blocks, mined and sold to the Hôtel des Ventes, made Couronnes
 * out of nothing at every refill).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ImperialHoard extends SavedData
{
    private static final String NAME = "interregne_imperial_hoard";
    private static final int INTERVAL = 40;

    /** Where each mound's anchor stands, by dimension, with the facing the palace was drawn toward. */
    private final Map<ResourceKey<Level>, Map<BlockPos, Direction>> anchors = new HashMap<>();

    /** The tiers each mound shows, as last laid out. Not saved: a restart lays them out again, which changes nothing. */
    private final Map<BlockPos, Integer> shown = new HashMap<>();

    private static int ticks;

    public static ImperialHoard get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ImperialHoard::new, ImperialHoard::load, null), NAME);
    }

    /**
     * Remembers a hoard anchor the "pnj" layer has just set, and the facing it was set with.
     */
    public void register(final ServerLevel level, final BlockPos pos, final Direction facing)
    {
        anchors.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(pos.immutable(), facing);
        shown.remove(pos);
        setDirty();
    }

    /**
     * Forgets a hoard anchor (the GameTests, which lay a mound of their own and must not leave it followed).
     */
    public void forget(final ServerLevel level, final BlockPos pos)
    {
        final Map<BlockPos, Direction> positions = anchors.get(level.dimension());
        if (positions != null && positions.remove(pos) != null)
        {
            shown.remove(pos);
            setDirty();
        }
    }

    /**
     * The world position of a mound column, from the anchor, the turn of the palace and the column in the palace's frame.
     */
    static BlockPos column(final BlockPos anchor, final Rotation turn, final int x, final int dy, final int z)
    {
        return anchor.offset(new BlockPos(x - Tresor.ANCHOR_X, dy, z - Tresor.ANCHOR_Z).rotate(turn));
    }

    /**
     * The rotation that takes the palace's south, the facing the anchor is drawn with, to the facing it has in the world.
     */
    static Rotation turnOf(final Direction facing)
    {
        for (final Rotation rotation : Rotation.values())
        {
            if (rotation.rotate(Direction.SOUTH) == facing)
            {
                return rotation;
            }
        }
        return Rotation.NONE;
    }

    private static boolean ours(final BlockState state)
    {
        final Block block = state.getBlock();
        return state.isAir() || block instanceof VaultHoardBlock || block == Blocks.GOLD_BLOCK || block == Pen.GEMME.get().getBlock();
    }

    /**
     * Lays the mound out as a treasury of this size deserves (what the tick does; public for the GameTests).
     */
    public static void layOut(final ServerLevel level, final BlockPos anchor, final Direction facing, final long treasury)
    {
        apply(level, anchor, facing, Tresor.tiersFor(treasury));
    }

    /**
     * Lays the mound out for this many tiers.
     */
    static void apply(final ServerLevel level, final BlockPos anchor, final Direction facing, final int tiers)
    {
        final Rotation turn = turnOf(facing);
        final int[] apron = Tresor.TIERS[0];
        for (int x = apron[0]; x <= apron[2]; x++)
        {
            for (int z = apron[1]; z <= apron[3]; z++)
            {
                for (int dy = 0; dy < Tresor.HEIGHT; dy++)
                {
                    final BlockPos pos = column(anchor, turn, x, dy, z);
                    final BlockState current = level.getBlockState(pos);
                    if (!ours(current))
                    {
                        continue;
                    }
                    final BlockState wanted = Tresor.stateAt(tiers, x, z, dy).rotate(turn);
                    if (current != wanted)
                    {
                        level.setBlock(pos, wanted, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private void follow(final MinecraftServer server)
    {
        final int tiers = Tresor.tiersFor(Empire.get(server).treasury());
        anchors.forEach((dimension, positions) -> {
            final ServerLevel level = server.getLevel(dimension);
            if (level == null)
            {
                return;
            }
            positions.entrySet().removeIf(entry -> {
                final BlockPos pos = entry.getKey();
                if (!level.isLoaded(pos))
                {
                    return false;
                }
                final Integer before = shown.get(pos);
                if (before != null && before == tiers)
                {
                    return false;
                }
                // An anchor whose mound is gone (the layer was rebuilt elsewhere) is forgotten, never rebuilt in thin air
                if (!ours(level.getBlockState(pos)) || level.getBlockState(pos.below()).isAir())
                {
                    setDirty();
                    return true;
                }
                apply(level, pos, entry.getValue(), tiers);
                if (before != null && tiers > before)
                {
                    level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 2.0F, 0.8F);
                }
                shown.put(pos, tiers);
                return false;
            });
        });
    }

    /** The space the mound may fill, apron and height, around this anchor. */
    private static BoundingBox box(final BlockPos anchor, final Direction facing)
    {
        final Rotation turn = turnOf(facing);
        final int[] apron = Tresor.TIERS[0];
        return BoundingBox.fromCorners(column(anchor, turn, apron[0], 0, apron[1]), column(anchor, turn, apron[2], Tresor.HEIGHT - 1, apron[3]));
    }

    /**
     * Whether this position lies in a mound this level holds.
     */
    public static boolean inMound(final ServerLevel level, final BlockPos pos)
    {
        final Map<BlockPos, Direction> positions = get(level.getServer()).anchors.get(level.dimension());
        if (positions == null)
        {
            return false;
        }
        for (final Map.Entry<BlockPos, Direction> entry : positions.entrySet())
        {
            if (box(entry.getKey(), entry.getValue()).isInside(pos))
            {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onDrops(final BlockDropsEvent event)
    {
        if (inMound(event.getLevel(), event.getPos()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDetonate(final ExplosionEvent.Detonate event)
    {
        if (event.getLevel() instanceof final ServerLevel level)
        {
            event.getAffectedBlocks().removeIf(pos -> inMound(level, pos));
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (++ticks % INTERVAL == 0)
        {
            get(event.getServer()).follow(event.getServer());
        }
    }

    private static ImperialHoard load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ImperialHoard hoard = new ImperialHoard();
        final CompoundTag dimensions = tag.getCompound("anchors");
        for (final String name : dimensions.getAllKeys())
        {
            final Map<BlockPos, Direction> positions = new HashMap<>();
            for (final Tag entry : dimensions.getList(name, Tag.TAG_COMPOUND))
            {
                final CompoundTag compound = (CompoundTag) entry;
                NbtUtils.readBlockPos(compound, "pos").ifPresent(pos -> positions.put(pos, Direction.byName(compound.getString("facing")) instanceof final Direction facing ? facing : Direction.SOUTH));
            }
            hoard.anchors.put(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(name)), positions);
        }
        return hoard;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag dimensions = new CompoundTag();
        anchors.forEach((dimension, positions) -> {
            final ListTag list = new ListTag();
            positions.forEach((pos, facing) -> {
                final CompoundTag entry = new CompoundTag();
                entry.put("pos", NbtUtils.writeBlockPos(pos));
                entry.putString("facing", facing.getName());
                list.add(entry);
            });
            dimensions.put(dimension.location().toString(), list);
        });
        tag.put("anchors", dimensions);
        return tag;
    }
}
