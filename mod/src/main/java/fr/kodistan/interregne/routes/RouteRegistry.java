package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import fr.kodistan.interregne.network.RoadLinesPayload;
import fr.kodistan.interregne.walls.WallRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Every Poste commercial standing in the world and the routes already built between them, saved with it. A test
 * fixture for the trade-route algorithm, not tied to colonies: any two posts can be linked, regardless of who owns
 * the land they stand on.
 */
public final class RouteRegistry extends SavedData
{
    private static final String NAME = "interregne_routes";
    /** Columns this close to a cell of a road's centre line are road (seven wide on a straight run). */
    private static final int ROAD_D2 = 12;
    private static final int ROAD_REACH = 3;
    /**
     * The B end of every imperial road (same value as {@code Contract.IMPERIAL}): a named end, so a new road to the
     * Empire may end on one already built. Not a colony: audited for -1 on 2026-12-22, {@link #colonyIds} keeps ids
     * above 0, {@link #forgetColony} and {@code Road.without} only touch the id given (always a colony), {@link #hooks}
     * and {@link #rehook} only see gate ends (an imperial road records its B end hooked to no colony, see
     * {@link #record}), {@link #colonies} is named « Empire » by {@code RoadDesk}, and MineColonies answers null for
     * {@code getColonyByWorld(-1)} (AllianceRoad, WarRoad, RouteEnds only ask for positive ids anyway).
     */
    public static final int EMPIRE = -1;

    /**
     * Two posts, whichever way round.
     */
    public record Pair(long low, long high)
    {
        public static Pair of(final BlockPos a, final BlockPos b)
        {
            final long x = a.asLong();
            final long y = b.asLong();
            return x < y ? new Pair(x, y) : new Pair(y, x);
        }

        public static Pair ofColonies(final int a, final int b)
        {
            return new Pair(Math.min(a, b), Math.max(a, b));
        }
    }

    /**
     * A road already built: the cells of its centre line that one walks on in the open (ground and bridge decks;
     * a tunnel is left out, the ground above it is still ground). A road that ends on another one instead of at its
     * B colony's gate (a T junction) has colony B 0, and joinRoad/joinAt say which road and which of its cells. memoires are
     * its numbers in {@link RouteMemoire}, one per stretch laid; none for a road no site laid (tests, dev tools): its ground is not known.
     */
    private record Road(int[] x, int[] y, int[] z, int colonyA, int gateA, int colonyB, int gateB, int pairA, int pairB, @Nullable Decay decay, int level,
                        int joinRoad, int joinAt, @Nullable Shape shape, boolean war, int[] memoires)
    {
        Road withEnds(final int a, final int gA, final int b, final int gB)
        {
            return new Road(x, y, z, a, gA, b, gB, pairA, pairB, decay, level, joinRoad, joinAt, shape, war, memoires);
        }

        Road withLevel(final int next)
        {
            return new Road(x, y, z, colonyA, gateA, colonyB, gateB, pairA, pairB, decay, next, joinRoad, joinAt, shape, war, memoires);
        }

        /** The same road with no end hooked to, nor joining, this colony (0 = no colony, as a road ending at a post). */
        Road without(final int colony)
        {
            final boolean a = colonyA == colony;
            final boolean b = colonyB == colony;
            return new Road(x, y, z, a ? 0 : colonyA, a ? -1 : gateA, b ? 0 : colonyB, b ? -1 : gateB, pairA == colony ? 0 : pairA, pairB == colony ? 0 : pairB,
              decay, level, joinRoad, joinAt, shape, war, memoires);
        }

        boolean names(final int colony)
        {
            return colonyA == colony || colonyB == colony || pairA == colony || pairB == colony;
        }

        /** The same road along another line. */
        Road along(final Shape next, final int a, final int gA, final int b, final int gB, final int join, final int at, final int[] ground)
        {
            int count = 0;
            for (final byte one : next.mode())
            {
                count += one == RoutePlan.TUNNEL ? 0 : 1;
            }
            final Road out = new Road(new int[count], new int[count], new int[count], a, gA, b, gB, pairA, pairB, decay, level, join, at, next, war, ground);
            int k = 0;
            for (int i = 0; i < next.mode().length; i++)
            {
                if (next.mode()[i] != RoutePlan.TUNNEL)
                {
                    out.x[k] = next.x()[i];
                    out.y[k] = next.y()[i];
                    out.z[k++] = next.z()[i];
                }
            }
            return out;
        }

        /** The index of the cell in this column, -1 when the road has none there in the open. */
        int cell(final int cx, final int cz)
        {
            for (int i = 0; i < x.length; i++)
            {
                if (x[i] == cx && z[i] == cz)
                {
                    return i;
                }
            }
            return -1;
        }

        Road atPeace()
        {
            return new Road(x, y, z, colonyA, gateA, colonyB, gateB, pairA, pairB, decay, 1, joinRoad, joinAt, shape, false, memoires);
        }
    }

    /**
     * The whole plan a road was built from, tunnels included, so an upgrade can lay it again in its next style.
     * Null only for a road that is gone.
     */
    private record Shape(int[] x, int[] y, int[] z, byte[] mode, byte[] half, byte[] bend)
    {
        static Shape of(final RoutePlan plan)
        {
            final int n = plan.length();
            final byte[] half = new byte[n];
            final byte[] bend = new byte[n];
            for (int i = 0; i < n; i++)
            {
                half[i] = (byte) plan.footprint.half(i);
                bend[i] = (byte) (plan.bend[i] ? 1 : 0);
            }
            return new Shape(plan.x.clone(), plan.y.clone(), plan.z.clone(), plan.mode.clone(), half, bend);
        }

        /**
         * The line of a road recorded before plans were kept: its cells, and a straight tunnel where they stop and start again. Its
         * widths are unknown (-1): it has a line, no plan to be laid again from.
         */
        static Shape sansPlan(final int[] x, final int[] y, final int[] z)
        {
            final java.util.List<int[]> cells = new ArrayList<>();
            for (int i = 0; i < x.length; i++)
            {
                final int saut = i == 0 ? 0 : Math.max(Math.abs(x[i] - x[i - 1]), Math.abs(z[i] - z[i - 1]));
                for (int k = 1; k < saut; k++)
                {
                    cells.add(new int[] {x[i - 1] + Math.round((x[i] - x[i - 1]) * k / (float) saut), y[i - 1] + Math.round((y[i] - y[i - 1]) * k / (float) saut),
                      z[i - 1] + Math.round((z[i] - z[i - 1]) * k / (float) saut), RoutePlan.TUNNEL});
                }
                cells.add(new int[] {x[i], y[i], z[i], RoutePlan.SURFACE});
            }
            final int n = cells.size();
            final Shape out = new Shape(new int[n], new int[n], new int[n], new byte[n], new byte[n], new byte[n]);
            for (int i = 0; i < n; i++)
            {
                out.x[i] = cells.get(i)[0];
                out.y[i] = cells.get(i)[1];
                out.z[i] = cells.get(i)[2];
                out.mode[i] = (byte) cells.get(i)[3];
                out.half[i] = -1;
            }
            return out;
        }

        boolean connu()
        {
            for (final byte one : half)
            {
                if (one < 0)
                {
                    return false;
                }
            }
            return half.length > 0;
        }

        /** The cells from first to last, both included; backwards when last comes first. */
        Shape part(final int first, final int last)
        {
            final int n = Math.abs(last - first) + 1;
            final int step = last >= first ? 1 : -1;
            final Shape out = new Shape(new int[n], new int[n], new int[n], new byte[n], new byte[n], new byte[n]);
            for (int i = 0; i < n; i++)
            {
                final int from = first + i * step;
                out.x[i] = x[from];
                out.y[i] = y[from];
                out.z[i] = z[from];
                out.mode[i] = mode[from];
                out.half[i] = half[from];
                out.bend[i] = bend[from];
            }
            return out;
        }

        /** This line, then that one, its first cell left out when it is this one's last. */
        Shape then(final Shape next)
        {
            final int n = x.length;
            final int skip = n > 0 && next.x.length > 0 && next.x[0] == x[n - 1] && next.z[0] == z[n - 1] ? 1 : 0;
            return new Shape(sew(x, next.x, skip), sew(y, next.y, skip), sew(z, next.z, skip), sew(mode, next.mode, skip), sew(half, next.half, skip),
              sew(bend, next.bend, skip));
        }

        private static int[] sew(final int[] a, final int[] b, final int skip)
        {
            final int[] out = java.util.Arrays.copyOf(a, a.length + b.length - skip);
            System.arraycopy(b, skip, out, a.length, b.length - skip);
            return out;
        }

        private static byte[] sew(final byte[] a, final byte[] b, final int skip)
        {
            final byte[] out = java.util.Arrays.copyOf(a, a.length + b.length - skip);
            System.arraycopy(b, skip, out, a.length, b.length - skip);
            return out;
        }

        /** Where the road's cell of this index, tunnels left out, lies in the whole plan. */
        int at(final int cell)
        {
            int seen = -1;
            for (int i = 0; i < mode.length; i++)
            {
                if (mode[i] != RoutePlan.TUNNEL && ++seen == cell)
                {
                    return i;
                }
            }
            throw new IndexOutOfBoundsException(cell);
        }

        RoutePlan plan()
        {
            final boolean[] flags = new boolean[bend.length];
            for (int i = 0; i < flags.length; i++)
            {
                flags[i] = bend[i] != 0;
            }
            return RoutePlan.restore(x, z, y, mode, flags, half);
        }
    }

    /**
     * A road vanishing after its alliance broke: the order its cells go in and which already went.
     */
    static final class Decay
    {
        final int[] order;
        final boolean[] gone;
        int remaining;

        Decay(final int[] order, final boolean[] gone)
        {
            this.order = order;
            this.gone = gone;
            int left = 0;
            for (final boolean g : gone)
            {
                left += g ? 0 : 1;
            }
            remaining = left;
        }
    }

    private final Set<Long> posts = new HashSet<>();
    private final Set<Pair> links = new HashSet<>();
    /** Road ends (the road's index times 2, plus 1 for its last cell) still to be led to the gate their town has built. */
    private final Set<Integer> aRaccorder = new HashSet<>();
    /**
     * By road end (same numbers), the cells x, z of the way through the gate it stops at, going in. No slab lies there, but the
     * wall still counts a road crossing it: its gate is there for no other reason, and the next repair would wall it up.
     */
    private final java.util.Map<Integer, int[]> passages = new java.util.HashMap<>();
    /** Colonies a road already joins, by colony id: a post looks for the nearest colony not in this set. */
    private final Set<Pair> colonyLinks = new HashSet<>();
    private final List<Road> roads = new ArrayList<>();
    /**
     * Every block a road laid ({@link RouteBuilder}, {@link RoadDresser}), parapets, lampposts and palisades included: beside a road, only this
     * tells its decor from a wall a player built there of the same stone.
     */
    private final LongOpenHashSet laid = new LongOpenHashSet();
    /** The cells of every road's centre line, rebuilt when a road is added or changed. */
    private Set<Long> centres;
    /** Every column a standing road's slabs cover, rebuilt like {@link #centres}. */
    private Set<Long> band;
    private Set<Long> exceptBand;
    private int exceptRoad = -1;
    /** The level of the road under every column of every road (the highest where two roads meet), rebuilt like {@link #centres}. */
    private java.util.Map<Long, Integer> levels;

    /**
     * One end of a road hooked to a colony.
     *
     * @param road  the road's index
     * @param first the road's first cell (its A end), else its last
     */
    public record Hook(int road, boolean first, BlockPos at, int gate)
    {
    }

    public static RouteRegistry get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(RouteRegistry::new, RouteRegistry::load, null), NAME);
    }

    public void add(final BlockPos pos)
    {
        if (posts.add(pos.asLong()))
        {
            setDirty();
        }
    }

    /**
     * Forgets a post and the routes that ended on it (the roads themselves stay where they are).
     */
    public void remove(final BlockPos pos)
    {
        final long packed = pos.asLong();
        final boolean unlinked = links.removeIf(pair -> pair.low() == packed || pair.high() == packed);
        if (posts.remove(packed) || unlinked)
        {
            setDirty();
        }
    }

    public void linkColonies(final int a, final int b)
    {
        if (colonyLinks.add(Pair.ofColonies(a, b)))
        {
            setDirty();
        }
    }

    /**
     * A post with no other colony to reach: its road goes to the colony nearest it, remembered per post.
     */
    public void linkPost(final int colony, final BlockPos post)
    {
        if (colonyLinks.add(new Pair(-1L - colony, post.asLong())))
        {
            setDirty();
        }
    }

    public boolean isPostLinked(final int colony, final BlockPos post)
    {
        return colonyLinks.contains(new Pair(-1L - colony, post.asLong()));
    }

    /**
     * Forgets the links that name a colony that no longer exists. The roads stay where they are, as does the rest of the registry.
     */
    public boolean forgetColony(final int colony)
    {
        boolean changed = colonyLinks.removeIf(pair -> pair.low() >= 0 ? pair.low() == colony || pair.high() == colony : pair.low() == -1L - colony);
        // The roads stay, but no longer lead to that id: a town founded later under it would inherit them (gates, trade, upgrades)
        for (int i = 0; i < roads.size(); i++)
        {
            if (colony > 0 && roads.get(i).names(colony))
            {
                roads.set(i, roads.get(i).without(colony));
                changed = true;
            }
        }
        if (changed)
        {
            oublierCaches();
        }
        if (changed)
        {
            setDirty();
        }
        return changed;
    }

    /** The colony ids the colony links mention. */
    public java.util.Set<Integer> colonyIds()
    {
        final java.util.Set<Integer> ids = new HashSet<>();
        for (final Road road : roads)
        {
            for (final int id : new int[] {road.colonyA(), road.colonyB(), road.pairA(), road.pairB()})
            {
                if (id > 0)
                {
                    ids.add(id);
                }
            }
        }
        for (final Pair pair : colonyLinks)
        {
            ids.add((int) (pair.low() < 0 ? -1L - pair.low() : pair.low()));
            if (pair.low() >= 0)
            {
                ids.add((int) pair.high());
            }
        }
        return ids;
    }

    public boolean areLinked(final int a, final int b)
    {
        return colonyLinks.contains(Pair.ofColonies(a, b));
    }

    public boolean war(final int road)
    {
        return roads.get(road).war();
    }

    /**
     * The standing war road between these two colonies, -1 when there is none.
     */
    public int warRoad(final int a, final int b)
    {
        for (int i = 0; i < roads.size(); i++)
        {
            final Road road = roads.get(i);
            if (road.war() && standing(i) && (road.pairA() == a && road.pairB() == b || road.pairA() == b && road.pairB() == a))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * A war road the two colonies have turned into their trade road: level 1, and raised like any other from now on.
     */
    public void makePeace(final int road)
    {
        roads.set(road, roads.get(road).atPeace());
        levels = null;
        setDirty();
    }

    public void link(final BlockPos a, final BlockPos b)
    {
        if (links.add(Pair.of(a, b)))
        {
            setDirty();
        }
    }

    /**
     * Remembers a route once built, so later ones can see it.
     */
    public void record(final RoutePlan plan, @Nullable final RouteEnds.End endA, @Nullable final RouteEnds.End endB)
    {
        record(plan, endA, endB, false);
    }

    /**
     * @param war a war road: it links the two colonies for the troops, but is never raised and gives way to their
     *            first trade road once they are allies
     */
    public void record(final RoutePlan plan, @Nullable final RouteEnds.End endA, @Nullable final RouteEnds.End endB, final boolean war)
    {
        record(plan, endA, endB, war, 0);
    }

    /**
     * The road a site just laid, with the ground it covered.
     */
    public void record(final RouteBuilder chantier, @Nullable final RouteEnds.End endA, @Nullable final RouteEnds.End endB, final boolean war)
    {
        record(chantier.plan(), endA, endB, war, chantier.memoire());
        final int route = roads.size() - 1;
        for (final boolean first : new boolean[] {true, false})
        {
            final RouteEnds.End end = first ? endA : endB;
            // A branch has no end at the gate of the road it joins
            if (end != null && end.gate() >= 0 && (first ? roads.get(route).gateA() : roads.get(route).gateB()) == end.gate())
            {
                passage(route, first, RouteHooks.ouverture(chantier.level, end));
            }
        }
    }

    private void record(final RoutePlan plan, @Nullable final RouteEnds.End endA, @Nullable final RouteEnds.End endB, final boolean war, final int memoire)
    {
        int count = 0;
        for (int i = 0; i < plan.length(); i++)
        {
            count += plan.mode[i] == RoutePlan.TUNNEL ? 0 : 1;
        }
        final int colA = endA == null ? 0 : endA.colony();
        final int colB = endB == null ? 0 : endB.colony();
        int joinRoad = -1;
        int joinAt = -1;
        if (plan.joined)
        {
            final int last = plan.length() - 1;
            for (int r = 0; r < roads.size() && joinRoad < 0; r++)
            {
                final Road other = roads.get(r);
                if (other.decay() != null || !joinable(other, colA, colB))
                {
                    continue;
                }
                for (int k = 0; k < other.x().length; k++)
                {
                    if (other.x()[k] == plan.x[last] && other.z()[k] == plan.z[last])
                    {
                        joinRoad = r;
                        joinAt = k;
                        break;
                    }
                }
            }
        }
        final boolean hooked = joinRoad < 0;
        // The Empire has no gate to hook to: its end stays unhooked, only its pair names it
        final Road road = new Road(new int[count], new int[count], new int[count], colA, endA == null ? -1 : endA.gate(),
          hooked && colB > 0 ? colB : 0, hooked && endB != null ? endB.gate() : -1, colA, colB, null, 1, joinRoad, joinAt, Shape.of(plan), war, memoire > 0 ? new int[] {memoire} : new int[0]);
        int at = 0;
        for (int i = 0; i < plan.length(); i++)
        {
            if (plan.mode[i] != RoutePlan.TUNNEL)
            {
                road.x()[at] = plan.x[i];
                road.y()[at] = plan.y[i];
                road.z()[at++] = plan.z[i];
            }
        }
        roads.add(road);
        oublierCaches();
        setDirty();
    }

    /**
     * Whether a new road from colony {@code from} (0 for a post) to colony {@code to} ({@link #EMPIRE} for the Empire)
     * may end on this one: it is standing, no war road (those go one day) and already leads to {@code to}, and not from {@code from} (that pair would
     * then have two roads). A post (0) is no destination to share.
     */
    private static boolean joinable(final Road road, final int from, final int to)
    {
        if (road.decay() != null || road.x().length == 0 || road.war() || to == 0 || (road.pairA() != to && road.pairB() != to))
        {
            return false;
        }
        return from <= 0 || (road.pairA() != from && road.pairB() != from);
    }

    /**
     * The centre lines, as {xs, zs}, of the roads a new route from {@code from} to {@code to} may end on ({@link
     * RoutePlanner#joinMask}).
     */
    public List<int[][]> joinRoads(final int from, final int to)
    {
        final List<int[][]> out = new ArrayList<>();
        for (final Road road : roads)
        {
            if (joinable(road, from, to))
            {
                out.add(new int[][] {road.x(), road.z()});
            }
        }
        return out;
    }

    /**
     * Every road end hooked to this colony.
     */
    public List<Hook> hooks(final int colony)
    {
        final List<Hook> out = new ArrayList<>();
        for (int i = 0; i < roads.size(); i++)
        {
            final Road road = roads.get(i);
            final int last = road.x().length - 1;
            if (last < 0)
            {
                continue;
            }
            if (road.colonyA() == colony)
            {
                out.add(new Hook(i, true, new BlockPos(road.x()[0], road.y()[0], road.z()[0]), road.gateA()));
            }
            if (road.colonyB() == colony)
            {
                out.add(new Hook(i, false, new BlockPos(road.x()[last], road.y()[last], road.z()[last]), road.gateB()));
            }
        }
        return out;
    }

    /**
     * The town a road leads to at one of its ends, when through a gate.
     */
    TerresRoutes.Bout bout(final net.minecraft.server.level.ServerLevel level, final int index, final boolean first)
    {
        final Road road = roads.get(index);
        return first ? TerresRoutes.bout(level, road.pairA(), road.gateA()) : TerresRoutes.bout(level, road.pairB(), road.gateB());
    }

    /**
     * Moves a road end to another gate of the same colony, or unhooks it (colony 0) once a connector has taken over.
     */
    public void rehook(final Hook hook, final int colony, final int gate)
    {
        final Road road = roads.get(hook.road());
        roads.set(hook.road(), hook.first() ? road.withEnds(colony, gate, road.colonyB(), road.gateB())
                                            : road.withEnds(road.colonyA(), road.gateA(), colony, gate));
        setDirty();
    }

    /**
     * One step of every decaying road: a fraction of its cells go, among those whose chunk is loaded. A road with
     * nothing left becomes an empty one (its index stays).
     */
    void decayStep(final net.minecraft.server.level.ServerLevel level, final double fraction)
    {
        boolean finished = false;
        boolean any = false;
        for (int i = 0; i < roads.size(); i++)
        {
            final Road road = roads.get(i);
            final Decay decay = road.decay();
            if (decay == null)
            {
                continue;
            }
            any = true;
            final int budget = Math.max(1, (int) Math.ceil(road.x().length * fraction));
            int done = 0;
            for (int k = 0; k < decay.order.length && done < budget; k++)
            {
                final int cell = decay.order[k];
                if (decay.gone[cell])
                {
                    continue;
                }
                final BlockPos at = new BlockPos(road.x()[cell], road.y()[cell], road.z()[cell]);
                if (!level.hasChunkAt(at))
                {
                    continue;
                }
                if (!nearJunction(road, cell))
                {
                    RoadDecay.erase(level, at, ROAD_D2, ROAD_REACH);
                }
                decay.gone[cell] = true;
                decay.remaining--;
                done++;
            }
            if (decay.remaining <= 0)
            {
                roads.set(i, new Road(new int[0], new int[0], new int[0], 0, -1, 0, -1, road.pairA(), road.pairB(), null, 1, -1, -1, null, false, new int[0]));
                finished = true;
            }
        }
        if (any)
        {
            setDirty();
        }
        if (finished)
        {
            oublierCaches();
            broadcast();
        }
    }

    /**
     * The road joining two colonies as cells from {@code from} to {@code to}, tunnels included; null
     * when none is built or it is vanishing.
     */
    @Nullable
    public BlockPos[] pathBetween(final int from, final int to)
    {
        for (final Road road : roads)
        {
            if (road.decay() != null || road.x().length == 0)
            {
                continue;
            }
            final boolean forward = road.pairA() == from && road.pairB() == to;
            if (!forward && !(road.pairA() == to && road.pairB() == from))
            {
                continue;
            }
            if (road.joinRoad() < 0)
            {
                return path(road, forward);
            }
            // A branch: its own cells up to the junction, then the road it ends on as far as their B colony
            final List<BlockPos> cells = new ArrayList<>();
            append(cells, road, 0, road.x().length - 1);
            if (!extend(cells, road, 0))
            {
                continue;
            }
            if (!forward)
            {
                java.util.Collections.reverse(cells);
            }
            return cells.toArray(new BlockPos[0]);
        }
        return null;
    }

    /**
     * Forgets a road's cells, its index kept (other roads name it by index, as after a decay): GameTests that record
     * roads around their small template take them out again, or a test run next to it would find a road across its
     * ground. The blocks stay.
     */
    public void erase(final int index)
    {
        passages.remove(index * 2);
        passages.remove(index * 2 + 1);
        final Road road = roads.get(index);
        roads.set(index, new Road(new int[0], new int[0], new int[0], 0, -1, 0, -1, road.pairA(), road.pairB(), null, 1, -1, -1, null, false, new int[0]));
        oublierCaches();
        setDirty();
    }

    /**
     * A road's cells from its A end to where it really leads: its own, then, for a branch, the road it ends on as far
     * as their common B end; null when that road is gone or vanishing. An imperial road is frozen with this once built.
     */
    @Nullable
    public BlockPos[] pathThrough(final int index)
    {
        final Road road = roads.get(index);
        if (road.decay() != null || road.x().length == 0)
        {
            return null;
        }
        if (road.joinRoad() < 0)
        {
            return path(road, true);
        }
        final List<BlockPos> cells = new ArrayList<>();
        append(cells, road, 0, road.x().length - 1);
        return extend(cells, road, 0) ? cells.toArray(new BlockPos[0]) : null;
    }

    /**
     * Follows a branch's junction onto the road it ends on, toward the branch's B colony.
     *
     * @return false when that road is gone, vanishing or does not lead there
     */
    private boolean extend(final List<BlockPos> cells, final Road branch, final int depth)
    {
        if (branch.joinRoad() >= roads.size() || branch.joinAt() < 0 || depth > 8)
        {
            return false;
        }
        final Road joined = roads.get(branch.joinRoad());
        final int n = joined.x().length;
        if (joined.decay() != null || branch.joinAt() >= n)
        {
            return false;
        }
        if (joined.pairB() == branch.pairB())
        {
            append(cells, joined, branch.joinAt(), n - 1);
            return joined.joinRoad() < 0 || extend(cells, joined, depth + 1);
        }
        if (joined.pairA() == branch.pairB())
        {
            append(cells, joined, branch.joinAt(), 0);
            return true;
        }
        return false;
    }

    /**
     * Whether this cell of a branch lies so close to its junction that erasing its slabs would bite into the road it
     * ends on.
     */
    private static boolean nearJunction(final Road road, final int cell)
    {
        if (road.joinRoad() < 0)
        {
            return false;
        }
        final int last = road.x().length - 1;
        return Math.max(Math.abs(road.x()[cell] - road.x()[last]), Math.abs(road.z()[cell] - road.z()[last])) <= 2 * ROAD_REACH;
    }

    private static BlockPos[] path(final Road road, final boolean forward)
    {
        final List<BlockPos> cells = new ArrayList<>();
        final int n = road.x().length;
        if (n > 0)
        {
            append(cells, road, forward ? 0 : n - 1, forward ? n - 1 : 0);
        }
        return cells.toArray(new BlockPos[0]);
    }

    /**
     * Adds a road's cells from index {@code from} to {@code to} (either way), through its tunnels, the first one left out
     * when it is the cell already last.
     */
    private static void append(final List<BlockPos> cells, final Road road, final int from, final int to)
    {
        final Shape shape = road.shape();
        final int first = shape.at(from);
        final int last = shape.at(to);
        final int step = last >= first ? 1 : -1;
        for (int i = first; i != last + step; i += step)
        {
            final BlockPos cell = new BlockPos(shape.x()[i], shape.y()[i], shape.z()[i]);
            if (cells.isEmpty() || cells.getLast().getX() != cell.getX() || cells.getLast().getZ() != cell.getZ())
            {
                cells.add(cell);
            }
        }
    }

    /**
     * A road's centre line from its A end to its B end, tunnels included (empty once it has vanished).
     */
    public BlockPos[] path(final int road)
    {
        return path(roads.get(road), true);
    }

    public int roadCount()
    {
        return roads.size();
    }

    /**
     * The standing road (not vanishing) joining these two colonies, or -1.
     */
    public int roadBetween(final int a, final int b)
    {
        for (int i = 0; i < roads.size(); i++)
        {
            final Road road = roads.get(i);
            if (road.decay() == null && road.x().length > 0
                  && (road.pairA() == a && road.pairB() == b || road.pairA() == b && road.pairB() == a))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * The standing road of this colony passing closest to pos, within maxDist blocks across, or -1.
     */
    public int nearestRoad(final int colony, final BlockPos pos, final int maxDist)
    {
        int best = -1;
        long bestD2 = (long) maxDist * maxDist + 1;
        for (int i = 0; i < roads.size(); i++)
        {
            final Road road = roads.get(i);
            if (road.decay() != null || road.pairA() != colony && road.pairB() != colony)
            {
                continue;
            }
            for (int k = 0; k < road.x().length; k++)
            {
                final long dx = road.x()[k] - pos.getX();
                final long dz = road.z()[k] - pos.getZ();
                if (dx * dx + dz * dz < bestD2)
                {
                    bestD2 = dx * dx + dz * dz;
                    best = i;
                }
            }
        }
        return best;
    }

    /**
     * Whether this road still stands (built, not vanishing).
     */
    public boolean standing(final int road)
    {
        return road >= 0 && road < roads.size() && roads.get(road).decay() == null && roads.get(road).x().length > 0;
    }

    public int level(final int road)
    {
        return roads.get(road).level();
    }

    /**
     * The two colonies a road was built between.
     */
    public int[] colonies(final int road)
    {
        return new int[] {roads.get(road).pairA(), roads.get(road).pairB()};
    }

    public void setLevel(final int road, final int level)
    {
        final Road current = roads.get(road);
        final int next = Math.clamp(level, 1, RoadLevels.MAX);
        if (current.level() != next)
        {
            roads.set(road, current.withLevel(next));
            levels = null;
            setDirty();
        }
    }

    /**
     * The level of the road one stands on here: 0 off every standing road, or a column more than a few blocks above or
     * below its deck (under a bridge, over a tunnel).
     */
    public int levelAt(final BlockPos pos)
    {
        if (levels == null)
        {
            final java.util.Map<Long, Integer> next = new java.util.HashMap<>();
            for (final Road road : roads)
            {
                if (road.decay() != null)
                {
                    continue;
                }
                for (final BlockPos cell : path(road, true))
                {
                    for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
                    {
                        for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
                        {
                            if (dx * dx + dz * dz <= ROAD_D2)
                            {
                                final long key = BlockPos.asLong(cell.getX() + dx, 0, cell.getZ() + dz);
                                final int packed = road.level() << 16 | (cell.getY() & 0xFFFF);
                                next.merge(key, packed, Math::max);
                            }
                        }
                    }
                }
            }
            levels = next;
        }
        final Integer packed = levels.get(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
        if (packed == null)
        {
            return 0;
        }
        final int y = (short) (packed & 0xFFFF);
        return Math.abs(pos.getY() - y - 1) <= 3 ? packed >>> 16 : 0;
    }

    /**
     * The centre-line cells of a road, as {x, z} pairs.
     */
    /**
     * The plan a road was built from, to rebuild it whole; null for a road recorded before plans were kept.
     */
    @Nullable
    public RoutePlan plan(final int road)
    {
        final Shape shape = roads.get(road).shape();
        return shape == null || !shape.connu() ? null : shape.plan();
    }

    public int[][] cells(final int road)
    {
        final Road r = roads.get(road);
        return new int[][] {r.x(), r.z()};
    }

    void lay(final List<RouteStep> steps)
    {
        for (final RouteStep step : steps)
        {
            // A later cell of the same road clears what an earlier one laid, in its bends
            final long at = step.pos().asLong();
            if (RouteBuilder.laid(step.state()) ? laid.add(at) : laid.remove(at))
            {
                setDirty();
            }
        }
    }

    /** Whether this block was laid by one of our roads and still is one of a road's (not what a player put in its place). */
    public boolean roadBlock(final BlockPos pos, final BlockState state)
    {
        return laid.contains(pos.asLong()) && RoadStyle.ours(state);
    }

    /**
     * Whether a road's centre line passes through this cell ({@link WallRegistry#cell}).
     */
    public boolean onRoad(final long cell)
    {
        if (centres == null)
        {
            final Set<Long> next = new HashSet<>();
            for (final Road road : roads)
            {
                if (road.decay() != null)
                {
                    continue;
                }
                for (int i = 0; i < road.x().length; i++)
                {
                    next.add(WallRegistry.cell(road.x()[i], road.z()[i]));
                }
            }
            passages.forEach((bout, cells) -> {
                for (int i = 0; standing(bout / 2) && i < cells.length; i += 2)
                {
                    next.add(WallRegistry.cell(cells[i], cells[i + 1]));
                }
            });
            centres = next;
        }
        return centres.contains(cell);
    }

    /**
     * Whether a standing road's slabs already cover this column: a new road joining it lays nothing there.
     */
    public boolean inBand(final int x, final int z)
    {
        if (band == null)
        {
            band = band(-1);
        }
        return band.contains(WallRegistry.cell(x, z));
    }

    /**
     * Same, leaving one road out: that road being rebuilt over its own slabs.
     */
    public boolean inBand(final int x, final int z, final int except)
    {
        if (exceptBand == null || exceptRoad != except)
        {
            exceptBand = band(except);
            exceptRoad = except;
        }
        return exceptBand.contains(WallRegistry.cell(x, z));
    }

    private void oublierCaches()
    {
        centres = null;
        band = null;
        exceptBand = null;
        levels = null;
    }

    /** The numbers in {@link RouteMemoire} of the ground this road covers, the last stretch laid last. */
    public int[] memoires(final int road)
    {
        return roads.get(road).memoires();
    }

    /** A road's whole line, tunnels included, as it stands: not to be written to. */
    record Ligne(int[] x, int[] y, int[] z, byte[] mode, byte[] bend)
    {
        int length()
        {
            return x.length;
        }

        BlockPos at(final int i)
        {
            return new BlockPos(x[i], y[i], z[i]);
        }
    }

    Ligne ligne(final int road)
    {
        final Shape shape = roads.get(road).shape();
        return new Ligne(shape.x(), shape.y(), shape.z(), shape.mode(), shape.bend());
    }

    /** The road this one ends on, -1 for none. */
    int jonction(final int road)
    {
        return roads.get(road).joinRoad();
    }

    /** Whether this branch no longer meets the road it ended on. */
    boolean coupee(final int road)
    {
        return roads.get(road).joinRoad() >= 0 && roads.get(road).joinAt() < 0;
    }

    int porte(final int road, final boolean first)
    {
        return first ? roads.get(road).gateA() : roads.get(road).gateB();
    }

    /**
     * Another line between two cells of a road's whole line, or at one of its ends. The branches that meet it elsewhere stay on
     * it; those that met it on the part taken out are {@link #coupee cut off}.
     *
     * @param de      the last cell kept before the change, -1 to change the road from its A end
     * @param a       the first cell kept after it, the line's length to change the road up to its B end
     * @param piece   what goes between, from the cell {@code de} to the cell {@code a} or to the new end; null for nothing
     * @param memoire the piece's number in {@link RouteMemoire}, 0 without a piece
     * @param bout    the new end, when the change goes up to one; null leaves the ends as they are
     */
    void recoudre(final int route, final int de, final int a, @Nullable final RoutePlan piece, final int memoire, @Nullable final RouteEnds.End bout)
    {
        final Road old = roads.get(route);
        final Shape line = old.shape();
        final int n = line.x().length;
        Shape next = de < 0 ? new Shape(new int[0], new int[0], new int[0], new byte[0], new byte[0], new byte[0]) : line.part(0, de);
        if (piece != null)
        {
            next = next.then(Shape.of(piece));
        }
        if (a < n)
        {
            next = next.then(line.part(a, n - 1));
        }
        final int[] ground = memoire <= 0 ? old.memoires() : java.util.Arrays.copyOf(old.memoires(), old.memoires().length + 1);
        if (memoire > 0)
        {
            ground[ground.length - 1] = memoire;
        }
        final boolean newA = de < 0 && bout != null;
        final boolean newB = a >= n && bout != null;
        final int join = newB ? -1 : old.joinRoad();
        roads.set(route, old.along(next, newA ? Math.max(0, bout.colony()) : old.colonyA(), newA ? bout.gate() : old.gateA(),
          newB ? Math.max(0, bout.colony()) : old.colonyB(), newB ? bout.gate() : old.gateB(), join, newB ? -1 : old.joinAt(), ground));
        for (int i = 0; i < roads.size(); i++)
        {
            final Road branch = roads.get(i);
            if (i == route || branch.joinRoad() != route || branch.joinAt() < 0 || branch.x().length == 0)
            {
                continue;
            }
            final int at = roads.get(route).cell(old.x()[branch.joinAt()], old.z()[branch.joinAt()]);
            roads.set(i, branch.along(branch.shape(), branch.colonyA(), branch.gateA(), branch.colonyB(), branch.gateB(), route, at, branch.memoires()));
        }
        oublierCaches();
        setDirty();
    }

    /**
     * Ends a road on another one: its line up to {@code de}, then {@code suite} up to a cell of that road.
     *
     * @return false when the last cell is not on that road: nothing changed
     */
    boolean rejoindre(final int branche, final int de, final RoutePlan suite, final int memoire, final int route)
    {
        final Road old = roads.get(branche);
        final int last = suite.length() - 1;
        final int at = roads.get(route).cell(suite.x[last], suite.z[last]);
        if (at < 0)
        {
            return false;
        }
        final int[] ground = memoire <= 0 ? old.memoires() : java.util.Arrays.copyOf(old.memoires(), old.memoires().length + 1);
        if (memoire > 0)
        {
            ground[ground.length - 1] = memoire;
        }
        roads.set(branche, old.along(old.shape().part(0, de).then(Shape.of(suite)), old.colonyA(), old.gateA(), 0, -1, route, at, ground));
        oublierCaches();
        setDirty();
        return true;
    }

    /** The way through the gate this end stops at, null when it stops at none. */
    void passage(final int road, final boolean first, @Nullable final int[] cells)
    {
        final int bout = road * 2 + (first ? 0 : 1);
        if (cells == null)
        {
            passages.remove(bout);
        }
        else
        {
            passages.put(bout, cells);
        }
        oublierCaches();
        setDirty();
    }

    /** The way some road's end has through the gate that stands here, null when none has. */
    @Nullable
    int[] passage(final int x, final int z)
    {
        for (final java.util.Map.Entry<Integer, int[]> each : passages.entrySet())
        {
            final int[] cells = each.getValue();
            for (int i = 0; standing(each.getKey() / 2) && i < cells.length; i += 2)
            {
                if (Math.max(Math.abs(cells[i] - x), Math.abs(cells[i + 1] - z)) <= 1)
                {
                    return cells;
                }
            }
        }
        return null;
    }

    void aRaccorder(final int road, final boolean first, final boolean oui)
    {
        final int bout = road * 2 + (first ? 0 : 1);
        if (oui ? aRaccorder.add(bout) : aRaccorder.remove(bout))
        {
            setDirty();
        }
    }

    boolean aRaccorder(final int road, final boolean first)
    {
        return aRaccorder.contains(road * 2 + (first ? 0 : 1));
    }

    /** The two towns of a road that is gone may have another one. */
    void delier(final int a, final int b)
    {
        if (roadBetween(a, b) < 0 && colonyLinks.remove(Pair.ofColonies(a, b)))
        {
            setDirty();
        }
    }

    /**
     * The columns under every standing road, each as that road's last number in {@link RouteMemoire} times 8192, plus 4096 in a
     * tunnel, plus its height plus 2048; -1 elsewhere. Where a road runs over a tunnel, the road is told. The edge of a road that
     * passes just outside a town is not its own on the town's land.
     *
     * @param chunks the only ones asked for ({@code ChunkPos.asLong})
     */
    Long2IntMap surfaces(final TerresRoutes.Terres terres, final it.unimi.dsi.fastutil.longs.LongSet chunks)
    {
        final Long2IntOpenHashMap out = new Long2IntOpenHashMap();
        out.defaultReturnValue(-1);
        for (final Road road : roads)
        {
            if (road.decay() != null || road.shape() == null)
            {
                continue;
            }
            final Shape line = road.shape();
            final int memoire = road.memoires().length == 0 ? 0 : road.memoires()[road.memoires().length - 1];
            for (int i = 0; i < line.x().length; i++)
            {
                final int x = line.x()[i];
                final int z = line.z()[i];
                if (!chunks.contains(ChunkPos.asLong(x - ROAD_REACH >> 4, z - ROAD_REACH >> 4)) && !chunks.contains(ChunkPos.asLong(x + ROAD_REACH >> 4, z - ROAD_REACH >> 4))
                      && !chunks.contains(ChunkPos.asLong(x - ROAD_REACH >> 4, z + ROAD_REACH >> 4)) && !chunks.contains(ChunkPos.asLong(x + ROAD_REACH >> 4, z + ROAD_REACH >> 4)))
                {
                    continue;
                }
                final boolean tunnel = line.mode()[i] == RoutePlan.TUNNEL;
                final boolean dehors = !tunnel && terres.de(line.x()[i], line.z()[i]) == 0;
                for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
                {
                    for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
                    {
                        if (dx * dx + dz * dz <= ROAD_D2 && !(dehors && terres.de(line.x()[i] + dx, line.z()[i] + dz) != 0))
                        {
                            final long column = BlockPos.asLong(line.x()[i] + dx, 0, line.z()[i] + dz);
                            final int known = out.get(column);
                            if (known < 0 || !tunnel || (known & 4096) != 0)
                            {
                                out.put(column, memoire << 13 | (tunnel ? 4096 : 0) | line.y()[i] + 2048);
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    /** This block is no longer a road's. */
    void delay(final long pos)
    {
        if (laid.remove(pos))
        {
            setDirty();
        }
    }

    private Set<Long> band(final int except)
    {
        final Set<Long> next = new HashSet<>();
        for (int r = 0; r < roads.size(); r++)
        {
            final Road road = roads.get(r);
            if (road.decay() != null || r == except)
            {
                continue;
            }
            for (int i = 0; i < road.x().length; i++)
            {
                for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
                {
                    for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
                    {
                        if (dx * dx + dz * dz <= ROAD_D2)
                        {
                            next.add(WallRegistry.cell(road.x()[i] + dx, road.z()[i] + dz));
                        }
                    }
                }
            }
        }
        return next;
    }

    private RoadLinesPayload payload()
    {
        final List<Integer> data = new ArrayList<>();
        for (int index = 0; index < roads.size(); index++)
        {
            final Road road = roads.get(index);
            if (road.decay() != null || road.x().length == 0)
            {
                continue;
            }
            data.add(road.colonyA());
            data.add(road.colonyB());
            final int[] entree = passages.getOrDefault(index * 2, new int[0]);
            final int[] sortie = passages.getOrDefault(index * 2 + 1, new int[0]);
            data.add(entree.length / 2 + road.x().length + sortie.length / 2);
            for (int i = entree.length - 2; i >= 0; i -= 2)
            {
                data.add(entree[i]);
                data.add(entree[i + 1]);
            }
            for (int i = 0; i < road.x().length; i++)
            {
                data.add(road.x()[i]);
                data.add(road.z()[i]);
            }
            for (final int one : sortie)
            {
                data.add(one);
            }
        }
        return new RoadLinesPayload(data);
    }

    /**
     * Tells every client where the roads run, for the wall planner.
     */
    public void broadcast()
    {
        PacketDistributor.sendToAllPlayers(payload());
    }

    public void send(final ServerPlayer player)
    {
        PacketDistributor.sendToPlayer(player, payload());
    }

    /**
     * Draws the roads already built onto a surveyed relief: their columns become road at the level one walks on,
     * instead of the obstacle their steps and decks would otherwise be taken for. A new route can then leave a post
     * along the road that is already there, cross it, or share its bridge rather than build a second one beside it.
     */
    public void overlay(final HeightField field)
    {
        for (final Road road : roads)
        {
            if (road.decay() != null)
            {
                continue;
            }
            for (int i = 0; i < road.x().length; i++)
            {
                for (int dz = -ROAD_REACH; dz <= ROAD_REACH; dz++)
                {
                    for (int dx = -ROAD_REACH; dx <= ROAD_REACH; dx++)
                    {
                        final int x = road.x()[i] + dx;
                        final int z = road.z()[i] + dz;
                        if (dx * dx + dz * dz <= ROAD_D2 && field.inside(x, z) && (field.flags(x, z) & HeightField.UNKNOWN) == 0)
                        {
                            field.set(x, z, road.y()[i], road.y()[i], HeightField.ROAD);
                        }
                    }
                }
            }
        }
    }

    /**
     * The closest other post no route links to this one yet, or null when there is none.
     */
    public BlockPos nearestUnlinked(final BlockPos from)
    {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (final long packed : posts)
        {
            final BlockPos candidate = BlockPos.of(packed);
            if (candidate.equals(from) || links.contains(Pair.of(from, candidate)))
            {
                continue;
            }
            final double distSq = from.distSqr(candidate);
            if (distSq < best)
            {
                best = distSq;
                nearest = candidate;
            }
        }
        return nearest;
    }

    public boolean hasOther(final BlockPos from)
    {
        return posts.size() > (posts.contains(from.asLong()) ? 1 : 0);
    }

    public static RouteRegistry load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final RouteRegistry registry = new RouteRegistry();
        for (final long packed : tag.getLongArray("posts"))
        {
            registry.posts.add(packed);
        }
        for (final long packed : tag.getLongArray("laid"))
        {
            registry.laid.add(packed);
        }
        final ListTag roads = tag.getList("roads", Tag.TAG_COMPOUND);
        for (int i = 0; i < roads.size(); i++)
        {
            final CompoundTag road = roads.getCompound(i);
            Decay decay = null;
            if (road.contains("decayOrder"))
            {
                final int[] order = road.getIntArray("decayOrder");
                final byte[] gone = road.getByteArray("decayGone");
                final boolean[] flags = new boolean[order.length];
                for (int k = 0; k < Math.min(flags.length, gone.length); k++)
                {
                    flags[k] = gone[k] != 0;
                }
                decay = new Decay(order, flags);
            }
            registry.roads.add(new Road(road.getIntArray("x"), road.getIntArray("y"), road.getIntArray("z"), road.getInt("colonyA"),
              road.contains("gateA") ? road.getInt("gateA") : -1, road.getInt("colonyB"), road.contains("gateB") ? road.getInt("gateB") : -1,
              road.contains("pairA") ? road.getInt("pairA") : road.getInt("colonyA"), road.contains("pairB") ? road.getInt("pairB") : road.getInt("colonyB"), decay,
              road.contains("level") ? Math.max(1, road.getInt("level")) : 1, road.contains("joinRoad") ? road.getInt("joinRoad") : -1,
              road.contains("joinAt") ? road.getInt("joinAt") : -1, road.contains("shapeMode") ? new Shape(road.getIntArray("shapeX"),
              road.getIntArray("shapeY"), road.getIntArray("shapeZ"), road.getByteArray("shapeMode"), road.getByteArray("shapeHalf"),
              road.getByteArray("shapeBend")) : Shape.sansPlan(road.getIntArray("x"), road.getIntArray("y"), road.getIntArray("z")), road.getBoolean("war"), road.getIntArray("memoires")));
        }
        final CompoundTag passages = tag.getCompound("passages");
        for (final String bout : passages.getAllKeys())
        {
            registry.passages.put(Integer.parseInt(bout), passages.getIntArray(bout));
        }
        for (final int bout : tag.getIntArray("aRaccorder"))
        {
            registry.aRaccorder.add(bout);
        }
        final long[] low = tag.getLongArray("linksLow");
        final long[] high = tag.getLongArray("linksHigh");
        for (int i = 0; i < Math.min(low.length, high.length); i++)
        {
            registry.links.add(new Pair(low[i], high[i]));
        }
        final long[] colLow = tag.getLongArray("colLinksLow");
        final long[] colHigh = tag.getLongArray("colLinksHigh");
        for (int i = 0; i < Math.min(colLow.length, colHigh.length); i++)
        {
            registry.colonyLinks.add(new Pair(colLow[i], colHigh[i]));
        }
        return registry;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putLongArray("posts", posts.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("laid", laid.toLongArray());
        final CompoundTag portes = new CompoundTag();
        passages.forEach((bout, cells) -> portes.putIntArray(Integer.toString(bout), cells));
        tag.put("passages", portes);
        tag.putIntArray("aRaccorder", List.copyOf(aRaccorder));
        tag.putLongArray("linksLow", links.stream().mapToLong(Pair::low).toArray());
        tag.putLongArray("linksHigh", links.stream().mapToLong(Pair::high).toArray());
        tag.putLongArray("colLinksLow", colonyLinks.stream().mapToLong(Pair::low).toArray());
        tag.putLongArray("colLinksHigh", colonyLinks.stream().mapToLong(Pair::high).toArray());
        final ListTag list = new ListTag();
        for (final Road road : roads)
        {
            final CompoundTag entry = new CompoundTag();
            entry.putIntArray("x", road.x());
            entry.putIntArray("y", road.y());
            entry.putIntArray("z", road.z());
            entry.putInt("colonyA", road.colonyA());
            entry.putInt("gateA", road.gateA());
            entry.putInt("colonyB", road.colonyB());
            entry.putInt("gateB", road.gateB());
            entry.putInt("pairA", road.pairA());
            entry.putInt("pairB", road.pairB());
            entry.putInt("level", road.level());
            entry.putInt("joinRoad", road.joinRoad());
            entry.putInt("joinAt", road.joinAt());
            entry.putIntArray("memoires", road.memoires());
            if (road.war())
            {
                entry.putBoolean("war", true);
            }
            if (road.shape() != null)
            {
                entry.putIntArray("shapeX", road.shape().x());
                entry.putIntArray("shapeY", road.shape().y());
                entry.putIntArray("shapeZ", road.shape().z());
                entry.putByteArray("shapeMode", road.shape().mode());
                entry.putByteArray("shapeHalf", road.shape().half());
                entry.putByteArray("shapeBend", road.shape().bend());
            }
            if (road.decay() != null)
            {
                entry.putIntArray("decayOrder", road.decay().order);
                final byte[] gone = new byte[road.decay().gone.length];
                for (int k = 0; k < gone.length; k++)
                {
                    gone[k] = (byte) (road.decay().gone[k] ? 1 : 0);
                }
                entry.putByteArray("decayGone", gone);
            }
            list.add(entry);
        }
        tag.put("roads", list);
        return tag;
    }
}
