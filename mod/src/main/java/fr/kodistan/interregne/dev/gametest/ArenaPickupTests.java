package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCooldowns;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKit;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPedestalEffects;
import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.item.ArenaCrystalItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pedestals and their families (mod/docs/mode-pvp.md 5.1, arenes-retours-2 7.3), with kits of vanilla items (the RPG mods are not on the
 * GameTest server). The pedestals stand on the arena's dimension away from Les Portes, in an arena definition of the
 * test's own, so that the real pedestals of the open arena never get in the way. One batch per test: a test owns the
 * kits it puts.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaPickupTests
{
    private static final String ARCHER_KIT = """
      {"nom": "Base", "icone": "minecraft:bow", "prix": 0, "ordre": 0,
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:bow"}}]}""";

    private ArenaPickupTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    static void kit(final String json)
    {
        ArenaKits.overrideForTest(List.of(ArenaKits.parseForTest(ArenaKit.BASE, json)));
    }

    /** An arena of the test's own on Les Portes's dimension, with its pedestals on a stone floor. */
    static ArenaDefinition arena(final String id, final ArenaDefinition portes, final ArenaDefinition.Kind kind, final List<ArenaDefinition.Pedestal> pedestals)
    {
        return new ArenaDefinition(id, false, id, portes.dimension(), 1, kind, portes.box(), List.of(), portes.spawns(), List.of(), pedestals,
          List.of(), null, List.of(), portes.deathBelow(), null, null);
    }

    /** Forces the chunk of {@code pos}, then runs {@code then} once it is loaded with its entities. */
    static void whenLoaded(final GameTestHelper helper, final ServerLevel level, final BlockPos pos, final int ticksLeft, final Runnable then)
    {
        final ChunkPos chunk = new ChunkPos(pos);
        level.setChunkForced(chunk.x, chunk.z, true);
        if (level.isLoaded(pos) && level.areEntitiesLoaded(chunk.toLong()))
        {
            then.run();
            return;
        }
        if (ticksLeft <= 0)
        {
            level.setChunkForced(chunk.x, chunk.z, false);
            helper.fail("le chunk de test ne se charge pas");
            return;
        }
        helper.runAfterDelay(1, () -> whenLoaded(helper, level, pos, ticksLeft - 1, then));
    }

    static void floor(final ServerLevel level, final BlockPos from, final BlockPos to)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(from, to))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void clear(final ServerLevel level, final BlockPos from, final BlockPos to)
    {
        for (final BlockPos pos : BlockPos.betweenClosed(from, to))
        {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void standOn(final ServerPlayer player, final ServerLevel level, final BlockPos pedestal)
    {
        player.teleportTo(level, pedestal.getX() + 0.5, pedestal.getY() + 6 / 16.0, pedestal.getZ() + 0.5, 0, 0);
    }

    static void done(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            ArenaSessionTests.leave(player);
        }
        ArenaKits.resetForTest();
    }

    /** A failure in a step still takes the players out and gives the kits back. */
    static void step(final Runnable cleanup, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            cleanup.run();
            throw e;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Pedestals put at the places of the file, without doubling; a fixed crystal pedestal holds its Boost, shown as the
     * crystal in the Boost's colour; picked up by passing over it (half the cooldown off, Speed); its timer stopped
     * without players, and the pedestal full again after its delay.
     */
    @GameTest(template = "empty", batch = "arene_socles_ramassage", timeoutTicks = 400)
    public static void aBoostIsPickedUpInPassingAndComesBack(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos crystal = new BlockPos(3100, 150, 3100);
        final BlockPos bonus = new BlockPos(3104, 150, 3100);
        final ArenaDefinition arena = arena("test_socles", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(crystal, ArenaPickups.CRYSTAL_SMALL), new ArenaDefinition.Pedestal(bonus, ArenaPickups.BONUS_SMALL)));
        // Fixed: the Boost every time, never drawn
        ArenaPickups.fixForTest(arena, crystal);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickups.forgetForTest(arena);
            clear(level, crystal.offset(-1, -1, -1), bonus.offset(1, 0, 1));
            level.setChunkForced(crystal.getX() >> 4, crystal.getZ() >> 4, false);
            done(player);
        };
        whenLoaded(helper, level, crystal, 200, () -> step(cleanup, () -> {
            floor(level, crystal.offset(-1, -1, -1), bonus.offset(1, -1, 1));
            ArenaPickups.forgetForTest(arena);
            ArenaPickups.place(level, arena);
            ArenaPickups.place(level, arena);
            helper.assertTrue(level.getBlockState(crystal).is(ArenaPickupParts.PEDESTAL.get()), "socle pas posé");
            final ArenaPedestalBlockEntity shown = ArenaPickups.entity(level, crystal);
            helper.assertTrue(shown != null && shown.full() && shown.display().equals("interregne:arena_crystal_small"),
              "le socle n'affiche pas son cristal : " + (shown == null ? "aucun" : shown.display()));
            helper.assertTrue(shown.color() == ArenaPedestalDraw.Family.BOOST.color, "le socle de Boost n'est pas cyan : " + Integer.toHexString(shown.color()));
            helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, crystal)), "socle pas plein à l'ouverture");

            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit donne des flèches : " + ArenaSessionTests.count(player, Items.ARROW));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, crystal)), "ramassé de loin");

            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
            standOn(player, level, crystal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "socle pas vidé");
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 100,
              "petit Boost : " + ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) + " ticks au lieu de 100");
            helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), "pas de Vitesse après le Boost");
            helper.assertTrue(ArenaSessionTests.count(player, ArenaPickupParts.CRYSTAL_SMALL.get()) == 0, "le cristal est entré dans l'inventaire");
            final ArenaPedestalBlockEntity empty = ArenaPickups.entity(level, crystal);
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            helper.assertTrue(empty != null && !empty.full() && empty.total() == respawn, "l'anneau de recharge n'est pas envoyé");
            helper.assertTrue(!ArenaPickups.content(arena, bonus).isEmpty(), "l'autre socle a été vidé");

            for (int tick = 0; tick < respawn + 20; tick++)
            {
                ArenaPickups.tick(level, arena, List.of());
            }
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "la minuterie tourne sans joueur");

            ArenaPickups.advanceForTest(level, arena, respawn - 1);
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "revenu avant son délai");
            ArenaPickups.advanceForTest(level, arena, 1);
            helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, crystal)), "pas revenu après son délai");
            helper.assertTrue(ArenaPickups.entity(level, crystal).full(), "le socle revenu ne s'affiche pas plein");

            // The Boost is always taken, even with nothing to shorten (its Speed at least)
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "Boost laissé faute de recharge en cours");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A Boost takes half of each running cooldown off (small) or all of it (large), with Speed I or II; Spell Engine's
     * cooldowns are readable.
     */
    @GameTest(template = "empty", batch = "arene_socles_recharge")
    public static void aBoostShortensTheCooldowns(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(() -> done(player), () -> {
            ArenaSessionTests.enter(helper, player);
            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 200,
              "recharge vanilla illisible : " + ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL));
            helper.assertTrue(ArenaPedestalEffects.apply(player, ArenaPedestalDraw.BOOST_SMALL), "petit Boost refusé");
            final int small = ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL);
            helper.assertTrue(small == 100, "petit Boost : " + small + " ticks au lieu de 100");
            helper.assertTrue(ArenaPedestalEffects.apply(player, ArenaPedestalDraw.BOOST_LARGE), "gros Boost refusé");
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 0 && !player.getCooldowns().isOnCooldown(Items.ENDER_PEARL),
              "gros Boost : la recharge reste");
            final MobEffectInstance speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
            helper.assertTrue(speed != null && speed.getAmplifier() == 1, "gros Boost : pas de Vitesse II");
            InterregneMod.LOGGER.info("Arène, test : recharges de Spell Engine {}", ArenaCooldowns.spellsReadable() ? "lisibles" : "ILLISIBLES (repli vanilla)");
            helper.assertTrue(ArenaCooldowns.spellsReadable(), "Spell Engine est chargé mais ses recharges sont illisibles");
        });
        done(player);
        helper.succeed();
    }

    /**
     * A Life pedestal waits for a wounded player (small: +6, large: +12 and absorption); a ration waits for a player
     * who is not both fed and saturated, then fills the hunger at once with a short regeneration.
     */
    @GameTest(template = "empty", batch = "arene_socles_vie_faim", timeoutTicks = 400)
    public static void lifeAndHungerWaitForTheNeedy(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos pedestal = new BlockPos(3250, 150, 3100);
        final ArenaDefinition arena = arena("test_socle_vie_faim", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(pedestal, ArenaPickups.CRYSTAL_SMALL)));
        ArenaPickups.fixForTest(arena, pedestal);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickups.forgetForTest(arena);
            clear(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, 0, 1));
            level.setChunkForced(pedestal.getX() >> 4, pedestal.getZ() >> 4, false);
            done(player);
        };
        whenLoaded(helper, level, pedestal, 200, () -> step(cleanup, () -> {
            floor(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, -1, 1));
            ArenaPickups.forgetForTest(arena);
            ArenaPickups.place(level, arena);
            ArenaSessionTests.enter(helper, player);
            standOn(player, level, pedestal);

            // Life: left to a player at full health
            ArenaPickups.setForTest(level, arena, pedestal, ArenaPedestalDraw.LIFE_SMALL);
            helper.assertTrue(ArenaPickups.entity(level, pedestal).color() == ArenaPedestalDraw.Family.VIE.color, "le socle de Vie n'est pas rouge");
            helper.assertTrue(ArenaPickups.entity(level, pedestal).display().equals("interregne:arena_life_shard"), "le socle de Vie ne montre pas l'éclat");
            player.setHealth(player.getMaxHealth());
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPedestalDraw.LIFE_SMALL.equals(ArenaPickups.content(arena, pedestal)), "éclat de vie pris à vie pleine");
            player.setHealth(10);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "éclat de vie pas pris blessé");
            helper.assertTrue(player.getHealth() == 16, "petit éclat : " + player.getHealth() + " PV au lieu de 16");

            ArenaPickups.setForTest(level, arena, pedestal, ArenaPedestalDraw.LIFE_LARGE);
            player.setHealth(4);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getHealth() == 16, "grand éclat : " + player.getHealth() + " PV au lieu de 16");
            helper.assertTrue(player.hasEffect(MobEffects.ABSORPTION), "grand éclat sans absorption");

            // Hunger: left to a fed and saturated player
            ArenaPickups.setForTest(level, arena, pedestal, ArenaPedestalDraw.RATION);
            helper.assertTrue(ArenaPickups.entity(level, pedestal).color() == ArenaPedestalDraw.Family.FAIM.color, "le socle de Faim n'est pas orange");
            helper.assertTrue(ArenaPickups.entity(level, pedestal).display().equals("interregne:arena_ration"), "le socle de Faim ne montre pas la ration");
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(10);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPedestalDraw.RATION.equals(ArenaPickups.content(arena, pedestal)), "ration prise rassasié");
            player.getFoodData().setFoodLevel(8);
            player.getFoodData().setSaturation(0);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "ration pas prise affamé");
            helper.assertTrue(player.getFoodData().getFoodLevel() == 20, "faim pas pleine : " + player.getFoodData().getFoodLevel());
            helper.assertTrue(player.getFoodData().getSaturationLevel() >= 8, "saturation : " + player.getFoodData().getSaturationLevel());
            helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "ration sans régénération");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A golden pedestal keeps what it held: the rare item taken, its Boost is still there; one turned golden while empty
     * goes on coming back under the gold, and shows its Boost once the rare item is gone (defect of lots 1 to 4).
     */
    @GameTest(template = "empty", batch = "arene_socles_dore", timeoutTicks = 400)
    public static void goldenPedestalKeepsItsContent(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos pedestal = new BlockPos(3200, 150, 3100);
        final ArenaDefinition arena = arena("test_socle_dore", portes, ArenaDefinition.Kind.FERMEE,
          List.of(new ArenaDefinition.Pedestal(pedestal, ArenaPickups.CRYSTAL_SMALL)));
        ArenaPickups.fixForTest(arena, pedestal);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickups.resetRewardsForTest();
            ArenaPickups.forgetForTest(arena);
            clear(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, 0, 1));
            level.setChunkForced(pedestal.getX() >> 4, pedestal.getZ() >> 4, false);
            done(player);
        };
        whenLoaded(helper, level, pedestal, 200, () -> step(cleanup, () -> {
            floor(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, -1, 1));
            ArenaPickups.rewardsForTest(random -> new ItemStack(Items.NETHER_STAR));
            ArenaPickups.forgetForTest(arena);
            ArenaPickups.place(level, arena);
            ArenaSessionTests.enter(helper, player);

            // Full, then golden: the rare item first, the Boost still under it
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle ne devient pas doré");
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "pas doré : " + ArenaPickups.content(arena, pedestal));
            standOn(player, level, pedestal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 1, "objet rare pas donné");
            helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, pedestal)),
              "le Boost du socle doré est perdu : " + ArenaPickups.content(arena, pedestal));
            final ArenaPedestalBlockEntity shown = ArenaPickups.entity(level, pedestal);
            helper.assertTrue(shown != null && shown.full() && shown.display().equals("interregne:arena_crystal_small"),
              "le socle ne montre pas son cristal après l'objet rare : " + (shown == null ? "aucun" : shown.display()));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "socle pas vidé par le Boost");

            // Empty, then golden: the Boost comes back under the gold at its usual time
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            ArenaPickups.advanceForTest(level, arena, respawn / 2);
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle vide ne devient pas doré");
            ArenaPickups.advanceForTest(level, arena, respawn - respawn / 2);
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "l'objet rare n'est plus montré");
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 2, "second objet rare pas donné");
            helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, pedestal)),
              "le Boost revenu sous l'or manque : " + ArenaPickups.content(arena, pedestal));
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A victim drops no crystal any more (no ammunition to share); a crystal on the ground, dropped by hand, gives its
     * Boost to the toucher and is gone, never entering the bag.
     */
    @GameTest(template = "empty", batch = "arene_socles_lacher", timeoutTicks = 400)
    public static void noCrystalFallsAtADeath(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final ServerPlayer victim = ArenaSessionTests.player(helper);
        final ServerPlayer toucher = ArenaSessionTests.player(helper);
        // A chunk of the test's own, loaded with its entities: an item added where they are not loaded is not found
        final BlockPos stood = new BlockPos(3150, 150, 3150);
        final Runnable cleanup = () -> {
            clear(level, stood.offset(-2, -1, -2), stood.offset(2, -1, 2));
            level.setChunkForced(stood.getX() >> 4, stood.getZ() >> 4, false);
            done(victim, toucher);
        };
        step(cleanup, () -> {
            ArenaSessionTests.enter(helper, victim);
            ArenaSessionTests.enter(helper, toucher);
        });
        whenLoaded(helper, level, stood, 200, () -> step(cleanup, () -> {
            floor(level, stood.offset(-2, -1, -2), stood.offset(2, -1, 2));
            victim.teleportTo(level, stood.getX() + 0.5, stood.getY(), stood.getZ() + 0.5, 0, 0);
            toucher.teleportTo(level, stood.getX() + 1.5, stood.getY(), stood.getZ() + 0.5, 0, 0);
            victim.invulnerableTime = 0;
            victim.hurt(victim.damageSources().genericKill(), 1000);
            helper.assertTrue(ArenaDeath.isDead(victim), "pas en mort d'arène");
            helper.assertTrue(level.getEntities(EntityType.ITEM, new AABB(stood).inflate(4), item -> item.getItem().getItem() instanceof ArenaCrystalItem).isEmpty(),
              "des cristaux tombent encore à la mort");

            final ItemEntity dropped = new ItemEntity(level, stood.getX() + 1.5, stood.getY(), stood.getZ() + 0.5,
              new ItemStack(ArenaPickupParts.CRYSTAL_LARGE.get()));
            level.addFreshEntity(dropped);
            dropped.setNoPickUpDelay();
            toucher.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            dropped.playerTouch(toucher);
            helper.assertTrue(dropped.isRemoved(), "cristal resté au sol");
            helper.assertTrue(ArenaSessionTests.count(toucher, ArenaPickupParts.CRYSTAL_LARGE.get()) == 0, "le cristal est entré dans l'inventaire");
            helper.assertTrue(!toucher.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "le gros cristal n'a pas remis la recharge à zéro");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> {
                cleanup.run();
                helper.succeed();
            });
        }));
    }

    /** Arrows shot in an arena are never picked up again (the bows shoot without arrows there); elsewhere they are. */
    @GameTest(template = "empty", batch = "arene_socles_fleches")
    public static void arrowsShotInTheArenaCannotBePickedUp(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(() -> done(player), () -> {
            final Arrow outside = new Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), null);
            helper.getLevel().addFreshEntity(outside);
            helper.assertTrue(outside.pickup == AbstractArrow.Pickup.ALLOWED, "hors de l'arène, la flèche devrait se ramasser");
            outside.discard();

            ArenaSessionTests.enter(helper, player);
            final Arrow inside = new Arrow(level, player, new ItemStack(Items.ARROW), null);
            inside.moveTo(player.getX(), player.getY() + 1, player.getZ());
            level.addFreshEntity(inside);
            helper.assertTrue(inside.pickup == AbstractArrow.Pickup.DISALLOWED, "flèche ramassable dans l'arène");
            inside.discard();
        });
        done(player);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The families (arenes-retours-2, 7.3)

    /** Each pedestal type draws only its families, never an old crystal or ammunition; a big bonus stays Rage or Shield. */
    @GameTest(template = "empty", batch = "arene_socles_tirage")
    public static void pedestalsDrawTheirFamiliesOnly(final GameTestHelper helper)
    {
        final RandomSource random = RandomSource.create(20261211);
        for (final Map.Entry<String, List<ArenaPedestalDraw.Share>> table : ArenaPedestalDraw.TABLES.entrySet())
        {
            final Set<ArenaPedestalDraw.Family> allowed = new HashSet<>();
            table.getValue().forEach(share -> allowed.add(share.family()));
            final Map<ArenaPedestalDraw.Family, Integer> counts = new HashMap<>();
            for (int i = 0; i < 2000; i++)
            {
                final String content = ArenaPedestalDraw.draw(table.getKey(), random);
                final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
                helper.assertTrue(family != null && allowed.contains(family), table.getKey() + " : contenu inattendu " + content);
                counts.merge(family, 1, Integer::sum);
            }
            helper.assertTrue(counts.keySet().equals(allowed), table.getKey() + " : familles jamais tirées, " + counts);
        }
        helper.succeed();
    }

    /** The Frenzy fills every empty crystal pedestal with the Boost of its size, never with an item or an effect. */
    @GameTest(template = "empty", batch = "arene_socles_frenesie")
    public static void frenzyRefillsWithBoostOnly(final GameTestHelper helper)
    {
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final List<ArenaDefinition.Pedestal> pedestals = new ArrayList<>();
        for (int i = 0; i < 40; i++)
        {
            pedestals.add(new ArenaDefinition.Pedestal(new BlockPos(3400 + i, 150, 3400), i % 2 == 0 ? ArenaPickups.CRYSTAL_SMALL : ArenaPickups.CRYSTAL_LARGE));
        }
        final BlockPos bonus = new BlockPos(3400, 150, 3402);
        pedestals.add(new ArenaDefinition.Pedestal(bonus, ArenaPickups.BONUS_SMALL));
        final ArenaDefinition arena = arena("test_socles_frenesie", portes, ArenaDefinition.Kind.OUVERTE, pedestals);
        ArenaPickups.forgetForTest(arena);
        try
        {
            for (int round = 0; round < 5; round++)
            {
                ArenaPickups.drainForTest(level, arena);
                helper.assertTrue(ArenaPickups.refillCrystals(level, arena) == 40, "socles à cristaux remplis : pas les 40");
                for (final ArenaDefinition.Pedestal pedestal : pedestals)
                {
                    final String content = ArenaPickups.content(arena, pedestal.pos());
                    if (pedestal.pos().equals(bonus))
                    {
                        helper.assertTrue("".equals(content), "la Frénésie a rempli un socle de bonus : " + content);
                    }
                    else
                    {
                        helper.assertTrue(ArenaPedestalDraw.refill(pedestal.type()).equals(content), "Frénésie : " + content + " sur un socle " + pedestal.type());
                    }
                }
            }
        }
        finally
        {
            ArenaPickups.forgetForTest(arena);
        }
        helper.succeed();
    }

    /** A pedestal marked fixed always comes back with its Boost; its neighbour, drawn, gives other things now and then. */
    @GameTest(template = "empty", batch = "arene_socles_fixe")
    public static void aFixedPedestalNeverDraws(final GameTestHelper helper)
    {
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos fixed = new BlockPos(3450, 150, 3400);
        final BlockPos drawn = new BlockPos(3452, 150, 3400);
        final ArenaDefinition arena = arena("test_socle_fixe", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(fixed, ArenaPickups.CRYSTAL_SMALL), new ArenaDefinition.Pedestal(drawn, ArenaPickups.CRYSTAL_SMALL)));
        ArenaPickups.fixForTest(arena, fixed);
        ArenaPickups.forgetForTest(arena);
        int others = 0;
        try
        {
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            for (int round = 0; round < 200; round++)
            {
                ArenaPickups.drainForTest(level, arena);
                ArenaPickups.advanceForTest(level, arena, respawn);
                helper.assertTrue(ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, fixed)),
                  "le socle fixe a tiré " + ArenaPickups.content(arena, fixed));
                if (!ArenaPedestalDraw.BOOST_SMALL.equals(ArenaPickups.content(arena, drawn)))
                {
                    others++;
                }
            }
        }
        finally
        {
            ArenaPickups.forgetForTest(arena);
        }
        helper.assertTrue(others > 0, "le socle tiré n'a jamais donné autre chose qu'un Boost en 200 tirages");
        helper.succeed();
    }
}
