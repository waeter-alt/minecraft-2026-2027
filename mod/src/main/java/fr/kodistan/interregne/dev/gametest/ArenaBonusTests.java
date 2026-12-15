package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The bonuses (mod/docs/mode-pvp.md, 5.3 and 5.4): every modifier gone at the end, at an
 * arena death and at the exit; the Rage in a corridor of 2 blocks, never choking and never taller than the corridor;
 * the Shield gone once empty.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBonusTests
{
    /** A player's spawn invulnerability after joining, then a little margin (see ArenaCombatTests). */
    private static final int JOINED = 65;
    private static final String KIT = """
      {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0,
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}}]}""";

    private ArenaBonusTests()
    {
    }

    private static void applyAll(final GameTestHelper helper, final ServerPlayer player)
    {
        for (final String type : ArenaBonuses.TYPES)
        {
            helper.assertTrue(ArenaBonuses.apply(player, type), "bonus refusé : " + type);
        }
    }

    private static void noneLeft(final GameTestHelper helper, final ServerPlayer player, final String when)
    {
        final List<ResourceLocation> left = ArenaBonuses.modifiersLeft(player);
        helper.assertTrue(left.isEmpty(), when + " : modificateurs restés " + left);
        helper.assertTrue(ArenaBonuses.activeTypes(player) == null, when + " : bonus encore actifs " + ArenaBonuses.activeTypes(player));
        helper.assertTrue(Math.abs(player.getScale() - 1) < 1e-6, when + " : taille " + player.getScale());
        helper.assertTrue(player.getAbsorptionAmount() <= 0, when + " : absorption " + player.getAbsorptionAmount());
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** All four at once, then gone at their end; again, then gone at an arena death; again, then gone at the exit. */
    @GameTest(template = "empty", batch = "arene_bonus_retrait", timeoutTicks = 400)
    public static void everyModifierGoesAtTheEndAtDeathAndAtTheExit(final GameTestHelper helper)
    {
        ArenaPickupTests.kit(KIT);
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> ArenaPickupTests.done(player);
        ArenaPickupTests.step(cleanup, () -> {
            ArenaSessionTests.enter(helper, player);
            applyAll(helper, player);
            helper.assertTrue(player.getAbsorptionAmount() >= Config.ARENA_SHIELD_AMOUNT.get(), "pas de bouclier : " + player.getAbsorptionAmount());
            helper.assertTrue(ArenaBonuses.modifiersLeft(player).size() >= 6, "modificateurs posés : " + ArenaBonuses.modifiersLeft(player));
        });
        helper.runAfterDelay(25, () -> ArenaPickupTests.step(cleanup, () -> {
            helper.assertTrue(player.getScale() > 1.45, "la Rage ne fait pas grandir en une seconde : " + player.getScale());
            ArenaBonuses.advanceForTest(player, Math.max(ArenaBonuses.duration(ArenaBonuses.HASTE), ArenaBonuses.duration(ArenaBonuses.RAGE)));
            noneLeft(helper, player, "à la fin");

            applyAll(helper, player);
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(player), "pas en mort d'arène");
            noneLeft(helper, player, "à la mort");
        }));
        helper.runAfterDelay(25 + Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> ArenaPickupTests.step(cleanup, () -> {
            helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu");
            applyAll(helper, player);
            ArenaSessions.exit(player, true);
            noneLeft(helper, player, "à la sortie");
            helper.assertFalse(ArenaBonuses.apply(player, ArenaBonuses.RAGE), "bonus donné hors de l'arène");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * Grown to its full size in the open, then into a corridor of 2 blocks: shrunk at once under the ceiling, never in
     * a block, and the choking damage cancelled; once the Rage is gone, the same damage hurts (the cancel is the Rage's).
     */
    @GameTest(template = "empty", batch = "arene_bonus_couloir", timeoutTicks = 400)
    public static void theRageInACorridorOfTwoBlocksNeverChokes(final GameTestHelper helper)
    {
        ArenaPickupTests.kit(KIT);
        final ArenaDefinition portes = ArenaSessionTests.openPlain(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        // Inside the box of Les Portes (empty in the GameTests), above mortSous: out of the box is a death (ArenaBounds)
        final BlockPos inside = new BlockPos(-40, 90, -40);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickupTests.clear(level, inside.offset(-1, -1, -3), inside.offset(1, 2, 3));
            ArenaPickupTests.clear(level, inside.offset(-2, 0, 6), inside.offset(2, 5, 10));
            level.setChunkForced(inside.getX() >> 4, inside.getZ() >> 4, false);
            ArenaPickupTests.done(player);
        };
        ArenaPickupTests.step(cleanup, () -> ArenaSessionTests.enter(helper, player));
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.whenLoaded(helper, level, inside, 200, () -> ArenaPickupTests.step(cleanup, () -> {
            // A corridor one block wide, two blocks high, along z
            ArenaPickupTests.floor(level, inside.offset(-1, -1, -3), inside.offset(1, -1, 3));
            ArenaPickupTests.floor(level, inside.offset(-1, 2, -3), inside.offset(1, 2, 3));
            ArenaPickupTests.floor(level, inside.offset(-1, 0, -3), inside.offset(-1, 1, 3));
            ArenaPickupTests.floor(level, inside.offset(1, 0, -3), inside.offset(1, 1, 3));
            // Grows in a cleared spot 8 blocks from the corridor: where the arena puts the player, and other tests' leftovers
            // (end stone walls), may leave less than a full-size giant's 3.96 blocks (rageScale 2.2 since 2026-12-15)
            ArenaPickupTests.clear(level, inside.offset(-2, 0, 6), inside.offset(2, 5, 10));
            player.teleportTo(level, inside.getX() + 0.5, inside.getY(), inside.getZ() + 8.5, 0, 0);
            helper.assertTrue(ArenaBonuses.apply(player, ArenaBonuses.RAGE), "Rage refusée");
            helper.runAfterDelay(30, () -> ArenaPickupTests.step(cleanup, () -> {
                helper.assertTrue(player.getScale() > 1.45, "pas grandi dehors : " + player.getScale() + " à " + player.position());
                player.teleportTo(level, inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5, 0, 0);
                helper.runAfterDelay(3, () -> ArenaPickupTests.step(cleanup, () -> inCorridor(helper, level, player, cleanup)));
            }));
        })));
    }

    private static void inCorridor(final GameTestHelper helper, final ServerLevel level, final ServerPlayer player, final Runnable cleanup)
    {
        helper.assertTrue(ArenaBonuses.active(player, ArenaBonuses.RAGE), "la Rage s'est arrêtée");
        helper.assertTrue(player.getBbHeight() <= 2.0, "plus haut que le couloir : " + player.getBbHeight());
        helper.assertTrue(level.noBlockCollision(player, player.getBoundingBox().deflate(1e-3)), "dans un bloc : " + player.getBoundingBox());
        player.invulnerableTime = 0;
        final float before = player.getHealth();
        player.hurt(player.damageSources().inWall(), 4);
        helper.assertTrue(player.getHealth() == before, "étouffé pendant la Rage : " + before + " → " + player.getHealth());

        ArenaBonuses.clear(player);
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().inWall(), 4);
        helper.assertTrue(player.getHealth() < before, "témoin : l'étouffement ne blesse pas non plus sans la Rage, le test ne prouve rien");
        cleanup.run();
        helper.succeed();
    }

    /** The Shield: absorbs, then goes once empty, its absorption ceiling with it. */
    @GameTest(template = "empty", batch = "arene_bonus_bouclier", timeoutTicks = 200)
    public static void theShieldGoesOnceEmpty(final GameTestHelper helper)
    {
        ArenaPickupTests.kit(KIT);
        ArenaSessionTests.openPlain(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> ArenaPickupTests.done(player);
        ArenaPickupTests.step(cleanup, () -> ArenaSessionTests.enter(helper, player));
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            helper.assertTrue(ArenaBonuses.apply(player, ArenaBonuses.SHIELD), "Bouclier refusé");
            final float health = player.getHealth();
            final float shield = player.getAbsorptionAmount();
            helper.assertTrue(shield >= Config.ARENA_SHIELD_AMOUNT.get(), "absorption : " + shield);
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().generic(), 6);
            helper.assertTrue(player.getHealth() == health && player.getAbsorptionAmount() < shield, "le bouclier n'absorbe pas");
            while (player.getAbsorptionAmount() > 0)
            {
                player.invulnerableTime = 0;
                player.hurt(player.damageSources().generic(), 6);
            }
        }));
        helper.runAfterDelay(JOINED + 3, () -> ArenaPickupTests.step(cleanup, () -> {
            helper.assertFalse(ArenaBonuses.active(player, ArenaBonuses.SHIELD), "le bouclier vide reste actif");
            helper.assertTrue(ArenaBonuses.modifiersLeft(player).isEmpty(), "plafond d'absorption resté : " + ArenaBonuses.modifiersLeft(player));
            cleanup.run();
            helper.succeed();
        }));
    }

}
