package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonObject;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock.Phase;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.gimmick.ArenaGimmick;
import fr.kodistan.interregne.arena.gimmick.Gimmicks;
import fr.kodistan.interregne.arena.gimmick.PortesGimmick;
import fr.kodistan.interregne.arena.match.ArenaMatchParts;
import fr.kodistan.interregne.arena.match.MatchKeys;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What the server tells the match screen (docs/oneshot/arenes-combat-conception.md, 8.1), read in the packets the player
 * really gets: a notice of 10 s in the seven arenas, the times given true to the tick, nothing sent while nothing happens.
 * One batch per test: the clock and the airdrops are those of the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaMatchTests
{
    private static final int NOTICE = 200;
    /** The entry, the teleport and the first pushes are over. */
    private static final int SETTLED = 65;
    private static final int QUIET = 100;

    private ArenaMatchTests()
    {
    }

    /** What the player was sent since the last call. */
    private record Received(List<ArenaGimmickPayload> states, List<SoundEvent> sounds)
    {
        int count(final SoundEvent sound)
        {
            return (int) sounds.stream().filter(heard -> heard.getLocation().equals(sound.getLocation())).count();
        }
    }

    private static Received received(final ServerPlayer player)
    {
        final EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        channel.flushOutbound();
        final Received received = new Received(new ArrayList<>(), new ArrayList<>());
        for (final Object packet : channel.outboundMessages())
        {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ArenaGimmickPayload state)
            {
                received.states().add(state);
            }
            else if (packet instanceof ClientboundSoundPacket sound)
            {
                received.sounds().add(sound.getSound().value());
            }
        }
        channel.outboundMessages().clear();
        return received;
    }

    /** Les Portes as in play (its door, its events), every clock at its start. */
    private static ServerPlayer enterRealPortes(final GameTestHelper helper)
    {
        ArenaLayouts.clearOverride("portes");
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        for (final ServerPlayer left : List.copyOf(ArenaSessions.playersIn(level.getServer(), arena.id())))
        {
            ArenaSessions.exit(left, true);
        }
        ArenaEvents.close(level, arena);
        ArenaObjectives.resetForTest(level);
        ArenaAirdrops.clear();
        final ServerPlayer player = ArenaSessionTests.player(helper);
        ArenaPickupTests.step(() -> leave(player), () -> ArenaSessionTests.enter(helper, player));
        return player;
    }

    private static void leave(final ServerPlayer player)
    {
        final ArenaDefinition arena = Arenas.get("portes");
        final ServerLevel level = ArenaImporter.level(player.server, arena);
        ArenaAirdrops.clear();
        ArenaAirdrops.overrideRewardsForTest(null);
        ArenaEvents.close(level, arena);
        PortesGimmick.INSTANCE.resetForTest();
        ArenaCamps.setResolver(null);
        ArenaSessions.exit(player, true);
        ArenaSessionTests.leave(player);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Each event of each arena: 200 ticks between its announcement and its start. */
    @GameTest(template = "empty", batch = "arene_match_preavis")
    public static void everyEventIsAnnouncedTenSecondsBefore(final GameTestHelper helper)
    {
        int arenas = 0;
        for (final String id : List.of("croissant", "feu", "jungle", "piege", "portes", "tenebres", "abysses"))
        {
            ArenaLayouts.clearOverride(id);
            final ArenaGimmick gimmick = Gimmicks.of(ArenaLayouts.get(Arenas.get(id)));
            helper.assertTrue(gimmick != null && !gimmick.events().isEmpty(), id + " : aucun événement");
            for (final ArenaEventClock.Spec spec : gimmick.events())
            {
                final ArenaEventClock clock = new ArenaEventClock(List.of(spec), new Random(7));
                clock.tick(clock.dueIn(spec.id()));
                helper.assertTrue(clock.status().phase() == Phase.WARNING, id + " : " + spec.id() + " pas annoncé à l'heure");
                int ticks = 0;
                while (clock.status().phase() == Phase.WARNING)
                {
                    clock.tick(1);
                    ticks++;
                }
                helper.assertTrue(ticks == NOTICE, id + " : préavis de " + spec.id() + " de " + ticks + " ticks");
            }
            arenas++;
        }
        helper.assertTrue(arenas == 7, arenas + " arènes vérifiées");
        helper.succeed();
    }

    /**
     * The real clock of the open arena: the time announced is the one the event starts at, one notice sound,
     * no state sent between the announcement and the start; then no next event while it is active.
     */
    @GameTest(template = "empty", batch = "arene_match_horloge", timeoutTicks = 500)
    public static void theEventStartsWhenTheNoticeSaysIt(final GameTestHelper helper)
    {
        final ServerPlayer player = enterRealPortes(helper);
        final ServerLevel level = player.serverLevel();
        final long[] start = {0, 0};
        // Planned before the first tick: the test runner goes through its plan as it runs it, and a plan that grows then crashes it
        helper.onEachTick(() -> {
            // Seen here one tick late: the clock moves at the very end of a server tick
            if (start[0] != 0 && start[1] == 0 && ArenaEvents.active(PortesGimmick.SCRAMBLE))
            {
                start[1] = level.getGameTime() - 1;
            }
        });
        helper.runAfterDelay(SETTLED, () -> ArenaPickupTests.step(() -> leave(player), () -> {
            received(player);
            helper.assertTrue(ArenaMatchParts.put(player, "preavis") == null, "préavis refusé");
            final Received told = received(player);
            helper.assertTrue(told.states().size() == 1, "états envoyés à l'annonce : " + told.states().size());
            final CompoundTag extra = told.states().getFirst().extra();
            helper.assertTrue(extra.getInt(MatchKeys.PREAVIS) == NOTICE, "préavis envoyé : " + extra.getInt(MatchKeys.PREAVIS));
            helper.assertTrue(extra.getCompound(MatchKeys.PROCHAIN).getString(MatchKeys.ID).equals(PortesGimmick.SCRAMBLE), "mauvais événement annoncé");
            helper.assertTrue(told.count(ArenaEvents.WARNING_SOUND) == 1, "sons de préavis : " + told.count(ArenaEvents.WARNING_SOUND));
            start[0] = extra.getCompound(MatchKeys.PROCHAIN).getLong(MatchKeys.A);
        }));
        helper.runAfterDelay(SETTLED + NOTICE - 5, () -> ArenaPickupTests.step(() -> leave(player), () -> {
            final Received during = received(player);
            helper.assertTrue(during.states().isEmpty(), "états envoyés pendant le préavis : " + during.states().size());
            // The screen ticks with the number it shows (SuiviMatch): a second one from here would double it
            helper.assertTrue(during.count(ArenaSounds.EVENT_TICK) == 0, "tics envoyés par le serveur : " + during.count(ArenaSounds.EVENT_TICK));
            helper.assertTrue(during.count(ArenaEvents.WARNING_SOUND) == 0, "second son de préavis");
        }));
        helper.runAfterDelay(SETTLED + NOTICE + 5, () -> ArenaPickupTests.step(() -> leave(player), () -> {
            helper.assertTrue(start[1] == start[0], "annoncé pour " + start[0] + ", parti à " + start[1]);
            final List<ArenaGimmickPayload> states = received(player).states();
            helper.assertTrue(states.size() == 1 && states.getFirst().phase() == ArenaGimmickPayload.ACTIVE, "états au départ : " + states.size());
            helper.assertFalse(states.getFirst().extra().contains(MatchKeys.PROCHAIN), "un prochain événement est annoncé pendant un actif");

            // Forced to its end: the clock has moved, the new time comes at once
            helper.assertTrue(ArenaMatchParts.put(player, "repos") == null, "fin refusée");
            final List<ArenaGimmickPayload> after = received(player).states();
            helper.assertTrue(after.size() == 1 && after.getFirst().extra().contains(MatchKeys.PROCHAIN), "pas de prochain événement après la fin");
            leave(player);
            helper.succeed();
        }));
    }

    /** Nothing happens for 5 s, the golden door and the next event counting down: not one state is sent. */
    @GameTest(template = "empty", batch = "arene_match_repos", timeoutTicks = 300)
    public static void nothingIsSentWhileNothingHappens(final GameTestHelper helper)
    {
        final ServerPlayer player = enterRealPortes(helper);
        helper.runAfterDelay(SETTLED, () -> ArenaPickupTests.step(() -> leave(player), () -> {
            final List<ArenaGimmickPayload> before = received(player).states();
            helper.assertTrue(!before.isEmpty(), "aucun état reçu à l'entrée");
            final CompoundTag extra = before.getLast().extra();
            helper.assertTrue(extra.getCompound(MatchKeys.PROCHAIN).getLong(MatchKeys.A) > player.serverLevel().getGameTime(), "pas de prochain événement au repos");
            helper.assertTrue(extra.getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND).getCompound(0).getInt("attente") > QUIET,
              "la porte dorée ne compte pas : le test ne prouve rien");
            helper.assertTrue(extra.getInt(MatchKeys.GAIN_OBJECTIF) == 0 && extra.getInt(MatchKeys.GAIN_KILL) > 0, "gains d'un joueur seul : "
              + extra.getInt(MatchKeys.GAIN_OBJECTIF) + " et " + extra.getInt(MatchKeys.GAIN_KILL));
        }));
        helper.runAfterDelay(SETTLED + QUIET, () -> ArenaPickupTests.step(() -> leave(player), () -> {
            final List<ArenaGimmickPayload> states = received(player).states();
            helper.assertTrue(states.isEmpty(), states.size() + " état(s) envoyé(s) au repos, dernier : " + (states.isEmpty() ? "" : states.getLast()));
            leave(player);
            helper.succeed();
        }));
    }

    @GameTest(template = "empty", batch = "arene_match_coffre_ciel", timeoutTicks = 900)
    public static void theTimeOfACrateFromTheSkyIsTrue(final GameTestHelper helper)
    {
        crate(helper, new BlockPos(3300, 150, 3500), false);
    }

    @GameTest(template = "empty", batch = "arene_match_coffre_sol", timeoutTicks = 900)
    public static void theTimeOfAChestFromTheGroundIsTrue(final GameTestHelper helper)
    {
        crate(helper, new BlockPos(3300, 150, 3600), true);
    }

    /** One crate from its announcement to its opening: the time told first never changes and is the one it lands at. */
    private static void crate(final GameTestHelper helper, final BlockPos zone, final boolean fromGround)
    {
        final ArenaDefinition open = ArenaSessionTests.openPlain(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), open);
        ArenaAirdrops.clear();
        ArenaEvents.close(level, open);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickupTests.clear(level, zone.offset(-2, -1, -2), zone.offset(2, -1, 2));
            level.setChunkForced(zone.getX() >> 4, zone.getZ() >> 4, false);
            leave(player);
        };
        ArenaPickupTests.step(cleanup, () -> ArenaSessionTests.enter(helper, player));
        final ArenaDefinition arena = new ArenaDefinition(open.id(), open.active(), open.name(), open.dimension(), open.version(),
          fromGround ? ArenaDefinition.Kind.FERMEE : ArenaDefinition.Kind.OUVERTE, open.box(), open.layers(), open.spawns(), open.counters(),
          open.pedestals(), List.of(zone), open.deathView(), open.objectives(), open.deathBelow(), open.welcome(), open.ground());
        final Followed followed = new Followed();
        helper.onEachTick(() -> ArenaPickupTests.step(cleanup, () -> follow(helper, player, zone, cleanup, followed)));
        ArenaPickupTests.whenLoaded(helper, level, zone, 200, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaPickupTests.floor(level, zone.offset(-2, -1, -2), zone.offset(2, -1, 2));
            ArenaAirdrops.overrideRewardsForTest(random -> new ItemStack(Items.NETHER_STAR));
            received(player);
            helper.assertTrue(ArenaAirdrops.launch(level, arena, zone), "largage refusé");
            followed.launched = true;
        }));
    }

    private static final class Followed
    {
        boolean launched;
        /** The time told first. */
        long told = -1;
        /** When the player opened it: game time, then tick of the test. */
        long openedAt;
        long openedTick = -1;
        boolean openingTold;
    }

    private static void follow(final GameTestHelper helper, final ServerPlayer player, final BlockPos zone, final Runnable cleanup,
      final Followed followed)
    {
        if (!followed.launched)
        {
            return;
        }
        if (followed.openedTick < 0)
        {
            fall(helper, player, zone, followed);
            return;
        }
        final long since = helper.getTick() - followed.openedTick;
        if (since == 3)
        {
            final List<ArenaGimmickPayload> states = received(player).states();
            final CompoundTag crate = states.isEmpty() ? new CompoundTag()
              : states.getLast().extra().getList(MatchKeys.COFFRES, Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue(crate.getString(MatchKeys.ETAT).equals(MatchKeys.OUVERT) && crate.getLong(MatchKeys.A) == followed.openedAt,
              "ouverture pas dite : " + crate);
            followed.openingTold = true;
        }
        else if (since == ArenaAirdrops.OPENED_TICKS + ArenaEvents.PUSH_TICKS + 2)
        {
            final List<ArenaGimmickPayload> states = received(player).states();
            helper.assertTrue(followed.openingTold && !states.isEmpty() && !states.getLast().extra().contains(MatchKeys.COFFRES),
              "le coffre ouvert reste à l'écran");
            cleanup.run();
            helper.succeed();
        }
    }

    /** From the announcement to the ground, where the player opens it at the very tick it is told to be there. */
    private static void fall(final GameTestHelper helper, final ServerPlayer player, final BlockPos zone, final Followed followed)
    {
        for (final ArenaGimmickPayload state : received(player).states())
        {
            final ListTag crates = state.extra().getList(MatchKeys.COFFRES, Tag.TAG_COMPOUND);
            helper.assertTrue(crates.size() == 1, "coffres envoyés : " + crates);
            final CompoundTag crate = crates.getCompound(0);
            helper.assertTrue(crate.getInt(MatchKeys.X) == zone.getX() && crate.getInt(MatchKeys.Y) == zone.getY()
              && crate.getInt(MatchKeys.Z) == zone.getZ(), "coffre ailleurs : " + crate);
            if (followed.told < 0)
            {
                helper.assertTrue(crate.getString(MatchKeys.ETAT).equals(MatchKeys.ANNONCE), "premier état : " + crate);
                followed.told = crate.getLong(MatchKeys.A);
            }
            helper.assertTrue(crate.getLong(MatchKeys.A) == followed.told, "annoncé pour " + followed.told + ", puis " + crate);
            if (crate.getString(MatchKeys.ETAT).equals(MatchKeys.AU_SOL))
            {
                player.teleportTo(player.serverLevel(), zone.getX() - 1.5, zone.getY(), zone.getZ() + 0.5, 0, 0);
                helper.assertTrue(ArenaAirdrops.open(player, ArenaAirdrops.crate()), "le coffre annoncé au sol ne s'ouvre pas");
                followed.openedAt = player.serverLevel().getGameTime();
                followed.openedTick = helper.getTick();
                return;
            }
        }
    }

    /** The command's states go through for real: a hill half taken by each side, then taken, told to the player. */
    @GameTest(template = "empty", batch = "arene_match_cercle", timeoutTicks = 300)
    public static void whoStandsInTheCircleIsTold(final GameTestHelper helper)
    {
        final ServerPlayer player = enterRealPortes(helper);
        final ServerLevel level = player.serverLevel();
        // The Forge's rules on a hill of our own, in Les Portes: nothing of the Feu is placed here
        final BlockPos hill = new BlockPos(-30, 108, -30);
        final BlockPos from = hill.offset(-6, -1, -6);
        final BlockPos to = hill.offset(6, 3, 6);
        final JsonObject options = new JsonObject();
        options.addProperty("id", "forge");
        options.addProperty("type", ArenaObjectives.ZONE);
        ArenaLayouts.override("portes", new ArenaLayout(List.of(), List.of(), List.of(), null,
          List.of(new ArenaLayout.Objective("forge", ArenaObjectives.ZONE, List.of(hill), 0, options)), List.of()));
        final Runnable cleanup = () -> {
            ArenaLayouts.clearOverride("portes");
            ArenaObjectives.resetForTest(level);
            ArenaPickupTests.clear(level, from, to);
            leave(player);
        };
        helper.runAfterDelay(SETTLED, () -> ArenaPickupTests.step(cleanup, () -> {
            // A floor in the box: nobody fights in the start room, and the rest of the arena is over the void
            ArenaPickupTests.clear(level, from, to);
            ArenaPickupTests.floor(level, from, new BlockPos(to.getX(), from.getY(), to.getZ()));
            player.teleportTo(level, hill.getX() + 0.5, hill.getY(), hill.getZ() + 0.5, 0, 0);
            received(player);
        }));
        helper.runAfterDelay(SETTLED + 3, () -> ArenaPickupTests.step(cleanup, () -> {
            final List<ArenaGimmickPayload> states = received(player).states();
            helper.assertTrue(!states.isEmpty(), "rien envoyé en entrant dans le cercle");
            final CompoundTag inside = states.getLast().extra().getCompound(MatchKeys.DEDANS).getCompound("forge");
            helper.assertTrue(inside.getInt(MatchKeys.CAMPS) == 1 && inside.getBoolean(MatchKeys.MOI), "dans le cercle : " + inside);
            helper.assertTrue(ArenaMatchParts.put(player, "ennemi") == null, "barre ennemie refusée");
            final ArenaGimmickPayload.Objective enemy = ArenaEvents.state(player).objectives().getFirst();
            helper.assertTrue(enemy.holderName().equals("Ennemi") && enemy.progress() > 0.4F, "barre ennemie : " + enemy);
            helper.assertTrue(ArenaMatchParts.put(player, "moi") == null
              && ArenaEvents.state(player).objectives().getFirst().holderName().equals(player.getGameProfile().getName()), "ma barre ne monte pas");
            helper.assertTrue(ArenaMatchParts.put(player, "pris") == null, "capture refusée");
            helper.assertTrue(ArenaEvents.state(player).extra().getCompound(ArenaObjectives.EXTRA_ANNOUNCE).getString("cle").equals("captured"), "capture pas annoncée");
            helper.assertTrue(ArenaMatchParts.put(player, "inconnu") != null, "état inconnu accepté");
            cleanup.run();
            helper.succeed();
        }));
    }
}
