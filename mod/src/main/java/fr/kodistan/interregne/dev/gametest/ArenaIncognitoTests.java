package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.AdminActions;
import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.tablette.Tablette;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.Arenas;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The admin who visits an arena from his tablet: in creative, unseen, out of the game, everything given back at the exit
 * (mod/docs/admin.md).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaIncognitoTests
{
    private static final String BATCH = "arene_admin_invisible";

    private ArenaIncognitoTests()
    {
    }

    private static ServerPlayer admin(final GameTestHelper helper)
    {
        final ServerPlayer admin = ArenaSessionTests.player(helper);
        admin.server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(), 4, false));
        return admin;
    }

    private static AdminActions.Result act(final ServerPlayer admin, final AdminAction action, final String target)
    {
        Admin.resetRate(admin.getUUID());
        return AdminActions.handle(admin, AdminActionPayload.of(action, target, "", 0));
    }

    private static void end(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            player.server.getPlayerList().deop(player.getGameProfile());
            ArenaSessionTests.leave(player);
        }
    }

    /** What was sent to this player since the last call. */
    private static List<Object> sent(final ServerPlayer player)
    {
        final EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        channel.flushOutbound();
        final List<Object> packets = new ArrayList<>(channel.outboundMessages());
        channel.outboundMessages().clear();
        return packets;
    }

    private static void markPlaced(final MinecraftServer server)
    {
        for (final ArenaDefinition arena : Arenas.all())
        {
            ArenaState.get(server).markPlaced(arena.id(), arena.version(), 1);
        }
    }

    /** In and out of each of the seven arenas, open or not, from a survival inventory. */
    @GameTest(template = "empty", batch = BATCH + "_tour", timeoutTicks = 400)
    public static void inAndOutOfTheSevenArenas(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.open(helper);
        markPlaced(server);
        final ServerPlayer admin = admin(helper);
        try
        {
            int visited = 0;
            for (final ArenaDefinition arena : Arenas.all())
            {
                final String id = arena.id();
                admin.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
                final ArenaSessionTests.ResourceKeyPos home = ArenaSessionTests.ResourceKeyPos.of(admin);
                final AdminActions.Result in = act(admin, AdminAction.TP_ARENE, id);
                helper.assertTrue(in.ok(), id + " : " + in.message());
                helper.assertTrue(admin.level() == ArenaImporter.level(server, arena), id + " : pas dans l'arène");
                helper.assertTrue(admin.gameMode.getGameModeForPlayer() == GameType.CREATIVE, id + " : pas en créatif");
                helper.assertTrue(ArenaIncognito.is(admin) && !ArenaCamps.hasSession(admin), id + " : visible, ou dans un camp");
                helper.assertTrue(!ArenaTargets.isFighter(admin, arena), id + " : pris pour cible par l'arène");
                helper.assertTrue(ArenaSessions.playersIn(server, id).contains(admin) && ArenaSessions.playingIn(server, id).isEmpty(),
                  id + " : absent de l'arène, ou compté parmi ses joueurs");
                helper.assertTrue(ArenaSessionTests.count(admin, Items.DIAMOND) == 0, id + " : son inventaire est entré avec lui");
                helper.assertTrue(admin.getInventory().contains(Tablette::is), id + " : pas de tablette dans l'arène");
                admin.getInventory().add(new ItemStack(Items.NETHERITE_BLOCK, 7));

                final AdminActions.Result out = act(admin, AdminAction.ARENE_SORTIR, "");
                helper.assertTrue(out.ok(), id + " : sortie : " + out.message());
                ArenaSessionTests.near(helper, admin, home, id + " : retour");
                helper.assertTrue(admin.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, id + " : mode non rendu");
                helper.assertFalse(ArenaIncognito.is(admin), id + " : encore invisible dehors");
                helper.assertTrue(ArenaSessionTests.count(admin, Items.DIAMOND) == 5, id + " : inventaire non rendu");
                helper.assertTrue(ArenaSessionTests.count(admin, Items.NETHERITE_BLOCK) == 0, id + " : un objet est sorti de l'arène");
                visited++;
            }
            helper.assertTrue(visited == 7, visited + " arènes visitées");

            // From one arena to another, then straight to the city: the visit ends by itself
            helper.assertTrue(act(admin, AdminAction.TP_ARENE, "feu").ok() && act(admin, AdminAction.TP_ARENE, "jungle").ok(), "d'une arène à l'autre refusé");
            helper.assertTrue("jungle".equals(ArenaSessions.arenaOf(admin)), "pas dans la jungle");
            helper.assertTrue(act(admin, AdminAction.TP_CITE, "").ok(), "vers la cité refusé");
            helper.assertTrue(!ArenaSessions.inGame(admin) && admin.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
              && ArenaSessionTests.count(admin, Items.DIAMOND) == 5, "visite pas terminée par le départ pour la cité");
        }
        finally
        {
            end(admin);
        }
        helper.succeed();
    }

    /** Next to a player who fights: he is told nothing, by any packet; he sees him again once out. */
    @GameTest(template = "empty", batch = BATCH + "_paquets", timeoutTicks = 200)
    public static void theOthersAreToldNothing(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.openPlain(helper);
        markPlaced(server);
        final ServerPlayer fighter = ArenaSafeZoneTests.fighter(helper);
        final ServerPlayer admin = admin(helper);
        ServerPlayer late = null;
        try
        {
            helper.assertTrue(admin.broadcastToPlayer(fighter), "l'admin devrait être visible avant d'entrer");
            sent(fighter);
            helper.assertTrue(act(admin, AdminAction.TP_JOUEUR, fighter.getUUID().toString()).ok(), "rejoindre refusé");
            helper.assertTrue(admin.level() == fighter.level() && admin.distanceTo(fighter) < 1, "pas près du joueur");
            helper.assertTrue(admin.isCreative() && ArenaIncognito.is(admin), "pas invisible en créatif");
            helper.assertFalse(admin.broadcastToPlayer(fighter), "son corps est envoyé au joueur");
            helper.assertTrue(listed(sent(fighter), admin) == Boolean.FALSE, "sa ligne de la liste des joueurs n'est pas retirée");

            // Whoever arrives later is sent the whole list first
            late = ArenaSessionTests.join(helper, ArenaSessionTests.profile());
            helper.assertTrue(listed(sent(late), admin) == Boolean.FALSE, "un joueur qui se connecte le voit dans la liste");

            // What he shoots is his alone, what he drops is gone
            final net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, admin.level());
            arrow.setOwner(admin);
            helper.assertTrue(!arrow.broadcastToPlayer(fighter) && arrow.broadcastToPlayer(admin), "sa flèche est montrée au joueur, ou cachée à lui-même");
            admin.drop(new ItemStack(Items.NETHERITE_SWORD), true);
            helper.assertTrue(admin.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, admin.getBoundingBox().inflate(4),
              e -> e.getItem().is(Items.NETHERITE_SWORD)).isEmpty(), "l'objet qu'il jette reste au sol");
            arrow.setOwner(fighter);
            helper.assertTrue(arrow.broadcastToPlayer(admin), "la flèche d'un joueur est cachée");

            // What he does makes no sound nor particle for the other; the same thing by a player does
            final ServerLevel level = admin.serverLevel();
            sent(fighter);
            sent(admin);
            ArenaIncognito.quietly(admin, () -> noise(level, admin));
            helper.assertTrue(noises(sent(fighter)) == 0, "ses bruits ou ses particules arrivent au joueur");
            helper.assertTrue(noises(sent(admin)) == 2, "il n'entend pas ses propres effets");
            ArenaIncognito.quietly(fighter, () -> noise(level, fighter));
            helper.assertTrue(noises(sent(admin)) == 2, "les effets d'un joueur ordinaire sont étouffés");

            final net.minecraft.advancements.AdvancementHolder diamonds = server.getAdvancements().get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("story/mine_diamond"));
            helper.assertTrue(diamonds != null && !admin.getAdvancements().award(diamonds, "diamond"), "un progrès gagné en arène est annoncé à tous");

            helper.assertTrue(ArenaScoring.objectiveUnpaid(fighter) != null, "l'admin compte comme adversaire");

            sent(fighter);
            helper.assertTrue(act(admin, AdminAction.ARENE_SORTIR, "").ok(), "sortie refusée");
            helper.assertTrue(listed(sent(fighter), admin) == Boolean.TRUE, "sa ligne de la liste ne revient pas");
            helper.assertTrue(admin.broadcastToPlayer(fighter), "toujours invisible dehors");
        }
        finally
        {
            end(admin);
            ArenaSafeZoneTests.done(fighter);
            if (late != null)
            {
                ArenaSessionTests.leave(late);
            }
        }
        helper.succeed();
    }

    private static void noise(final ServerLevel level, final ServerPlayer from)
    {
        level.playSound(null, from.getX(), from.getY(), from.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1, 1);
        level.sendParticles(ParticleTypes.CLOUD, from.getX(), from.getY(), from.getZ(), 5, 0, 0, 0, 0);
    }

    private static long noises(final List<Object> packets)
    {
        return packets.stream().filter(p -> p instanceof ClientboundLevelParticlesPacket particles && particles.getParticle() == ParticleTypes.CLOUD
          || p instanceof ClientboundSoundPacket sound && sound.getSound().value() == SoundEvents.ANVIL_LAND).count();
    }

    /** The last word on this player's line in the list, null when nothing was said. */
    private static Boolean listed(final List<Object> packets, final ServerPlayer of)
    {
        Boolean last = null;
        for (final Object packet : packets)
        {
            if (packet instanceof ClientboundPlayerInfoUpdatePacket update && update.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED))
            {
                for (final ClientboundPlayerInfoUpdatePacket.Entry entry : update.entries())
                {
                    if (entry.profileId().equals(of.getUUID()))
                    {
                        last = entry.listed();
                    }
                }
            }
        }
        return last;
    }

    /** No blow, no effect, no target, either way; a fall under the arena only puts him back at a spawn. */
    @GameTest(template = "empty", batch = BATCH + "_degats", timeoutTicks = 200)
    public static void nobodyHurtsHimAndHeHurtsNobody(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.openPlain(helper);
        markPlaced(server);
        final ServerPlayer fighter = ArenaSafeZoneTests.fighter(helper);
        final ServerPlayer admin = admin(helper);
        final Zombie zombie = new Zombie(EntityType.ZOMBIE, fighter.level());
        try
        {
            helper.assertTrue(act(admin, AdminAction.TP_ARENE, "portes").ok(), "entrée refusée");
            admin.hasChangedDimension();
            ArenaSafeZoneTests.ready(fighter);
            helper.assertFalse(fighter.hurt(admin.damageSources().playerAttack(admin), 5), "l'admin blesse un joueur");
            helper.assertFalse(admin.hurt(fighter.damageSources().playerAttack(fighter), 5), "un joueur blesse l'admin");
            admin.kill();
            helper.assertTrue(admin.isAlive() && ArenaSessions.inGame(admin), "l'admin est mort");
            helper.assertFalse(admin.canBeHitByProjectile(), "une flèche s'arrête sur lui");
            fighter.addEffect(new MobEffectInstance(MobEffects.POISON, 100), admin);
            helper.assertFalse(fighter.hasEffect(MobEffects.POISON), "l'admin empoisonne un joueur");
            zombie.setTarget(admin);
            helper.assertTrue(zombie.getTarget() == null, "une créature le prend pour cible");
            admin.teleportTo(admin.getX(), arena.deathBelow() - 5, admin.getZ());
        }
        catch (final RuntimeException e)
        {
            end(admin);
            ArenaSafeZoneTests.done(fighter);
            throw e;
        }
        helper.runAfterDelay(3, () -> {
            try
            {
                helper.assertTrue(ArenaIncognito.is(admin) && admin.getY() > arena.deathBelow(), "tombé sous l'arène : pas ramené (" + admin.position() + ")");
                helper.assertTrue(admin.isCreative(), "plus en créatif après la chute");
            }
            finally
            {
                end(admin);
                ArenaSafeZoneTests.done(fighter);
            }
            helper.succeed();
        });
    }

    /** Only an admin, and only for as long as he is one; a logout and a closing give everything back. */
    @GameTest(template = "empty", batch = BATCH + "_droits", timeoutTicks = 200)
    public static void onlyAnAdminAndEveryWayOutGivesBack(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = ArenaSessionTests.openPlain(helper);
        markPlaced(server);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ServerPlayer admin = admin(helper);
        admin.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
        helper.assertTrue(ArenaSessions.enterHidden(player, arena) != null, "un joueur ordinaire est entré invisible");
        helper.assertFalse(act(player, AdminAction.TP_ARENE, "portes").ok(), "un joueur ordinaire passe par la tablette");
        helper.assertFalse(ArenaIncognito.is(player) || ArenaSessions.inGame(player), "un joueur ordinaire est invisible ou en partie");

        helper.assertTrue(act(admin, AdminAction.TP_ARENE, "portes").ok(), "entrée refusée");
        server.getPlayerList().deop(admin.getGameProfile());
        helper.runAfterDelay(3, () -> {
            check(helper, admin, "plus opérateur");
            server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(), 4, false));

            helper.assertTrue(act(admin, AdminAction.TP_ARENE, "portes").ok(), "seconde entrée refusée");
            ArenaState.get(server).setForcing(ArenaRotation.Forcing.CLOSED);
            ArenaRuntime.apply(server);
            check(helper, admin, "fermeture");
            ArenaSessionTests.open(helper);

            helper.assertTrue(act(admin, AdminAction.TP_ARENE, "portes").ok(), "troisième entrée refusée");
            ArenaSessionTests.leave(admin);
            helper.assertFalse(ArenaIncognito.isHidden(admin.getUUID()), "encore invisible après la déconnexion");
            final ServerPlayer back = ArenaSessionTests.join(helper, admin.getGameProfile());
            check(helper, back, "déconnexion");
            end(back, player);
            helper.succeed();
        });
    }

    /** An arena being placed: the admin inside is sent out first, with his things, and nobody comes in before the end. */
    @GameTest(template = "empty", batch = BATCH + "_pose", timeoutTicks = ArenaImportTests.IMPORT_TICKS)
    public static void nobodyInAnArenaBeingPlaced(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaSessionTests.openPlain(helper);
        markPlaced(server);
        final ArenaDefinition arena = Arenas.get("croissant");
        final ServerPlayer admin = admin(helper);
        admin.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
        helper.assertTrue(act(admin, AdminAction.TP_ARENE, "croissant").ok(), "entrée refusée avant la pose");
        final ArenaImporter.Job job = ArenaImporter.start(server, arena, null);
        check(helper, admin, "pose commencée");
        helper.assertTrue(ArenaSessions.PREPARING.equals(ArenaSessions.enterHidden(admin, arena)), "entrée cachée permise pendant la pose");
        final AdminActions.Result refused = act(admin, AdminAction.TP_ARENE, "croissant");
        helper.assertTrue(!refused.ok() && refused.message().contains(ArenaSessions.PREPARING), "refus de la tablette : " + refused.message());
        check(helper, admin, "entrée refusée");
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(job.done(), "pose en cours")).thenExecute(() -> {
            helper.assertTrue(job.result().success(), job.result().message());
            final AdminActions.Result in = act(admin, AdminAction.TP_ARENE, "croissant");
            helper.assertTrue(in.ok(), "entrée refusée après la pose : " + in.message());
            end(admin);
        }).thenSucceed();
    }

    private static void check(final GameTestHelper helper, final ServerPlayer admin, final String how)
    {
        helper.assertFalse(ArenaSessions.inGame(admin) || ArenaIncognito.is(admin), how + " : toujours dans l'arène ou invisible");
        helper.assertTrue(admin.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, how + " : mode " + admin.gameMode.getGameModeForPlayer());
        helper.assertTrue(ArenaSessionTests.count(admin, Items.DIAMOND) == 5, how + " : inventaire non rendu");
        helper.assertTrue(admin.level() == helper.getLevel(), how + " : resté dans " + admin.level().dimension().location());
    }
}
