package fr.kodistan.interregne.politics;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * What happened to a player's town while he was away, in a line each, saved until he comes back ({@link Diplomacy#prevenir}).
 * A war that ended with a winner has its recap instead ({@code tutorial.Effondrement}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Absents extends SavedData
{
    private static final String NOM = "interregne_absents";
    /** The last ones only: nobody reads more. */
    private static final int GARDES = 5;
    private static final int CHECK_EVERY = 20;
    /** Ticks in the world before the lines come: sent during the join, they would fade behind the loading screen. */
    private static final int PRESENT = 60;

    private final Map<UUID, List<String>> nouvelles = new HashMap<>();

    public static Absents get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Absents::new, Absents::load, null), NOM);
    }

    void garder(final UUID joueur, final String nouvelle)
    {
        final List<String> siennes = nouvelles.computeIfAbsent(joueur, id -> new ArrayList<>());
        siennes.add(nouvelle);
        if (siennes.size() > GARDES)
        {
            siennes.removeFirst();
        }
        setDirty();
    }

    /** What this player has still to read (GameTests). */
    public List<String> de(final UUID joueur)
    {
        return List.copyOf(nouvelles.getOrDefault(joueur, List.of()));
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_EVERY != 0)
        {
            return;
        }
        final Absents data = get(server);
        if (data.nouvelles.isEmpty())
        {
            return;
        }
        for (final ServerPlayer joueur : server.getPlayerList().getPlayers())
        {
            if (joueur.tickCount < PRESENT || !data.nouvelles.containsKey(joueur.getUUID()))
            {
                continue;
            }
            for (final String nouvelle : data.nouvelles.remove(joueur.getUUID()))
            {
                joueur.sendSystemMessage(Component.literal("Pendant ton absence, " + nouvelle.substring(0, 1).toLowerCase(Locale.ROOT) + nouvelle.substring(1)));
            }
            data.setDirty();
        }
    }

    /** What a restart does to them (GameTests). */
    public static void relire(final MinecraftServer server)
    {
        server.overworld().getDataStorage().set(NOM, load(get(server).save(new CompoundTag(), server.registryAccess()), server.registryAccess()));
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        nouvelles.forEach((joueur, lignes) -> {
            final ListTag liste = new ListTag();
            lignes.forEach(ligne -> liste.add(StringTag.valueOf(ligne)));
            tag.put(joueur.toString(), liste);
        });
        return tag;
    }

    public static Absents load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final Absents data = new Absents();
        for (final String joueur : tag.getAllKeys())
        {
            final ListTag liste = tag.getList(joueur, Tag.TAG_STRING);
            for (int i = 0; i < liste.size(); i++)
            {
                data.nouvelles.computeIfAbsent(UUID.fromString(joueur), id -> new ArrayList<>()).add(liste.getString(i));
            }
        }
        return data;
    }
}
