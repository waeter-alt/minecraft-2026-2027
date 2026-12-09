package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSafeZones;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.gimmick.JungleGimmick;
import fr.kodistan.interregne.arena.gimmick.JungleParts;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The Jungle suspendue (mod/docs/arenes-gameplay.md, 4.3): the real arena placed and checked by {@code /arene verifier}
 * (nests, launchpads, anchors, no command block); the storm's bolt that leaves a player in a nest alone and strikes the
 * highest fighter, then the next one; the relic's carrier whose glider is held shut, struck first, who drops the relic
 * and gets the glider back once the stun is over.
 * <p>
 * The gimmick tests run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own
 * carrying the {@code jungle} gimmick; they call {@link JungleGimmick} directly and tick the objectives by hand.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaJungleTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    /** After a join, the spawn invulnerability is over (as in ArenaObjectiveTests). */
    private static final int JOINED = 80;
    private static final ResourceLocation ANCHOR = ResourceLocation.fromNamespaceAndPath("donjon", "ancrage");

    private ArenaJungleTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    /**
     * La Jungle placed in its dimension: {@code /arene verifier} finds no problem (4 nests with spawn, counter, pad and
     * an arc free to its landing, the 6 launchpads, pedestals, drop zones), every anchor of the file is an anchor block,
     * the relic's base is a place to stand, and the build holds no command block.
     */
    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "jungle", (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.safeZones().size() != 4 || layout.launchpads().size() < 6)
            {
                throw new GameTestAssertException("jungle : " + layout.safeZones().size() + " nids et " + layout.launchpads().size() + " tremplins");
            }
            if (layout.gimmick() == null || !"jungle".equals(layout.gimmick().type()))
            {
                throw new GameTestAssertException("jungle : pas de gimmick jungle");
            }
            final boolean donjon = BuiltInRegistries.BLOCK.containsKey(ANCHOR);
            int anchors = 0;
            for (final BlockPos anchor : layout.anchors())
            {
                if (!donjon || ANCHOR.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(anchor).getBlock())))
                {
                    anchors++;
                }
                else
                {
                    throw new GameTestAssertException("jungle : pas d'ancrage en " + anchor.toShortString() + " ("
                      + level.getBlockState(anchor).getBlock().getName().getString() + ")");
                }
            }
            if (anchors < 12)
            {
                throw new GameTestAssertException("jungle : " + anchors + " ancrages");
            }
            final ArenaLayout.Objective relic = layout.objective("relique");
            if (relic == null || !"porteur".equals(relic.type()))
            {
                throw new GameTestAssertException("jungle : pas de relique à porter");
            }
            final BlockPos base = relic.positions().get(0);
            if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), net.minecraft.core.Direction.UP) || !level.getBlockState(base).isAir())
            {
                throw new GameTestAssertException("jungle : on ne tient pas sur la base de la relique " + base.toShortString());
            }
            final BoundingBox box = arena.box();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++)
            {
                for (int z = box.minZ(); z <= box.maxZ(); z++)
                {
                    for (int y = box.minY(); y <= box.maxY(); y++)
                    {
                        final BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (state.is(Blocks.COMMAND_BLOCK) || state.is(Blocks.REPEATING_COMMAND_BLOCK) || state.is(Blocks.CHAIN_COMMAND_BLOCK))
                        {
                            throw new GameTestAssertException("jungle : bloc de commande en " + pos.toShortString());
                        }
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static ArenaLayout.Gimmick gimmick(final ResourceLocation glider)
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", "jungle");
        data.addProperty("orageMinY", 0);
        data.addProperty("paravoile", glider.toString());
        data.addProperty("relique", "relique");
        return new ArenaLayout.Gimmick("jungle", data);
    }

    /** The glider of the donjon mod, or an elytra (a damageable item as well) when the mod is not loaded here. */
    private static ResourceLocation glider()
    {
        return BuiltInRegistries.ITEM.containsKey(JungleGimmick.DEFAULT_GLIDER) ? JungleGimmick.DEFAULT_GLIDER
          : ResourceLocation.withDefaultNamespace("elytra");
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, List<ServerPlayer> players)
    {
        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        }

        /**
         * The fighters of the arena that are this test's players: the players other tests of the run left in Les Portes
         * are fighters too, and the bolt would strike them.
         */
        List<ServerPlayer> fighters()
        {
            final List<ServerPlayer> fighters = new ArrayList<>(ArenaTargets.fighters(level, arena));
            fighters.retainAll(players);
            return fighters;
        }

        void cleanup()
        {
            ArenaLayouts.clearOverride(ARENA);
            JungleGimmick.INSTANCE.resetForTest();
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                ArenaSessionTests.leave(player);
            }
            ArenaPickupTests.clear(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y + 10, -16));
            forceChunks(level, false);
        }
    }

    private static void run(final GameTestHelper helper, final ArenaLayout layout, final int players, final Consumer<Setup> body)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(player -> null);
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        ArenaObjectives.manualForTest(true);
        ArenaLayouts.override(ARENA, layout);
        ArenaObjectives.resetForTest(level);
        JungleGimmick.INSTANCE.resetForTest();
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, new BlockPos(-30, Y, -30), 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
            ArenaPickupTests.clear(level, new BlockPos(-44, Y, -44), new BlockPos(-16, Y + 10, -16));
            ArenaPickupTests.floor(level, new BlockPos(-44, Y - 1, -44), new BlockPos(-16, Y - 1, -16));
            for (int i = 0; i < players; i++)
            {
                final ServerPlayer player = ArenaSessionTests.player(helper);
                list.add(player);
                ArenaSessionTests.enter(helper, player);
                setup.stand(player, new BlockPos(-18 + i, Y, -18));
            }
            helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(setup::cleanup, () -> body.accept(setup)));
        }));
    }

    private static void forceChunks(final ServerLevel level, final boolean forced)
    {
        for (int x = -44 >> 4; x <= -16 >> 4; x++)
        {
            for (int z = -44 >> 4; z <= -16 >> 4; z++)
            {
                level.setChunkForced(x, z, forced);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Three fighters: one in a nest, the highest of all; one on a pillar; one on the floor. The nest's is not a target;
     * the bolt strikes the one on the pillar (damage, a visible bolt, the glider held shut), then, the first one immune
     * for a while, the one on the floor; then nobody. Above everyone's height, nobody is struck.
     */
    @GameTest(template = "empty", batch = "arene_jungle_orage", timeoutTicks = 400)
    public static void theBoltSkipsTheNestAndStrikesTheHighest(final GameTestHelper helper)
    {
        final BoundingBox nest = new BoundingBox(-40, Y + 6, -40, -36, Y + 9, -36);
        final ArenaLayout.SafeZone zone = new ArenaLayout.SafeZone("est", nest, ArenaLayout.Exit.ARC, new BlockPos(-36, Y + 6, -38),
          new BlockPos(-30, Y, -38), 2, new BlockPos(-35, Y + 6, -38));
        final ArenaLayout layout = new ArenaLayout(List.of(zone), List.of(), List.of(), gimmick(glider()), List.of(), List.of());
        run(helper, layout, 3, setup -> {
            final ServerPlayer nested = setup.players().get(0);
            final ServerPlayer high = setup.players().get(1);
            final ServerPlayer low = setup.players().get(2);
            ArenaPickupTests.floor(setup.level(), new BlockPos(-40, Y + 5, -40), new BlockPos(-36, Y + 5, -36));
            ArenaPickupTests.floor(setup.level(), new BlockPos(-25, Y, -25), new BlockPos(-25, Y + 2, -25));
            setup.stand(nested, new BlockPos(-38, Y + 6, -38));
            ArenaSafeZones.allow(nested, zone);
            setup.stand(high, new BlockPos(-25, Y + 3, -25));
            setup.stand(low, new BlockPos(-20, Y, -20));

            final List<ServerPlayer> fighters = setup.fighters();
            helper.assertTrue(!setup.fighters().contains(nested), "le joueur au nid est une cible");
            helper.assertTrue(fighters.contains(high) && fighters.contains(low), "les joueurs hors zone ne sont pas des cibles");

            final float before = high.getHealth();
            final ServerPlayer first = JungleGimmick.INSTANCE.strike(setup.level(), setup.arena(), setup.layout(), fighters);
            helper.assertTrue(first == high, "l'éclair ne frappe pas le plus haut hors zone : " + (first == null ? "personne" : first.getGameProfile().getName()));
            // the kit's armour takes its share of a bolt
            helper.assertTrue(high.getHealth() < before || Config.ARENA_JUNGLE_BOLT_DAMAGE.get() == 0,
              "l'éclair n'a pas fait de dégâts : " + before + " -> " + high.getHealth());
            helper.assertTrue(nested.getHealth() == nested.getMaxHealth() && low.getHealth() == low.getMaxHealth(), "un autre joueur a pris des dégâts");
            helper.assertTrue(JungleGimmick.INSTANCE.isHeldShut(high), "la paravoile du foudroyé n'est pas repliée");
            helper.assertTrue(!setup.level().getEntitiesOfClass(LightningBolt.class, new AABB(high.blockPosition()).inflate(3)).isEmpty(),
              "aucun éclair visible sur le foudroyé");

            final ServerPlayer second = JungleGimmick.INSTANCE.strike(setup.level(), setup.arena(), setup.layout(), fighters);
            helper.assertTrue(second == low, "le foudroyé est refrappé au lieu du suivant : " + (second == null ? "personne" : second.getGameProfile().getName()));
            final ServerPlayer third = JungleGimmick.INSTANCE.strike(setup.level(), setup.arena(), setup.layout(), fighters);
            helper.assertTrue(third == null, "un joueur encore protégé de l'éclair est frappé");
            helper.assertTrue(JungleGimmick.target(fighters, null, Y + 20, Map.of(), setup.server().getTickCount()) == null,
              "l'orage frappe sous sa hauteur minimale");
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * The relic of the Fromager: its carrier's glider is held shut (gauge at the full mark) as long as they carry it;
     * with a rival higher than them, the bolt strikes the carrier first, who drops the relic; once the stun is over,
     * the glider gets its gauge back as it was.
     */
    @GameTest(template = "empty", batch = "arene_jungle_relique", timeoutTicks = 400)
    public static void theRelicCarrierCannotGlideAndIsStruckFirst(final GameTestHelper helper)
    {
        final BlockPos base = new BlockPos(-30, Y, -30);
        final JsonObject options = new JsonObject();
        options.addProperty("id", "relique");
        options.addProperty("type", ArenaObjectives.CARRIER);
        options.addProperty("objet", BuiltInRegistries.ITEM.getKey(JungleParts.RELIC.get()).toString());
        final ArenaLayout.Objective relic = new ArenaLayout.Objective("relique", ArenaObjectives.CARRIER, List.of(base), 0, options);
        final ResourceLocation gliderId = glider();
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(gliderId), List.of(relic), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer carrier = setup.players().get(0);
            final ServerPlayer rival = setup.players().get(1);
            helper.assertTrue("interregne:arena_relic".equals(options.get("objet").getAsString()), "la relique n'est pas l'objet interregne:arena_relic");
            final ItemStack wing = new ItemStack(BuiltInRegistries.ITEM.get(gliderId));
            carrier.getInventory().offhand.set(0, wing);
            helper.assertTrue(wing.getMaxDamage() > 0 && wing.getDamageValue() == 0, "paravoile de test sans jauge");

            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            setup.stand(carrier, base);
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            helper.assertTrue(carrier.getUUID().equals(ArenaObjectives.carrier("relique")), "la relique n'est pas ramassée");

            JungleGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), setup.fighters());
            final ItemStack held = carrier.getOffhandItem();
            helper.assertTrue(held.getDamageValue() == held.getMaxDamage(), "le porteur peut ouvrir sa paravoile : jauge " + held.getDamageValue()
              + "/" + held.getMaxDamage());

            ArenaPickupTests.floor(setup.level(), new BlockPos(-22, Y, -30), new BlockPos(-22, Y + 2, -30));
            setup.stand(rival, new BlockPos(-22, Y + 3, -30));
            final ServerPlayer struck = JungleGimmick.INSTANCE.strike(setup.level(), setup.arena(), setup.layout(), setup.fighters());
            helper.assertTrue(struck == carrier, "le porteur, parmi les 3 plus hauts, n'est pas frappé en premier");
            helper.assertTrue(ArenaObjectives.carrier("relique") == null && ArenaObjectives.groundOf("relique") != null,
              "le porteur foudroyé garde la relique");

            JungleGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), setup.fighters());
            helper.assertTrue(carrier.getOffhandItem().getDamageValue() == carrier.getOffhandItem().getMaxDamage(),
              "la paravoile se rouvre pendant l'étourdissement");
            helper.runAfterDelay(JungleGimmick.STUN_TICKS + 5, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                JungleGimmick.INSTANCE.tick(setup.level(), setup.arena(), setup.layout(), setup.fighters());
                helper.assertTrue(!JungleGimmick.INSTANCE.isHeldShut(carrier), "la paravoile reste bloquée après l'étourdissement");
                helper.assertTrue(carrier.getOffhandItem().getDamageValue() == 0, "la jauge n'est pas rendue : " + carrier.getOffhandItem().getDamageValue());
                setup.cleanup();
                helper.succeed();
            }));
        });
    }
}
