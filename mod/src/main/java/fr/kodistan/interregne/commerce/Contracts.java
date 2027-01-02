package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.services.Appraisal;
import fr.kodistan.interregne.cite.services.HdvLedger;
import fr.kodistan.interregne.cite.services.ResaleStock;
import fr.kodistan.interregne.economy.PaiementVille;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateSink;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The trade contracts between colonies and the caravans they send.
 * <p>
 * A seller's member makes an offer from the colony's Relais commercial; a member of the allied buyer accepts it. The
 * crates leave the seller's warehouse and the price leaves the buyer's treasury at that moment; the caravan walks the
 * road between the two colonies, on paper while no player is near and as a real animal when one is. On arrival the crates
 * go to the buyer's warehouse and the price to the seller's treasury. If the alliance breaks on the way, the crates go
 * back to the seller and the price to the buyer; if the caravan is killed, the crates are lost to whoever kills it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Contracts extends SavedData
{
    public static final String PUPPET_TAG = "interregne_caravan";
    /**
     * The large cart of a caravan's draft horse: a tag of its own, so counting PUPPET_TAG still counts the animal and its
     * driver.
     */
    public static final String CART_TAG = "interregne_caravan_cart";
    /** For the GameTests only: the next caravans shown get the mule even with Icy's Better Horses there. */
    public static boolean muleForcee;
    public static final int MAX_QUANTITY = 256;
    /** Highest price per crate: far above any market price, and MAX_QUANTITY times it stays far from overflowing. */
    public static final long MAX_UNIT_PRICE = 1_000_000L;

    private static final String NAME = "interregne_contracts";
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_commerce", Comparator.comparingLong(ChunkPos::toLong), 20 * 10);

    private final List<Contract> contracts = new ArrayList<>();
    private long nextId = 1;
    /** The towns the Empire has already given its free crate. */
    private final java.util.Set<Integer> offresPrises = new java.util.TreeSet<>();

    public static Contracts get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Contracts::new, Contracts::load, null), NAME);
    }

    public List<Contract> all()
    {
        return contracts;
    }

    @Nullable
    public Contract byId(final long id)
    {
        for (final Contract contract : contracts)
        {
            if (contract.id == id)
            {
                return contract;
            }
        }
        return null;
    }

    /**
     * Every contract a colony is part of, as seller or as buyer.
     */
    /** Whether a caravan on the road still has one of these cells ahead of it, on the way back included. */
    public boolean parcourt(final java.util.function.Predicate<BlockPos> cellule)
    {
        for (final Contract contract : contracts)
        {
            if (contract.state != Contract.TRANSIT)
            {
                continue;
            }
            final boolean revient = (contract.imperial() || contract.achatImperial()) && contract.phase == Contract.ALLER;
            for (int i = revient ? 0 : (int) contract.progress; i < contract.path.length; i++)
            {
                if (cellule.test(contract.cell(i)))
                {
                    return true;
                }
            }
        }
        return false;
    }

    public List<Contract> of(final int colony)
    {
        final List<Contract> list = new ArrayList<>();
        for (final Contract contract : contracts)
        {
            if (contract.seller == colony || contract.buyer == colony)
            {
                list.add(contract);
            }
        }
        return list;
    }

    /**
     * The places a colony's contracts take at its Relais: a cart walking home empty after a sale takes none, nor does
     * the crate the Empire offered.
     */
    public int occupied(final int colony)
    {
        return (int) of(colony).stream().filter(contract -> !contract.retourAVide() && !contract.offerte).count();
    }

    // ------------------------------------------------------------------ rules

    /**
     * The level of a colony's Relais commercial, 0 while none is built.
     */
    public static int relaisLevel(final IColony colony)
    {
        int best = 0;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof BuildingRelaisCommercial)
            {
                best = Math.max(best, building.getBuildingLevel());
            }
        }
        return best;
    }

    /** Contracts each level of the Relais adds. */
    public static final int PAR_NIVEAU = 2;

    /**
     * How many contracts a colony may have at once, offers and caravans together.
     */
    public static int capacity(final IColony colony)
    {
        return relaisLevel(colony) * PAR_NIVEAU;
    }

    /**
     * Whether two colonies may trade: allied, and a road joins them.
     */
    public static boolean mayTrade(final MinecraftServer server, final int a, final int b)
    {
        return Alliances.get(server).areAllied(a, b) && RouteRegistry.get(server).pathBetween(a, b) != null;
    }

    /**
     * @return a refusal for the player, or null once the offer is made.
     */
    @Nullable
    public String offer(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony seller, final IColony buyer, final Crate crate, final int quantity,
      final long unitPrice)
    {
        return offer(player, server, seller, buyer, crate, quantity, unitPrice, 0);
    }

    /**
     * @param escort the escort tier the seller buys for this contract, 0 for none; paid now, refunded if the offer is withdrawn
     * @return a refusal for the player, or null once the offer is made.
     */
    @Nullable
    public String offer(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony seller, final IColony buyer, final Crate crate, final int quantity,
      final long unitPrice, final int escort)
    {
        if (player != null && !Membership.isMember(seller, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        if (seller.getID() == buyer.getID())
        {
            return "Choisis une autre ville.";
        }
        // Before anything else: a forged price made quantity * price overflow, a negative total the buyer "paid" for free
        if (quantity < 1 || quantity > MAX_QUANTITY || unitPrice < 1 || unitPrice > MAX_UNIT_PRICE)
        {
            return "Quantité ou prix invalide.";
        }
        if (relaisLevel(seller) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        if (!mayTrade(server, seller.getID(), buyer.getID()))
        {
            return "Il faut une alliance et une route entre les deux villes (onglet Diplomatie de l'hôtel de ville).";
        }
        if (CrateStores.warehouse(buyer) == null)
        {
            // Without one the caravan would wait at the buyer's door forever
            return buyer.getName() + " n'a pas d'Entrepôt pour recevoir les caisses.";
        }
        if (occupied(seller.getID()) >= capacity(seller))
        {
            return "Trop de contrats en cours : améliore le Relais commercial ou attends.";
        }
        if (stock(seller, crate) < quantity)
        {
            return "L'entrepôt n'a pas assez de " + crate.displayName().toLowerCase() + ".";
        }
        if (escort < 0 || escort > Escort.maxTier(relaisLevel(seller)))
        {
            return "Ton Relais commercial ne permet pas cette escorte (palier " + Escort.maxTier(relaisLevel(seller)) + " au plus).";
        }
        final Contract contract = new Contract(nextId++, seller.getID(), buyer.getID(), crate.id(), quantity, unitPrice);
        if (escort > 0)
        {
            final long cost = Escort.cost(escort);
            final TreasuryPayment payment = player != null ? TreasuryPayment.pay(player, seller, cost)
                                              : RegionalTreasury.get(server).spend(seller, cost) ? new TreasuryPayment(cost, 0) : null;
            if (payment == null)
            {
                nextId--;
                return "L'escorte de palier " + escort + " coûte " + cost + " (Trésor et couronnes sur toi).";
            }
            contract.escort = escort;
            contract.escortFromTreasury = payment.fromTreasury();
            contract.escortFromPurse = payment.fromPurse();
            contract.escortPayer = player == null ? null : player.getUUID();
        }
        contracts.add(contract);
        setDirty();
        Diplomacy.notifyMembers(server, buyer, seller.getName() + " te propose un contrat : " + quantity + " × " + crate.displayName().toLowerCase()
                                                 + " pour " + quantity * unitPrice + ". Réponds-lui depuis ton Relais commercial.");
        return null;
    }

    /**
     * The buyer accepts: pay, load the caravan, send it.
     *
     * @return a refusal, or null once the caravan has left.
     */
    @Nullable
    public String accept(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony buyer, final long id)
    {
        final Contract contract = byId(id);
        if (contract == null || contract.state != Contract.OFFER || contract.buyer != buyer.getID())
        {
            return "Cette offre n'existe plus.";
        }
        if (player != null && !Membership.isMember(buyer, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        final IColony seller = IColonyManager.getInstance().getColonyByWorld(contract.seller, server.overworld());
        final Crate crate = Crate.byId(contract.crate);
        if (seller == null || crate == null)
        {
            return "La ville vendeuse n'existe plus.";
        }
        if (relaisLevel(buyer) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        if (CrateStores.warehouse(buyer) == null)
        {
            return "Il faut un Entrepôt construit pour recevoir les caisses.";
        }
        if (!mayTrade(server, contract.seller, contract.buyer))
        {
            return "Il n'y a plus d'alliance ou de route entre vos villes.";
        }
        if (stock(seller, crate) < contract.quantity)
        {
            return seller.getName() + " n'a plus assez de caisses en réserve.";
        }
        final TreasuryPayment payment = player != null ? TreasuryPayment.pay(player, buyer, contract.total())
                                          : RegionalTreasury.get(server).spend(buyer, contract.total()) ? new TreasuryPayment(contract.total(), 0) : null;
        if (payment == null)
        {
            return "Il te faut " + contract.total() + " (Trésor et couronnes sur toi).";
        }
        final int taken = CrateStores.extract(racks(seller), crate, contract.quantity);
        if (taken < contract.quantity)
        {
            // Never lose crates: put back what came out, give the money back
            CrateStores.storeInWarehouse(seller, crate, taken);
            if (player != null)
            {
                payment.refund(player, buyer);
            }
            else
            {
                RegionalTreasury.get(server).credit(buyer, contract.total());
            }
            return "L'entrepôt de " + seller.getName() + " n'a pas pu fournir les caisses.";
        }
        final IBuilding warehouse = CrateStores.warehouse(seller);
        if (warehouse != null)
        {
            warehouse.markDirty();
        }
        final BlockPos[] path = RouteRegistry.get(server).pathBetween(contract.seller, contract.buyer);
        contract.path = new long[path.length];
        for (int i = 0; i < path.length; i++)
        {
            contract.path[i] = path[i].asLong();
        }
        contract.escrow = contract.total();
        contract.prixBourse = payment.fromPurse();
        contract.payeur = player == null ? null : player.getUUID();
        contract.progress = 0;
        contract.left = contract.quantity;
        contract.swordsmenLeft = Escort.swordsmen(contract.escort);
        contract.archersLeft = Escort.archers(contract.escort);
        contract.state = Contract.TRANSIT;
        aPied(contract);
        setDirty();
        final String what = contract.quantity + " × " + crate.displayName().toLowerCase();
        Diplomacy.notifyMembers(server, seller, "La caravane de " + what + " part vers " + buyer.getName() + ".");
        Diplomacy.notifyMembers(server, buyer, "Contrat accepté : " + what + " de " + seller.getName() + " arrivent par la route.");
        // The caravan is the seller's, whoever clicked: no step of the tutorial, only « a caravan left »
        ImperialRoutes.tuto(seller, () -> Tutorial.onCaravane(seller, null, null));
        return null;
    }

    /**
     * The seller withdraws an offer, or the buyer declines it. A caravan on its way cannot be called back.
     */
    @Nullable
    public String cancel(@Nullable final ServerPlayer player, final IColony colony, final long id)
    {
        final Contract contract = byId(id);
        if (contract == null || contract.state != Contract.OFFER || (contract.seller != colony.getID() && contract.buyer != colony.getID()))
        {
            return "Cette offre n'existe plus.";
        }
        if (player != null && !Membership.isMember(colony, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        contracts.remove(contract);
        refundEscort(player, colony, contract, colony.getWorld() instanceof ServerLevel level ? level.getServer() : null);
        setDirty();
        return null;
    }

    /**
     * An offer that never left gives its escort money back: to the treasury and to the purse of the member who paid it
     * when the seller withdraws and that member is online, to the seller's treasury in every other case (the buyer
     * declines, the alliance breaks, the payer is away).
     */
    private static void refundEscort(@Nullable final ServerPlayer player, @Nullable final IColony answering, final Contract contract, @Nullable final MinecraftServer server)
    {
        refundEscort(player, answering, contract, server, id -> answering != null && answering.getID() == id ? answering
          : server == null ? null : IColonyManager.getInstance().getColonyByWorld(id, server.overworld()));
    }

    private static void refundEscort(@Nullable final ServerPlayer player, @Nullable final IColony answering, final Contract contract, @Nullable final MinecraftServer server,
      final java.util.function.IntFunction<IColony> colonies)
    {
        if (contract.escortPaid() <= 0 || server == null)
        {
            return;
        }
        final IColony seller = colonies.apply(contract.seller);
        if (seller == null)
        {
            return;
        }
        // The purse part goes back to whoever paid it, when online; not to another member who withdraws the offer
        final ServerPlayer payer = contract.escortPayer == null ? player : server.getPlayerList().getPlayer(contract.escortPayer);
        if (player != null && answering != null && answering.getID() == contract.seller && payer != null)
        {
            RegionalTreasury.get(server).credit(seller, contract.escortFromTreasury);
            new TreasuryPayment(0, contract.escortFromPurse).refund(payer, seller);
        }
        else
        {
            RegionalTreasury.get(server).credit(seller, contract.escortPaid());
        }
        contract.escortFromTreasury = 0;
        contract.escortFromPurse = 0;
    }

    /**
     * Cancels every contract between two colonies, as a broken alliance does on the next tick: offers give the escort
     * money back, caravans on the road disappear, the buyer gets the price back and the crates return to the seller.
     */
    public void cancelBetween(final MinecraftServer server, final int a, final int b)
    {
        cancelIf(server, contract -> contract.seller == a && contract.buyer == b || contract.seller == b && contract.buyer == a,
          id -> IColonyManager.getInstance().getColonyByWorld(id, server.overworld()));
    }

    /**
     * Cancels every contract of a colony that no longer exists. Same rule as a broken alliance: the buyer still there is
     * refunded, the crates go back to the seller still there and are lost when the seller is the one gone.
     */
    public void cancelOf(final MinecraftServer server, final int colony)
    {
        cancelOf(server, colony, id -> IColonyManager.getInstance().getColonyByWorld(id, server.overworld()));
    }

    /**
     * {@link #cancelOf(MinecraftServer, int)} with the colonies found by {@code colonies}, which answers null for a colony that is gone.
     */
    public void cancelOf(final MinecraftServer server, final int colony, final java.util.function.IntFunction<IColony> colonies)
    {
        cancelIf(server, contract -> contract.seller == colony || contract.buyer == colony, colonies);
    }

    /** Every colony id the contracts mention. */
    public java.util.Set<Integer> colonyIds()
    {
        final java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (final Contract contract : contracts)
        {
            ids.add(contract.seller);
            ids.add(contract.buyer);
        }
        return ids;
    }

    private void cancelIf(final MinecraftServer server, final java.util.function.Predicate<Contract> which, final java.util.function.IntFunction<IColony> colonies)
    {
        final ServerLevel level = server.overworld();
        boolean changed = false;
        for (final Iterator<Contract> it = contracts.iterator(); it.hasNext(); )
        {
            final Contract contract = it.next();
            if (!which.test(contract))
            {
                continue;
            }
            if (contract.state == Contract.OFFER)
            {
                refundEscort(null, null, contract, server, colonies);
            }
            else
            {
                abort(server, level, contract, colonies);
            }
            it.remove();
            changed = true;
        }
        if (changed)
        {
            setDirty();
        }
    }

    public static int stockOf(final IColony colony, final Crate crate)
    {
        return stock(colony, crate);
    }

    private static int stock(final IColony colony, final Crate crate)
    {
        return CrateStores.count(racks(colony), crate);
    }

    /**
     * The warehouse racks, loading the warehouse's chunk first: a colony far from every player still trades.
     */
    @Nullable
    private static net.neoforged.neoforge.items.IItemHandler racks(final IColony colony)
    {
        loadWarehouse(colony);
        return CrateStores.warehouseRacks(colony);
    }

    /**
     * Files crates in a colony's warehouse, loading its chunk first.
     *
     * @return how many were stored.
     */
    public static int store(final IColony colony, final Crate crate, final int count)
    {
        loadWarehouse(colony);
        return CrateStores.storeInWarehouse(colony, crate, count);
    }

    private static void loadWarehouse(final IColony colony)
    {
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return;
        }
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof IWareHouse)
            {
                keepLoaded(level, building.getPosition());
                return;
            }
        }
    }

    private static void keepLoaded(final ServerLevel level, final BlockPos pos)
    {
        final ChunkPos chunk = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(TICKET, chunk, 1, chunk);
        level.getChunk(chunk.x, chunk.z);
    }

    // ------------------------------------------------------------------ the road

    private static final int CHECK_EVERY = 20;
    /** Delivery checks (every 5 s) with no warehouse at the buyer's before the caravan turns back. */
    private static final int NO_WAREHOUSE_CHECKS = 3;

    /** The soldiers of an escort; PUPPET_TAG marks the mule and its driver. */
    public static final String ESCORT_TAG = "interregne_escort";

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        final ServerLevel level = server.overworld();
        if (level == null)
        {
            return;
        }
        final Contracts contracts = get(server);
        if (contracts.contracts.isEmpty())
        {
            return;
        }
        final double step = Config.CARAVAN_BLOCKS_PER_SECOND.get() / 20.0;
        final boolean check = server.getTickCount() % CHECK_EVERY == 0;
        boolean changed = false;
        for (final Iterator<Contract> it = contracts.contracts.iterator(); it.hasNext(); )
        {
            final Contract contract = it.next();
            if (contract.state == Contract.TRANSIT && contracts.traverser(level, contract, check, id -> IColonyManager.getInstance().getColonyByWorld(id, level)))
            {
                changed |= check;
                continue;
            }
            if (contract.imperial() || contract.achatImperial())
            {
                // The Empire needs no alliance: its caravans have a road of their own and never turn back
                if (contracts.tickImperial(server, level, contract, step, check))
                {
                    it.remove();
                }
                changed |= check;
                continue;
            }
            if (contract.state == Contract.OFFER)
            {
                if (check && !mayTrade(server, contract.seller, contract.buyer))
                {
                    refundEscort(null, null, contract, server);
                    it.remove();
                    changed = true;
                }
                continue;
            }
            // On its way already: a road closed under it is still there until it is past
            if (check && !Alliances.get(server).areAllied(contract.seller, contract.buyer))
            {
                contracts.abort(server, level, contract);
                it.remove();
                changed = true;
                continue;
            }
            if (contract.state == Contract.TRANSIT)
            {
                contract.engaged = contracts.updateEngaged(level, contract);
                // A soldier is fighting: the caravan waits for the fight to end
                if (!contract.engaged)
                {
                    contract.progress = Math.min(contract.path.length - 1, contract.progress + step);
                }
                if (contract.progress >= contract.path.length - 1)
                {
                    contract.state = Contract.WAITING;
                    contracts.arrive(level, contract);
                    changed = true;
                }
                else if (check)
                {
                    contracts.showOrHide(server, level, contract, playerNear(level, contract.cell((int) contract.progress)));
                    changed = true;
                }
            }
            if (contract.state == Contract.WAITING)
            {
                contracts.holdAtGate(level, contract);
            }
            if (contract.state == Contract.WAITING && check && server.getTickCount() % (CHECK_EVERY * 5) == 0 && contracts.deliver(server, level, contract))
            {
                it.remove();
                changed = true;
            }
            else if (contract.state == Contract.TRANSIT && !check)
            {
                contracts.movePuppet(level, contract);
            }
        }
        if (changed)
        {
            contracts.setDirty();
        }
    }

    /** Longest wait for a way across a town: after it the caravan goes by the edge of its land, as if there were none. */
    private static final int ATTENTE_MAX = 20 * 20;
    /** Cells before the town where its way in is asked for, so that the caravan finds it ready. */
    private static final int ENTREE_AVANT = 45;

    /** This caravan, just sent, forms at the Relais and walks to the road; between two towns it also walks to the other Relais. */
    public static void aPied(final Contract contract)
    {
        contract.aPied = true;
        contract.sortie = true;
        contract.entree = !contract.imperial() && !contract.achatImperial();
    }

    /**
     * The two ends of the caravan's way that lie in a town. The road stops at the edge of the land: what is between it and the
     * Relais is walked over the ground, and by the edge alone when no way is found, so that a caravan always gets there.
     * Public for the GameTests.
     *
     * @return true while it waits for a way: it does not move on this tick
     */
    public boolean traverser(final ServerLevel level, final Contract contract, final boolean check, final java.util.function.IntFunction<IColony> colonies)
    {
        if (contract.sortie)
        {
            final IColony ville = colonies.apply(contract.achatImperial() ? contract.buyer : contract.seller);
            final long[] chemin = ville == null ? null : Traversees.demander(level, ville, contract.cell(0));
            if (chemin == Traversees.EN_COURS && ++contract.attente < ATTENTE_MAX)
            {
                return true;
            }
            contract.attente = 0;
            contract.sortie = false;
            if (chemin != null && chemin.length > 0)
            {
                final long[] path = java.util.Arrays.copyOf(chemin, chemin.length + contract.path.length);
                System.arraycopy(contract.path, 0, path, chemin.length, contract.path.length);
                contract.path = path;
                contract.dansDepart = chemin.length;
            }
            setDirty();
            // The whole of it is seen leaving, not half a second later
            showOrHide(level.getServer(), level, contract, playerNear(level, contract.cell(0)));
            return false;
        }
        final int bord = contract.path.length - 1 - contract.dansArrivee;
        if (!contract.entree || contract.progress < bord - ENTREE_AVANT)
        {
            return false;
        }
        final IColony ville = colonies.apply(contract.imperial() ? contract.seller : contract.buyer);
        if (contract.dansArrivee > 0 && ville != null)
        {
            if (contract.progress < bord - 1.5)
            {
                return false;
            }
            if (Traversees.tient(level, ville, java.util.Arrays.copyOfRange(contract.path, bord + 1, contract.path.length)))
            {
                contract.entree = false;
                return false;
            }
        }
        final long[] aller = ville == null ? null : Traversees.demander(level, ville, contract.cell(bord));
        if (aller == Traversees.EN_COURS && ++contract.attente < ATTENTE_MAX)
        {
            if (contract.progress < bord - 1.5)
            {
                return false;
            }
            if (check)
            {
                showOrHide(level.getServer(), level, contract, playerNear(level, contract.cell((int) contract.progress)));
            }
            else
            {
                movePuppet(level, contract);
            }
            return true;
        }
        final int dedans = aller == null ? 0 : aller.length;
        final long[] path = java.util.Arrays.copyOf(contract.path, bord + 1 + dedans);
        for (int i = 0; i < dedans; i++)
        {
            path[bord + 1 + i] = aller[dedans - 1 - i];
        }
        contract.path = path;
        contract.dansArrivee = dedans;
        contract.attente = 0;
        contract.entree = false;
        setDirty();
        return false;
    }

    /**
     * Puts the caravan's animal on the road when a player is near, removes it when none is.
     */
    private static boolean playerNear(final ServerLevel level, final BlockPos at)
    {
        final double distance = Config.CARAVAN_SHOW_DISTANCE.get();
        for (final ServerPlayer player : level.players())
        {
            if (player.distanceToSqr(at.getX(), player.getY(), at.getZ()) < distance * distance)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Public so the game tests can drive it without a real player.
     */
    public void showOrHide(final MinecraftServer server, final ServerLevel level, final Contract contract, final boolean near)
    {
        final BlockPos at = contract.cell((int) contract.progress);
        if (!near || !level.isLoaded(at))
        {
            removePuppet(level, contract);
            return;
        }
        final IColony seller = IColonyManager.getInstance().getColonyByWorld(contract.seller, level);
        final IColony buyer = IColonyManager.getInstance().getColonyByWorld(contract.buyer, level);
        final String name = caravanName(contract, seller, buyer);

        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (animal == null || !animal.isAlive())
        {
            discard(level, contract.cart);
            contract.cart = null;
            final net.minecraft.world.entity.animal.horse.AbstractHorse fresh = freshAnimal(level);
            if (fresh == null)
            {
                return;
            }
            fresh.setNoAi(true);
            fresh.setSilent(true);
            fresh.setPersistenceRequired();
            fresh.setTamed(true);
            fresh.addTag(PUPPET_TAG);
            fresh.setCustomName(net.minecraft.network.chat.Component.literal(name));
            fresh.setCustomNameVisible(true);
            contract.puppet = fresh.getUUID();
            // positioned before joining the world: at (0,0,0) it lands in a chunk that is usually unloaded and the caravan never shows
            place(fresh, spotAt(contract, contract.progress));
            level.addFreshEntity(fresh);
        }
        hitch(level, contract);

        final Entity driver = contract.driver == null ? null : level.getEntity(contract.driver);
        if (driver == null || !driver.isAlive())
        {
            final EntConducteur fresh = CaravanEntities.CONDUCTEUR.get().create(level);
            if (fresh != null)
            {
                fresh.setNoAi(true);
                fresh.setSilent(true);
                fresh.addTag(PUPPET_TAG);
                contract.driver = fresh.getUUID();
                // Beside the horse from the start: moved there afterwards, the client shows it sliding, partly backwards
                placeDriver(level, fresh, spotAt(contract, contract.progress));
                level.addFreshEntity(fresh);
            }
        }

        // The soldiers still alive: the dead stay dead, the missing (a chunk unloaded) are put back
        contract.escorts.removeIf(id -> {
            final Entity soldier = level.getEntity(id);
            return soldier == null || !soldier.isAlive();
        });
        int swordsmen = 0;
        int archers = 0;
        for (final UUID id : contract.escorts)
        {
            if (level.getEntity(id) instanceof EntEscorte soldier)
            {
                if (soldier.isArcher())
                {
                    archers++;
                }
                else
                {
                    swordsmen++;
                }
            }
        }
        for (int i = swordsmen; i < contract.swordsmenLeft; i++)
        {
            spawnSoldier(level, contract, false, i);
        }
        for (int i = archers; i < contract.archersLeft; i++)
        {
            spawnSoldier(level, contract, true, contract.swordsmenLeft + i);
        }
        // Even when nothing was added: the horse's own tick has just pulled it back up to 4 blocks (CartRig.freezeWhenUnridden)
        // and the client is told where it stands before the next tick, so a tick that does not place it is a step back
        movePuppet(level, contract);
    }

    /**
     * A caravan's animal, not in the world yet: a draft horse harnessed to the large cart when Icy's Better Horses is
     * there, else the mule with its saddle and chest.
     */
    @Nullable
    private static net.minecraft.world.entity.animal.horse.AbstractHorse freshAnimal(final ServerLevel level)
    {
        if (fr.kodistan.interregne.ecurie.Montures.disponible() && !muleForcee)
        {
            final net.minecraft.world.entity.animal.horse.AbstractHorse horse = CaravanEntities.Chariots.cheval(level);
            if (horse != null)
            {
                return horse;
            }
        }
        final net.minecraft.world.entity.animal.horse.Mule mule = EntityType.MULE.create(level);
        if (mule != null)
        {
            mule.setChest(true);
            mule.getSlot(400).set(new ItemStack(net.minecraft.world.item.Items.SADDLE));
        }
        return mule;
    }

    /**
     * The draft horse's cart, made when the horse has just joined the world or the cart has gone (a chunk, the mod's own
     * tidying). Nothing for a mule.
     */
    private static void hitch(final ServerLevel level, final Contract contract)
    {
        if (!fr.kodistan.interregne.ecurie.Montures.disponible() || contract.puppet == null
              || !(level.getEntity(contract.puppet) instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) || horse instanceof net.minecraft.world.entity.animal.horse.Mule)
        {
            return;
        }
        final Entity before = contract.cart == null ? null : level.getEntity(contract.cart);
        if (before != null && !before.isRemoved())
        {
            return;
        }
        final Entity cart = CaravanEntities.Chariots.atteler(horse);
        contract.cart = cart == null ? null : cart.getUUID();
    }

    /**
     * The cart stands where the mod would put it: on the horse's own position (its axle offset is zero), facing its way.
     * The mod moves it itself only during the horse's tick, where a horse nobody rides stays pinned in place
     * ({@code CartRig.freezeWhenUnridden}); the caravan is moved after that, so the cart is moved with it.
     */
    private static void cartFollows(final ServerLevel level, final Contract contract, final Entity animal)
    {
        final Entity cart = contract.cart == null ? null : level.getEntity(contract.cart);
        if (cart != null)
        {
            cart.setPos(animal.getX(), animal.getY(), animal.getZ());
            cart.setYRot(animal.getYRot());
            cart.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
    }

    /** The name over the caravan's animal. */
    private static String caravanName(final Contract contract, @Nullable final IColony seller, @Nullable final IColony buyer)
    {
        if (contract.achatImperial())
        {
            final String town = buyer == null ? "?" : buyer.getName();
            return contract.phase == Contract.ALLER ? "Caravane " + town + " → l'Empire (achat)" : "Caravane de l'Empire → " + town;
        }
        if (contract.retourAVide())
        {
            return "Caravane vide → " + (seller == null ? "?" : seller.getName());
        }
        return "Caravane " + (seller == null ? "?" : seller.getName()) + " → " + (contract.hotelVentes() ? "l'Hôtel des Ventes" : contract.imperial() ? "l'Empire" : buyer == null ? "?" : buyer.getName());
    }

    private static void spawnSoldier(final ServerLevel level, final Contract contract, final boolean archer, final int slot)
    {
        final EntEscorte soldier = CaravanEntities.ESCORTE.get().create(level);
        if (soldier == null)
        {
            return;
        }
        soldier.equip(contract.escort, archer, contract.seller, contract.buyer);
        soldier.addTag(ESCORT_TAG);
        contract.escorts.add(soldier.getUUID());
        // In rank from the start: set down on the horse then moved, the client shows them walking there, half of them backwards
        placeInRank(level, contract, soldier, slot);
        level.addFreshEntity(soldier);
    }

    /**
     * The soldiers of the escort that exist now, in formation order: swordsmen first, then archers.
     */
    private List<EntEscorte> soldiers(final ServerLevel level, final Contract contract)
    {
        final List<EntEscorte> list = new ArrayList<>();
        for (final UUID id : contract.escorts)
        {
            if (level.getEntity(id) instanceof EntEscorte soldier && soldier.isAlive())
            {
                list.add(soldier);
            }
        }
        list.sort(Comparator.comparing(EntEscorte::isArcher));
        return list;
    }

    /**
     * Whether a soldier is fighting; the others join in on the same enemy.
     */
    private boolean updateEngaged(final ServerLevel level, final Contract contract)
    {
        if (contract.escorts.isEmpty())
        {
            return false;
        }
        final List<EntEscorte> soldiers = soldiers(level, contract);
        net.minecraft.world.entity.LivingEntity enemy = null;
        for (final EntEscorte soldier : soldiers)
        {
            if (soldier.engaged())
            {
                enemy = soldier.getTarget();
                break;
            }
        }
        if (enemy == null)
        {
            return false;
        }
        for (final EntEscorte soldier : soldiers)
        {
            if (!soldier.engaged())
            {
                soldier.setTarget(enemy);
            }
        }
        return true;
    }

    /** The mule's place at this progress along the road, and the way it faces. */
    private record Spot(double x, double y, double z, float yaw)
    {
        /** A point beside or ahead of this one: {@code along} blocks forward, {@code side} blocks to the right. */
        double[] offset(final double along, final double side)
        {
            final double fx = -Math.sin(Math.toRadians(yaw));
            final double fz = Math.cos(Math.toRadians(yaw));
            return new double[] {x + fx * along - fz * side, z + fz * along + fx * side};
        }
    }

    private static Spot spotAt(final Contract contract, final double progress)
    {
        final double p = Math.clamp(progress, 0, Math.max(0, contract.path.length - 1));
        final double[] at = pointAt(contract, p);
        // The heading over a stretch, not over one cell: cell by cell it turns by 45 or 90 degrees at once, and whoever walks
        // 1.3 to 1.6 blocks to the side is thrown backwards at each corner
        final double[] behind = pointAt(contract, p - HEADING_REACH);
        final double[] ahead = pointAt(contract, p + HEADING_REACH);
        return new Spot(at[0], at[1], at[2], (float) Math.toDegrees(Math.atan2(-(ahead[0] - behind[0]), ahead[2] - behind[2])));
    }

    /** Cells before and after the caravan its heading is taken from. */
    private static final double HEADING_REACH = 3.0;

    /** The road's own point (x, y, z) at this progress, clamped to its two ends. */
    private static double[] pointAt(final Contract contract, final double progress)
    {
        final double p = Math.clamp(progress, 0, Math.max(0, contract.path.length - 1));
        final int index = (int) p;
        final BlockPos a = contract.cell(index);
        final BlockPos b = contract.cell(index + 1);
        final double t = p - index;
        return new double[] {a.getX() + 0.5 + (b.getX() - a.getX()) * t, a.getY() + 1.0, a.getZ() + 0.5 + (b.getZ() - a.getZ()) * t};
    }

    /**
     * Where the paper says the caravan is: x, y, z and the way it faces (Minecraft degrees).
     */
    public static double[] where(final Contract contract)
    {
        final Spot spot = spotAt(contract, contract.progress);
        return new double[] {spot.x, spot.y, spot.z, spot.yaw};
    }

    private static void place(final Entity entity, final Spot spot)
    {
        place(entity, spot.x(), spot.y(), spot.z(), spot.yaw());
    }

    /**
     * Sets an entity down without teleporting its old position, so the walking animation plays.
     */
    private static void place(final Entity entity, final double x, final double y, final double z, final float yaw)
    {
        entity.setPos(x, y, z);
        entity.setYRot(yaw);
        entity.setXRot(0);
        entity.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        entity.fallDistance = 0;
        if (entity instanceof net.minecraft.world.entity.LivingEntity living)
        {
            living.setYHeadRot(yaw);
            living.setYBodyRot(yaw);
        }
    }

    /**
     * The standing height at a column, searched near the road's own height: the formation sits beside the road, where the
     * ground is not at the road's height (slopes, steps, verge), so a fixed height floats or buries the walkers.
     */
    private static double groundAt(final ServerLevel level, final double x, final double z, final double near)
    {
        final int bx = net.minecraft.util.Mth.floor(x);
        final int bz = net.minecraft.util.Mth.floor(z);
        final int top = net.minecraft.util.Mth.floor(near) + 2;
        if (!level.isLoaded(new BlockPos(bx, top, bz)))
        {
            return near;
        }
        for (int y = top; y >= top - 6; y--)
        {
            final BlockPos below = new BlockPos(bx, y - 1, bz);
            final net.minecraft.world.phys.shapes.VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
            if (!shape.isEmpty())
            {
                return below.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            }
        }
        return near;
    }

    private static void placeOnGround(final ServerLevel level, final Entity entity, final double x, final double y, final double z, final float yaw)
    {
        place(entity, x, groundAt(level, x, z, y), z, yaw);
    }

    /**
     * The caravan has reached the gate: it stops a little before it and spreads out instead of piling on the last cell
     * (mule across the road, driver by it, the escort fanned out behind facing the road), then announces itself.
     */
    private void arrive(final ServerLevel level, final Contract contract)
    {
        effects(level, contract, false);
        holdAtGate(level, contract);
        final Spot spot = gateSpot(contract);
        final Entity driver = contract.driver == null ? null : level.getEntity(contract.driver);
        if (driver != null)
        {
            final double[] xz = spot.offset(0, 1.5);
            placeOnGround(level, driver, xz[0], spot.y, xz[1], spot.yaw + 180.0F);
        }
        int slot = 0;
        for (final EntEscorte soldier : soldiers(level, contract))
        {
            final double side = slot % 2 == 0 ? -1.8 : 1.8;
            final double[] xz = spot.offset(-1.5 - 1.6 * (slot / 2), side);
            placeOnGround(level, soldier, xz[0], spot.y, xz[1], spot.yaw + 180.0F);
            slot++;
        }
    }

    private static Spot gateSpot(final Contract contract)
    {
        return spotAt(contract, Math.max(0, contract.path.length - 1 - 1.5));
    }

    /**
     * The animal and its cart across the road at the gate, put back every tick while the caravan waits there: the horse's
     * own tick would pull it back to where the mod last froze it.
     */
    private void holdAtGate(final ServerLevel level, final Contract contract)
    {
        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (animal != null)
        {
            final Spot spot = gateSpot(contract);
            placeOnGround(level, animal, spot.x, spot.y, spot.z, spot.yaw + 90.0F);
            cartFollows(level, contract, animal);
        }
    }

    /**
     * Sound and light at the gate, heard and seen from the destination colony: a bell when the caravan arrives, a flourish
     * and a column of sparks when the crates are delivered. Particles are sent to every player within 128 blocks.
     */
    private static void effects(final ServerLevel level, final Contract contract, final boolean delivered)
    {
        final BlockPos gate = contract.cell(contract.path.length - 1);
        final double x = gate.getX() + 0.5;
        final double y = gate.getY() + 1.0;
        final double z = gate.getZ() + 0.5;
        final var source = net.minecraft.sounds.SoundSource.NEUTRAL;
        // volume 4 carries about 64 blocks
        if (delivered)
        {
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.VILLAGER_TRADE, source, 4.0F, 1.0F);
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.CHEST_CLOSE, source, 3.0F, 0.9F);
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, source, 3.0F, 1.2F);
        }
        else
        {
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.BELL_BLOCK, source, 4.0F, 0.9F);
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.MULE_AMBIENT, source, 2.0F, 1.0F);
        }
        for (final ServerPlayer player : level.players())
        {
            if (player.distanceToSqr(x, y, z) > 128.0 * 128.0)
            {
                continue;
            }
            if (delivered)
            {
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, true, x, y + 1.0, z, 30, 1.5, 1.0, 1.5, 0.0);
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.FIREWORK, true, x, y + 1.0, z, 60, 0.3, 6.0, 0.3, 0.02);
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, true, x, y + 1.0, z, 40, 0.2, 8.0, 0.2, 0.0);
            }
            else
            {
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.CLOUD, true, x, y + 0.2, z, 25, 1.5, 0.2, 1.5, 0.03);
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.NOTE, true, x, y + 2.0, z, 6, 1.0, 0.5, 1.0, 1.0);
            }
        }
    }

    /**
     * Puts the mule, its driver (one block beside it) and the soldiers (in rows ahead of and behind them, alternating
     * sides) where the road says the caravan is.
     */
    public void movePuppet(final ServerLevel level, final Contract contract)
    {
        final Spot spot = spotAt(contract, contract.progress);
        final Entity mule = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (mule != null)
        {
            placeOnGround(level, mule, spot.x, spot.y, spot.z, spot.yaw);
            cartFollows(level, contract, mule);
        }
        final Entity driver = contract.driver == null ? null : level.getEntity(contract.driver);
        if (driver != null)
        {
            placeDriver(level, driver, spot);
        }
        if (contract.engaged)
        {
            return;
        }
        int slot = 0;
        for (final EntEscorte soldier : soldiers(level, contract))
        {
            placeInRank(level, contract, soldier, slot);
            slot++;
        }
    }

    private static void placeDriver(final ServerLevel level, final Entity driver, final Spot spot)
    {
        final double[] xz = spot.offset(0, 1.3);
        placeOnGround(level, driver, xz[0], spot.y, xz[1], spot.yaw);
    }

    private static void placeInRank(final ServerLevel level, final Contract contract, final EntEscorte soldier, final int slot)
    {
        final int row = slot / 2;
        final double side = slot % 2 == 0 ? -1.6 : 1.6;
        final Spot there = spotAt(contract, contract.progress + 3.0 - 2.5 * row);
        final double[] xz = there.offset(0, side);
        placeOnGround(level, soldier, xz[0], there.y, xz[1], there.yaw);
    }

    /**
     * Takes the whole caravan off the road: animal, cart, driver and soldiers.
     */
    private void removePuppet(final ServerLevel level, final Contract contract)
    {
        discard(level, contract.cart);
        discard(level, contract.puppet);
        discard(level, contract.driver);
        for (final UUID id : contract.escorts)
        {
            discard(level, id);
        }
        contract.puppet = null;
        contract.cart = null;
        contract.driver = null;
        contract.escorts.clear();
        contract.engaged = false;
    }

    private static void discard(final ServerLevel level, @Nullable final UUID id)
    {
        if (id != null)
        {
            final Entity entity = level.getEntity(id);
            if (entity != null)
            {
                entity.discard();
            }
        }
    }

    /**
     * The caravan is at the buyer's door: file the crates, pay the seller.
     *
     * @return true once everything is delivered.
     */
    private boolean deliver(final MinecraftServer server, final ServerLevel level, final Contract contract)
    {
        return deliver(server, level, contract, id -> IColonyManager.getInstance().getColonyByWorld(id, level));
    }

    /**
     * {@link #deliver(MinecraftServer, ServerLevel, Contract)} with the colonies found by {@code colonies} (public for
     * the GameTests, whose colonies MineColonies does not know of).
     */
    public boolean deliver(final MinecraftServer server, final ServerLevel level, final Contract contract, final java.util.function.IntFunction<IColony> colonies)
    {
        return deliver(server, level, contract, colonies, CrateStores::sink);
    }

    /**
     * {@link #deliver(MinecraftServer, ServerLevel, Contract, java.util.function.IntFunction)} into the warehouse given by
     * {@code sinks} (the GameTests have no MineColonies warehouse: they give racks of their own).
     */
    public boolean deliver(final MinecraftServer server, final ServerLevel level, final Contract contract, final java.util.function.IntFunction<IColony> colonies,
      final java.util.function.Function<IColony, CrateSink> sinks)
    {
        final IColony buyer = colonies.apply(contract.buyer);
        final IColony seller = contract.achatImperial() ? null : colonies.apply(contract.seller);
        final Crate crate = Crate.byId(contract.crate);
        if (buyer == null || crate == null)
        {
            return false;
        }
        final CrateSink sink = sinks.apply(buyer);
        // A warehouse demolished after the caravan left: nothing will ever be filed, the caravan turns back
        if (sink.reach() == CrateSink.Reach.NONE)
        {
            if (++contract.noWarehouseChecks < NO_WAREHOUSE_CHECKS)
            {
                return false;
            }
            abort(server, level, contract, colonies, buyer.getName() + " n'a plus d'entrepôt");
            return true;
        }
        contract.noWarehouseChecks = 0;
        loadWarehouse(buyer);
        contract.left -= sink.store(crate, contract.left);
        setDirty();
        if (contract.left > 0)
        {
            return false;
        }
        removePuppet(level, contract);
        effects(level, contract, true);
        if (contract.achatImperial())
        {
            InterregneMod.LOGGER.info("[route impériale] achat livré : {} × {} à {} (#{}), {} payés", contract.quantity, crate.id(), buyer.getName(), buyer.getID(), contract.prix);
            Diplomacy.notifyMembers(server, buyer, "La caravane de l'Empire est arrivée : " + contract.quantity + " × " + crate.displayName().toLowerCase() + " rangées à l'entrepôt.");
            return true;
        }
        if (seller != null)
        {
            RegionalTreasury.get(server).credit(seller, contract.escrow);
            Diplomacy.notifyMembers(server, seller, "La caravane est arrivée chez " + buyer.getName() + " : " + contract.escrow + " ont été versés au Trésor.");
        }
        Diplomacy.notifyMembers(server, buyer, "La caravane de " + contract.quantity + " × " + crate.displayName().toLowerCase() + " est arrivée à l'entrepôt.");
        return true;
    }

    /**
     * The alliance or the road is gone: the crates go back to the seller, the price to the buyer.
     */
    private void abort(final MinecraftServer server, final ServerLevel level, final Contract contract)
    {
        abort(server, level, contract, id -> IColonyManager.getInstance().getColonyByWorld(id, level));
    }

    public void abort(final MinecraftServer server, final ServerLevel level, final Contract contract, final java.util.function.IntFunction<IColony> colonies)
    {
        abort(server, level, contract, colonies, "alliance ou route rompue");
    }

    private void abort(final MinecraftServer server, final ServerLevel level, final Contract contract, final java.util.function.IntFunction<IColony> colonies,
      final String reason)
    {
        removePuppet(level, contract);
        if (contract.achatImperial())
        {
            abortAchat(server, contract, colonies.apply(contract.buyer), reason);
            return;
        }
        if (contract.retourAVide())
        {
            // Delivered and paid: nothing to give back
            return;
        }
        final IColony seller = colonies.apply(contract.seller);
        final IColony buyer = colonies.apply(contract.buyer);
        final Crate crate = Crate.byId(contract.crate);
        // Crates already filed at the buyer's stay there and are paid for: only the rest turns back
        final int back = contract.carried();
        final long earned = contract.escrowDelivered();
        if (contract.hotelVentes())
        {
            returnGoods(level, seller, contract);
        }
        else if (seller != null && crate != null && back > 0)
        {
            loadWarehouse(seller);
            final int stored = CrateStores.storeInWarehouse(seller, crate, back);
            if (stored < back)
            {
                dropCrates(level, contract.cell((int) contract.progress), crate, back - stored);
            }
        }
        final String rendu = rendreSequestre(server, contract, buyer, contract.escrow - earned);
        if (buyer != null)
        {
            Diplomacy.notifyMembers(server, buyer, "Le contrat est annulé (" + reason + ") : " + rendu + ".");
        }
        if (seller != null)
        {
            if (earned > 0)
            {
                RegionalTreasury.get(server).credit(seller, earned);
            }
            Diplomacy.notifyMembers(server, seller, "La caravane a fait demi-tour (" + reason + ") : " + (contract.hotelVentes() ? "les marchandises sont revenues" : "les caisses sont revenues")
                                                      + " à l'entrepôt"
                                                      + (earned > 0 ? ", " + earned + " versés pour celles déjà livrées." : "."));
        }
    }

    /**
     * A purchase turned back (warehouse gone, town gone, road gone): nothing drops and nothing vanishes. The crates not
     * delivered go back to the Empire's stock and their share of the price to the town.
     */
    private static void abortAchat(final MinecraftServer server, final Contract contract, @Nullable final IColony buyer, final String reason)
    {
        final Crate crate = Crate.byId(contract.crate);
        final int undelivered = contract.phase == Contract.RETOUR && contract.state == Contract.WAITING ? Math.clamp(contract.left, 0, contract.quantity) : contract.quantity;
        final long refund = contract.prixNonLivre();
        if (crate != null && undelivered > 0 && !contract.offerte)
        {
            final ImperialMarket market = ImperialMarket.get(server);
            market.setStock(crate, market.stock(crate) + undelivered);
        }
        final String rendu = contract.offerte ? "la caisse offerte est perdue" : rendrePrix(server, contract, buyer, refund);
        if (buyer != null)
        {
            Diplomacy.notifyMembers(server, buyer, "L'achat à l'Empire est annulé (" + reason + ") : " + rendu + ".");
        }
        contract.prix -= refund;
        contract.prixBourse -= Math.min(refund, contract.prixBourse);
    }

    /** Gives back this much of a purchase's price to whoever paid it; says where it went. */
    private static String rendrePrix(final MinecraftServer server, final Contract contract, @Nullable final IColony buyer, final long amount)
    {
        return new PaiementVille(buyer, new TreasuryPayment(contract.prix - contract.prixBourse, contract.prixBourse), contract.payeur).rendre(server, amount);
    }

    /** Gives back this much of what the buyer of a contract between towns paid, the coins to the member who paid them. */
    private static String rendreSequestre(final MinecraftServer server, final Contract contract, @Nullable final IColony buyer, final long amount)
    {
        return new PaiementVille(buyer, new TreasuryPayment(contract.escrow - contract.prixBourse, contract.prixBourse), contract.payeur).rendre(server, amount);
    }

    private static void dropCrates(final ServerLevel level, final BlockPos at, final Crate crate, final int count)
    {
        int left = count;
        while (left > 0)
        {
            final ItemStack stack = crate.stack(Math.min(left, 16));
            left -= stack.getCount();
            level.addFreshEntity(new ItemEntity(level, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, stack));
        }
    }

    // ------------------------------------------------------------------ the Empire

    /**
     * Largest caravan to the Empire.
     */
    public static int maxImperial()
    {
        return Math.min(MAX_QUANTITY, Config.IMPERIAL_MAX_CRATES.get());
    }

    /**
     * A colony sells crates from its warehouse to the Empire: a caravan leaves along the colony's imperial road, and the
     * price is only settled when it arrives.
     *
     * @return a refusal for the player, or null once the caravan has left.
     */
    @Nullable
    public String sellImperial(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony seller, final BlockPos market, final Crate crate,
      final int quantity)
    {
        if (player != null && !Membership.isMember(seller, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        if (relaisLevel(seller) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        final long[] path = ImperialRoutes.get(server).pathOf(seller.getID(), market);
        if (path == null || path.length < 2)
        {
            return "Ouvre d'abord la route impériale jusqu'aux Entrepôts de la Couronne.";
        }
        if (quantity < 1 || quantity > maxImperial())
        {
            return "Une caravane impériale porte de 1 à " + maxImperial() + " caisses.";
        }
        if (occupied(seller.getID()) >= capacity(seller))
        {
            return "Trop de contrats en cours : améliore le Relais commercial ou attends.";
        }
        if (stock(seller, crate) < quantity)
        {
            return "L'entrepôt n'a pas assez de " + crate.displayName().toLowerCase() + ".";
        }
        final int taken = CrateStores.extract(racks(seller), crate, quantity);
        if (taken < quantity)
        {
            // Never lose crates: put back what came out
            CrateStores.storeInWarehouse(seller, crate, taken);
            return "L'entrepôt n'a pas pu fournir les caisses.";
        }
        final IBuilding warehouse = CrateStores.warehouse(seller);
        if (warehouse != null)
        {
            warehouse.markDirty();
        }
        aPied(dispatchImperial(server, seller.getID(), crate, quantity, path));
        Diplomacy.notifyMembers(server, seller, "La caravane de " + quantity + " × " + crate.displayName().toLowerCase() + " part vendre à l'Empire.");
        ImperialRoutes.tuto(seller, () -> Tutorial.onCaravane(seller, player, Parcours.VENTE_CAISSE));
        return null;
    }

    /**
     * Sends a caravan to the Empire with crates already taken from the warehouse. Its {@code unitPrice} is the average of
     * today's offer, only an estimate.
     */
    public Contract dispatchImperial(final MinecraftServer server, final int seller, final Crate crate, final int quantity, final long[] path)
    {
        final long estimate = ImperialMarket.get(server).sellTotal(crate, quantity);
        final Contract contract = new Contract(nextId++, seller, Contract.IMPERIAL, crate.id(), quantity, Math.max(1, Math.round((double) estimate / quantity)));
        contract.path = path.clone();
        contract.left = quantity;
        contract.state = Contract.TRANSIT;
        contracts.add(contract);
        setDirty();
        return contract;
    }

    /**
     * The caravan is at the Entrepôts: the crates join the Empire's stock at the price of that moment (each one lowering the
     * next), and the colony's treasury is paid.
     *
     * @return what was paid.
     */
    public static long settle(final MinecraftServer server, @Nullable final IColony seller, final Contract contract)
    {
        if (contract.hotelVentes())
        {
            return settleHotelVentes(server, seller, contract);
        }
        final Crate crate = Crate.byId(contract.crate);
        if (crate == null)
        {
            return 0;
        }
        final ImperialMarket market = ImperialMarket.get(server);
        final long paid = market.sellTotal(crate, contract.left);
        market.setStock(crate, market.stock(crate) + contract.left);
        contract.left = 0;
        if (seller != null)
        {
            RegionalTreasury.get(server).credit(seller, paid);
        }
        return paid;
    }

    private boolean tickImperial(final MinecraftServer server, final ServerLevel level, final Contract contract, final double step, final boolean check)
    {
        final java.util.function.IntFunction<IColony> colonies = id -> IColonyManager.getInstance().getColonyByWorld(id, level);
        return contract.achatImperial()
                 ? tickAchat(server, level, contract, step, check, check && server.getTickCount() % (CHECK_EVERY * 5) == 0, colonies, CrateStores::sink)
                 : tickVente(server, level, contract, step, check, colonies);
    }

    /**
     * One tick of a sale to the Empire (crates or goods for the Hôtel des Ventes): loaded to the city, paid there once, then
     * home empty along the same road. Public for the GameTests.
     *
     * @return true once the cart is home.
     */
    public boolean tickVente(final MinecraftServer server, final ServerLevel level, final Contract contract, final double step, final boolean check,
      final java.util.function.IntFunction<IColony> colonies)
    {
        contract.engaged = updateEngaged(level, contract);
        if (!contract.engaged)
        {
            contract.progress = Math.min(contract.path.length - 1, contract.progress + step);
        }
        if (contract.progress >= contract.path.length - 1)
        {
            final IColony seller = colonies.apply(contract.seller);
            if (contract.phase == Contract.RETOUR)
            {
                removePuppet(level, contract);
                return true;
            }
            final Crate crate = Crate.byId(contract.crate);
            effects(level, contract, true);
            final long paid = settle(server, seller, contract);
            if (seller == null)
            {
                removePuppet(level, contract);
                return true;
            }
            if (contract.hotelVentes())
            {
                Diplomacy.notifyMembers(server, seller, "La caravane de " + contract.quantity + " objets est arrivée à l'Hôtel des Ventes : " + paid + " ont été versés au Trésor.");
            }
            else if (crate != null)
            {
                Diplomacy.notifyMembers(server, seller, "La caravane de " + contract.quantity + " × " + crate.displayName().toLowerCase() + " est arrivée chez l'Empire : " + paid
                                                           + " ont été versés au Trésor.");
            }
            demiTour(level, contract, seller, null);
            return false;
        }
        if (check)
        {
            showOrHide(server, level, contract, playerNear(level, contract.cell((int) contract.progress)));
        }
        else
        {
            movePuppet(level, contract);
        }
        return false;
    }

    /** At the city: the same road the other way, the animal under its new name. */
    private void demiTour(final ServerLevel level, final Contract contract, @Nullable final IColony seller, @Nullable final IColony buyer)
    {
        final long[] back = new long[contract.path.length];
        for (int i = 0; i < back.length; i++)
        {
            back[i] = contract.path[back.length - 1 - i];
        }
        contract.path = back;
        contract.progress = 0;
        contract.phase = Contract.RETOUR;
        contract.dansArrivee = contract.dansDepart;
        contract.dansDepart = 0;
        contract.entree = contract.aPied;
        final Entity animal = contract.puppet == null ? null : level.getEntity(contract.puppet);
        if (animal != null)
        {
            animal.setCustomName(net.minecraft.network.chat.Component.literal(caravanName(contract, seller, buyer)));
        }
        movePuppet(level, contract);
        setDirty();
    }

    /**
     * How much dearer a purchase by the imperial road is than the Entrepôts' counter; never under 1, so the road is never
     * the cheaper way.
     */
    public static double imperialBuyMarkup()
    {
        return Math.max(1.0, Config.IMPERIAL_BUY_MARKUP.get());
    }

    /**
     * What buying these crates by the imperial road costs now: the Entrepôts' price, raised by the markup.
     */
    public static long prixAchatImperial(final MinecraftServer server, final Crate crate, final int quantity)
    {
        return Contract.prixAchat(ImperialMarket.get(server).buyTotal(crate, quantity), imperialBuyMarkup());
    }

    /**
     * A town buys crates from the Empire by its imperial road. The price is paid at once (the regional treasury, then the
     * player's coins) and the crates leave the Empire's stock at once (the price shown is the price paid); an empty caravan goes to the south gate
     * and brings them back to the warehouse.
     *
     * @param porte the road's destination (the city's south gate, or an Entrepôts block in a world without a city)
     * @return a refusal for the player, or null once the caravan has left.
     */
    @Nullable
    public String buyImperial(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony buyer, final BlockPos porte, final Crate crate,
      final int quantity)
    {
        if (player != null && !Membership.isMember(buyer, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        if (relaisLevel(buyer) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        final long[] path = ImperialRoutes.get(server).pathOf(buyer.getID(), porte);
        if (path == null || path.length < 2)
        {
            return "Ouvre d'abord la route impériale.";
        }
        if (quantity < 1 || quantity > maxImperial())
        {
            return "Une caravane impériale porte de 1 à " + maxImperial() + " caisses.";
        }
        if (occupied(buyer.getID()) >= capacity(buyer))
        {
            return "Trop de contrats en cours : améliore le Relais commercial ou attends.";
        }
        if (!CrateStores.hasWarehouse(buyer))
        {
            return "Il faut un Entrepôt construit pour recevoir les caisses.";
        }
        return commanderImperial(server, player, buyer, crate, quantity, path);
    }

    /**
     * The second half of {@link #buyImperial}, once the town may buy: the Empire's stock checked, the price taken from the
     * regional treasury then from {@code player}'s coins (null for the treasury alone), the caravan sent. Public for the GameTests, whose colonies have no Relais nor warehouse.
     *
     * @return a refusal, or null once the caravan has left.
     */
    @Nullable
    public String commanderImperial(final MinecraftServer server, @Nullable final ServerPlayer player, final IColony buyer, final Crate crate, final int quantity,
      final long[] path)
    {
        final ImperialMarket market = ImperialMarket.get(server);
        if (market.stock(crate) < quantity)
        {
            return "L'Empire n'a que " + market.stock(crate) + " " + crate.displayName().toLowerCase() + " en réserve.";
        }
        final long prix = prixAchatImperial(server, crate, quantity);
        final PaiementVille paid = PaiementVille.payer(server, player, buyer, prix);
        if (paid == null)
        {
            return PaiementVille.manque(server, player, buyer, prix, "cet achat");
        }
        final Contract contract = orderImperial(server, buyer.getID(), crate, quantity, path, prix);
        contract.prixBourse = paid.paiement().fromPurse();
        contract.payeur = paid.payeur();
        aPied(contract);
        Diplomacy.notifyMembers(server, buyer, "Achat à l'Empire : " + quantity + " × " + crate.displayName().toLowerCase() + " pour " + prix
                                                 + ". La caravane part les chercher à la porte de la Cité impériale.");
        ImperialRoutes.tuto(buyer, () -> Tutorial.onCaravane(buyer, player, Parcours.ACHAT_CAISSE));
        return null;
    }

    /** Whether the Empire still offers this town its first crate. Never when the tutorial, which announces it, is off. */
    public boolean offreDisponible(final int colony)
    {
        return Tutorial.enabled() && !offresPrises.contains(colony);
    }

    public boolean offrePrise(final int colony)
    {
        return offresPrises.contains(colony);
    }

    /**
     * The town is gone: the next one founded under its id has its own offer. Not for an abandoned town, which would get a
     * second crate once claimed.
     */
    public void oublierOffre(final int colony)
    {
        if (offresPrises.remove(colony))
        {
            setDirty();
        }
    }

    /**
     * A town takes the crate the Empire offers it: {@link #buyImperial}'s conditions, but the places at the Relais and the
     * Empire's stock.
     *
     * @return a refusal for the player, or null once the caravan has left; a refusal takes nothing, the offer included.
     */
    @Nullable
    public String prendreOffre(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony buyer, final BlockPos porte, final Crate crate)
    {
        if (player != null && !Membership.isMember(buyer, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        if (relaisLevel(buyer) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        final long[] path = ImperialRoutes.get(server).pathOf(buyer.getID(), porte);
        if (path == null || path.length < 2)
        {
            return "Ouvre d'abord la route impériale.";
        }
        if (!CrateStores.hasWarehouse(buyer))
        {
            return "Il faut un Entrepôt construit pour recevoir les caisses.";
        }
        return envoyerOffre(server, player, buyer, crate, path);
    }

    /**
     * The second half of {@link #prendreOffre}: checked, marked and sent in one go on the server's thread, so two members
     * clicking together get one crate. Public for the GameTests, whose colonies have no Relais nor warehouse.
     */
    @Nullable
    public String envoyerOffre(final MinecraftServer server, @Nullable final ServerPlayer player, final IColony buyer, final Crate crate, final long[] path)
    {
        if (!offreDisponible(buyer.getID()))
        {
            return "L'Empire a déjà offert une caisse à ta ville.";
        }
        offresPrises.add(buyer.getID());
        final Contract contract = achat(buyer.getID(), crate, 1, path, 0, 0);
        contract.offerte = true;
        aPied(contract);
        Diplomacy.notifyMembers(server, buyer, "Caisse offerte par l'Empire : 1 × " + crate.displayName().toLowerCase() + ".");
        ImperialRoutes.tuto(buyer, () -> Tutorial.onCaravane(buyer, player, Parcours.ACHAT_CAISSE));
        return null;
    }

    /**
     * Sends an empty caravan to the Empire for crates already paid ({@code prix}, taken from the treasury by the caller):
     * the crates leave the Empire's stock now. Public for the GameTests, whose colonies MineColonies does not know of.
     */
    public Contract orderImperial(final MinecraftServer server, final int buyer, final Crate crate, final int quantity, final long[] path, final long prix)
    {
        final ImperialMarket market = ImperialMarket.get(server);
        market.setStock(crate, market.stock(crate) - quantity);
        return achat(buyer, crate, quantity, path, prix, Math.max(1, Math.round((double) prix / quantity)));
    }

    /** An empty caravan leaves for the Empire; what it costs and where the crates come from are the caller's. */
    private Contract achat(final int buyer, final Crate crate, final int quantity, final long[] path, final long prix, final long unitPrice)
    {
        final Contract contract = new Contract(nextId++, Contract.IMPERIAL, buyer, crate.id(), quantity, unitPrice);
        contract.path = path.clone();
        contract.prix = prix;
        contract.phase = Contract.ALLER;
        contract.left = quantity;
        contract.state = Contract.TRANSIT;
        contracts.add(contract);
        setDirty();
        return contract;
    }

    /**
     * One tick of a purchase from the Empire: out to the gate empty, loaded there and back along the same road, then
     * waiting at the town's door until the warehouse took everything. Public for the GameTests.
     *
     * @param deliverNow whether a caravan waiting at the door tries to file its crates on this tick
     * @return true once the contract is over.
     */
    public boolean tickAchat(final MinecraftServer server, final ServerLevel level, final Contract contract, final double step, final boolean check, final boolean deliverNow,
      final java.util.function.IntFunction<IColony> colonies, final java.util.function.Function<IColony, CrateSink> sinks)
    {
        if (contract.state == Contract.WAITING)
        {
            holdAtGate(level, contract);
            return deliverNow && deliver(server, level, contract, colonies, sinks);
        }
        contract.engaged = updateEngaged(level, contract);
        if (!contract.engaged)
        {
            contract.progress = Math.min(contract.path.length - 1, contract.progress + step);
        }
        if (contract.progress >= contract.path.length - 1)
        {
            if (contract.phase == Contract.ALLER)
            {
                // Loaded at the gate
                effects(level, contract, false);
                contract.left = contract.quantity;
                demiTour(level, contract, null, colonies.apply(contract.buyer));
                return false;
            }
            contract.state = Contract.WAITING;
            arrive(level, contract);
            setDirty();
            // A warehouse with room takes the crates at once; otherwise the caravan waits and tries again
            return deliver(server, level, contract, colonies, sinks);
        }
        if (check)
        {
            showOrHide(server, level, contract, playerNear(level, contract.cell((int) contract.progress)));
        }
        else
        {
            movePuppet(level, contract);
        }
        return false;
    }

    // ------------------------------------------------------------------ the Hôtel des Ventes

    /**
     * What a caravan of goods may carry: this many stacks at most (the crate caravan's own limit).
     */
    public static int maxGoodsStacks()
    {
        return maxImperial();
    }

    /**
     * Whether the Hôtel des Ventes buys this warehouse stack by caravan: what the Empire buys at its counter, but no crate
     * (crates go to the Entrepôts de la Couronne).
     */
    public static boolean shippable(final ItemStack stack)
    {
        return !stack.isEmpty() && Crate.of(stack) == null && Appraisal.refusal(stack) == null;
    }

    /**
     * The goods of the colony's warehouse the Hôtel des Ventes buys, identical stacks merged (count may pass 64), richest
     * first.
     */
    public static List<ItemStack> warehouseGoods(final IColony colony)
    {
        return goodsIn(racks(colony));
    }

    public static List<ItemStack> goodsIn(@Nullable final net.neoforged.neoforge.items.IItemHandler handler)
    {
        final List<ItemStack> goods = new ArrayList<>();
        if (handler == null)
        {
            return goods;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (!shippable(stack))
            {
                continue;
            }
            final ItemStack same = goods.stream().filter(g -> ItemStack.isSameItemSameComponents(g, stack)).findFirst().orElse(null);
            if (same != null)
            {
                same.grow(stack.getCount());
            }
            else
            {
                goods.add(stack.copy());
            }
        }
        goods.sort(Comparator.comparingLong(Appraisal::total).reversed());
        return goods;
    }

    /**
     * The stacks a load takes on the mule: each good split into stacks of its own size.
     */
    public static int stacksOf(final List<ItemStack> load)
    {
        int stacks = 0;
        for (final ItemStack good : load)
        {
            stacks += (good.getCount() + good.getMaxStackSize() - 1) / Math.max(1, good.getMaxStackSize());
        }
        return stacks;
    }

    /**
     * What the Empire pays for a load, at its fixed prices.
     */
    public static long priceOf(final List<ItemStack> load)
    {
        long total = 0;
        for (final ItemStack good : load)
        {
            total += Appraisal.total(good);
        }
        return total;
    }

    /**
     * A colony sends goods from its warehouse to the Hôtel des Ventes along its imperial road. The Empire buys them at its
     * fixed price, quoted now and paid to the town's treasury on arrival; they then go on the Hôtel des Ventes' shelves.
     *
     * @param wanted each good wanted once, with its count
     * @param quote  the total the player saw: refused if the price changed since
     * @return a refusal for the player, or null once the caravan has left.
     */
    @Nullable
    public String sellHotelVentes(@Nullable final ServerPlayer player, final MinecraftServer server, final IColony seller, final BlockPos market,
      final List<ItemStack> wanted, final long quote)
    {
        if (player != null && !Membership.isMember(seller, player))
        {
            return "Tu ne fais pas partie de cette ville.";
        }
        if (relaisLevel(seller) < 1)
        {
            return "Il faut un Relais commercial construit.";
        }
        final long[] path = ImperialRoutes.get(server).pathOf(seller.getID(), market);
        if (path == null || path.length < 2)
        {
            return "Ouvre d'abord la route impériale.";
        }
        if (occupied(seller.getID()) >= capacity(seller))
        {
            return "Trop de contrats en cours : améliore le Relais commercial ou attends.";
        }
        final List<ItemStack> load = new ArrayList<>();
        for (final ItemStack good : wanted)
        {
            if (good.getCount() > 0 && shippable(good))
            {
                load.add(good.copy());
            }
        }
        if (load.isEmpty())
        {
            return "Choisis ce que la caravane emporte.";
        }
        if (stacksOf(load) > maxGoodsStacks())
        {
            return "Une caravane porte " + maxGoodsStacks() + " piles au plus.";
        }
        if (priceOf(load) != quote)
        {
            return "Le prix vient de changer.";
        }
        final net.neoforged.neoforge.items.IItemHandler racks = racks(seller);
        final List<ItemStack> stock = goodsIn(racks);
        for (final ItemStack good : load)
        {
            final ItemStack have = stock.stream().filter(s -> ItemStack.isSameItemSameComponents(s, good)).findFirst().orElse(ItemStack.EMPTY);
            if (have.getCount() < good.getCount())
            {
                return "L'entrepôt n'a plus assez de " + good.getHoverName().getString() + ".";
            }
        }
        final List<ItemStack> taken = new ArrayList<>();
        boolean short_ = false;
        for (final ItemStack good : load)
        {
            final int got = extractGoods(racks, good, good.getCount());
            if (got > 0)
            {
                taken.add(good.copyWithCount(got));
            }
            short_ |= got < good.getCount();
        }
        if (short_)
        {
            // Never lose anything: put back what came out
            for (final ItemStack good : taken)
            {
                putBack(server.overworld(), seller, good);
            }
            return "L'entrepôt n'a pas pu fournir les marchandises.";
        }
        final IBuilding warehouse = CrateStores.warehouse(seller);
        if (warehouse != null)
        {
            warehouse.markDirty();
        }
        aPied(dispatchHotelVentes(seller.getID(), taken, path));
        int units = 0;
        for (final ItemStack good : taken)
        {
            units += good.getCount();
        }
        Diplomacy.notifyMembers(server, seller, "La caravane de " + units + " objets part vendre à l'Hôtel des Ventes pour " + quote + ".");
        ImperialRoutes.tuto(seller, () -> Tutorial.onCaravane(seller, player, Parcours.VENTE_OBJET));
        return null;
    }

    /**
     * Sends a caravan of goods already taken from the warehouse to the Hôtel des Ventes, at the Empire's price of now.
     */
    public Contract dispatchHotelVentes(final int seller, final List<ItemStack> goods, final long[] path)
    {
        int units = 0;
        for (final ItemStack good : goods)
        {
            units += good.getCount();
        }
        final Contract contract = new Contract(nextId++, seller, Contract.IMPERIAL, Contract.HOTEL_VENTES, units, 0);
        for (final ItemStack good : goods)
        {
            contract.goods.add(good.copy());
        }
        contract.fixedTotal = priceOf(goods);
        contract.path = path.clone();
        contract.left = units;
        contract.state = Contract.TRANSIT;
        contracts.add(contract);
        setDirty();
        return contract;
    }

    /**
     * The caravan is at the Hôtel des Ventes: the goods go on its shelves and the town's treasury gets the quoted price.
     */
    private static long settleHotelVentes(final MinecraftServer server, @Nullable final IColony seller, final Contract contract)
    {
        final ResaleStock shelves = ResaleStock.get(server);
        int units = 0;
        for (final ItemStack good : contract.goods)
        {
            shelves.add(good.copy());
            units += good.getCount();
        }
        contract.goods.clear();
        contract.left = 0;
        HdvLedger.get(server).bought(units, contract.fixedTotal);
        if (seller != null)
        {
            RegionalTreasury.get(server).credit(seller, contract.fixedTotal);
        }
        return contract.fixedTotal;
    }

    private static int extractGoods(@Nullable final net.neoforged.neoforge.items.IItemHandler handler, final ItemStack good, final int amount)
    {
        if (handler == null)
        {
            return 0;
        }
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots() && taken < amount; slot++)
        {
            if (ItemStack.isSameItemSameComponents(handler.getStackInSlot(slot), good))
            {
                taken += handler.extractItem(slot, amount - taken, false).getCount();
            }
        }
        return taken;
    }

    /** Files goods back in the warehouse; what finds no room drops at the warehouse (or at spawn without one). */
    private static void putBack(final ServerLevel level, @Nullable final IColony colony, final ItemStack good)
    {
        int stored = 0;
        if (colony != null)
        {
            loadWarehouse(colony);
            stored = CrateStores.storeStack(colony, good);
        }
        if (stored < good.getCount())
        {
            final IBuilding warehouse = colony == null ? null : CrateStores.warehouse(colony);
            dropStack(level, warehouse != null ? warehouse.getPosition() : level.getSharedSpawnPos(), good.copyWithCount(good.getCount() - stored));
        }
    }

    private void returnGoods(final ServerLevel level, @Nullable final IColony seller, final Contract contract)
    {
        for (final ItemStack good : contract.goods)
        {
            putBack(level, seller, good);
        }
        contract.goods.clear();
    }

    private static void dropStack(final ServerLevel level, final BlockPos at, final ItemStack good)
    {
        int left = good.getCount();
        final int size = Math.max(1, good.getMaxStackSize());
        while (left > 0)
        {
            final ItemStack part = good.copyWithCount(Math.min(left, size));
            left -= part.getCount();
            level.addFreshEntity(new ItemEntity(level, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, part));
        }
    }

    // ------------------------------------------------------------------ pillage

    /**
     * The contract a caravan entity (animal, cart, driver or soldier) belongs to.
     */
    @Nullable
    private Contract ofPuppet(final Entity entity)
    {
        for (final Contract contract : contracts)
        {
            if (entity.getUUID().equals(contract.puppet) || entity.getUUID().equals(contract.cart) || entity.getUUID().equals(contract.driver)
                  || contract.escorts.contains(entity.getUUID()))
            {
                return contract;
            }
        }
        return null;
    }

    private static boolean isCaravanEntity(final Entity entity)
    {
        return entity.getTags().contains(PUPPET_TAG) || entity.getTags().contains(ESCORT_TAG) || entity.getTags().contains(CART_TAG);
    }

    /**
     * Only who may plunder it ({@link Pillages#refus}) hurts a caravan, and while soldiers of its escort live, the mule and
     * its driver cannot be touched: the player must go through them first.
     */
    @SubscribeEvent
    public static void onDamage(final LivingIncomingDamageEvent event)
    {
        final Entity target = event.getEntity();
        if (!isCaravanEntity(target) || !(target.level() instanceof ServerLevel level))
        {
            return;
        }
        final Contracts all = get(level.getServer());
        final Contract contract = all.ofPuppet(target);
        final Entity source = event.getSource().getEntity();
        if (event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY))
        {
            return;
        }
        if (contract == null || !(source instanceof Player player))
        {
            event.setCanceled(true);
            return;
        }
        final String refus = peutPiller(level, player, contract);
        if (refus != null)
        {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(refus), true);
            event.setCanceled(true);
            return;
        }
        // The escort takes up arms for whoever strikes the caravan
        for (final EntEscorte soldier : all.soldiers(level, contract))
        {
            if (soldier != target && !soldier.engaged())
            {
                soldier.setTarget(player);
            }
        }
        if (target.getTags().contains(PUPPET_TAG) && contract.swordsmenLeft + contract.archersLeft > 0)
        {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("L'escorte de la caravane la protège : abats ses soldats d'abord."), true);
            event.setCanceled(true);
        }
    }

    /** Why this player may not plunder this caravan, or null when he may. */
    @Nullable
    public static String peutPiller(final ServerLevel level, final Player player, final Contract contract)
    {
        return Pillages.refus(level.getServer(), player, contract.seller, contract.buyer);
    }

    /**
     * Killing the mule or its driver loses the contract: the crates drop where it fell, the price goes back to the buyer.
     * Killing a soldier only thins the escort, for good.
     */
    @SubscribeEvent
    public static void onDeath(final LivingDeathEvent event)
    {
        final Entity target = event.getEntity();
        if (!isCaravanEntity(target) || !(target.level() instanceof ServerLevel level))
        {
            return;
        }
        if (target.getTags().contains(PUPPET_TAG) && target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse
              && !(horse instanceof net.minecraft.world.entity.animal.horse.Mule) && fr.kodistan.interregne.ecurie.Montures.disponible())
        {
            // Now, before die() reaches the drops, where the mod would set the cart down on its own
            CaravanEntities.Chariots.deteler(horse);
            diedAt(level, target.position());
        }
        final Contracts contracts = get(level.getServer());
        final Contract contract = contracts.ofPuppet(target);
        if (contract == null)
        {
            return;
        }
        if (target instanceof EntEscorte soldier)
        {
            contract.escorts.remove(soldier.getUUID());
            if (soldier.isArcher())
            {
                contract.archersLeft = Math.max(0, contract.archersLeft - 1);
            }
            else
            {
                contract.swordsmenLeft = Math.max(0, contract.swordsmenLeft - 1);
            }
            contracts.setDirty();
            return;
        }
        contracts.plunder(level, contract, target.blockPosition(), id -> IColonyManager.getInstance().getColonyByWorld(id, level),
          event.getSource().getEntity() instanceof ServerPlayer player ? player : null);
        // The rest of the caravan (the other half of the pair, the soldiers) goes with it
        final UUID dead = target.getUUID();
        discard(level, contract.cart);
        contract.cart = null;
        if (!dead.equals(contract.puppet))
        {
            discard(level, contract.puppet);
        }
        if (!dead.equals(contract.driver))
        {
            discard(level, contract.driver);
        }
        for (final UUID id : contract.escorts)
        {
            discard(level, id);
        }
        contract.puppet = null;
        contract.driver = null;
        contract.escorts.clear();
        contracts.setDirty();
    }

    /**
     * A caravan's entities only ever give back its crates ({@link #plunder}, outside the death loot): the mule's saddle and
     * chest, its leather and experience were made out of nothing at each pillage, a saddle no recipe makes (SAB-B01).
     */
    @SubscribeEvent
    public static void onDrops(final net.neoforged.neoforge.event.entity.living.LivingDropsEvent event)
    {
        if (isCaravanEntity(event.getEntity()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExperience(final net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent event)
    {
        if (isCaravanEntity(event.getEntity()))
        {
            event.setDroppedExperience(0);
        }
    }

    /**
     * The mule or its driver fell: the crates drop where it fell, the price goes back to the buyer, the contract ends.
     * Public for the GameTests, whose colonies MineColonies does not know of.
     *
     * @param pilleur who killed it, null only when no player did
     */
    public void plunder(final ServerLevel level, final Contract contract, final BlockPos at, final java.util.function.IntFunction<IColony> colonies,
      @Nullable final ServerPlayer pilleur)
    {
        if (contract.achatImperial())
        {
            plunderAchat(level, contract, at, colonies.apply(contract.buyer), pilleur);
            contracts.remove(contract);
            setDirty();
            return;
        }
        if (contract.retourAVide())
        {
            final IColony home = colonies.apply(contract.seller);
            if (home != null)
            {
                Diplomacy.notifyMembers(level.getServer(), home, "§cTa caravane de retour de l'Empire a été attaquée" + Pillages.par(level.getServer(), pilleur) + "§r : elle rentrait vide, rien n'est perdu.");
            }
            contracts.remove(contract);
            setDirty();
            return;
        }
        final Crate crate = Crate.byId(contract.crate);
        // A caravan waiting at the door has already filed part of its load: only what it still carries is lost
        final int carried = contract.carried();
        final long earned = contract.escrowDelivered();
        Pillages.noter(level.getServer(), contract.seller, pilleur, contract.crate, crate == null ? 0 : carried, contract.goods);
        if (contract.hotelVentes())
        {
            for (final ItemStack good : contract.goods)
            {
                dropStack(level, at, good);
            }
            contract.goods.clear();
        }
        else if (crate != null && carried > 0)
        {
            dropCrates(level, at, crate, carried);
        }
        final IColony buyer = colonies.apply(contract.buyer);
        final IColony seller = colonies.apply(contract.seller);
        final String rendu = rendreSequestre(level.getServer(), contract, buyer, contract.escrow - earned);
        if (buyer != null)
        {
            Diplomacy.notifyMembers(level.getServer(), buyer, "§cLa caravane de " + (seller == null ? "?" : seller.getName()) + " a été pillée" + Pillages.par(level.getServer(), pilleur) + "§r : " + rendu + ".");
        }
        if (seller != null)
        {
            if (earned > 0)
            {
                RegionalTreasury.get(level.getServer()).credit(seller, earned);
            }
            Diplomacy.notifyMembers(level.getServer(), seller, "§cTa caravane vers " + (contract.imperial() ? "l'Empire" : buyer == null ? "?" : buyer.getName()) + " a été pillée" + Pillages.par(level.getServer(), pilleur) + "§r : "
                                                                 + (earned > 0 ? "les caisses restantes sont perdues, " + earned + " versés pour celles déjà livrées." : contract.hotelVentes() ? "les marchandises sont perdues." : "les caisses sont perdues.")
                                                                 + Pillages.vengeance(level.getServer(), contract.seller, pilleur));
        }
        contracts.remove(contract);
        setDirty();
    }

    /**
     * A purchase from the Empire pillaged. On the way out the caravan is empty: nothing drops, the town gets its price back
     * and the Empire its crates. On the way back it carries the crates: they drop where it fell and nothing is given back.
     */
    private static void plunderAchat(final ServerLevel level, final Contract contract, final BlockPos at, @Nullable final IColony buyer,
      @Nullable final ServerPlayer pilleur)
    {
        final MinecraftServer server = level.getServer();
        final Crate crate = Crate.byId(contract.crate);
        if (contract.phase == Contract.ALLER)
        {
            if (crate != null && !contract.offerte)
            {
                final ImperialMarket market = ImperialMarket.get(server);
                market.setStock(crate, market.stock(crate) + contract.quantity);
            }
            final String rendu = contract.offerte ? "la caisse offerte est perdue" : rendrePrix(server, contract, buyer, contract.prix);
            if (buyer != null)
            {
                Diplomacy.notifyMembers(server, buyer, "§cTa caravane vers l'Empire a été pillée à l'aller" + Pillages.par(server, pilleur) + "§r : " + rendu + ".");
            }
            contract.prix = 0;
            contract.prixBourse = 0;
            return;
        }
        final int carried = contract.carried();
        Pillages.noter(server, contract.buyer, pilleur, contract.crate, crate == null ? 0 : carried, List.of());
        if (crate != null && carried > 0)
        {
            dropCrates(level, at, crate, carried);
        }
        if (buyer != null)
        {
            Diplomacy.notifyMembers(server, buyer, "§cTa caravane de retour de l'Empire a été pillée" + Pillages.par(server, pilleur) + "§r : les caisses sont perdues." + Pillages.vengeance(server, contract.buyer, pilleur));
        }
    }

    /**
     * A caravan entity saved in a world without its contract (or reloaded after a restart) is just removed: the
     * road tick spawns a fresh one when a player is near.
     */
    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel() instanceof ServerLevel level && !event.getEntity().getTags().contains(CART_TAG) && fr.kodistan.interregne.ecurie.Montures.disponible()
              && CaravanEntities.Chariots.estCharrette(event.getEntity()))
        {
            onCartJoin(event, level);
            return;
        }
        if (event.getLevel() instanceof ServerLevel level && isCaravanEntity(event.getEntity()))
        {
            final Contract contract = get(level.getServer()).ofPuppet(event.getEntity());
            if (contract == null)
            {
                event.setCanceled(true);
            }
        }
    }

    /**
     * A cart of Icy's Better Horses joins the world, whoever made it: bound to a caravan's horse it becomes the caravan's
     * (marked, unbreakable, known to the contract), or is refused if that horse has no contract any more. A cart standing on
     * its own where a caravan's horse has just died is the mod's death drop ({@code HorseCartEntity.strand}), refused too:
     * the harness is emptied before, this is only the net under it.
     */
    private static void onCartJoin(final EntityJoinLevelEvent event, final ServerLevel level)
    {
        final Entity cart = event.getEntity();
        final Entity horse = CaravanEntities.Chariots.chevalDe(cart);
        if (horse != null && horse.getTags().contains(PUPPET_TAG))
        {
            final Contract contract = get(level.getServer()).ofPuppet(horse);
            if (contract == null)
            {
                event.setCanceled(true);
                return;
            }
            CaravanEntities.Chariots.marquer(cart);
            contract.cart = cart.getUUID();
            return;
        }
        if (horse == null && diedHere(level, cart.position()))
        {
            event.setCanceled(true);
        }
    }

    /** Where caravan horses died during the tick {@link #deathsTick}: the strand net looks no further back. */
    private static final List<net.minecraft.world.phys.Vec3> deaths = new ArrayList<>();
    private static long deathsTick = -1;

    private static void diedAt(final ServerLevel level, final net.minecraft.world.phys.Vec3 at)
    {
        if (deathsTick != level.getGameTime())
        {
            deaths.clear();
            deathsTick = level.getGameTime();
        }
        deaths.add(at);
    }

    private static boolean diedHere(final ServerLevel level, final net.minecraft.world.phys.Vec3 at)
    {
        return deathsTick == level.getGameTime() && deaths.stream().anyMatch(dead -> dead.distanceToSqr(at) < 6.0 * 6.0);
    }

    /**
     * Nobody mounts the mule, opens its chest or talks to the driver: they belong to the road.
     */
    @SubscribeEvent
    public static void onInteract(final net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event)
    {
        if (isCaravanEntity(event.getTarget()))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInteractAt(final net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific event)
    {
        if (isCaravanEntity(event.getTarget()))
        {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ save

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Contract contract : contracts)
        {
            final CompoundTag entry = contract.save();
            if (!contract.goods.isEmpty())
            {
                final ListTag goods = new ListTag();
                for (final ItemStack good : contract.goods)
                {
                    goods.add(good.save(registries));
                }
                entry.put("goods", goods);
            }
            list.add(entry);
        }
        tag.put("contracts", list);
        tag.putLong("next", nextId);
        tag.putIntArray("offres", List.copyOf(offresPrises));
        return tag;
    }

    /** For the GameTests: a saved state read back. */
    public static Contracts loadForTests(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        return load(tag, registries);
    }

    private static Contracts load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Contracts data = new Contracts();
        for (final Tag entry : tag.getList("contracts", Tag.TAG_COMPOUND))
        {
            final Contract contract = Contract.load((CompoundTag) entry);
            for (final Tag good : ((CompoundTag) entry).getList("goods", Tag.TAG_COMPOUND))
            {
                ItemStack.parse(registries, good).ifPresent(contract.goods::add);
            }
            data.contracts.add(contract);
        }
        data.nextId = Math.max(1, tag.getLong("next"));
        for (final int colony : tag.getIntArray("offres"))
        {
            data.offresPrises.add(colony);
        }
        return data;
    }
}
