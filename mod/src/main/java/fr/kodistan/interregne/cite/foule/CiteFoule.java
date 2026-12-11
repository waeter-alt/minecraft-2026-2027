package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.cite.editeur.PnjEcarts;
import fr.kodistan.interregne.cite.editeur.PnjPositions;
import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import fr.kodistan.interregne.cite.rues.Rues;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * The crowd of the city as the "pnj" layer left it, kept with the world: the raw ways (world coordinates) and the
 * vendors and counters whose zones cut them. The zones themselves are worked out when the crowd is sent
 * ({@link #zones}), from these markers and the NPC editor's offsets of the moment, so a moved vendor takes its zone along.
 */
public final class CiteFoule extends SavedData
{
    private static final String NAME = "interregne_cite_foule";

    /**
     * Where the editor's offsets come from: the NPC editor's saved positions, all sources merged, as the city's spawns read
     * them (a test may point it elsewhere).
     */
    public static Function<MinecraftServer, FouleZones.Ecarts> ecarts = server -> cle -> {
        final PnjEcarts.Ecart e = PnjPositions.lookup(server, cle);
        return e == null ? null : new double[] {e.dx(), e.dy(), e.dz()};
    };

    private String dimension = "";
    private FouleGraphe graphe = FouleGraphe.VIDE;
    private List<FouleZones.Repere> reperes = List.of();
    /** {minX, minZ, maxX, maxZ} of the ways, for a world whose city zone was never set. */
    private int[] bornes = new int[4];

    public static CiteFoule get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(CiteFoule::new, CiteFoule::load, null), NAME);
    }

    /**
     * Draws the ways of the city just generated, reading the world for what the plan cannot know, and keeps them with the
     * vendors and counters among the layer's markers. Returns the raw graph, in world coordinates.
     */
    public static FouleGraphe poser(final ServerLevel level, final CitePlan plan, final CiteTerrain terrain, final WorldCanvas world, final List<Marker> markers)
    {
        final BlockPos o = world.toWorld(0, 0, 0);
        final FouleGraphe brut = voies(plan, terrain, FouleSol.monde(level, o.getX(), o.getY(), o.getZ())).decale(o.getX(), o.getY(), o.getZ());
        final List<FouleZones.Repere> list = new ArrayList<>();
        for (final FouleZones.Repere r : FouleZones.reperes(markers))
        {
            list.add(r.decale(o.getX(), o.getY(), o.getZ()));
        }
        get(level.getServer()).set(level.dimension().location().toString(), brut, list);
        InterregneMod.LOGGER.info("Cité : foule posée, {} voies, {} blocs de voie, {} vendeurs et comptoirs", brut.voies().size(), Math.round(brut.longueur()), list.size());
        return brut;
    }

    /** Blocks between two parallel ways of a square: a passer-by every few steps across it, not only along one loop. */
    static final double PAS_PLACE = 4;

    /**
     * The crowd's ways in plan coordinates: the streets' lanes and one loop per square ({@link FouleVoies#build}), and on
     * top the squares filled. A square held one loop at six tenths of its size, and a crescent none at all, so the crowd
     * thinned out exactly where a player looks at it (the fountain, the crescent) while it counted well on the streets
     * behind the houses. Each square now gets loops (or arcs, on a crescent) {@link #PAS_PLACE} blocks apart, and a
     * crescent spokes across, all walked under the same rules as the streets' lanes.
     */
    public static FouleGraphe voies(final CitePlan plan, final CiteTerrain terrain, final FouleVoies.Sol sol)
    {
        final FouleGraphe rues = FouleVoies.build(plan, terrain, sol);
        final FouleVoies.Pieds pieds = pieds(plan, terrain, sol);
        final List<Voie> voies = new ArrayList<>(rues.voies());
        for (final CitePlan.Element e : plan.elements)
        {
            if (e.kind().equals("place"))
            {
                for (final Trace t : places(e.shape()))
                {
                    voies.addAll(FouleVoies.trace(FouleVoies.cellules(t.points(), t.ferme(), 0), pieds));
                }
            }
        }
        return new FouleGraphe(List.copyOf(voies));
    }

    record Trace(double[][] points, boolean ferme)
    {
    }

    /** The extra ways of one square, besides the loop {@link FouleVoies#boucle} already gives it. */
    static List<Trace> places(final CitePlan.Shape shape)
    {
        final double[] v = shape.v();
        final List<Trace> list = new ArrayList<>();
        switch (shape.type())
        {
            case "circle" -> {
                for (double r = PAS_PLACE * 1.5; r <= v[2] - 2; r += PAS_PLACE)
                {
                    if (Math.abs(r - v[2] * 0.6) >= PAS_PLACE / 2)
                    {
                        list.add(new Trace(arc(v[0], v[1], r, 0, 360), true));
                    }
                }
            }
            case "ring", "arc" -> {
                final boolean tour = shape.type().equals("ring");
                final double a0 = tour ? 0 : v[4];
                final double a1 = tour ? 360 : v[5];
                final int n = Math.max(1, (int) Math.floor((v[3] - v[2]) / PAS_PLACE));
                for (int k = 1; k <= n; k++)
                {
                    list.add(new Trace(arc(v[0], v[1], v[2] + (v[3] - v[2]) * k / (n + 1), a0, a1), tour));
                }
                if (!tour && v[3] - v[2] >= 3 * PAS_PLACE)
                {
                    // Spokes across the crescent every few dozen blocks, so its arcs meet and a walk can change arc
                    final double milieu = (v[2] + v[3]) / 2 * Math.toRadians(a1 - a0);
                    final int rayons = Math.max(2, (int) Math.round(milieu / 30));
                    for (int k = 1; k <= rayons; k++)
                    {
                        final double a = Math.toRadians(a0 + (a1 - a0) * k / (rayons + 1));
                        list.add(new Trace(new double[][] {
                          {v[0] + (v[2] + 1) * Math.cos(a), v[1] + (v[2] + 1) * Math.sin(a)},
                          {v[0] + (v[3] - 1) * Math.cos(a), v[1] + (v[3] - 1) * Math.sin(a)}}, false));
                    }
                }
            }
            default -> {
                final double[][] loop = FouleVoies.boucle(shape);
                if (loop == null)
                {
                    break;
                }
                double cx = 0;
                double cz = 0;
                for (final double[] p : loop)
                {
                    cx += p[0];
                    cz += p[1];
                }
                cx /= loop.length;
                cz /= loop.length;
                // The loop sits at 0.6 of the square: more at 0.2, 0.4, 0.8 of it (factors of that loop)
                for (final double f : new double[] {1 / 3.0, 2 / 3.0, 4 / 3.0})
                {
                    final double[][] in = new double[loop.length][];
                    for (int i = 0; i < loop.length; i++)
                    {
                        in[i] = new double[] {cx + (loop[i][0] - cx) * f, cz + (loop[i][1] - cz) * f};
                    }
                    list.add(new Trace(in, true));
                }
            }
        }
        return list;
    }

    /** Points every three blocks or so along an arc of circle, from a0 to a1 (degrees from +x toward +z). */
    private static double[][] arc(final double cx, final double cz, final double r, final double a0, final double a1)
    {
        final double span = Math.toRadians(a1 - a0);
        final boolean tour = Math.abs(a1 - a0) >= 360;
        final int n = Math.max(tour ? 12 : 2, (int) Math.ceil(r * Math.abs(span) / 3));
        final double[][] p = new double[tour ? n : n + 1][];
        for (int i = 0; i < p.length; i++)
        {
            final double a = Math.toRadians(a0) + span * i / n;
            p[i] = new double[] {cx + r * Math.cos(a), cz + r * Math.sin(a)};
        }
        return p;
    }

    /**
     * Where a body's feet stand, cell by cell: the very rules {@link FouleVoies#build} walks the streets by (inside the
     * walls, paved, no flight of a threshold, no canal, nothing of the plan's fixed geometry, and the ground's own say).
     */
    private static FouleVoies.Pieds pieds(final CitePlan plan, final CiteTerrain terrain, final FouleVoies.Sol sol)
    {
        final Rues.Grid grid = Rues.grid(plan);
        final LongOpenHashSet flights = new LongOpenHashSet();
        for (final Rues.Seuil seuil : grid.seuils)
        {
            if (seuil.laid())
            {
                for (final int[] cell : seuil.cells())
                {
                    flights.add(((long) cell[0] << 32) ^ (cell[1] & 0xffffffffL));
                }
            }
        }
        final Set<String> horsKinds = FouleVoies.HORS;
        final List<CitePlan.Element> hors = plan.elements.stream().filter(e -> horsKinds.contains(e.kind())).toList();
        return (x, z) -> {
            final double cx = x + 0.5;
            final double cz = z + 0.5;
            if (!terrain.insideWalls(cx, cz) || flights.contains(((long) x << 32) ^ (z & 0xffffffffL)) || Rues.nearCanal(plan, cx, cz) != null
              || Rues.within(hors, cx, cz))
            {
                return Integer.MIN_VALUE;
            }
            final int level = grid.level(x, z);
            if (level == Integer.MIN_VALUE || !grid.paved(x, z))
            {
                return Integer.MIN_VALUE;
            }
            return sol.debout(x, level + 1, z) ? level + 1 : Integer.MIN_VALUE;
        };
    }

    public void set(final String dimension, final FouleGraphe graphe, final List<FouleZones.Repere> reperes)
    {
        this.dimension = dimension;
        this.graphe = graphe;
        this.reperes = List.copyOf(reperes);
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (final FouleGraphe.Voie v : graphe.voies())
        {
            for (int i = 0; i < v.size(); i++)
            {
                minX = Math.min(minX, v.x()[i]);
                minZ = Math.min(minZ, v.z()[i]);
                maxX = Math.max(maxX, v.x()[i]);
                maxZ = Math.max(maxZ, v.z()[i]);
            }
        }
        this.bornes = graphe.voies().isEmpty() ? new int[4] : new int[] {minX, minZ, maxX, maxZ};
        setDirty();
    }

    public String dimension()
    {
        return dimension;
    }

    public FouleGraphe graphe()
    {
        return graphe;
    }

    public List<FouleZones.Repere> reperes()
    {
        return reperes;
    }

    public int[] bornes()
    {
        return bornes.clone();
    }

    public boolean vide()
    {
        return graphe.voies().isEmpty();
    }

    /** The zones now: the markers moved by whatever the editor saved. */
    public FouleZones zones(final MinecraftServer server)
    {
        return FouleZones.de(reperes, ecarts.apply(server));
    }

    private static CiteFoule load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final CiteFoule foule = new CiteFoule();
        foule.dimension = tag.getString("dimension");
        foule.graphe = tag.contains("voies") ? FouleGraphe.deOctets(tag.getByteArray("voies")) : FouleGraphe.VIDE;
        final List<FouleZones.Repere> list = new ArrayList<>();
        for (final Tag t : tag.getList("reperes", Tag.TAG_COMPOUND))
        {
            final CompoundTag r = (CompoundTag) t;
            list.add(new FouleZones.Repere(r.getString("cle"), r.getInt("x"), r.getInt("y"), r.getInt("z"), r.getBoolean("vendeur")));
        }
        foule.reperes = List.copyOf(list);
        final int[] b = tag.getIntArray("bornes");
        foule.bornes = b.length == 4 ? b : new int[4];
        return foule;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putString("dimension", dimension);
        tag.putByteArray("voies", graphe.octets());
        final ListTag list = new ListTag();
        for (final FouleZones.Repere r : reperes)
        {
            final CompoundTag c = new CompoundTag();
            c.putString("cle", r.cle());
            c.putInt("x", r.x());
            c.putInt("y", r.y());
            c.putInt("z", r.z());
            c.putBoolean("vendeur", r.vendeur());
            list.add(c);
        }
        tag.put("reperes", list);
        tag.putIntArray("bornes", bornes);
        return tag;
    }
}
