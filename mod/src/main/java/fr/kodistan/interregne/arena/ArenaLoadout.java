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
 * the menu does not protect longer. Changing at the counter swaps the kit's items and keeps the ammunition count
 * (converted, capped); {@code kitSwapCooldownSeconds} between two such changes. The client is never trusted: every
 * check is made here, the payment in the same call as the balance check ({@link Influence#tryRemove}).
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

    private ArenaLoadout()
    {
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

    /** At the entry and at each respawn, on an empty inventory: the player's kit, new, with its starting ammunition. */
    public static void give(final ServerPlayer player)
    {
        final Session session = session(player);
        final ArenaKit kit = current(player);
        session.current = kit.id();
        place(player, kit);
        giveAmmo(player, kit, kit.ammo() == null ? 0 : kit.ammo().start());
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

    /** The ammunition in the bag first (slot 9 on), where the base kit always had its arrows. */
    private static void giveAmmo(final ServerPlayer player, final ArenaKit kit, final int count)
    {
        final Item item = ArenaKits.ammoItem(kit);
        int left = count;
        final Inventory inventory = player.getInventory();
        for (int index = 9; index < Inventory.INVENTORY_SIZE && left > 0; index++)
        {
            if (inventory.getItem(index).isEmpty())
            {
                final ItemStack stack = ArenaKits.ammo(kit, Math.min(left, item.getDefaultMaxStackSize()));
                inventory.setItem(index, stack);
                left -= stack.getCount();
            }
        }
        while (left > 0)
        {
            final ItemStack stack = ArenaKits.ammo(kit, Math.min(left, item.getDefaultMaxStackSize()));
            if (stack.isEmpty())
            {
                break;
            }
            left -= stack.getCount();
            inventory.placeItemBackInInventory(stack);
        }
    }

    /** How many of the kit's ammunition the player carries; 0 for a melee kit. */
    public static int ammo(final ServerPlayer player, final ArenaKit kit)
    {
        return kit.ammo() == null ? 0 : player.getInventory().countItem(ArenaKits.ammoItem(kit));
    }

    /**
     * A crystal touched (pedestal or ground, mod/docs/mode-pvp.md 5.2), converted for the player's kit: real runes or
     * arrows of the kit, under its cap, into the stacks already there; for a melee kit, its cooldowns shortened in
     * proportion (small: {@code crystalCooldownSmall}, large: {@code crystalCooldownLarge}).
     *
     * @return whether it was taken: false at the cap, or for a melee kit with no cooldown running, where it stays
     */
    public static boolean applyCrystal(final ServerPlayer player, final boolean large)
    {
        final ArenaKit kit = current(player);
        if (kit.recharge())
        {
            // Nothing to shorten: the crystal stays for when it is worth something
            if (!ArenaCooldowns.anyRunning(player))
            {
                return false;
            }
            ArenaCooldowns.reduce(player, large ? Config.ARENA_CRYSTAL_COOLDOWN_LARGE.get() : Config.ARENA_CRYSTAL_COOLDOWN_SMALL.get());
            return true;
        }
        final int had = ammo(player, kit);
        final int gained = ArenaAmmo.gained(had, kit.ammo().cap(), large ? Config.ARENA_AMMO_LARGE.get() : Config.ARENA_AMMO_SMALL.get());
        if (gained <= 0)
        {
            return false;
        }
        final Item item = ArenaKits.ammoItem(kit);
        int left = gained;
        while (left > 0)
        {
            final ItemStack stack = ArenaKits.ammo(kit, Math.min(left, item.getDefaultMaxStackSize()));
            if (stack.isEmpty())
            {
                break;
            }
            final int size = stack.getCount();
            player.getInventory().add(stack);
            left -= size - stack.getCount();
            if (!stack.isEmpty())
            {
                // A full bag: what did not fit is not given, never dropped
                break;
            }
        }
        if (left == gained)
        {
            return false;
        }
        player.inventoryMenu.broadcastChanges();
        ArenaHud.push(player);
        return true;
    }

    /**
     * A change at the counter: the old kit's items go, the new kit's come, and the ammunition count stays (converted,
     * capped). What is not of the old kit (a rare item picked up) stays where it is.
     */
    private static void swap(final ServerPlayer player, final ArenaKit from, final ArenaKit to)
    {
        final int had = ammo(player, from);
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
        if (from.ammo() != null)
        {
            old.add(ArenaKits.ammoItem(from));
        }
        player.getInventory().clearOrCountMatchingItems(stack -> old.contains(stack.getItem()), -1, player.inventoryMenu.getCraftSlots());
        place(player, to);
        giveAmmo(player, to, ArenaAmmo.convert(from.ammo(), had, to.ammo()));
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
        final boolean bought = !session.owned.contains(kit.id());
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
        final boolean bought = !session.owned.contains(kit.id());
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
        if (session.owned.contains(kit.id()))
        {
            return null;
        }
        final MinecraftServer server = player.server;
        if (!Influence.tryRemove(server, player.getUUID(), kit.price(), "kit d'arène " + kit.id()))
        {
            return new Refusal("interregne.arena.kit.refused.influence", Influence.get(server, player.getUUID()), kit.price());
        }
        session.owned.add(kit.id());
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
            if (items.size() < 5 && kit.ammo() != null)
            {
                items.add(ArenaKits.ammo(kit, kit.ammo().start()));
            }
            kits.add(new ArenaKitsPayload.Kit(kit.id(), kit.name(), ArenaKits.icon(kit), kit.price(), items, kit.recharge()));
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
        return new ArenaKitsPayload(kits, List.copyOf(session.owned), current(player).id(), Influence.get(player.server, player.getUUID()),
          context, window, cooldownTicks(session, now));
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
        }
    }

    /** At the exit: the kits bought and the counter are forgotten. */
    static void forget(final ServerPlayer player)
    {
        SESSIONS.remove(player.getUUID());
    }

    /** What the HUD shows of the kit: its id and ammunition. */
    static void fillHud(final ServerPlayer player, final ArenaHud.State state)
    {
        final ArenaKit kit = current(player);
        state.kit = kit.id();
        state.recharge = kit.recharge();
        if (kit.ammo() != null)
        {
            state.ammoItem = kit.ammo().item();
            state.ammoCap = kit.ammo().cap();
            state.ammo = ammo(player, kit);
        }
    }
}
