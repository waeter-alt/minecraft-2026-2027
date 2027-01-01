package fr.kodistan.interregne.arena.build;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per player, on the overworld: the builds bought, and the last one equipped (docs/oneshot/arenes-combat-conception.md,
 * 5.2). Only purchases: the two builds of the player's class are theirs by calculation, never written here, so that a
 * change of class takes them back unless they were bought or improved.
 */
public final class ArenaBuildsData extends SavedData
{
    public static final String NAME = "interregne_arenes_builds";
    private static final String PLAYERS = "joueurs";
    private static final String LEVELS = "niveaux";
    private static final String WORN = "porte";

    private static final class Entree
    {
        final Map<String, Integer> niveaux = new HashMap<>();
        String porte = "";
    }

    private final Map<UUID, Entree> joueurs = new HashMap<>();

    public static ArenaBuildsData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ArenaBuildsData::new, ArenaBuildsData::load, null), NAME);
    }

    /** Level bought: 0 when never bought, 1 or 2. */
    public int niveau(final UUID joueur, final String build)
    {
        final Entree entree = joueurs.get(joueur);
        return entree == null ? 0 : entree.niveaux.getOrDefault(build, 0);
    }

    public void setNiveau(final UUID joueur, final String build, final int niveau)
    {
        joueurs.computeIfAbsent(joueur, k -> new Entree()).niveaux.put(build, Math.clamp(niveau, 1, ArenaBuild.NIVEAU_MAX));
        setDirty();
    }

    /** Id of the last build equipped, empty for the player's own equipment. */
    public String porte(final UUID joueur)
    {
        final Entree entree = joueurs.get(joueur);
        return entree == null ? "" : entree.porte;
    }

    public void setPorte(final UUID joueur, final String build)
    {
        if (!porte(joueur).equals(build))
        {
            joueurs.computeIfAbsent(joueur, k -> new Entree()).porte = build;
            setDirty();
        }
    }

    public void oublier(final UUID joueur)
    {
        if (joueurs.remove(joueur) != null)
        {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final CompoundTag tous = new CompoundTag();
        joueurs.forEach((uuid, entree) -> {
            if (entree.niveaux.isEmpty() && entree.porte.isEmpty())
            {
                return;
            }
            final CompoundTag niveaux = new CompoundTag();
            entree.niveaux.forEach(niveaux::putInt);
            final CompoundTag un = new CompoundTag();
            un.put(LEVELS, niveaux);
            un.putString(WORN, entree.porte);
            tous.put(uuid.toString(), un);
        });
        tag.put(PLAYERS, tous);
        return tag;
    }

    public static ArenaBuildsData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ArenaBuildsData data = new ArenaBuildsData();
        final CompoundTag tous = tag.getCompound(PLAYERS);
        for (final String cle : tous.getAllKeys())
        {
            final UUID uuid;
            try
            {
                uuid = UUID.fromString(cle);
            }
            catch (final IllegalArgumentException e)
            {
                continue;
            }
            final CompoundTag un = tous.getCompound(cle);
            final Entree entree = new Entree();
            final CompoundTag niveaux = un.getCompound(LEVELS);
            for (final String build : niveaux.getAllKeys())
            {
                // A build gone from the files stays written: it was paid for, and may come back
                if (niveaux.getInt(build) > 0)
                {
                    entree.niveaux.put(build, Math.min(niveaux.getInt(build), ArenaBuild.NIVEAU_MAX));
                }
            }
            entree.porte = un.getString(WORN);
            data.joueurs.put(uuid, entree);
        }
        return data;
    }
}
