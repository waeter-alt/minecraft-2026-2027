package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCooldowns;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKit;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaLoadout;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pedestals and crystals (mod/docs/mode-pvp.md, 5.1 and 5.2), with kits of vanilla items (the RPG mods are not on the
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
       "munition": {"objet": "minecraft:arrow", "depart": 16, "plafond": 32},
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:bow"}}]}""";
    private static final String MELEE_KIT = """
      {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0, "munition": {"recharge": true},
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}}]}""";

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
     * Pedestals put at the places of the file, without doubling; a crystal picked up by passing over it, as real
     * arrows, under the cap; its timer stopped without players, and the pedestal full again after its delay; a player
     * at the cap leaves it where it is.
     */
    @GameTest(template = "empty", batch = "arene_socles_ramassage", timeoutTicks = 400)
    public static void aCrystalIsPickedUpInPassingAndComesBack(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos crystal = new BlockPos(3100, 150, 3100);
        final BlockPos bonus = new BlockPos(3104, 150, 3100);
        final ArenaDefinition arena = arena("test_socles", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(crystal, ArenaPickups.CRYSTAL_SMALL), new ArenaDefinition.Pedestal(bonus, ArenaPickups.BONUS_SMALL)));
        // Fixed: a crystal every time, never an item or an effect (retours 1, point 10)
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
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, crystal)), "socle pas plein à l'ouverture");

            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 16, "munitions de départ : " + ArenaSessionTests.count(player, Items.ARROW));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, crystal)), "ramassé de loin");

            standOn(player, level, crystal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            final int expected = 16 + Config.ARENA_AMMO_SMALL.get();
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == expected, "flèches après le cristal : " + ArenaSessionTests.count(player, Items.ARROW));
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "socle pas vidé");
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
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, crystal)), "pas revenu après son délai");
            helper.assertTrue(ArenaPickups.entity(level, crystal).full(), "le socle revenu ne s'affiche pas plein");

            // At the cap: the crystal stays on its pedestal
            while (ArenaLoadout.applyCrystal(player, true))
            {
                // up to the cap
            }
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 32, "plafond dépassé : " + ArenaSessionTests.count(player, Items.ARROW));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, crystal)), "pris au plafond");
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 32, "munitions au-delà du plafond");
            cleanup.run();
            helper.succeed();
        }));
    }

    /** A melee kit: a crystal shortens its cooldowns, a quarter for a small one, all of it for a large one. */
    @GameTest(template = "empty", batch = "arene_socles_recharge")
    public static void aMeleeKitsCrystalShortensItsCooldowns(final GameTestHelper helper)
    {
        kit(MELEE_KIT);
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        step(() -> done(player), () -> {
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaLoadout.current(player).recharge(), "le kit de test n'est pas de mêlée");
            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 200,
              "recharge vanilla illisible : " + ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL));
            helper.assertTrue(ArenaLoadout.applyCrystal(player, false), "petit cristal refusé par un kit de mêlée");
            final int small = ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL);
            helper.assertTrue(small == 150, "petit cristal : " + small + " ticks au lieu de 150");
            helper.assertTrue(ArenaLoadout.applyCrystal(player, true), "gros cristal refusé");
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 0 && !player.getCooldowns().isOnCooldown(Items.ENDER_PEARL),
              "gros cristal : la recharge reste");
            InterregneMod.LOGGER.info("Arène, test : recharges de Spell Engine {}", ArenaCooldowns.spellsReadable() ? "lisibles" : "ILLISIBLES (repli vanilla)");
            helper.assertTrue(ArenaCooldowns.spellsReadable(), "Spell Engine est chargé mais ses recharges sont illisibles");
        });
        done(player);
        helper.succeed();
    }

    /**
     * A golden pedestal keeps what it held: the rare item taken, its crystal is still there; one turned golden while
     * empty goes on coming back under the gold, and shows its crystal once the rare item is gone (defect of lots 1 to 4).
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

            // Full, then golden: the rare item first, the crystal still under it
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle ne devient pas doré");
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "pas doré : " + ArenaPickups.content(arena, pedestal));
            standOn(player, level, pedestal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 1, "objet rare pas donné");
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, pedestal)),
              "le cristal du socle doré est perdu : " + ArenaPickups.content(arena, pedestal));
            final ArenaPedestalBlockEntity shown = ArenaPickups.entity(level, pedestal);
            helper.assertTrue(shown != null && shown.full() && shown.display().equals("interregne:arena_crystal_small"),
              "le socle ne montre pas son cristal après l'objet rare : " + (shown == null ? "aucun" : shown.display()));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 16 + Config.ARENA_AMMO_SMALL.get(),
              "le cristal resté n'a pas donné ses flèches : " + ArenaSessionTests.count(player, Items.ARROW));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "socle pas vidé par le cristal");

            // Empty, then golden: the crystal comes back under the gold at its usual time
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            ArenaPickups.advanceForTest(level, arena, respawn / 2);
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle vide ne devient pas doré");
            ArenaPickups.advanceForTest(level, arena, respawn - respawn / 2);
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "l'objet rare n'est plus montré");
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 2, "second objet rare pas donné");
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, pedestal)),
              "le cristal revenu sous l'or manque : " + ArenaPickups.content(arena, pedestal));
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A melee kit with no cooldown running leaves the crystal on its pedestal (it would shorten nothing), and takes it
     * once a cooldown runs (defect of lots 1 to 4).
     */
    @GameTest(template = "empty", batch = "arene_socles_sans_recharge", timeoutTicks = 400)
    public static void crystalStaysWithoutCooldown(final GameTestHelper helper)
    {
        kit(MELEE_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos pedestal = new BlockPos(3250, 150, 3100);
        final ArenaDefinition arena = arena("test_socle_recharge", portes, ArenaDefinition.Kind.OUVERTE,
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
            helper.assertTrue(ArenaLoadout.current(player).recharge(), "le kit de test n'est pas de mêlée");
            helper.assertFalse(ArenaCooldowns.anyRunning(player), "une recharge court déjà à l'entrée");
            helper.assertFalse(ArenaLoadout.applyCrystal(player, false), "cristal pris sans recharge en cours");

            standOn(player, level, pedestal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, pedestal)),
              "cristal consommé sans recharge en cours : " + ArenaPickups.content(arena, pedestal));

            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            helper.assertTrue(ArenaCooldowns.anyRunning(player), "la recharge de la perle n'est pas vue");
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "cristal pas pris avec une recharge en cours");
            helper.assertTrue(ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL) == 150,
              "recharge après le cristal : " + ArenaCooldowns.itemLeft(player, Items.ENDER_PEARL));
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A victim drops half their arrows in small crystals, counted before the kit is cleared, for 30 s on the ground;
     * another player touching one gets arrows, never the crystal itself.
     */
    @GameTest(template = "empty", batch = "arene_socles_lacher", timeoutTicks = 400)
    public static void aVictimsCrystalsTurnIntoTheTouchersAmmunition(final GameTestHelper helper)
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
            ArenaLoadout.applyCrystal(victim, false);
            helper.assertTrue(ArenaSessionTests.count(victim, Items.ARROW) == 21, "munitions de la victime : " + ArenaSessionTests.count(victim, Items.ARROW));
            victim.invulnerableTime = 0;
            victim.hurt(victim.damageSources().genericKill(), 1000);
            helper.assertTrue(ArenaDeath.isDead(victim), "pas en mort d'arène");
            // The dead are moved where nobody sees them: the crystals fall where the victim stood
            final List<ItemEntity> dropped = level.getEntities(EntityType.ITEM, new AABB(stood).inflate(4),
              item -> item.getItem().getItem() instanceof ArenaCrystalItem);
            final int crystals = dropped.stream().mapToInt(item -> item.getItem().getCount()).sum();
            helper.assertTrue(crystals == 2, "cristaux lâchés : " + crystals + " au lieu de 2 (moitié de 21 en cristaux de 5)");
            helper.assertTrue(dropped.stream().allMatch(item -> item.lifespan == ArenaPickups.DROPPED_LIFESPAN), "durée de vie au sol : pas 30 s");
            helper.assertTrue(ArenaSessionTests.count(victim, ArenaPickupParts.CRYSTAL_SMALL.get()) == 0, "cristal resté sur la victime");

            for (final ItemEntity item : dropped)
            {
                item.setNoPickUpDelay();
                item.playerTouch(toucher);
            }
            helper.assertTrue(ArenaSessionTests.count(toucher, Items.ARROW) == 16 + 2 * Config.ARENA_AMMO_SMALL.get(),
              "flèches du ramasseur : " + ArenaSessionTests.count(toucher, Items.ARROW));
            helper.assertTrue(ArenaSessionTests.count(toucher, ArenaPickupParts.CRYSTAL_SMALL.get()) == 0, "le cristal est entré dans l'inventaire");
            helper.assertTrue(dropped.stream().allMatch(ItemEntity::isRemoved), "cristal resté au sol après conversion");

            // A fall into the void drops nothing: the crystals would follow the victim down there
            toucher.invulnerableTime = 0;
            toucher.hurt(toucher.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(toucher), "le ramasseur n'est pas en mort d'arène");
            helper.assertTrue(level.getEntities(EntityType.ITEM, new AABB(stood).inflate(4), item -> item.getItem().getItem() instanceof ArenaCrystalItem).isEmpty(),
              "cristaux lâchés à une chute dans le vide");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> {
                cleanup.run();
                helper.succeed();
            });
        }));
    }

    /** Arrows shot in an arena are never picked up again (the cap would mean nothing); elsewhere they are. */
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
    // Retours 1, point 10: one draw in two is an item or an effect

    /**
     * A thousand draws per type, with a fixed seed: crystals and small bonuses give an item or an effect 440 to 560
     * times, each of the ten at least 25 times, ammunition of their size otherwise; a big bonus stays a Rage or a Shield.
     */
    @GameTest(template = "empty", batch = "arene_socles_tirage")
    public static void pedestalsDrawHalfItemsOnAThousandDraws(final GameTestHelper helper)
    {
        final RandomSource random = RandomSource.create(20261211);
        for (final String type : List.of(ArenaPickups.CRYSTAL_SMALL, ArenaPickups.CRYSTAL_LARGE, ArenaPickups.BONUS_SMALL))
        {
            final Map<String, Integer> counts = new HashMap<>();
            int items = 0;
            for (int i = 0; i < 1000; i++)
            {
                final String content = ArenaPickups.draw(type, random, 0.5);
                if (ArenaPickups.DRAWS.contains(content))
                {
                    items++;
                    counts.merge(content, 1, Integer::sum);
                }
                else
                {
                    final String ammo = ArenaPickups.CRYSTAL_LARGE.equals(type) ? ArenaPickups.CRYSTAL_LARGE : ArenaPickups.CRYSTAL_SMALL;
                    helper.assertTrue(ammo.equals(content), type + " : munitions inattendues " + content);
                }
            }
            helper.assertTrue(items >= 440 && items <= 560, type + " : " + items + " objets ou effets sur 1 000");
            for (final String content : ArenaPickups.DRAWS)
            {
                helper.assertTrue(counts.getOrDefault(content, 0) >= 25, type + " : " + content + " tiré " + counts.getOrDefault(content, 0) + " fois");
            }
        }
        for (int i = 0; i < 1000; i++)
        {
            final String big = ArenaPickups.draw(ArenaPickups.BONUS_LARGE, random, 0.5);
            helper.assertTrue(Set.of("rage", "bouclier").contains(big), "gros bonus : " + big);
        }
        helper.succeed();
    }

    /** The Frenzy fills every empty crystal pedestal with ammunition, never with an item or an effect. */
    @GameTest(template = "empty", batch = "arene_socles_frenesie")
    public static void frenzyRefillsWithAmmoOnly(final GameTestHelper helper)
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
                        helper.assertTrue(pedestal.type().equals(content), "Frénésie : " + content + " sur un socle " + pedestal.type());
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

    /** A pedestal marked fixed always comes back with its crystal; its neighbour, drawn, gives items now and then. */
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
        int items = 0;
        try
        {
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            for (int round = 0; round < 200; round++)
            {
                ArenaPickups.drainForTest(level, arena);
                ArenaPickups.advanceForTest(level, arena, respawn);
                helper.assertTrue(ArenaPickups.CRYSTAL_SMALL.equals(ArenaPickups.content(arena, fixed)),
                  "le socle fixe a tiré " + ArenaPickups.content(arena, fixed));
                if (ArenaPickups.DRAWS.contains(ArenaPickups.content(arena, drawn)))
                {
                    items++;
                }
            }
        }
        finally
        {
            ArenaPickups.forgetForTest(arena);
        }
        helper.assertTrue(items > 0, "le socle tiré n'a jamais donné d'objet ni d'effet en 200 tirages");
        helper.succeed();
    }
}
