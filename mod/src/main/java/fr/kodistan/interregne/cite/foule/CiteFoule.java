package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.cite.editeur.PnjEcarts;
import fr.kodistan.interregne.cite.editeur.PnjPositions;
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
        final FouleGraphe brut = FouleVoies.build(plan, terrain, FouleSol.monde(level, o.getX(), o.getY(), o.getZ())).decale(o.getX(), o.getY(), o.getZ());
        final List<FouleZones.Repere> list = new ArrayList<>();
        for (final FouleZones.Repere r : FouleZones.reperes(markers))
        {
            list.add(r.decale(o.getX(), o.getY(), o.getZ()));
        }
        get(level.getServer()).set(level.dimension().location().toString(), brut, list);
        InterregneMod.LOGGER.info("Cité : foule posée, {} voies, {} blocs de voie, {} vendeurs et comptoirs", brut.voies().size(), Math.round(brut.longueur()), list.size());
        return brut;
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
