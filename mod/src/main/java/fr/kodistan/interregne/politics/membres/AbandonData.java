package fr.kodistan.interregne.politics.membres;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The abandoned towns (lot 4 of tuto-suite) and what the abandon changed in their MineColonies permissions, to put
 * it back when someone claims the town: the Neutral and Hostile ranks' flags as they were, and the players who were
 * Hostile.
 */
public final class AbandonData extends SavedData
{
    private static final String NAME = "interregne_abandon";

    /** One abandoned town. */
    public record Ville(String nom, long depuis, long neutre, long hostile, List<UUID> hostiles)
    {
    }

    private final Map<Integer, Ville> villes = new TreeMap<>();

    public static AbandonData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(AbandonData::new, AbandonData::load, null), NAME);
    }

    public boolean abandonnee(final int ville)
    {
        return villes.containsKey(ville);
    }

    @Nullable
    public Ville ville(final int ville)
    {
        return villes.get(ville);
    }

    public Set<Integer> ids()
    {
        return Set.copyOf(villes.keySet());
    }

    public void abandonner(final int ville, final Ville v)
    {
        villes.put(ville, v);
        setDirty();
    }

    @Nullable
    public Ville retirer(final int ville)
    {
        final Ville v = villes.remove(ville);
        if (v != null)
        {
            setDirty();
        }
        return v;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        villes.forEach((id, v) -> {
            final CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putString("nom", v.nom());
            t.putLong("depuis", v.depuis());
            t.putLong("neutre", v.neutre());
            t.putLong("hostile", v.hostile());
            final ListTag h = new ListTag();
            for (final UUID u : v.hostiles())
            {
                final CompoundTag ht = new CompoundTag();
                ht.putUUID("u", u);
                h.add(ht);
            }
            t.put("hostiles", h);
            list.add(t);
        });
        tag.put("villes", list);
        return tag;
    }

    /** Write then read back, as a server restart does (GameTests). */
    public static AbandonData relire(final AbandonData data)
    {
        return load(data.save(new CompoundTag(), null), null);
    }

    private static AbandonData load(final CompoundTag tag, @Nullable final HolderLookup.Provider registries)
    {
        final AbandonData d = new AbandonData();
        for (final Tag e : tag.getList("villes", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            final List<UUID> hostiles = new ArrayList<>();
            for (final Tag h : t.getList("hostiles", Tag.TAG_COMPOUND))
            {
                hostiles.add(((CompoundTag) h).getUUID("u"));
            }
            d.villes.put(t.getInt("id"), new Ville(t.getString("nom"), t.getLong("depuis"), t.getLong("neutre"), t.getLong("hostile"), List.copyOf(hostiles)));
        }
        return d;
    }
}
