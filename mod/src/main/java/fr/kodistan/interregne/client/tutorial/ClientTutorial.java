package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.music.CityZone;
import net.minecraft.world.level.levelgen.Heightmap;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.RivaleSyncPayload;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client's copy of where the player and his town stand in the tutorial, as the server last said
 * ({@link TutorialSyncPayload}). The server decides what is done; this derives what to show through the pure rules of
 * {@link Parcours}, and sends what the player did (a window opened, a tip seen, skip, resume, replay, end read).
 * <p>
 * {@link #setSuspended} hides everything for the test tools (UiShot, RouteShot, PlayDriver, ShaderBench), whose captures and
 * measures a tutorial bubble would spoil.
 */
public final class ClientTutorial
{
    /** An action not acknowledged by the server is sent again after this long, never every frame. */
    private static final long RESEND_MS = 5000;

    @Nullable
    private static TutorialSyncPayload state;
    private static boolean suspended;
    /** Keys sent and not yet acknowledged, with when: "ouvrir:warehouse", "vu:catalogue", "fin". */
    private static final Map<String, Long> sent = new HashMap<>();
    /** Tips seen here and not yet in the server's state: they must not show again meanwhile. */
    private static final Set<String> seenLocally = new HashSet<>();

    private ClientTutorial()
    {
    }

    // --- State ---

    /**
     * The server's state arrived (also called by test tools to force one).
     */
    public static void apply(@Nullable final TutorialSyncPayload payload)
    {
        state = payload;
        if (payload != null)
        {
            sent.keySet().removeIf(key -> key.startsWith("ouvrir:") && payload.ouverts().contains(key.substring(7))
              || key.startsWith("vu:") && payload.vus().contains(key.substring(3))
              || key.equals("fin") && payload.actions().contains(Parcours.LUE));
            seenLocally.removeAll(payload.vus());
        }
    }

    @Nullable
    public static TutorialSyncPayload state()
    {
        return state;
    }

    public static void setSuspended(final boolean value)
    {
        suspended = value;
    }

    public static boolean suspended()
    {
        return suspended;
    }

    /**
     * Whether anything of the tutorial shows: a state from the server, the tutorial on, not skipped, not suspended.
     */
    public static boolean actif()
    {
        return state != null && state.actif() && !state.passe() && !suspended;
    }

    /**
     * The tutorial shows and still guides: not finished, and its end card « Et maintenant ? » not reached yet. From that
     * card on, the build mode is the usual one again (the neighbours' maximum-level ghosts come back, the card says so).
     */
    public static boolean guide()
    {
        if (!actif() || state.fini())
        {
            return false;
        }
        final Parcours.Objectif fin = Parcours.byId(Parcours.FIN);
        final Parcours.Etat etat = etat();
        return fin == null || !Parcours.ouvert(fin, etat) && !Parcours.fait(fin, etat);
    }

    /**
     * Acts 1 and 2: the tutorial shows and the town is not at level 2 yet. Nothing else should pull the player off that
     * goal (the level-up's chat line).
     */
    public static boolean versLeNiveau2()
    {
        if (!actif())
        {
            return false;
        }
        final Parcours.Objectif niveau2 = Parcours.byId(Parcours.NIVEAU2);
        return niveau2 == null || !Parcours.fait(niveau2, etat());
    }

    /**
     * The pure state the rules read; empty before the server's first word.
     */
    public static Parcours.Etat etat()
    {
        return state == null ? Parcours.Etat.VIDE : state.etat();
    }

    /**
     * The objective the card details, or null (nothing open, or no state).
     */
    @Nullable
    public static Parcours.Objectif suivi()
    {
        if (state == null)
        {
            return null;
        }
        final boolean pret = niveau2Pret();
        if (state != suiviDe || pret != suiviPret)
        {
            suivi = Parcours.suivi(etat(), state.suivi(), pret);
            tache = Parcours.tache(suivi, etat());
            suiviDe = state;
            suiviPret = pret;
        }
        return suivi;
    }

    /** What {@link #suivi} and {@link #tache} said of this state: asked some twenty times a frame, they went through the whole course each time. */
    @Nullable
    private static Object suiviDe;
    private static boolean suiviPret;
    @Nullable
    private static Parcours.Objectif suivi;
    @Nullable
    private static Parcours.Tache tache;

    private static long pretLu;
    private static boolean pret;

    /**
     * Whether the town hall's level 2 can be bought now ({@link CarteHud#peutAmeliorer}), read at most every 250 ms: the
     * followed objective is asked several times a frame.
     */
    private static boolean niveau2Pret()
    {
        final long now = net.minecraft.Util.getMillis();
        if (now - pretLu >= 250 || now < pretLu)
        {
            pretLu = now;
            pret = actif() && CarteHud.peutAmeliorer();
        }
        return pret;
    }

    /**
     * The first task not done of the followed objective, or null.
     */
    @Nullable
    public static Parcours.Tache tache()
    {
        return suivi() == null ? null : tache;
    }

    public static List<Parcours.Objectif> ouverts()
    {
        return state == null ? List.of() : Parcours.ouverts(etat());
    }

    /**
     * Building types the open objectives ask and the town has not placed in the number wanted: the catalogue's stars. Empty
     * while the tutorial does not show.
     */
    public static Set<String> demandes()
    {
        return actif() ? Parcours.demandes(etat()) : Set.of();
    }

    /**
     * Whether a site of this building to this level is sped up for the player's town: every duration the client shows goes
     * through {@code TutorialSpeed.apply(base, this)}. Skipping the tutorial does not change the town's speed.
     */
    public static boolean isAccelerated(final String building, final int level)
    {
        return state != null && state.actif() && Parcours.isAccelerated(etat(), building, level);
    }

    /**
     * Same, for a decoration: the course's first one.
     */
    public static boolean decorationAcceleree()
    {
        return state != null && state.actif() && !etat().payes().contains(Parcours.DECORATION);
    }

    /**
     * How many buildings of this type the town has placed, sites not finished included.
     */
    public static int placed(@Nullable final String type)
    {
        if (type == null)
        {
            return 0;
        }
        final IColonyView colony = colony();
        if (colony == null)
        {
            return etat().poses(type);
        }
        int count = 0;
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null && type.equals(view.getBuildingType().getRegistryName().getPath()))
            {
                count++;
            }
        }
        return count;
    }

    /**
     * The building types the followed objective still asks: the catalogue's full stars, the others of {@link #demandes()}
     * get a pale one.
     */
    /**
     * The building the followed task opens, harvests, recruits in or upgrades: the catalogue stars its card and offers
     * « Ouvrir ». Null while « diriger » teaches the right click on the town hall.
     */
    @Nullable
    public static String aOuvrir()
    {
        final Parcours.Objectif objectif = suivi();
        if (!actif() || objectif == null || objectif.id().equals(Parcours.DIRIGER))
        {
            return null;
        }
        return GesteHud.cibleType();
    }

    public static Set<String> demandesSuivies()
    {
        return actif() ? Parcours.demandes(etat(), suivi()) : Set.of();
    }

    /**
     * Whether the catalogue opens with nothing selected: the tutorial shows and an open objective still asks a building.
     * Read at each opening by {@code CatalogueScreen}.
     */
    public static boolean freshCatalogue()
    {
        return actif() && !demandes().isEmpty();
    }

    /**
     * Whether this tip was already seen (by the server's state, or just now here).
     */
    public static boolean vu(final String idConseil)
    {
        return state != null && state.vus().contains(idConseil) || seenLocally.contains(idConseil);
    }

    /**
     * This tip is done or closed: it never shows again for this player.
     */
    public static void marquerVu(final String idConseil)
    {
        if (!vu(idConseil))
        {
            seenLocally.add(idConseil);
            sendOnce("vu:" + idConseil, TutorialActionPayload.seen(idConseil));
        }
    }

    /**
     * Where the crate missing for level 2 comes from during the course, for the town hall's price (three players clicked the
     * red line to know); null once its objective is paid or without the tutorial.
     */
    @Nullable
    public static String sourceDeCaisse(final String nom)
    {
        if (!actif())
        {
            return null;
        }
        final Set<String> payes = etat().payes();
        if (nom.contains("bois") && !payes.contains(Parcours.LOGER))
        {
            return "→ loge tes habitants";
        }
        if (nom.contains("pierre") && !payes.contains(Parcours.NOURRIR))
        {
            return "→ nourris tes habitants";
        }
        // Won already, but the town has nowhere to put it yet
        final IBuildingView entrepot = building("warehouse");
        return state.caisses() > 0 && (entrepot == null || entrepot.getBuildingLevel() == 0) ? "→ bâtis l'entrepôt" : null;
    }

    /**
     * The town was founded: the player has a reference town.
     */
    public static boolean villeFondee()
    {
        return state != null && !state.colonyKey().isEmpty();
    }

    /** The crate the player's town produces, or null while it has no region. */
    @Nullable
    public static fr.kodistan.interregne.region.Crate region()
    {
        return state == null || state.region().isEmpty() ? null : fr.kodistan.interregne.region.Crate.byId(state.region());
    }

    public static String nomVille()
    {
        if (state != null && !state.nomVille().isEmpty())
        {
            return state.nomVille();
        }
        final IColonyView colony = colony();
        return colony == null ? "" : colony.getName();
    }

    // --- The player's town, as the client sees it ---

    /**
     * The player's reference town (the server chose it), from its view, or null without one or before it loaded.
     */
    @Nullable
    public static IColonyView colony()
    {
        if (state == null || state.colonyKey().isEmpty())
        {
            return null;
        }
        final int bar = state.colonyKey().lastIndexOf('|');
        if (bar <= 0)
        {
            return null;
        }
        try
        {
            final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(state.colonyKey().substring(0, bar)));
            final int id = Integer.parseInt(state.colonyKey().substring(bar + 1));
            return IColonyManager.getInstance().getColonyView(id, dimension);
        }
        catch (final RuntimeException e)
        {
            return null;
        }
    }

    /**
     * The town's building of this type ({@code "warehouse"}), the most advanced one if there are several, or null.
     */
    @Nullable
    public static IBuildingView building(final String type)
    {
        final IColonyView colony = colony();
        if (colony == null)
        {
            return null;
        }
        IBuildingView best = null;
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null && type.equals(view.getBuildingType().getRegistryName().getPath())
                  && (best == null || view.getBuildingLevel() > best.getBuildingLevel()))
            {
                best = view;
            }
        }
        return best;
    }

    @Nullable
    private static BlockPos ameliorable;

    /**
     * The building of this type to upgrade to this level: the nearest one that is just below it, kept while it holds so
     * that the arrow does not jump from house to house as he walks.
     */
    @Nullable
    private static IBuildingView aAmeliorer(final String type, final int niveau)
    {
        final IColonyView colony = colony();
        final net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        IBuildingView best = null;
        if (colony == null || player == null)
        {
            return null;
        }
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() == null || !type.equals(view.getBuildingType().getRegistryName().getPath()) || view.getBuildingLevel() != niveau - 1 || view.isBuilding())
            {
                continue;
            }
            if (view.getPosition().equals(ameliorable))
            {
                return view;
            }
            if (best == null || view.getPosition().distSqr(player.blockPosition()) < best.getPosition().distSqr(player.blockPosition()))
            {
                best = view;
            }
        }
        ameliorable = best == null ? null : best.getPosition();
        return best;
    }

    /**
     * Where the player must go in now (the world arrow): the building whose window the followed task opens, the building of
     * an action (Dépôt, Mine, Académie), the building to upgrade. Null for a task done from the catalogue, or nothing known.
     */
    /** Whether the player stands more than 120 blocks from his town hall (a building task has nothing to point at there). */
    static boolean loinDeChezSoi()
    {
        final IBuildingView hotel = building("townhall");
        final net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        return hotel != null && player != null && hotel.getPosition().distSqr(player.blockPosition()) > 120 * 120;
    }

    /**
     * What the arrow shows: {@link #cibleMonde}, or the gate to go through when the town's closed wall stands between (T5).
     * Null until the card told the task (T1).
     */
    @Nullable
    static BlockPos cibleFleche()
    {
        etapeRoute = null;
        boutRoute = null;
        passage = null;
        final BlockPos cible = CarteHud.annoncee() ? cibleMonde() : null;
        final Minecraft minecraft = Minecraft.getInstance();
        final IColonyView ville = cible == null ? null : colony();
        final fr.kodistan.interregne.network.WallSyncPayload mur = ville == null ? null : fr.kodistan.interregne.client.walls.ClientWalls.of(ville);
        if (mur == null || !mur.closed() || mur.level() < 1 || minecraft.player == null || minecraft.level == null)
        {
            return parLaRoute(cible);
        }
        final List<fr.kodistan.interregne.walls.WallTrace.Point> coins = fr.kodistan.interregne.walls.WallTrace.unflat(mur.points());
        final List<fr.kodistan.interregne.walls.WallTrace.Point> portes = fr.kodistan.interregne.walls.WallTrace.unflat(mur.gates());
        final fr.kodistan.interregne.walls.WallTrace.Point porte = PorteMuraille.porte(coins, portes, minecraft.player.getX(), minecraft.player.getZ(), cible.getX() + 0.5, cible.getZ() + 0.5);
        if (porte == null)
        {
            return parLaRoute(cible);
        }
        if (fr.kodistan.interregne.client.routes.RetourRoute.attendu())
        {
            for (final fr.kodistan.interregne.client.walls.ClientRoads.Ligne each : fr.kodistan.interregne.client.walls.ClientRoads.lignes())
            {
                final fr.kodistan.interregne.walls.WallTrace.Point[] retour = each.a() == ville.getID() || each.b() == ville.getID()
                  ? RouteGuide.versLaPorte(coins, portes, each.x(), each.z(), minecraft.player.getX(), minecraft.player.getZ()) : null;
                if (retour != null)
                {
                    boutRoute = auSeuil(retour[0].x(), retour[0].z());
                    etapeRoute = retour[1].equals(retour[0]) ? boutRoute : auSol(retour[1].x(), retour[1].z());
                    passage = etapeRoute;
                    return etapeRoute;
                }
            }
        }
        passage = auSeuil(porte.x(), porte.z());
        return passage;
    }

    /** The gate or the step of road the arrow shows: a point to walk to, not a building with a façade. */
    @Nullable
    private static BlockPos passage;

    static boolean estPassage(final BlockPos cible)
    {
        return cible.equals(passage);
    }

    /**
     * The ground just before a gate, on the player's side: in the passage itself, seen from the side, the arrow stood over the
     * tower. The wall runs on two of the four sides, the height map giving its top: the way through is on the low ones.
     */
    private static BlockPos auSeuil(final int x, final int z)
    {
        final net.minecraft.world.phys.Vec3 joueur = Minecraft.getInstance().player.position();
        final List<BlockPos> cotes = net.minecraft.core.Direction.Plane.HORIZONTAL.stream().map(d -> auSol(x + d.getStepX() * 6, z + d.getStepZ() * 6)).toList();
        final int bas = cotes.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        return cotes.stream().filter(c -> c.getY() <= bas + 2)
                 .min(java.util.Comparator.comparingDouble(c -> joueur.distanceToSqr(c.getX(), joueur.y, c.getZ()))).orElseThrow();
    }

    @Nullable
    private static BlockPos etapeRoute;
    /** On the way home, the gate this road leads to; null for a goal without a gate. */
    @Nullable
    private static BlockPos boutRoute;

    /** What the arrow leads to in the end: this goal itself, or the end of the road it follows. */
    static BlockPos but(final BlockPos cible)
    {
        return !surLaRoute(cible) ? cible : boutRoute != null ? boutRoute : cibleMonde();
    }

    /** Whether the arrow shows a step of the war road, not its goal. */
    static boolean surLaRoute(final BlockPos cible)
    {
        return cible.equals(etapeRoute);
    }

    /** To the rival's town, or home from it, the next steps of the road that leads there, once built: straight on, the arrow left it for the woods. */
    @Nullable
    private static BlockPos parLaRoute(@Nullable final BlockPos cible)
    {
        final IColonyView ville = colony();
        final net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        if (cible == null || ville == null || player == null
              || !fr.kodistan.interregne.client.tutorial.conseils.Cartes.RIVALE.equals(GesteHud.cibleType()) && !fr.kodistan.interregne.client.routes.RetourRoute.attendu())
        {
            return cible;
        }
        for (final fr.kodistan.interregne.client.walls.ClientRoads.Ligne each : fr.kodistan.interregne.client.walls.ClientRoads.lignes())
        {
            final int i = each.a() == ville.getID() || each.b() == ville.getID()
                            ? RouteGuide.etape(each.x(), each.z(), player.getX(), player.getZ(), cible.getX(), cible.getZ()) : -1;
            if (i >= 0)
            {
                etapeRoute = auSol(each.x()[i], each.z()[i]);
                passage = etapeRoute;
                return etapeRoute;
            }
        }
        return cible;
    }

    /** Whether the arrow's goal is the rival's messenger. */
    static boolean estMessager(final BlockPos cible)
    {
        return fr.kodistan.interregne.client.tutorial.conseils.Cartes.MESSAGER.equals(GesteHud.cibleType()) && cible.equals(cibleMonde());
    }

    private static BlockPos auSol(final int x, final int z)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return new BlockPos(x, charge(minecraft.level, x, z) ? minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)
                                 : minecraft.player.getBlockY(), z);
    }

    /**
     * Whether this column is really known to the client. {@code ClientLevel.hasChunk} always says yes, and a chunk that is
     * not there is flat at the world's bottom: the arrow pointed under the ground, at a « clear ground » nobody had seen (G3).
     */
    static boolean charge(final net.minecraft.client.multiplayer.ClientLevel level, final int x, final int z)
    {
        return level.getChunkSource().hasChunk(x >> 4, z >> 4);
    }

    private static long     reliefLu;
    private static BlockPos reliefCible;
    private static boolean  enfonce;

    /** Whether he stands at the bottom of a ravine or in a cave, this goal far above ({@link Relief}). */
    static boolean enfonce(final BlockPos cible)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null)
        {
            return false;
        }
        final long now = net.minecraft.Util.getMillis();
        if (now - reliefLu >= 500 || !cible.equals(reliefCible))
        {
            reliefLu = now;
            reliefCible = cible;
            final BlockPos ici = minecraft.player.blockPosition();
            final int[] autour = new int[8];
            for (int i = 0; i < 8; i++)
            {
                autour[i] = solSousLesArbres(ici.getX() + (int) Math.round(Math.cos(i * Math.PI / 4) * 10), ici.getZ() + (int) Math.round(Math.sin(i * Math.PI / 4) * 10));
            }
            enfonce = Relief.enfonce(ici.getY(), cible.getY(), autour);
        }
        return enfonce;
    }

    private static int solSousLesArbres(final int x, final int z)
    {
        final net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        if (!charge(level, x, z))
        {
            return Integer.MIN_VALUE;
        }
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
        for (int i = 0; i < 40; i++)
        {
            final net.minecraft.world.level.block.state.BlockState etat = level.getBlockState(pos);
            if (!etat.is(net.minecraft.tags.BlockTags.LEAVES) && !etat.is(net.minecraft.tags.BlockTags.LOGS) && etat.blocksMotion())
            {
                break;
            }
            pos.move(net.minecraft.core.Direction.DOWN);
        }
        return pos.getY() + 1;
    }

    /** UiShot: see {@link TerrainLibre#forcerArrive}. */
    public static void forcerTerrainAtteint()
    {
        TerrainLibre.forcerArrive();
    }

    /** The clear ground the arrow leads to while the player looks for where to found (G3), or null. */
    @Nullable
    static BlockPos terrain()
    {
        final Parcours.Objectif suivi = actif() && !villeFondee() ? suivi() : null;
        return suivi == null || !suivi.id().equals(Parcours.FONDER) || dansLesMurs() || fr.kodistan.interregne.client.hut.membres.ClientMembres.attente() > 0
                 ? null : TerrainLibre.cible();
    }

    public static BlockPos cibleMonde()
    {
        if (!actif())
        {
            return null;
        }
        final int cheval = PremierChevalClient.etape();
        if (cheval != fr.kodistan.interregne.ecurie.PremierCheval.RIEN)
        {
            return PremierChevalClient.cible();
        }
        final BlockPos terrain = terrain();
        if (terrain != null)
        {
            return terrain;
        }
        final BlockPos sortie = cibleSortie();
        if (sortie != null)
        {
            return sortie;
        }
        final String type = GesteHud.cibleType();
        if (type == null && fr.kodistan.interregne.client.routes.RetourRoute.cible() != null) return fr.kodistan.interregne.client.routes.RetourRoute.cible();
        if (fr.kodistan.interregne.client.tutorial.conseils.Cartes.RIVALE.equals(type))
        {
            final RivaleSyncPayload rivale = RivaleSyncPayload.lastReceived;
            return rivale.pos() == 0L ? null : BlockPos.of(rivale.pos());
        }
        if (fr.kodistan.interregne.client.tutorial.conseils.Cartes.MESSAGER.equals(type))
        {
            final long messager = RivaleSyncPayload.lastReceived.messager();
            // His head, as the dealer's
            return messager == 0L ? null : BlockPos.of(messager).above();
        }
        final Parcours.Tache tache = tache();
        final IBuildingView view = type == null ? null
          : tache != null && Parcours.ameliorer(tache) && tache.cle().equals(type) ? aAmeliorer(type, tache.niveau()) : building(type);
        return view == null ? null : view.getPosition();
    }

    // --- The rival town of the war act (tutorial.Rivale) ---

    /**
     * The phase of the town's rival, {@link RivaleSyncPayload#AUCUNE} without one.
     */
    public static int phaseRivale()
    {
        return RivaleSyncPayload.lastReceived.phase();
    }

    public static String nomRivale()
    {
        return RivaleSyncPayload.lastReceived.nom();
    }

    /**
     * Whether this line of the diplomacy page is the town's rival, in whatever phase.
     */
    public static boolean estRivale(final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
    {
        return RivaleSyncPayload.lastReceived.designe(entry.x(), entry.z(), entry.name());
    }

    /** Whether the server has another town than this one, the tutorial's rival left out: somebody to ally with. */
    public static boolean autreVille(@Nullable final IColonyView ville)
    {
        final fr.kodistan.interregne.network.DiplomacySyncPayload sync = ville == null ? null : fr.kodistan.interregne.client.hut.ClientDiplomacy.of(ville.getID());
        return sync != null && sync.entries().stream().anyMatch(each -> !estRivale(each));
    }

    /**
     * The rival's line on the diplomacy page of this town, as the client last received it, or null.
     */
    @Nullable
    public static fr.kodistan.interregne.network.DiplomacySyncPayload.Entry ligneRivale(final int colony)
    {
        final fr.kodistan.interregne.network.DiplomacySyncPayload sync = fr.kodistan.interregne.client.hut.ClientDiplomacy.of(colony);
        if (sync == null)
        {
            return null;
        }
        for (final var entry : sync.entries())
        {
            if (estRivale(entry))
            {
                return entry;
            }
        }
        return null;
    }

    /** Where the troops sent against the rival are ({@code DiplomacySyncPayload.CAMPAIGN_*}). */
    private static int campagneRivale()
    {
        final IColonyView colony = colony();
        final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry = colony == null ? null : ligneRivale(colony.getID());
        return entry == null ? fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_NONE : entry.campaign();
    }

    /**
     * At war with the rival and no troops out (its assault lost, or never launched): « Lance l'assaut » is to do again.
     * False when the client does not know (the diplomacy page never asked).
     */
    public static boolean relancer()
    {
        final IColonyView colony = colony();
        final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry = colony == null ? null : ligneRivale(colony.getID());
        // 5: the war is ours and open (HubDiplomacyPage.A_WAR_OUT)
        return entry != null && entry.status() == 5 && entry.campaign() == fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_NONE;
    }

    /**
     * The war act's facts for the card and the bubbles (Cartes.RIVALE_NOM, RIVALE_PHASE, RELANCER).
     */
    public static Map<String, String> faitsRivale()
    {
        final Map<String, String> faits = new HashMap<>();
        faits.put(fr.kodistan.interregne.client.tutorial.conseils.Cartes.RIVALE_NOM, nomRivale());
        faits.put(fr.kodistan.interregne.client.tutorial.conseils.Cartes.RIVALE_PHASE, Integer.toString(phaseRivale()));
        final Parcours.Tache tache = tache();
        if (tache != null && tache.type() == Parcours.Tache.Type.ACTION && tache.cle().equals(Parcours.CONQUETE))
        {
            faits.put(fr.kodistan.interregne.client.tutorial.conseils.Cartes.RELANCER, relancer() ? "oui" : "non");
            faits.put(fr.kodistan.interregne.client.tutorial.conseils.Cartes.ATTENDU,
              campagneRivale() == fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_MARCHING ? "oui" : "non");
        }
        return faits;
    }

    // --- A place shown a moment ---

    @Nullable
    private static BlockPos repere;
    private static long repereFin;
    private static String repereNom = "";

    /**
     * Shows a place with the world arrow for a moment, before the task's own building: the decoration just ordered, whose
     * mode closed before the player saw where it went (naif-1b, 186-187).
     */
    public static void reperer(final BlockPos pos, final String nom, final long ms)
    {
        repere = pos.immutable();
        repereNom = nom;
        repereFin = net.minecraft.Util.getMillis() + ms;
    }

    /** The place shown now, or null. */
    @Nullable
    public static BlockPos repere()
    {
        return repere != null && actif() && net.minecraft.Util.getMillis() < repereFin ? repere : null;
    }

    /** The task changed: the place shown belongs to the one before (naif-3, 161: « Ta décoration » under « Construis une ferme »). */
    public static void oublierRepere()
    {
        repere = null;
    }

    public static String repereNom()
    {
        return repereNom;
    }

    // --- Out of the imperial city (pretest-complet C) ---

    /**
     * The blocks a player without a town still has to walk away from the imperial city before he may found, while « Fonde ta
     * ville » is followed: 0 otherwise, and always in a world without a city (tutorial world, SandboxV2). Read each frame
     * from where he stands, so it shrinks as he walks and nothing is remembered across a logout.
     */
    public static int sortieCite()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Parcours.Objectif suivi = actif() && !villeFondee() ? suivi() : null;
        if (suivi == null || !suivi.id().equals(Parcours.FONDER) || minecraft.player == null || minecraft.level == null)
        {
            return 0;
        }
        return FondationLimites.resteAvantCite(ClientMusic.cityZone(), minecraft.level.dimension().location().toString(), minecraft.player.getX(),
          minecraft.player.getZ(), FondationLimites.avecMarge(ClientFondation.limites()));
    }

    /**
     * Whether the founder still stands in the city's own zone (walls, barbican, bridge): the card sends him to the drawbridge.
     */
    public static boolean dansLesMurs()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final CityZone zone = ClientMusic.cityZone();
        return minecraft.player != null && minecraft.level != null && zone != null
               && zone.contains(minecraft.level.dimension().location().toString(), minecraft.player.getX(), minecraft.player.getZ(), false);
    }

    /**
     * Where the arrow sends the founder still too close to the city: the far end of the south gate's bridge, then straight
     * away (FondationLimites.sortie), on the ground when it is loaded. Null when he may found where he stands.
     */
    @Nullable
    static BlockPos cibleSortie()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final CityZone zone = ClientMusic.cityZone();
        if (zone == null || sortieCite() <= 0)
        {
            return null;
        }
        final FondationLimites.Point p = FondationLimites.sortie(zone, minecraft.player.getX(), minecraft.player.getZ(),
          FondationLimites.avecMarge(ClientFondation.limites()).citeExclusion());
        return auSol(p.x(), p.z());
    }

    /** He must have been able to found here this long: the arrow to a clear ground may still come. */
    private static final long FONDER_MS = 3000;
    private static long fonderLu;
    /** Since when he may found where he stands, 0 when he may not. */
    private static long fonderDepuis;

    /**
     * Whether the moment has come to found the town: allowed where he stands, and no arrow left to lead him elsewhere (the
     * clear ground is reached, or there is none). The card, the arrow over the hotbar and the gesture all read it here. Read
     * at most every 250 ms: it is asked several times a frame.
     */
    static boolean fonderIci()
    {
        final long now = net.minecraft.Util.getMillis();
        if (now - fonderLu >= 250 || now < fonderLu)
        {
            fonderLu = now;
            fonderDepuis = !peutFonderIci() ? 0 : fonderDepuis == 0 ? now : fonderDepuis;
        }
        return fonderDepuis != 0 && now - fonderDepuis >= FONDER_MS;
    }

    private static boolean peutFonderIci()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final Parcours.Objectif suivi = actif() && !villeFondee() ? suivi() : null;
        return suivi != null && suivi.id().equals(Parcours.FONDER) && minecraft.player != null && minecraft.level != null
                 && PremierChevalClient.etape() == fr.kodistan.interregne.ecurie.PremierCheval.RIEN
                 && fr.kodistan.interregne.client.hut.membres.ClientMembres.attente() <= 0 && sortieCite() <= 0
                 && ClientFondation.refus(minecraft.level, minecraft.player.getBlockX(), minecraft.player.getBlockZ()) == null && terrain() == null;
    }

    /** {@code Cartes.SCEPTRE}, for the card and the gesture: empty until {@link #fonderIci}, or with the wand out of the hotbar. */
    static Map<String, String> faitsFondation()
    {
        final int place = fonderIci() && Minecraft.getInstance().player != null ? GesteHud.caseDuSceptre(Minecraft.getInstance()) : -1;
        return place < 0 ? Map.of() : Map.of(fr.kodistan.interregne.client.tutorial.conseils.Cartes.SCEPTRE,
          place == Minecraft.getInstance().player.getInventory().selected ? fr.kodistan.interregne.client.tutorial.conseils.Cartes.EN_MAIN
            : fr.kodistan.interregne.client.tutorial.conseils.Cartes.DANS_LA_BARRE);
    }

    // --- What the player did ---

    /**
     * The player opened the window of a building of this type himself: sent once for a type the course asks.
     */
    public static void ouvrir(@Nullable final String type)
    {
        if (type == null || state == null || state.ouverts().contains(type) || !Parcours.fenetres().contains(type))
        {
            return;
        }
        sendOnce("ouvrir:" + type, TutorialActionPayload.ouvrir(type));
    }

    /**
     * The end card « Et maintenant ? » was read.
     */
    public static void finLue()
    {
        if (state != null && !state.actions().contains(Parcours.LUE))
        {
            sendOnce("fin", TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
        }
    }

    /**
     * « Je joue seul » (the binôme's bubble on the Membres page): the town's « binome » is done without an invitation.
     */
    public static void seul()
    {
        sendOnce("seul", TutorialActionPayload.of(TutorialActionPayload.Kind.SEUL));
    }

    /**
     * « Passer le tutoriel ». Hidden at once, before the server's answer, so the click feels instant.
     */
    public static void skip()
    {
        send(TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        if (state != null)
        {
            state = state.withPasse(true);
        }
    }

    public static void resume()
    {
        send(TutorialActionPayload.of(TutorialActionPayload.Kind.RESUME));
        if (state != null)
        {
            state = state.withPasse(false);
        }
    }

    /**
     * « Revoir les conseils »: the tips seen are forgotten, the tutorial shows again.
     */
    public static void replay()
    {
        seenLocally.clear();
        send(TutorialActionPayload.of(TutorialActionPayload.Kind.REPLAY));
    }

    /** When this player last clicked to send a caravan ({@code Util.getMillis}), 0 for never. */
    static long caravaneEnvoyeeA;

    /**
     * This player just sent a caravan from the Relais: the town's action comes back to every member without saying who sent
     * it, and « Les caravanes » opens over the window of the sender only.
     */
    public static void caravaneEnvoyee()
    {
        caravaneEnvoyeeA = net.minecraft.Util.getMillis();
    }

    /** The town's kitchens standing, in the order they were built as far as this session saw it: the newest last. */
    private static final Set<BlockPos> CUISINES = new java.util.LinkedHashSet<>();

    static void suivreCuisines()
    {
        final IColonyView colony = colony();
        if (colony == null)
        {
            return;
        }
        final Set<BlockPos> debout = new HashSet<>();
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null && "kitchen".equals(view.getBuildingType().getRegistryName().getPath()) && view.getBuildingLevel() >= 1)
            {
                debout.add(view.getPosition());
            }
        }
        CUISINES.retainAll(debout);
        CUISINES.addAll(debout);
    }

    /** The town's newest kitchen standing, or null without one or before its view is loaded. */
    @Nullable
    static IBuildingView cuisine()
    {
        suivreCuisines();
        final IColonyView colony = colony();
        BlockPos derniere = null;
        for (final BlockPos pos : CUISINES)
        {
            derniere = pos;
        }
        return colony == null || derniere == null ? null : colony.getBuilding(derniere);
    }

    private static void sendOnce(final String key, final TutorialActionPayload payload)
    {
        final long now = net.minecraft.Util.getMillis();
        final Long at = sent.get(key);
        if (at != null && now - at < RESEND_MS)
        {
            return;
        }
        sent.put(key, now);
        send(payload);
    }

    private static void send(final TutorialActionPayload payload)
    {
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(payload);
        }
    }

    // --- Windows opened ---

    private static boolean hutFieldLooked;
    @Nullable
    private static Field hutField;

    /**
     * The building type of a hut window ({@code ColonyHubScreen} is the town hall's), or a type a screen announced by
     * {@link Signals#HUT_TYPE}; null for any other screen.
     */
    @Nullable
    public static String hutType(@Nullable final Screen screen)
    {
        if (screen == null)
        {
            return null;
        }
        if (screen instanceof ColonyHubScreen)
        {
            return "townhall";
        }
        if (screen instanceof HutScreen)
        {
            final IBuildingView view = hutBuilding(screen);
            return view == null || view.getBuildingType() == null ? null : view.getBuildingType().getRegistryName().getPath();
        }
        return Signals.current(Signals.HUT_TYPE);
    }

    @Nullable
    private static IBuildingView hutBuilding(final Screen screen)
    {
        if (!hutFieldLooked)
        {
            hutFieldLooked = true;
            try
            {
                final Field field = HutScreen.class.getDeclaredField("building");
                field.setAccessible(true);
                hutField = field;
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : bâtiment de la fenêtre de hutte illisible, les ouvertures ne seront pas comptées", e);
            }
        }
        if (hutField == null)
        {
            return null;
        }
        try
        {
            return (IBuildingView) hutField.get(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    // --- Wiring ---

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup
    {
        private Setup()
        {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event)
        {
            // The payloads arrive on the main thread; the registration only knows these fields, so a dedicated server never
            // links a client class
            TutorialSyncPayload.clientSink = ClientTutorial::apply;
            BandeauPayload.clientSink = p -> Bandeaux.montrer(p.titre(), p.sousTitre(), p.grand());
            // The referee journal of a live-played client (dev/JoueurDirect) names the objective followed and its task
            fr.kodistan.interregne.client.dev.ArbitreTuto.brancher(ClientTutorial::describe);
            if (TutorialSyncPayload.lastReceived != null)
            {
                apply(TutorialSyncPayload.lastReceived);
            }
        }
    }

    /**
     * « objectif loger (Loge tes habitants) · tâche Place 5 habitations 2/5 », for the referee's journal.
     */
    static String describe()
    {
        if (state == null)
        {
            return "aucun état reçu";
        }
        if (!state.actif())
        {
            return "tuto inactif";
        }
        final Parcours.Objectif objectif = suivi();
        if (objectif == null)
        {
            return (state.passe() ? "passé, " : "") + "aucun objectif ouvert";
        }
        final Parcours.Tache tache = tache();
        // The task exactly as the HUD writes it now: what the referee compares to the player's « que dois-tu faire ? »
        final String consigne = CarteHud.consigneAffichee();
        return (state.passe() ? "passé, " : "") + "objectif " + objectif.id() + " (" + objectif.titre() + ")"
               + (tache == null ? "" : " · tâche " + tache.texte() + " " + Parcours.avancement(tache, etat()) + "/" + tache.nombre())
               + " · consigne affichée : " + (consigne == null ? "aucune" : "« " + consigne + " »");
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Session
    {
        private Session()
        {
        }

        /**
         * A window the player opened: the OUVRIR task of its building type, whoever drew the screen. Read after the screen's
         * first frame, once it announced its type ({@link Signals#HUT_TYPE}); sent once.
         */
        @SubscribeEvent
        public static void onRendered(final ScreenEvent.Render.Post event)
        {
            if (!suspended && state != null)
            {
                ouvrir(hutType(event.getScreen()));
            }
        }

        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            state = null;
            fonderDepuis = 0;
            caravaneEnvoyeeA = 0;
            CUISINES.clear();
            TutorialSyncPayload.lastReceived = null;
            RivaleSyncPayload.lastReceived = RivaleSyncPayload.VIDE;
            PremierChevalClient.receive(null);
            sent.clear();
            seenLocally.clear();
            // Kept, a world opened next in the same session skipped the tips closed in this one (R28)
            Conseils.oublier();
            Signals.clear();
        }
    }
}
