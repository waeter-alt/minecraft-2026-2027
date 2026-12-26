package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Each arena player's kits for their session (mod/docs/mode-pvp.md, 4.2): the kit they have (or will have at the
 * respawn), the kits paid for, kept until the exit and given back free at each respawn, and the counter window.
 * <p>
 * A kit changes in two places. On the respawn screen, while dead: applied at the respawn. At the counter, only just
 * after appearing: the click on the clerk is checked (spawn protection, 4 blocks) and opens a window of
 * {@link #COUNTER_WINDOW_TICKS} for one change; the protection is too short to check it at the choice, and staying in
 * the menu does not protect longer. Changing at the counter swaps the kit's items (no kit has ammunition since
 * 2026-12-11: nothing to carry over); {@code kitSwapCooldownSeconds} between two such changes. The client is never trusted: every
 * check is made here, the payment in the same call as the balance check ({@link Influence#trySpend}).
 * <p>
 * While the kits are free (/arene freekit), a kit is taken without being bought: it is lost once they cost again.
 */
public final class ArenaLoadout
{
    /** Farthest a click on the clerk opens the counter from. */
    public static final double COUNTER_REACH = 4;
    /** Farthest a choice at the counter is still taken from, once the window is open. */
    public static final double COUNTER_KEEP = 6;
    public static final int COUNTER_WINDOW_TICKS = 15 * 20;

    private static final class Session
    {
        String current = ArenaKit.BASE;
        final Set<String> owned = new HashSet<>(Set.of(ArenaKit.BASE));
        /** Influence paid for the kits bought this session, given back when the arena closes under the player. */
        long paid;
        /** Server tick of the entry: appearing there counts as a respawn for the counter. */
        final int enteredAt;
        /** Server tick of the last change at the counter, null before the first. */
        @Nullable
        Integer lastSwap;
        @Nullable
        Counter counter;
        /** Server tick the player was first seen dead, -1 while alive: the respawn menu's countdown. */
        int deadSince = -1;

        Session(final int enteredAt)
        {
            this.enteredAt = enteredAt;
        }
    }

    /** A counter window: when it opened, and where the clerk stands. */
    private record Counter(int openedAt, Vec3 at)
    {
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static volatile boolean freeKits;

    private ArenaLoadout()
    {
    }

    /** Nothing to pay: an evening of free kits, or an admin nobody sees. */
    private static boolean free(final ServerPlayer player)
    {
        return freeKits || ArenaIncognito.is(player);
    }

    private static Session session(final ServerPlayer player)
    {
        return SESSIONS.computeIfAbsent(player.getUUID(), uuid -> new Session(player.server.getTickCount()));
    }

    /** The kit the player has now, or gets at the next respawn; the base kit when theirs left the game meanwhile. */
    public static ArenaKit current(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        final ArenaKit kit = session == null ? null : ArenaKits.get(session.current);
        return kit == null ? ArenaKits.base() : kit;
    }

    /** Ids of the kits bought for this session, the base kit included. */
    public static Set<String> owned(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        return session == null ? Set.of(ArenaKit.BASE) : Set.copyOf(session.owned);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Giving

    public static boolean freeKits()
    {
        return freeKits;
    }

    /** /arene freekit, and false at the arena's closing. The dead see the new prices at once. */
    public static void setFreeKits(final MinecraftServer server, final boolean free)
    {
        freeKits = free;
        for (final Map.Entry<UUID, Session> entry : SESSIONS.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null && ArenaDeath.isDead(player))
            {
                dropUnpaid(entry.getValue());
                send(player, ArenaKitsPayload.Context.RESPAWN);
            }
        }
    }

    /** At the server stop: nothing lives on into the next start, in solo especially. */
    static void reset()
    {
        freeKits = false;
    }

    /** A kit taken while free was never bought: once kits cost again, back to the base one. */
    private static void dropUnpaid(final Session session)
    {
        final ArenaKit kit = ArenaKits.get(session.current);
        if (!freeKits && !session.owned.contains(session.current) && kit != null && kit.price() > 0)
        {
            session.current = ArenaKit.BASE;
        }
    }

    /** At the entry and at each respawn, on an empty inventory: the player's kit, new. */
    public static void give(final ServerPlayer player)
    {
        final Session session = session(player);
        dropUnpaid(session);
        final ArenaKit kit = current(player);
        session.current = kit.id();
        place(player, kit);
    }

    private static void place(final ServerPlayer player, final ArenaKit kit)
    {
        final Inventory inventory = player.getInventory();
        for (final ArenaKit.Entry entry : kit.items())
        {
            final ItemStack stack;
            try
            {
                stack = ArenaKits.stack(entry, player.registryAccess());
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : objet {} du kit {} illisible, pas donné", entry.item(), kit.id(), e);
                continue;
            }
            final ArenaKit.Slot slot = entry.slot();
            switch (slot.where())
            {
                case HOTBAR, BAG -> put(inventory, slot.inventoryIndex(), stack);
                case HEAD -> wear(player, EquipmentSlot.HEAD, stack);
                case CHEST -> wear(player, EquipmentSlot.CHEST, stack);
                case LEGS -> wear(player, EquipmentSlot.LEGS, stack);
                case FEET -> wear(player, EquipmentSlot.FEET, stack);
                case OFFHAND -> wear(player, EquipmentSlot.OFFHAND, stack);
                case ACCESSORY ->
                {
                    if (!ArenaAccessories.get(player, slot.accessory()).isEmpty() || !ArenaAccessories.put(player, slot.accessory(), stack))
                    {
                        // Never lost: in the bag, the player can still wear it by hand
                        InterregneMod.LOGGER.warn("Arène : emplacement Accessories « {} » introuvable ou pris, {} du kit {} mis dans le sac",
                          slot.accessory(), entry.item(), kit.id());
                        inventory.placeItemBackInInventory(stack);
                    }
                }
            }
        }
    }

    private static void put(final Inventory inventory, final int index, final ItemStack stack)
    {
        if (inventory.getItem(index).isEmpty())
        {
            inventory.setItem(index, stack);
        }
        else
        {
            inventory.placeItemBackInInventory(stack);
        }
    }

    private static void wear(final ServerPlayer player, final EquipmentSlot slot, final ItemStack stack)
    {
        if (player.getItemBySlot(slot).isEmpty())
        {
            player.setItemSlot(slot, stack);
        }
        else
        {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    /** A change at the counter: the old kit's items go, the new kit's come. What is not of the old kit (a rare item picked up) stays. */
    private static void swap(final ServerPlayer player, final ArenaKit from, final ArenaKit to)
    {
        final Set<Item> old = new HashSet<>();
        for (final ArenaKit.Entry entry : from.items())
        {
            final Item item = BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(entry.item()));
            if (entry.slot().where() == ArenaKit.Where.ACCESSORY)
            {
                if (ArenaAccessories.get(player, entry.slot().accessory()).is(item))
                {
                    ArenaAccessories.put(player, entry.slot().accessory(), ItemStack.EMPTY);
                }
            }
            else
            {
                old.add(item);
            }
        }
        player.getInventory().clearOrCountMatchingItems(stack -> old.contains(stack.getItem()), -1, player.inventoryMenu.getCraftSlots());
        place(player, to);
        player.inventoryMenu.broadcastChanges();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The counter and the menu

    /**
     * A right click on the clerk: opens the counter window and the menu, if the player has just appeared and stands
     * close enough.
     *
     * @return the translation key of the refusal, null when the menu opened
     */
    @Nullable
    public static String openCounter(final ServerPlayer player, final ArenaVendor vendor)
    {
        final String refusal = counterRefusal(player, vendor.position());
        if (refusal != null)
        {
            tell(player, Component.translatable(refusal), ChatFormatting.RED);
            return refusal;
        }
        final Session session = session(player);
        session.counter = new Counter(player.server.getTickCount(), vendor.position());
        send(player, ArenaKitsPayload.Context.VENDOR);
        return null;
    }

    @Nullable
    private static String counterRefusal(final ServerPlayer player, final Vec3 vendor)
    {
        if (!ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return "interregne.arena.kit.refused.unknown";
        }
        if (!counterRule.test(player))
        {
            return "interregne.arena.kit.refused.protection";
        }
        if (player.position().distanceTo(vendor) > COUNTER_REACH)
        {
            return "interregne.arena.kit.refused.far";
        }
        return null;
    }

    /** Who may open the counter, besides standing close enough: {@link #justAppeared} until a feature sets another. */
    private static volatile Predicate<ServerPlayer> counterRule = ArenaLoadout::justAppeared;

    /**
     * Replaces the rule of who may open the counter (the safe zones: a player who appeared in it and is still there).
     * The distance to the clerk and the delay between two changes still hold.
     */
    public static void setCounterRule(final Predicate<ServerPlayer> rule)
    {
        counterRule = rule;
    }

    /** Under spawn protection, or within the same time of the entry (appearing at a spawn point too). */
    public static boolean justAppeared(final ServerPlayer player)
    {
        if (ArenaDeath.isProtected(player))
        {
            return true;
        }
        final Session session = SESSIONS.get(player.getUUID());
        return session != null && player.server.getTickCount() - session.enteredAt < Config.ARENA_SPAWN_PROTECTION_TICKS.get();
    }

    /** /arene dev guichet: the counter window opened where the player stands, whatever the protection. */
    public static void openCounterForDev(final ServerPlayer player)
    {
        session(player).counter = new Counter(player.server.getTickCount(), player.position());
        send(player, ArenaKitsPayload.Context.VENDOR);
    }

    /**
     * A kit picked in the menu.
     *
     * @return the translation key of the refusal, null when taken
     */
    @Nullable
    public static String choose(final ServerPlayer player, final String id, final ArenaKitsPayload.Context context)
    {
        final Refusal refusal = context == ArenaKitsPayload.Context.RESPAWN ? chooseAtRespawn(player, id) : chooseAtCounter(player, id);
        if (refusal != null)
        {
            tell(player, Component.translatable(refusal.key(), refusal.args()), ChatFormatting.RED);
        }
        if (ArenaSessions.inGame(player))
        {
            send(player, context);
        }
        return refusal == null ? null : refusal.key();
    }

    private record Refusal(String key, Object... args)
    {
    }

    @Nullable
    private static Refusal chooseAtRespawn(final ServerPlayer player, final String id)
    {
        if (!ArenaSessions.inGame(player))
        {
            return new Refusal("interregne.arena.kit.refused.unknown");
        }
        if (!ArenaDeath.isDead(player))
        {
            // Too late for this respawn: never carried over to the next death, never paid
            return new Refusal("interregne.arena.kit.refused.alive");
        }
        final ArenaKit kit = ArenaKits.get(id);
        if (kit == null)
        {
            return new Refusal("interregne.arena.kit.refused.unknown");
        }
        final Session session = session(player);
        final boolean bought = !freeKits && !session.owned.contains(kit.id());
        final Refusal unpaid = pay(player, session, kit);
        if (unpaid != null)
        {
            return unpaid;
        }
        session.current = kit.id();
        tell(player, bought && kit.price() > 0 ? Component.translatable("interregne.arena.kit.bought", kit.name(), kit.price())
          : Component.translatable("interregne.arena.kit.next", kit.name()), ChatFormatting.GREEN);
        return null;
    }

    @Nullable
    private static Refusal chooseAtCounter(final ServerPlayer player, final String id)
    {
        if (!ArenaSessions.inGame(player) || ArenaDeath.isDead(player))
        {
            return new Refusal("interregne.arena.kit.refused.unknown");
        }
        final Session session = session(player);
        final int now = player.server.getTickCount();
        final Counter counter = session.counter;
        if (counter == null || now - counter.openedAt() > COUNTER_WINDOW_TICKS)
        {
            session.counter = null;
            return new Refusal("interregne.arena.kit.refused.window");
        }
        if (player.position().distanceTo(counter.at()) > COUNTER_KEEP)
        {
            return new Refusal("interregne.arena.kit.refused.far");
        }
        final int cooldown = cooldownTicks(session, now);
        if (cooldown > 0)
        {
            return new Refusal("interregne.arena.kit.refused.cooldown", (cooldown + 19) / 20);
        }
        final ArenaKit kit = ArenaKits.get(id);
        if (kit == null)
        {
            return new Refusal("interregne.arena.kit.refused.unknown");
        }
        final ArenaKit from = current(player);
        if (from.id().equals(kit.id()))
        {
            return null;
        }
        final boolean bought = !free(player) && !session.owned.contains(kit.id());
        final Refusal unpaid = pay(player, session, kit);
        if (unpaid != null)
        {
            return unpaid;
        }
        swap(player, from, kit);
        session.current = kit.id();
        session.lastSwap = now;
        session.counter = null;
        if (bought && kit.price() > 0)
        {
            tell(player, Component.translatable("interregne.arena.kit.bought", kit.name(), kit.price()), ChatFormatting.GREEN);
        }
        tell(player, Component.translatable("interregne.arena.kit.changed", kit.name()), ChatFormatting.GREEN);
        ArenaHud.push(player);
        return null;
    }

    /** A kit not yet bought this session is paid now, or refused with the balance untouched. */
    @Nullable
    private static Refusal pay(final ServerPlayer player, final Session session, final ArenaKit kit)
    {
        if (free(player) || session.owned.contains(kit.id()))
        {
            return null;
        }
        final MinecraftServer server = player.server;
        // Paid from the colony of the player's session; a free kit needs no colony
        final Integer colony = ArenaCamps.colonyOf(player);
        if (kit.price() > 0 && (colony == null || !Influence.trySpend(server, colony, kit.price(), "kit d'arène " + kit.id())))
        {
            return new Refusal("interregne.arena.kit.refused.influence", ArenaScoring.colonyInfluence(player), kit.price());
        }
        session.owned.add(kit.id());
        session.paid += Math.max(0, kit.price());
        return null;
    }

    private static int cooldownTicks(final Session session, final int now)
    {
        return session.lastSwap == null ? 0 : Math.max(0, session.lastSwap + Config.ARENA_KIT_SWAP_COOLDOWN_SECONDS.get() * 20 - now);
    }

    /** The menu's content for this player now. */
    public static ArenaKitsPayload payload(final ServerPlayer player, final ArenaKitsPayload.Context context)
    {
        final Session session = session(player);
        final int now = player.server.getTickCount();
        final List<ArenaKitsPayload.Kit> kits = new ArrayList<>();
        for (final ArenaKit kit : ArenaKits.all())
        {
            final List<ItemStack> items = new ArrayList<>();
            for (final ArenaKit.Entry entry : kit.items())
            {
                if (items.size() == 5)
                {
                    break;
                }
                try
                {
                    items.add(ArenaKits.stack(entry, player.registryAccess()));
                }
                catch (final RuntimeException ignored)
                {
                    // Logged when given
                }
            }
            kits.add(new ArenaKitsPayload.Kit(kit.id(), kit.name(), ArenaKits.icon(kit), free(player) ? 0 : kit.price(), items));
        }
        final int window;
        if (context == ArenaKitsPayload.Context.RESPAWN)
        {
            window = session.deadSince < 0 ? 0 : Math.max(0, Config.ARENA_RESPAWN_SECONDS.get() * 20 - (now - session.deadSince));
        }
        else
        {
            window = session.counter == null ? 0 : Math.max(0, COUNTER_WINDOW_TICKS - (now - session.counter.openedAt()));
        }
        final int leave = context == ArenaKitsPayload.Context.VENDOR && ArenaSessions.inGame(player) ? ArenaSessions.combatLockTicks(player) : -1;
        return new ArenaKitsPayload(kits, List.copyOf(session.owned), current(player).id(), ArenaScoring.colonyInfluence(player),
          context, window, cooldownTicks(session, now), leave);
    }

    private static void send(final ServerPlayer player, final ArenaKitsPayload.Context context)
    {
        PacketDistributor.sendToPlayer(player, payload(player, context));
    }

    private static void tell(final ServerPlayer player, final Component message, final ChatFormatting color)
    {
        player.sendSystemMessage(message.copy().withStyle(color));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hooks (registered by ArenaKitParts)

    /** Every tick: a player just dead gets the respawn menu's content, for the "Changer de kit" button. */
    static void tick(final MinecraftServer server)
    {
        final int now = server.getTickCount();
        for (final Map.Entry<UUID, Session> entry : SESSIONS.entrySet())
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            final Session session = entry.getValue();
            if (player == null || !ArenaDeath.isDead(player))
            {
                session.deadSince = -1;
            }
            else if (session.deadSince < 0)
            {
                session.deadSince = now;
                send(player, ArenaKitsPayload.Context.RESPAWN);
            }
        }
    }

    /** At an arena death: the counter window closes (the kits bought stay, given back at the respawn). */
    static void onDeath(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        if (session != null)
        {
            session.counter = null;
            dropUnpaid(session);
        }
    }

    /**
     * The arena closes under the player (pause, midnight, an admin's change): the Influence spent on kits this session
     * goes back to their colony. Not at a player's own exit.
     *
     * @return the amount given back
     */
    public static long refundKits(final ServerPlayer player)
    {
        final Session session = SESSIONS.get(player.getUUID());
        final Integer colony = ArenaCamps.colonyOf(player);
        if (session == null || session.paid <= 0 || colony == null)
        {
            return 0;
        }
        final long amount = session.paid;
        session.paid = 0;
        Influence.add(player.server, colony, amount, "kit d'arène remboursé (fermeture)");
        player.sendSystemMessage(Component.literal("L'arène ferme : tes kits te sont remboursés (" + amount + " d'Influence).").withStyle(ChatFormatting.GREEN));
        return amount;
    }

    /** At the exit: the kits bought and the counter are forgotten. */
    static void forget(final ServerPlayer player)
    {
        SESSIONS.remove(player.getUUID());
    }

    /** What the HUD shows of the kit: its id. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State state)
    {
        state.kit = current(player).id();
    }
}
