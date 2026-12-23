package fr.kodistan.interregne.rpg.classes;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Per player, on the overworld: the class whose free outfit was received (written BEFORE the items are handed over, so
 * it is given once whatever happens next), « Plus tard », the items still owed because the inventory was full, and the
 * skill tree's bubbles dismissed for good (« Compris », « Ta voie est ouverte »).
 * A SavedData rather than the player's NBT: it survives death and reads offline.
 */
public final class ClassesData extends SavedData
{
    public static final String NAME = "interregne_classes";

    public static final class Entree
    {
        @Nullable
        String classe;
        boolean plusTard;
        boolean tardCompris;
        boolean ouverteVue;
        final List<ItemStack> du = new ArrayList<>();

        @Nullable
        public String classe()
        {
            return classe;
        }

        public boolean plusTard()
        {
            return plusTard;
        }

        public boolean tardCompris()
        {
            return tardCompris;
        }

        public boolean ouverteVue()
        {
            return ouverteVue;
        }

        /** Copies of the items still owed. */
        public List<ItemStack> du()
        {
            return du.stream().map(ItemStack::copy).toList();
        }
    }

    private final Map<UUID, Entree> joueurs = new HashMap<>();

    public static ClassesData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ClassesData::new, ClassesData::load, null), NAME);
    }

    /** The player's entry, created empty when missing (not marked dirty until something changes). */
    public Entree de(final UUID joueur)
    {
        return joueurs.computeIfAbsent(joueur, k -> new Entree());
    }

    @Nullable
    public Entree si(final UUID joueur)
    {
        return joueurs.get(joueur);
    }

    /** Test tool: forget a player entirely. */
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
        joueurs.forEach((uuid, e) -> {
            if (e.classe == null && !e.plusTard && !e.tardCompris && !e.ouverteVue && e.du.isEmpty())
            {
                return;
            }
            final CompoundTag t = new CompoundTag();
            if (e.classe != null)
            {
                t.putString("classe", e.classe);
            }
            t.putBoolean("plusTard", e.plusTard);
            t.putBoolean("tardCompris", e.tardCompris);
            t.putBoolean("ouverteVue", e.ouverteVue);
            final ListTag du = new ListTag();
            for (final ItemStack stack : e.du)
            {
                if (!stack.isEmpty())
                {
                    du.add(stack.save(provider));
                }
            }
            t.put("du", du);
            tous.put(uuid.toString(), t);
        });
        tag.put("joueurs", tous);
        return tag;
    }

    public static ClassesData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ClassesData data = new ClassesData();
        final CompoundTag tous = tag.getCompound("joueurs");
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
            final CompoundTag t = tous.getCompound(cle);
            final Entree e = new Entree();
            e.classe = t.contains("classe") ? t.getString("classe") : null;
            e.plusTard = t.getBoolean("plusTard");
            e.tardCompris = t.getBoolean("tardCompris");
            e.ouverteVue = t.getBoolean("ouverteVue");
            final ListTag du = t.getList("du", Tag.TAG_COMPOUND);
            for (int i = 0; i < du.size(); i++)
            {
                final ItemStack stack = ItemStack.parseOptional(provider, du.getCompound(i));
                if (!stack.isEmpty())
                {
                    e.du.add(stack);
                }
            }
            data.joueurs.put(uuid, e);
        }
        return data;
    }
}
