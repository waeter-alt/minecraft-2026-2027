package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.DoorSide;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The ways across the towns, one search at a time for the whole server and {@link #BUDGET} per tick at most, however many
 * caravans ask: they share the way of their town, kept until something is built across it. Not saved: found again on demand.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Traversees
{
    /** Nanoseconds per tick: a hundredth of a tick. */
    private static final long BUDGET = 500_000;
    /** How long « no way » holds before looking again: the town may have opened one. */
    private static final int SANS_ISSUE = 20 * 60;

    private static final int MARGE_ESSAI = 30;

    /** Told to whoever asks while the search runs. */
    static final long[] EN_COURS = new long[0];

    private record Cle(int ville, long relais, long bout)
    {
    }

    private record Trouve(@Nullable long[] chemin, int tick)
    {
    }

    private record Entree(int niveau, CompletableFuture<List<BlockPos>> devant)
    {
    }

    private static final Map<Cle, Trouve> TROUVES = new HashMap<>();
    private static final LinkedHashMap<Cle, Traversee> FILE = new LinkedHashMap<>();
    private static final Map<BlockPos, Entree> ENTREES = new HashMap<>();

    /** The longest tick and the total since the last reading, for /interregne and the tests. */
    private static long pire;
    private static long somme;
    private static int mesures;

    private Traversees()
    {
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Pre event)
    {
        if (FILE.isEmpty())
        {
            return;
        }
        final long debut = System.nanoTime();
        final Map.Entry<Cle, Traversee> premier = FILE.entrySet().iterator().next();
        final Traversee recherche = premier.getValue();
        recherche.avancer(BUDGET);
        if (recherche.fini())
        {
            FILE.remove(premier.getKey());
            // A part of the town not loaded: nothing is proven, the next caravan asks again
            final int tick = event.getServer().getTickCount();
            TROUVES.put(premier.getKey(), new Trouve(recherche.chemin(), recherche.chemin() == null && recherche.incomplet() ? tick - SANS_ISSUE + 40 : tick));
        }
        noter(System.nanoTime() - debut, "un pas de recherche");
    }

    private static void noter(final long duree, final String quoi)
    {
        if (duree > 5_000_000)
        {
            InterregneMod.LOGGER.warn("Chemin en ville : {} ms pour {}", duree / 1_000_000, quoi);
        }
        pire = Math.max(pire, duree);
        somme += duree;
        mesures++;
    }

    /** A search for nothing while nobody plays yet: loading this code took 20 ms of the first caravan's tick. */
    @SubscribeEvent
    public static void onStarted(final ServerStartedEvent event)
    {
        final ServerLevel level = event.getServer().overworld();
        final BlockPos depart = level.getSharedSpawnPos().atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level.getSharedSpawnPos().getX(), level.getSharedSpawnPos().getZ()) - 1);
        final Traversee recherche = new Traversee(level, List.of(), List.of(depart), depart.offset(MARGE_ESSAI, 0, 0));
        recherche.avancer(20 * BUDGET);
        Traversee.tient(level, List.of(), new long[] {depart.asLong()});
        final BoundingBox boite = BoundingBox.fromCorners(depart.offset(-2, 0, -2), depart.offset(2, 4, 2));
        DoorSide.find(Grille.de(level, boite, depart));
        autour(boite, depart, Direction.SOUTH, depart.getY());
    }

    @SubscribeEvent
    public static void onStopped(final ServerStoppedEvent event)
    {
        TROUVES.clear();
        FILE.clear();
        ENTREES.clear();
    }

    /** Milliseconds: the worst tick, the mean one, and how many worked, since the last call. */
    public static double[] mesure()
    {
        final double[] out = {pire / 1.0E6, mesures == 0 ? 0 : somme / 1.0E6 / mesures, mesures};
        pire = 0;
        somme = 0;
        mesures = 0;
        return out;
    }

    /**
     * The way from the front of the town's Relais to the road's first cell.
     *
     * @return {@link #EN_COURS} while it is searched, null when there is none, else its cells
     */
    @Nullable
    static long[] demander(final ServerLevel level, final IColony ville, final BlockPos bout)
    {
        final long debut = System.nanoTime();
        final long[] chemin = lire(level, ville, bout);
        if (chemin != EN_COURS || System.nanoTime() - debut > 100_000)
        {
            // Finding the door, or reading again a way already known: outside the budget, so counted
            noter(System.nanoTime() - debut, chemin == EN_COURS ? "préparer la recherche" : "relire le chemin");
        }
        return chemin;
    }

    @Nullable
    private static long[] lire(final ServerLevel level, final IColony ville, final BlockPos bout)
    {
        final IBuilding relais = relais(ville);
        if (relais == null)
        {
            return null;
        }
        final Cle cle = new Cle(ville.getID(), relais.getPosition().asLong(), bout.asLong());
        if (FILE.containsKey(cle))
        {
            return EN_COURS;
        }
        final int tick = level.getServer().getTickCount();
        final Trouve trouve = TROUVES.get(cle);
        if (trouve != null && (trouve.chemin == null ? tick - trouve.tick < SANS_ISSUE : tient(level, ville, trouve.chemin)))
        {
            return trouve.chemin;
        }
        if (!level.isLoaded(relais.getPosition()))
        {
            return null;
        }
        final List<BlockPos> devant = devant(level, relais);
        if (devant != null)
        {
            TROUVES.remove(cle);
            FILE.put(cle, new Traversee(level, batiments(ville), devant, bout));
        }
        return EN_COURS;
    }

    /** The Relais' window opens: the way is ready when the caravan leaves. Asked twice a second, so it checks nothing. */
    static void preparer(final ServerLevel level, final IColony ville, final BlockPos bout)
    {
        final IBuilding relais = relais(ville);
        if (relais != null && !TROUVES.containsKey(new Cle(ville.getID(), relais.getPosition().asLong(), bout.asLong())))
        {
            demander(level, ville, bout);
        }
    }

    static boolean tient(final ServerLevel level, final IColony ville, final long[] chemin)
    {
        return chemin.length == 0 || Traversee.tient(level, batiments(ville), chemin);
    }

    @Nullable
    private static IBuilding relais(final IColony ville)
    {
        return ville.getBuildingManager().getBuildings().values().stream()
          .filter(b -> b instanceof BuildingRelaisCommercial && b.getBuildingLevel() > 0)
          .max(Comparator.comparingInt(IBuilding::getBuildingLevel)).orElse(null);
    }

    private static List<BoundingBox> batiments(final IColony ville)
    {
        final List<BoundingBox> out = new ArrayList<>();
        for (final IBuilding batiment : ville.getBuildingManager().getBuildings().values())
        {
            out.add(boite(batiment));
        }
        return out;
    }

    private static BoundingBox boite(final IBuilding batiment)
    {
        return BoundingBox.fromCorners(batiment.getCorners().getA(), batiment.getCorners().getB());
    }

    /**
     * Where a caravan may form, the best first: three blocks out of the Relais, by its door, then around it. Null while the door
     * is looked for, off the server's thread: that alone took a whole tick.
     */
    @Nullable
    private static List<BlockPos> devant(final ServerLevel level, final IBuilding relais)
    {
        final BlockPos hutte = relais.getPosition();
        Entree entree = ENTREES.get(hutte);
        if (entree == null || entree.niveau != relais.getBuildingLevel())
        {
            final BoundingBox boite = boite(relais);
            final Grille grille = Grille.de(level, boite, hutte);
            entree = new Entree(relais.getBuildingLevel(), CompletableFuture.supplyAsync(() -> {
                final DoorSide.Result porte = DoorSide.find(grille);
                final Direction cote = porte == null ? Direction.SOUTH : porte.side();
                final BlockPos seuil = porte == null ? hutte : porte.cell().offset(boite.minX(), boite.minY(), boite.minZ());
                return autour(boite, seuil, cote, hutte.getY() - 1);
            }, Util.backgroundExecutor()).exceptionally(e -> {
                InterregneMod.LOGGER.error("Porte du relais en {} introuvable", hutte.toShortString(), e);
                return autour(boite, hutte, Direction.SOUTH, hutte.getY() - 1);
            }));
            ENTREES.put(hutte, entree);
        }
        return entree.devant.getNow(null);
    }

    /** The ring three blocks out of the box, from the point facing the door to the one behind. */
    static List<BlockPos> autour(final BoundingBox boite, final BlockPos seuil, final Direction cote, final int y)
    {
        final int x0 = boite.minX() - 3;
        final int x1 = boite.maxX() + 3;
        final int z0 = boite.minZ() - 3;
        final int z1 = boite.maxZ() + 3;
        final BlockPos face = switch (cote)
        {
            case NORTH -> new BlockPos(seuil.getX(), y, z0);
            case EAST -> new BlockPos(x1, y, seuil.getZ());
            case WEST -> new BlockPos(x0, y, seuil.getZ());
            default -> new BlockPos(seuil.getX(), y, z1);
        };
        final List<BlockPos> anneau = new ArrayList<>();
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                if (x == x0 || x == x1 || z == z0 || z == z1)
                {
                    anneau.add(new BlockPos(x, y, z));
                }
            }
        }
        anneau.sort(Comparator.comparingDouble(pos -> pos.distSqr(face)));
        return anneau;
    }

    /** The Relais as it stands in the world, copied for the rule that finds a building's door. */
    private record Grille(BlockState[] etats, BoundingBox boite, BlockPos hutte) implements DoorSide.BlockGrid
    {
        private static Grille de(final ServerLevel level, final BoundingBox boite, final BlockPos hutte)
        {
            final BlockState[] etats = new BlockState[boite.getXSpan() * boite.getYSpan() * boite.getZSpan()];
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int i = 0;
            for (int x = boite.minX(); x <= boite.maxX(); x++)
            {
                for (int z = boite.minZ(); z <= boite.maxZ(); z++)
                {
                    final LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    for (int y = boite.minY(); y <= boite.maxY(); y++)
                    {
                        etats[i++] = chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos.set(x, y, z));
                    }
                }
            }
            return new Grille(etats, boite, hutte);
        }

        private BlockState etat(final int x, final int y, final int z)
        {
            return x < 0 || y < 0 || z < 0 || x >= sizeX() || y >= sizeY() || z >= sizeZ() ? Blocks.AIR.defaultBlockState() : etats[(x * sizeZ() + z) * sizeY() + y];
        }

        @Override
        public int sizeX()
        {
            return boite.getXSpan();
        }

        @Override
        public int sizeY()
        {
            return boite.getYSpan();
        }

        @Override
        public int sizeZ()
        {
            return boite.getZSpan();
        }

        @Override
        public String name(final int x, final int y, final int z)
        {
            return BuiltInRegistries.BLOCK.getKey(etat(x, y, z).getBlock()).toString();
        }

        @Nullable
        @Override
        public String property(final int x, final int y, final int z, final String key)
        {
            final BlockState state = etat(x, y, z);
            final Property<?> property = state.getBlock().getStateDefinition().getProperty(key);
            return property == null ? null : valeur(state, property);
        }

        private static <T extends Comparable<T>> String valeur(final BlockState state, final Property<T> property)
        {
            return property.getName(state.getValue(property));
        }

        @Override
        public BlockPos hut()
        {
            return hutte.offset(-boite.minX(), -boite.minY(), -boite.minZ());
        }
    }
}
