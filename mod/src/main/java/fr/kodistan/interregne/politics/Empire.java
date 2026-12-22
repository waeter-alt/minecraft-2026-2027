package fr.kodistan.interregne.politics;

import fr.kodistan.interregne.music.CityZone;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Empire's state, saved with the world: who the Intendants are, the edicts in force, the imperial treasury, the tithe schedule and what each colony has delivered for the current tithe.
 */
public final class Empire extends SavedData
{
    private static final String NAME = "interregne_empire";

    /**
     * Weight of the tithe, set by edict: Clémente, Ordinaire, Écrasante.
     */
    public enum TitheWeight
    {
        CLEMENTE("Clémente", 0.5),
        ORDINAIRE("Ordinaire", 1.0),
        ECRASANTE("Écrasante", 2.0);

        private final String label;
        private final double factor;

        TitheWeight(final String label, final double factor)
        {
            this.label = label;
            this.factor = factor;
        }

        public String label()
        {
            return label;
        }

        public double factor()
        {
            return factor;
        }
    }

    private final Set<UUID> intendants = new HashSet<>();
    private TitheWeight titheWeight = TitheWeight.ORDINAIRE;
    /** The weight the current tithe was demanded with: an edict passed during a tithe waits for the next one. */
    private TitheWeight titheWeightInForce = TitheWeight.ORDINAIRE;
    private long treasury;
    private long titheDueAt;
    private boolean titheActive;

    /**
     * Crates delivered for the current tithe, by colony key ("dimension:id") then crate id.
     */
    private final Map<String, Map<String, Integer>> delivered = new HashMap<>();

    /**
     * Presence Influence earned today and online minutes counted toward the next point, per player.
     */
    private final Map<UUID, Integer> presenceToday = new HashMap<>();
    private long presenceDay = -1;

    /**
     * Where the imperial city's theme plays (see {@code music.CityMusicCommands}); null until an Intendant or the citadel's generation sets it.
     */
    @Nullable
    private CityZone cityZone;

    public static Empire get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Empire::new, Empire::load, null), NAME);
    }

    public Set<UUID> intendants()
    {
        return intendants;
    }

    public boolean isIntendant(final UUID player)
    {
        return intendants.contains(player);
    }

    /** The weight decreed by the last edict: the one the next tithe will be demanded with. */
    public TitheWeight titheWeight()
    {
        return titheWeight;
    }

    /** The weight of the tithe running now (Duncan, 2026-12-22: an edict applies from the next tithe only). */
    public TitheWeight titheWeightInForce()
    {
        return titheActive ? titheWeightInForce : titheWeight;
    }

    public void setTitheWeight(final TitheWeight weight)
    {
        titheWeight = weight;
        setDirty();
    }

    public long treasury()
    {
        return treasury;
    }

    public void addTreasury(final long amount)
    {
        treasury = Math.max(0, treasury + amount);
        setDirty();
    }

    public long titheDueAt()
    {
        return titheDueAt;
    }

    public boolean titheActive()
    {
        return titheActive;
    }

    public void startTithe(final long dueAt)
    {
        titheActive = true;
        titheDueAt = dueAt;
        titheWeightInForce = titheWeight;
        delivered.clear();
        setDirty();
    }

    /** The game is paused (admin/Pause): the tithe falls due {@code dtMillis} later. Only ever forward. */
    public void slideTithe(final long dtMillis)
    {
        if (titheActive && dtMillis > 0)
        {
            titheDueAt += dtMillis;
            setDirty();
        }
    }

    public void endTithe()
    {
        titheActive = false;
        delivered.clear();
        setDirty();
    }

    /** A deleted colony's tithe deliveries are dropped: a town founded under the same id owes the whole tithe. */
    public void forgetDelivered(final String colonyKey)
    {
        if (delivered.remove(colonyKey) != null)
        {
            setDirty();
        }
    }

    public boolean hasDelivered(final String colonyKey)
    {
        final Map<String, Integer> done = delivered.get(colonyKey);
        return done != null && !done.isEmpty();
    }

    public Map<String, Integer> deliveredBy(final String colonyKey)
    {
        return delivered.computeIfAbsent(colonyKey, key -> new HashMap<>());
    }

    @Nullable
    public CityZone cityZone()
    {
        return cityZone;
    }

    public void setCityZone(@Nullable final CityZone zone)
    {
        cityZone = zone;
        setDirty();
    }

    public void markDirty()
    {
        setDirty();
    }

    /**
     * Presence points earned today, resetting at each new real day.
     */
    public int presenceToday(final UUID player, final long day)
    {
        if (day != presenceDay)
        {
            presenceDay = day;
            presenceToday.clear();
        }
        return presenceToday.getOrDefault(player, 0);
    }

    public void addPresence(final UUID player)
    {
        presenceToday.merge(player, 1, Integer::sum);
        setDirty();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ListTag list = new ListTag();
        intendants.forEach(uuid -> list.add(StringTag.valueOf(uuid.toString())));
        tag.put("intendants", list);
        tag.putString("titheWeight", titheWeight.name());
        tag.putString("titheWeightInForce", titheWeightInForce.name());
        tag.putLong("treasury", treasury);
        tag.putLong("titheDueAt", titheDueAt);
        tag.putBoolean("titheActive", titheActive);
        final CompoundTag deliveries = new CompoundTag();
        delivered.forEach((colony, crates) -> {
            final CompoundTag entry = new CompoundTag();
            crates.forEach(entry::putInt);
            deliveries.put(colony, entry);
        });
        tag.put("delivered", deliveries);
        if (cityZone != null)
        {
            tag.put("cityZone", cityZone.save());
        }
        // Saved so that a restart does not hand everyone a fresh daily cap of presence Influence
        tag.putLong("presenceDay", presenceDay);
        final CompoundTag presence = new CompoundTag();
        presenceToday.forEach((player, points) -> presence.putInt(player.toString(), points));
        tag.put("presenceToday", presence);
        return tag;
    }

    static Empire load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final Empire empire = new Empire();
        tag.getList("intendants", Tag.TAG_STRING).forEach(entry -> empire.intendants.add(UUID.fromString(entry.getAsString())));
        try
        {
            empire.titheWeight = TitheWeight.valueOf(tag.getString("titheWeight"));
        }
        catch (final IllegalArgumentException e)
        {
            empire.titheWeight = TitheWeight.ORDINAIRE;
        }
        try
        {
            empire.titheWeightInForce = TitheWeight.valueOf(tag.getString("titheWeightInForce"));
        }
        catch (final IllegalArgumentException e)
        {
            empire.titheWeightInForce = empire.titheWeight;
        }
        empire.treasury = tag.getLong("treasury");
        empire.titheDueAt = tag.getLong("titheDueAt");
        empire.titheActive = tag.getBoolean("titheActive");
        final CompoundTag deliveries = tag.getCompound("delivered");
        for (final String colony : deliveries.getAllKeys())
        {
            final CompoundTag entry = deliveries.getCompound(colony);
            final Map<String, Integer> crates = new HashMap<>();
            entry.getAllKeys().forEach(crate -> crates.put(crate, entry.getInt(crate)));
            empire.delivered.put(colony, crates);
        }
        empire.cityZone = CityZone.load(tag.contains("cityZone", Tag.TAG_COMPOUND) ? tag.getCompound("cityZone") : null);
        empire.presenceDay = tag.contains("presenceDay") ? tag.getLong("presenceDay") : -1;
        final CompoundTag presence = tag.getCompound("presenceToday");
        for (final String player : presence.getAllKeys())
        {
            empire.presenceToday.put(UUID.fromString(player), presence.getInt(player));
        }
        return empire;
    }
}
