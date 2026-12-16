package fr.kodistan.interregne.admin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What /admin keeps with the world: the city's arrival point and the admins in test player mode.
 */
public final class AdminData extends SavedData
{
    private static final String NAME = "interregne_admin";

    /** Where "Cité" leads. */
    public record Arrivee(ResourceKey<Level> dimension, BlockPos pos, float yaw)
    {
    }

    /**
     * An admin playing as a test player.
     *
     * @param ancienneVille the town he had before (-1 none), back as his reference when he stops
     * @param intendant     whether he was an Intendant, given back when he stops
     * @param passage       he may still found one more town (consumed by the founding)
     * @param reference     the town that counts as his (-1: the usual rule), the new one once founded
     */
    public record Testeur(int ancienneVille, boolean intendant, boolean passage, int reference)
    {
    }

    @Nullable
    private Arrivee arrivee;
    private final Map<UUID, Testeur> testeurs = new HashMap<>();

    public static AdminData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(AdminData::new, AdminData::load, null), NAME);
    }

    @Nullable
    public Arrivee citeArrivee()
    {
        return arrivee;
    }

    public void setCiteArrivee(@Nullable final Arrivee arrivee)
    {
        this.arrivee = arrivee;
        setDirty();
    }

    public boolean isTesteur(final UUID player)
    {
        return testeurs.containsKey(player);
    }

    @Nullable
    public Testeur testeur(final UUID player)
    {
        return testeurs.get(player);
    }

    public void putTesteur(final UUID player, final Testeur testeur)
    {
        testeurs.put(player, testeur);
        setDirty();
    }

    @Nullable
    public Testeur removeTesteur(final UUID player)
    {
        final Testeur removed = testeurs.remove(player);
        if (removed != null)
        {
            setDirty();
        }
        return removed;
    }

    /** Whether this player holds an unused founding pass. */
    public boolean mayFoundAgain(final UUID player)
    {
        final Testeur t = testeurs.get(player);
        return t != null && t.passage();
    }

    /** The town a test player counts as his, -1 for the usual rule (also for everyone else). */
    public int referenceOf(final UUID player)
    {
        final Testeur t = testeurs.get(player);
        return t == null ? -1 : t.reference();
    }

    /** The pass is used: this new town is now the player's. */
    public void founded(final UUID player, final int colony)
    {
        final Testeur t = testeurs.get(player);
        if (t != null)
        {
            testeurs.put(player, new Testeur(t.ancienneVille(), t.intendant(), false, colony));
            setDirty();
        }
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        if (arrivee != null)
        {
            final CompoundTag a = new CompoundTag();
            a.putString("dim", arrivee.dimension().location().toString());
            a.putLong("pos", arrivee.pos().asLong());
            a.putFloat("yaw", arrivee.yaw());
            tag.put("arrivee", a);
        }
        final ListTag list = new ListTag();
        testeurs.forEach((uuid, t) -> {
            final CompoundTag e = new CompoundTag();
            e.putUUID("id", uuid);
            e.putInt("ancienne", t.ancienneVille());
            e.putBoolean("intendant", t.intendant());
            e.putBoolean("passage", t.passage());
            e.putInt("reference", t.reference());
            list.add(e);
        });
        tag.put("testeurs", list);
        return tag;
    }

    private static AdminData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final AdminData data = new AdminData();
        if (tag.contains("arrivee"))
        {
            final CompoundTag a = tag.getCompound("arrivee");
            final ResourceLocation dim = ResourceLocation.tryParse(a.getString("dim"));
            if (dim != null)
            {
                data.arrivee = new Arrivee(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(a.getLong("pos")), a.getFloat("yaw"));
            }
        }
        for (final Tag t : tag.getList("testeurs", Tag.TAG_COMPOUND))
        {
            final CompoundTag e = (CompoundTag) t;
            data.testeurs.put(e.getUUID("id"), new Testeur(e.getInt("ancienne"), e.getBoolean("intendant"), e.getBoolean("passage"), e.getInt("reference")));
        }
        return data;
    }
}
