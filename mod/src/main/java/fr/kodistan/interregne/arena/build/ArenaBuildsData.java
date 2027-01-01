package fr.kodistan.interregne.arena.build;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/**
 * Per player, on the overworld: the builds bought, and the last one equipped (docs/oneshot/arenes-combat-conception.md,
 * 5.2). Only purchases: the two builds of the player's class are theirs by calculation, never written here.
 * <p>
 * Not written yet: signatures only, nothing is kept.
 */
public final class ArenaBuildsData extends SavedData
{
    public static final String NAME = "interregne_arenes_builds";

    public static ArenaBuildsData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ArenaBuildsData::new, ArenaBuildsData::load, null), NAME);
    }

    /** Level bought: 0 when never bought, 1 or 2. */
    public int niveau(final UUID joueur, final String build)
    {
        return 0;
    }

    public void setNiveau(final UUID joueur, final String build, final int niveau)
    {
    }

    /** Id of the last build equipped, empty for the player's own equipment. */
    public String porte(final UUID joueur)
    {
        return "";
    }

    public void setPorte(final UUID joueur, final String build)
    {
    }

    public void oublier(final UUID joueur)
    {
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        return tag;
    }

    public static ArenaBuildsData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        return new ArenaBuildsData();
    }
}
