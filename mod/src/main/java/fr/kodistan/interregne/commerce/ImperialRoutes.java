package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.RouteSite;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.routes.RouteBuilder;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RoutePlanning;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.rpg.xp.XpColonie;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The roads from colonies to the Empire (see {@link ImperialGate} for where they end: the city's south gate, recorded
 * by its key {@code colony|porte_sud}, or an Entrepôts de la Couronne by its position). A colony opens one from its
 * Relais commercial, paid by its treasury and, for the rest, by the coins of whoever asks; it is traced and built like the war road, and like every road it
 * stays for good. Caravans to the Empire ({@link Contracts#sellImperial}) walk it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ImperialRoutes extends SavedData
{
    private static final String NAME = "interregne_imperial_routes";

    /** Routes being studied or built: one site at a time per colony and destination. Not saved: see {@link #refundUnbuilt}. */
    private static final Set<String> BUILDING = new HashSet<>();

    /**
     * Routes paid and still being studied (no site yet), with what was paid: a site under way is finished at the
     * stop like every site, a study is not, so its price is given back then.
     */
    private static final java.util.Map<String, PaiementVille> STUDYING = new java.util.HashMap<>();

    /** Roads whose last study found no way, so the Relais says why it stays closed. Not saved: a restart only forgets the warning. */
    private static final Set<String> FAILED = new HashSet<>();

    /** What a road to the city's south gate records as its destination: the gate, wherever its point lies. */
    private static final long PORTE_SUD = Long.MIN_VALUE;

    /** @param route its number in {@link RouteRegistry}, -1 when unknown (tests) */
    private record Route(int colony, long market, long[] path, int route)
    {
    }

    private final List<Route> routes = new ArrayList<>();

    public static ImperialRoutes get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ImperialRoutes::new, ImperialRoutes::load, null), NAME);
    }

    /**
     * A road's key: the south gate is one destination whatever its point (no road is orphaned if it is recomputed).
     */
    static String cle(final int colony, final BlockPos market)
    {
        return colony + "|" + (ImperialGate.estPorteSud(market) ? "porte_sud" : String.valueOf(market.asLong()));
    }

    private static long destination(final BlockPos market)
    {
        return ImperialGate.estPorteSud(market) ? PORTE_SUD : market.asLong();
    }

    /**
     * The colonies whose road to the city's south gate is open, being studied or being built.
     */
    public Set<Integer> versPorteSud()
    {
        final Set<Integer> ids = new java.util.TreeSet<>();
        for (final Route route : routes)
        {
            if (route.market == PORTE_SUD)
            {
                ids.add(route.colony);
            }
        }
        for (final String key : BUILDING)
        {
            if (key.endsWith("|porte_sud"))
            {
                ids.add(Integer.parseInt(key.substring(0, key.indexOf('|'))));
            }
        }
        return ids;
    }

    /**
     * The road's cells from the colony to the destination, null when none is open.
     */
    @Nullable
    public long[] pathOf(final int colony, final BlockPos market)
    {
        final long destination = destination(market);
        for (final Route route : routes)
        {
            if (route.colony == colony && route.market == destination)
            {
                return route.path;
            }
        }
        return null;
    }

    public boolean isOpen(final int colony, final BlockPos market)
    {
        return pathOf(colony, market) != null;
    }

    public static boolean isBuilding(final int colony, final BlockPos market)
    {
        return BUILDING.contains(cle(colony, market));
    }

    /** Whether the last attempt at this road found no way (its price was given back). */
    public static boolean failed(final int colony, final BlockPos market)
    {
        return FAILED.contains(cle(colony, market));
    }

    /** A deleted colony's imperial roads are forgotten: they would serve a town founded later under the same id. */
    public void forget(final int colony)
    {
        if (routes.removeIf(route -> route.colony == colony))
        {
            setDirty();
        }
        final String prefix = colony + "|";
        BUILDING.removeIf(key -> key.startsWith(prefix));
        final MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        STUDYING.entrySet().removeIf(entry -> {
            if (!entry.getKey().startsWith(prefix))
            {
                return false;
            }
            // Its treasury goes with the town, not the coins a member added
            new PaiementVille(null, entry.getValue().paiement(), entry.getValue().payeur()).rendre(server);
            return true;
        });
        FAILED.removeIf(key -> key.startsWith(prefix));
        ChantierRoute.oublier(colony);
    }

    /** The colonies with an imperial road open. */
    public java.util.Set<Integer> colonyIds()
    {
        final java.util.Set<Integer> ids = new java.util.HashSet<>();
        routes.forEach(route -> ids.add(route.colony));
        return ids;
    }

    /**
     * Records a finished road.
     */
    public void complete(final int colony, final BlockPos market, final long[] path)
    {
        complete(colony, market, path, -1);
    }

    private void complete(final int colony, final BlockPos market, final long[] path, final int road)
    {
        BUILDING.remove(cle(colony, market));
        STUDYING.remove(cle(colony, market));
        ChantierRoute.fermer(cle(colony, market));
        if (!isOpen(colony, market))
        {
            routes.add(new Route(colony, destination(market), path, road));
            setDirty();
        }
    }

    /** Caravans that leave from now on follow the roads as they run since one of them was changed. */
    public void suivre(final RouteRegistry registry)
    {
        for (int i = 0; i < routes.size(); i++)
        {
            final Route route = routes.get(i);
            final BlockPos[] cells = route.route < 0 ? null : registry.pathThrough(route.route);
            if (cells != null)
            {
                routes.set(i, new Route(route.colony, route.market, java.util.Arrays.stream(cells).mapToLong(BlockPos::asLong).toArray(), route.route));
                setDirty();
            }
        }
    }

    /** This road is gone: the colony may open another. */
    public void fermer(final int road)
    {
        if (routes.removeIf(route -> route.route == road))
        {
            setDirty();
        }
    }

    /** Where this road leads, null when it is not an imperial one. */
    @Nullable
    public BlockPos arrivee(final ServerLevel level, final int road)
    {
        for (final Route route : routes)
        {
            if (route.route == road)
            {
                return route.market == PORTE_SUD ? ImperialGate.porteSud(level) : BlockPos.of(route.market);
            }
        }
        return null;
    }

    /**
     * The checks and the payment of opening a road: {@code imperialRoadCost}, and the road counts as being built until
     * {@link #complete} or {@link #abandon}.
     *
     * @param player who asks and completes the treasury with their coins, null for a command
     * @return a refusal for the player, or null once paid.
     */
    @Nullable
    public String pay(final MinecraftServer server, @Nullable final ServerPlayer player, final IColony colony, final BlockPos market)
    {
        if (isOpen(colony.getID(), market))
        {
            return "La route impériale est déjà ouverte.";
        }
        if (isBuilding(colony.getID(), market))
        {
            return "La route impériale est déjà en chantier.";
        }
        final long cost = Config.IMPERIAL_ROAD_COST.get();
        final PaiementVille paid = PaiementVille.payer(server, player, colony, cost);
        if (paid == null)
        {
            return PaiementVille.manque(server, player, colony, cost, "ouvrir la route impériale");
        }
        BUILDING.add(cle(colony.getID(), market));
        STUDYING.put(cle(colony.getID(), market), paid);
        FAILED.remove(cle(colony.getID(), market));
        return null;
    }

    /**
     * No road could be traced: its price goes back where it came from.
     *
     * @return where it went, for the players
     */
    public String abandon(final MinecraftServer server, final int colony, final BlockPos market)
    {
        final String key = cle(colony, market);
        BUILDING.remove(key);
        ChantierRoute.fermer(key);
        FAILED.add(key);
        final PaiementVille paid = STUDYING.remove(key);
        return paid == null ? "" : paid.rendre(server);
    }

    /**
     * Opens the road from this colony to the destination: pays, then traces and builds it with the same machinery as
     * the war road.
     *
     * @return a refusal for the player, or null once the work is under way.
     */
    @Nullable
    public String open(final ServerLevel level, @Nullable final ServerPlayer player, final IColony colony, final BlockPos market)
    {
        if (Contracts.relaisLevel(colony) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        final RouteEnds.End there = ImperialGate.estPorteSud(market) ? RouteEnds.empire(market) : RouteEnds.of(level, null, market, colony.getCenter());
        return open(level, player, colony, market, RouteEnds.of(level, colony, colony.getCenter(), market), there);
    }

    /**
     * Same once the Relais is known to stand, between two ends already worked out (the GameTests give their own, having
     * no real colony).
     */
    @Nullable
    public String open(final ServerLevel level, @Nullable final ServerPlayer player, final IColony colony, final BlockPos market, final RouteEnds.End endA, final RouteEnds.End given)
    {
        // The Empire is a named end: a later road to it may end on this one, and the caravans follow both to the gate
        final RouteEnds.End endB = given.colony() == RouteRegistry.EMPIRE ? given
                                   : new RouteEnds.End(given.at(), given.lead(), RouteRegistry.EMPIRE, given.gate(), given.border());
        final String refusal = pay(level.getServer(), player, colony, market);
        if (refusal != null)
        {
            return refusal;
        }
        // Reach of the kingdom, not of a road between towns: a town founded at the edge must reach the south gate
        final int portee = RoutePlanning.porteeImperiale(level);
        final boolean started = RoutePlanning.study(level, endA, endB, null, portee, RoutePlanning.IMPERIAL_BUDGET_MILLIS,
          plan -> etudiee(level, colony, market, endA, endB, plan));
        if (!started)
        {
            fail(level, colony, market);
            final String nom = ImperialGate.nom(market);
            return Character.toUpperCase(nom.charAt(0)) + nom.substring(1) + (ImperialGate.estPorteSud(market) ? " est" : " sont") + " trop loin (plus de "
                     + portee + " blocs) : aucune route possible.";
        }
        tuto(colony, () -> Tutorial.onRouteImpossible(colony, false));
        return null;
    }

    /**
     * The study of a paid road is over: its site starts, or its price goes back. Public for the GameTests, which give a
     * plan of their own.
     *
     * @param plan null when no way was found
     */
    public static void etudiee(final ServerLevel level, final IColony colony, final BlockPos market, final RouteEnds.End endA, final RouteEnds.End endB,
      @Nullable final RoutePlan plan)
    {
        final int id = colony.getID();
        final String key = cle(id, market);
        if (!STUDYING.containsKey(key))
        {
            // Already refunded (server stopping) or abandoned: no site for a road nobody pays for any more
            return;
        }
        if (plan == null)
        {
            fail(level, colony, market);
            return;
        }
        final PaiementVille paid = STUDYING.remove(key);
        if (plan.joined)
        {
            joined(level, id, paid);
        }
        final int seconds = Config.IMPERIAL_ROAD_SECONDS.get();
        final RouteBuilder batisseur = new RouteBuilder(level, plan, endA, endB);
        final ChantierRoute chantier = ChantierRoute.ouvrir(id, market, batisseur, seconds);
        RouteSite.launch(level, chantier, seconds, Component.literal("⚒ Route impériale"), () -> {
            if (chantier.oublie())
            {
                return;
            }
            final RouteRegistry registry = RouteRegistry.get(level.getServer());
            registry.record(batisseur, endA, endB, false);
            registry.broadcast();
            // The branch, then the road it ends on up to the gate: worked out again whenever one of them is changed
            final int recorded = registry.roadCount() - 1;
            final BlockPos[] through = registry.pathThrough(recorded);
            final BlockPos[] cells = through != null ? through : registry.path(recorded);
            final long[] path = new long[cells.length];
            for (int i = 0; i < cells.length; i++)
            {
                path[i] = cells[i].asLong();
            }
            get(level.getServer()).complete(id, market, path, recorded);
            tuto(colony, () -> Tutorial.onRoute(colony, null));
            tell(level, id, "⚒ La route impériale est achevée : tes caravanes peuvent partir vendre à l'Empire.");
            XpColonie.gagner(level.getServer(), XpColonie.Source.ROUTE, 0, colony);
        });
        tell(level, id, "⚒ Chantier de la route impériale : " + plan.length() + " blocs, " + seconds + " s.");
    }

    /**
     * Runs a tutorial hook: failing, it must undo neither a road (the site would rerun its callback outside any guard and
     * stop the server) nor a caravan already paid.
     */
    static void tuto(final IColony colony, final Runnable crochet)
    {
        try
        {
            crochet.run();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.warn("[commerce] #{} : étape du tutoriel ignorée", colony.getID(), e);
        }
    }

    /**
     * The road ends on one already leading to the Empire: only its branch is built, so part of its price goes back.
     */
    private static void joined(final ServerLevel level, final int colony, final PaiementVille paid)
    {
        final long back = joinRefund(paid.total(), Config.IMPERIAL_ROAD_JOIN_SHARE.get());
        if (back <= 0)
        {
            return;
        }
        final String rendu = paid.rendre(level.getServer(), back);
        InterregneMod.LOGGER.info("[route impériale] #{} : se greffe sur une route impériale déjà bâtie, {}", colony, rendu);
        tell(level, colony, "⚒ La route impériale rejoint une route impériale déjà bâtie : seul l'embranchement est construit, " + rendu + ".");
    }

    /** What a road that ends on another gets back of its price. */
    public static long joinRefund(final long cost, final double share)
    {
        return Math.round(cost * Math.clamp(share, 0.0, 1.0));
    }

    private static void fail(final ServerLevel level, final IColony colony, final BlockPos market)
    {
        final String rendu = get(level.getServer()).abandon(level.getServer(), colony.getID(), market);
        tuto(colony, () -> Tutorial.onRouteImpossible(colony, true));
        tell(level, colony.getID(), "Aucune route possible jusqu'" + (ImperialGate.estPorteSud(market) ? "à la porte sud de la Cité impériale" : "aux Entrepôts de la Couronne")
                              + " (relief, eau, autres villes, ou terres de la cité impériale, qu'aucune route ne traverse)" + (rendu.isEmpty() ? "." : " : " + rendu + "."));
    }

    private static void tell(final ServerLevel level, final int colonyId, final String text)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(colonyId, level.getServer().overworld());
        if (colony != null)
        {
            Diplomacy.notifyMembers(level.getServer(), colony, text);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        refundUnbuilt(event.getServer());
    }

    /**
     * At the stop, the roads paid and still being studied give their price back: their study is lost with the server,
     * and nothing would ever build them. The sites already under way are finished by the stop itself.
     */
    public static void refundUnbuilt(final MinecraftServer server)
    {
        STUDYING.forEach((key, paid) -> InterregneMod.LOGGER.info("[route impériale] {} : étude interrompue par l'arrêt, {}", key, paid.rendre(server)));
        STUDYING.clear();
        BUILDING.clear();
        FAILED.clear();
        ChantierRoute.toutFermer();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Route route : routes)
        {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("colony", route.colony);
            if (route.market == PORTE_SUD)
            {
                entry.putBoolean("porteSud", true);
            }
            else
            {
                entry.putLong("market", route.market);
            }
            entry.putLongArray("path", route.path);
            entry.putInt("route", route.route);
            list.add(entry);
        }
        tag.put("routes", list);
        return tag;
    }

    private static ImperialRoutes load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ImperialRoutes data = new ImperialRoutes();
        for (final Tag entry : tag.getList("routes", Tag.TAG_COMPOUND))
        {
            final CompoundTag route = (CompoundTag) entry;
            final long market = route.getBoolean("porteSud") ? PORTE_SUD : route.getLong("market");
            data.routes.add(new Route(route.getInt("colony"), market, route.getLongArray("path"), route.contains("route") ? route.getInt("route") : -1));
        }
        return data;
    }
}
