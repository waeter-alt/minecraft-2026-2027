package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.ArenaTrapParts;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.arena.gimmick.PiegeGimmick;
import fr.kodistan.interregne.arena.gimmick.PiegePresses;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.open;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Le Piège (mod/docs/arenes-gameplay.md, 4.4): the arena as placed (the verifier, no command block left, the Noyau on
 * its trapdoor), the Surge that shortens the recharges, the scientist's key handed by the Noyau. The mechanics run on a
 * layout put over Les Portes ({@link ArenaLayouts#override}) with a gimmick of type {@code piege}, high above its
 * ground, as {@link ArenaTrapTests}. One batch per test: they share that place and the override.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaPiegeTests
{
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    private static final int JOINED = 65;
    private static final String ARENA = "portes";
    private static final BlockPos BASE = new BlockPos(10, 100, 30);
    private static final BlockPos CONSOLE = BASE.offset(0, 0, 4);

    private ArenaPiegeTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The arena as placed

    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "piege", (level, arena) -> {
            final List<ArenaImporter.CommandLine> commands = ArenaImporter.commands(level.getServer(), arena);
            if (!commands.isEmpty())
            {
                throw new GameTestAssertException("le Piège garde " + commands.size() + " bloc(s) de commande, ex. " + commands.get(0).pos());
            }
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.gimmick() == null || !"piege".equals(layout.gimmick().type()))
            {
                throw new GameTestAssertException("gimmick du Piège absent");
            }
            if (ArenaTraps.traps(layout).size() < 6)
            {
                throw new GameTestAssertException("moins de 6 pièges : " + ArenaTraps.traps(layout).size());
            }
            final ArenaTraps.Trap trapdoor = ArenaTraps.trap(layout, "trappe_noyau");
            final ArenaLayout.Objective core = layout.objectives().stream().filter(o -> o.id().equals("noyau")).findFirst()
              .orElseThrow(() -> new GameTestAssertException("objectif noyau absent"));
            final BlockPos under = core.positions().get(0).below();
            if (trapdoor == null || trapdoor.floor() == null || !trapdoor.floor().isInside(under))
            {
                throw new GameTestAssertException("le Noyau n'est pas sur la trappe : " + under);
            }
            if (level.getBlockState(under).isAir())
            {
                throw new GameTestAssertException("pas de plancher sous le Noyau : " + under);
            }
            // The trapdoor kills: from every cell of the Noyau, nothing but air from the floor down to mortSous (the wheel
            // of the first build caught the fall 10 blocks down, and the holder walked away)
            final int r = (int) Math.ceil(core.radius());
            for (int dx = -r; dx <= r; dx++)
            {
                for (int dz = -r; dz <= r; dz++)
                {
                    if (dx * dx + dz * dz > core.radius() * core.radius())
                    {
                        continue;
                    }
                    final BlockPos cell = under.offset(dx, 0, dz);
                    if (!trapdoor.floor().isInside(cell))
                    {
                        throw new GameTestAssertException("le Noyau déborde de la trappe en " + cell);
                    }
                    for (int y = cell.getY() - 1; y >= arena.deathBelow(); y--)
                    {
                        final BlockPos at = new BlockPos(cell.getX(), y, cell.getZ());
                        if (!level.getBlockState(at).isAir())
                        {
                            throw new GameTestAssertException("sous le Noyau, la chute s'arrête en " + at + " : " + level.getBlockState(at)
                              + " (mortSous " + arena.deathBelow() + ")");
                        }
                    }
                }
            }
            for (final BlockPos console : trapdoor.consoles())
            {
                if (trapdoor.floor().isInside(console.below()))
                {
                    throw new GameTestAssertException("une console de la trappe tombe avec elle : " + console);
                }
            }
        });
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

    private static JsonObject trapJson(final String type)
    {
        return JsonParser.parseString("""
          { "id": "essai", "type": "%s", "consoles": [[%d, %d, %d]], "volume": { "de": [%d, %d, %d], "a": [%d, %d, %d] } }
          """.formatted(type, CONSOLE.getX(), CONSOLE.getY(), CONSOLE.getZ(), BASE.getX() - 3, BASE.getY() - 1, BASE.getZ() - 1,
          BASE.getX() + 3, BASE.getY() + 2, BASE.getZ() + 1)).getAsJsonObject();
    }

    private static ArenaLayout.Objective core(final BlockPos at)
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", "noyau");
        options.addProperty("type", "zone");
        options.addProperty("rayon", 3);
        return new ArenaLayout.Objective("noyau", "zone", List.of(at), 0, options);
    }

    /** Les Portes with a Piège layout: these traps, a Noyau at {@code coreAt} (or none), floors and consoles built. */
    private static ServerLevel setUp(final GameTestHelper helper, final ArenaDefinition arena, final JsonArray traps,
      final List<ArenaLayout.Objective> objectives, final BlockPos floorFrom, final BlockPos floorTo)
    {
        return setUp(helper, arena, traps, objectives, floorFrom, floorTo, null);
    }

    /** As above, with these presses ({@code gimmick.presses}) when not null. */
    private static ServerLevel setUp(final GameTestHelper helper, final ArenaDefinition arena, final JsonArray traps,
      final List<ArenaLayout.Objective> objectives, final BlockPos floorFrom, final BlockPos floorTo, final JsonArray presses)
    {
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        final JsonObject gimmick = new JsonObject();
        gimmick.addProperty("type", "piege");
        gimmick.add("pieges", traps);
        if (presses != null)
        {
            gimmick.add("presses", presses);
        }
        ArenaLayouts.override(ARENA, new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick("piege", gimmick), objectives, List.of()));
        for (final BlockPos pos : BlockPos.betweenClosed(floorFrom, floorTo))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
        {
            for (final BlockPos console : trap.consoles())
            {
                level.setBlock(console.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(console, ArenaTrapParts.CONSOLE.get().defaultBlockState().setValue(ArenaConsoleBlock.FACING, Direction.SOUTH),
                  Block.UPDATE_ALL);
            }
        }
        helper.assertTrue(!ArenaTraps.traps(layout).isEmpty(), "les pièges du fichier ne sont pas lus");
        return level;
    }

    private static ServerLevel setUp(final GameTestHelper helper, final ArenaDefinition arena, final String type, final List<ArenaLayout.Objective> objectives)
    {
        final JsonArray traps = new JsonArray();
        traps.add(trapJson(type));
        return setUp(helper, arena, traps, objectives, BASE.offset(-4, -1, -2), BASE.offset(4, -1, 6));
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

    private static boolean ready(final ServerLevel level, final BlockPos console)
    {
        final BlockState state = level.getBlockState(console);
        return state.getBlock() instanceof ArenaConsoleBlock && state.getValue(ArenaConsoleBlock.READY);
    }

    private static void done(final GameTestHelper helper, final ServerLevel level, final BlockPos clearFrom, final BlockPos clearTo,
      final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
        PiegeGimmick.INSTANCE.resetForTest(level);
        ArenaTraps.reset(helper.getLevel().getServer());
        ArenaObjectives.resetForTest(level);
        ArenaObjectives.manualForTest(false);
        ArenaLayouts.clearOverride(ARENA);
        ArenaCamps.setResolver(null);
        for (final BlockPos pos : BlockPos.betweenClosed(clearFrom, clearTo))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void done(final GameTestHelper helper, final ServerLevel level, final ServerPlayer... players)
    {
        done(helper, level, BASE.offset(-4, -1, -2), BASE.offset(4, 3, 6), players);
    }

    /** The trap's signal and effect over, with a margin. */
    private static int over(final int effectTicks)
    {
        return Config.ARENA_TRAP_SIGNAL_TICKS.get() + effectTicks + 5;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge

    /**
     * During the Surge a trap fires again 2 s after its pull (its effect over), where the normal rule still refuses it;
     * its console turns green; once the Surge is over the console is red again, the normal recharge still running.
     */
    @GameTest(template = "empty", batch = "arene_piege_surtension", timeoutTicks = 400)
    public static void surgeLowersRecharges(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, "ressort", List.of());
        final ArenaLayout layout = ArenaLayouts.get(arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            helper.assertTrue(PiegeGimmick.INSTANCE.surging(), "la surtension ne démarre pas");
            helper.assertTrue(PiegeGimmick.INSTANCE.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "premier levier refusé");
            helper.assertFalse(ready(level, CONSOLE), "console verte juste après le levier");
            final int wait = Math.max(over(10), PiegeGimmick.SURGE_RECHARGE_TICKS + 2);
            helper.assertTrue(wait < Config.ARENA_TRAP_COOLDOWN_SECONDS.get() * 20, "la recharge normale est plus courte que l'essai");
            helper.runAfterDelay(wait, () -> {
                final ArenaTraps.Trap trap = ArenaTraps.traps(layout).get(0);
                helper.assertTrue(ArenaTraps.recharging(level, arena, trap), "la recharge normale est déjà finie : l'essai ne prouve rien");
                PiegeGimmick.INSTANCE.tick(level, arena, layout, List.of(puller));
                helper.assertTrue(ready(level, CONSOLE), "console pas verte pendant la surtension, 2 s après le levier");
                final ArenaTraps.Pull again = PiegeGimmick.INSTANCE.pull(puller, CONSOLE);
                helper.assertTrue(again == ArenaTraps.Pull.FIRED, "second levier pendant la surtension : " + again);
                helper.runAfterDelay(over(10), () -> {
                    PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                    helper.assertFalse(PiegeGimmick.INSTANCE.surging(), "la surtension ne s'arrête pas");
                    helper.assertFalse(ready(level, CONSOLE), "console verte après la surtension, pendant la recharge normale");
                    final ArenaTraps.Pull normal = PiegeGimmick.INSTANCE.pull(puller, CONSOLE);
                    helper.assertTrue(normal == ArenaTraps.Pull.COOLDOWN, "levier hors surtension pendant la recharge : " + normal);
                    done(helper, level, puller);
                    helper.succeed();
                });
            });
        });
    }

    /** Within the Surge, the 2 s still hold: a pull right after the effect is over but before 2 s is refused. */
    @GameTest(template = "empty", batch = "arene_piege_surtension_delai", timeoutTicks = 300)
    public static void surgeStillWaitsTwoSeconds(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, "ressort", List.of());
        final ArenaLayout layout = ArenaLayouts.get(arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            helper.assertTrue(PiegeGimmick.INSTANCE.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "premier levier refusé");
            helper.runAfterDelay(over(10), () -> {
                final boolean early = over(10) < PiegeGimmick.SURGE_RECHARGE_TICKS;
                final ArenaTraps.Pull again = PiegeGimmick.INSTANCE.pull(puller, CONSOLE);
                if (early)
                {
                    helper.assertTrue(again == ArenaTraps.Pull.COOLDOWN, "levier accepté avant les 2 s de la surtension : " + again);
                }
                done(helper, level, puller);
                helper.succeed();
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The scientist's key

    /** Taking the Noyau hands the scientist's key: the lever skips its recharge, outside any Surge. */
    @GameTest(template = "empty", batch = "arene_piege_cle", timeoutTicks = 400)
    public static void scientistKeyNoRecharge(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        ArenaObjectives.manualForTest(true);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, "ressort", List.of(core(BASE.offset(0, 0, 3))));
        ArenaObjectives.resetForTest(level);
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            helper.assertFalse(ArenaTraps.hasKey(puller), "clé avant le Noyau");
            helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.FIRED, "premier levier refusé");
            helper.runAfterDelay(over(10), () -> {
                helper.assertTrue(ArenaTraps.pull(puller, CONSOLE) == ArenaTraps.Pull.COOLDOWN, "pas de recharge sans la clé");
                helper.assertTrue(ArenaObjectives.trigger(level, arena, "noyau", puller), "le Noyau du fichier n'existe pas");
                helper.assertTrue(ArenaTraps.hasKey(puller), "prendre le Noyau ne donne pas la clé du scientifique");
                final ArenaTraps.Pull withKey = ArenaTraps.pull(puller, CONSOLE);
                helper.assertTrue(withKey == ArenaTraps.Pull.FIRED, "levier avec la clé : " + withKey);
                done(helper, level, puller);
                helper.succeed();
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Noyau's trapdoor

    /** Shifts every [x, y, z] of a JSON tree by {@code by}. */
    private static JsonElement shifted(final JsonElement element, final BlockPos by)
    {
        if (element.isJsonArray())
        {
            final JsonArray array = element.getAsJsonArray();
            if (array.size() == 3 && array.get(0).isJsonPrimitive() && array.get(0).getAsJsonPrimitive().isNumber())
            {
                final JsonArray out = new JsonArray();
                out.add(array.get(0).getAsInt() + by.getX());
                out.add(array.get(1).getAsInt() + by.getY());
                out.add(array.get(2).getAsInt() + by.getZ());
                return out;
            }
            final JsonArray out = new JsonArray();
            array.forEach(e -> out.add(shifted(e, by)));
            return out;
        }
        if (element.isJsonObject())
        {
            final JsonObject out = new JsonObject();
            element.getAsJsonObject().entrySet().forEach(e -> out.add(e.getKey(), shifted(e.getValue(), by)));
            return out;
        }
        return element.deepCopy();
    }

    /**
     * The trapdoor of the Noyau as Le Piège's file has it, moved up over Les Portes: an enemy standing on the Noyau
     * falls once the lever is pulled from its console; the puller, on the console's gallery, stays up.
     */
    @GameTest(template = "empty", batch = "arene_piege_noyau", timeoutTicks = 400)
    public static void noyauTrapdoorOpensUnderTheCore(final GameTestHelper helper)
    {
        final ArenaDefinition piege = Arenas.get("piege");
        helper.assertTrue(piege != null, "arène piege non chargée");
        final ArenaLayout real = ArenaLayouts.get(piege);
        final JsonObject entry = real.gimmick().objects("pieges").stream().filter(o -> o.get("id").getAsString().equals("trappe_noyau")).findFirst()
          .orElseThrow(() -> new GameTestAssertException("trappe_noyau absente du fichier"));
        final BlockPos coreReal = real.objectives().stream().filter(o -> o.id().equals("noyau")).findFirst()
          .orElseThrow(() -> new GameTestAssertException("noyau absent du fichier")).positions().get(0);
        final BlockPos by = BASE.subtract(coreReal);
        final JsonArray traps = new JsonArray();
        traps.add(shifted(entry, by));

        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final JsonObject floorJson = entry.getAsJsonObject("plancher");
        final BlockPos floorFrom = new BlockPos(floorJson.getAsJsonArray("de").get(0).getAsInt(), floorJson.getAsJsonArray("de").get(1).getAsInt(),
          floorJson.getAsJsonArray("de").get(2).getAsInt()).offset(by);
        final BlockPos floorTo = new BlockPos(floorJson.getAsJsonArray("a").get(0).getAsInt(), floorJson.getAsJsonArray("a").get(1).getAsInt(),
          floorJson.getAsJsonArray("a").get(2).getAsInt()).offset(by);
        final ServerLevel level = setUp(helper, arena, traps, List.of(), floorFrom, floorTo);
        final ArenaTraps.Trap trap = ArenaTraps.traps(ArenaLayouts.get(arena)).get(0);
        final BoundingBox floor = trap.floor();
        helper.assertTrue(floor != null && floor.isInside(BASE.below()), "le Noyau déplacé n'est plus sur la trappe");
        final BlockPos console = trap.consoles().get(0);
        helper.runAfterDelay(JOINED, () -> {
            // the console stands beside the trapdoor's edge: the puller on a side of it out of the floor
            BlockPos stand = null;
            for (final Direction side : Direction.Plane.HORIZONTAL)
            {
                final BlockPos at = console.relative(side);
                if (!floor.isInside(at.below()) && level.getBlockState(at).isAir())
                {
                    stand = at;
                    break;
                }
            }
            helper.assertTrue(stand != null, "nulle part où se tenir devant la console " + console);
            final BlockPos standing = stand;
            standAt(puller, level, standing);
            standAt(enemy, level, BASE);
            final ArenaTraps.Pull pull = PiegeGimmick.INSTANCE.pull(puller, console);
            helper.assertTrue(pull == ArenaTraps.Pull.FIRED, "levier de la trappe refusé : " + pull);
            helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2, () -> {
                helper.assertTrue(level.getBlockState(BASE.below()).isAir(), "le plancher sous le Noyau ne s'ouvre pas");
                helper.assertFalse(level.getBlockState(standing.below()).isAir(), "le tireur perd son appui avec la trappe : " + standing.below());
                helper.assertTrue(level.getBlockState(console).getBlock() instanceof ArenaConsoleBlock, "la console de la trappe a disparu");
                // A fake player does not fall by itself (its moves come from a client): the fall is played by hand. That
                // nothing stops it before mortSous in the real arena is checked by layoutIsValid.
                enemy.teleportTo(enemy.getX(), arena.deathBelow() - 5, enemy.getZ());
                helper.runAfterDelay(2, () -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(enemy.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(enemy), "l'ennemi tombé du Noyau n'est pas mort");
                    helper.assertTrue(puller.getUUID().equals(kill.killer()), "chute du Noyau créditée à " + kill.killer() + " au lieu du tireur");
                    done(helper, level, floorFrom.offset(0, -6, 0), floorTo.offset(0, 4, 0), puller, enemy);
                    for (final BlockPos pos : List.of(console, console.below(), standing.below()))
                    {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    helper.succeed();
                });
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The presses (retours 1, point 4)

    private static final int FULL = 20;

    /** A 2×2 press whose head's footprint starts at {@code feet} (where the feet stand), its underside 3 blocks above them. */
    private static JsonObject pressJson(final String id, final BlockPos feet, final int offset)
    {
        return JsonParser.parseString("""
          { "id": "%s", "couloir": "essai", "de": [%d, %d, %d], "a": [%d, %d, %d], "repos": %d, "bas": %d, "decalage": %d }
          """.formatted(id, feet.getX(), feet.getY() + 3, feet.getZ(), feet.getX() + 1, feet.getY() + 3, feet.getZ() + 1, feet.getY() + 3, feet.getY(),
          offset)).getAsJsonObject();
    }

    /** Les Portes with a Piège layout: a trap of this type (its volume around BASE) and these presses. */
    private static ServerLevel setUpPresses(final GameTestHelper helper, final ArenaDefinition arena, final String trapType, final JsonObject... presses)
    {
        // nothing left of a test that failed before its clean-up (same presses: their states would be kept)
        PiegePresses.INSTANCE.resetForTest(ArenaImporter.level(helper.getLevel().getServer(), arena));
        final JsonArray traps = new JsonArray();
        traps.add(trapJson(trapType));
        final JsonArray list = new JsonArray();
        for (final JsonObject press : presses)
        {
            list.add(press);
        }
        return setUp(helper, arena, traps, List.of(), BASE.offset(-4, -1, -2), BASE.offset(4, -1, 6), list);
    }

    /** The presses ticked as Le Piège's gimmick does, every server tick while {@code on} holds. */
    private static AtomicBoolean drivePresses(final GameTestHelper helper, final ServerLevel level, final ArenaDefinition arena)
    {
        final AtomicBoolean on = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (on.get())
            {
                PiegePresses.INSTANCE.tick(level, ArenaLayouts.get(arena), ArenaTargets.fighters(level, arena), false);
            }
        });
        return on;
    }

    private static boolean head(final ServerLevel level, final BlockPos pos)
    {
        return level.getBlockState(pos).is(PiegePresses.INSTANCE.headBlock());
    }

    /**
     * A fighter under a press when its head comes down dies, and the enemy who hit him 2 s before gets the kill; a
     * teammate beside the head's footprint is untouched.
     */
    @GameTest(template = "empty", batch = "arene_piege_presse_mort", timeoutTicks = 400)
    public static void aPlayerCrushedUnderAPressDies(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        final ArenaDefinition arena = open(helper);
        final ServerPlayer victim = fighter(helper, 1);
        final ServerPlayer beside = fighter(helper, 1);
        final ServerPlayer hitter = fighter(helper, 2);
        final ServerLevel level = setUpPresses(helper, arena, "ressort", pressJson("p1", BASE, 0));
        final AtomicBoolean on = drivePresses(helper, level, arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(victim, level, BASE);
            standAt(beside, level, BASE.offset(3, 0, 0));
            standAt(hitter, level, BASE.offset(-3, 0, 5));
            victim.invulnerableTime = 0;
            victim.hurt(level.damageSources().playerAttack(hitter), 1);
            helper.assertTrue(victim.getHealth() < FULL, "le coup du frappeur n'a pas porté : " + victim.getHealth());
            helper.runAfterDelay(40, () -> {
                standAt(victim, level, BASE);
                on.set(true);
                helper.runAfterDelay(PiegePresses.Cycle.STRIKE + 4, () -> {
                    on.set(false);
                    helper.assertTrue(ArenaDeath.isDead(victim), "le joueur sous la presse n'est pas mort");
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                    helper.assertTrue(kill != null && hitter.getUUID().equals(kill.killer()),
                      "mort sous la presse créditée à " + (kill == null ? null : kill.killer()) + " au lieu du dernier frappeur");
                    helper.assertFalse(ArenaDeath.isDead(beside), "le coéquipier à côté de la presse est mort");
                    helper.assertTrue(beside.getHealth() == FULL, "le coéquipier à côté de la presse blessé : " + beside.getHealth());
                    helper.assertTrue(PiegePresses.INSTANCE.laidForTest("p1") == PiegePresses.Cycle.LAYERS,
                      "la tête n'est pas descendue jusqu'au sol : " + PiegePresses.INSTANCE.laidForTest("p1"));
                    helper.assertTrue(head(level, BASE), "pas de tête de presse au niveau des pieds en " + BASE);
                    done(helper, level, victim, beside, hitter);
                    helper.succeed();
                });
            });
        });
    }

    /**
     * Neither the sheltered nor the dead are crushed: the head stops above a player immune to traps (the Noyau's side),
     * and comes down to the floor through a dead one without killing him again.
     */
    @GameTest(template = "empty", batch = "arene_piege_presse_epargnes", timeoutTicks = 400)
    public static void aPressSparesTheShelteredAndTheDead(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer sheltered = fighter(helper, 1);
        final ServerPlayer dead = fighter(helper, 2);
        final BlockPos second = BASE.offset(-3, 0, 0);
        final ServerLevel level = setUpPresses(helper, arena, "ressort", pressJson("p1", BASE, 0), pressJson("p2", second, 0));
        final AtomicBoolean on = drivePresses(helper, level, arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(sheltered, level, BASE);
            ArenaTraps.grantTrapImmunity(sheltered, 200);
            standAt(dead, level, second);
            dead.invulnerableTime = 0;
            dead.hurt(PiegePresses.damage(level, null), PiegePresses.CRUSH);
            helper.assertTrue(ArenaDeath.isDead(dead), "le joueur à tuer d'avance n'est pas mort");
            final ArenaKillCredit.Kill first = ArenaKillCredit.lastKill(dead.getUUID());
            dead.teleportTo(level, second.getX() + 0.5, second.getY(), second.getZ() + 0.5, 0, 0);
            on.set(true);
            helper.runAfterDelay(PiegePresses.Cycle.STRIKE + 4, () -> {
                on.set(false);
                helper.assertFalse(ArenaDeath.isDead(sheltered), "le joueur immunisé est mort sous la presse");
                helper.assertTrue(sheltered.getHealth() == FULL, "le joueur immunisé blessé : " + sheltered.getHealth());
                helper.assertTrue(PiegePresses.INSTANCE.laidForTest("p1") == 1,
                  "la tête ne s'est pas arrêtée au-dessus du joueur immunisé : " + PiegePresses.INSTANCE.laidForTest("p1") + " couche(s)");
                helper.assertTrue(PiegePresses.INSTANCE.laidForTest("p2") == PiegePresses.Cycle.LAYERS,
                  "un mort arrête la presse : " + PiegePresses.INSTANCE.laidForTest("p2") + " couche(s)");
                helper.assertTrue(java.util.Objects.equals(first, ArenaKillCredit.lastKill(dead.getUUID())), "le mort a été tué une seconde fois");
                done(helper, level, sheltered, dead);
                helper.succeed();
            });
        });
    }

    /**
     * A blow fired with a spared player (the Noyau's Surcharge) stops above him: no block meets his body, he is
     * not hurt nor smothered 40 ticks on; the enemy in the same column dies all the same.
     */
    @GameTest(template = "empty", batch = "arene_piege_presse_arret", timeoutTicks = 400)
    public static void aPressStopsAboveASparedPlayer(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer spared = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUpPresses(helper, arena, "marteaux", pressJson("p1", BASE, 0));
        PiegePresses.INSTANCE.setCycleForTest(false);
        final AtomicBoolean on = drivePresses(helper, level, arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(spared, level, BASE);
            standAt(enemy, level, BASE.offset(1, 0, 1));
            on.set(true);
            final ArenaTraps.Trap trap = ArenaTraps.traps(ArenaLayouts.get(arena)).get(0);
            PiegePresses.INSTANCE.slam(level, arena, trap, null, new ArenaTraps.FireOptions(Set.of(spared.getUUID()), null, null, false));
            helper.runAfterDelay(PiegePresses.Cycle.STRIKE - PiegePresses.Cycle.WARN + 4, () -> {
                helper.assertTrue(ArenaDeath.isDead(enemy), "l'ennemi dans la colonne du joueur épargné n'est pas mort");
                helper.assertTrue(PiegePresses.INSTANCE.laidForTest("p1") == 1,
                  "la tête ne s'est pas arrêtée au-dessus du joueur épargné : " + PiegePresses.INSTANCE.laidForTest("p1") + " couche(s)");
                for (final BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(1, 2, 1)))
                {
                    if (head(level, pos) && AABB.unitCubeFromLowerCorner(Vec3.atLowerCornerOf(pos)).intersects(spared.getBoundingBox()))
                    {
                        throw new GameTestAssertException("un bloc de la presse dans le corps du joueur épargné : " + pos);
                    }
                }
                helper.runAfterDelay(40, () -> {
                    on.set(false);
                    helper.assertFalse(ArenaDeath.isDead(spared), "le joueur épargné est mort");
                    helper.assertTrue(spared.getHealth() == FULL, "le joueur épargné blessé (étouffé ?) : " + spared.getHealth());
                    done(helper, level, spared, enemy);
                    helper.succeed();
                });
            });
        });
    }

    /** The arena closes in the middle of a blow: every block a head laid is air again. */
    @GameTest(template = "empty", batch = "arene_piege_presse_rendu", timeoutTicks = 300)
    public static void pressBlocksAreGivenBackOnClose(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerLevel level = setUpPresses(helper, arena, "ressort", pressJson("p1", BASE, 0));
        // no player here to keep the chunk loaded: a head is only laid in a loaded chunk
        final int chunkX = BASE.getX() >> 4;
        final int chunkZ = BASE.getZ() >> 4;
        level.setChunkForced(chunkX, chunkZ, true);
        final AtomicBoolean on = drivePresses(helper, level, arena);
        helper.runAfterDelay(2, () -> on.set(true));
        helper.runAfterDelay(PiegePresses.Cycle.STRIKE + 1, () -> {
            on.set(false);
            final int laid = PiegePresses.INSTANCE.laidForTest("p1");
            helper.assertTrue(laid >= 1 && laid < PiegePresses.Cycle.LAYERS, "pas en pleine descente : " + laid + " couche(s)");
            helper.assertTrue(head(level, BASE.offset(0, 2, 0)), "pas de tête posée sous le repos");
            PiegeGimmick.INSTANCE.onClose(level, arena, ArenaLayouts.get(arena));
            for (final BlockPos pos : BlockPos.betweenClosed(BASE, BASE.offset(1, 2, 1)))
            {
                helper.assertTrue(level.getBlockState(pos).isAir(), "un bloc de presse reste après la fermeture en " + pos + " : " + level.getBlockState(pos));
            }
            done(helper, level);
            level.setChunkForced(chunkX, chunkZ, false);
            helper.succeed();
        });
    }

    /** The hammers' console brings the corridor's press down at once (its signal first): the enemy under it dies, credited to the puller. */
    @GameTest(template = "empty", batch = "arene_piege_presse_console", timeoutTicks = 400)
    public static void theHammerConsoleSlamsTheCorridor(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUpPresses(helper, arena, "marteaux", pressJson("p1", BASE, 0));
        PiegePresses.INSTANCE.setCycleForTest(false);
        final AtomicBoolean on = drivePresses(helper, level, arena);
        on.set(true);
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, CONSOLE.offset(0, 0, 1));
            standAt(enemy, level, BASE);
            final ArenaTraps.Pull pull = PiegeGimmick.INSTANCE.pull(puller, CONSOLE);
            helper.assertTrue(pull == ArenaTraps.Pull.FIRED, "levier des marteaux refusé : " + pull);
            helper.runAfterDelay(Math.max(1, Config.ARENA_TRAP_SIGNAL_TICKS.get() / 2), () -> {
                helper.assertFalse(ArenaDeath.isDead(enemy), "l'ennemi meurt pendant le signal");
                helper.assertTrue(PiegePresses.INSTANCE.laidForTest("p1") == 0, "la presse tombe pendant le signal");
                helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() / 2 + PiegePresses.Cycle.STRIKE - PiegePresses.Cycle.WARN + 6, () -> {
                    on.set(false);
                    helper.assertTrue(ArenaDeath.isDead(enemy), "l'ennemi sous la presse n'est pas mort après le levier");
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(enemy.getUUID());
                    helper.assertTrue(kill != null && puller.getUUID().equals(kill.killer()),
                      "coup de console crédité à " + (kill == null ? null : kill.killer()) + " au lieu du tireur");
                    helper.assertFalse(ArenaDeath.isDead(puller), "le tireur est mort");
                    done(helper, level, puller, enemy);
                    helper.succeed();
                });
            });
        });
    }
}
