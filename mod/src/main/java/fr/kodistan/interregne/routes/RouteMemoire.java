package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.core.blocks.decorative.BlockConstructionTape;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallFootprint;
import fr.kodistan.interregne.walls.WallRegistry;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
    /** How often the travellers are looked at while there is ground to give back. */
    private static final int ATTENTE = 20;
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
    /** The positions of each number: a road's ground is found without going through everybody's. */
    private final Int2ObjectOpenHashMap<LongOpenHashSet> parMemoire = new Int2ObjectOpenHashMap<>();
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
        private final List<BoundingBox> batiments;
        private WallFootprint murs;
        private int dansChunk;
        private final LongOpenHashSet solides = new LongOpenHashSet();
        private int rendus;
        private int gardes;

        private Travail(final Effacement effacement, final Long2IntMap autres, final List<BoundingBox> batiments)
        {
            this.batiments = batiments;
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

    /** GameTests: a country is closed, nobody will ask for its ground. */
    public void vider()
    {
        blocs.clear();
        parMemoire.clear();
        effacements.clear();
        travail = null;
        setDirty();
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
        ecrire(pos, known < 0 ? paquet(indice(avant), indice(apres), groupe(new int[] {memoire}))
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
        if (memoire <= 0 || colonnes != null && colonnes.isEmpty())
        {
            return;
        }
        effacements.add(new Effacement(memoire, colonnes, trace));
        setDirty();
    }

    /** The columns this road or stretch changed, but for those already waiting to be given back. */
    LongOpenHashSet colonnes(final int memoire)
    {
        final LongOpenHashSet out = new LongOpenHashSet();
        final LongOpenHashSet positions = parMemoire.get(memoire);
        if (positions == null || effacements.stream().anyMatch(effacement -> effacement.memoire == memoire && effacement.colonnes == null))
        {
            return out;
        }
        for (final LongIterator it = positions.iterator(); it.hasNext(); )
        {
            final long pos = it.nextLong();
            out.add(BlockPos.asLong(BlockPos.getX(pos), 0, BlockPos.getZ(pos)));
        }
        effacements.stream().filter(effacement -> effacement.memoire == memoire).forEach(effacement -> out.removeAll(effacement.colonnes));
        return out;
    }

    /** Gives back what a site had laid when the server went down in the middle of it: its number is no road's. */
    public void orphelines(final MinecraftServer server)
    {
        final RouteRegistry registry = RouteRegistry.get(server);
        final IntOpenHashSet connues = new IntOpenHashSet();
        for (int route = 0; route < registry.roadCount(); route++)
        {
            for (final int memoire : registry.memoires(route))
            {
                connues.add(memoire);
            }
        }
        for (final int memoire : parMemoire.keySet().toIntArray())
        {
            if (!connues.contains(memoire) && !attend(memoire) && !RouteTuto.get(server).suit(memoire))
            {
                InterregneMod.LOGGER.info("Route jamais finie (mémoire {}) : son terrain est rendu", memoire);
                effacer(memoire, null, new long[0]);
            }
        }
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
            if (level.getServer().getTickCount() % ATTENTE != 0)
            {
                return;
            }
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
        travail.murs = WallRegistry.get(level.getServer()).emprise(level);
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
            if (travail.dansChunk == 0)
            {
                LongArrays.quickSort(positions, RouteMemoire::parColonne);
            }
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
            final BlockState plante = palette.get(avant(oublier(at)));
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
        final Long2ObjectOpenHashMap<LongArrayList> tri = new Long2ObjectOpenHashMap<>();
        final LongOpenHashSet positions = parMemoire.get(effacement.memoire);
        if (positions != null)
        {
            for (final LongIterator it = positions.iterator(); it.hasNext(); )
            {
                final long pos = it.nextLong();
                if (effacement.concerne(pos))
                {
                    tri.computeIfAbsent(ChunkPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4), key -> new LongArrayList()).add(pos);
                }
            }
        }
        final Travail out = new Travail(effacement, RouteRegistry.get(level.getServer()).surfaces(TerresRoutes.terres(level), tri.keySet()), batiments(level));
        final long[] chunks = tri.keySet().toLongArray();
        Arrays.sort(chunks);
        for (final long chunk : chunks)
        {
            out.parChunk.put(chunk, tri.get(chunk).toLongArray());
            out.chunks.add(new ChunkPos(chunk));
        }
        return out;
    }

    /** Column by column, from the bottom up. */
    private static int parColonne(final long a, final long b)
    {
        final int x = Integer.compare(BlockPos.getX(a), BlockPos.getX(b));
        final int z = Integer.compare(BlockPos.getZ(a), BlockPos.getZ(b));
        return x != 0 ? x : z != 0 ? z : Integer.compare(BlockPos.getY(a), BlockPos.getY(b));
    }

    /** The towns' buildings, standing or being built, and the ground they stand on. */
    private static List<BoundingBox> batiments(final ServerLevel level)
    {
        final List<BoundingBox> out = new ArrayList<>();
        for (final IColony colony : IColonyManager.getInstance().getColonies(level))
        {
            for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
            {
                if (building.getCorners() != null && (building.getBuildingLevel() > 0 || building.hasWorkOrder()))
                {
                    final BoundingBox box = BoundingBox.fromCorners(building.getCorners().getA(), building.getCorners().getB());
                    out.add(new BoundingBox(box.minX(), box.minY() - 1, box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
                }
            }
        }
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
            ecrire(at, paquet(avant(bloc), apres(bloc), groupe(reste)));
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
                    oublier(at);
                }
                else if (autre >>> 13 != memoire)
                {
                    ecrire(at, paquet(avant(bloc), apres(bloc), groupe(new int[] {autre >>> 13})));
                }
                return;
            }
        }
        final BlockState ici = level.getBlockState(pos);
        final boolean versee = ici.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock && BlocsPoses.tient(level, pos);
        final BlockState avant = !versee && intact(ici, palette.get(apres(bloc))) ? aRendre(level, pos, palette.get(avant(bloc)), ici) : null;
        if (avant == null)
        {
            travail.gardes++;
            oublier(at);
            return;
        }
        travail.rendus++;
        RouteRegistry.get(level.getServer()).delay(at);
        if (plante(avant))
        {
            level.setBlock(pos, AIR, FLAGS);
            ecrire(at, paquet(avant(bloc), indice(AIR), groupeDe(bloc)));
            travail.plantes.add(at);
            return;
        }
        oublier(at);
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

    /**
     * What goes back here, null to leave it as it stands: a wall, a building or a house has come since, or a gate whose way the
     * road had opened.
     */
    @Nullable
    private BlockState aRendre(final ServerLevel level, final BlockPos pos, final BlockState avant, final BlockState ici)
    {
        final int x = pos.getX();
        final int y = pos.getY();
        final int z = pos.getZ();
        final WallFootprint murs = travail.murs;
        for (final BoundingBox box : travail.batiments)
        {
            if (box.isInside(pos))
            {
                return null;
            }
        }
        if (y >= murs.bas(x, z))
        {
            return null;
        }
        if (!avant.getFluidState().isEmpty() && (murs.mur(x, z) || murs.porte(x, y, z)))
        {
            return null;
        }
        final boolean pleinAvant = plein(level, pos, avant);
        final boolean plein = plein(level, pos, ici);
        if (pleinAvant == plein)
        {
            // The bottom of a cut that stays open is turf, not bare earth
            return plein && avant.is(Blocks.DIRT) && murs.barre(x, y + 1, z) && level.getBlockState(pos.above()).isAir() ? Blocks.GRASS_BLOCK.defaultBlockState() : avant;
        }
        if (plein && murs.porte(x, y, z))
        {
            return RouteBuilder.laid(ici) ? Blocks.GRASS_BLOCK.defaultBlockState() : null;
        }
        return plein && murs.mur(x, z) || pleinAvant && murs.barre(x, y, z) || sousUnToit(level, pos) ? null : avant;
    }

    private static boolean plein(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        return !state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty();
    }

    /** Whether something built hangs over this block, with no ground in between that the road had not touched. */
    private boolean sousUnToit(final ServerLevel level, final BlockPos pos)
    {
        final int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
        final BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int y = pos.getY() + 1; y < top; y++)
        {
            final BlockState state = level.getBlockState(cursor.setY(y));
            final long bloc = blocs.get(cursor.asLong());
            if (state.isAir() || bloc >= 0 && intact(state, palette.get(apres(bloc))) || state.getBlock() instanceof BlockConstructionTape || Terrain.clearable(level, cursor, state))
            {
                continue;
            }
            if (!Terrain.natural(state))
            {
                return true;
            }
            if (state.getFluidState().isEmpty())
            {
                return false;
            }
        }
        return false;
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

    private void ecrire(final long pos, final long bloc)
    {
        final long known = blocs.put(pos, bloc);
        if (known < 0 || groupeDe(known) != groupeDe(bloc))
        {
            delister(pos, known);
            lister(pos, bloc);
        }
    }

    private long oublier(final long pos)
    {
        final long known = blocs.remove(pos);
        delister(pos, known);
        return known;
    }

    private void lister(final long pos, final long bloc)
    {
        for (final int memoire : groupes.get(groupeDe(bloc)))
        {
            parMemoire.computeIfAbsent(memoire, key -> new LongOpenHashSet()).add(pos);
        }
    }

    private void delister(final long pos, final long bloc)
    {
        for (final int memoire : bloc < 0 ? new int[0] : groupes.get(groupeDe(bloc)))
        {
            final LongOpenHashSet positions = parMemoire.get(memoire);
            if (positions != null && positions.remove(pos) && positions.isEmpty())
            {
                parMemoire.remove(memoire);
            }
        }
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
            out.ecrire(positions[i], values[i]);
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
