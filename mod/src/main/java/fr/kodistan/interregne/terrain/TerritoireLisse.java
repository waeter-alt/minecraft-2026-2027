package fr.kodistan.interregne.terrain;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.dev.ScenarioRunner;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.Walls;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Place nette à la fondation d'une ville : terrain plat autour de l'hôtel de ville, trous bouchés, plus un arbre alentour.
 * Demande de Duncan le 24/12/2026, qui remplace le lissage léger d'avant (« n'a rien aplani du tout ni bouché de trous »).
 * <ul>
 *   <li>Part quand le sol de l'hôtel de ville est posé, jamais sur un serveur de GameTests ni pendant un scénario de dev, sauf
 *   {@link #forcer}. Le sol visé est le sien.</li>
 *   <li>Relief : {@link Lissage}. Ne bougent pas : l'emprise des bâtiments (+ 1), une construction déjà là (un village), les
 *   lacs et rivières, les terres qui ne sont pas à la ville.</li>
 *   <li>Arbres : tous ceux dont le pied est dans le rayon, entiers ({@link Foret}), puis un balayage retire tout ce qui flotte
 *   encore (feuilles, lianes, neige, bois).</li>
 *   <li>Étalé : lecture 1 chunk par tick, calcul, écriture en spirale depuis le centre, {@value #ECRITURE} chunks et
 *   {@value #BUDGET} blocs par tick au plus, balayage un tiers de chunk par tick. Un chunk non chargé est remis en file, abandonné après
 *   60 s.</li>
 *   <li>Le fondateur est prévenu quand tout est fini, et seulement si rien n'a été abandonné.</li>
 * </ul>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class TerritoireLisse
{
    public static final String MESSAGE = "Le terrain de ta ville est préparé.";

    /** Chunks lus par tick : 4 coûtaient jusqu'à 89 ms d'un tick sur un monde accidenté. */
    static final int LECTURE = 1;
    static final int ECRITURE = 2;
    static final int BUDGET = 1500;
    static final int ATTENTE = 1200;
    /** Ticks laissés au chantier de l'hôtel de ville pour commencer. */
    private static final int DEPART = 100;
    /** Un vide aussi près sous le sol plat est rebouché. */
    static final int GROTTE = 3;
    /** Rien ne pousse plus haut au-dessus du sol. */
    private static final int BALAYAGE = 64;
    /** Rangées de 16 colonnes balayées par tick : un chunk entier de forêt prenait 23 ms. */
    private static final int RANGEES = 6;
    private static final int PASSES_MAX = 6;
    /** L'eau d'un marais jusqu'à cette profondeur est une flaque à combler. */
    private static final int FLAQUE = 24;
    /** Le plancher d'une cabane sur pilotis est à moins de blocs que cela de son sol. */
    private static final int PILOTIS = 9;
    /** Une eau plus grande, même entourée de bâti, est un étang. */
    private static final int BASSIN = 64;

    private static boolean force;
    private static boolean abonne;
    private static final List<Attente> ATTENTES = new ArrayList<>();
    private static final Deque<Chantier> CHANTIERS = new ArrayDeque<>();
    private static final List<Chantier> FINIS = new ArrayList<>();

    private record Attente(ResourceKey<Level> dimension, int ville, long depuis)
    {
    }

    /**
     * Ce qu'une place nette couvre.
     *
     * @param cx,cz     centre (l'hôtel de ville)
     * @param hauteur   le sol visé
     * @param dansZone  vrai si le chunk (cx, cz) peut être écrit (territoire de la ville)
     * @param boites    emprises des bâtiments
     * @param plat      rayon du disque plat
     * @param rayon     au-delà, plus rien ne bouge et la forêt commence
     * @param fondateur prévenu par {@link #MESSAGE}, ou null
     * @param asseche   comble toute eau, pas seulement les flaques d'un marais (la rivale du tuto au bord d'un lac)
     */
    public record Zone(int cx, int cz, int hauteur, int minX, int minZ, int maxX, int maxZ, ChunkFiltre dansZone, List<BoundingBox> boites, int plat,
                       int rayon, @Nullable UUID fondateur, int ville, boolean asseche)
    {
        public Zone(final int cx, final int cz, final int hauteur, final int minX, final int minZ, final int maxX, final int maxZ, final ChunkFiltre dansZone,
          final List<BoundingBox> boites, final int plat, final int rayon, @Nullable final UUID fondateur, final int ville)
        {
            this(cx, cz, hauteur, minX, minZ, maxX, maxZ, dansZone, boites, plat, rayon, fondateur, ville, false);
        }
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
        // La rivale du tuto prépare son terrain elle-même, avant son premier bâtiment
        if (ville != null && ville.getWorld() instanceof final ServerLevel level && actif(level.getServer())
              && !fr.kodistan.interregne.tutorial.Rivale.estRivale(level.getServer(), ville.getID()))
        {
            ATTENTES.add(new Attente(level.dimension(), ville.getID(), level.getServer().getTickCount()));
        }
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        if (ATTENTES.isEmpty() && CHANTIERS.isEmpty())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final long debut = System.nanoTime();
        final long tick = server.getTickCount();
        if (tick % 10 == 0)
        {
            attendre(server, tick);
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
                // Le terrassement de l'hôtel de ville d'abord : son sol donne la hauteur
                final IBuilding hotel = ville.getBuildingManager().getTownHall();
                final BlockPos p = hotel.getPosition();
                final boolean commence = hotel.getBuildingLevel() > 0 || ConstructionManager.siteAt(p) || tick - a.depuis() > DEPART;
                if (commence && !Terrassier.enCoursPres(level, p.getX(), p.getZ(), 48))
                {
                    it.remove();
                    if (actif(server))
                    {
                        lancer(level, ville);
                    }
                }
            }
            else if (tick - a.depuis() > ATTENTE)
            {
                it.remove();
                InterregneMod.LOGGER.info("Territoire de la ville {} non lissé : pas d'hôtel de ville au bout de 60 s", a.ville());
            }
        }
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

    /** La place nette de cette ville, mis en file (étalé sur les ticks). Null sans hôtel de ville. */
    @Nullable
    public static Chantier lancer(final ServerLevel level, final IColony ville)
    {
        final Zone zone = zone(level, ville);
        return zone == null ? null : lancer(level, zone);
    }

    /** Pareil, sur une zone que l'appelant a choisie. */
    public static Chantier lancer(final ServerLevel level, final Zone zone)
    {
        final Chantier c = new Chantier(level, zone, level.getServer().getTickCount());
        CHANTIERS.add(c);
        return c;
    }

    @Nullable
    public static Zone zone(final ServerLevel level, final IColony ville)
    {
        final IBuilding hotel = ville.getBuildingManager().getTownHall();
        if (hotel == null)
        {
            return null;
        }
        final List<BoundingBox> boites = boites(ville);
        final var coins = hotel.getCorners();
        final BoundingBox b = BoundingBox.fromCorners(coins.getA(), coins.getB());
        final int cx = (b.minX() + b.maxX()) / 2;
        final int cz = (b.minZ() + b.maxZ()) / 2;
        final int r = Walls.COLONY_RADIUS;
        final int ccx = cx >> 4;
        final int ccz = cz >> 4;
        return new Zone(cx, cz, hauteur(level, b, hotel.getPosition().getY() - 1), (ccx - r) << 4, (ccz - r) << 4, ((ccx + r) << 4) + 15,
          ((ccz + r) << 4) + 15, (x, z) -> ville.isCoordInColony(level, new BlockPos((x << 4) + 8, 0, (z << 4) + 8)), boites,
          Config.TERRA_TERRITOIRE_PLAT.get(), Config.TERRA_TERRITOIRE_RAYON.get(), ville.getPermissions().getOwner(), ville.getID());
    }

    /** La hauteur la plus fréquente du sol juste autour de cette emprise : celle que son terrassement vient de poser. */
    private static int hauteur(final ServerLevel level, final BoundingBox b, final int defaut)
    {
        final java.util.Map<Integer, Integer> compte = new java.util.TreeMap<>();
        for (int x = b.minX() - 1; x <= b.maxX() + 1; x++)
        {
            for (int z = b.minZ() - 1; z <= b.maxZ() + 1; z++)
            {
                if (x < b.minX() || x > b.maxX() || z < b.minZ() || z > b.maxZ())
                {
                    final Terrain.Probe p = Terrain.probe(level, x, z);
                    if (p.loaded() && !p.blocked() && !p.water())
                    {
                        compte.merge(p.ground(), 1, Integer::sum);
                    }
                }
            }
        }
        return compte.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(defaut);
    }

    private static List<BoundingBox> boites(final IColony ville)
    {
        final List<BoundingBox> boites = new ArrayList<>();
        for (final IBuilding b : ville.getBuildingManager().getBuildings().values())
        {
            boites.add(BoundingBox.fromCorners(b.getCorners().getA(), b.getCorners().getB()));
        }
        return boites;
    }

    /** Vrai tant que la place nette de cette ville n'a pas commencé : le talus de l'hôtel de ville est alors son affaire. */
    public static boolean attendue(final ServerLevel level, final int ville)
    {
        return actif(level.getServer()) && ATTENTES.stream().anyMatch(a -> a.ville() == ville && a.dimension() == level.dimension());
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
        return !ATTENTES.isEmpty() || !CHANTIERS.isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le chantier

    private enum Phase
    {
        LIRE, CALCUL, LISTES, ECRIRE, BALAYER, FINI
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
        private final Lissage.Grille grille;
        private final int[] sol;
        private final boolean[] arbre;
        /** Du vide juste sous le sol. */
        private final boolean[] creuse;
        /** Colonne qu'on peut écrire : chunk à la ville, hors des bâtiments. */
        private final boolean[] libre;
        private int[] cible;
        @Nullable
        private CompletableFuture<int[]> calcul;
        /** Mené d'un coup par {@link #finir}. */
        private boolean enchaine;
        @Nullable
        private boolean[] lacs;
        private final List<Tuile> tuiles = new ArrayList<>();
        private final Deque<Tuile> file = new ArrayDeque<>();
        private Phase phase = Phase.LIRE;
        @Nullable
        private Terrassier.Travail travail;

        // Bilan
        private final long debut;
        private long fin = -1;
        private long maxNanos;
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
        private int balayes;
        private int dejaBalayes;
        /** Le premier bloc dur vu d'en haut : le sol, ou la plus haute racine d'un palétuvier. */
        private final int[] pied;
        /** Colonnes dont les racines partent avec le palétuvier. */
        private final boolean[] racine;
        /** Le bas de ce qui est bâti au-dessus du sol d'un marais ; 0 ailleurs. */
        private final int[] dessous;
        private final boolean[] pilotis;
        private int passeBalai;
        /** Plus un arbre à abattre : le sol peut bouger. */
        private boolean abattu;
        private int rangee;
        private boolean prevenu;
        private int abattus;
        private int gardes;
        private int verdis;

        private Chantier(final ServerLevel level, final Zone zone, final long debut)
        {
            this.level = level;
            this.zone = zone;
            this.debut = debut;
            largeur = zone.maxX() - zone.minX() + 1;
            profondeur = zone.maxZ() - zone.minZ() + 1;
            final int n = largeur * profondeur;
            grille = new Lissage.Grille(largeur, profondeur);
            sol = grille.sol();
            arbre = new boolean[n];
            creuse = new boolean[n];
            pied = new int[n];
            racine = new boolean[n];
            dessous = new int[n];
            pilotis = new boolean[n];
            libre = new boolean[n];
            for (int cx = zone.minX() >> 4; cx <= zone.maxX() >> 4; cx++)
            {
                for (int cz = zone.minZ() >> 4; cz <= zone.maxZ() >> 4; cz++)
                {
                    final Tuile t = new Tuile(cx, cz, Math.max(cx << 4, zone.minX()) - zone.minX(), Math.max(cz << 4, zone.minZ()) - zone.minZ(),
                      Math.min((cx << 4) + 15, zone.maxX()) - zone.minX(), Math.min((cz << 4) + 15, zone.maxZ()) - zone.minZ());
                    t.dansZone = zone.dansZone().test(cx, cz);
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
                        bassins();
                        pilotis();
                        phase = Phase.CALCUL;
                    }
                }
                case CALCUL ->
                {
                    // Noyau pur : 45 ms qui n'ont rien à faire dans un tick
                    if (calcul == null)
                    {
                        calcul = CompletableFuture.supplyAsync(
                          () -> Lissage.cibles(grille, zone.cx() - zone.minX(), zone.cz() - zone.minZ(), zone.hauteur(), zone.plat(), zone.rayon()), Util.backgroundExecutor());
                    }
                    if (arret || enchaine || calcul.isDone())
                    {
                        cible = calcul.join();
                        phase = Phase.LISTES;
                    }
                }
                case LISTES ->
                {
                    listes();
                    phase = Phase.ECRIRE;
                }
                case ECRIRE ->
                {
                    ecrire(tick, arret);
                    if (travail == null && file.isEmpty())
                    {
                        if (!abattu)
                        {
                            abattu = true;
                            deraciner();
                            sousLesPilotis();
                            aEcrire();
                            break;
                        }
                        phase = Phase.BALAYER;
                        aBalayer();
                    }
                }
                case BALAYER ->
                {
                    do
                    {
                        final Tuile t = file.peek();
                        if (t != null && level.hasChunk(t.cx, t.cz))
                        {
                            balayer(t, t.z0 + rangee, Math.min(t.z1, t.z0 + rangee + RANGEES - 1));
                        }
                        rangee += RANGEES;
                        if (t == null || t.z0 + rangee > t.z1 || !level.hasChunk(t.cx, t.cz))
                        {
                            file.poll();
                            rangee = 0;
                        }
                    }
                    while (arret && !file.isEmpty());
                    // Deux fois au moins, puis tant qu'il part quelque chose : une feuille ou un bois ôté lâche ce qu'il tenait
                    // dans une colonne déjà vue
                    if (file.isEmpty() && (++passeBalai < 2 || balayes > dejaBalayes && passeBalai < PASSES_MAX))
                    {
                        dejaBalayes = balayes;
                        aBalayer();
                    }
                    if (file.isEmpty())
                    {
                        phase = Phase.FINI;
                        fin = tick;
                        prevenir();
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
            enchaine = true;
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
                    if (col.a(Sol.INCONNU))
                    {
                        fixer(i);
                        continue;
                    }
                    sol[i] = col.sol();
                    pied[i] = col.sol();
                    grille.lit()[i] = col.lit();
                    grille.eau()[i] = col.a(Sol.EAU) || col.a(Sol.LAVE);
                    grille.marais()[i] = col.a(Sol.EAU) && (zone.asseche() || col.sol() - col.lit() <= FLAQUE && marais(pos.set(x, col.sol(), z)));
                    arbre[i] = col.a(Sol.ARBRE);
                    libre[i] = t.dansZone && !col.a(Sol.INTOUCHABLE) && !col.a(Sol.BATI) && !dansBoite(zone.boites(), x, z, 1);
                    grille.fixe()[i] = !libre[i];
                    if (dansBoite(zone.boites(), x, z, 1))
                    {
                        // Le toit de l'hôtel de ville n'est pas le terrain
                        sol[i] = zone.hauteur();
                        grille.eau()[i] = false;
                    }
                    else if (col.a(Sol.BATI))
                    {
                        sol[i] = Terrain.through(level, x, z, null).ground();
                        // Rien de naturel dessous (un pont, une île bâtie) : le sol n'a pas à la rejoindre
                        grille.construit()[i] = sol[i] > level.getMinBuildHeight() && !level.getBlockState(pos.set(x, sol[i], z)).isAir();
                        if (grille.construit()[i] && marais(pos))
                        {
                            dessous[i] = dessous(x, z, sol[i]);
                        }
                    }
                    if (libre[i] && !Lissage.arbreGarde(x, z, zone.cx(), zone.cz(), zone.rayon()))
                    {
                        sousLesRacines(i, x, z);
                    }
                    for (int d = 1; libre[i] && d <= GROTTE; d++)
                    {
                        creuse[i] |= level.getBlockState(pos.set(x, sol[i] - d, z)).isAir();
                    }
                }
            }
        }

        private boolean marais(final BlockPos pos)
        {
            final var biome = level.getBiome(pos);
            return biome.is(net.minecraft.world.level.biome.Biomes.SWAMP) || biome.is(net.minecraft.world.level.biome.Biomes.MANGROVE_SWAMP);
        }

        /**
         * Des racines de palétuvier ne sont pas du sol : changées en terre avec le reste, elles laissaient dans l'eau des piliers
         * coiffés d'herbe (contre-visite 4). Le sol est dessous, ou la surface de l'eau où elles trempent.
         */
        private void sousLesRacines(final int i, final int x, final int z)
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, pied[i], z);
            int eau = Integer.MIN_VALUE;
            int y = pied[i];
            for (; y > level.getMinBuildHeight(); y--)
            {
                final var s = level.getBlockState(pos.setY(y));
                if (eau == Integer.MIN_VALUE && s.getFluidState().is(net.minecraft.tags.FluidTags.WATER))
                {
                    eau = y;
                }
                if (!s.is(Blocks.MANGROVE_ROOTS) && s.getFluidState().isEmpty() && !Terrain.clearable(level, pos, s))
                {
                    break;
                }
            }
            if (!level.getBlockState(pos.setY(pied[i])).is(Blocks.MANGROVE_ROOTS) || !Terrain.natural(level.getBlockState(pos.setY(y))))
            {
                return;
            }
            racine[i] = true;
            grille.lit()[i] = y;
            grille.eau()[i] = eau != Integer.MIN_VALUE;
            grille.marais()[i] = grille.eau()[i] && (zone.asseche() || eau - y <= FLAQUE && marais(pos.setY(eau)));
            sol[i] = Math.max(y, eau);
        }

        /** La hauteur du premier bloc bâti au-dessus du sol. */
        private int dessous(final int x, final int z, final int depuis)
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, depuis, z);
            for (int y = depuis + 1; y <= depuis + PILOTIS; y++)
            {
                final var s = level.getBlockState(pos.setY(y));
                if (s.getFluidState().isEmpty() && !Terrain.clearable(level, pos, s))
                {
                    return y;
                }
            }
            return 0;
        }

        /**
         * Une cabane de marais sur ses pilotis : le sol rejoint son plancher, pas le fond du marais. Tout autour remblayé, elle
         * restait dans une cuvette sèche de cinq blocs (contre-visite 6).
         */
        private void pilotis()
        {
            final boolean[] vue = new boolean[dessous.length];
            for (int depart = 0; depart < dessous.length; depart++)
            {
                if (dessous[depart] == 0 || vue[depart])
                {
                    continue;
                }
                final List<Integer> bati = new ArrayList<>(List.of(depart));
                vue[depart] = true;
                final List<Integer> enLAir = new ArrayList<>();
                for (int k = 0; k < bati.size(); k++)
                {
                    final int i = bati.get(k);
                    if (dessous[i] > sol[i] + 1)
                    {
                        enLAir.add(dessous[i]);
                    }
                    final int x = i % largeur;
                    for (final int v : new int[] {x > 0 ? i - 1 : -1, x < largeur - 1 ? i + 1 : -1, i - largeur, i + largeur})
                    {
                        if (v >= 0 && v < dessous.length && dessous[v] != 0 && !vue[v])
                        {
                            vue[v] = true;
                            bati.add(v);
                        }
                    }
                }
                if (enLAir.size() * 4 >= bati.size() * 3)
                {
                    // Un poteau qui flotte est plus bas que le plancher, le bord du toit plus haut
                    enLAir.sort(null);
                    final int plancher = enLAir.get(enLAir.size() / 4);
                    for (final int i : bati)
                    {
                        pilotis[i] = true;
                        sol[i] = Math.max(sol[i], plancher - 1);
                    }
                }
            }
        }

        /** L'eau d'une fontaine ou d'un potager est à la construction qui l'entoure : comblée, le potager séchait (contre-visite 7). */
        private void bassins()
        {
            final boolean[] vue = new boolean[sol.length];
            for (int depart = 0; depart < sol.length; depart++)
            {
                if (!grille.eau()[depart] || vue[depart])
                {
                    continue;
                }
                final List<Integer> eau = new ArrayList<>(List.of(depart));
                vue[depart] = true;
                int bord = 0;
                int bati = 0;
                for (int k = 0; k < eau.size(); k++)
                {
                    final int i = eau.get(k);
                    final int x = i % largeur;
                    for (final int v : new int[] {x > 0 ? i - 1 : -1, x < largeur - 1 ? i + 1 : -1, i - largeur, i + largeur})
                    {
                        if (v < 0 || v >= sol.length)
                        {
                            continue;
                        }
                        if (!grille.eau()[v])
                        {
                            bord++;
                            bati += grille.construit()[v] ? 1 : 0;
                        }
                        else if (!vue[v])
                        {
                            vue[v] = true;
                            eau.add(v);
                        }
                    }
                }
                if (eau.size() <= BASSIN && bati * 2 >= bord)
                {
                    for (final int i : eau)
                    {
                        grille.eau()[i] = false;
                        grille.marais()[i] = false;
                        grille.construit()[i] = true;
                        grille.fixe()[i] = true;
                        libre[i] = false;
                    }
                }
            }
        }

        private void sousLesPilotis()
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < pilotis.length; i++)
            {
                final int x = zone.minX() + i % largeur;
                final int z = zone.minZ() + i / largeur;
                if (!pilotis[i] || !level.hasChunk(x >> 4, z >> 4))
                {
                    continue;
                }
                for (int y = sol[i]; y > level.getMinBuildHeight(); y--)
                {
                    final var s = level.getBlockState(pos.set(x, y, z));
                    if (Terrain.natural(s) && !Terrain.clearable(level, pos, s) && s.getFluidState().isEmpty())
                    {
                        break;
                    }
                    if (Terrain.clearable(level, pos, s) || !s.getFluidState().isEmpty())
                    {
                        level.setBlock(pos, (y == sol[i] && level.getBlockState(pos.above()).isAir() ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(),
                          Terrassier.DRAPEAUX);
                    }
                }
            }
        }

        /** Les racines des palétuviers abattus partent, l'eau reprend sa place. */
        private void deraciner()
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int i = 0; i < racine.length; i++)
            {
                final int x = zone.minX() + i % largeur;
                final int z = zone.minZ() + i / largeur;
                if (!racine[i] || !level.hasChunk(x >> 4, z >> 4) || Terrassier.occupe(level, x, z))
                {
                    continue;
                }
                if (level.getBlockState(pos.set(x, pied[i] + 1, z)).is(Blocks.MOSS_CARPET))
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Terrassier.DRAPEAUX);
                }
                for (int y = pied[i]; y > grille.lit()[i]; y--)
                {
                    if (level.getBlockState(pos.setY(y)).is(Blocks.MANGROVE_ROOTS))
                    {
                        level.setBlock(pos, (grille.eau()[i] && y <= sol[i] ? Blocks.WATER : Blocks.AIR).defaultBlockState(), Terrassier.DRAPEAUX);
                    }
                }
            }
        }

        private void fixer(final int i)
        {
            sol[i] = zone.hauteur();
            grille.fixe()[i] = true;
            libre[i] = false;
        }

        private void inconnue(final Tuile t)
        {
            for (int z = t.z0; z <= t.z1; z++)
            {
                for (int x = t.x0; x <= t.x1; x++)
                {
                    fixer(x + largeur * z);
                    lues++;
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
                    final int ax = zone.minX() + x;
                    final int az = zone.minZ() + z;
                    if (arbre[i])
                    {
                        if (!tuile(x, z).dansZone || dansBoite(zone.boites(), ax, az, 0)
                              || Lissage.arbreGarde(ax, az, zone.cx(), zone.cz(), zone.rayon()) && cible[i] == sol[i])
                        {
                            gardes++;
                        }
                        else
                        {
                            abattus++;
                            tuile(x, z).arbres.add(new Sol.Cible(ax, az, pied[i], pied[i], Sol.Nature.TALUS, true));
                        }
                    }
                    if (!libre[i])
                    {
                        fixes++;
                        cible[i] = sol[i];
                        continue;
                    }
                    final boolean plat = Math.hypot(ax - zone.cx(), az - zone.cz()) <= zone.plat();
                    if (cible[i] == sol[i] && !(plat && creuse[i]) && !(grille.eau()[i] && !lac(i)))
                    {
                        continue;
                    }
                    modifiees++;
                    montees += cible[i] > sol[i] ? 1 : 0;
                    descendues += cible[i] < sol[i] ? 1 : 0;
                    ecartMax = Math.max(ecartMax, Math.abs(cible[i] - sol[i]));
                    tuile(x, z).cibles.add(new Sol.Cible(ax, az, sol[i], cible[i], plat ? Sol.Nature.PLATEFORME : Sol.Nature.TALUS, false));
                }
            }
            aEcrire();
        }

        /**
         * Toute la forêt d'abord, puis le sol : le remblai d'un chunk touchait les branches d'un arbre du chunk voisin pas
         * encore abattu, elles passaient pour un arbre à part, et sa cime restait sortie de terre.
         */
        private void aEcrire()
        {
            spirale(t -> t.dansZone && !t.inconnue && !(abattu ? t.cibles : t.arbres).isEmpty());
        }

        private boolean lac(final int i)
        {
            if (lacs == null)
            {
                lacs = Lissage.lacs(grille, zone.cx() - zone.minX(), zone.cz() - zone.minZ(), zone.hauteur(), zone.plat());
            }
            return lacs[i];
        }

        /** Remet ces tuiles en file, du chunk du centre vers l'extérieur. */
        private void spirale(final java.util.function.Predicate<Tuile> voulue)
        {
            final int ccx = zone.cx() >> 4;
            final int ccz = zone.cz() >> 4;
            file.clear();
            tuiles.stream()
              .filter(voulue)
              .sorted(Comparator.<Tuile>comparingInt(t -> Math.max(Math.abs(t.cx - ccx), Math.abs(t.cz - ccz)))
                        .thenComparingDouble(t -> Math.atan2(t.cz - ccz, t.cx - ccx)))
              .forEach(file::add);
        }

        private void aBalayer()
        {
            spirale(t -> t.dansZone && !t.inconnue);
        }

        /** Retire ce qui flotte au-dessus du sol : feuilles sans tronc, lianes et neige que rien ne tient, bois sans pied. */
        private void balayer(final Tuile t, final int de, final int a)
        {
            final Terrassier.Verdure verdure = new Terrassier.Verdure(level);
            for (int z = zone.minZ() + de; z <= zone.minZ() + a; z++)
            {
                for (int x = zone.minX() + t.x0; x <= zone.minX() + t.x1; x++)
                {
                    if (dansBoite(zone.boites(), x, z, 1))
                    {
                        delester(x, z);
                        if (passeBalai > 0 && level.getBlockState(new BlockPos(x, zone.hauteur(), z)).is(Blocks.MANGROVE_ROOTS))
                        {
                            verdure.racines(x, zone.hauteur(), z);
                        }
                        // La terrasse de l'hôtel de ville dessinait un rectangle vert dans la neige
                        final BlockPos dessus = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
                        if (passeBalai > 0 && level.getBlockState(dessus.below()).is(Blocks.GRASS_BLOCK))
                        {
                            enneiger(x, z);
                        }
                        continue;
                    }
                    final int sommet = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                    final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, sommet, z);
                    for (int y = sommet; y > sommet - BALAYAGE && y > level.getMinBuildHeight(); y--)
                    {
                        pos.setY(y);
                        final var etat = level.getBlockState(pos);
                        if (etat.isAir())
                        {
                            continue;
                        }
                        if (Terrain.natural(etat) || !etat.getFluidState().isEmpty())
                        {
                            break;
                        }
                        // Un bambou n'a ni tronc ni feuille : il restait seul, haut comme un arbre, au milieu de la place nette
                        if (etat.is(Blocks.LILY_PAD) && level.getFluidState(pos.below()).isEmpty()
                              || etat.is(Blocks.BAMBOO) && !Lissage.arbreGarde(x, z, zone.cx(), zone.cz(), zone.rayon())
                              // Un tronc que l'abattage d'à côté a laissé sans feuilles ne se reconnaît plus comme un arbre
                              || etat.is(net.minecraft.tags.BlockTags.LOGS) && arbre[x - zone.minX() + largeur * (z - zone.minZ())]
                                   && !Lissage.arbreGarde(x, z, zone.cx(), zone.cz(), zone.rayon())
                              || Foret.flotte(level, pos.immutable(), p -> dansBoite(zone.boites(), p.getX(), p.getZ(), 0)))
                        {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Terrassier.DRAPEAUX);
                            balayes++;
                        }
                    }
                    final int i = x - zone.minX() + largeur * (z - zone.minZ());
                    if (passeBalai > 0 && libre[i])
                    {
                        if (!grille.eau()[i] || !lac(i))
                        {
                            verdis += verdure.racines(x, cible[i], z) || verdure.poser(x, cible[i], z) ? 1 : 0;
                        }
                        enneiger(x, z);
                    }
                }
            }
        }

        /** Au-dessus de l'hôtel de ville, le feuillage que son arbre ne tient plus ; autour, dans son emprise, les bambous. */
        private void delester(final int x, final int z)
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > zone.hauteur(); y--)
            {
                final var etat = level.getBlockState(pos.setY(y));
                if (etat.isAir())
                {
                    continue;
                }
                // Un bambou au pied du mur, dans l'emprise du plan : ni le chantier ni l'abattage ne le retiraient
                if (etat.is(Blocks.BAMBOO) || etat.is(Blocks.LILY_PAD) && level.getFluidState(pos.below()).isEmpty())
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Terrassier.DRAPEAUX);
                    balayes++;
                    continue;
                }
                if (!Foret.feuille(etat) && !etat.is(Blocks.VINE) && !etat.is(Blocks.MANGROVE_PROPAGULE))
                {
                    return;
                }
                if (Foret.flotte(level, pos.immutable(), p -> dansBoite(zone.boites(), p.getX(), p.getZ(), 0)))
                {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Terrassier.DRAPEAUX);
                    balayes++;
                }
            }
        }

        /** Là où le biome a de la neige au sol, l'ombre des arbres abattus n'en avait pas : un damier d'herbe et de neige. */
        private void enneiger(final int x, final int z)
        {
            final BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
            if (!level.getBlockState(p).isAir() || !level.getBiome(p).value().shouldSnow(level, p))
            {
                return;
            }
            level.setBlock(p, Blocks.SNOW.defaultBlockState(), Terrassier.DRAPEAUX);
            final var sol = level.getBlockState(p.below());
            if (sol.hasProperty(SnowyDirtBlock.SNOWY))
            {
                level.setBlock(p.below(), sol.setValue(SnowyDirtBlock.SNOWY, true), Terrassier.DRAPEAUX);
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
                    final List<Sol.Cible> tout = new ArrayList<>(abattu ? t.cibles : t.arbres);
                    // Un bâtiment posé depuis le calcul a fait son propre sol
                    final IColony ville = IColonyManager.getInstance().getColonyByWorld(zone.ville(), level);
                    final List<BoundingBox> depuis = ville == null ? zone.boites() : boites(ville);
                    tout.removeIf(c -> dansBoite(depuis, c.x(), c.z(), 1) && !dansBoite(zone.boites(), c.x(), c.z(), 1)
                                         || Terrassier.occupe(level, c.x(), c.z()));
                    travail = new Terrassier.Travail(level, tout, zone.hauteur(), -1, null);
                }
                final int avant = travail.ecrits();
                budget -= travail.pousser(budget);
                blocs += travail.ecrits() - avant;
                if (!travail.fini())
                {
                    return;
                }
                travail = null;
            }
        }

        private void prevenir()
        {
            if (zone.fondateur() == null || abandonnes > 0)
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

        /**
         * À {@code marge} colonnes de l'emprise ou moins, comptées pas à pas : le coin n'en est pas. Personne ne remplissait
         * celui de l'hôtel de ville, il restait un puits de 34 blocs.
         */
        private boolean dansBoite(final List<BoundingBox> boites, final int x, final int z, final int marge)
        {
            for (final BoundingBox b : boites)
            {
                final int dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX()));
                final int dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
                if (dx + dz <= marge)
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

        public int abattus()
        {
            return abattus;
        }

        public int balayes()
        {
            return balayes;
        }

        public int abandonnes()
        {
            return abandonnes;
        }

        public boolean prevenu()
        {
            return prevenu;
        }

        public long duree()
        {
            return (fin < 0 ? level.getServer().getTickCount() : fin) - debut;
        }

        public double maxMs()
        {
            return maxNanos / 1e6;
        }

        public String ligne()
        {
            return String.format(Locale.ROOT,
              "ville %d, sol visé %d, colonnes lues %d, fixes %d, modifiées %d (montées %d, descendues %d, écart max %d), blocs %d, pieds d'arbre abattus %d "
                + "gardés %d, blocs flottants balayés %d, colonnes de pierre nue remises en herbe %d, chunks abandonnés %d, durée %d ticks, %d ticks > 50 ms, pire chunk lu %.1f ms en %s, max %.2f ms par tick "
                + "(lire %.1f, calcul %.1f, listes %.1f, écrire %.1f, balayer %.1f), fondateur prévenu %s",
              zone.ville(), zone.hauteur(), lues, fixes, modifiees, montees, descendues, ecartMax, blocs, abattus, gardes, balayes, verdis, abandonnes, duree(), lents,
              pireLecture / 1e6, pireTuile, maxMs(), maxParPhase[0] / 1e6, maxParPhase[1] / 1e6, maxParPhase[2] / 1e6, maxParPhase[3] / 1e6, maxParPhase[4] / 1e6,
              prevenu ? "oui" : "non");
        }
    }
}
