package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IRegisteredStructureManager;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import com.minecolonies.api.eventbus.events.colony.buildings.BuildingConstructionModEvent;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.economy.mine.MineTuning;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.region.Regions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The tutorial's server side (conception tuto-refonte): it decides what is done, pays the rewards, and tells the players.
 * <ul>
 *     <li>buildings are read on the town each time ({@link #etat}); a {@link BuildingConstructionModEvent} (BUILD or
 *     UPGRADE only) and a check every 100 ticks (placed habitations have no event) look for objectives newly met;</li>
 *     <li>the Récolte, the Filons and the first recruit come from the hooks {@link #onRecolte}, {@link #onFilons} and
 *     {@link #onRecrutement};</li>
 *     <li>windows opened, tips seen, skip, resume, replay and the end read come from {@link TutorialActionPayload}, through
 *     {@link #handle}, which takes the town explicitly so GameTests pass a stand-in town.</li>
 * </ul>
 * An objective's town part is paid once per town, early or not, in any order ({@link Parcours#aPayer}); each payment is a
 * banner ({@link BandeauPayload}) to the members who follow the tutorial, never a chat line. A town met for the first time
 * has what its buildings already meet marked paid, without reward.
 * <p>
 * The build wand is given back to a player who has none (inventory, cursor, open container) for 10 s, at most once every 5
 * minutes, whether he follows or skipped the tutorial (conception 8.10).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Tutorial
{
    private static final int EVERY = 100;

    /** Ticks without a wand before one is given back. */
    static final int WAND_ABSENT_TICKS = 200;
    /** Ticks between two wands given back to a player. */
    static final int WAND_COOLDOWN_TICKS = 5 * 60 * 20;
    private static final ResourceLocation WAND = ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold");

    /**
     * Key of the waiting list for the Dépôt's crates while the town has no region yet: they go to its reserve once it has
     * one, not to the warehouse.
     */
    static final String DEPOT_QUEUE = "@depot";

    /** The tip seen once the card, or the hub's bubble, told « Règle une doléance ». */
    public static final String DOLEANCE_DITE = "doleance.dite";
    private static final Pattern TIP_ID = Pattern.compile("[a-z0-9_.:-]{1,64}");

    /** Each online player's reference town and state as last sent. */
    private static final Map<UUID, TutorialSyncPayload> SENT = new HashMap<>();
    /** Each town's state as last seen, to know which objective moved last. */
    private static final Map<String, Parcours.Etat> SEEN = new HashMap<>();
    /** When each player was first found without a wand, in server ticks. */
    private static final Map<UUID, Long> WAND_MISSING = new HashMap<>();
    /** When each player was last given a wand, in server ticks. */
    private static final Map<UUID, Long> WAND_GIVEN = new HashMap<>();

    private static boolean subscribed;

    private Tutorial()
    {
    }

    /**
     * Called once at common setup: MineColonies events go through its own bus.
     */
    public static void subscribe()
    {
        if (subscribed)
        {
            return;
        }
        subscribed = true;
        final var bus = IMinecoloniesAPI.getInstance().getEventBus();
        bus.subscribe(BuildingConstructionModEvent.class, Tutorial::onConstruction);
        bus.subscribe(ColonyCreatedModEvent.class, event -> onCreated(event.getColony()));
        bus.subscribe(ColonyDeletedModEvent.class, event -> {
            final MinecraftServer server = serverOf(event.getColony());
            if (server != null)
            {
                final String key = RegionalTreasury.keyOf(event.getColony());
                TutorialData.get(server).forget(key);
                SEEN.remove(key);
            }
        });
        fr.kodistan.interregne.politics.membres.Membres.surInvitation(colony -> action(colony, null, Parcours.INVITATION));
    }

    public static boolean enabled()
    {
        try
        {
            return Config.TUTORIAL.get();
        }
        catch (final IllegalStateException e)
        {
            // Config not loaded yet (client menus): the default
            return true;
        }
    }

    // --- Towns ---

    /**
     * The town's creation mark: its centre, set at founding and never moved.
     */
    static String repere(final IColony colony)
    {
        final BlockPos center = colony.getCenter();
        return center == null ? "?" : center.getX() + "," + center.getY() + "," + center.getZ();
    }

    /**
     * The town's entry. Met for the first time (or under a reused id), what its buildings already meet is marked paid,
     * without reward.
     *
     * @param except a building not to read (the one whose construction event is being handled: it must still pay)
     */
    public static TutorialData.Colony entry(final MinecraftServer server, final IColony colony, @Nullable final IBuilding except)
    {
        final TutorialData data = TutorialData.get(server);
        final String key = RegionalTreasury.keyOf(colony);
        final String repere = repere(colony);
        final TutorialData.Colony known = data.colonyIfPresent(key);
        if (known != null && known.repere().equals(repere))
        {
            return known;
        }
        final TutorialData.Colony entry = data.reset(key, repere);
        final Parcours.Etat etat = new Parcours.Etat(levels(colony, except), entry.actions(), java.util.Set.of(), entry.payes(), java.util.Set.of(), false, false);
        for (final Parcours.Objectif objectif : Parcours.aPayer(etat))
        {
            if (objectif.aDesTachesDeVille())
            {
                data.pay(entry, objectif.id());
            }
        }
        return entry;
    }

    public static TutorialData.Colony entry(final MinecraftServer server, final IColony colony)
    {
        return entry(server, colony, null);
    }

    /**
     * A town made by a test tool: no speed-up, no reward, no banner.
     */
    public static void exempt(final IColony colony)
    {
        final MinecraftServer server = serverOf(colony);
        if (server != null)
        {
            TutorialData.get(server).setHorsTuto(entry(server, colony), true);
        }
    }

    /**
     * The player's reference town: the one he owns, else the first he is a member of, by id. Null without one.
     */
    @Nullable
    public static IColony referenceColony(final ServerPlayer player)
    {
        // A test player follows the town he founded as one, not the one he owned as an Intendant
        final int tested = fr.kodistan.interregne.admin.AdminData.get(player.server).referenceOf(player.getUUID());
        if (tested >= 0)
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(tested, player.server.overworld());
            if (colony != null)
            {
                return colony;
            }
        }
        return reference(IColonyManager.getInstance().getAllColonies(), player.getUUID());
    }

    /**
     * The reference town among these: owned first, then a real member's town (politics.Membership: a Neutral or Hostile
     * entry is not one). MineColonies' isColonyMember counted any registered rank, so a player a rival had put in his town
     * as Neutral followed that rival's tutorial instead of his own (TUT-01).
     */
    @Nullable
    public static IColony reference(final Collection<? extends IColony> colonies, final UUID player)
    {
        final List<IColony> sorted = new ArrayList<>(colonies);
        sorted.sort(Comparator.comparingInt(IColony::getID).thenComparing(c -> c.getDimension().location().toString()));
        IColony member = null;
        for (final IColony colony : sorted)
        {
            final IPermissions permissions = colony.getPermissions();
            if (permissions == null)
            {
                continue;
            }
            if (player.equals(permissions.getOwner()))
            {
                return colony;
            }
            if (member == null && fr.kodistan.interregne.politics.Membership.isMember(colony, player))
            {
                member = colony;
            }
        }
        return member;
    }

    /**
     * Where this player and his town stand, for the pure rules. A player without a town has an empty state but his own
     * windows, tips and skip.
     */
    public static Parcours.Etat etat(final MinecraftServer server, @Nullable final IColony colony, @Nullable final ServerPlayer player)
    {
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = player == null ? null : data.playerIfPresent(player.getUUID());
        final TutorialData.Colony entry = colony == null ? null : entry(server, colony);
        return new Parcours.Etat(colony == null ? Map.of() : levels(colony, null),
          entry == null ? java.util.Set.of() : entry.actions(),
          state == null ? java.util.Set.of() : state.ouverts(),
          entry == null ? java.util.Set.of() : entry.payes(),
          state == null ? java.util.Set.of() : state.vus(),
          state != null && state.passe(),
          entry != null && entry.fini());
    }

    // --- Events ---

    private static void onCreated(final IColony colony)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null)
        {
            return;
        }
        final String key = RegionalTreasury.keyOf(colony);
        TutorialData.get(server).reset(key, repere(colony));
        SEEN.remove(key);
        if (!enabled())
        {
            return;
        }
        final ServerPlayer owner = colony.getPermissions() == null || colony.getPermissions().getOwner() == null ? null
          : server.getPlayerList().getPlayer(colony.getPermissions().getOwner());
        if (owner != null && follows(server, owner))
        {
            // The founding treasury is said with the reward of « fonder » (announce): one announcement, not two
            banner(owner, colony.getName(), "Ta ville est fondée", true);
        }
    }

    private static void onConstruction(final BuildingConstructionModEvent event)
    {
        final WorkOrderBuilding order = event.getWorkOrder();
        if (order == null || (order.getWorkOrderType() != WorkOrderType.BUILD && order.getWorkOrderType() != WorkOrderType.UPGRADE))
        {
            return;
        }
        onBuilt(event.getBuilding());
    }

    /**
     * A building reached its level by a construction or an upgrade.
     */
    public static void onBuilt(final IBuilding building)
    {
        final IColony colony = building.getColony();
        final MinecraftServer server = colony == null ? null : serverOf(colony);
        if (server == null || !enabled() || building.getBuildingLevel() <= 0)
        {
            return;
        }
        amorcer(server, colony, building, entry(server, colony, building));
        advance(server, colony, null);
    }

    /**
     * During « or » and « caisses », a new Mine or Dépôt starts with something to collect: built empty, its first Couronne
     * or crate took minutes and the action the tutorial asks stayed greyed (integ-1). A top-up, not a gift: a rebuilt one
     * gets nothing more.
     */
    private static void amorcer(final MinecraftServer server, final IColony colony, final IBuilding building, final TutorialData.Colony entry)
    {
        if (building instanceof BuildingMineCouronnes mine && !entry.payes().contains(Parcours.OR))
        {
            mine.setStockMilli(Math.max(mine.stockMilli(), TutorialRewards.STOCK_MINE * MineTuning.MILLI));
        }
        if (building instanceof BuildingDepotRegional && !entry.payes().contains(Parcours.CAISSES))
        {
            final RegionData regions = RegionData.get(server);
            Crate region;
            try
            {
                region = regions.regionOf(colony);
            }
            catch (final RuntimeException e)
            {
                region = null;
            }
            if (region != null)
            {
                final RegionData.Comptoir comptoir = regions.comptoir(colony);
                final int plein = Math.min(TutorialRewards.CAISSES_DEPOT, Regions.reserveCap(building.getBuildingLevel()));
                if (comptoir.stock < plein)
                {
                    comptoir.stock = plein;
                    regions.touch();
                }
            }
            else if (entry.caissesEnAttente().getOrDefault(DEPOT_QUEUE, 0) == 0)
            {
                // No region yet: they wait and go into the reserve once it is known (flushCrates)
                TutorialData.get(server).queueCrates(entry, DEPOT_QUEUE, TutorialRewards.CAISSES_DEPOT);
            }
        }
    }

    /**
     * Hook of {@code DepotCollect}: the town cashed its Dépôt's reserve, with the Récolte or without.
     *
     * @param player who cashed
     * @param bonus  whether it was with the Récolte's mini-game
     */
    public static void onRecolte(final IColony colony, @Nullable final ServerPlayer player, final boolean bonus)
    {
        action(colony, player, Parcours.RECOLTE);
    }

    /**
     * Hook of {@code MineCollect}: the town collected its Mine with the Filons' bonus.
     */
    public static void onFilons(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.FILONS);
    }

    /**
     * Hook of {@code Garrison.buy}, after a guard was really enlisted: {@link Parcours#RECRUES} of them tick the task.
     */
    public static void onRecrutement(final IColony colony, @Nullable final ServerPlayer player)
    {
        final MinecraftServer server = serverOf(colony);
        if (server != null)
        {
            action(colony, player, Parcours.recrue(Parcours.recrues(entry(server, colony).actions()) + 1));
        }
    }

    /** Whether this town's next recruit is on the tutorial: the first is paid, the others of the task are not. */
    public static boolean recrueOfferte(final IColony colony)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null || !enabled())
        {
            return false;
        }
        final TutorialData.Colony entry = entry(server, colony);
        final int recrues = Parcours.recrues(entry.actions());
        return !entry.horsTuto() && recrues > 0 && recrues < Parcours.RECRUES;
    }

    /**
     * Hook of {@code HandPaths}: a path drawn by hand was paid and its site launched.
     */
    public static void onChemin(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.CHEMIN);
    }

    /**
     * Hook of {@code terrain.Terraformation}: a gesture of the terraforming tool was accepted (launched, or nothing to
     * change on ground already flat: the player did what was asked, the step must never hold him).
     */
    public static void onTerrassement(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.TERRASSEMENT);
    }

    /**
     * Hook of {@code IntendanceDesk}: a sick citizen was cured, and paid for.
     */
    public static void onSoin(final IColony colony, @Nullable final ServerPlayer player)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null || !enabled())
        {
            return;
        }
        // Cured before « Règle une doléance » was told: not the step yet, another falls sick for it (Doleance.tenir)
        if (!entry(server, colony).payes().contains(Parcours.NIVEAU2))
        {
            return;
        }
        if (player != null && follows(server, player))
        {
            final TutorialData.Player state = TutorialData.get(server).playerIfPresent(player.getUUID());
            if (state == null || !state.vus().contains(DOLEANCE_DITE))
            {
                return;
            }
        }
        action(colony, player, Parcours.SOIN);
    }

    /**
     * Hook of {@code Rivale}: one of the war act's actions ({@link Parcours#REPOUSSE}, {@link Parcours#ATTAQUE},
     * {@link Parcours#CONQUETE}) was done by the town.
     */
    public static void onGuerre(final IColony colony, @Nullable final ServerPlayer player, final String actionId)
    {
        action(colony, player, actionId);
    }

    /** Hook of {@code Rivale}: these actions no longer hold, the town has to do them again. */
    public static void aRefaire(final IColony colony, final List<String> actionIds)
    {
        final MinecraftServer server = serverOf(colony);
        if (server != null && TutorialData.get(server).desact(entry(server, colony), actionIds))
        {
            syncColony(server, colony);
        }
    }

    /**
     * Hook of {@code Walls}: a wall site was launched (built, raised or retouched).
     */
    public static void onMuraille(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.MURAILLE);
    }

    /**
     * Hook of {@code commerce.ImperialRoutes}: the colony's road to the Empire is built.
     */
    public static void onRoute(final IColony colony, @Nullable final ServerPlayer player)
    {
        onRouteImpossible(colony, false);
        action(colony, player, Parcours.ROUTE);
    }

    /**
     * Hook of {@code commerce}: no road to the Empire is possible from this town (no way found, or every destination too
     * far), or a new attempt was paid and its study starts. Saved with the town: a restart does not open the step again.
     */
    public static void onRouteImpossible(final IColony colony, final boolean impossible)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null || !enabled())
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        if (entry.horsTuto() || impossible && entry.actions().contains(Parcours.ROUTE))
        {
            return;
        }
        if (impossible ? data.act(entry, Parcours.ROUTE_IMPOSSIBLE) : data.desact(entry, List.of(Parcours.ROUTE_IMPOSSIBLE)))
        {
            syncColony(server, colony);
        }
    }

    /**
     * Hook of {@code commerce.Contracts}, once the contract exists: a caravan of this town left.
     *
     * @param player   who sent it, if anyone
     * @param actionId {@link Parcours#ACHAT_CAISSE}, {@link Parcours#VENTE_CAISSE} or {@link Parcours#VENTE_OBJET}; null for a
     *                 trade between towns, which is no step (called for the seller's town: the caravan is his)
     */
    public static void onCaravane(final IColony colony, @Nullable final ServerPlayer player, @Nullable final String actionId)
    {
        action(colony, player, Parcours.CARAVANE);
        if (actionId != null)
        {
            action(colony, player, actionId);
        }
    }

    /**
     * Hook of the kitchen: a player lit a dish.
     */
    public static void onPlat(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.PLAT);
    }

    /**
     * Hook of {@code InstantBuilder}: a decoration was paid and its site launched.
     */
    public static void onDecoration(final IColony colony, @Nullable final ServerPlayer player)
    {
        action(colony, player, Parcours.DECORE);
    }

    /**
     * Hook of {@code InstantBuilder}: a hut's site was launched. Its building is already registered at level 0, so a count
     * (« Place 5 habitations ») moves now instead of at the next check every 100 ticks (tuto-refonte, hesitation 4).
     */
    public static void onChantier(final IColony colony, @Nullable final ServerPlayer player)
    {
        final MinecraftServer server = serverOf(colony);
        if (server != null)
        {
            advance(server, colony, player);
        }
    }

    /**
     * Whether founding must not open the town hall's window: no window ever opens by itself while the tutorial guides.
     *
     * @param enabled  the tutorial is on in the config
     * @param passe    the founder skipped the tutorial
     * @param horsTuto the town is out of the tutorial (test tools)
     */
    public static boolean holdsFoundingWindow(final boolean enabled, final boolean passe, final boolean horsTuto)
    {
        return enabled && !passe && !horsTuto;
    }

    /**
     * {@link #holdsFoundingWindow(boolean, boolean, boolean)} for the player who just founded this town. Called by
     * {@code CreateColonyMessageMixin} instead of sending MineColonies' {@code OpenBuildingUIMessage}.
     */
    public static boolean holdsFoundingWindow(final ServerPlayer player, @Nullable final IColony colony)
    {
        final MinecraftServer server = player.getServer();
        if (server == null || colony == null)
        {
            return false;
        }
        final TutorialData.Player state = TutorialData.get(server).playerIfPresent(player.getUUID());
        return holdsFoundingWindow(enabled(), state != null && state.passe(), entry(server, colony).horsTuto());
    }

    private static void action(final IColony colony, @Nullable final ServerPlayer player, final String actionId)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null || !enabled())
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        if (entry.horsTuto())
        {
            return;
        }
        // No banner of its own for the first recruit any more (tuto-interface, consignes §2): the Académie closes by itself
        // and « garnison » is paid at the same instant, one announcement says it
        data.act(entry, actionId);
        advance(server, colony, player);
    }

    // --- Packets ---

    public static void onAction(final TutorialActionPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            handle(player, referenceColony(player), payload);
        }
    }

    /**
     * What the packet handler does once the player's town is known: the entry point GameTests call with a stand-in town.
     */
    public static void handle(final ServerPlayer player, @Nullable final IColony colony, final TutorialActionPayload action)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.player(player.getUUID());
        switch (action.kind())
        {
            case SKIP -> data.setPasse(state, true);
            case RESUME -> data.setPasse(state, false);
            case REPLAY -> data.replay(state);
            case SEEN ->
            {
                if (TIP_ID.matcher(action.id()).matches())
                {
                    data.see(state, action.id());
                }
            }
            case OUVRIR -> ouvrir(server, player, colony, action.id());
            case FIN_LUE -> finLue(server, player, colony);
            case SEUL -> seul(server, player, colony);
            case PRET -> Rivale.pret(player, colony);
        }
        if (colony != null && enabled())
        {
            // An objective with only windows to open (« diriger ») is paid by the first opening
            advance(server, colony, player);
        }
        sync(player, colony);
    }

    private static void ouvrir(final MinecraftServer server, final ServerPlayer player, @Nullable final IColony colony, final String type)
    {
        if (!enabled() || colony == null || !Parcours.fenetres().contains(type))
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.player(player.getUUID());
        final Parcours.Etat avant = etat(server, colony, player);
        if (!data.open(state, type))
        {
            return;
        }
        for (final Parcours.Objectif moved : Parcours.avances(avant, etat(server, colony, player)))
        {
            data.setDernierAvance(state, moved.id());
        }
    }

    /**
     * « Je joue seul »: « binome » is done for the town, by one of its members only.
     */
    private static void seul(final MinecraftServer server, final ServerPlayer player, @Nullable final IColony colony)
    {
        if (!enabled() || colony == null || !fr.kodistan.interregne.politics.Membership.isMember(colony, player.getUUID()))
        {
            return;
        }
        final TutorialData.Colony entry = entry(server, colony);
        if (!entry.horsTuto())
        {
            TutorialData.get(server).act(entry, Parcours.INVITATION);
        }
    }

    /**
     * The end card was read: the town's last action, paid once; the hooks of what comes after run for each player who reads
     * it, once.
     */
    private static void finLue(final MinecraftServer server, final ServerPlayer player, @Nullable final IColony colony)
    {
        if (!enabled() || colony == null)
        {
            return;
        }
        final Parcours.Objectif fin = Parcours.byId(Parcours.FIN);
        final Parcours.Etat etat = etat(server, colony, player);
        if (fin == null || !Parcours.ouvert(fin, etat) && !Parcours.fait(fin, etat))
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        if (!entry.horsTuto())
        {
            data.act(entry, Parcours.LUE);
        }
        if (data.setFinLue(data.player(player.getUUID()), true))
        {
            TutorialHooks.afterParcours(player, colony);
        }
    }

    // --- Reaching and paying ---

    /**
     * Pay what the town newly meets, remember which objective moved last, and send everyone the new state.
     *
     * @param player who caused it, if anyone: an objective with only windows to open pays for his windows
     * @return whether anything was paid.
     */
    public static boolean advance(final MinecraftServer server, final IColony colony, @Nullable final ServerPlayer player)
    {
        if (!enabled())
        {
            return false;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        if (entry.horsTuto())
        {
            return false;
        }
        final String key = RegionalTreasury.keyOf(colony);
        if (!entry.actions().contains(Parcours.INVITATION) && aSonBinome(colony))
        {
            data.act(entry, Parcours.INVITATION);
        }
        final Parcours.Etat etat = etat(server, colony, player);
        final Parcours.Etat avant = SEEN.get(key);
        boolean changed = false;
        if (avant != null)
        {
            for (final Parcours.Objectif moved : Parcours.avances(withOuverts(avant, etat.ouverts()), etat))
            {
                markMoved(server, colony, entry, moved.id());
            }
        }
        for (final Parcours.Objectif objectif : Parcours.aPayer(etat))
        {
            if (data.pay(entry, objectif.id()))
            {
                changed = true;
                pay(server, colony, entry, objectif.id());
                announce(server, colony, objectif);
            }
        }
        if (changed)
        {
            // The grievance to settle is there as soon as it is asked, not at the next round (naif-1b, 094-099: up
            // to 5 s with « Règle une doléance » on screen and nobody sick)
            doleance(server, colony, entry);
        }
        if (Parcours.termine(entry.payes()))
        {
            data.setFini(entry, true);
        }
        SEEN.put(key, etat(server, colony, null));
        syncColony(server, colony);
        return changed;
    }

    /**
     * Whether the town already has its pair (two members) or sent an invitation: « binome » needs nothing more. A stand-in
     * town of the GameTests may have no permissions: then not.
     */
    private static boolean aSonBinome(final IColony colony)
    {
        try
        {
            return fr.kodistan.interregne.politics.Membership.members(colony).size() >= 2
                     || fr.kodistan.interregne.politics.membres.Membres.aInvite(colony);
        }
        catch (final RuntimeException e)
        {
            return false;
        }
    }

    private static Parcours.Etat withOuverts(final Parcours.Etat etat, final java.util.Set<String> ouverts)
    {
        return new Parcours.Etat(etat.batiments(), etat.actions(), ouverts, etat.payes(), etat.vus(), etat.passe(), etat.fini());
    }

    /**
     * The objective the town moved last: the card of every online member follows it.
     */
    private static void markMoved(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final String objectifId)
    {
        final TutorialData data = TutorialData.get(server);
        data.setDernierAvance(entry, objectifId);
        for (final ServerPlayer member : members(server, colony))
        {
            data.setDernierAvance(data.player(member.getUUID()), objectifId);
        }
    }

    /**
     * Pay an objective's reward to the town: Couronnes to its treasury, crates to the Dépôt's reserve or the warehouse (a
     * waiting list when they don't fit), items to the warehouse, stock to its Mine.
     */
    static void pay(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final String objectifId)
    {
        final TutorialRewards.Reward reward = TutorialRewards.of(objectifId);
        final TutorialData data = TutorialData.get(server);
        if (reward.couronnes() > 0)
        {
            RegionalTreasury.get(server).credit(colony, reward.couronnes());
        }
        if (reward.caissesRegionDepot() > 0)
        {
            data.queueCrates(entry, DEPOT_QUEUE, reward.caissesRegionDepot());
        }
        reward.caissesEntrepot().forEach((crate, count) -> data.queueCrates(entry, crate, count));
        reward.objetsEntrepot().forEach((item, count) -> data.queueItems(entry, item, count));
        if (reward.stockMine() > 0)
        {
            final BuildingMineCouronnes mine = mineOf(colony);
            if (mine != null)
            {
                mine.setStockMilli(mine.stockMilli() + reward.stockMine() * MineTuning.MILLI);
            }
            else
            {
                InterregneMod.LOGGER.warn("Tutoriel : pas de Mine à couronnes construite dans {} pour son stock de départ", colony.getName());
            }
        }
        flushCrates(server, colony, entry);
    }

    /**
     * Try again to put the waiting crates and items where they go.
     *
     * @return whether some were stored.
     */
    public static boolean flushCrates(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry)
    {
        if (!entry.enAttente())
        {
            return false;
        }
        final TutorialData data = TutorialData.get(server);
        boolean stored = flushItems(data, colony, entry);
        for (final Map.Entry<String, Integer> waiting : new LinkedHashMap<>(entry.caissesEnAttente()).entrySet())
        {
            final String id = waiting.getKey();
            final int count = waiting.getValue();
            if (DEPOT_QUEUE.equals(id))
            {
                stored |= toDepot(server, colony, entry, count);
                continue;
            }
            final Crate crate = Crate.byId(id);
            if (crate == null)
            {
                InterregneMod.LOGGER.warn("Tutoriel : caisse inconnue « {} » retirée de la file de {}", id, colony.getName());
                data.unqueueCrates(entry, id, count);
                continue;
            }
            final int put = storeInWarehouse(colony, crate, count);
            if (put > 0)
            {
                data.unqueueCrates(entry, id, put);
                stored = true;
            }
        }
        return stored;
    }

    private static boolean flushItems(final TutorialData data, final IColony colony, final TutorialData.Colony entry)
    {
        boolean stored = false;
        for (final Map.Entry<String, Integer> waiting : new LinkedHashMap<>(entry.objetsEnAttente()).entrySet())
        {
            final String id = waiting.getKey();
            final int count = waiting.getValue();
            final ResourceLocation key = ResourceLocation.tryParse(id);
            final Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.get(key);
            if (item == Items.AIR)
            {
                InterregneMod.LOGGER.warn("Tutoriel : objet inconnu « {} » retiré de la file de {}", id, colony.getName());
                data.unqueueItems(entry, id, count);
                continue;
            }
            final int put = storeStack(colony, new ItemStack(item, count));
            if (put > 0)
            {
                data.unqueueItems(entry, id, put);
                stored = true;
            }
        }
        return stored;
    }

    private static int storeStack(final IColony colony, final ItemStack stack)
    {
        try
        {
            return CrateStores.storeStack(colony, stack);
        }
        catch (final RuntimeException e)
        {
            // A stand-in town of the GameTests has no warehouse tile entity: the items simply wait
            return 0;
        }
    }

    /**
     * The Dépôt's crates, of the region's type, into its reserve up to its cap; the rest waits for the warehouse. Nothing
     * moves while the town has no region or no built Dépôt.
     */
    private static boolean toDepot(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final int count)
    {
        final TutorialData data = TutorialData.get(server);
        final RegionData regions = RegionData.get(server);
        final Crate region;
        final IBuilding depot;
        try
        {
            region = regions.regionOf(colony);
            depot = DepotRegional.of(colony);
        }
        catch (final RuntimeException e)
        {
            return false;
        }
        if (region == null || depot == null)
        {
            return false;
        }
        final RegionData.Comptoir comptoir = regions.comptoir(colony);
        final int room = Math.max(0, Regions.reserveCap(depot.getBuildingLevel()) - comptoir.stock);
        final int put = Math.min(room, count);
        if (put > 0)
        {
            comptoir.stock += put;
            regions.touch();
        }
        data.unqueueCrates(entry, DEPOT_QUEUE, count);
        if (count > put)
        {
            data.queueCrates(entry, region.id(), count - put);
        }
        return true;
    }

    private static int storeInWarehouse(final IColony colony, final Crate crate, final int count)
    {
        try
        {
            return CrateStores.storeInWarehouse(colony, crate, count);
        }
        catch (final RuntimeException e)
        {
            // A stand-in town of the GameTests has no building manager: the crates simply wait
            return 0;
        }
    }

    @Nullable
    private static BuildingMineCouronnes mineOf(final IColony colony)
    {
        BuildingMineCouronnes best = null;
        for (final IBuilding building : buildings(colony))
        {
            if (building instanceof BuildingMineCouronnes mine && mine.getBuildingLevel() > 0
                  && (best == null || mine.getBuildingLevel() > best.getBuildingLevel()))
            {
                best = mine;
            }
        }
        return best;
    }

    /**
     * Tell the town's members who follow the tutorial that an objective is done and what it gave, as banners. The town
     * hall's level 2 and the end of the course get a big title too.
     */
    private static void announce(final MinecraftServer server, final IColony colony, final Parcours.Objectif objectif)
    {
        // The last of the objectives of « Fais grandir ta ville », whichever it is (naif-6: shown with the crates still to do)
        final Set<String> payes = entry(server, colony).payes();
        final List<String> avantFin = Parcours.byId(Parcours.FIN).apres();
        final boolean fin = avantFin.contains(objectif.id()) && payes.containsAll(avantFin);
        for (final ServerPlayer player : members(server, colony))
        {
            if (!follows(server, player))
            {
                continue;
            }
            if (Parcours.NIVEAU2.equals(objectif.id()))
            {
                banner(player, colony.getName() + " — niveau\u00A02", "Armée, commerce, murailles et carte débloqués", true);
            }
            if (!Parcours.FIN.equals(objectif.id()))
            {
                // The client knows a paid objective by this « ✓ » and finds it by its title (client Bandeaux.montrer): it plays
                // it as the change of task on the central plate. Neither is to change without changing the client
                banner(player, "✓ " + objectif.titre(), Parcours.FONDER.equals(objectif.id()) ? TutorialRewards.ligneFondation(tresorDeFondation())
                                                          : TutorialRewards.ligne(objectif.id(), aUnEntrepot(colony)), false);
            }
            else
            {
                // « Tutoriel terminé » was said after the victory (fin below)
                final String gain = TutorialRewards.ligne(objectif.id());
                if (gain != null && !gain.isEmpty())
                {
                    banner(player, "Récompense", gain, false);
                }
            }
            if (Parcours.DOLEANCES.equals(objectif.id()))
            {
                // Told, never asked: the circles may be late or none, so no objective waits for them
                banner(player, BandeauPayload.RESEAU, BandeauPayload.RESEAU_TEXTE, false);
            }
            if (fin)
            {
                // After the recap of the rival taken, which waits for its town to fall
                Effondrement.finApresBilan(server, player, colony.getName());
            }
        }
    }

    /** The Couronnes a new town starts with, 0 when the config is not loaded. */
    private static long tresorDeFondation()
    {
        try
        {
            return Config.FOUNDING_TREASURY.get();
        }
        catch (final IllegalStateException e)
        {
            return 0;
        }
    }

    /** Keeps « Règle une doléance » doable ({@link Doleance}). Who just fell sick is told by the Intendance's alert, once. */
    private static void doleance(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry)
    {
        Doleance.tenir(server, colony, entry, suiveurs(server, colony, Parcours.DOLEANCES));
    }

    /** The town's online members whose card is at this objective. */
    private static List<ServerPlayer> suiveurs(final MinecraftServer server, final IColony colony, final String objectifId)
    {
        return members(server, colony).stream().filter(player -> follows(server, player) && suit(server, colony, player, objectifId)).toList();
    }

    /**
     * Whether this player's card is at « Règle une doléance ». Level 2 bought early, what is left of act 2 comes first: a cure
     * paid meanwhile would not count, and one citizen after another would fall sick (Fable's review, T1).
     */
    public static boolean suitDoleance(final MinecraftServer server, final IColony colony, final ServerPlayer player)
    {
        return suit(server, colony, player, Parcours.DOLEANCES);
    }

    private static boolean suit(final MinecraftServer server, final IColony colony, final ServerPlayer player, final String objectifId)
    {
        final TutorialData.Colony entry = entry(server, colony);
        final Parcours.Etat etat = etat(server, colony, player);
        final Parcours.Objectif suivi = Parcours.suivi(etat, suivi(TutorialData.get(server).player(player.getUUID()), entry, etat, routePayable(player, colony)));
        return suivi != null && suivi.id().equals(objectifId);
    }

    static void banner(final ServerPlayer player, final String titre, final String sousTitre, final boolean grand)
    {
        PacketDistributor.sendToPlayer(player, new BandeauPayload(titre, sousTitre, grand));
    }

    /**
     * Whether the player follows the tutorial: on, not skipped.
     */
    private static boolean follows(final MinecraftServer server, final ServerPlayer player)
    {
        final TutorialData.Player state = TutorialData.get(server).playerIfPresent(player.getUUID());
        return enabled() && (state == null || !state.passe());
    }

    /**
     * Whether this player follows the tutorial and has no town yet: the moment of the free horse (ecurie.PremierCheval).
     */
    public static boolean suitSansVille(final ServerPlayer player)
    {
        return player.getServer() != null && follows(player.getServer(), player) && referenceColony(player) == null;
    }

    /** Whether this player is in the course: he follows it, and his town, if he has one, has not finished it. */
    static boolean enCours(final ServerPlayer player)
    {
        final MinecraftServer server = player.getServer();
        if (server == null || !follows(server, player))
        {
            return false;
        }
        final IColony colony = referenceColony(player);
        final TutorialData.Colony entry = colony == null ? null : entry(server, colony);
        return entry == null || !entry.horsTuto() && !entry.fini();
    }

    // --- Sync ---

    /**
     * Send the player where he stands, for his reference town (only when it changed since the last send).
     */
    public static void sync(final ServerPlayer player, @Nullable final IColony colony)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return;
        }
        final TutorialSyncPayload payload = payload(server, player, colony);
        if (!payload.equals(SENT.get(player.getUUID())))
        {
            SENT.put(player.getUUID(), payload);
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /**
     * What {@link #sync} sends: the player's state for this town.
     */
    public static TutorialSyncPayload payload(final MinecraftServer server, final ServerPlayer player, @Nullable final IColony colony)
    {
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.player(player.getUUID());
        final TutorialData.Colony entry = colony == null ? null : entry(server, colony);
        final Parcours.Etat etat = etat(server, colony, player);
        final boolean actif = enabled() && (entry == null || !entry.horsTuto());
        final Set<String> actions = new java.util.LinkedHashSet<>(etat.actions());
        if (Effondrement.finAttendue(server, player.getUUID()))
        {
            actions.add(Parcours.BILAN_ATTENDU);
        }
        return new TutorialSyncPayload(colony == null ? "" : RegionalTreasury.keyOf(colony), colony == null ? "" : colony.getName(), actif,
          state.passe(), etat.fini(), etat.batiments(), actions, etat.ouverts(), etat.payes(), etat.vus(),
          suivi(state, entry, etat, routePayable(player, colony)), entry == null ? 0 : entry.caissesEnAttenteTotal(), region(server, colony));
    }

    private static String region(final MinecraftServer server, @Nullable final IColony colony)
    {
        try
        {
            final Crate region = colony == null ? null : RegionData.get(server).regionOf(colony);
            return region == null ? "" : region.id();
        }
        catch (final RuntimeException e)
        {
            // A stand-in town of the GameTests
            return "";
        }
    }

    /**
     * The objective the card follows: the last one this player moved (a town's move moves every online member's), while
     * it is open, or what follows it in the trade with the Empire; else the town's last one; else none (the rules then take
     * the first open one).
     */
    static String suivi(final TutorialData.Player state, @Nullable final TutorialData.Colony entry, final Parcours.Etat etat, final boolean routePayable)
    {
        final Parcours.Objectif mine = Parcours.byId(state.dernierAvance());
        if (mine != null && Parcours.ouvert(mine, etat))
        {
            return mine.id();
        }
        final Parcours.Objectif suite = Parcours.suiteCommerce(mine, etat, routePayable);
        if (suite != null)
        {
            return suite.id();
        }
        final Parcours.Objectif town = entry == null ? null : Parcours.byId(entry.dernierAvance());
        return town != null && Parcours.ouvert(town, etat) ? town.id() : "";
    }

    private static boolean routePayable(final ServerPlayer player, @Nullable final IColony colony)
    {
        return colony != null && fr.kodistan.interregne.economy.TreasuryPayment.available(player, colony) >= Config.IMPERIAL_ROAD_COST.get();
    }

    public static void sync(final ServerPlayer player)
    {
        sync(player, referenceColony(player));
    }

    /**
     * Send every online member of the town (those whose reference town it is) where they stand.
     */
    public static void syncColony(final MinecraftServer server, final IColony colony)
    {
        members(server, colony).forEach(player -> sync(player, colony));
    }

    private static List<ServerPlayer> members(final MinecraftServer server, final IColony colony)
    {
        final String key = RegionalTreasury.keyOf(colony);
        final List<ServerPlayer> members = new ArrayList<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final IColony reference = referenceColony(player);
            if (reference != null && key.equals(RegionalTreasury.keyOf(reference)))
            {
                members.add(player);
            }
        }
        return members;
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && player.getServer() != null)
        {
            SENT.remove(player.getUUID());
            final IColony colony = referenceColony(player);
            if (colony != null && enabled())
            {
                flushCrates(player.getServer(), colony, entry(player.getServer(), colony));
            }
            sync(player, colony);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        SENT.remove(event.getEntity().getUUID());
        WAND_MISSING.remove(event.getEntity().getUUID());
    }

    /**
     * A world closed: what was remembered of its players and towns goes with it. Kept, the next world (solo, TutoMonde)
     * started with ticks far behind the last wand given, and none came back for hours (TUT-02).
     */
    @SubscribeEvent
    public static void onServerStopped(final net.neoforged.neoforge.event.server.ServerStoppedEvent event)
    {
        vider();
    }

    /** Forgets every player's and town's state in memory (the world stopped; GameTests). */
    public static void vider()
    {
        SENT.clear();
        SEEN.clear();
        WAND_MISSING.clear();
        WAND_GIVEN.clear();
    }

    @SubscribeEvent
    public static void onChangeDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            sync(player);
        }
    }

    /**
     * Every 100 ticks: what the towns newly meet (habitations placed have no event), waiting crates tried again, every
     * player's state sent if it changed, the wand given back.
     */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % EVERY != 0)
        {
            return;
        }
        final Map<String, IColony> towns = new LinkedHashMap<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final IColony colony = referenceColony(player);
            if (colony != null)
            {
                towns.putIfAbsent(RegionalTreasury.keyOf(colony), colony);
            }
            checkWand(player, server.getTickCount());
        }
        if (enabled())
        {
            towns.values().forEach(colony -> {
                final TutorialData.Colony entry = entry(server, colony);
                if (!entry.horsTuto())
                {
                    flushCrates(server, colony, entry);
                    doleance(server, colony, entry);
                    // After the crates still waiting have been stored: those of « niveau2 » are not missing
                    Amelioration.aider(server, colony, entry, suiveurs(server, colony, Parcours.AMELIORER));
                    advance(server, colony, null);
                }
            });
        }
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sync(player);
        }
    }

    // --- The wand ---

    /**
     * Give the build wand back to a player who has had none for {@link #WAND_ABSENT_TICKS} (inventory, cursor, open
     * container), at most once every {@link #WAND_COOLDOWN_TICKS}. Spectators and players of a town out of the tutorial are
     * left alone.
     *
     * @param now the server's tick count
     * @return whether a wand was given.
     */
    public static boolean checkWand(final ServerPlayer player, final long now)
    {
        // In an arena the inventory is put away and the kit is all he carries: a wand there would only fall to the floor (TUT-03)
        // Dead, he carries nothing yet: his things come back with him, and one more wand came with them after 10 s
        if (!enabled() || player.isSpectator() || player.isDeadOrDying() || player.getServer() == null || fr.kodistan.interregne.arena.ArenaDimensions.isArena(player.level()))
        {
            WAND_MISSING.remove(player.getUUID());
            return false;
        }
        final IColony colony = referenceColony(player);
        if (colony != null && entry(player.getServer(), colony).horsTuto())
        {
            return false;
        }
        final UUID id = player.getUUID();
        if (hasWand(player))
        {
            WAND_MISSING.remove(id);
            return false;
        }
        final long since = WAND_MISSING.computeIfAbsent(id, k -> now);
        final Long given = WAND_GIVEN.get(id);
        if (now - since < WAND_ABSENT_TICKS || given != null && now - given < WAND_COOLDOWN_TICKS)
        {
            return false;
        }
        final ItemStack wand = new ItemStack(BuiltInRegistries.ITEM.get(WAND));
        if (wand.isEmpty())
        {
            return false;
        }
        fr.kodistan.interregne.colony.Rangement.sceptre(player, wand, true);
        WAND_GIVEN.put(id, now);
        WAND_MISSING.remove(id);
        player.displayClientMessage(Component.literal("Voici un nouveau sceptre de bâtisseur."), true);
        return true;
    }

    /**
     * Forget when wands were given (GameTests).
     */
    public static void resetWand(final ServerPlayer player)
    {
        WAND_GIVEN.remove(player.getUUID());
        WAND_MISSING.remove(player.getUUID());
    }

    /** The build wand, AIR without its mod. */
    static Item baguette()
    {
        return BuiltInRegistries.ITEM.get(WAND);
    }

    static boolean hasWand(final ServerPlayer player)
    {
        final Item wand = baguette();
        if (wand == Items.AIR)
        {
            return true;
        }
        // By item only: a wand that was used carries data of its own
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            if (player.getInventory().getItem(i).is(wand))
            {
                return true;
            }
        }
        if (player.containerMenu.getCarried().is(wand))
        {
            return true;
        }
        for (final Slot slot : player.containerMenu.slots)
        {
            if (slot.getItem().is(wand))
            {
                return true;
            }
        }
        return false;
    }

    // --- Helpers ---

    @Nullable
    private static MinecraftServer serverOf(final IColony colony)
    {
        if (colony.getWorld() != null && colony.getWorld().getServer() != null)
        {
            return colony.getWorld().getServer();
        }
        return ServerLifecycleHooks.getCurrentServer();
    }

    private static boolean aUnEntrepot(final IColony colony)
    {
        return levels(colony, null).getOrDefault("warehouse", List.of()).stream().anyMatch(level -> level > 0);
    }

    static Collection<IBuilding> buildings(final IColony colony)
    {
        final IRegisteredStructureManager manager = colony.getBuildingManager();
        return manager == null || manager.getBuildings() == null ? List.of() : manager.getBuildings().values();
    }

    /**
     * The town's buildings by type id, with their levels, but {@code except}. Sites not finished yet are there at level 0:
     * they meet no level, but they count among the buildings placed (5 habitations).
     */
    static Map<String, List<Integer>> levels(final IColony colony, @Nullable final IBuilding except)
    {
        final Map<String, List<Integer>> levels = new HashMap<>();
        for (final IBuilding building : buildings(colony))
        {
            if (building != except)
            {
                levels.computeIfAbsent(Huts.id(building), k -> new ArrayList<>()).add(building.getBuildingLevel());
            }
        }
        return levels;
    }
}
