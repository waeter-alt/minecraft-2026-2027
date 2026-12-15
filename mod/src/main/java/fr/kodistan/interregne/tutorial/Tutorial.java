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
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.production.Huts;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.region.Regions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The tutorial's server side (conception tutoriel-1, sections 2 and 5): it decides what is done and pays the rewards.
 * <ul>
 *     <li>a building objective is reached by a real {@link BuildingConstructionModEvent} (BUILD or UPGRADE orders only:
 *     demolitions and repairs post it too), the level read on the building;</li>
 *     <li>the Récolte, the Filons and the first recruit by the hooks {@link #onRecolte}, {@link #onFilons} and
 *     {@link #onRecrutement} their handlers call;</li>
 *     <li>visits, first-open tutorials, skip, resume and replay by {@link TutorialActionPayload}, through
 *     {@link #handle}, which takes the colony explicitly so GameTests pass a stand-in colony.</li>
 * </ul>
 * Each colony's entry is keyed like the regional treasury and marked with the colony's center: MineColonies gives back the
 * id of a deleted colony, and a new colony under the same id has another center, so it never inherits a state. The first
 * time the server meets a colony, its existing buildings are read: the objectives they meet are reached without reward.
 * <p>
 * Every 100 ticks each online player's reference colony is worked out again (MineColonies has no permission event, so a
 * player added to a colony would otherwise wait for his next login), the objectives that count buildings placed are read
 * again (no MineColonies event when a hut is placed), visits with nothing left to visit are waived, and crates and items the
 * warehouse refused are tried again.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Tutorial
{
    private static final int EVERY = 100;

    /**
     * Key of the waiting list for the Dépôt's crates while the colony has no region yet: they go to its reserve once it
     * has one, not to the warehouse.
     */
    static final String DEPOT_QUEUE = "@depot";

    /**
     * Practical names of the steps, for the chat messages.
     */
    private static final Map<String, String> NAMES = Map.ofEntries(
      Map.entry(Parcours.HOTEL_DE_VILLE, "Hôtel de ville"),
      Map.entry(Parcours.HUB, "Hub de l'hôtel de ville"),
      Map.entry(Parcours.ENTREPOT, "Entrepôt"),
      Map.entry(Parcours.DEPOT, "Dépôt régional"),
      Map.entry(Parcours.RECOLTE, "Première Récolte"),
      Map.entry(Parcours.BANQUE, "Banque"),
      Map.entry(Parcours.MINE, "Mine à couronnes"),
      Map.entry(Parcours.FILONS, "Premiers Filons"),
      Map.entry(Parcours.RESIDENCE, "Habitation"),
      Map.entry(Parcours.RESTAURANT, "Restaurant"),
      Map.entry(Parcours.FERME, "Ferme"),
      Map.entry(Parcours.BUCHERON, "Bûcheron"),
      Map.entry(Parcours.POULAILLER, "Poulailler"),
      Map.entry(Parcours.HOTEL_DE_VILLE_2, "Hôtel de ville niveau 2"),
      Map.entry(Parcours.TAVERNE, "Taverne"),
      Map.entry(Parcours.RELAIS, "Relais commercial"),
      Map.entry(Parcours.CASERNE, "Caserne"),
      Map.entry(Parcours.TOUR_DE_GARDE, "Tour de garde"),
      Map.entry(Parcours.ACADEMIE, "Académie de combat"),
      Map.entry(Parcours.RECRUTEMENT, "Premier recrutement"),
      Map.entry(Parcours.FIN, "Fin du parcours"));

    /**
     * Each online player's reference colony as last sent ("" without one).
     */
    private static final Map<UUID, String> SENT = new HashMap<>();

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
        bus.subscribe(ColonyCreatedModEvent.class, event -> {
            final MinecraftServer server = serverOf(event.getColony());
            if (server != null)
            {
                TutorialData.get(server).reset(RegionalTreasury.keyOf(event.getColony()), repere(event.getColony()));
            }
        });
        bus.subscribe(ColonyDeletedModEvent.class, event -> {
            final MinecraftServer server = serverOf(event.getColony());
            if (server != null)
            {
                TutorialData.get(server).forget(RegionalTreasury.keyOf(event.getColony()));
            }
        });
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

    // --- Colonies ---

    /**
     * The colony's creation mark: its center, set at founding and never moved.
     */
    static String repere(final IColony colony)
    {
        final BlockPos center = colony.getCenter();
        return center == null ? "?" : center.getX() + "," + center.getY() + "," + center.getZ();
    }

    /**
     * The colony's entry. Met for the first time (or under a reused id), its existing buildings are read first: what they
     * already meet is reached, and marked rewarded so it never pays.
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
        final Set<String> already = Parcours.objectivesReachedBy(levels(colony, except));
        data.reachAll(entry, already);
        already.forEach(id -> data.reward(entry, id));
        updateFini(data, entry);
        return entry;
    }

    public static TutorialData.Colony entry(final MinecraftServer server, final IColony colony)
    {
        return entry(server, colony, null);
    }

    /**
     * A colony made by a test tool: no speed-up, no reward, no message.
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
     * The player's reference colony: the one he owns, else the first he is a member of, by id. Null without one.
     */
    @Nullable
    public static IColony referenceColony(final ServerPlayer player)
    {
        final List<IColony> colonies = new ArrayList<>(IColonyManager.getInstance().getAllColonies());
        colonies.sort(Comparator.comparingInt(IColony::getID).thenComparing(c -> c.getDimension().location().toString()));
        IColony member = null;
        for (final IColony colony : colonies)
        {
            final IPermissions permissions = colony.getPermissions();
            if (permissions == null)
            {
                continue;
            }
            if (player.getUUID().equals(permissions.getOwner()))
            {
                return colony;
            }
            if (member == null && permissions.isColonyMember(player))
            {
                member = colony;
            }
        }
        return member;
    }

    // --- Events ---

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
        if (server == null || !enabled())
        {
            return;
        }
        final int level = building.getBuildingLevel();
        if (level <= 0)
        {
            return;
        }
        final TutorialData.Colony entry = entry(server, colony, building);
        if (entry.horsTuto())
        {
            return;
        }
        // The whole colony, not only this building: the 5 habitations are counted on all of them (conception 2.5). The
        // building itself too, in case the manager does not list it yet
        final Set<String> reached = new HashSet<>(Parcours.objectivesReachedBy(levels(colony, null)));
        reached.addAll(Parcours.objectivesReachedBy(Huts.id(building), level));
        if (reach(server, colony, entry, reached))
        {
            syncColony(server, colony);
        }
    }

    /**
     * Hook of {@code DepotCollect}: the colony cashed its Dépôt's reserve, with the Récolte or without (conception 2.7).
     *
     * @param player who cashed, whose visit of the step is made too
     * @param bonus  whether it was with the Récolte's mini-game
     */
    public static void onRecolte(final IColony colony, @Nullable final ServerPlayer player, final boolean bonus)
    {
        firstAction(colony, player, Parcours.RECOLTE,
          bonus ? null : "La prochaine fois, essaie Récolter : un petit jeu qui ajoute un bonus.");
    }

    /**
     * Hook of {@code MineCollect}: the colony collected its Mine with the Filons' bonus.
     */
    public static void onFilons(final IColony colony, @Nullable final ServerPlayer player)
    {
        firstAction(colony, player, Parcours.FILONS, null);
    }

    /**
     * Hook of {@code Garrison.buy}, after a guard was really enlisted and paid: the colony's first recruit.
     */
    public static void onRecrutement(final IColony colony, @Nullable final ServerPlayer player)
    {
        firstAction(colony, player, Parcours.RECRUTEMENT, null);
    }

    /**
     * Whether founding must not open the town hall's window (conception 2.6, Duncan's point 4: no window ever opens by
     * itself during the tutorial; the player opens the hub from the hut block once the site is finished).
     *
     * @param enabled  the tutorial is on in the config
     * @param passe    the founder skipped the tutorial
     * @param horsTuto the colony is out of the tutorial (test tools)
     */
    public static boolean holdsFoundingWindow(final boolean enabled, final boolean passe, final boolean horsTuto)
    {
        return enabled && !passe && !horsTuto;
    }

    /**
     * {@link #holdsFoundingWindow(boolean, boolean, boolean)} for the player who just founded this colony. Called by
     * {@code CreateColonyMessageMixin} instead of sending MineColonies' {@code OpenBuildingUIMessage}.
     */
    public static boolean holdsFoundingWindow(final ServerPlayer player, @Nullable final IColony colony)
    {
        final MinecraftServer server = player.getServer();
        if (server == null || colony == null)
        {
            return false;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.playerIfPresent(player.getUUID());
        return holdsFoundingWindow(enabled(), state != null && state.passe(), entry(server, colony).horsTuto());
    }

    private static void firstAction(final IColony colony, @Nullable final ServerPlayer player, final String stepId, @Nullable final String hint)
    {
        final MinecraftServer server = serverOf(colony);
        if (server == null || !enabled())
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        if (player != null)
        {
            data.visit(data.player(player.getUUID()), stepId);
        }
        if (entry.horsTuto())
        {
            return;
        }
        final boolean first = reach(server, colony, entry, List.of(stepId));
        if (first && hint != null && player != null && !data.player(player.getUUID()).passe())
        {
            player.sendSystemMessage(Component.literal(hint).withStyle(ChatFormatting.GRAY));
        }
        syncColony(server, colony);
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
     * What the packet handler does once the player's colony is known: the entry point GameTests call with a stand-in colony.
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
                if (FirstOpen.isKnown(action.id()))
                {
                    data.see(state, action.id());
                }
            }
            case VISIT -> visit(server, player, colony, action.id());
            case FIN_LUE -> visit(server, player, colony, Parcours.FIN);
        }
        sync(player, colony);
    }

    private static void visit(final MinecraftServer server, final ServerPlayer player, @Nullable final IColony colony, final String stepId)
    {
        if (!enabled())
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.player(player.getUUID());
        final TutorialData.Colony entry = colony == null ? null : entry(server, colony);
        final Set<String> objectifs = entry == null ? Set.of() : entry.objectifs();
        if (!Parcours.acceptsVisit(stepId, objectifs, state.visites()))
        {
            return;
        }
        data.visit(state, stepId);
        final Parcours.Etape etape = Parcours.byId(stepId);
        if (colony != null && entry != null && !entry.horsTuto() && etape != null && !etape.hasObjective() && data.reward(entry, stepId))
        {
            pay(server, colony, entry, stepId);
            announce(server, colony, stepId);
        }
        if (Parcours.FIN.equals(stepId) && colony != null)
        {
            TutorialHooks.afterParcours(player, colony);
        }
        if (colony != null && etape != null && !etape.hasObjective())
        {
            // The colony's reward changed what the other members see too
            syncColony(server, colony);
        }
    }

    // --- Reaching and paying ---

    /**
     * Reach these objectives for the colony, paying each one's reward the first time.
     *
     * @return whether anything changed.
     */
    private static boolean reach(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final Collection<String> stepIds)
    {
        final TutorialData data = TutorialData.get(server);
        boolean changed = false;
        for (final String id : stepIds)
        {
            changed |= data.reach(entry, id);
            if (data.reward(entry, id))
            {
                changed = true;
                pay(server, colony, entry, id);
                announce(server, colony, id);
            }
        }
        updateFini(data, entry);
        return changed;
    }

    private static void updateFini(final TutorialData data, final TutorialData.Colony entry)
    {
        if (Parcours.objectivesDone(entry.objectifs()))
        {
            data.setFini(entry, true);
        }
    }

    /**
     * Pay a step's reward to the colony: Couronnes to its treasury, crates to the Dépôt's reserve or the warehouse (a
     * waiting list when they don't fit), stock to its Mine.
     */
    static void pay(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final String stepId)
    {
        final TutorialRewards.Reward reward = TutorialRewards.of(stepId);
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

    /**
     * The warehouse's starting items into its racks; what does not fit waits.
     */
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
            // A stand-in colony of the GameTests has no warehouse tile entity: the items simply wait
            return 0;
        }
    }

    /**
     * The Dépôt's crates, of the region's type, into its reserve up to its cap; the rest waits for the warehouse. Nothing
     * moves while the colony has no region or no built Dépôt.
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
            // A stand-in colony of the GameTests has no building manager: the crates simply wait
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
     * Tell the colony's members following the tutorial that a step is done, and what it gave.
     */
    private static void announce(final MinecraftServer server, final IColony colony, final String stepId)
    {
        final TutorialRewards.Reward reward = TutorialRewards.of(stepId);
        final StringBuilder text = new StringBuilder("Tutoriel : étape « ").append(NAMES.getOrDefault(stepId, stepId)).append(" » réussie.");
        if (reward.couronnes() > 0)
        {
            text.append(" +").append(reward.couronnes()).append(" Couronnes au trésor de la colonie.");
        }
        if (reward.caissesRegionDepot() > 0)
        {
            text.append(" +").append(reward.caissesRegionDepot()).append(" caisses dans la réserve du Dépôt.");
        }
        final int crates = reward.caissesEntrepot().values().stream().mapToInt(Integer::intValue).sum();
        if (crates > 0)
        {
            text.append(" +").append(crates).append(" caisses à l'entrepôt.");
        }
        final int items = reward.objetsEntrepot().values().stream().mapToInt(Integer::intValue).sum();
        if (items > 0)
        {
            text.append(" +").append(items).append(" objets rangés à l'entrepôt.");
        }
        if (reward.stockMine() > 0)
        {
            text.append(" +").append(reward.stockMine()).append(" Couronnes dans la Mine.");
        }
        final Component message = Component.literal(text.toString()).withStyle(ChatFormatting.GOLD);
        final TutorialData data = TutorialData.get(server);
        for (final ServerPlayer player : members(server, colony))
        {
            final TutorialData.Player state = data.playerIfPresent(player.getUUID());
            if (state == null || !state.passe())
            {
                player.sendSystemMessage(message);
            }
        }
    }

    // --- Sync ---

    /**
     * Send the player where he stands, for his reference colony.
     */
    public static void sync(final ServerPlayer player, @Nullable final IColony colony)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Player state = data.player(player.getUUID());
        final TutorialData.Colony entry = colony == null ? null : entry(server, colony);
        final Set<String> objectifs = entry == null ? Set.of() : entry.objectifs();
        final boolean actif = enabled() && (entry == null || !entry.horsTuto());
        final List<Parcours.Cible> accelerated = !enabled() || entry == null || entry.horsTuto() || entry.fini() ? List.of() : Parcours.accelerated(objectifs);
        final String key = colony == null ? "" : RegionalTreasury.keyOf(colony);
        SENT.put(player.getUUID(), key);
        PacketDistributor.sendToPlayer(player, new TutorialSyncPayload(key, actif, state.passe(), objectifs, state.visites(), state.vus(),
          accelerated, entry == null ? 0 : entry.caissesEnAttenteTotal()));
    }

    public static void sync(final ServerPlayer player)
    {
        sync(player, referenceColony(player));
    }

    /**
     * Send every online member of the colony (those whose reference colony it is) where they stand.
     */
    public static void syncColony(final MinecraftServer server, final IColony colony)
    {
        final String key = RegionalTreasury.keyOf(colony);
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final IColony reference = referenceColony(player);
            if (reference != null && key.equals(RegionalTreasury.keyOf(reference)))
            {
                sync(player, reference);
            }
        }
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
            final IColony colony = referenceColony(player);
            if (colony != null && enabled())
            {
                flushCrates(player.getServer(), colony, entry(player.getServer(), colony));
                waiveVisits(player, colony);
            }
            sync(player, colony);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        SENT.remove(event.getEntity().getUUID());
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
     * Every 100 ticks: a reference colony that changed is sent again, and waiting crates are tried again.
     */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % EVERY != 0)
        {
            return;
        }
        final Map<String, IColony> withCrates = new LinkedHashMap<>();
        final Map<String, IColony> counted = new LinkedHashMap<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final IColony colony = referenceColony(player);
            final String key = colony == null ? "" : RegionalTreasury.keyOf(colony);
            boolean resync = !key.equals(SENT.get(player.getUUID()));
            if (colony != null && enabled())
            {
                final TutorialData.Colony entry = TutorialData.get(server).colonyIfPresent(key);
                if (entry != null && entry.enAttente())
                {
                    withCrates.putIfAbsent(key, colony);
                }
                if (entry != null && !entry.horsTuto() && !entry.fini())
                {
                    counted.putIfAbsent(key, colony);
                }
                resync |= waiveVisits(player, colony);
            }
            if (resync)
            {
                sync(player, colony);
            }
        }
        counted.values().forEach(colony -> {
            // Habitations placed (sites included) reach their step without any construction event
            if (reach(server, colony, entry(server, colony), Parcours.objectivesReachedBy(levels(colony, null))))
            {
                syncColony(server, colony);
            }
        });
        withCrates.values().forEach(colony -> {
            if (flushCrates(server, colony, entry(server, colony)))
            {
                syncColony(server, colony);
            }
        });
    }

    /**
     * The player's current visits held as done while the colony has no building left of their type (demolished): never a
     * player stuck with « Passer le tuto » as the only way out (conception 2.5, {@link Parcours#visitWaived}). A colony whose
     * building manager answers nothing (not loaded) waives nothing.
     *
     * @return whether a visit was waived.
     */
    public static boolean waiveVisits(final ServerPlayer player, final IColony colony)
    {
        final MinecraftServer server = player.getServer();
        final IRegisteredStructureManager manager = colony.getBuildingManager();
        if (server == null || !enabled() || manager == null || manager.getBuildings() == null)
        {
            return false;
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony entry = entry(server, colony);
        final TutorialData.Player state = data.player(player.getUUID());
        if (entry.horsTuto() || state.passe())
        {
            return false;
        }
        final Map<String, List<Integer>> buildings = levels(colony, null);
        boolean waived = false;
        Parcours.Etape current = Parcours.current(entry.objectifs(), state.visites());
        while (current != null && Parcours.visitWaived(current, entry.objectifs(), buildings))
        {
            data.visit(state, current.id());
            waived = true;
            current = Parcours.current(entry.objectifs(), state.visites());
        }
        return waived;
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

    private static Collection<IBuilding> buildings(final IColony colony)
    {
        final IRegisteredStructureManager manager = colony.getBuildingManager();
        return manager == null || manager.getBuildings() == null ? List.of() : manager.getBuildings().values();
    }

    /**
     * The colony's buildings by type id, with their levels, but {@code except}. Sites not finished yet are there at level 0:
     * they meet no level, but they count among the buildings placed (5 habitations) and are still there to be visited.
     */
    private static Map<String, List<Integer>> levels(final IColony colony, @Nullable final IBuilding except)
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
