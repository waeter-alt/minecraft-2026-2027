package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What each player just sold to each vendor, so a sale made by mistake can be bought back at exactly the price received:
 * the last {@link #KEPT} sales per player and vendor, for {@link #TTL_TICKS}, in memory only (gone at logout or restart).
 * Every sale gets an id that never repeats, so a window that is out of date names a sale that no longer exists instead of
 * the one that took its place in the list.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RecentSales
{
    public static final int  KEPT      = 6;
    public static final long TTL_TICKS = 10 * 60 * 20L;

    /**
     * {@code item} has a count of 1 and {@code units} is how many were sold; {@code lot} is the auction house lot they went
     * into (-1 at a vendor, who stocks nothing).
     */
    public record Sale(int id, ItemStack item, int units, long price, long at, int lot)
    {
        public ShopStatePayload.Recent shown()
        {
            return new ShopStatePayload.Recent(id, item.copyWithCount(Math.min(units, item.getMaxStackSize())), units, price);
        }

        /** The sold items as stacks no bigger than the item allows. */
        public List<ItemStack> stacks()
        {
            final List<ItemStack> list = new ArrayList<>();
            int left = units;
            while (left > 0)
            {
                final int n = Math.min(left, item.getMaxStackSize());
                list.add(item.copyWithCount(n));
                left -= n;
            }
            return list;
        }
    }

    private static final Map<UUID, Map<String, Deque<Sale>>> SALES = new HashMap<>();
    private static int nextId = 1;

    private RecentSales()
    {
    }

    private static long now(final ServerPlayer player)
    {
        return player.server.overworld().getGameTime();
    }

    private static Deque<Sale> of(final ServerPlayer player, final String vendor)
    {
        final Deque<Sale> sales = SALES.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).computeIfAbsent(vendor, k -> new ArrayDeque<>());
        final long now = now(player);
        sales.removeIf(sale -> now - sale.at() >= TTL_TICKS || now < sale.at());
        return sales;
    }

    /** The game is paused (admin/Pause): a sale may be bought back {@code dt} ticks longer. Only ever forward. */
    public static void slideGameTime(final long dt)
    {
        if (dt <= 0)
        {
            return;
        }
        for (final Map<String, Deque<Sale>> byVendor : SALES.values())
        {
            for (final Deque<Sale> sales : byVendor.values())
            {
                final List<Sale> moved = sales.stream().map(s -> new Sale(s.id(), s.item(), s.units(), s.price(), s.at() + dt, s.lot())).toList();
                sales.clear();
                sales.addAll(moved);
            }
        }
    }

    /**
     * Remembers a sale; returns its id.
     */
    public static int record(final ServerPlayer player, final String vendor, final ItemStack item, final int units, final long price, final int lot)
    {
        final Deque<Sale> sales = of(player, vendor);
        final Sale sale = new Sale(nextId++, item.copyWithCount(1), units, price, now(player), lot);
        sales.addFirst(sale);
        while (sales.size() > KEPT)
        {
            sales.removeLast();
        }
        return sale.id();
    }

    /** This player's sales to this vendor that may still be bought back, the newest first. */
    public static List<Sale> list(final ServerPlayer player, final String vendor)
    {
        return List.copyOf(of(player, vendor));
    }

    public static List<ShopStatePayload.Recent> shown(final ServerPlayer player, final String vendor)
    {
        return list(player, vendor).stream().map(Sale::shown).toList();
    }

    @Nullable
    public static Sale find(final ServerPlayer player, final String vendor, final int id)
    {
        for (final Sale sale : of(player, vendor))
        {
            if (sale.id() == id)
            {
                return sale;
            }
        }
        return null;
    }

    public static void forget(final ServerPlayer player, final String vendor, final int id)
    {
        of(player, vendor).removeIf(sale -> sale.id() == id);
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        SALES.remove(event.getEntity().getUUID());
    }
}
