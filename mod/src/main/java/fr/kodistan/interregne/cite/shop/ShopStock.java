package fr.kodistan.interregne.cite.shop;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * What is left of the limited offers. An offer has no entry until its first sale; the entry goes away (full stock
 * again) once its restock time has passed since that sale.
 */
public final class ShopStock extends SavedData
{
    private static final String NAME = "interregne_cite_stock";
    private static final int TICKS_PER_MINUTE = 20 * 60;

    private static final class Entry
    {
        private int  left;
        private long since;

        private Entry(final int left, final long since)
        {
            this.left = left;
            this.since = since;
        }
    }

    private final Map<String, Entry> entries = new HashMap<>();

    public static ShopStock get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ShopStock::new, ShopStock::load, null), NAME);
    }

    private static String key(final String vendor, final ShopCatalog.Offer offer)
    {
        return vendor + "#" + offer.index();
    }

    /**
     * How many more can be sold now, -1 for no limit.
     */
    public int left(final String vendor, final ShopCatalog.Offer offer, final long gameTime)
    {
        if (!offer.limited())
        {
            return -1;
        }
        final Entry entry = entries.get(key(vendor, offer));
        if (entry == null)
        {
            return offer.stock();
        }
        if (offer.restockMinutes() > 0 && gameTime - entry.since >= (long) offer.restockMinutes() * TICKS_PER_MINUTE)
        {
            entries.remove(key(vendor, offer));
            setDirty();
            return offer.stock();
        }
        return Math.min(entry.left, offer.stock());
    }

    /** The game is paused (admin/Pause): every restock comes {@code dt} ticks later. Only ever forward. */
    public void slideGameTime(final long dt)
    {
        if (dt > 0 && !entries.isEmpty())
        {
            entries.values().forEach(entry -> entry.since += dt);
            setDirty();
        }
    }

    public void take(final String vendor, final ShopCatalog.Offer offer, final long gameTime)
    {
        if (!offer.limited())
        {
            return;
        }
        final int left = left(vendor, offer, gameTime);
        entries.computeIfAbsent(key(vendor, offer), k -> new Entry(left, gameTime)).left = Math.max(0, left - 1);
        setDirty();
    }

    private static ShopStock load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ShopStock stock = new ShopStock();
        for (final String key : tag.getAllKeys())
        {
            final CompoundTag e = tag.getCompound(key);
            stock.entries.put(key, new Entry(e.getInt("left"), e.getLong("since")));
        }
        return stock;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        entries.forEach((key, entry) -> {
            final CompoundTag e = new CompoundTag();
            e.putInt("left", entry.left);
            e.putLong("since", entry.since);
            tag.put(key, e);
        });
        return tag;
    }
}
