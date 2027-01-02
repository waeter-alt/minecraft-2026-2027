package fr.kodistan.interregne.commerce;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.ColonyPlayer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who may plunder a caravan, and what follows: who took what from whom, and the revenge right of the town that lost its
 * goods (one attack on the plunderer's town without paying the Influence). Rules: mod/docs/pillage-caravanes.md.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Pillages extends SavedData
{
    private static final String NAME = "interregne_pillages";
    /** The oldest entries go: this is news for the town, not an archive. */
    private static final int MAX = 200;

    /**
     * One caravan plundered.
     *
     * @param victime the town that lost the goods: the seller, or the buyer on the way back from the Empire
     * @param joueur  who killed the caravan, a member of {@code pilleuse} then; {@code nom}: his name that day
     * @param caisse  the id of the crates lost, empty when it carried {@code objets}
     * @param instant real time, in ms: the game's clock says nothing to a player who comes back the next day
     */
    public record Pillage(int victime, int pilleuse, UUID joueur, String nom, String caisse, int caisses, List<ItemStack> objets, long instant)
    {
    }

    private final List<Pillage> pillages = new ArrayList<>();
    /** Victim then plunderer, to the game time the revenge right ends. */
    private final Map<Long, Long> revanches = new HashMap<>();
    private static boolean glisse;

    public static Pillages get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Pillages::new, Pillages::load, null), NAME);
    }

    // --- Who may ---

    /**
     * Why this player may not plunder a caravan between these two towns ({@link Contract#IMPERIAL} for the Empire), as told to
     * him, or null when he may. No war is needed.
     */
    @Nullable
    public static String refus(final MinecraftServer server, final Player player, final int seller, final int buyer)
    {
        if (Pause.active())
        {
            return Pause.REFUS;
        }
        final IColony sienne = Membership.colonyOf(server, player.getUUID());
        if (sienne == null)
        {
            return "Il te faut une ville pour piller une caravane.";
        }
        final int[] villes = seller == Contract.IMPERIAL ? new int[] {buyer} : buyer == Contract.IMPERIAL ? new int[] {seller} : new int[] {seller, buyer};
        for (final int id : villes)
        {
            final IColony ville = ville(server, id);
            if (id == sienne.getID() || ville != null && Membership.isMember(ville, player))
            {
                return "Cette caravane est à ta ville.";
            }
        }
        for (final int id : villes)
        {
            if (Alliances.get(server).areAllied(sienne.getID(), id))
            {
                return nom(ville(server, id)) + " est ton alliée : romps d'abord l'alliance.";
            }
        }
        final long now = server.overworld().getGameTime();
        final long sien = Wars.get(server).shieldLeft(sienne.getID(), now);
        if (sien > 0)
        {
            return "Ta ville est protégée : tu pourras piller dans " + Guerres.duree(sien) + ".";
        }
        if (enTuto(server, sienne))
        {
            return "Finis d'abord le tutoriel : tu pourras piller ensuite.";
        }
        for (final int id : villes)
        {
            final long reste = Wars.get(server).shieldLeft(id, now);
            if (reste > 0)
            {
                return nom(ville(server, id)) + " est protégée encore " + Guerres.duree(reste) + ".";
            }
            final IColony ville = ville(server, id);
            if (ville != null && enTuto(server, ville))
            {
                return nom(ville) + " est encore dans le tutoriel : sa caravane est protégée.";
            }
        }
        return null;
    }

    /** Whether this player's town is at war with one of the two, whoever attacks. */
    public static boolean enGuerre(final MinecraftServer server, final Player player, final int seller, final int buyer)
    {
        final IColony sienne = Membership.colonyOf(server, player.getUUID());
        return sienne != null && (Wars.get(server).between(sienne.getID(), seller) || Wars.get(server).between(sienne.getID(), buyer));
    }

    /**
     * A town whose course is not over, while one of its members still follows it: when they all skipped it, the course never
     * ends, and the town would be out of reach for ever.
     */
    static boolean enTuto(final MinecraftServer server, final IColony ville)
    {
        if (!Tutorial.enabled())
        {
            return false;
        }
        final TutorialData.Colony entry = Tutorial.entry(server, ville);
        if (entry.horsTuto() || entry.fini())
        {
            return false;
        }
        for (final ColonyPlayer membre : Membership.members(ville))
        {
            final TutorialData.Player suivi = TutorialData.get(server).playerIfPresent(membre.getID());
            if (suivi == null || !suivi.passe())
            {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static IColony ville(final MinecraftServer server, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }

    private static String nom(@Nullable final IColony ville)
    {
        return ville == null ? "Cette ville" : ville.getName();
    }

    // --- What follows ---

    /**
     * Who plundered, and the right it gives, to follow the goods lost; empty when {@link #noter} gives none.
     */
    static String vengeance(final MinecraftServer server, final int victime, @Nullable final ServerPlayer pilleur)
    {
        final IColony pilleuse = pilleur == null ? null : Membership.colonyOf(server, pilleur.getUUID());
        final long reste = pilleuse == null ? 0 : get(server).revanche(victime, pilleuse.getID(), server.overworld().getGameTime());
        return reste <= 0 ? "" : " Attaque " + pilleuse.getName() + " sans Influence pendant " + Guerres.duree(reste) + ".";
    }

    /** « par Luca de Valombre », or nothing when no player did it. */
    static String par(final MinecraftServer server, @Nullable final ServerPlayer pilleur)
    {
        final IColony pilleuse = pilleur == null ? null : Membership.colonyOf(server, pilleur.getUUID());
        return pilleur == null ? "" : " par " + pilleur.getGameProfile().getName() + (pilleuse == null ? "" : " (" + pilleuse.getName() + ")");
    }

    /**
     * {@code pilleur} took these goods from {@code victime}: kept, and the victim may attack his town without Influence for
     * a while. Nothing without a player behind the loss (a command, the void), nor without goods.
     */
    static void noter(final MinecraftServer server, final int victime, @Nullable final ServerPlayer pilleur, final String caisse, final int caisses,
      final List<ItemStack> objets)
    {
        final IColony pilleuse = pilleur == null ? null : Membership.colonyOf(server, pilleur.getUUID());
        if (pilleuse == null || pilleuse.getID() == victime || caisses <= 0 && objets.isEmpty())
        {
            return;
        }
        final Pillages data = get(server);
        final long now = server.overworld().getGameTime();
        data.pillages.add(new Pillage(victime, pilleuse.getID(), pilleur.getUUID(), pilleur.getGameProfile().getName(), caisses > 0 ? caisse : "", Math.max(0, caisses),
          objets.stream().map(ItemStack::copy).toList(), System.currentTimeMillis()));
        if (data.pillages.size() > MAX)
        {
            data.pillages.removeFirst();
        }
        data.revanches.values().removeIf(fin -> fin <= now);
        data.accorder(victime, pilleuse.getID(), now + Config.CARAVAN_REVENGE_SECONDS.get() * 20L);
        InterregneMod.LOGGER.info("[caravane] ville {} pillée par {} (ville {}) : {} {}, {} piles d'objets", victime, pilleur.getGameProfile().getName(), pilleuse.getID(),
          Math.max(0, caisses), caisse, objets.size());
        final IColony pillee = ville(server, victime);
        if (pillee != null)
        {
            Alliances.broadcast(server, pillee, pilleuse);
        }
    }

    /** Every plunder kept, the oldest first. */
    public List<Pillage> all()
    {
        return List.copyOf(pillages);
    }

    /** Ticks left to {@code victime} to attack {@code pilleuse} without Influence, 0 without that right. */
    public long revanche(final int victime, final int pilleuse, final long now)
    {
        final Long fin = revanches.get(key(victime, pilleuse));
        return fin == null ? 0 : Math.max(0, fin - now);
    }

    /** The attack is under way: one plunder, one free attack. */
    public void consommer(final int victime, final int pilleuse)
    {
        if (revanches.remove(key(victime, pilleuse)) != null)
        {
            setDirty();
        }
    }

    /** The right ends at this game time, or later if it already did: a second plunder, or a war called off, never shortens it. */
    public void accorder(final int victime, final int pilleuse, final long fin)
    {
        revanches.merge(key(victime, pilleuse), fin, Math::max);
        setDirty();
    }

    /** The town is gone: MineColonies gives its number to the next one founded. */
    public void forget(final int colony)
    {
        final boolean entrees = pillages.removeIf(p -> p.victime == colony || p.pilleuse == colony);
        final boolean droits = revanches.keySet().removeIf(k -> (int) (k >> 32) == colony || k.intValue() == colony);
        if (entrees || droits)
        {
            setDirty();
        }
    }

    public Set<Integer> colonyIds()
    {
        final Set<Integer> ids = new HashSet<>();
        for (final Pillage pillage : pillages)
        {
            ids.add(pillage.victime);
            ids.add(pillage.pilleuse);
        }
        for (final long key : revanches.keySet())
        {
            ids.add((int) (key >> 32));
            ids.add((int) key);
        }
        return ids;
    }

    /** The game is paused (admin/Pause): every right ends {@code dt} ticks later. */
    public void slideGameTime(final long dt)
    {
        if (dt > 0 && !revanches.isEmpty())
        {
            revanches.replaceAll((k, fin) -> fin + dt);
            setDirty();
        }
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        // Once per game, not per world: Pause keeps what it is given
        if (!glisse)
        {
            glisse = true;
            Pause.addSlide(dt -> {
                final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server != null)
                {
                    get(server).slideGameTime(dt);
                }
            });
        }
    }

    private static long key(final int victime, final int pilleuse)
    {
        return (long) victime << 32 | pilleuse;
    }

    // --- Save ---

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Pillage pillage : pillages)
        {
            final CompoundTag each = new CompoundTag();
            each.putInt("victime", pillage.victime);
            each.putInt("pilleuse", pillage.pilleuse);
            each.putUUID("joueur", pillage.joueur);
            each.putString("nom", pillage.nom);
            each.putString("caisse", pillage.caisse);
            each.putInt("caisses", pillage.caisses);
            each.putLong("instant", pillage.instant);
            final ListTag objets = new ListTag();
            for (final ItemStack objet : pillage.objets)
            {
                objets.add(objet.save(registries));
            }
            each.put("objets", objets);
            list.add(each);
        }
        tag.put("pillages", list);
        final ListTag droits = new ListTag();
        revanches.forEach((key, fin) -> {
            final CompoundTag each = new CompoundTag();
            each.putLong("villes", key);
            each.putLong("fin", fin);
            droits.add(each);
        });
        tag.put("revanches", droits);
        return tag;
    }

    public static Pillages load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Pillages data = new Pillages();
        for (final Tag entry : tag.getList("pillages", Tag.TAG_COMPOUND))
        {
            final CompoundTag each = (CompoundTag) entry;
            final List<ItemStack> objets = new ArrayList<>();
            for (final Tag objet : each.getList("objets", Tag.TAG_COMPOUND))
            {
                ItemStack.parse(registries, objet).ifPresent(objets::add);
            }
            data.pillages.add(new Pillage(each.getInt("victime"), each.getInt("pilleuse"), each.getUUID("joueur"), each.getString("nom"), each.getString("caisse"),
              each.getInt("caisses"), List.copyOf(objets), each.getLong("instant")));
        }
        for (final Tag entry : tag.getList("revanches", Tag.TAG_COMPOUND))
        {
            final CompoundTag each = (CompoundTag) entry;
            data.revanches.put(each.getLong("villes"), each.getLong("fin"));
        }
        return data;
    }
}
