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
import fr.kodistan.interregne.arena.ArenaHud;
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
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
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
import net.minecraft.server.level.TicketType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.open;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Le Piège (mod/docs/arenes-gameplay.md, 4.4, and mod/docs/arenes-retours-1): the arena as placed (the verifier, no
 * command block left, the Noyau on its trapdoor), the presses, the Surge (short recharges, traps that fire by themselves,
 * arcs, belts and motors) and the Noyau's Overload. The mechanics run on a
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
        return core(at, 3);
    }

    private static ArenaLayout.Objective core(final BlockPos at, final int radius)
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", "noyau");
        options.addProperty("type", "zone");
        options.addProperty("rayon", radius);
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
        return setUp(helper, arena, traps, objectives, floorFrom, floorTo, presses, null);
    }

    /** As above, with these more fields in the gimmick ({@code moteurs}, {@code dallesArc}) when not null. */
    private static ServerLevel setUp(final GameTestHelper helper, final ArenaDefinition arena, final JsonArray traps,
      final List<ArenaLayout.Objective> objectives, final BlockPos floorFrom, final BlockPos floorTo, final JsonArray presses, final JsonObject extra)
    {
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        final JsonObject gimmick = new JsonObject();
        gimmick.addProperty("type", "piege");
        gimmick.add("pieges", traps);
        if (presses != null)
        {
            gimmick.add("presses", presses);
        }
        if (extra != null)
        {
            extra.entrySet().forEach(e -> gimmick.add(e.getKey(), e.getValue()));
        }
        ArenaLayouts.override(ARENA, new ArenaLayout(List.of(), List.of(), List.of(), new ArenaLayout.Gimmick("piege", gimmick), objectives, List.of()));
        holdChunks(level, true);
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

    /**
     * The chunks around BASE kept loaded, or let go. The test players never acknowledge a teleport, so their chunk ticket
     * stays at the arena spawn and the chunks here came and went: collisions (which never load a chunk) then let the
     * simulated fall go through a floor that getBlockState still saw. noyauOverloadKeepsTheCapturerUp failed 1 time in 3
     * that way, its capturer falling through the platform and put back on it by the rescue, again and again.
     */
    private static void holdChunks(final ServerLevel level, final boolean hold)
    {
        for (int cx = (BASE.getX() - 16) >> 4; cx <= (BASE.getX() + 16) >> 4; cx++)
        {
            for (int cz = (BASE.getZ() - 16) >> 4; cz <= (BASE.getZ() + 16) >> 4; cz++)
            {
                final ChunkPos chunk = new ChunkPos(cx, cz);
                if (hold)
                {
                    level.getChunkSource().addRegionTicket(TicketType.FORCED, chunk, 2, chunk);
                }
                else
                {
                    level.getChunkSource().removeRegionTicket(TicketType.FORCED, chunk, 2, chunk);
                }
            }
        }
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final BlockPos pos)
    {
        if (level.getBlockState(pos.below()).isAir())
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        // what a real client's teleport acknowledgement does: its chunk ticket follows it (see holdChunks)
        level.getChunkSource().move(player);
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
        holdChunks(level, false);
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
            // the consoles alone: no trap fired by the Surge itself
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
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
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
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

    // ---------------------------------------------------------------------------------------------------------------
    // The Noyau's Overload (retours 1, point 5)

    /** A trap of this type over the box {@code from}..{@code to}, its console at {@code console}, a floor when given. */
    private static JsonObject trapJson(final String id, final String type, final BlockPos console, final BlockPos from, final BlockPos to,
      final BlockPos floorFrom, final BlockPos floorTo)
    {
        final JsonObject trap = JsonParser.parseString("""
          { "id": "%s", "type": "%s", "consoles": [[%d, %d, %d]], "volume": { "de": [%d, %d, %d], "a": [%d, %d, %d] } }
          """.formatted(id, type, console.getX(), console.getY(), console.getZ(), from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(),
          to.getZ())).getAsJsonObject();
        if (floorFrom != null)
        {
            trap.add("plancher", JsonParser.parseString("""
              { "de": [%d, %d, %d], "a": [%d, %d, %d] }
              """.formatted(floorFrom.getX(), floorFrom.getY(), floorFrom.getZ(), floorTo.getX(), floorTo.getY(), floorTo.getZ())));
        }
        return trap;
    }

    /** The six traps of the lab, one of each kind (two volleys of darts), side by side along x from BASE - 10. */
    private static final String[] SIX = {"trappe", "marteaux", "gaz", "flechettes", "ressort", "flechettes"};

    private static BlockPos sixCentre(final int i)
    {
        return BASE.offset(-10 + 4 * i, 0, 0);
    }

    private static JsonArray sixTraps()
    {
        final JsonArray traps = new JsonArray();
        for (int i = 0; i < SIX.length; i++)
        {
            final BlockPos c = sixCentre(i);
            final boolean floor = SIX[i].equals("trappe");
            traps.add(trapJson("t" + i, SIX[i], c.offset(0, 0, 4), c.offset(-1, -1, -1), c.offset(1, 2, 1), floor ? c.offset(-1, -1, -1) : null,
              floor ? c.offset(1, -1, 1) : null));
        }
        return traps;
    }

    /** The fake players do not fall by themselves: each tick while {@code on}, these move down unless something holds them. */
    private static AtomicBoolean gravity(final GameTestHelper helper, final int lowest, final StringBuilder trace, final ServerPlayer... players)
    {
        final AtomicBoolean on = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (!on.get())
            {
                return;
            }
            final ServerPlayer first = players[0];
            final double before = first.getY();
            for (final ServerPlayer player : players)
            {
                if (player.getY() > lowest && !ArenaDeath.isDead(player))
                {
                    player.move(MoverType.SELF, new Vec3(0, -0.6, 0));
                }
            }
            if (trace.length() < 6000)
            {
                trace.append(String.format(java.util.Locale.ROOT, " [%d %.2f>%.2f %.2f,%.2f%s%s%s%s]", first.server.getTickCount(), before, first.getY(),
                  first.getX(), first.getZ(),
                  first.level().getBlockState(BlockPos.containing(first.getX(), first.getY() - 0.5, first.getZ())).isAir() ? " vide" : "",
                  ArenaDeath.isDead(first) ? " mort" : "", PiegeGimmick.INSTANCE.surging() ? " S" : "", first.isSpectator() ? " spec" : ""));
            }
        });
        return on;
    }

    /**
     * The proof the brief asks for: the Noyau taken on its trapdoor, the floor opens but for the capture circle. The
     * capturer, in the circle, stays up for 40 ticks; the enemy 3 blocks off falls through; the capturer's teammate on
     * the other side falls too, and is put back on the platform.
     */
    @GameTest(template = "empty", batch = "arene_piege_surcharge_plateforme", timeoutTicks = 400)
    public static void noyauOverloadKeepsTheCapturerUp(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        ArenaObjectives.manualForTest(true);
        final ServerPlayer capturer = fighter(helper, 1);
        final ServerPlayer ally = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final BlockPos floorFrom = BASE.offset(-4, -1, -4);
        final BlockPos floorTo = BASE.offset(4, -1, 4);
        final JsonArray traps = new JsonArray();
        traps.add(trapJson("trappe_noyau", "trappe", BASE.offset(6, 0, 0), floorFrom, BASE.offset(4, 2, 4), floorFrom, floorTo));
        final ServerLevel level = setUp(helper, arena, traps, List.of(core(BASE, 2)), floorFrom, floorTo);
        ArenaObjectives.resetForTest(level);
        final StringBuilder trace = new StringBuilder();
        final AtomicBoolean falling = gravity(helper, BASE.getY() - 4, trace, capturer, ally, enemy);
        helper.runAfterDelay(JOINED, () -> {
            standAt(capturer, level, BASE);
            standAt(ally, level, BASE.offset(-3, 0, 0));
            standAt(enemy, level, BASE.offset(3, 0, 0));
            final double capturerY = capturer.getY();
            helper.assertTrue(ArenaObjectives.trigger(level, arena, "noyau", capturer), "le Noyau du fichier n'existe pas");
            helper.assertTrue(ArenaTraps.trapImmune(capturer), "le capteur n'est pas insensible aux pièges");
            helper.assertTrue(ArenaTraps.trapImmune(ally), "le coéquipier hors du cercle n'est pas insensible aux pièges");
            helper.assertFalse(ArenaTraps.trapImmune(enemy), "l'ennemi est insensible aux pièges");
            helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2, () -> {
                trace.append(String.format(java.util.Locale.ROOT, "départ [%.2f %.2f %.2f]", capturer.getX(), capturer.getY(), capturer.getZ()));
                helper.assertFalse(level.getBlockState(BASE.below()).isAir(), "la plateforme sous le cercle s'est ouverte");
                helper.assertTrue(level.getBlockState(BASE.offset(3, -1, 0)).isAir(), "la trappe ne s'ouvre pas sous l'ennemi");
                helper.assertTrue(level.getBlockState(BASE.offset(-3, -1, 0)).isAir(), "la trappe ne s'ouvre pas hors du cercle côté allié");
                falling.set(true);
                helper.runAfterDelay(40, () -> {
                    falling.set(false);
                    helper.assertTrue(Math.abs(capturer.getY() - capturerY) < 0.1, "le capteur est tombé : Y " + capturer.getY() + " au lieu de " + capturerY + " ; " + trace);
                    helper.assertTrue(enemy.getY() < BASE.getY() - 1, "l'ennemi ne tombe pas : Y " + enemy.getY());
                    final double dx = ally.getX() - (BASE.getX() + 0.5);
                    final double dz = ally.getZ() - (BASE.getZ() + 0.5);
                    helper.assertTrue(Math.abs(ally.getY() - BASE.getY()) < 0.1 && dx * dx + dz * dz <= 2.5 * 2.5,
                      "le coéquipier tombé n'est pas replacé sur la plateforme : " + ally.position());
                    helper.assertFalse(ArenaDeath.isDead(capturer) || ArenaDeath.isDead(ally), "un joueur du camp du capteur est mort");
                    done(helper, level, BASE.offset(-6, -8, -6), BASE.offset(7, 4, 7), capturer, ally, enemy);
                    helper.succeed();
                });
            });
        });
    }

    /**
     * The Overload fires all six traps at once, one already running (pulled by an enemy) started again: the enemy in the
     * darts takes them, the capturer standing in the same darts does not.
     */
    @GameTest(template = "empty", batch = "arene_piege_surcharge_tous", timeoutTicks = 400)
    public static void overloadFiresEveryTrapAtTheEnemy(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer capturer = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, sixTraps(), List.of(), BASE.offset(-12, -1, -2), BASE.offset(12, -1, 5));
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final List<ArenaTraps.Trap> traps = ArenaTraps.traps(layout);
        helper.assertTrue(traps.size() == 6, "pas 6 pièges : " + traps.size());
        helper.runAfterDelay(JOINED, () -> {
            final BlockPos darts = sixCentre(3);
            standAt(capturer, level, darts.offset(0, 0, -1));
            standAt(enemy, level, darts.offset(0, 0, 1));
            final ArenaTraps.Trap busy = ArenaTraps.trap(layout, "t5");
            helper.assertTrue(ArenaTraps.fire(level, arena, busy, enemy, true) == ArenaTraps.Pull.FIRED, "le piège déjà en cours ne part pas");
            PiegeGimmick.overload(level, arena, layout, core(BASE.offset(0, 0, 8), 2), Vec3.atBottomCenterOf(BASE.offset(0, 0, 8)), List.of(capturer));
            for (final ArenaTraps.Trap trap : traps)
            {
                helper.assertTrue(ArenaTraps.running(arena, trap), "la surcharge ne tire pas " + trap.id() + " (" + trap.type().id + ")");
            }
            helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2, () -> {
                helper.assertTrue(enemy.getHealth() < FULL || ArenaDeath.isDead(enemy), "l'ennemi dans les fléchettes n'est pas touché : " + enemy.getHealth());
                helper.assertTrue(capturer.getHealth() == FULL, "le capteur est touché par sa propre surcharge : " + capturer.getHealth());
                done(helper, level, BASE.offset(-12, -1, -2), BASE.offset(12, 3, 6), capturer, enemy);
                helper.succeed();
            });
        });
    }

    /**
     * The capturer's side is immune to the traps for 15 s: darts pulled by an enemy 10 s after the Overload spare the
     * capturer and his teammate (outside the circle); 16 s after, they hit both.
     */
    @GameTest(template = "empty", batch = "arene_piege_surcharge_immunite", timeoutTicks = 700)
    public static void overloadImmunityLastsFifteenSeconds(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer capturer = fighter(helper, 1);
        final ServerPlayer ally = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, "flechettes", List.of());
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final ArenaTraps.Trap trap = ArenaTraps.traps(layout).get(0);
        final int signal = Config.ARENA_TRAP_SIGNAL_TICKS.get();
        final int immunity = Config.ARENA_PIEGE_OVERLOAD_IMMUNITY_SECONDS.get() * 20;
        helper.assertTrue(immunity == 300, "immunité réglée à " + immunity + " ticks au lieu de 15 s : l'essai ne la mesure pas");
        helper.runAfterDelay(JOINED, () -> {
            standAt(capturer, level, BASE);
            standAt(ally, level, BASE.offset(2, 0, 0));
            standAt(enemy, level, CONSOLE.offset(0, 0, 1));
            PiegeGimmick.overload(level, arena, layout, core(BASE.offset(-2, 0, 0), 1), Vec3.atBottomCenterOf(BASE.offset(-2, 0, 0)), List.of(capturer));
            helper.runAfterDelay(200, () -> {
                capturer.setHealth(FULL);
                ally.setHealth(FULL);
                final ArenaTraps.Pull pull = ArenaTraps.fire(level, arena, trap, enemy, true);
                helper.assertTrue(pull == ArenaTraps.Pull.FIRED, "tir ennemi à 10 s refusé : " + pull);
            });
            helper.runAfterDelay(200 + signal + 2, () -> {
                helper.assertTrue(capturer.getHealth() == FULL, "le capteur touché 10 s après la surcharge : " + capturer.getHealth());
                helper.assertTrue(ally.getHealth() == FULL, "le coéquipier touché 10 s après la surcharge : " + ally.getHealth());
            });
            helper.runAfterDelay(320, () -> {
                capturer.setHealth(FULL);
                ally.setHealth(FULL);
                final ArenaTraps.Pull pull = ArenaTraps.fire(level, arena, trap, enemy, true);
                helper.assertTrue(pull == ArenaTraps.Pull.FIRED, "tir ennemi à 16 s refusé : " + pull);
            });
            helper.runAfterDelay(320 + signal + 2, () -> {
                helper.assertTrue(capturer.getHealth() < FULL, "le capteur encore insensible 16 s après la surcharge");
                helper.assertTrue(ally.getHealth() < FULL, "le coéquipier encore insensible 16 s après la surcharge");
                done(helper, level, capturer, ally, enemy);
                helper.succeed();
            });
        });
    }

    /**
     * The Overload's immunity holds against the trapdoor too, when nobody of one's side fired it (the Surge by itself, an
     * enemy's console): the immune player is put back on its edge, the other falls, and who walks below is left there.
     */
    @GameTest(template = "empty", batch = "arene_piege_trappe_immunite", timeoutTicks = 400)
    public static void anImmunePlayerDoesNotDieInTheSurgesTrapdoor(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer immune = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerPlayer under = fighter(helper, 3);
        final BlockPos floorFrom = BASE.offset(-2, -1, -2);
        final BlockPos floorTo = BASE.offset(2, -1, 2);
        final JsonArray traps = new JsonArray();
        traps.add(trapJson("trappe_noyau", "trappe", BASE.offset(6, 0, 0), floorFrom, BASE.offset(2, 2, 2), floorFrom, floorTo));
        final ServerLevel level = setUp(helper, arena, traps, List.of(), BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4));
        final BlockPos below = BASE.offset(0, -6, 2);
        final StringBuilder trace = new StringBuilder();
        final AtomicBoolean falling = gravity(helper, BASE.getY() - 4, trace, immune, enemy);
        helper.runAfterDelay(JOINED, () -> {
            standAt(immune, level, BASE);
            standAt(enemy, level, BASE.offset(1, 0, 0));
            standAt(under, level, below);
            ArenaTraps.grantTrapImmunity(immune, 300);
            ArenaTraps.grantTrapImmunity(under, 300);
            final ArenaTraps.Trap trap = ArenaTraps.traps(ArenaLayouts.get(arena)).get(0);
            helper.assertTrue(ArenaTraps.fire(level, arena, trap, null, true) == ArenaTraps.Pull.FIRED, "la trappe ne part pas");
            helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2, () -> {
                helper.assertTrue(level.getBlockState(BASE.below()).isAir(), "la trappe ne s'ouvre pas");
                falling.set(true);
                helper.runAfterDelay(20, () -> {
                    falling.set(false);
                    helper.assertTrue(Math.abs(immune.getY() - BASE.getY()) < 0.1 && !trap.floor().isInside(immune.blockPosition().below()),
                      "l'immunisé n'est pas replacé au bord de la trappe : " + immune.position() + " ; " + trace);
                    helper.assertTrue(enemy.getY() < BASE.getY() - 1, "l'ennemi ne tombe pas : Y " + enemy.getY());
                    helper.assertTrue(under.blockPosition().equals(below), "celui qui marchait dessous est déplacé : " + under.position());
                    done(helper, level, BASE.offset(-6, -8, -6), BASE.offset(7, 4, 7), immune, enemy, under);
                    helper.succeed();
                });
            });
        });
    }

    /** Still going through the floor when it comes back: the immune is put back on the edge, not left in it or under it. */
    @GameTest(template = "empty", batch = "arene_piege_trappe_fermeture", timeoutTicks = 400)
    public static void anImmunePlayerInTheClosingTrapdoorIsCaught(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer immune = fighter(helper, 1);
        final BlockPos floorFrom = BASE.offset(-2, -1, -2);
        final BlockPos floorTo = BASE.offset(2, -1, 2);
        final JsonArray traps = new JsonArray();
        traps.add(trapJson("trappe_noyau", "trappe", BASE.offset(6, 0, 0), floorFrom, BASE.offset(2, 2, 2), floorFrom, floorTo));
        final ServerLevel level = setUp(helper, arena, traps, List.of(), BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4));
        helper.runAfterDelay(JOINED, () -> {
            standAt(immune, level, BASE);
            ArenaTraps.grantTrapImmunity(immune, 300);
            final ArenaTraps.Trap trap = ArenaTraps.traps(ArenaLayouts.get(arena)).get(0);
            helper.assertTrue(ArenaTraps.fire(level, arena, trap, null, true) == ArenaTraps.Pull.FIRED, "la trappe ne part pas");
            final int ouverte = Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2;
            helper.runAfterDelay(ouverte, () -> {
                helper.assertTrue(level.getBlockState(BASE.below()).isAir(), "la trappe ne s'ouvre pas");
                immune.teleportTo(immune.getX(), BASE.getY() - 0.6, immune.getZ());
            });
            helper.runAfterDelay(ouverte + trap.effectTicks() - 10L, () -> helper.assertTrue(immune.getY() < BASE.getY(),
              "replacé avant la fermeture : le test ne prouve rien"));
            helper.runAfterDelay(ouverte + trap.effectTicks() + 5L, () -> {
                helper.assertFalse(level.getBlockState(BASE.below()).isAir(), "la trappe ne se referme pas");
                helper.assertTrue(Math.abs(immune.getY() - BASE.getY()) < 0.1 && !trap.floor().isInside(immune.blockPosition().below()),
                  "l'immunisé n'est pas replacé au bord : " + immune.position());
                done(helper, level, BASE.offset(-6, -8, -6), BASE.offset(7, 4, 7), immune);
                helper.succeed();
            });
        });
    }

    /** While the Surge runs or is announced, the Noyau of the trapdoor calls nobody; the two others still do. */
    @GameTest(template = "empty", batch = "arene_piege_menace")
    public static void onlyTheTrapdoorsCoreIsDeadlyInASurge(final GameTestHelper helper)
    {
        final ArenaLayout real = ArenaLayouts.get(Arenas.get("piege"));
        final List<BlockPos> cores = real.objectives().stream().filter(o -> o.id().equals("noyau")).findFirst()
          .orElseThrow(() -> new GameTestAssertException("noyau absent du fichier")).positions();
        for (final ArenaEventClock.Phase phase : List.of(ArenaEventClock.Phase.WARNING, ArenaEventClock.Phase.ACTIVE))
        {
            final ArenaEventClock.Status surge = new ArenaEventClock.Status(PiegeGimmick.SURGE, phase, 50, 100);
            for (int i = 0; i < cores.size(); i++)
            {
                helper.assertTrue(PiegeGimmick.INSTANCE.menaces(real, surge, cores.get(i)) == (i == 0), phase + " : Noyau " + i + " mal jugé");
            }
        }
        helper.assertFalse(PiegeGimmick.INSTANCE.menaces(real, ArenaEventClock.Status.REST, cores.get(0)), "Noyau dit mortel au repos");
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge (retours 1, point 6)

    /** The Surge ticked as Le Piège's gimmick does, every server tick while {@code on} holds. */
    private static AtomicBoolean driveGimmick(final GameTestHelper helper, final ServerLevel level, final ArenaDefinition arena)
    {
        final AtomicBoolean on = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (on.get())
            {
                PiegeGimmick.INSTANCE.tick(level, arena, ArenaLayouts.get(arena), ArenaTargets.fighters(level, arena));
            }
        });
        return on;
    }

    /** During the Surge, with no lever pulled, at least three different traps fire by themselves within 130 ticks. */
    @GameTest(template = "empty", batch = "arene_piege_surtension_auto", timeoutTicks = 400)
    public static void surgeFiresTrapsByItself(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer watcher = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, sixTraps(), List.of(), BASE.offset(-12, -1, -2), BASE.offset(12, -1, 5));
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final Set<String> fired = new HashSet<>();
        final AtomicBoolean on = driveGimmick(helper, level, arena);
        helper.onEachTick(() -> {
            if (on.get())
            {
                for (final ArenaTraps.Trap trap : ArenaTraps.traps(layout))
                {
                    if (ArenaTraps.running(arena, trap))
                    {
                        fired.add(trap.id());
                    }
                }
            }
        });
        helper.runAfterDelay(JOINED, () -> {
            standAt(watcher, level, BASE.offset(0, 0, 7));
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            on.set(true);
            helper.runAfterDelay(130, () -> {
                on.set(false);
                helper.assertTrue(fired.size() >= 3, "la surtension n'a tiré seule que " + fired.size() + " piège(s) en 130 ticks : " + fired);
                PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                done(helper, level, BASE.offset(-12, -1, -2), BASE.offset(12, 3, 7), watcher);
                helper.succeed();
            });
        });
    }

    /** A marked slab: 1 s of warning, then the arc takes 6 from whoever stands on it; a player 3 blocks away is untouched. */
    @GameTest(template = "empty", batch = "arene_piege_surtension_arc", timeoutTicks = 300)
    public static void anArcHurtsOnItsSlab(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer onSlab = fighter(helper, 1);
        final ServerPlayer away = fighter(helper, 2);
        final BlockPos slab = BASE.offset(-3, -1, 5);
        final JsonObject extra = new JsonObject();
        final JsonArray slabs = new JsonArray();
        slabs.add(JsonParser.parseString("[%d, %d, %d]".formatted(slab.getX(), slab.getY(), slab.getZ())));
        extra.add("dallesArc", slabs);
        final JsonArray traps = new JsonArray();
        traps.add(trapJson("ressort"));
        final ServerLevel level = setUp(helper, arena, traps, List.of(), BASE.offset(-4, -1, -2), BASE.offset(4, -1, 6), null, extra);
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final AtomicBoolean on = driveGimmick(helper, level, arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(onSlab, level, slab.above());
            standAt(away, level, slab.above().offset(3, 0, 0));
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            on.set(true);
            PiegeGimmick.INSTANCE.markArcForTest(level, slab);
            helper.runAfterDelay(PiegeGimmick.ARC_WARN / 2, () -> helper.assertTrue(onSlab.getHealth() == FULL, "l'arc frappe pendant le préavis"));
            helper.runAfterDelay(PiegeGimmick.ARC_WARN + 3, () -> {
                on.set(false);
                final float expected = FULL - Config.ARENA_PIEGE_ARC_DAMAGE.get();
                helper.assertTrue(Math.abs(onSlab.getHealth() - expected) < 0.01, "sur la dalle : " + onSlab.getHealth() + " PV au lieu de " + expected);
                helper.assertTrue(away.getHealth() == FULL, "le joueur à 3 blocs de la dalle est touché : " + away.getHealth());
                PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                done(helper, level, BASE.offset(-4, -1, -2), BASE.offset(4, 3, 7), onSlab, away);
                helper.succeed();
            });
        });
    }

    /** With the same presses, the Surge brings a head down twice in 130 ticks where the normal cadence does it once. */
    @GameTest(template = "empty", batch = "arene_piege_surtension_presses", timeoutTicks = 400)
    public static void surgeDoublesThePressCadence(final GameTestHelper helper)
    {
        final int base = Config.ARENA_PIEGE_PRESS_PERIOD_TICKS.get();
        helper.assertTrue(PiegePresses.Cycle.period(base, true) < PiegePresses.Cycle.period(base, false), "la période ne raccourcit pas pendant la surtension");
        final ArenaDefinition arena = open(helper);
        final ServerLevel level = setUpPresses(helper, arena, "ressort", pressJson("p1", BASE, 0));
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final int chunkX = BASE.getX() >> 4;
        final int chunkZ = BASE.getZ() >> 4;
        level.setChunkForced(chunkX, chunkZ, true);
        final AtomicInteger blows = new AtomicInteger();
        final AtomicInteger lastLaid = new AtomicInteger();
        final AtomicBoolean on = driveGimmick(helper, level, arena);
        helper.onEachTick(() -> {
            if (on.get())
            {
                final int laid = PiegePresses.INSTANCE.laidForTest("p1");
                if (laid == PiegePresses.Cycle.LAYERS && lastLaid.get() < PiegePresses.Cycle.LAYERS)
                {
                    blows.incrementAndGet();
                }
                lastLaid.set(laid);
            }
        });
        helper.runAfterDelay(2, () -> {
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            on.set(true);
            helper.runAfterDelay(130, () -> {
                on.set(false);
                helper.assertTrue(blows.get() >= 2, "pendant la surtension la presse n'a frappé que " + blows.get() + " fois en 130 ticks");
                PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                done(helper, level);
                level.setChunkForced(chunkX, chunkZ, false);
                helper.succeed();
            });
        });
    }

    private static final ResourceLocation MOTOR = ResourceLocation.fromNamespaceAndPath("create", "creative_motor");
    private static final ResourceLocation BELT = ResourceLocation.fromNamespaceAndPath("create", "belt");

    /** A Create creative motor at {@code at}, written in the layout's {@code moteurs}; null when Create is not loaded. */
    private static ServerLevel setUpMotor(final GameTestHelper helper, final ArenaDefinition arena, final BlockPos at)
    {
        final Block motor = BuiltInRegistries.BLOCK.getOptional(MOTOR).orElse(null);
        if (motor == null || motor == Blocks.AIR)
        {
            return null;
        }
        final JsonObject extra = new JsonObject();
        final JsonArray motors = new JsonArray();
        motors.add(JsonParser.parseString("[%d, %d, %d]".formatted(at.getX(), at.getY(), at.getZ())));
        extra.add("moteurs", motors);
        final JsonArray traps = new JsonArray();
        traps.add(trapJson("ressort"));
        final ServerLevel level = setUp(helper, arena, traps, List.of(), BASE.offset(-4, -1, -2), BASE.offset(4, -1, 6), null, extra);
        level.setBlock(at, motor.defaultBlockState(), Block.UPDATE_ALL);
        return level;
    }

    /**
     * The Surge runs the belts' motor at full speed ({@code ScrollValue} 256) and back to its own after; a player on a
     * belt is carried at least {@link PiegeGimmick#BELT_PUSH} a tick towards the motor.
     */
    @GameTest(template = "empty", batch = "arene_piege_surtension_tapis", timeoutTicks = 300)
    public static void surgeSpeedsTheBelts(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer rider = fighter(helper, 1);
        final BlockPos motorAt = BASE.offset(4, 0, 5);
        final ServerLevel level = setUpMotor(helper, arena, motorAt);
        if (level == null)
        {
            InterregneMod.LOGGER.warn("surgeSpeedsTheBelts : Create absent de la cible gametest, vitesse des moteurs non vérifiée");
            done(helper, ArenaImporter.level(helper.getLevel().getServer(), arena), rider);
            helper.succeed();
            return;
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        helper.runAfterDelay(JOINED, () -> {
            final Integer before = PiegeGimmick.motorSpeed(level, motorAt);
            helper.assertTrue(before != null, "le moteur de Create n'a pas de ScrollValue");
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            final Integer during = PiegeGimmick.motorSpeed(level, motorAt);
            final int rpm = Config.ARENA_PIEGE_SURGE_MOTOR_RPM.get();
            helper.assertTrue(during != null && during == (before < 0 ? -rpm : rpm), "moteur pendant la surtension à " + during + " au lieu de " + rpm);

            // a belt laid and taken away in the same tick: Create would undo a belt alone before its next tick
            final BlockPos beltAt = BASE.offset(-2, -1, 5);
            final Block beltBlock = BuiltInRegistries.BLOCK.getOptional(BELT).orElseThrow(() -> new GameTestAssertException("create:belt absent"));
            BlockState belt = beltBlock.defaultBlockState();
            if (belt.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            {
                belt = belt.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
            }
            level.setBlock(beltAt, belt, Block.UPDATE_CLIENTS);
            rider.teleportTo(level, beltAt.getX() + 0.5, beltAt.getY() + 1, beltAt.getZ() + 0.5, 0, 0);
            rider.setDeltaMovement(Vec3.ZERO);
            PiegeGimmick.INSTANCE.pushOnBelts(level, layout, List.of(rider));
            final double pushed = rider.getDeltaMovement().x;
            level.setBlock(beltAt, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            helper.assertTrue(pushed >= PiegeGimmick.BELT_PUSH - 1e-6, "le joueur sur le tapis n'est pas poussé vers le moteur : " + rider.getDeltaMovement());

            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
            final Integer after = PiegeGimmick.motorSpeed(level, motorAt);
            helper.assertTrue(before.equals(after), "moteur après la surtension à " + after + " au lieu de " + before);
            level.setBlock(motorAt, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            done(helper, level, rider);
            helper.succeed();
        });
    }

    /** The arena closes in the middle of a Surge: the motor is back at its own speed, never left at 256 in the save. */
    @GameTest(template = "empty", batch = "arene_piege_surtension_fermeture", timeoutTicks = 300)
    public static void theMotorsAreResetOnClose(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer watcher = fighter(helper, 1);
        final BlockPos motorAt = BASE.offset(4, 0, 5);
        final ServerLevel level = setUpMotor(helper, arena, motorAt);
        if (level == null)
        {
            InterregneMod.LOGGER.warn("theMotorsAreResetOnClose : Create absent de la cible gametest, vitesse des moteurs non vérifiée");
            done(helper, ArenaImporter.level(helper.getLevel().getServer(), arena), watcher);
            helper.succeed();
            return;
        }
        final ArenaLayout layout = ArenaLayouts.get(arena);
        helper.runAfterDelay(JOINED, () -> {
            final Integer before = PiegeGimmick.motorSpeed(level, motorAt);
            helper.assertTrue(before != null, "le moteur de Create n'a pas de ScrollValue");
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            helper.assertFalse(before.equals(PiegeGimmick.motorSpeed(level, motorAt)), "la surtension ne change pas la vitesse du moteur");
            PiegeGimmick.INSTANCE.onClose(level, arena, layout);
            helper.assertFalse(PiegeGimmick.INSTANCE.surging(), "la surtension continue après la fermeture");
            final Integer after = PiegeGimmick.motorSpeed(level, motorAt);
            helper.assertTrue(before.equals(after), "moteur après la fermeture à " + after + " au lieu de " + before);
            level.setBlock(motorAt, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            done(helper, level, watcher);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The Surge: everyone faster, the roof's traps (retours 2, point 5)

    /** Without the Speed a beacon left within reach by another test gives at any tick: the Surge's own is an attribute. */
    private static double speed(final ServerPlayer player)
    {
        player.removeEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED);
        return player.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
    }

    /**
     * During the Surge every fighter runs at least 25 % faster, with its « Surtension » line in the HUD; whoever dies or
     * leaves the arena loses it at once; at the Surge's end the others are back to their speed.
     */
    @GameTest(template = "empty", batch = "arene_piege_surtension_vitesse", timeoutTicks = 300)
    public static void surtensionVitesse(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer runner = fighter(helper, 1);
        final ServerPlayer dying = fighter(helper, 2);
        final ServerPlayer leaving = fighter(helper, 3);
        final ServerLevel level = setUp(helper, arena, "ressort", List.of());
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final AtomicBoolean on = driveGimmick(helper, level, arena);
        helper.runAfterDelay(JOINED, () -> {
            standAt(runner, level, BASE.offset(-3, 0, 5));
            standAt(dying, level, BASE.offset(0, 0, 5));
            standAt(leaving, level, BASE.offset(3, 0, 5));
            final double before = speed(runner);
            final double base = runner.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue();
            PiegeGimmick.INSTANCE.setAutoFireForTest(false);
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            on.set(true);
            helper.runAfterDelay(2, () -> {
                for (final ServerPlayer player : List.of(runner, dying, leaving))
                {
                    helper.assertTrue(speed(player) >= before + base * 0.25 - 1e-6,
                      "pas plus vite pendant la surtension : " + speed(player) + " (avant " + before + ", base " + base + ")");
                }
                helper.assertTrue(ArenaHud.state(runner).bonuses().stream().anyMatch(b -> PiegeGimmick.HUD_BONUS.equals(b.type())),
                  "pas de ligne « Surtension » dans le HUD");
                dying.invulnerableTime = 0;
                dying.hurt(PiegePresses.damage(level, null), PiegePresses.CRUSH);
                helper.assertTrue(ArenaDeath.isDead(dying), "le joueur à tuer n'est pas mort");
                ArenaSessions.exit(leaving, true);
                COLONIES.remove(leaving.getUUID());
                helper.runAfterDelay(2, () -> {
                    helper.assertFalse(PiegeGimmick.hasSurgeSpeed(dying), "le mort garde la vitesse de la surtension");
                    helper.assertFalse(PiegeGimmick.hasSurgeSpeed(leaving), "le joueur sorti garde la vitesse de la surtension");
                    helper.assertTrue(PiegeGimmick.hasSurgeSpeed(runner), "le combattant a perdu la vitesse pendant la surtension");
                    PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                    on.set(false);
                    helper.assertFalse(PiegeGimmick.hasSurgeSpeed(runner), "la vitesse reste après la surtension");
                    helper.assertTrue(Math.abs(speed(runner) - before) < 1e-6, "vitesse après la surtension " + speed(runner) + " au lieu de " + before);
                    helper.assertFalse(ArenaHud.state(runner).bonuses().stream().anyMatch(b -> PiegeGimmick.HUD_BONUS.equals(b.type())),
                      "la ligne « Surtension » reste dans le HUD");
                    leave(leaving);
                    done(helper, level, runner, dying);
                    helper.succeed();
                });
            });
        });
    }

    /** The three roof traps, side by side along x at z - 8 from BASE, their consoles 4 further north. */
    private static final String[] ROOF = {"toit_flechettes", "toit_gaz", "toit_trappe"};

    private static JsonArray labAndRoofTraps()
    {
        final JsonArray traps = sixTraps();
        final String[] types = {"flechettes", "gaz", "trappe"};
        for (int i = 0; i < ROOF.length; i++)
        {
            final BlockPos c = BASE.offset(-6 + 6 * i, 0, -8);
            final boolean floor = types[i].equals("trappe");
            traps.add(trapJson(ROOF[i], types[i], c.offset(0, 0, -4), c.offset(-1, -1, -1), c.offset(1, 2, 1), floor ? c.offset(-1, -1, -1) : null,
              floor ? c.offset(1, -1, 1) : null));
        }
        return traps;
    }

    /**
     * A whole Surge with the lab's six traps and three on the roof; a player pulls the roof's gas 1 tick before the first
     * automatic shot: by the end, each roof trap has fired at least once.
     */
    @GameTest(template = "empty", batch = "arene_piege_surtension_toit", timeoutTicks = 2100)
    public static void surtensionToit(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerLevel level = setUp(helper, arena, labAndRoofTraps(), List.of(), BASE.offset(-12, -1, -10), BASE.offset(12, -1, 5));
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final AtomicBoolean on = driveGimmick(helper, level, arena);
        final ArenaTraps.Trap gas = ArenaTraps.trap(layout, "toit_gaz");
        helper.assertTrue(gas != null && ArenaTraps.traps(layout).size() == 9, "les 9 pièges ne sont pas lus");
        final int firstShot = Math.max(1, Config.ARENA_PIEGE_SURGE_AUTO_FIRE_TICKS.get() / 2);
        final int length = Config.ARENA_PIEGE_SURGE_DURATION.get() * 20;
        helper.runAfterDelay(JOINED, () -> {
            standAt(puller, level, BASE.offset(0, 0, -14));
            PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, true);
            on.set(true);
            helper.runAfterDelay(firstShot - 1, () -> {
                final ArenaTraps.Pull pull = PiegeGimmick.INSTANCE.pull(puller, gas.consoles().get(0));
                helper.assertTrue(pull == ArenaTraps.Pull.FIRED, "levier du gaz du toit refusé : " + pull);
            });
            helper.runAfterDelay(length, () -> {
                final Set<String> fired = PiegeGimmick.INSTANCE.firedThisSurgeForTest();
                on.set(false);
                PiegeGimmick.INSTANCE.setSurgeForTest(level, arena, layout, false);
                for (final String id : ROOF)
                {
                    helper.assertTrue(fired.contains(id), id + " n'est jamais parti pendant la surtension : " + fired);
                }
                done(helper, level, BASE.offset(-12, -2, -15), BASE.offset(12, 3, 7), puller);
                helper.succeed();
            });
        });
    }

    /** A JSON trap of the real piege.json, shifted by {@code by}. */
    private static JsonObject realTrap(final String id, final BlockPos by)
    {
        final ArenaDefinition piege = Arenas.get("piege");
        if (piege == null)
        {
            throw new GameTestAssertException("arène piege non chargée");
        }
        final JsonObject entry = ArenaLayouts.get(piege).gimmick().objects("pieges").stream().filter(o -> o.get("id").getAsString().equals(id))
          .findFirst().orElseThrow(() -> new GameTestAssertException(id + " absent de piege.json"));
        return shifted(entry, by).getAsJsonObject();
    }

    /**
     * The roof's darts and trapdoor as piege.json has them, moved over Les Portes: an enemy in the darts' volume is hurt
     * once their console is pulled; the trapdoor's floor opens, then closes again.
     */
    @GameTest(template = "empty", batch = "arene_piege_toit", timeoutTicks = 500)
    public static void toitPiege(final GameTestHelper helper)
    {
        // the roof's walking level (y=94) on BASE, the darts' volume around BASE
        final BlockPos by = BASE.subtract(new BlockPos(-27, 94, 8));
        final JsonArray traps = new JsonArray();
        traps.add(realTrap("toit_flechettes_ouest", by));
        traps.add(realTrap("toit_trappe_ouest", by));
        final ArenaDefinition arena = open(helper);
        final ServerPlayer puller = fighter(helper, 1);
        final ServerPlayer enemy = fighter(helper, 2);
        final ServerLevel level = setUp(helper, arena, traps, List.of(), BASE.offset(-5, -1, -14), BASE.offset(4, -1, 4));
        final ArenaLayout layout = ArenaLayouts.get(arena);
        final ArenaTraps.Trap darts = ArenaTraps.trap(layout, "toit_flechettes_ouest");
        final ArenaTraps.Trap trapdoor = ArenaTraps.trap(layout, "toit_trappe_ouest");
        helper.assertTrue(darts != null && trapdoor != null && trapdoor.floor() != null, "les pièges du toit ne sont pas lus");
        final BlockPos floorCell = new BlockPos(trapdoor.floor().minX(), trapdoor.floor().minY(), trapdoor.floor().minZ());
        helper.assertTrue(darts.volume().isInside(BASE), "le volume des fléchettes n'est pas sur BASE");
        helper.runAfterDelay(JOINED, () -> {
            final BlockPos console = darts.consoles().get(0);
            standAt(puller, level, console.offset(0, 0, 1));
            standAt(enemy, level, BASE);
            helper.assertFalse(level.getBlockState(floorCell).isAir(), "pas de plancher sous la trappe du toit");
            helper.assertTrue(PiegeGimmick.INSTANCE.pull(puller, console) == ArenaTraps.Pull.FIRED, "levier des fléchettes du toit refusé");
            helper.assertTrue(PiegeGimmick.INSTANCE.pull(puller, trapdoor.consoles().get(0)) == ArenaTraps.Pull.FIRED, "levier de la trappe du toit refusé");
            helper.runAfterDelay(Config.ARENA_TRAP_SIGNAL_TICKS.get() + 2, () -> {
                helper.assertTrue(level.getBlockState(floorCell).isAir(), "le plancher de la trappe du toit ne s'ouvre pas : " + level.getBlockState(floorCell));
                helper.runAfterDelay(over(Math.max(darts.effectTicks(), trapdoor.effectTicks())), () -> {
                    helper.assertTrue(enemy.getHealth() < FULL || ArenaDeath.isDead(enemy), "l'ennemi dans les fléchettes du toit n'est pas touché");
                    helper.assertFalse(level.getBlockState(floorCell).isAir(), "le plancher de la trappe du toit ne se referme pas");
                    done(helper, level, BASE.offset(-6, -1, -24), BASE.offset(14, 4, 14), puller, enemy);
                    helper.succeed();
                });
            });
        });
    }
}
