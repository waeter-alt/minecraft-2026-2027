package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaScoring;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/**
 * The event journal of /admin (SavedData {@code interregne_journal}): Influence, wars, alliances, deaths between
 * players, admin actions, with their real hour. Its hooks are one line each in the classes that do these things; a
 * failure here is logged and never breaks them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class AdminJournal extends SavedData
{
    private static final String NAME = "interregne_journal";
    private static final String PRESENCE = "présence";

    private JournalRing ring = new JournalRing();

    public static AdminJournal get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(AdminJournal::new, AdminJournal::load, null), NAME);
    }

    public JournalRing ring()
    {
        return ring;
    }

    public int size()
    {
        return ring.size();
    }

    public AdminJournalPayload page(final int page, final byte filtre)
    {
        return ring.page(page, filtre);
    }

    private void add(final MinecraftServer server, final byte type, final int a, final int b, final long amount, final String text)
    {
        ring.add(new JournalRing.Stored(System.currentTimeMillis(), day(server), type, a, b, amount, text, ""));
        setDirty();
    }

    private static int day(final MinecraftServer server)
    {
        return (int) (server.overworld().getDayTime() / 24000L);
    }

    @Nullable
    private static MinecraftServer server()
    {
        return ServerLifecycleHooks.getCurrentServer();
    }

    static String townName(final MinecraftServer server, final int id)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
        return colony == null ? "Ville n°" + id : colony.getName();
    }

    private static void safely(final Runnable action)
    {
        try
        {
            final MinecraftServer server = server();
            if (server != null && server.overworld() != null)
            {
                action.run();
            }
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.warn("[admin] journal : entrée perdue", e);
        }
    }

    /** Hook of {@code Influence.add} and {@code trySpend}. Presence gains of one town gather in one entry per hour. */
    public static void influence(final MinecraftServer server, final int colony, final long delta, final String reason)
    {
        if (delta == 0)
        {
            return;
        }
        safely(() -> {
            final AdminJournal journal = get(server);
            final String name = townName(server, colony);
            final String why = reason == null ? "" : reason;
            final JournalRing.Stored entry = new JournalRing.Stored(System.currentTimeMillis(), day(server), AdminJournalPayload.INFLUENCE, colony, -1,
              delta, "", PRESENCE.equals(why) ? "presence:" + colony : "");
            journal.ring.addGrouped(entry, total -> name + " " + (total >= 0 ? "+" : "") + total + " ★ (" + why + ")");
            journal.setDirty();
        });
    }

    /** Hook of {@code Wars.declare}. */
    public static void warDeclared(final int attacker, final int defender)
    {
        safely(() -> {
            final MinecraftServer server = server();
            get(server).add(server, AdminJournalPayload.GUERRE_DECLAREE, attacker, defender, 0,
              townName(server, attacker) + " déclare la guerre à " + townName(server, defender));
        });
    }

    /** Hook of {@code Wars.end}. */
    public static void warEnded(final int attacker, final int defender)
    {
        safely(() -> {
            final MinecraftServer server = server();
            get(server).add(server, AdminJournalPayload.GUERRE_FINIE, attacker, defender, 0,
              "Fin de la guerre de " + townName(server, attacker) + " contre " + townName(server, defender));
        });
    }

    /** Hook of {@code Diplomacy.apply}: an alliance signed or broken. */
    public static void alliance(final IColony a, final IColony b, final boolean signed)
    {
        safely(() -> {
            final MinecraftServer server = server();
            get(server).add(server, AdminJournalPayload.ALLIANCE, a.getID(), b.getID(), 0,
              signed ? a.getName() + " et " + b.getName() + " s'allient" : "Alliance rompue entre " + a.getName() + " et " + b.getName());
        });
    }

    /** An admin action that went through. */
    public static void admin(final MinecraftServer server, final String who, final String text)
    {
        safely(() -> get(server).add(server, AdminJournalPayload.ADMIN, -1, -1, 0, who + " : " + text));
    }

    /** A player killed by another one outside the arenas. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(final LivingDeathEvent event)
    {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer victim) || ArenaDimensions.isArena(victim.level()))
        {
            return;
        }
        final ServerPlayer killer = killerOf(event.getSource().getEntity());
        if (killer == null || killer == victim)
        {
            return;
        }
        safely(() -> get(victim.server).add(victim.server, AdminJournalPayload.MORT_JCJ, -1, -1, 0,
          killer.getGameProfile().getName() + " tue " + victim.getGameProfile().getName()));
    }

    @Nullable
    private static ServerPlayer killerOf(@Nullable final Entity source)
    {
        if (source instanceof ServerPlayer player)
        {
            return player;
        }
        return source instanceof Projectile projectile && projectile.getOwner() instanceof ServerPlayer owner ? owner : null;
    }

    private static final ArenaScoring.KillListener ARENA = (victim, killer, result) -> {
        if (!(victim instanceof ServerPlayer dead))
        {
            return;
        }
        safely(() -> get(dead.server).add(dead.server, AdminJournalPayload.MORT_ARENE, -1, -1, 0,
          killer != null ? "Arène : " + killer.getGameProfile().getName() + " tue " + dead.getGameProfile().getName()
                         : "Arène : " + dead.getGameProfile().getName() + " tombe"));
    };

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        ArenaScoring.removeKillListener(ARENA);
        ArenaScoring.addKillListener(ARENA);
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.put("entries", ring.save());
        return tag;
    }

    private static AdminJournal load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final AdminJournal journal = new AdminJournal();
        journal.ring = JournalRing.load(tag.getList("entries", Tag.TAG_COMPOUND));
        return journal;
    }
}
