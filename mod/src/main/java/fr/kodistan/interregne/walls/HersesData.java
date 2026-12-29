package fr.kodistan.interregne.walls;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The portcullises of every town's wall, saved with the world: where they are, which ones are wanted shut, and whether the
 * town was at war when last looked at. {@link Herses} is the only one to change it.
 */
final class HersesData extends SavedData
{
    private static final String NAME = "interregne_herses";

    /** One town's, by its key ({@code RegionalTreasury.keyOf}). */
    static final class Ville
    {
        final int colonie;
        boolean guerre;
        List<Herses.Herse> herses = List.of();
        /** The feet of those wanted shut. */
        final Set<BlockPos> fermees = new HashSet<>();

        Ville(final int colonie)
        {
            this.colonie = colonie;
        }
    }

    private final Map<String, Ville> villes = new HashMap<>();

    static HersesData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(HersesData::new, HersesData::load, null), NAME);
    }

    Map<String, Ville> villes()
    {
        return villes;
    }

    private static HersesData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final HersesData data = new HersesData();
        for (final String key : tag.getAllKeys())
        {
            final CompoundTag entry = tag.getCompound(key);
            final Ville ville = new Ville(entry.getInt("colonie"));
            ville.guerre = entry.getBoolean("guerre");
            final List<Herses.Herse> herses = new ArrayList<>();
            for (final Tag each : entry.getList("herses", Tag.TAG_COMPOUND))
            {
                final CompoundTag herse = (CompoundTag) each;
                final BlockPos pied = BlockPos.of(herse.getLong("pied"));
                herses.add(new Herses.Herse(key, ville.colonie, pied, herse.getBoolean("selonX"), herse.getInt("hauteur"), herse.getBoolean("bois"), herse.getInt("interieur"),
                  herse.getInt("recul")));
                if (herse.getBoolean("fermee"))
                {
                    ville.fermees.add(pied);
                }
            }
            ville.herses = List.copyOf(herses);
            data.villes.put(key, ville);
        }
        return data;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        villes.forEach((key, ville) -> {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("colonie", ville.colonie);
            entry.putBoolean("guerre", ville.guerre);
            final ListTag herses = new ListTag();
            for (final Herses.Herse each : ville.herses)
            {
                final CompoundTag herse = new CompoundTag();
                herse.putLong("pied", each.pied().asLong());
                herse.putBoolean("selonX", each.selonX());
                herse.putInt("hauteur", each.hauteur());
                herse.putBoolean("bois", each.bois());
                herse.putInt("interieur", each.interieur());
                herse.putInt("recul", each.recul());
                herse.putBoolean("fermee", ville.fermees.contains(each.pied()));
                herses.add(herse);
            }
            entry.put("herses", herses);
            tag.put(key, entry);
        });
        return tag;
    }
}
