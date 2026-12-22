package fr.kodistan.interregne.terrain;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.dev.ScenarioRunner;
import fr.kodistan.interregne.walls.Walls;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Le premier territoire lissé à la fondation d'une ville (conception D, arbitrage 9, 28 à 33, 43). Consigne de Duncan :
 * « pas un truc trop agressif […] mais suffisamment pour simplifier la vie du joueur », forêt gardée en bordure.
 * <ul>
 *   <li>Part quand la ville a un hôtel de ville enregistré (60 s d'attente au plus après sa création), jamais sur un
 *   serveur de GameTests ni pendant un scénario de dev, sauf {@link #forcer}.</li>
 *   <li>Zone : les 11 × 11 chunks autour de l'hôtel de ville ({@link Walls#COLONY_RADIUS}), écrits seulement dans le
 *   territoire de la ville ; le reste est lu comme bord.</li>
 *   <li>Colonnes fixes : eau, lave, glace, intouchable, grotte (air dans les 4 cases sous le sol), emprise au niveau max
 *   des bâtiments + 10, chunk non chargé, chunk déjà lissé ; ancres élargies de 2 : bloc non naturel et arbre gardé.</li>
 *   <li>Arbres ({@link Lissage#arbreGarde}) : rasés jusqu'à {@code TERRA_RASE}, sauf un sur six, lisière jusqu'à
 *   {@code TERRA_BOIS}, forêt au-delà ; abattus entiers par {@link Terrassier#abattre}.</li>
 *   <li>Étalé : lecture 1 chunk par tick, puis l'air des flancs, trois ticks de calcul, écriture en spirale depuis le centre,
 *   2 chunks et {@value #BUDGET} blocs par tick au plus. Un chunk non chargé est remis en file, abandonné après 60 s.</li>
 *   <li>Une seule fois par endroit : chunks notés dans la {@code SavedData} {@value #NOM}. À l'arrêt du serveur, seuls les
 *   chunks chargés sont finis, les autres sont abandonnés sans être notés.</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TerritoireLisse
{
    public static final String MESSAGE = "Le terrain de ta ville est préparé : bosses rabotées, trous comblés.";
    public static final String NOM = "interregne_territoires_lisses";

    /** Chunks lus par tick : 16 coûtaient jusqu'à 107 ms d'un tick sur le monde accidenté, 4 jusqu'à 89 ms (mesures T8). */
    static final int LECTURE = 1;
    static final int ECRITURE = 2;
    static final int BUDGET = 1500;
    /** Part du budget d'un tick comptée pour un arbre abattu (Terrassier ne dit pas combien de blocs il a retirés). */
    static final int COUT_ARBRE = 100;
    static final int ATTENTE = 1200;
    static final int MARGE_BATI = 10;
    static final int GROTTE = 4;
    static final int ECART = 2;
    /** Bornes des anneaux du bilan des arbres (blocs depuis l'hôtel de ville). */
    static final int[] ANNEAUX = {48, 72};

    private static boolean force;
    private static boolean abonne;
    private static final List<Attente> ATTENTES = new ArrayList<>();
    private static final Deque<Chantier> CHANTIERS = new ArrayDeque<>();
    private static final List<Chantier> FINIS = new ArrayList<>();
    private static final List<Pret> PRETS = new ArrayList<>();

    private record Attente(ResourceKey<Level> dimension, int ville, long depuis)
    {
    }

    /**
     * Ce qu'un lissage couvre.
     *
     * @param cx,cz       centre (l'hôtel de ville), pour les arbres
     * @param dansZone    vrai si le chunk (cx, cz) peut être écrit (territoire de la ville)
     * @param boites      bâtiments, au niveau max : leur emprise + {@value #MARGE_BATI} reste au sol automatique
     * @param unique      chunks déjà lissés laissés tels quels, chunks finis notés
     * @param fondateur   prévenu par {@link #MESSAGE}, ou null
     */
    public record Zone(int cx, int cz, int minX, int minZ, int maxX, int maxZ, ChunkFiltre dansZone, List<BoundingBox> boites, int rase,
                       int bois, int combleMax, boolean unique, @Nullable UUID fondateur, int ville)
    {
    }

    @FunctionalInterface
    public interface ChunkFiltre
    {
        boolean test(int chunkX, int chunkZ);
    }

    private TerritoireLisse()
    {
    }

    /** Pour les tests et la mesure : part même sur un serveur de GameTests, pendant un scénario ou config coupée. */
    public static void forcer(final boolean oui)
    {
        force = oui;
    }

    public static boolean actif(final MinecraftServer server)
    {
        return force || Config.TERRA_TERRITOIRE.get() && !(server instanceof GameTestServer) && !scenarioActif();
    }

    /** Les scénarios de dev qui fondent une ville ne doivent pas voir leur décor bouger (arbitrage 9). */
    private static boolean scenarioActif()
    {
        return !FMLEnvironment.production && ScenarioRunner.actif();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Événements

    @SubscribeEvent
    public static void onServerStarting(final ServerStartingEvent event)
    {
        ATTENTES.clear();
        CHANTIERS.clear();
        FINIS.clear();
        PRETS.clear();
        if (abonne)
        {
            return;
        }
        abonne = true;
        IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyCreatedModEvent.class, TerritoireLisse::onVilleCreee);
    }

    private static void onVilleCreee(final ColonyCreatedModEvent event)
    {
        final IColony ville = event.getColony();
        if (ville != null && ville.getWorld() instanceof final ServerLevel level && actif(level.getServer()))
        {
            ATTENTES.add(new Attente(level.dimension(), ville.getID(), level.getServer().getTickCount()));
        }
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (ATTENTES.isEmpty() && CHANTIERS.isEmpty() && PRETS.isEmpty())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final long debut = System.nanoTime();
        final long tick = server.getTickCount();
        if (tick % 20 == 0)
        {
            attendre(server, tick);
        }
        if (demarrerPrets())
        {
            // Le lancement (emprises des bâtiments, chunks notés) a son propre tick
            ((ArrayDeque<Chantier>) CHANTIERS).peekLast().lancement = System.nanoTime() - debut;
            return;
        }
        final Chantier c = CHANTIERS.peek();
        if (c == null)
        {
            return;
        }
        final int phase = c.phase.ordinal();
        final boolean fini = c.avancer(tick, false);
        c.mesurer(phase, System.nanoTime() - debut);
        if (fini)
        {
            CHANTIERS.poll();
            terminer(c);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        ATTENTES.clear();
        PRETS.clear();
        final long tick = event.getServer().getTickCount();
        while (!CHANTIERS.isEmpty())
        {
            final Chantier c = CHANTIERS.poll();
            c.finir(tick, true);
            terminer(c);
        }
    }

    private static void attendre(final MinecraftServer server, final long tick)
    {
        for (final var it = ATTENTES.iterator(); it.hasNext(); )
        {
            final Attente a = it.next();
            final ServerLevel level = server.getLevel(a.dimension());
            final IColony ville = level == null ? null : IColonyManager.getInstance().getColonyByWorld(a.ville(), level);
            if (ville == null)
            {
                it.remove();
            }
            else if (ville.getBuildingManager().getTownHall() != null)
            {
                it.remove();
                if (actif(server))
                {
                    // Les plans au niveau max se lisent hors du fil du serveur (88 ms sur le monde accidenté, mesure T8)
                    final List<String[]> voulus = new ArrayList<>();
                    for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
                    {
                        final String chemin = b.getBlueprintPath() == null ? null : PlacementOverlap.cheminNiveau(b.getBlueprintPath(), b.getMaxBuildingLevel());
                        if (b.getStructurePack() != null && chemin != null)
                        {
                            voulus.add(new String[] {b.getStructurePack(), chemin});
                        }
                    }
                    final var acces = level.registryAccess();
                    PRETS.add(new Pret(level, ville, CompletableFuture.supplyAsync(() -> {
                        final Map<String, Blueprint> plans = new HashMap<>();
                        for (final String[] v : voulus)
                        {
                            try
                            {
                                plans.put(v[0] + "|" + v[1], StructurePacks.getBlueprint(v[0], v[1], true, acces));
                            }
                            catch (final RuntimeException e)
                            {
                                // Lu plus tard sur le fil du serveur, ou emprise actuelle
                            }
                        }
                        return plans;
                    }, Util.backgroundExecutor())));
                }
            }
            else if (tick - a.depuis() > ATTENTE)
            {
                it.remove();
                InterregneMod.LOGGER.info("Territoire de la ville {} non lissé : pas d'hôtel de ville au bout de 60 s", a.ville());
            }
        }
    }

    private record Pret(ServerLevel level, IColony ville, CompletableFuture<Map<String, Blueprint>> plans)
    {
    }

    /** Lance les lissages dont les plans sont lus. */
    private static boolean demarrerPrets()
    {
        boolean lance = false;
        for (final var it = PRETS.iterator(); it.hasNext(); )
        {
            final Pret p = it.next();
            if (!p.plans().isDone())
            {
                continue;
            }
            it.remove();
            final Map<String, Blueprint> plans = p.plans().getNow(Map.of());
            final PlacementOverlap.Chargeur lus = (pack, path) -> plans.containsKey(pack + "|" + path) ? plans.get(pack + "|" + path)
                                                                     : PlacementOverlap.chargeur(p.level()).charger(pack, path);
            final Zone zone = zone(p.level(), p.ville(), lus);
            if (zone != null)
            {
                CHANTIERS.add(new Chantier(p.level(), zone, p.level().getServer().getTickCount()));
                lance = true;
            }
        }
        return lance;
    }

    private static void terminer(final Chantier c)
    {
        FINIS.add(c);
        if (FINIS.size() > 16)
        {
            FINIS.remove(0);
        }
        InterregneMod.LOGGER.info("Territoire lissé : {}", c.ligne());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Lancement

    /** Le lissage du premier territoire de cette ville, mis en file (étalé sur les ticks). Null sans hôtel de ville. */
    @Nullable
    public static Chantier lancer(final ServerLevel level, final IColony ville)
    {
        final Zone zone = zone(level, ville);
        if (zone == null)
        {
            return null;
        }
        final Chantier c = new Chantier(level, zone, level.getServer().getTickCount());
        CHANTIERS.add(c);
        return c;
    }

    @Nullable
    public static Zone zone(final ServerLevel level, final IColony ville)
    {
        return zone(level, ville, PlacementOverlap.chargeur(level));
    }

    @Nullable
    private static Zone zone(final ServerLevel level, final IColony ville, final PlacementOverlap.Chargeur chargeur)
    {
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            return null;
        }
        final BlockPos c = hotel.getPosition();
        final int r = Walls.COLONY_RADIUS;
        final int ccx = c.getX() >> 4;
        final int ccz = c.getZ() >> 4;
        final int minX = (ccx - r) << 4;
        final int minZ = (ccz - r) << 4;
        final int maxX = ((ccx + r) << 4) + 15;
        final int maxZ = ((ccz + r) << 4) + 15;
        final BoundingBox tout = new BoundingBox(minX, level.getMinBuildHeight(), minZ, maxX, level.getMaxBuildHeight(), maxZ);
        final List<BoundingBox> boites = new ArrayList<>();
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            final var coins = b.getCorners();
            boites.add(PlacementOverlap.existingBox(level, BoundingBox.fromCorners(coins.getA(), coins.getB()), b.getBuildingLevel(),
              b.getMaxBuildingLevel(), b.getStructurePack(), b.getBlueprintPath(), b.getPosition(), b.getRotationMirror(), tout, chargeur));
        }
        return new Zone(c.getX(), c.getZ(), minX, minZ, maxX, maxZ,
          (x, z) -> ville.isCoordInColony(level, new BlockPos((x << 4) + 8, 0, (z << 4) + 8)), boites, Config.TERRA_RASE.get(),
          Config.TERRA_BOIS.get(), Config.TERRA_COMBLE_MAX.get(), true, ville.getPermissions().getOwner(), ville.getID());
    }

    /** Un lissage hors file, que l'appelant mène lui-même ({@link Chantier#finir}) : tests. */
    public static Chantier preparer(final ServerLevel level, final Zone zone)
    {
        return new Chantier(level, zone, level.getServer().getTickCount());
    }

    /** Le chantier en cours ou en attente de cette ville, ou le dernier fini, ou null. */
    @Nullable
    public static Chantier de(final int ville)
    {
        for (final Chantier c : CHANTIERS)
        {
            if (c.zone.ville() == ville)
            {
                return c;
            }
        }
        for (int i = FINIS.size() - 1; i >= 0; i--)
        {
            if (FINIS.get(i).zone.ville() == ville)
            {
                return FINIS.get(i);
            }
        }
        return null;
    }

    /** Vrai tant qu'une ville attend son hôtel de ville ou qu'un lissage tourne. */
    public static boolean occupe()
    {
        return !ATTENTES.isEmpty() || !CHANTIERS.isEmpty() || !PRETS.isEmpty();
    }

    /** Oublie que ces chunks ont été lissés (tests). */
    public static void oublier(final ServerLevel level, final int minX, final int minZ, final int maxX, final int maxZ)
    {
        final Marques m = Marques.get(level);
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++)
        {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++)
            {
                if (m.chunks.remove(ChunkPos.asLong(cx, cz)))
                {
                    m.setDirty();
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le chantier

    private enum Phase
    {
        LIRE, FLANC, ARBRES, LISSAGE, LISTES, ECRIRE, FINI
    }

    private static final class Tuile
    {
        final int cx;
        final int cz;
        /** Bornes dans la grille, comprises. */
        final int x0;
        final int z0;
        final int x1;
        final int z1;
        boolean dansZone;
        boolean inconnue;
        long depuis = -1;
        final List<Sol.Cible> cibles = new ArrayList<>();
        final List<Sol.Cible> arbres = new ArrayList<>();

        Tuile(final int cx, final int cz, final int x0, final int z0, final int x1, final int z1)
        {
            this.cx = cx;
            this.cz = cz;
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
        }
    }

    public static final class Chantier
    {
        private final ServerLevel level;
        private final Zone zone;
        private final int largeur;
        private final int profondeur;
        private final int[] sol;
        private final boolean[] fixe;
        private final boolean[] ancre;
        private final boolean[] arbre;
        /** Colonne qu'on peut écrire : chunk dans la zone, pas intouchable. */
        private final boolean[] libre;
        private final int[] eau;
        private final int[] flanc;
        private int[] cible;
        private final List<Tuile> tuiles = new ArrayList<>();
        private final Deque<Tuile> file = new ArrayDeque<>();
        private Phase phase = Phase.LIRE;
        @Nullable
        private Terrassier.Travail travail;
        @Nullable
        private Tuile enCours;
        private int reste;

        // Bilan
        private final long debut;
        private long fin = -1;
        private long maxNanos;
        private long lancement;
        private int lents;
        private long pireLecture;
        private String pireTuile = "";
        private final long[] maxParPhase = new long[Phase.values().length];
        private int lues;
        private int fixes;
        private int modifiees;
        private int montees;
        private int descendues;
        private int ecartMax;
        private int blocs;
        private int abandonnes;
        private int marchesCreees;
        private int marchesAgrandies;
        private int isolees;
        private int pics;
        private boolean prevenu;
        private final int[] abattus = new int[ANNEAUX.length + 1];
        private final int[] gardes = new int[ANNEAUX.length + 1];

        private Chantier(final ServerLevel level, final Zone zone, final long debut)
        {
            this.level = level;
            this.zone = zone;
            this.debut = debut;
            largeur = zone.maxX() - zone.minX() + 1;
            profondeur = zone.maxZ() - zone.minZ() + 1;
            final int n = largeur * profondeur;
            sol = new int[n];
            fixe = new boolean[n];
            ancre = new boolean[n];
            arbre = new boolean[n];
            libre = new boolean[n];
            eau = new int[n];
            flanc = new int[n];
            Arrays.fill(eau, Lissage.AUCUNE);
            Arrays.fill(flanc, Lissage.AUCUNE);
            final Marques marques = zone.unique() ? Marques.get(level) : null;
            for (int cx = zone.minX() >> 4; cx <= zone.maxX() >> 4; cx++)
            {
                for (int cz = zone.minZ() >> 4; cz <= zone.maxZ() >> 4; cz++)
                {
                    final Tuile t = new Tuile(cx, cz, Math.max(cx << 4, zone.minX()) - zone.minX(), Math.max(cz << 4, zone.minZ()) - zone.minZ(),
                      Math.min((cx << 4) + 15, zone.maxX()) - zone.minX(), Math.min((cz << 4) + 15, zone.maxZ()) - zone.minZ());
                    t.dansZone = zone.dansZone().test(cx, cz) && (marques == null || !marques.chunks.contains(ChunkPos.asLong(cx, cz)));
                    tuiles.add(t);
                }
            }
            file.addAll(tuiles);
        }

        /**
         * Un tick de travail.
         *
         * @param arret arrêt du serveur : rien n'attend, un chunk non chargé est abandonné tout de suite
         * @return vrai une fois tout fini
         */
        public boolean avancer(final long tick, final boolean arret)
        {
            switch (phase)
            {
                case LIRE ->
                {
                    for (int n = 0; n < (arret ? Integer.MAX_VALUE : LECTURE) && !file.isEmpty(); n++)
                    {
                        final Tuile t = file.poll();
                        if (!charge(t, tick, arret))
                        {
                            if (t.inconnue)
                            {
                                inconnue(t);
                            }
                            continue;
                        }
                        final long t0 = System.nanoTime();
                        lire(t);
                        final long dt = System.nanoTime() - t0;
                        if (dt > pireLecture)
                        {
                            pireLecture = dt;
                            pireTuile = t.cx + "," + t.cz + " (" + (tuiles.indexOf(t) + 1) + "e)";
                        }
                    }
                    if (file.isEmpty())
                    {
                        phase = Phase.FLANC;
                        for (final Tuile t : tuiles)
                        {
                            if (!t.inconnue && t.dansZone)
                            {
                                file.add(t);
                            }
                        }
                    }
                }
                case FLANC ->
                {
                    for (int n = 0; n < (arret ? Integer.MAX_VALUE : LECTURE) && !file.isEmpty(); n++)
                    {
                        flanc(file.poll());
                    }
                    if (file.isEmpty())
                    {
                        phase = Phase.ARBRES;
                    }
                }
                // Le calcul en trois ticks : un seul tick passait 50 ms sur le monde accidenté (mesure T8)
                case ARBRES ->
                {
                    arbresEtBatiments();
                    phase = Phase.LISSAGE;
                }
                case LISSAGE ->
                {
                    cible = Lissage.cibles(sol, fixe, ancre, eau, flanc, largeur, profondeur, zone.combleMax(), ECART);
                    phase = Phase.LISTES;
                }
                case LISTES ->
                {
                    listes();
                    phase = Phase.ECRIRE;
                    prevenir();
                }
                case ECRIRE ->
                {
                    ecrire(tick, arret);
                    if (travail == null && file.isEmpty())
                    {
                        phase = Phase.FINI;
                        fin = tick;
                    }
                }
                case FINI ->
                {
                }
            }
            return phase == Phase.FINI;
        }

        /** Tout d'un coup (tests, arrêt du serveur). */
        public void finir(final long tick, final boolean arret)
        {
            for (int garde = 0; garde < 100_000 && !avancer(tick, arret); garde++)
            {
                // Hors arrêt, chaque appel garde son budget d'un tick : on enchaîne
            }
            if (fin < 0)
            {
                fin = tick;
            }
        }

        public boolean fini()
        {
            return phase == Phase.FINI;
        }

        void mesurer(final int phase, final long nanos)
        {
            maxNanos = Math.max(maxNanos, nanos);
            maxParPhase[phase] = Math.max(maxParPhase[phase], nanos);
            if (nanos > 50_000_000L)
            {
                lents++;
            }
        }

        /** Le chunk est-il là ? Sinon remis en file, ou abandonné ({@code t.inconnue}) après l'attente ou à l'arrêt. */
        private boolean charge(final Tuile t, final long tick, final boolean arret)
        {
            if (level.hasChunk(t.cx, t.cz))
            {
                return true;
            }
            if (t.depuis < 0)
            {
                t.depuis = tick;
            }
            if (arret || tick - t.depuis > ATTENTE)
            {
                t.inconnue = true;
                abandonnes++;
                InterregneMod.LOGGER.info("Lissage du territoire : chunk {} {} non chargé, abandonné", t.cx, t.cz);
            }
            else
            {
                file.add(t);
            }
            return false;
        }

        private void lire(final Tuile t)
        {
            final int x0 = zone.minX() + t.x0;
            final int z0 = zone.minZ() + t.z0;
            final int x1 = zone.minX() + t.x1;
            final int z1 = zone.minZ() + t.z1;
            final Sol.Carte carte = SondeSol.lire(level, x0, z0, x1, z1, (x, z) -> false, null);
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int z = z0; z <= z1; z++)
            {
                for (int x = x0; x <= x1; x++)
                {
                    final int i = (x - zone.minX()) + largeur * (z - zone.minZ());
                    final Sol.Colonne col = carte.en(x, z);
                    lues++;
                    sol[i] = col.sol();
                    if (col.a(Sol.INCONNU))
                    {
                        sol[i] = level.getMinBuildHeight();
                        ancre[i] = true;
                        continue;
                    }
                    if (col.a(Sol.EAU))
                    {
                        eau[i] = col.sol();
                    }
                    if (col.a(Sol.LAVE) || col.a(Sol.INTOUCHABLE))
                    {
                        fixe[i] = true;
                    }
                    if (col.a(Sol.BATI))
                    {
                        ancre[i] = true;
                    }
                    arbre[i] = col.a(Sol.ARBRE);
                    libre[i] = t.dansZone && !col.a(Sol.INTOUCHABLE);
                    if (!t.dansZone)
                    {
                        fixe[i] = true;
                    }
                    if (fixe[i] || col.a(Sol.EAU))
                    {
                        continue;
                    }
                    // Glace (lac gelé) et grotte juste sous le sol : intouchées
                    if (level.getBlockState(pos.set(x, sol[i], z)).is(BlockTags.ICE))
                    {
                        fixe[i] = true;
                        continue;
                    }
                    for (int d = 1; d <= GROTTE; d++)
                    {
                        if (level.getBlockState(pos.set(x, sol[i] - d, z)).isAir())
                        {
                            fixe[i] = true;
                            break;
                        }
                    }
                }
            }
        }

        private void inconnue(final Tuile t)
        {
            for (int z = t.z0; z <= t.z1; z++)
            {
                for (int x = t.x0; x <= t.x1; x++)
                {
                    final int i = x + largeur * z;
                    sol[i] = level.getMinBuildHeight();
                    ancre[i] = true;
                    libre[i] = false;
                    lues++;
                }
            }
        }

        /**
         * L'air souterrain au flanc d'une colonne : la plus basse case d'air d'une colonne voisine plus haute, au-dessus du
         * sol de cette colonne et sous celui de la voisine. Lissage laisse la colonne si son comblement la couvrirait :
         * c'est une entrée de grotte (arbitrage 28).
         */
        private void flanc(final Tuile t)
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int z = t.z0; z <= t.z1; z++)
            {
                for (int x = t.x0; x <= t.x1; x++)
                {
                    final int i = x + largeur * z;
                    if (fixe[i] || ancre[i] || eau[i] != Lissage.AUCUNE)
                    {
                        continue;
                    }
                    int bas = Lissage.AUCUNE;
                    for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    {
                        final int vx = x + d[0];
                        final int vz = z + d[1];
                        if (vx < 0 || vz < 0 || vx >= largeur || vz >= profondeur)
                        {
                            continue;
                        }
                        final int v = vx + largeur * vz;
                        final int ax = zone.minX() + vx;
                        final int az = zone.minZ() + vz;
                        if (sol[v] <= sol[i] + 1 || !level.hasChunk(ax >> 4, az >> 4))
                        {
                            continue;
                        }
                        final int haut = Math.min(sol[v] - 1, sol[i] + zone.combleMax());
                        for (int y = sol[i] + 1; y <= haut; y++)
                        {
                            if (level.getBlockState(pos.set(ax, y, az)).isAir())
                            {
                                bas = bas == Lissage.AUCUNE ? y : Math.min(bas, y);
                                break;
                            }
                        }
                    }
                    flanc[i] = bas;
                }
            }
        }

        private void arbresEtBatiments()
        {
            // Arbres : un arbre de 2 × 2 a jusqu'à 4 colonnes de tronc, décidées ensemble depuis son coin
            final boolean[] vu = new boolean[arbre.length];
            for (int z = 0; z < profondeur; z++)
            {
                for (int x = 0; x < largeur; x++)
                {
                    final int i = x + largeur * z;
                    if (!arbre[i] || vu[i] || !libre[i])
                    {
                        continue;
                    }
                    final int ax = zone.minX() + x;
                    final int az = zone.minZ() + z;
                    if (dansBoite(ax, az, 0))
                    {
                        continue;
                    }
                    final boolean garde = Lissage.arbreGarde(ax, az, zone.cx(), zone.cz(), zone.rase(), zone.bois());
                    final double r = Math.hypot(ax - zone.cx(), az - zone.cz());
                    int anneau = 0;
                    while (anneau < ANNEAUX.length && r >= ANNEAUX[anneau])
                    {
                        anneau++;
                    }
                    for (int dz = 0; dz <= 1; dz++)
                    {
                        for (int dx = 0; dx <= 1; dx++)
                        {
                            final int v = (x + dx) + largeur * (z + dz);
                            if (x + dx < largeur && z + dz < profondeur && arbre[v])
                            {
                                vu[v] = true;
                                if (garde)
                                {
                                    ancre[v] = true;
                                }
                            }
                        }
                    }
                    if (garde)
                    {
                        gardes[anneau]++;
                    }
                    else
                    {
                        abattus[anneau]++;
                        tuile(x, z).arbres.add(new Sol.Cible(ax, az, sol[i], sol[i], Sol.Nature.TALUS, true));
                    }
                }
            }

            // Le sol automatique a la main sous les bâtiments et autour
            for (int z = 0; z < profondeur; z++)
            {
                for (int x = 0; x < largeur; x++)
                {
                    final int i = x + largeur * z;
                    if (!fixe[i] && dansBoite(zone.minX() + x, zone.minZ() + z, MARGE_BATI))
                    {
                        fixe[i] = true;
                    }
                    if (fixe[i] || ancre[i] || eau[i] != Lissage.AUCUNE)
                    {
                        fixes++;
                    }
                }
            }

        }

        private void listes()
        {
            for (int z = 0; z < profondeur; z++)
            {
                for (int x = 0; x < largeur; x++)
                {
                    final int i = x + largeur * z;
                    if (!libre[i])
                    {
                        cible[i] = sol[i];
                    }
                    if (cible[i] == sol[i])
                    {
                        continue;
                    }
                    modifiees++;
                    if (cible[i] > sol[i])
                    {
                        montees++;
                    }
                    else
                    {
                        descendues++;
                    }
                    ecartMax = Math.max(ecartMax, Math.abs(cible[i] - sol[i]));
                    tuile(x, z).cibles.add(new Sol.Cible(zone.minX() + x, zone.minZ() + z, sol[i], cible[i], Sol.Nature.TALUS, false));
                }
            }
            juger();

            // Spirale depuis le chunk du centre : anneau de chunks, puis angle
            final int ccx = zone.cx() >> 4;
            final int ccz = zone.cz() >> 4;
            file.clear();
            tuiles.stream()
              .filter(t -> t.dansZone && !t.inconnue && (!t.cibles.isEmpty() || !t.arbres.isEmpty()))
              .sorted(Comparator.<Tuile>comparingInt(t -> Math.max(Math.abs(t.cx - ccx), Math.abs(t.cz - ccz)))
                        .thenComparingDouble(t -> Math.atan2(t.cz - ccz, t.cx - ccx)))
              .forEach(file::add);
            for (final Tuile t : tuiles)
            {
                if (t.dansZone && !t.inconnue && t.cibles.isEmpty() && t.arbres.isEmpty())
                {
                    marquer(t);
                }
            }
        }

        /** Ce qui se verrait : marches de plus d'un bloc créées ou agrandies, colonnes changées seules ou en pic. */
        private void juger()
        {
            for (int z = 0; z < profondeur; z++)
            {
                for (int x = 0; x < largeur; x++)
                {
                    final int i = x + largeur * z;
                    if (ancre[i] && sol[i] == level.getMinBuildHeight())
                    {
                        continue;
                    }
                    for (final int[] d : new int[][] {{1, 0}, {0, 1}})
                    {
                        if (x + d[0] >= largeur || z + d[1] >= profondeur)
                        {
                            continue;
                        }
                        final int v = (x + d[0]) + largeur * (z + d[1]);
                        if (cible[i] == sol[i] && cible[v] == sol[v] || ancre[v] && sol[v] == level.getMinBuildHeight())
                        {
                            continue;
                        }
                        final int avant = Math.abs(sol[i] - sol[v]);
                        final int apres = Math.abs(cible[i] - cible[v]);
                        if (apres > 1 && avant <= 1)
                        {
                            marchesCreees++;
                        }
                        else if (apres > 1 && apres > avant)
                        {
                            marchesAgrandies++;
                        }
                    }
                    if (cible[i] == sol[i] || x == 0 || z == 0 || x == largeur - 1 || z == profondeur - 1)
                    {
                        continue;
                    }
                    boolean seule = true;
                    boolean plusHaut = true;
                    boolean plusBas = true;
                    for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    {
                        final int v = (x + d[0]) + largeur * (z + d[1]);
                        seule &= cible[v] == sol[v];
                        plusHaut &= cible[i] > cible[v];
                        plusBas &= cible[i] < cible[v];
                    }
                    if (seule)
                    {
                        isolees++;
                    }
                    if (plusHaut || plusBas)
                    {
                        pics++;
                    }
                }
            }
        }

        private void ecrire(final long tick, final boolean arret)
        {
            int budget = arret ? Integer.MAX_VALUE : BUDGET;
            int ouvertes = 0;
            int essais = file.size();
            while (budget > 0)
            {
                if (travail == null)
                {
                    if (file.isEmpty() || !arret && ouvertes >= ECRITURE || essais-- <= 0)
                    {
                        return;
                    }
                    final Tuile t = file.poll();
                    if (!charge(t, tick, arret))
                    {
                        continue;
                    }
                    ouvertes++;
                    for (final Sol.Cible a : t.arbres)
                    {
                        Terrassier.abattre(level, List.of(a));
                        budget -= COUT_ARBRE;
                    }
                    enCours = t;
                    travail = new Terrassier.Travail(level, t.cibles, Integer.MIN_VALUE, -1, null);
                    reste = travail.total();
                    blocs += reste;
                }
                final int pose = Math.min(reste, Math.max(budget, 0));
                if (travail.avancer(Math.max(budget, 0)))
                {
                    budget -= reste;
                    marquer(enCours);
                    travail = null;
                    enCours = null;
                    reste = 0;
                }
                else
                {
                    reste -= pose;
                    return;
                }
            }
        }

        private void marquer(final Tuile t)
        {
            if (zone.unique())
            {
                final Marques m = Marques.get(level);
                if (m.chunks.add(ChunkPos.asLong(t.cx, t.cz)))
                {
                    m.setDirty();
                }
            }
        }

        private void prevenir()
        {
            if (zone.fondateur() == null || modifiees == 0 && Arrays.stream(abattus).sum() == 0)
            {
                return;
            }
            final ServerPlayer joueur = level.getServer().getPlayerList().getPlayer(zone.fondateur());
            if (joueur != null)
            {
                joueur.sendSystemMessage(Component.literal(MESSAGE));
                prevenu = true;
            }
        }

        private boolean dansBoite(final int x, final int z, final int marge)
        {
            for (final BoundingBox b : zone.boites())
            {
                if (x >= b.minX() - marge && x <= b.maxX() + marge && z >= b.minZ() - marge && z <= b.maxZ() + marge)
                {
                    return true;
                }
            }
            return false;
        }

        private Tuile tuile(final int x, final int z)
        {
            final int cx = (zone.minX() + x) >> 4;
            final int cz = (zone.minZ() + z) >> 4;
            final int nz = (zone.maxZ() >> 4) - (zone.minZ() >> 4) + 1;
            return tuiles.get((cx - (zone.minX() >> 4)) * nz + (cz - (zone.minZ() >> 4)));
        }

        // Lecture du résultat (tests, mesure)

        /** Le Y d'avant et le Y visé d'une colonne de la grille, ou null hors grille / avant le calcul. */
        @Nullable
        public int[] colonne(final int x, final int z)
        {
            if (cible == null || x < zone.minX() || z < zone.minZ() || x > zone.maxX() || z > zone.maxZ())
            {
                return null;
            }
            final int i = (x - zone.minX()) + largeur * (z - zone.minZ());
            return new int[] {sol[i], cible[i]};
        }

        public Zone zone()
        {
            return zone;
        }

        public int lues()
        {
            return lues;
        }

        public int modifiees()
        {
            return modifiees;
        }

        public int blocs()
        {
            return blocs;
        }

        public int[] abattus()
        {
            return abattus.clone();
        }

        public int[] gardes()
        {
            return gardes.clone();
        }

        public boolean prevenu()
        {
            return prevenu;
        }

        public int marchesCreees()
        {
            return marchesCreees;
        }

        public long duree()
        {
            return (fin < 0 ? level.getServer().getTickCount() : fin) - debut;
        }

        public double maxMs()
        {
            return Math.max(maxNanos, lancement) / 1e6;
        }

        public String ligne()
        {
            return String.format(Locale.ROOT,
              "ville %d, colonnes lues %d, fixes %d, modifiées %d (montées %d, descendues %d, écart max %d), blocs %d, arbres abattus %s gardés %s "
                + "(anneaux 0-%d, %d-%d, %d+), chunks abandonnés %d, marches > 1 créées %d agrandies %d, colonnes seules %d, pics %d, "
                + "durée %d ticks, %d ticks > 50 ms, pire chunk lu %.1f ms en %s, max %.2f ms par tick (lancement %.1f, lire %.1f, flancs %.1f, arbres %.1f, lissage %.1f, listes %.1f, écrire %.1f), fondateur prévenu %s",
              zone.ville(), lues, fixes, modifiees, montees, descendues, ecartMax, blocs, Arrays.toString(abattus), Arrays.toString(gardes),
              ANNEAUX[0], ANNEAUX[0], ANNEAUX[1], ANNEAUX[1], abandonnes, marchesCreees, marchesAgrandies, isolees, pics, duree(), lents, pireLecture / 1e6, pireTuile, maxMs(), lancement / 1e6,
              maxParPhase[0] / 1e6, maxParPhase[1] / 1e6, maxParPhase[2] / 1e6, maxParPhase[3] / 1e6, maxParPhase[4] / 1e6, maxParPhase[5] / 1e6,
              prevenu ? "oui" : "non");
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Une seule fois par endroit

    static final class Marques extends SavedData
    {
        final LongOpenHashSet chunks = new LongOpenHashSet();

        static Marques get(final ServerLevel level)
        {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Marques::new, Marques::lire, null), NOM);
        }

        private static Marques lire(final CompoundTag tag, final HolderLookup.Provider registries)
        {
            final Marques m = new Marques();
            for (final long c : tag.getLongArray("chunks"))
            {
                m.chunks.add(c);
            }
            return m;
        }

        @Override
        public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
        {
            tag.putLongArray("chunks", chunks.toLongArray());
            return tag;
        }
    }
}
