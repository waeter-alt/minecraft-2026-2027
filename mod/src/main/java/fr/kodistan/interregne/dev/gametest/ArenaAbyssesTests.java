package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSafeZones;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTargets;
import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Les Abysses (mod/docs/arenes-gameplay.md, 4.7): the real arena placed and checked by {@code /arene verifier} (4 air
 * bells over the dome that one leaves by a drop into deep water, anchors, the two new currents, no command block); the
 * Maelstrom that pulls a fighter and leaves the dead and the sheltered alone; the Heart's pulse that throws the enemies
 * near it at a capture and not the winner nor the far ones; a current that carries; Water Breathing back after a
 * respawn.
 * <p>
 * The gimmick tests run on Les Portes, open without being placed (ArenaSessionTests), with a layout of the test's own
 * carrying the {@code abysses} gimmick; they call {@link AbyssesGimmick} directly and tick the objectives by hand.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaAbyssesTests
{
    private static final String ARENA = "portes";
    private static final int Y = 100;
    private static final int JOINED = 80;
    private static final ResourceLocation ANCHOR = ResourceLocation.fromNamespaceAndPath("donjon", "ancrage");
    private static final BlockPos HEART = new BlockPos(-30, Y, -30);
    private static final BlockPos EYE = new BlockPos(-30, Y + 8, -30);

    private ArenaAbyssesTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The real arena

    /**
     * Les Abysses placed in their dimension: {@code /arene verifier} finds no problem; the 4 safe zones are drops whose
     * landing has 3 blocks of water under it; every anchor of the file is an anchor block (12 at least); the file gives
     * the cape and the trident; both currents run through free water; the build holds no command block.
     */
    @GameTest(template = "empty", batch = ArenaLayoutCheck.BATCH, timeoutTicks = ArenaLayoutCheck.IMPORT_TICKS)
    public static void layoutIsValid(final GameTestHelper helper)
    {
        ArenaLayoutCheck.importAndVerify(helper, "abysses", (level, arena) -> {
            final ArenaLayout layout = ArenaLayouts.get(arena);
            if (layout.safeZones().size() != 4)
            {
                throw new GameTestAssertException("abysses : " + layout.safeZones().size() + " cloches au lieu de 4");
            }
            for (final ArenaLayout.SafeZone zone : layout.safeZones())
            {
                if (zone.type() != ArenaLayout.Exit.DROP)
                {
                    throw new GameTestAssertException("abysses : la cloche " + zone.side() + " ne se quitte pas par une chute");
                }
                for (int k = 0; k < 3; k++)
                {
                    if (!level.getFluidState(zone.landing().below(k)).isSource())
                    {
                        throw new GameTestAssertException("abysses : moins de 3 blocs d'eau sous l'arrivée de la cloche " + zone.side() + " ("
                          + zone.landing().below(k).toShortString() + ")");
                    }
                }
                if (zone.landing().getY() >= zone.box().minY())
                {
                    throw new GameTestAssertException("abysses : l'arrivée de la cloche " + zone.side() + " n'est pas sous elle");
                }
            }
            if (layout.gimmick() == null || !AbyssesGimmick.TYPE.equals(layout.gimmick().type()))
            {
                throw new GameTestAssertException("abysses : pas de gimmick abysses");
            }
            final List<AbyssesGimmick.Current> currents = AbyssesGimmick.currents(layout.gimmick());
            if (currents.size() < 2)
            {
                throw new GameTestAssertException("abysses : " + currents.size() + " courant(s)");
            }
            for (final AbyssesGimmick.Current current : currents)
            {
                final Vec3 step = current.to().subtract(current.from());
                final int n = (int) Math.ceil(step.length());
                for (int k = 0; k <= n; k++)
                {
                    final BlockPos at = BlockPos.containing(current.from().add(step.scale(k / (double) n)));
                    if (!level.getFluidState(at).isSource())
                    {
                        throw new GameTestAssertException("abysses : courant bouché en " + at.toShortString() + " ("
                          + level.getBlockState(at).getBlock().getName().getString() + ")");
                    }
                }
            }
            boolean cape = false;
            boolean trident = false;
            for (final ArenaLayout.Equipment entry : layout.equipment())
            {
                cape |= AbyssesGimmick.CAPE.equals(entry.item()) && "accessoire".equals(entry.where());
                trident |= ResourceLocation.withDefaultNamespace("trident").equals(entry.item());
            }
            if (!cape || !trident)
            {
                throw new GameTestAssertException("abysses : équipement incomplet (cape lestée au dos " + cape + ", trident " + trident + ")");
            }
            final boolean donjon = BuiltInRegistries.BLOCK.containsKey(ANCHOR);
            for (final BlockPos anchor : layout.anchors())
            {
                if (donjon && !ANCHOR.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(anchor).getBlock())))
                {
                    throw new GameTestAssertException("abysses : pas d'ancrage en " + anchor.toShortString() + " ("
                      + level.getBlockState(anchor).getBlock().getName().getString() + ")");
                }
            }
            if (layout.anchors().size() < 12)
            {
                throw new GameTestAssertException("abysses : " + layout.anchors().size() + " ancrages");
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
                            throw new GameTestAssertException("abysses : bloc de commande en " + pos.toShortString());
                        }
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up of the gimmick tests

    private static JsonArray point(final BlockPos pos)
    {
        final JsonArray array = new JsonArray();
        array.add(pos.getX());
        array.add(pos.getY());
        array.add(pos.getZ());
        return array;
    }

    /** The Maelstrom's eye above the Heart, and one current running east along z = -24, at the players' height. */
    private static ArenaLayout.Gimmick gimmick()
    {
        final JsonObject data = new JsonObject();
        data.addProperty("type", AbyssesGimmick.TYPE);
        data.add("maelstrom", point(EYE));
        data.add("coeur", point(HEART));
        data.addProperty("rayonMaelstrom", 25);
        final JsonArray currents = new JsonArray();
        final JsonObject current = new JsonObject();
        current.add("de", point(new BlockPos(-42, Y, -20)));
        current.add("a", point(new BlockPos(-18, Y, -20)));
        current.addProperty("vitesse", 0.7);
        currents.add(current);
        data.add("courants", currents);
        return new ArenaLayout.Gimmick(AbyssesGimmick.TYPE, data);
    }

    private static ArenaLayout.Objective heart()
    {
        final JsonObject options = new JsonObject();
        options.addProperty("id", AbyssesGimmick.HEART);
        options.addProperty("type", ArenaObjectives.ZONE);
        options.addProperty("rayon", 4);
        options.addProperty("hauteur", 4);
        return new ArenaLayout.Objective(AbyssesGimmick.HEART, ArenaObjectives.ZONE, List.of(HEART), 0, options);
    }

    private record Setup(MinecraftServer server, ArenaDefinition arena, ServerLevel level, ArenaLayout layout, List<ServerPlayer> players)
    {
        void stand(final ServerPlayer player, final BlockPos at)
        {
            player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            player.setDeltaMovement(Vec3.ZERO);
        }

        void tick(final int times)
        {
            for (int i = 0; i < times; i++)
            {
                AbyssesGimmick.INSTANCE.tick(level, arena, layout, ArenaTargets.fighters(level, arena));
            }
        }

        void cleanup()
        {
            ArenaLayouts.clearOverride(ARENA);
            ArenaObjectives.resetForTest(level);
            ArenaObjectives.manualForTest(false);
            ArenaCamps.setResolver(null);
            for (final ServerPlayer player : players)
            {
                player.removeEffect(MobEffects.WATER_BREATHING);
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
        final List<ServerPlayer> list = new ArrayList<>();
        final Setup setup = new Setup(server, arena, level, layout, list);
        forceChunks(level, true);
        ArenaPickupTests.whenLoaded(helper, level, HEART, 200, () -> ArenaPickupTests.step(setup::cleanup, () -> {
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
     * Three players within the Maelstrom's reach: a fighter, a dead one and one on a safe zone's balcony. Given all three
     * (whatever list a caller passes), the Maelstrom pulls the fighter only, round the axis and inwards; the dead and
     * the sheltered keep a still speed.
     */
    @GameTest(template = "empty", batch = "arene_abysses_maelstrom", timeoutTicks = 400)
    public static void theMaelstromSparesTheDeadAndTheSheltered(final GameTestHelper helper)
    {
        final BoundingBox bell = new BoundingBox(-40, Y + 6, -40, -36, Y + 9, -36);
        final ArenaLayout.SafeZone zone = new ArenaLayout.SafeZone("est", bell, ArenaLayout.Exit.DROP, new BlockPos(-38, Y + 6, -36),
          new BlockPos(-38, Y, -34), 0, new BlockPos(-38, Y, -33));
        final ArenaLayout layout = new ArenaLayout(List.of(zone), List.of(), List.of(), gimmick(), List.of(), List.of());
        run(helper, layout, 3, setup -> {
            final ServerPlayer fighter = setup.players().get(0);
            final ServerPlayer dead = setup.players().get(1);
            final ServerPlayer sheltered = setup.players().get(2);
            ArenaPickupTests.floor(setup.level(), new BlockPos(-40, Y + 5, -40), new BlockPos(-36, Y + 5, -36));
            setup.stand(sheltered, new BlockPos(-38, Y + 6, -38));
            ArenaSafeZones.allow(sheltered, zone);
            dead.hurt(dead.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(dead), "pas mort");
            setup.stand(dead, new BlockPos(-26, Y, -30));
            setup.stand(fighter, new BlockPos(-22, Y, -30));
            sheltered.setDeltaMovement(Vec3.ZERO);

            helper.assertTrue(!ArenaTargets.isFighter(sheltered, setup.arena()), "le joueur en zone est une cible");
            final List<ServerPlayer> everyone = new ArrayList<>(setup.players());
            final int pulled = AbyssesGimmick.INSTANCE.pull(setup.level(), setup.arena(), setup.layout(), everyone, 1);
            helper.assertTrue(pulled == 1, "le Maelström aspire " + pulled + " joueurs au lieu d'un");
            final Vec3 speed = fighter.getDeltaMovement();
            helper.assertTrue(speed.horizontalDistance() > 0.01, "le combattant n'est pas aspiré : " + speed);
            final Vec3 inwards = Vec3.atBottomCenterOf(EYE).subtract(fighter.position()).multiply(1, 0, 1).normalize();
            helper.assertTrue(speed.multiply(1, 0, 1).dot(inwards) > 0, "le combattant est poussé loin de l'axe : " + speed);
            helper.assertTrue(dead.getDeltaMovement().lengthSqr() == 0, "le mort est déplacé : " + dead.getDeltaMovement());
            helper.assertTrue(sheltered.getDeltaMovement().lengthSqr() == 0, "le joueur en zone est déplacé : " + sheltered.getDeltaMovement());
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * The Heart's hill taken: the enemy 4 blocks from it is thrown outwards and up, the enemy 14 blocks away and the
     * winner are not.
     */
    @GameTest(template = "empty", batch = "arene_abysses_coeur", timeoutTicks = 400)
    public static void theHeartPulseThrowsTheEnemiesNearIt(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(heart()), List.of());
        run(helper, layout, 3, setup -> {
            final ServerPlayer winner = setup.players().get(0);
            final ServerPlayer near = setup.players().get(1);
            final ServerPlayer far = setup.players().get(2);
            ArenaObjectives.tickForTest(setup.level(), setup.arena(), 1);
            setup.stand(winner, HEART);
            setup.stand(near, HEART.east(4));
            setup.stand(far, HEART.east(14));
            helper.assertTrue(ArenaObjectives.trigger(setup.level(), setup.arena(), AbyssesGimmick.HEART, winner), "pas de Cœur dans l'arène");
            final Vec3 thrown = near.getDeltaMovement();
            helper.assertTrue(Math.abs(thrown.y - AbyssesGimmick.PULSE_LIFT) < 1e-6 && thrown.x > 1, "l'ennemi proche n'est pas projeté : " + thrown);
            helper.assertTrue(far.getDeltaMovement().horizontalDistance() < 1e-6, "l'ennemi lointain est projeté : " + far.getDeltaMovement());
            helper.assertTrue(winner.getDeltaMovement().horizontalDistance() < 1e-6, "le gagnant est projeté : " + winner.getDeltaMovement());
            setup.cleanup();
            helper.succeed();
        });
    }

    /** A fighter inside a current's tube is carried along it (east), one beside it is not. */
    @GameTest(template = "empty", batch = "arene_abysses_courant", timeoutTicks = 400)
    public static void aCurrentCarriesTheFighterInIt(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer inside = setup.players().get(0);
            final ServerPlayer beside = setup.players().get(1);
            setup.stand(inside, new BlockPos(-30, Y, -20));
            setup.stand(beside, new BlockPos(-30, Y, -26));
            AbyssesGimmick.INSTANCE.carry(setup.arena(), setup.layout(), ArenaTargets.fighters(setup.level(), setup.arena()));
            helper.assertTrue(inside.getDeltaMovement().x > 0.1, "le courant n'emporte pas : " + inside.getDeltaMovement());
            helper.assertTrue(beside.getDeltaMovement().lengthSqr() == 0, "le courant emporte hors du tube : " + beside.getDeltaMovement());
            setup.cleanup();
            helper.succeed();
        });
    }

    /**
     * Every living player has a hidden Water Breathing; after a death and a respawn (which clear every effect) it is
     * back within a second.
     */
    @GameTest(template = "empty", batch = "arene_abysses_respiration", timeoutTicks = 600)
    public static void waterBreathingComesBackAfterARespawn(final GameTestHelper helper)
    {
        final ArenaLayout layout = new ArenaLayout(List.of(), List.of(), List.of(), gimmick(), List.of(), List.of());
        run(helper, layout, 2, setup -> {
            final ServerPlayer victim = setup.players().get(0);
            final ServerPlayer other = setup.players().get(1);
            setup.tick(20);
            helper.assertTrue(victim.hasEffect(MobEffects.WATER_BREATHING) && other.hasEffect(MobEffects.WATER_BREATHING),
              "pas de Respiration aquatique en jeu");
            final MobEffectInstance breath = victim.getEffect(MobEffects.WATER_BREATHING);
            helper.assertTrue(breath != null && !breath.isVisible(), "la Respiration aquatique montre ses particules");

            victim.hurt(victim.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(victim), "pas mort");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 3, () -> ArenaPickupTests.step(setup::cleanup, () -> {
                helper.assertTrue(!ArenaDeath.isDead(victim), "pas réapparu");
                setup.tick(20);
                helper.assertTrue(victim.hasEffect(MobEffects.WATER_BREATHING), "la Respiration aquatique n'est pas remise après la réapparition");
                helper.assertTrue(other.hasEffect(MobEffects.WATER_BREATHING), "la Respiration aquatique s'éteint sur un joueur resté en vie");
                setup.cleanup();
                helper.succeed();
            }));
        });
    }
}
