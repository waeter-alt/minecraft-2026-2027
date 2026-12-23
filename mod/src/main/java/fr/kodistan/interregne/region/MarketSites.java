package fr.kodistan.interregne.region;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Where the Marchés impériaux stand, so a caravan can be sent to one. A market registers itself when placed or used;
 * one that no longer stands is dropped by whoever looks ({@link fr.kodistan.interregne.commerce.ImperialGate}).
 */
public final class MarketSites extends SavedData
{
    private static final String NAME = "interregne_market_sites";

    private final Set<Long> sites = new LinkedHashSet<>();
    /** The world already got its first market ({@code ImperialMarketSeed}): one an Intendant removes stays removed. */
    private boolean seeded;
    /**
     * Where the roads to the Empire end in a world with an imperial city: the ground block at the south gate, out of the
     * city's lands (packed, 0 for none). Set once ({@code ImperialGate.porteSud}); it no longer moves after, so the roads
     * built to it keep ending there.
     */
    private long porteSud;
    /**
     * The south gate of the world last loaded, for {@code ImperialRoutes}, whose road keys are worked out without a
     * server at hand. 0 for none; reset when a server stops ({@code PorteSudSeed}).
     */
    private static volatile long courante;

    public MarketSites()
    {
        // A world without this file yet has no south gate: never keep the one of a world loaded before
        courante = 0;
    }

    public boolean seeded()
    {
        return seeded;
    }

    public void markSeeded()
    {
        if (!seeded)
        {
            seeded = true;
            setDirty();
        }
    }

    /**
     * The south gate's ground block, null while none is set.
     */
    @Nullable
    public BlockPos porteSud()
    {
        return porteSud == 0 ? null : BlockPos.of(porteSud);
    }

    /**
     * Sets the south gate's ground block, null to forget it (recomputed at the next need).
     */
    public void setPorteSud(@Nullable final BlockPos pos)
    {
        final long packed = pos == null ? 0 : pos.asLong();
        courante = packed;
        if (packed != porteSud)
        {
            porteSud = packed;
            setDirty();
        }
    }

    /**
     * Whether this is the south gate of the world last loaded.
     */
    public static boolean estPorteSud(final BlockPos pos)
    {
        final long current = courante;
        return current != 0 && current == pos.asLong();
    }

    /**
     * Forgets the last world's south gate (a server stopping: the next world loads its own).
     */
    public static void oublierCourante()
    {
        courante = 0;
    }

    public static MarketSites get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(MarketSites::new, MarketSites::load, null), NAME);
    }

    public void add(final BlockPos pos)
    {
        if (sites.add(pos.asLong()))
        {
            setDirty();
        }
    }

    public void remove(final BlockPos pos)
    {
        if (sites.remove(pos.asLong()))
        {
            setDirty();
        }
    }

    public List<BlockPos> all()
    {
        final List<BlockPos> list = new ArrayList<>();
        for (final long packed : sites)
        {
            list.add(BlockPos.of(packed));
        }
        return list;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        tag.putLongArray("sites", sites.stream().mapToLong(Long::longValue).toArray());
        tag.putBoolean("seeded", seeded);
        tag.putLong("porteSud", porteSud);
        return tag;
    }

    private static MarketSites load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final MarketSites data = new MarketSites();
        for (final long packed : tag.getLongArray("sites"))
        {
            data.sites.add(packed);
        }
        data.seeded = tag.getBoolean("seeded");
        data.porteSud = tag.getLong("porteSud");
        courante = data.porteSud;
        return data;
    }
}
