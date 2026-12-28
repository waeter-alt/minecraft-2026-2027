package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.InterregneMod;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The country as it was under the roads: for every block a road's site changed, what stood there before the first of them and
 * what the last one left. A road that goes gives its ground back from here, trees included, but for the blocks a player has
 * changed since and those another road still stands on.
 * <p>
 * Giving back is spread over the ticks, chunk by chunk, and picked up where it stopped after a restart: a block leaves this
 * memory only once it is given back.
 */
public final class RouteMemoire extends SavedData
{
    private static final String NAME = "interregne_routes_memoire";
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_route_memoire", Comparator.comparingLong(ChunkPos::toLong), 20 * 15);
    private static final int CHUNKS_D_AVANCE = 8;
    private static final int BLOCS_PAR_TICK = 1500;
    private static final long NANOS_PAR_TICK = 6_000_000L;
    /** No neighbour hears of it: nothing falls, pops off or flows while its surroundings are not back yet. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** How far under and over another road's surface a block is taken for part of what carries or lines it. */
    private static final int SOUS_ROUTE = RouteBuilder.MAX_FILL;
    private static final int SUR_ROUTE = 8;
    /** From a tunnel's floor to the top of its bore. */
    private static final int DANS_TUNNEL = 5;

    private static final int BITS = 20;
    private static final long MASQUE = (1L << BITS) - 1;

    /**
     * Ground to give back.
     *
     * @param memoire  the road's number here
     * @param colonnes the columns of the stretch that goes ({@code BlockPos.asLong(x, 0, z)}), null for the whole road
     * @param trace    the cells of that stretch: nothing goes while a caravan or a troop still has some of them ahead
     */
    private record Effacement(int memoire, @Nullable LongOpenHashSet colonnes, long[] trace)
    {
        boolean concerne(final long pos)
        {
            return colonnes == null || colonnes.contains(BlockPos.asLong(BlockPos.getX(pos), 0, BlockPos.getZ(pos)));
        }
    }

    private final List<BlockState> palette = new ArrayList<>();
    private final Object2IntOpenHashMap<BlockState> indices = new Object2IntOpenHashMap<>();
    /** The sets of roads that share a block; the first is the empty one. */
    private final List<int[]> groupes = new ArrayList<>();
    /** By position: what was there before, what the road left, and whose it is, {@link #BITS} bits each. */
    private final Long2LongOpenHashMap blocs = new Long2LongOpenHashMap();
    private final List<Effacement> effacements = new ArrayList<>();
    private int derniere;

    /** The erasing under way, worked out again from {@link #effacements} after a restart. */
    @Nullable
    private Travail travail;

    private static final class Travail
    {
        private final Effacement effacement;
        private final Deque<ChunkPos> chunks = new ArrayDeque<>();
        private final Map<Long, long[]> parChunk = new HashMap<>();
        private final LongArrayList plantes = new LongArrayList();
        /** The surface of the standing roads, by column ({@link RouteRegistry#surfaces}). */
        private final Long2IntMap autres;
        private int dansChunk;
        private final LongOpenHashSet solides = new LongOpenHashSet();
        private int rendus;
        private int gardes;

        private Travail(final Effacement effacement, final Long2IntMap autres)
        {
            this.effacement = effacement;
            this.autres = autres;
        }
    }

    public RouteMemoire()
    {
        indices.defaultReturnValue(-1);
        blocs.defaultReturnValue(-1L);
        groupes.add(new int[0]);
    }

    public static RouteMemoire get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(RouteMemoire::new, RouteMemoire::load, null), NAME);
    }

    /** GameTests: the memory as read from disk takes the place of the one in the game. */
    public static void remplacer(final MinecraftServer server, final RouteMemoire lue)
    {
        server.overworld().getDataStorage().set(NAME, lue);
        lue.setDirty();
    }

    /** A number for a road about to be built. */
    int ouvrir()
    {
        setDirty();
        return ++derniere;
    }

    /**
     * Remembers one block a road's site just changed. The first state met is kept for good, the last one laid replaces the
     * previous.
     */
    public void noter(final long pos, final BlockState avant, final BlockState apres, final int memoire)
    {
        if (memoire <= 0)
        {
            return;
        }
        final long known = blocs.get(pos);
        if (known < 0 && avant == apres && !avant.is(BlockTags.DIRT))
        {
            return;
        }
        blocs.put(pos, known < 0 ? paquet(indice(avant), indice(apres), groupe(new int[] {memoire}))
                                 : paquet(avant(known), indice(apres), avec(groupeDe(known), memoire)));
        for (final Effacement effacement : effacements)
        {
            // Laid anew where an older stretch of the same road was to go
            if (effacement.memoire == memoire && effacement.colonnes != null)
            {
                effacement.colonnes.remove(BlockPos.asLong(BlockPos.getX(pos), 0, BlockPos.getZ(pos)));
            }
        }
        setDirty();
    }

    /**
     * Gives back the ground of a road, or of a stretch of it, as soon as nobody travels it any more.
     *
     * @param colonnes null for the whole road
     */
    public void effacer(final int memoire, @Nullable final LongOpenHashSet colonnes, final long[] trace)
    {
        if (memoire <= 0)
        {
            return;
        }
        effacements.add(new Effacement(memoire, colonnes, trace));
        setDirty();
    }

    /** The columns these roads or stretches changed. */
    LongOpenHashSet colonnes(final int[] memoires)
    {
        final LongOpenHashSet out = new LongOpenHashSet();
        for (final Long2LongMap.Entry bloc : blocs.long2LongEntrySet())
        {
            for (final int memoire : memoires)
            {
                if (possede(groupeDe(bloc.getLongValue()), memoire))
                {
                    final long pos = bloc.getLongKey();
                    out.add(BlockPos.asLong(BlockPos.getX(pos), 0, BlockPos.getZ(pos)));
                    break;
                }
            }
        }
        return out;
    }

    /** Whether some of this road's ground is still to be given back. */
    public boolean attend(final int memoire)
    {
        return effacements.stream().anyMatch(effacement -> effacement.memoire == memoire);
    }

    /** Whether a road changed this block and has not given it back. */
    public boolean connait(final BlockPos pos)
    {
        return blocs.containsKey(pos.asLong());
    }

    /** One tick of the giving back. */
    void avancer(final ServerLevel level)
    {
        if (travail == null)
        {
            for (final Effacement effacement : effacements)
            {
                if (!Voyageurs.attendus(level.getServer(), effacement.trace))
                {
                    travail = preparer(level, effacement);
                    break;
                }
            }
            if (travail == null)
            {
                return;
            }
        }
        final long limite = System.nanoTime() + NANOS_PAR_TICK;
        int ahead = 0;
        for (final ChunkPos chunk : travail.chunks)
        {
            if (ahead++ >= CHUNKS_D_AVANCE)
            {
                break;
            }
            if (level.getGameTime() % 40 == 0 || level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null)
            {
                level.getChunkSource().addRegionTicket(TICKET, chunk, 1, chunk);
            }
        }
        int faits = 0;
        while (!travail.chunks.isEmpty() && faits < BLOCS_PAR_TICK && System.nanoTime() < limite)
        {
            final ChunkPos chunk = travail.chunks.peek();
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null)
            {
                return;
            }
            final long[] positions = travail.parChunk.get(chunk.toLong());
            // A column goes back in one tick, from the bottom up: what would fall has its support again
            do
            {
                rendre(level, positions[travail.dansChunk++]);
                faits++;
            }
            while (travail.dansChunk < positions.length && memeColonne(positions[travail.dansChunk], positions[travail.dansChunk - 1]));
            if (travail.dansChunk == positions.length)
            {
                degager(level, chunk);
                travail.dansChunk = 0;
                travail.solides.clear();
                travail.chunks.poll();
            }
            setDirty();
        }
        while (travail.chunks.isEmpty() && !travail.plantes.isEmpty() && faits < BLOCS_PAR_TICK)
        {
            final long at = travail.plantes.getLong(travail.plantes.size() - 1);
            final BlockPos pos = BlockPos.of(at);
            if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null)
            {
                level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(pos), 1, new ChunkPos(pos));
                return;
            }
            travail.plantes.removeLong(travail.plantes.size() - 1);
            final BlockState plante = palette.get(avant(blocs.remove(at)));
            if (level.getBlockState(pos).isAir() && plante.canSurvive(level, pos))
            {
                level.setBlock(pos, plante, FLAGS);
                feuillage(level, pos, plante);
            }
            faits++;
            setDirty();
        }
        if (travail.chunks.isEmpty() && travail.plantes.isEmpty())
        {
            InterregneMod.LOGGER.info("Route effacée (mémoire {}) : {} blocs rendus, {} laissés", travail.effacement.memoire, travail.rendus, travail.gardes);
            effacements.remove(travail.effacement);
            travail = null;
            setDirty();
        }
    }

    private Travail preparer(final ServerLevel level, final Effacement effacement)
    {
        final Travail out = new Travail(effacement, RouteRegistry.get(level.getServer()).surfaces(TerresRoutes.terres(level)));
        final Map<Long, LongArrayList> tri = new TreeMap<>();
        for (final Long2LongMap.Entry bloc : blocs.long2LongEntrySet())
        {
            final long pos = bloc.getLongKey();
            if (possede(groupeDe(bloc.getLongValue()), effacement.memoire) && effacement.concerne(pos))
            {
                tri.computeIfAbsent(ChunkPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4), key -> new LongArrayList()).add(pos);
            }
        }
        tri.forEach((chunk, positions) -> {
            final long[] sorted = positions.toLongArray();
            it.unimi.dsi.fastutil.longs.LongArrays.quickSort(sorted, (a, b) -> {
                final int x = Integer.compare(BlockPos.getX(a), BlockPos.getX(b));
                final int z = Integer.compare(BlockPos.getZ(a), BlockPos.getZ(b));
                return x != 0 ? x : z != 0 ? z : Integer.compare(BlockPos.getY(a), BlockPos.getY(b));
            });
            out.parChunk.put(chunk, sorted);
            out.chunks.add(new ChunkPos(chunk));
        });
        return out;
    }

    private static boolean memeColonne(final long a, final long b)
    {
        return BlockPos.getX(a) == BlockPos.getX(b) && BlockPos.getZ(a) == BlockPos.getZ(b);
    }

    /** Leaves left without their trunk for a while count their distance to it again: they would else wither once it is back. */
    private static void feuillage(final ServerLevel level, final BlockPos pos, final BlockState rendu)
    {
        if (!rendu.is(BlockTags.LOGS) && !(rendu.getBlock() instanceof LeavesBlock))
        {
            return;
        }
        for (final Direction side : Direction.values())
        {
            final BlockState voisin = level.getBlockState(pos.relative(side));
            if (voisin.getBlock() instanceof LeavesBlock)
            {
                level.scheduleTick(pos.relative(side), voisin.getBlock(), 1);
            }
        }
    }

    private void rendre(final ServerLevel level, final long at)
    {
        final long bloc = blocs.get(at);
        if (bloc < 0)
        {
            return;
        }
        final int memoire = travail.effacement.memoire;
        final int[] reste = Arrays.stream(groupes.get(groupeDe(bloc))).filter(one -> one != memoire).toArray();
        if (reste.length > 0)
        {
            blocs.put(at, paquet(avant(bloc), apres(bloc), groupe(reste)));
            return;
        }
        final BlockPos pos = BlockPos.of(at);
        final int autre = travail.autres.get(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
        if (autre >= 0)
        {
            final int y = (autre & 0xFFF) - 2048;
            final boolean tunnel = (autre & 4096) != 0;
            if (pos.getY() >= y - (tunnel ? 1 : SOUS_ROUTE) && pos.getY() <= y + (tunnel ? DANS_TUNNEL : SUR_ROUTE))
            {
                // Another road rides these slabs without having laid them: they are its own from now on
                if (autre >>> 13 == 0)
                {
                    blocs.remove(at);
                }
                else if (autre >>> 13 != memoire)
                {
                    blocs.put(at, paquet(avant(bloc), apres(bloc), groupe(new int[] {autre >>> 13})));
                }
                return;
            }
        }
        final BlockState avant = palette.get(avant(bloc));
        final BlockState apres = palette.get(apres(bloc));
        final BlockState ici = level.getBlockState(pos);
        if (!intact(ici, apres))
        {
            travail.gardes++;
            blocs.remove(at);
            return;
        }
        travail.rendus++;
        RouteRegistry.get(level.getServer()).delay(at);
        if (plante(avant))
        {
            level.setBlock(pos, AIR, FLAGS);
            blocs.put(at, paquet(avant(bloc), indice(AIR), groupeDe(bloc)));
            travail.plantes.add(at);
            return;
        }
        blocs.remove(at);
        if (ici != avant)
        {
            level.setBlock(pos, avant, FLAGS);
            couler(level, pos);
            feuillage(level, pos, avant);
        }
        if (!avant.getCollisionShape(level, pos).isEmpty())
        {
            travail.solides.add(at);
        }
    }

    /** Whether what stands here is still what the road left: the same block, ground that grass grew over, or air something wild filled. */
    private static boolean intact(final BlockState ici, final BlockState apres)
    {
        return ici.is(apres.getBlock()) || ici.is(BlockTags.DIRT) && apres.is(BlockTags.DIRT) || apres.canBeReplaced() && ici.canBeReplaced();
    }

    /** What needs its ground back first, and stays out when it cannot stand on what is there now. */
    private static boolean plante(final BlockState state)
    {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canOcclude() && !(state.getBlock() instanceof LeavesBlock) && !state.is(BlockTags.LOGS);
    }

    /** Water that had found its way, or had been cut off, moves again. */
    private static void couler(final ServerLevel level, final BlockPos pos)
    {
        for (final Direction side : Direction.values())
        {
            final BlockPos next = pos.relative(side);
            final FluidState fluid = level.isLoaded(next) ? level.getFluidState(next) : null;
            if (fluid != null && !fluid.isEmpty())
            {
                level.scheduleTick(next, fluid.getType(), fluid.getType().getTickDelay(level));
            }
        }
    }

    /** Whoever stood in the cut or the tunnel that just closed is set down on the ground above. */
    private void degager(final ServerLevel level, final ChunkPos chunk)
    {
        if (travail.solides.isEmpty())
        {
            return;
        }
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (final LongIterator it = travail.solides.iterator(); it.hasNext(); )
        {
            final int y = BlockPos.getY(it.nextLong());
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        final AABB box = new AABB(chunk.getMinBlockX() - 1, low - 1, chunk.getMinBlockZ() - 1, chunk.getMaxBlockX() + 2, high + 2, chunk.getMaxBlockZ() + 2);
        for (final LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box))
        {
            if (BlockPos.betweenClosedStream(entity.getBoundingBox().deflate(1.0E-3)).noneMatch(pos -> travail.solides.contains(pos.asLong())))
            {
                continue;
            }
            for (int up = 1; up <= level.getMaxBuildHeight() - entity.getBlockY(); up++)
            {
                if (level.noCollision(entity, entity.getBoundingBox().move(0, Math.floor(entity.getY()) + up - entity.getY(), 0)))
                {
                    entity.teleportTo(entity.getX(), Math.floor(entity.getY()) + up, entity.getZ());
                    break;
                }
            }
        }
    }

    // --- Table ---

    private static long paquet(final int avant, final int apres, final int groupe)
    {
        return (long) groupe << 2 * BITS | (long) apres << BITS | avant;
    }

    private static int avant(final long bloc)
    {
        return (int) (bloc & MASQUE);
    }

    private static int apres(final long bloc)
    {
        return (int) (bloc >>> BITS & MASQUE);
    }

    private static int groupeDe(final long bloc)
    {
        return (int) (bloc >>> 2 * BITS);
    }

    private int indice(final BlockState state)
    {
        int index = indices.getInt(state);
        if (index < 0)
        {
            index = palette.size();
            palette.add(state);
            indices.put(state, index);
        }
        return index;
    }

    private boolean possede(final int groupe, final int memoire)
    {
        for (final int one : groupes.get(groupe))
        {
            if (one == memoire)
            {
                return true;
            }
        }
        return false;
    }

    private int avec(final int groupe, final int memoire)
    {
        if (possede(groupe, memoire))
        {
            return groupe;
        }
        final int[] avant = groupes.get(groupe);
        final int[] apres = Arrays.copyOf(avant, avant.length + 1);
        apres[avant.length] = memoire;
        Arrays.sort(apres);
        return groupe(apres);
    }

    private int groupe(final int[] memoires)
    {
        // Roads that share blocks are few, and the last ones made are the ones asked for
        for (int i = groupes.size() - 1; i >= 0; i--)
        {
            if (Arrays.equals(groupes.get(i), memoires))
            {
                return i;
            }
        }
        groupes.add(memoires);
        return groupes.size() - 1;
    }

    // --- Save ---

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag states = new ListTag();
        palette.forEach(state -> states.add(NbtUtils.writeBlockState(state)));
        tag.put("palette", states);
        final ListTag sets = new ListTag();
        groupes.forEach(groupe -> sets.add(new IntArrayTag(groupe)));
        tag.put("groupes", sets);
        final long[] positions = new long[blocs.size()];
        final long[] values = new long[blocs.size()];
        int i = 0;
        for (final Long2LongMap.Entry bloc : blocs.long2LongEntrySet())
        {
            positions[i] = bloc.getLongKey();
            values[i++] = bloc.getLongValue();
        }
        tag.putLongArray("positions", positions);
        tag.putLongArray("blocs", values);
        tag.putInt("derniere", derniere);
        final ListTag list = new ListTag();
        for (final Effacement effacement : effacements)
        {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("memoire", effacement.memoire);
            if (effacement.colonnes != null)
            {
                entry.putLongArray("colonnes", effacement.colonnes.toLongArray());
            }
            entry.putLongArray("trace", effacement.trace);
            list.add(entry);
        }
        tag.put("effacements", list);
        return tag;
    }

    public static RouteMemoire load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final RouteMemoire out = new RouteMemoire();
        for (final Tag state : tag.getList("palette", Tag.TAG_COMPOUND))
        {
            final BlockState read = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), (CompoundTag) state);
            out.indices.put(read, out.palette.size());
            out.palette.add(read);
        }
        out.groupes.clear();
        for (final Tag groupe : tag.getList("groupes", Tag.TAG_INT_ARRAY))
        {
            out.groupes.add(((IntArrayTag) groupe).getAsIntArray());
        }
        final long[] positions = tag.getLongArray("positions");
        final long[] values = tag.getLongArray("blocs");
        out.blocs.ensureCapacity(positions.length);
        for (int i = 0; i < positions.length; i++)
        {
            out.blocs.put(positions[i], values[i]);
        }
        out.derniere = tag.getInt("derniere");
        for (final Tag one : tag.getList("effacements", Tag.TAG_COMPOUND))
        {
            final CompoundTag entry = (CompoundTag) one;
            out.effacements.add(new Effacement(entry.getInt("memoire"), entry.contains("colonnes") ? new LongOpenHashSet(entry.getLongArray("colonnes")) : null,
              entry.getLongArray("trace")));
        }
        return out;
    }
}
