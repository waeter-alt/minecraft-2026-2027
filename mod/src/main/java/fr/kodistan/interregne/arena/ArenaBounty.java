package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * The bounty on the leader (mod/docs/arenes-gameplay.md, 5, item 3): the player of the arena with the longest series,
 * from {@code bountyStreak} kills in a row, wears a crown and a golden beam everyone sees (and the vanilla outline,
 * through walls); the enemies get an arrow at the edge of their screen. Killing them: « PRIME ! » to the whole arena,
 * a full heal and the bell for the killer. No Influence of its own: the kill already pays the existing shutdown.
 * One bounty at a time. It is lifted at the leader's death and at their exit, paying nobody.
 */
public final class ArenaBounty
{
    public static final SoundEvent SOUND = ArenaSounds.of("arene.prime");

    private record Holder(UUID player, String arena, int streak)
    {
    }

    @Nullable
    private static volatile Holder holder;
    private static volatile ToIntFunction<ServerPlayer> streaks = ArenaScoring::streak;

    private ArenaBounty()
    {
    }

    /** From {@link ArenaCommonParts}. */
    static void register()
    {
        ArenaScoring.addKillListener(ArenaBounty::onDeath);
        ArenaSessions.addExitHook(ArenaBounty::onExit);
        ArenaRuntime.addCloseHook((level, arena) -> {
            final Holder current = holder;
            if (current != null && current.arena().equals(arena.id()))
            {
                lift(level.getServer(), "fermeture");
            }
        });
        ArenaRuntime.addTimer(ArenaBounty::tick);
        ArenaEvents.addStateProvider((player, builder) -> fill(player, builder));
    }

    /** The player with the bounty, null without one. */
    @Nullable
    public static UUID holder()
    {
        final Holder current = holder;
        return current == null ? null : current.player();
    }

    /** For the GameTests: the series counted from elsewhere than the score, until {@link #resetForTest}. */
    public static void streaksForTest(final ToIntFunction<ServerPlayer> source)
    {
        streaks = source;
    }

    public static void resetForTest(final MinecraftServer server)
    {
        streaks = ArenaScoring::streak;
        lift(server, "test");
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static void onDeath(final LivingEntity victim, @Nullable final ServerPlayer killer, @Nullable final ArenaScore.Result result)
    {
        final Holder current = holder;
        // Only a player holds a bounty: never the training dummy
        if (current != null && victim instanceof ServerPlayer player && current.player().equals(player.getUUID()))
        {
            lift(player.server, "mort");
            if (killer != null && killer != player)
            {
                claim(player, killer, current.streak(), result != null && result.paid());
            }
        }
        if (killer != null && killer != victim)
        {
            consider(killer);
        }
    }

    /** The leader is down: the whole arena hears it, the killer is healed. No Influence here: the shutdown pays. */
    private static void claim(final ServerPlayer victim, final ServerPlayer killer, final int streak, final boolean paid)
    {
        killer.setHealth(killer.getMaxHealth());
        final String arena = ArenaSessions.arenaOf(killer);
        if (arena != null)
        {
            for (final ServerPlayer player : ArenaSessions.playersIn(killer.server, arena))
            {
                player.playNotifySound(SOUND, SoundSource.MASTER, 1F, player == killer ? 1.2F : 1F);
            }
        }
        PacketDistributor.sendToPlayersInDimension(killer.serverLevel(), new ArenaEventPayload(ArenaEventPayload.Kind.BOUNTY, killer.getUUID(),
          killer.getGameProfile().getName(), colony(killer), victim.getUUID(), victim.getGameProfile().getName(), colony(victim), streak, 0, false,
          paid));
        killer.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, killer.getX(), killer.getY() + 1, killer.getZ(), 40, 0.4, 0.8, 0.4, 0.4);
        InterregneMod.LOGGER.info("Arène : {} abat {} et encaisse la prime (série {})", killer.getGameProfile().getName(),
          victim.getGameProfile().getName(), streak);
    }

    /**
     * A kill: the killer takes the bounty if their series reaches the threshold and beats the leader's (a leader who
     * kills only updates their series).
     */
    static void consider(final ServerPlayer player)
    {
        if (ArenaIncognito.is(player))
        {
            return;
        }
        final String arena = ArenaSessions.arenaOf(player);
        if (arena == null || ArenaDeath.isDead(player))
        {
            return;
        }
        final int streak = streaks.applyAsInt(player);
        if (streak < Config.ARENA_BOUNTY_STREAK.get())
        {
            return;
        }
        final Holder current = holder;
        if (current != null && current.player().equals(player.getUUID()))
        {
            holder = new Holder(player.getUUID(), arena, streak);
            pushAll(player.server, arena);
            return;
        }
        if (current != null)
        {
            final ServerPlayer leader = player.server.getPlayerList().getPlayer(current.player());
            final int leaderStreak = leader == null ? 0 : streaks.applyAsInt(leader);
            if (leader != null && current.arena().equals(arena) && leaderStreak >= streak)
            {
                return;
            }
            lift(player.server, "série dépassée");
        }
        put(player, arena, streak);
    }

    /** {@code /arene dev prime}: the bounty on this player now, as if they had reached the threshold. */
    public static boolean force(final ServerPlayer player)
    {
        final String arena = ArenaSessions.arenaOf(player);
        if (arena == null || ArenaDeath.isDead(player))
        {
            return false;
        }
        lift(player.server, "commande");
        put(player, arena, Math.max(Config.ARENA_BOUNTY_STREAK.get(), streaks.applyAsInt(player)));
        return true;
    }

    private static void put(final ServerPlayer player, final String arena, final int streak)
    {
        holder = new Holder(player.getUUID(), arena, streak);
        player.setGlowingTag(true);
        for (final ServerPlayer other : ArenaSessions.playersIn(player.server, arena))
        {
            // Within 0.8-1.25: a downloaded sound pitched further is heard distorted
            other.playNotifySound(SOUND, SoundSource.MASTER, 0.8F, other == player ? 0.8F : 0.9F);
        }
        InterregneMod.LOGGER.info("Arène : prime sur {} (série {})", player.getGameProfile().getName(), streak);
        pushAll(player.server, arena);
    }

    /** Takes the bounty away, paying nobody. Harmless without one. */
    static void lift(final MinecraftServer server, final String why)
    {
        final Holder current = holder;
        if (current == null)
        {
            return;
        }
        holder = null;
        final ServerPlayer player = server.getPlayerList().getPlayer(current.player());
        if (player != null)
        {
            player.setGlowingTag(false);
        }
        InterregneMod.LOGGER.info("Arène : prime levée ({})", why);
        pushAll(server, current.arena());
    }

    private static void onExit(final ServerPlayer player)
    {
        final Holder current = holder;
        if (current != null && current.player().equals(player.getUUID()))
        {
            lift(player.server, "sortie");
        }
        // A crash while the leader glowed is saved with the player: their next exit puts it right
        player.setGlowingTag(false);
    }

    /** Once a second: the leader still in their game, and a few golden sparks above them for those close by. */
    private static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        final Holder current = holder;
        if (current == null || !current.arena().equals(arena.id()) || level.getGameTime() % 20 != 0)
        {
            return;
        }
        final ServerPlayer player = level.getServer().getPlayerList().getPlayer(current.player());
        if (player == null || !arena.id().equals(ArenaSessions.arenaOf(player)))
        {
            lift(level.getServer(), "joueur parti");
            return;
        }
        if (!ArenaDeath.isDead(player))
        {
            player.setGlowingTag(true);
            level.sendParticles(ParticleTypes.WAX_OFF, player.getX(), player.getY() + player.getBbHeight() + 0.6, player.getZ(), 6, 0.25, 0.15, 0.25, 0);
        }
        // The leader's position for the arrows goes out with ArenaEvents' own push, once a second
    }

    private static void fill(final ServerPlayer player, final ArenaGimmickPayload.Builder builder)
    {
        final Holder current = holder;
        if (current == null || !current.arena().equals(builder.arena))
        {
            return;
        }
        final ServerPlayer leader = player.server.getPlayerList().getPlayer(current.player());
        if (leader == null)
        {
            return;
        }
        builder.bounty = new ArenaGimmickPayload.Bounty(leader.getUUID(), leader.getGameProfile().getName(), current.streak(), colony(leader),
          leader.position());
    }

    private static void pushAll(final MinecraftServer server, final String arena)
    {
        for (final ServerPlayer player : ArenaSessions.playersIn(server, arena))
        {
            ArenaEvents.push(player);
        }
    }

    private static int colony(final ServerPlayer player)
    {
        final Integer colony = ArenaCamps.colonyOf(player);
        return colony == null ? -1 : colony;
    }
}
