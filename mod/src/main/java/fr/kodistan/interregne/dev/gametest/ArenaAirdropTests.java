package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdrops;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Airdrops (mod/docs/mode-pvp.md, 5.7): only in an open arena, at one of its zones after the light; a right click on
 * the crate gives the rare item at once, nothing beyond 3 blocks, and a blow during the reveal takes nothing back. One airdrop at a time on the server: each test is its own batch, so none runs beside another.
 * The rare item is a nether star here: the bat and the banner are other features' (ArenaRewards).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaAirdropTests
{
    /** A player's spawn invulnerability after joining (ServerPlayer.spawnInvulnerableTime), then a little margin. */
    private static final int JOINED = 65;
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();

    private ArenaAirdropTests()
    {
    }

    private static ServerLevel level(final GameTestHelper helper, final ArenaDefinition arena)
    {
        return ArenaImporter.level(helper.getLevel().getServer(), arena);
    }

    /** The same arena, closed. */
    private static ArenaDefinition closed(final ArenaDefinition arena)
    {
        return new ArenaDefinition(arena.id(), arena.active(), arena.name(), arena.dimension(), arena.version(), ArenaDefinition.Kind.FERMEE,
          arena.box(), arena.layers(), arena.spawns(), arena.counters(), arena.pedestals(), arena.dropZones(), arena.deathView(),
          arena.objectives(), arena.deathBelow(), arena.welcome(), arena.ground());
    }

    private static ServerPlayer fighter(final GameTestHelper helper, final Integer colony)
    {
        final ServerPlayer player = player(helper);
        if (colony != null)
        {
            final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
            officer.setColonyManager(true);
            COLONIES.put(player.getUUID(), colony(colony, officer));
        }
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    /** A crate on the ground, two blocks east of the player, holding a nether star. */
    private static ArenaCrateEntity crateBeside(final GameTestHelper helper, final ArenaDefinition arena, final ServerPlayer player)
    {
        ArenaAirdrops.overrideRewardsForTest(random -> new ItemStack(Items.NETHER_STAR));
        final ArenaCrateEntity crate = ArenaAirdrops.place(player.serverLevel(), arena, player.blockPosition().east(2), true);
        helper.assertTrue(crate != null, "coffre non posé");
        return crate;
    }

    private static void done(final ServerPlayer... players)
    {
        ArenaAirdrops.clear();
        ArenaAirdrops.overrideRewardsForTest(null);
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
    }

    /** Runs a step; a failure there still clears the airdrop and takes the players out. */
    private static void step(final Runnable body, final ServerPlayer... players)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            done(players);
            throw e;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** A closed arena never gets one; the open one does, at one of its zones, and the crate comes after the light. */
    @GameTest(template = "empty", batch = "arene_largage_ouverte", timeoutTicks = ArenaAirdrops.BEAM_TICKS + 100)
    public static void onlyAnOpenArenaGetsAnAirdropAtOneOfItsZones(final GameTestHelper helper)
    {
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = level(helper, arena);
        final ServerPlayer player = player(helper);
        enter(helper, player);
        step(() -> {
            helper.assertTrue(arena.kind() == ArenaDefinition.Kind.OUVERTE && !arena.dropZones().isEmpty(), "Les Portes ne sont pas une arène ouverte avec des zones");
            helper.assertFalse(ArenaAirdrops.dropsIn(closed(arena)), "une arène fermée attend des largages");
            helper.assertTrue(ArenaAirdrops.launch(level, closed(arena)) == null, "largage lancé dans une arène fermée");
            helper.assertFalse(ArenaAirdrops.launch(level, closed(arena), player.blockPosition()), "largage lancé dans une arène fermée");
            helper.assertTrue(ArenaAirdrops.zone() == null, "un largage est en cours après les refus");
            final BlockPos zone = ArenaAirdrops.launch(level, arena);
            helper.assertTrue(zone != null && arena.dropZones().contains(zone), "zone hors du fichier : " + zone);
            // The rest at a zone beside the player, whose chunk is loaded: the crate must appear there after the light
            helper.assertTrue(ArenaAirdrops.launch(level, arena, player.blockPosition().east(3)), "largage refusé dans l'arène ouverte");
            helper.assertTrue(ArenaAirdrops.crate() == null, "coffre avant la fin de la colonne de lumière");
        }, player);
        helper.runAfterDelay(ArenaAirdrops.BEAM_TICKS + 20, () -> step(() -> {
            final ArenaCrateEntity crate = ArenaAirdrops.crate();
            helper.assertTrue(crate != null && !crate.isRemoved(), "pas de coffre après la colonne de lumière");
            final BlockPos zone = player.blockPosition().east(3);
            helper.assertTrue(crate.getBlockX() == zone.getX() && crate.getBlockZ() == zone.getZ(), "coffre hors de la zone : " + crate.blockPosition());
            helper.assertTrue(crate.getY() > zone.getY(), "le coffre n'arrive pas du ciel : Y" + crate.getY());
            done(player);
            helper.succeed();
        }, player));
    }

    /** A right click on the crate (its interaction, as the client sends it): the item is in the inventory at once, the crate gone. */
    @GameTest(template = "empty", batch = "arene_largage_clic", timeoutTicks = 100)
    public static void aRightClickOpensTheCrateAndGivesTheItemAtOnce(final GameTestHelper helper)
    {
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer player = player(helper);
        enter(helper, player);
        final ArenaCrateEntity crate = crateBeside(helper, arena, player);
        step(() -> {
            crate.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 1, "objet rare pas donné au clic");
            helper.assertTrue(crate.isRemoved(), "coffre toujours là après le clic");
            helper.assertTrue(ArenaAirdrops.crate() == null, "coffre encore suivi après l'ouverture");
            done(player);
            helper.succeed();
        }, player);
    }

    /** Beyond 3 blocks a right click opens nothing: nothing given, the crate stays. */
    @GameTest(template = "empty", batch = "arene_largage_loin", timeoutTicks = 100)
    public static void beyondReachTheCrateStaysShut(final GameTestHelper helper)
    {
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer player = player(helper);
        enter(helper, player);
        final ArenaCrateEntity crate = crateBeside(helper, arena, player);
        step(() -> {
            player.teleportTo(crate.getX() + ArenaAirdrops.REACH + 3, crate.getY(), crate.getZ());
            helper.assertFalse(ArenaAirdrops.open(player, crate), "coffre ouvert de trop loin");
            helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 0, "objet donné de trop loin");
            helper.assertFalse(crate.isRemoved(), "coffre retiré sans ouverture");
            done(player);
            helper.succeed();
        }, player);
    }

    /** The item is the player's from the click: an enemy's blow during the reveal's second takes nothing back. */
    @GameTest(template = "empty", batch = "arene_largage_coup", timeoutTicks = JOINED + 100)
    public static void aBlowDuringTheRevealTakesNothingBack(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer opener = fighter(helper, 9_601);
        final ServerPlayer enemy = fighter(helper, 9_602);
        final ServerPlayer[] all = {opener, enemy};
        helper.runAfterDelay(JOINED, () -> step(() -> {
            final ArenaCrateEntity crate = crateBeside(helper, arena, opener);
            helper.assertTrue(ArenaAirdrops.open(opener, crate), "le coffre ne s'ouvre pas");
        }, all));
        helper.runAfterDelay(JOINED + 5, () -> step(() -> {
            opener.invulnerableTime = 0;
            final float before = opener.getHealth();
            opener.hurt(opener.damageSources().playerAttack(enemy), 4);
            helper.assertTrue(opener.getHealth() < before, "le coup ennemi ne blesse pas");
        }, all));
        helper.runAfterDelay(JOINED + 25, () -> step(() -> {
            helper.assertTrue(opener.getInventory().countItem(Items.NETHER_STAR) == 1, "objet perdu après un coup pendant la révélation");
            done(all);
            helper.succeed();
        }, all));
    }

    /**
     * An unopened crate stays while the next airdrop's light rises and while its crate falls, and can still be opened
     * then; it goes only when the new crate lands (defect of lots 1 to 4).
     */
    @GameTest(template = "empty", batch = "arene_largage_ancien", timeoutTicks = ArenaAirdrops.BEAM_TICKS + 500)
    public static void oldCrateStaysUntilTheNewOneLands(final GameTestHelper helper)
    {
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = level(helper, arena);
        final ServerPlayer player = player(helper);
        enter(helper, player);
        final BlockPos zone = new BlockPos(3300, 150, 3300);
        final BlockPos oldAt = zone.east(3);
        final Runnable unforce = () -> {
            ArenaPickupTests.clear(level, zone.offset(-2, -1, -2), zone.offset(5, -1, 2));
            level.setChunkForced(zone.getX() >> 4, zone.getZ() >> 4, false);
        };
        ArenaPickupTests.whenLoaded(helper, level, zone, 200, () -> checked(unforce, player, () -> {
            ArenaPickupTests.floor(level, zone.offset(-2, -1, -2), zone.offset(5, -1, 2));
            ArenaAirdrops.overrideRewardsForTest(random -> new ItemStack(Items.NETHER_STAR));
            final ArenaCrateEntity old = ArenaAirdrops.place(level, arena, oldAt, true);
            helper.assertTrue(old != null, "ancien coffre non posé");
            helper.assertTrue(ArenaAirdrops.launch(level, arena, zone), "largage refusé dans l'arène ouverte");
            helper.assertFalse(old.isRemoved(), "l'ancien coffre part à l'annonce du nouveau");
            helper.assertTrue(ArenaAirdrops.previousCrate() == old, "l'ancien coffre n'est plus suivi");

            helper.runAfterDelay(ArenaAirdrops.BEAM_TICKS + 20, () -> checked(unforce, player, () -> {
                final ArenaCrateEntity crate = ArenaAirdrops.crate();
                helper.assertTrue(crate != null && !crate.isRemoved(), "pas de nouveau coffre après la colonne de lumière");
                helper.assertFalse(crate.landed(), "le nouveau coffre est déjà au sol : la chute ne se voit pas");
                helper.assertFalse(old.isRemoved(), "l'ancien coffre part avant l'atterrissage du nouveau");
                // Still openable while the new one falls
                player.teleportTo(level, oldAt.getX() + 2.5, oldAt.getY(), oldAt.getZ() + 0.5, 0, 0);
                helper.assertTrue(ArenaAirdrops.open(player, old), "l'ancien coffre ne s'ouvre plus pendant la chute du nouveau");
                helper.assertTrue(player.getInventory().countItem(Items.NETHER_STAR) == 1, "l'ancien coffre ne donne rien");
            }));
            // 28 blocks at 0.15 a tick: about 190 ticks of fall
            helper.runAfterDelay(ArenaAirdrops.BEAM_TICKS + 20 + 250, () -> checked(unforce, player, () -> {
                final ArenaCrateEntity crate = ArenaAirdrops.crate();
                helper.assertTrue(crate != null && crate.landed(), "le nouveau coffre n'a pas atterri");
                helper.assertTrue(old.isRemoved(), "l'ancien coffre reste après l'atterrissage du nouveau");
                helper.assertTrue(ArenaAirdrops.previousCrate() == null, "l'ancien coffre est encore suivi");
                helper.assertTrue(level.getEntitiesOfClass(ArenaCrateEntity.class, new AABB(zone).inflate(6)).size() == 1, "pas exactement un coffre");
                unforce.run();
                done(player);
                helper.succeed();
            }));
        }));
    }

    /** A step whose failure also gives the test's chunk back, then clears the airdrop and takes the player out. */
    private static void checked(final Runnable unforce, final ServerPlayer player, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            unforce.run();
            done(player);
            throw e;
        }
    }
}
