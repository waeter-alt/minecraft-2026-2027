package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKit;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
     * Pedestals put at the places of the file, without doubling; a fixed crystal pedestal holds a red heart, shown as the
     * heart in its colour; picked up by passing over it, even at full health and fed; its timer stopped without players,
     * and the pedestal full again after its delay.
     */
    @GameTest(template = "empty", batch = "arene_socles_ramassage", timeoutTicks = 400)
    public static void aHeartIsPickedUpInPassingAndComesBack(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos crystal = new BlockPos(3100, 150, 3100);
        final BlockPos bonus = new BlockPos(3104, 150, 3100);
        final ArenaDefinition arena = arena("test_socles", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(crystal, ArenaPickups.CRYSTAL_SMALL), new ArenaDefinition.Pedestal(bonus, ArenaPickups.BONUS_SMALL)));
        // Fixed: a red heart every time, never drawn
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
            helper.assertTrue(shown != null && shown.full() && shown.display().equals("interregne:arena_heart"),
              "le socle n'affiche pas son cœur : " + (shown == null ? "aucun" : shown.display()));
            helper.assertTrue(shown.color() == ArenaPedestalDraw.Family.COEUR.color, "le socle de cœur n'est pas rouge : " + Integer.toHexString(shown.color()));
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, crystal)), "socle pas plein à l'ouverture");

            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit donne des flèches : " + ArenaSessionTests.count(player, Items.ARROW));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, crystal)), "ramassé de loin");

            // Taken even with nothing to heal nor to feed
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20);
            standOn(player, level, crystal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "cœur laissé vie et faim pleines");
            helper.assertTrue(player.getFoodData().getSaturationLevel() == 20, "saturation au-delà de 20 : " + player.getFoodData().getSaturationLevel());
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
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, crystal)), "pas revenu après son délai");
            helper.assertTrue(ArenaPickups.entity(level, crystal).full(), "le socle revenu ne s'affiche pas plein");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * The red heart: from 4 health to 14, a full hunger bar and 8 saturation. The golden heart: exactly what a witness
     * gets from eating a real golden apple, from the same starting point. Both taken at full health and fed.
     */
    @GameTest(template = "empty", batch = "arene_socles_coeurs", timeoutTicks = 400)
    public static void theHeartsHealAndFeed(final GameTestHelper helper)
    {
        kit(ARCHER_KIT);
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos pedestal = new BlockPos(3250, 150, 3100);
        final ArenaDefinition arena = arena("test_socle_coeurs", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(pedestal, ArenaPickups.CRYSTAL_SMALL)));
        ArenaPickups.fixForTest(arena, pedestal);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ServerPlayer witness = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickups.forgetForTest(arena);
            clear(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, 0, 1));
            level.setChunkForced(pedestal.getX() >> 4, pedestal.getZ() >> 4, false);
            ArenaSessionTests.leave(witness);
            done(player);
        };
        whenLoaded(helper, level, pedestal, 200, () -> step(cleanup, () -> {
            floor(level, pedestal.offset(-1, -1, -1), pedestal.offset(1, -1, 1));
            ArenaPickups.forgetForTest(arena);
            ArenaPickups.place(level, arena);
            ArenaSessionTests.enter(helper, player);
            standOn(player, level, pedestal);

            ArenaPickups.setForTest(level, arena, pedestal, ArenaPedestalDraw.HEART);
            starve(player);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "cœur rouge pas pris");
            helper.assertTrue(player.getHealth() == 14, "cœur rouge : " + player.getHealth() + " PV au lieu de 14");
            helper.assertTrue(player.getFoodData().getFoodLevel() == 20, "faim pas pleine : " + player.getFoodData().getFoodLevel());
            helper.assertTrue(player.getFoodData().getSaturationLevel() == 8, "saturation : " + player.getFoodData().getSaturationLevel());

            ArenaPickups.setForTest(level, arena, pedestal, ArenaPedestalDraw.GOLDEN_HEART);
            helper.assertTrue(ArenaPickups.entity(level, pedestal).display().equals("interregne:arena_heart_gold"),
              "le socle ne montre pas le cœur doré : " + ArenaPickups.entity(level, pedestal).display());
            helper.assertTrue(ArenaPickups.entity(level, pedestal).color() == ArenaPedestalDraw.color(ArenaPedestalDraw.GOLDEN_HEART),
              "le faisceau du cœur doré n'est pas jaune");
            player.removeAllEffects();
            starve(player);
            starve(witness);
            new ItemStack(Items.GOLDEN_APPLE).finishUsingItem(witness.serverLevel(), witness);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "cœur doré pas pris");
            helper.assertTrue(player.getHealth() == witness.getHealth(), "cœur doré : " + player.getHealth() + " PV, la pomme " + witness.getHealth());
            helper.assertTrue(player.getFoodData().getFoodLevel() == witness.getFoodData().getFoodLevel()
                && player.getFoodData().getSaturationLevel() == witness.getFoodData().getSaturationLevel(),
              "cœur doré : faim " + player.getFoodData().getFoodLevel() + " / " + player.getFoodData().getSaturationLevel()
                + ", la pomme " + witness.getFoodData().getFoodLevel() + " / " + witness.getFoodData().getSaturationLevel());
            helper.assertTrue(player.getAbsorptionAmount() == witness.getAbsorptionAmount() && player.getAbsorptionAmount() > 0,
              "cœur doré : absorption " + player.getAbsorptionAmount() + ", la pomme " + witness.getAbsorptionAmount());
            helper.assertTrue(effects(player).equals(effects(witness)), "cœur doré : effets " + effects(player) + ", la pomme " + effects(witness));

            // At full health and fed, both are still taken
            for (final String content : List.of(ArenaPedestalDraw.HEART, ArenaPedestalDraw.GOLDEN_HEART))
            {
                ArenaPickups.setForTest(level, arena, pedestal, content);
                player.setHealth(player.getMaxHealth());
                player.getFoodData().setFoodLevel(20);
                player.getFoodData().setSaturation(20);
                ArenaPickups.pickupsForTest(level, arena, List.of(player));
                helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), content + " laissé vie et faim pleines");
            }
            cleanup.run();
            helper.succeed();
        }));
    }

    /** 4 health, 8 hunger, no saturation. */
    private static void starve(final ServerPlayer player)
    {
        player.setHealth(4);
        player.getFoodData().setFoodLevel(8);
        player.getFoodData().setSaturation(0);
    }

    private static Map<String, String> effects(final ServerPlayer player)
    {
        final Map<String, String> effects = new HashMap<>();
        for (final MobEffectInstance effect : player.getActiveEffects())
        {
            effects.put(effect.getDescriptionId(), effect.getAmplifier() + "/" + effect.getDuration());
        }
        return effects;
    }

    /**
     * A golden pedestal keeps what it held: the rare item taken, its heart is still there; one turned golden while empty
     * goes on coming back under the gold, and shows its heart once the rare item is gone (defect of lots 1 to 4).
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

            // Full, then golden: the rare item first, the heart still under it
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle ne devient pas doré");
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "pas doré : " + ArenaPickups.content(arena, pedestal));
            standOn(player, level, pedestal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 1, "objet rare pas donné");
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, pedestal)),
              "le cœur du socle doré est perdu : " + ArenaPickups.content(arena, pedestal));
            final ArenaPedestalBlockEntity shown = ArenaPickups.entity(level, pedestal);
            helper.assertTrue(shown != null && shown.full() && shown.display().equals("interregne:arena_heart"),
              "le socle ne montre pas son cœur après l'objet rare : " + (shown == null ? "aucun" : shown.display()));
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "socle pas vidé du cœur");

            // Empty, then golden: the heart comes back under the gold at its usual time
            final int respawn = ArenaPickups.respawnTicks(ArenaPickups.CRYSTAL_SMALL);
            ArenaPickups.advanceForTest(level, arena, respawn / 2);
            helper.assertTrue(ArenaPickups.forceGold(level, arena), "le socle vide ne devient pas doré");
            ArenaPickups.advanceForTest(level, arena, respawn - respawn / 2);
            helper.assertTrue(ArenaPickups.content(arena, pedestal).startsWith("dore:"), "l'objet rare n'est plus montré");
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 2, "second objet rare pas donné");
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, pedestal)),
              "le cœur revenu sous l'or manque : " + ArenaPickups.content(arena, pedestal));
            cleanup.run();
            helper.succeed();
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

    /** Each pedestal type draws only its families, never ammunition; a big bonus stays Rage or Shield. */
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
                final String content = ArenaPedestalDraw.draw(table.getKey(), random, 25);
                final ArenaPedestalDraw.Family family = ArenaPedestalDraw.family(content);
                helper.assertTrue(family != null && allowed.contains(family), table.getKey() + " : contenu inattendu " + content);
                counts.merge(family, 1, Integer::sum);
            }
            helper.assertTrue(counts.keySet().equals(allowed), table.getKey() + " : familles jamais tirées, " + counts);
        }
        helper.succeed();
    }

    /** The Frenzy fills every empty crystal pedestal with a red heart, never with an item or an effect. */
    @GameTest(template = "empty", batch = "arene_socles_frenesie")
    public static void frenzyRefillsWithHeartsOnly(final GameTestHelper helper)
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
                helper.assertTrue(ArenaPickups.refillCrystals(level, arena) == 40, "socles à cœurs remplis : pas les 40");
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

    /** A pedestal marked fixed always comes back with its heart; its neighbour, drawn, gives other things now and then. */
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
                helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, fixed)),
                  "le socle fixe a tiré " + ArenaPickups.content(arena, fixed));
                if (!ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, drawn)))
                {
                    others++;
                }
            }
        }
        finally
        {
            ArenaPickups.forgetForTest(arena);
        }
        helper.assertTrue(others > 0, "le socle tiré n'a jamais donné autre chose qu'un cœur rouge en 200 tirages");
        helper.succeed();
    }
}
