package fr.kodistan.interregne.politics.membres;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Every player who ever logged in, with their skin (the {@code textures} property of their profile, kept so an offline
 * player's head can be drawn): the « choose a player » list reads it. Filled at login; never reads {@code playerdata/}.
 */
public final class JoueursVus extends SavedData
{
    private static final String NAME = "interregne_joueurs_vus";

    public record Vu(UUID uuid, String nom, String texValeur, String texSignature, long derniere)
    {
    }

    private final Map<UUID, Vu> vus = new LinkedHashMap<>();

    public static JoueursVus get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(JoueursVus::new, JoueursVus::load, null), NAME);
    }

    public void vu(final GameProfile profile, final long now)
    {
        String valeur = "";
        String signature = "";
        for (final Property p : profile.getProperties().get("textures"))
        {
            valeur = p.value() == null ? "" : p.value();
            signature = p.signature() == null ? "" : p.signature();
            break;
        }
        final Vu avant = vus.get(profile.getId());
        if (valeur.isEmpty() && avant != null)
        {
            // An offline-mode login carries no textures: keep the last ones known
            valeur = avant.texValeur();
            signature = avant.texSignature();
        }
        vus.put(profile.getId(), new Vu(profile.getId(), profile.getName(), valeur, signature, now));
        setDirty();
    }

    @Nullable
    public Vu de(final UUID uuid)
    {
        return vus.get(uuid);
    }

    public Iterable<Vu> tous()
    {
        return vus.values();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Vu v : vus.values())
        {
            final CompoundTag t = new CompoundTag();
            t.putUUID("uuid", v.uuid());
            t.putString("nom", v.nom());
            t.putString("texValeur", v.texValeur());
            t.putString("texSignature", v.texSignature());
            t.putLong("derniere", v.derniere());
            list.add(t);
        }
        tag.put("vus", list);
        return tag;
    }

    private static JoueursVus load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final JoueursVus j = new JoueursVus();
        for (final Tag e : tag.getList("vus", Tag.TAG_COMPOUND))
        {
            final CompoundTag t = (CompoundTag) e;
            final Vu v = new Vu(t.getUUID("uuid"), t.getString("nom"), t.getString("texValeur"), t.getString("texSignature"), t.getLong("derniere"));
            j.vus.put(v.uuid(), v);
        }
        return j;
    }
}
