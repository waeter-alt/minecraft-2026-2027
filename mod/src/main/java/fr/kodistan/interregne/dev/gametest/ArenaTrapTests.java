package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTrapParts;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.ArenaVerifier;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.open;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Traps fired from a console (mod/docs/arenes-gameplay.md, 4.4): the signal before the effect, the recharge and the
 * console's light, a fall through a trapdoor credited to who pulled the lever, hammers that spare the puller's side,
 * a trapdoor that takes everyone but credits nothing on an ally, a spring that throws everyone. The trap comes from a
 * layout put over Les Portes ({@link ArenaLayouts#override}), read like a file's {@code gimmick.pieges}, high above the
 * arena's ground. One batch per test: they share that place and the override.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaTrapTests
{
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    /** Spawn invulnerability and the arena's spawn protection, then a little margin (as ArenaCombatTests). */
    private static final int JOINED = 65;
    private static final String ARENA = "portes";
    /** Where the trap stands: in Les Portes' box, high above anything its build or its pedestals put. */
    private static final BlockPos BASE = new BlockPos(10, 100, 30);
    private static final BlockPos CONSOLE = BASE.offset(0, 0, 4);
    private static final int FULL = 20;

    private ArenaTrapTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    private static IColony officerOf(final int id)
    {
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        return colony(id, officer);
    }

    private static ServerPlayer fighter(final GameTestHelper helper, final int colony)
    {
        final ServerPlayer player = player(helper);
        COLONIES.put(player.getUUID(), officerOf(colony));
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    /**
     * The arena opened with one trap of this type over {@link #BASE}: a volume 7 long (x), 3 wide, from the floor layer
     * (y - 1) to 2 above; a stone floor under it and a console at {@link #CONSOLE}.
     */
    private static ServerLevel setUp(final GameTestHelper helper, final ArenaDefinition arena, final String type)
    {
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        final JsonObject gimmick = JsonParser.parseString("""
          { "type": "essai", "pieges": [ { "id": "essai", "type": "%s", "consoles": [[%d, %d, %d]],
            "volume": { "de": [%d, %d, %d], "a": [%d, %d, %d] } } ] }
          """.formatted(type, CONSOLE.getX(), CONSOLE.getY(), CONSOLE.getZ(), BASE.getX() - 3, BASE.getY() - 1, BASE.getZ() - 1,
          BASE.getX() + 3, BASE.getY() + 2, BASE.getZ() + 1)).getAsJsonObject();
        ArenaLayouts.override(ARENA, new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick("essai", gimmick), List.of(), List.of()));
        for (final BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -2), BASE.offset(4, -1, 6)))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(CONSOLE, ArenaTrapParts.CONSOLE.get().defaultBlockState().setValue(ArenaConsoleBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        helper.assertTrue(ArenaTraps.traps(ArenaLayouts.get(arena)).size() == 1, "le piège du fichier n'est pas lu");
        return level;
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final BlockPos pos)
    {
        if (level.getBlockState(pos.below()).isAir())
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static boolean ready(final ServerLevel level)
    {
        final BlockState state = level.getBlockState(CONSOLE);
        return state.getBlock() instanceof ArenaConsoleBlock && state.getValue(ArenaConsoleBlock.READY);
    }

    private static void done(final GameTestHelper helper, final ServerLevel level, final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
        final MinecraftServer server = helper.getLevel().getServer();
        ArenaTraps.reset(server);
        ArenaLayouts.clearOverride(ARENA);
        ArenaCamps.setResolver(null);
        for (final BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -2), BASE.offset(4, 3, 6)))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static int signal()
    {
        return Config.ARENA_TRAP_SIGNAL_TICKS.get();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tests

    /** The lever, then 1 s of signal with no harm, then the hammers. */
    @GameTest(template = "empty", batch = "arene_piege_signal", timeoutTicks = 300)
    public static void theSignalComesBeforeTheEffect(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, "marteaux");
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            standAt(enemy, level, BASE.offset(2, 0, 0));
            final BlockState console = level.getBlockState(CONSOLE);
            console.useWithoutItem(level, puller, new BlockHitResult(Vec3.atCenterOf(CONSOLE), Direction.UP, CONSOLE, false));
            helper.assertFalse(ready(level), "la console reste verte après le levier");
            helper.runAfterDelay(Math.max(1, signal() / 2), () -> {
                helper.assertTrue(enemy.getHealth() == FULL, "dégâts pendant le signal : " + enemy.getHealth());
                // The third hammer, on the enemy's third of the volume, strikes 12 ticks into the effect
                helper.runAfterDelay(signal() / 2 + 16, () -> {
                    helper.assertTrue(enemy.getHealth() < FULL, "les marteaux n'ont pas frappé l'ennemi après le signal");
                    helper.assertTrue(puller.getHealth() == FULL, "le tireur blessé : " + puller.getHealth());
                    done(helper, level, puller, enemy);
                    helper.succeed();
                });
            });
        });
    }

    /** Refused while recharging, the light red; green and fired again after trapCooldownSeconds. */
    @GameTest(template = "empty", batch = "arene_piege_recharge", timeoutTicks = 600)
    public static void theTrapRechargesBeforeFiringAgain(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, "gaz");
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            helper.assertTrue(ready(level), "console pas verte au repos");
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "premier levier refusé");
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.BUSY, "second levier accepté pendant le signal");
            // The gas is over (signal 1 s, cloud 4 s), the recharge (12 s from the pull) is not
            final int after = signal() + 80 + 10;
            helper.runAfterDelay(after, () -> {
                final ArenaTraps.Pull again = ArenaTraps.pull(puller, CONSOLE);
                helper.assertTrue(again == ArenaTraps.Pull.COOLDOWN, "levier pendant la recharge : " + again);
                helper.assertFalse(ready(level), "console verte pendant la recharge");
                helper.runAfterDelay(Config.ARENA_TRAP_COOLDOWN_SECONDS.get() * 20 - after + 5, () -> {
                    helper.assertTrue(ready(level), "console pas revenue au vert après la recharge");
                    helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "levier refusé après la recharge");
                    done(helper, level, puller);
                    helper.succeed();
                });
            });
        });
    }

    /** The trapdoor opens under an enemy, who falls to their death: the kill is the puller's; the floor comes back. */
    @GameTest(template = "empty", batch = "arene_piege_chute", timeoutTicks = 400)
    public static void aFallThroughTheTrapdoorIsThePullers(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, "trappe");
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            standAt(enemy, level, BASE);
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "levier refusé");
            helper.runAfterDelay(signal() + 2, () -> {
                helper.assertTrue(level.getBlockState(BASE.below()).isAir(), "la trappe ne s'est pas ouverte sous l'ennemi");
                enemy.teleportTo(enemy.getX(), arena.deathBelow() - 5, enemy.getZ());
                helper.runAfterDelay(2, () -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(enemy.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(enemy), "l'ennemi n'est pas mort de sa chute");
                    helper.assertTrue(puller.getUUID().equals(kill.killer()), "chute créditée à " + kill.killer() + " au lieu du tireur");
                    helper.runAfterDelay(60, () -> {
                        helper.assertTrue(level.getBlockState(BASE.below()).is(Blocks.STONE), "le plancher n'est pas revenu : " + level.getBlockState(BASE.below()));
                        done(helper, level, puller, enemy);
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** The hammers strike the enemy and spare the puller and their ally, all three in the volume. */
    @GameTest(template = "empty", batch = "arene_piege_allie", timeoutTicks = 300)
    public static void theHammersSpareThePullersSide(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer ally = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, "marteaux");
        helper.runAfterDelay(JOINED, () -> {
            standAt(ally, level, BASE.offset(-2, 0, 0));
            standAt(puller, level, BASE);
            standAt(enemy, level, BASE.offset(2, 0, 0));
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "levier refusé");
            helper.runAfterDelay(signal() + 20, () -> {
                helper.assertTrue(enemy.getHealth() < FULL, "l'ennemi n'a pas été frappé");
                helper.assertTrue(ally.getHealth() == FULL, "l'allié frappé : " + ally.getHealth());
                helper.assertTrue(puller.getHealth() == FULL, "le tireur frappé : " + puller.getHealth());
                done(helper, level, puller, ally, enemy);
                helper.succeed();
            });
        });
    }

    /** The trapdoor opens under an ally too; their fall credits nobody. */
    @GameTest(template = "empty", batch = "arene_piege_trappe_allie", timeoutTicks = 300)
    public static void theTrapdoorTakesAnAllyWithoutCredit(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer ally = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, "trappe");
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            standAt(ally, level, BASE);
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "levier refusé");
            helper.runAfterDelay(signal() + 2, () -> {
                helper.assertTrue(level.getBlockState(BASE.below()).isAir(), "la trappe ne s'ouvre pas sous un allié");
                ally.teleportTo(ally.getX(), arena.deathBelow() - 5, ally.getZ());
                helper.runAfterDelay(2, () -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(ally.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(ally), "l'allié n'est pas mort de sa chute");
                    helper.assertTrue(kill.killer() == null, "chute d'un allié créditée à " + kill.killer());
                    done(helper, level, puller, ally);
                    helper.succeed();
                });
            });
        });
    }

    /** The spring throws everyone on it, the puller included. */
    @GameTest(template = "empty", batch = "arene_piege_ressort", timeoutTicks = 300)
    public static void theSpringThrowsEveryone(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, "ressort");
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, BASE.offset(-2, 0, 0));
            standAt(enemy, level, BASE.offset(2, 0, 0));
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "levier refusé");
            helper.runAfterDelay(signal() + 1, () -> {
                helper.assertTrue(enemy.getDeltaMovement().y > 1, "l'ennemi n'est pas projeté : " + enemy.getDeltaMovement());
                helper.assertTrue(puller.getDeltaMovement().y > 1, "le tireur n'est pas projeté : " + puller.getDeltaMovement());
                done(helper, level, puller, enemy);
                helper.succeed();
            });
        });
    }

    private static List<String> verify(final ServerLevel level, final ArenaDefinition arena, final String traps)
    {
        final JsonObject gimmick = JsonParser.parseString("{ \"type\": \"essai\", \"pieges\": " + traps + " }").getAsJsonObject();
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick("essai", gimmick), List.of(), List.of());
        final List<String> problems = new ArrayList<>();
        ArenaVerifier.checkTraps(level, arena, layout, problems);
        return problems;
    }

    /** /arene verifier sees a faulty trap list, a console position without its block, and a console out of the box. */
    @GameTest(template = "empty", batch = "arene_piege_verifier", timeoutTicks = 100)
    public static void theVerifierSeesTheTrapFaults(final GameTestHelper helper)
    {
        final ArenaDefinition arena = Arenas.get(ARENA);
        helper.assertTrue(arena != null, "arène " + ARENA + " non chargée");
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        final String volume = "\"volume\": { \"de\": [%d, %d, %d], \"a\": [%d, %d, %d] }".formatted(BASE.getX() - 3, BASE.getY() - 1,
          BASE.getZ() - 1, BASE.getX() + 3, BASE.getY() + 2, BASE.getZ() + 1);
        final String at = "[%d, %d, %d]".formatted(CONSOLE.getX(), CONSOLE.getY(), CONSOLE.getZ());
        final String trap = "[ { \"id\": \"essai\", \"type\": \"%s\", \"consoles\": [%s], " + volume + " } ]";

        final List<String> faulty = verify(level, arena, trap.formatted("catapulte", at));
        helper.assertTrue(faulty.size() == 1 && faulty.get(0).startsWith("pièges :"), "type inconnu non signalé : " + faulty);

        level.setBlock(CONSOLE, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        final List<String> missing = verify(level, arena, trap.formatted("marteaux", at));
        helper.assertTrue(missing.size() == 1 && missing.get(0).contains("pas de console"), "console absente non signalée : " + missing);

        final BlockPos outside = new BlockPos(arena.box().maxX() + 5, CONSOLE.getY(), CONSOLE.getZ());
        final List<String> out = verify(level, arena, trap.formatted("marteaux", "[%d, %d, %d]".formatted(outside.getX(), outside.getY(), outside.getZ())));
        helper.assertTrue(out.stream().anyMatch(p -> p.contains("hors de la boîte")), "console hors de la boîte non signalée : " + out);

        level.setBlock(CONSOLE, ArenaTrapParts.CONSOLE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        final List<String> good = verify(level, arena, trap.formatted("marteaux", at));
        level.setBlock(CONSOLE, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        helper.assertTrue(good.isEmpty(), "piège correct refusé : " + good);
        helper.succeed();
    }
}
