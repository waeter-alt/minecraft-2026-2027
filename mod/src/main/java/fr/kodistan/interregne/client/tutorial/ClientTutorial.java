package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The client's copy of where the player stands in the tutorial, as the server last said ({@link TutorialSyncPayload}).
 * The server decides what is done; this only derives what to show, and sends what the player did.
 * <p>
 * {@link #setSuspended} hides everything for the test tools (UiShot, RouteShot, PlayDriver, ShaderBench, scenarios), whose
 * captures and measures a tutorial bubble would spoil.
 */
public final class ClientTutorial
{
    /** A visit or a « vu » not acknowledged by the server is sent again after this long, never every frame. */
    private static final long RESEND_MS = 5000;

    @Nullable
    private static TutorialSyncPayload state;
    private static boolean suspended;
    /** Ids sent and not yet acknowledged, with when: "visit:hub", "seen:catalogue", "fin". */
    private static final Map<String, Long> sent = new HashMap<>();
    /** First-open tutorials seen here and not yet in the server's state: they must not start again meanwhile. */
    private static final Set<String> seenLocally = new HashSet<>();

    private ClientTutorial()
    {
    }

    // --- State ---

    /**
     * The server's state arrived (also called by test targets to force one).
     */
    public static void apply(@Nullable final TutorialSyncPayload payload)
    {
        state = payload;
        if (payload != null)
        {
            sent.keySet().removeIf(key -> key.startsWith("visit:") && payload.visites().contains(key.substring(6))
              || key.startsWith("seen:") && payload.vus().contains(key.substring(5))
              || key.equals("fin") && payload.visites().contains(Parcours.FIN));
            seenLocally.removeAll(payload.vus());
        }
        Guides.onState();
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
    public static boolean showing()
    {
        return state != null && state.actif() && !state.passe() && !suspended;
    }

    public static Set<String> objectifs()
    {
        return state == null ? Set.of() : state.objectifs();
    }

    public static Set<String> visites()
    {
        return state == null ? Set.of() : state.visites();
    }

    /**
     * The player's current step of the colony course, or null once it is done (or nothing is known yet).
     */
    @Nullable
    public static Parcours.Etape current()
    {
        if (state == null)
        {
            return null;
        }
        final Parcours.Etape etape = Parcours.current(state.objectifs(), state.visites());
        return etape != null && etape.chapitre() == Parcours.Chapitre.COLONIE ? etape : null;
    }

    /**
     * « Étape n/15 »: the position among the colony course's steps.
     */
    public static int number(final Parcours.Etape etape)
    {
        return Parcours.steps(Parcours.Chapitre.COLONIE).indexOf(etape) + 1;
    }

    public static int total()
    {
        return Parcours.steps(Parcours.Chapitre.COLONIE).size();
    }

    public static boolean objectiveDone(final String stepId)
    {
        return objectifs().contains(stepId);
    }

    /**
     * Whether a site of this building to this level is still sped up for the player's colony: every duration the client
     * shows goes through {@code TutorialSpeed.apply(base, this)}.
     */
    public static boolean isAccelerated(final String building, final int level)
    {
        return state != null && state.accelerated().contains(new Parcours.Cible(building, level));
    }

    /**
     * Whether this first-open tutorial was already seen (by the server's state, or just now here).
     */
    public static boolean seen(final String firstOpenId)
    {
        return state != null && state.vus().contains(firstOpenId) || seenLocally.contains(firstOpenId);
    }

    // --- The player's colony, as the client sees it ---

    /**
     * The player's reference colony (the server chose it), from its view, or null without one or before it loaded.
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
     * The colony's building of this type ({@code "warehouse"}), the most advanced one if there are several, or null.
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

    /**
     * How many buildings of this type the colony has placed, sites not finished included (« Habitations posées : n / 5 »).
     */
    public static int placed(@Nullable final String type)
    {
        final IColonyView colony = colony();
        if (colony == null || type == null)
        {
            return 0;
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
     * Whether the catalogue opens with nothing selected (Duncan's points 1 and 12): the tutorial shows, and the current step
     * is a placing whose objective is not reached (the habitations until 5 are placed, even with the 1st site running), or
     * the catalogue's first-open walk is not seen yet. Read at each opening by {@code CatalogueScreen}.
     */
    public static boolean freshCatalogue()
    {
        if (!showing())
        {
            return false;
        }
        if (!seen(fr.kodistan.interregne.tutorial.FirstOpen.CATALOGUE))
        {
            return true;
        }
        final Parcours.Etape etape = current();
        return etape != null && placing(etape) && !objectiveDone(etape.id())
               && (!etape.counts() || placed(etape.building()) < etape.count());
    }

    /**
     * Whether a step is placed from the catalogue: a building step, not an upgrade (the town hall's level 2 is in the hub).
     */
    static boolean placing(final Parcours.Etape etape)
    {
        return etape.kind() == Parcours.Kind.BUILDING && etape.building() != null && (etape.counts() || etape.level() <= 1);
    }

    // --- What the player did ---

    /**
     * The player made the visit of this step: sent once (again only if the server has not answered in 5 s).
     */
    public static void visit(final String stepId)
    {
        if (!visites().contains(stepId))
        {
            sendOnce("visit:" + stepId, TutorialActionPayload.visit(stepId));
        }
    }

    /**
     * This first-open tutorial is done or left: it never starts again.
     */
    public static void markSeen(final String firstOpenId)
    {
        if (!seen(firstOpenId))
        {
            seenLocally.add(firstOpenId);
            sendOnce("seen:" + firstOpenId, TutorialActionPayload.seen(firstOpenId));
        }
    }

    /**
     * The end bubble was read (« Suivant »).
     */
    public static void finLue()
    {
        if (!visites().contains(Parcours.FIN))
        {
            sendOnce("fin", TutorialActionPayload.of(TutorialActionPayload.Kind.FIN_LUE));
        }
    }

    /**
     * « Passer le tuto ». Hidden at once, before the server's answer, so the click feels instant.
     */
    public static void skip()
    {
        send(TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
        if (state != null)
        {
            state = new TutorialSyncPayload(state.colonyKey(), state.actif(), true, state.objectifs(), state.visites(), state.vus(),
              state.accelerated(), state.caisses());
        }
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
            // The payload arrives on the main thread; the registration only knows this field, so a dedicated server never
            // links a client class
            TutorialSyncPayload.clientSink = ClientTutorial::apply;
            // The referee journal of a live-played client (dev/JoueurDirect) names the step the player is at
            fr.kodistan.interregne.client.dev.ArbitreTuto.brancher(() -> {
                final Parcours.Etape etape = current();
                return etape == null ? (state == null ? "aucun état reçu" : "hors parcours / fini") : number(etape) + "/" + total() + " " + etape.id();
            });
            if (TutorialSyncPayload.lastReceived != null)
            {
                apply(TutorialSyncPayload.lastReceived);
            }
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Session
    {
        private Session()
        {
        }

        @SubscribeEvent
        public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
        {
            state = null;
            TutorialSyncPayload.lastReceived = null;
            sent.clear();
            seenLocally.clear();
            Signals.clear();
            Guides.reset();
        }
    }
}
