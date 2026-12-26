package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.network.ArenaIncognitoPayload;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.AbstractSet;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The admin in an arena (mod/docs/admin.md, « Dans l'arène »): a real session, with its stash, its kit and its exit, but
 * in creative, unseen and out of the game. He uses the arena as a player does; he is nobody's target nor enemy.
 * <p>
 * He has no camp ({@link ArenaCamps#hasSession} is false for him), which alone keeps him out of the scores, the kills, the
 * soldiers' and the weapons' targets; {@link ArenaTargets#isFighter} is false too. What must still answer him asks
 * {@link ArenaTargets#isPresent}. Never saved: after a crash the login reconciliation gives his things back, visible.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaIncognito
{
    private static final Set<UUID> HIDDEN = ConcurrentHashMap.newKeySet();

    /** Everyone, for the traps he pulls: they work, and touch nobody. */
    static final Set<UUID> EVERYONE = new AbstractSet<>()
    {
        @Override
        public boolean contains(final Object o)
        {
            return true;
        }

        @Override
        public Iterator<UUID> iterator()
        {
            return Collections.emptyIterator();
        }

        @Override
        public int size()
        {
            return 0;
        }
    };

    /** Whose doings are under way: the sounds and particles they make reach only him. Server thread only. */
    @Nullable
    private static ServerPlayer quiet;

    private ArenaIncognito()
    {
    }

    public static boolean is(@Nullable final Entity entity)
    {
        return entity instanceof ServerPlayer && HIDDEN.contains(entity.getUUID());
    }

    public static boolean isHidden(@Nullable final UUID player)
    {
        return player != null && HIDDEN.contains(player);
    }

    /** The hidden admin who shot or threw this, null for anything else. */
    @Nullable
    public static ServerPlayer sender(final Entity entity)
    {
        return !HIDDEN.isEmpty() && entity instanceof Projectile projectile && projectile.getOwner() instanceof ServerPlayer owner && is(owner) ? owner : null;
    }

    /** What he drops is gone: on the ground it would show he was there, and hand the players whatever creative gives. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onToss(final ItemTossEvent event)
    {
        if (is(event.getPlayer()))
        {
            event.setCanceled(true);
        }
    }

    /** From here on the others neither see nor hear him: before the teleport in, so that no one is ever shown him. */
    static void begin(final ServerPlayer player)
    {
        HIDDEN.add(player.getUUID());
        listed(player, false);
        PacketDistributor.sendToPlayer(player, new ArenaIncognitoPayload(true));
    }

    /** Seen again: before the teleport home. Harmless for a player who was not hidden. */
    static void end(final ServerPlayer player)
    {
        if (is(player))
        {
            // An arrow stuck in a wall would show itself to all once he is no longer hidden
            for (final Entity entity : player.serverLevel().getAllEntities())
            {
                if (sender(entity) == player)
                {
                    entity.discard();
                }
            }
            HIDDEN.remove(player.getUUID());
            listed(player, true);
            PacketDistributor.sendToPlayer(player, new ArenaIncognitoPayload(false));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Unseen

    private static ClientboundPlayerInfoUpdatePacket listing(final ServerPlayer player, final boolean listed)
    {
        final ClientboundPlayerInfoUpdatePacket packet =
          new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), List.of(player));
        packet.entries = packet.entries.stream().map(e -> new ClientboundPlayerInfoUpdatePacket.Entry(e.profileId(), e.profile(), listed, e.latency(),
          e.gameMode(), e.displayName(), e.chatSession())).toList();
        return packet;
    }

    /** His line of the player list (Tab), on everyone else's screen. */
    private static void listed(final ServerPlayer player, final boolean listed)
    {
        final ClientboundPlayerInfoUpdatePacket packet = listing(player, listed);
        for (final ServerPlayer other : player.server.getPlayerList().getPlayers())
        {
            if (other != player)
            {
                other.connection.send(packet);
            }
        }
    }

    /** Whoever logs in is sent the whole player list, the hidden included. */
    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            for (final ServerPlayer other : player.server.getPlayerList().getPlayers())
            {
                if (other != player && is(other))
                {
                    player.connection.send(listing(other, false));
                }
            }
        }
    }

    /** Runs what this player does; when he is hidden, its sounds and particles reach him alone. */
    public static void quietly(final ServerPlayer player, final Runnable action)
    {
        if (!is(player) || !player.server.isSameThread())
        {
            action.run();
            return;
        }
        final ServerPlayer before = quiet;
        quiet = player;
        try
        {
            action.run();
        }
        finally
        {
            quiet = before;
        }
    }

    /** Something he set off that belongs to the arena (a trap's signal): heard and seen by all, even within {@link #quietly}. */
    public static void aloud(final Runnable action)
    {
        final ServerPlayer before = quiet;
        quiet = null;
        try
        {
            action.run();
        }
        finally
        {
            quiet = before;
        }
    }

    /** The only player the sounds and particles of the moment go to, null for the usual: everyone near. */
    @Nullable
    public static ServerPlayer only()
    {
        return quiet;
    }

    /** No sculk sensor hears him. */
    @SubscribeEvent
    public static void onGameEvent(final VanillaGameEvent event)
    {
        if (is(event.getCause()))
        {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Out of the game: hurts nobody, nobody hurts him

    @Nullable
    private static ServerPlayer author(final LivingIncomingDamageEvent event)
    {
        return ArenaCombat.author(event.getSource());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(final LivingIncomingDamageEvent event)
    {
        if (HIDDEN.isEmpty())
        {
            return;
        }
        final LivingEntity victim = event.getEntity();
        if (is(victim) || is(author(event)) && theirs(victim))
        {
            event.setCanceled(true);
        }
    }

    /** A player, or a player's soldier. */
    private static boolean theirs(final Entity entity)
    {
        return entity instanceof ServerPlayer || entity instanceof ArenaSoldier;
    }

    /** Before the blow: vanilla pushes back even when the damage is cancelled. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(final AttackEntityEvent event)
    {
        if (is(event.getEntity()) && theirs(event.getTarget()))
        {
            event.setCanceled(true);
        }
    }

    /** What is thrown goes through him, and what he throws goes through the players. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onImpact(final ProjectileImpactEvent event)
    {
        if (!HIDDEN.isEmpty() && event.getRayTraceResult() instanceof EntityHitResult hit)
        {
            final Projectile projectile = event.getProjectile();
            if (is(hit.getEntity()) || is(projectile.getOwner()) && theirs(hit.getEntity()))
            {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(final ExplosionEvent.Detonate event)
    {
        if (!HIDDEN.isEmpty())
        {
            final boolean his = is(event.getExplosion().getIndirectSourceEntity());
            event.getAffectedEntities().removeIf(entity -> is(entity) || his && theirs(entity));
        }
    }

    @SubscribeEvent
    public static void onTarget(final LivingChangeTargetEvent event)
    {
        if (is(event.getNewAboutToBeSetTarget()))
        {
            event.setCanceled(true);
        }
    }

    /** Harmful effects between him and the players, either way. */
    @SubscribeEvent
    public static void onEffect(final MobEffectEvent.Applicable event)
    {
        if (HIDDEN.isEmpty() || event.getEffectInstance().getEffect().value().getCategory() != MobEffectCategory.HARMFUL)
        {
            return;
        }
        final Entity source = event.getEffectSource();
        if (source != null && source != event.getEntity() && (is(event.getEntity()) || is(source) && theirs(event.getEntity())))
        {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    /** Back on his feet at a spawn point: a fall under the arena, or a death that nothing else stopped. */
    static void backToSpawn(final ServerPlayer player)
    {
        final String id = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = id == null ? null : Arenas.get(id);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        ArenaSessions.refresh(player);
        if (level != null && !arena.spawns().isEmpty())
        {
            final ArenaDefinition.Placement spawn = arena.spawns().getFirst();
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
            player.setDeltaMovement(Vec3.ZERO);
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        quiet = null;
        final MinecraftServer server = event.getServer();
        for (final UUID id : HIDDEN)
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                HIDDEN.remove(id);
                continue;
            }
            if (!ArenaSessions.inGame(player))
            {
                end(player);
                continue;
            }
            if (!Admin.isAdmin(player))
            {
                ArenaSessions.safely(player, "sortie d'un admin qui ne l'est plus", () -> ArenaSessions.exit(player, true));
                continue;
            }
            // No landing dust under him, and no fall to pay for once out
            player.resetFallDistance();
            final String arenaId = ArenaSessions.arenaOf(player);
            final ArenaDefinition arena = arenaId == null ? null : Arenas.get(arenaId);
            if (arena != null && player.getY() < arena.deathBelow())
            {
                backToSpawn(player);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        HIDDEN.clear();
        quiet = null;
    }
}
