package fr.kodistan.interregne.ecurie;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every player's horses. Kept with the overworld, not on the player, so a horse whose owner is offline can still be told from a
 * stale copy.
 */
public final class EcurieData extends SavedData
{
    private static final String NAME = "interregne_ecurie";

    /** One player's boxes. */
    public static final class Ecurie
    {
        final List<Monture> montures = new ArrayList<>();
        /** The one horse that may be out, null as long as there is none. */
        @Nullable
        UUID                active;
        /** The first horse is a gift waiting at the dealer's. */
        boolean             cadeau;
        /** The gift was given once already: never twice. */
        boolean             cadeauPris;
        /** The player has been in one of their saddles: the tutorial's step is behind them. */
        boolean             monte;

        public List<Monture> montures()
        {
            return List.copyOf(montures);
        }

        public boolean cadeau()
        {
            return cadeau;
        }

        @Nullable
        public Monture active()
        {
            return active == null ? null : monture(active);
        }

        @Nullable
        public Monture monture(final UUID id)
        {
            return montures.stream().filter(m -> m.id.equals(id)).findFirst().orElse(null);
        }
    }

    private final Map<UUID, Ecurie> joueurs = new HashMap<>();

    public static EcurieData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(EcurieData::new, EcurieData::load, null), NAME);
    }

    public Ecurie de(final UUID joueur)
    {
        return joueurs.computeIfAbsent(joueur, j -> new Ecurie());
    }

    /** This player's boxes, or null when they never had any: reading never creates an entry to save. */
    @Nullable
    public Ecurie trouver(final UUID joueur)
    {
        return joueurs.get(joueur);
    }

    private static EcurieData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final EcurieData data = new EcurieData();
        for (final String joueur : tag.getAllKeys())
        {
            final CompoundTag t = tag.getCompound(joueur);
            final Ecurie ecurie = data.de(UUID.fromString(joueur));
            for (final Tag m : t.getList("montures", Tag.TAG_COMPOUND))
            {
                final Race race = Race.de(((CompoundTag) m).getString("race"));
                if (race != null)
                {
                    ecurie.montures.add(Monture.load((CompoundTag) m, race));
                }
            }
            ecurie.active = t.hasUUID("active") ? t.getUUID("active") : null;
            ecurie.cadeau = t.getBoolean("cadeau");
            ecurie.cadeauPris = t.getBoolean("cadeau_pris");
            ecurie.monte = t.getBoolean("monte");
        }
        return data;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        joueurs.forEach((joueur, ecurie) -> {
            final CompoundTag t = new CompoundTag();
            final ListTag montures = new ListTag();
            ecurie.montures.forEach(m -> montures.add(m.save()));
            t.put("montures", montures);
            if (ecurie.active != null)
            {
                t.putUUID("active", ecurie.active);
            }
            t.putBoolean("cadeau", ecurie.cadeau);
            t.putBoolean("cadeau_pris", ecurie.cadeauPris);
            t.putBoolean("monte", ecurie.monte);
            tag.put(joueur.toString(), t);
        });
        return tag;
    }
}
