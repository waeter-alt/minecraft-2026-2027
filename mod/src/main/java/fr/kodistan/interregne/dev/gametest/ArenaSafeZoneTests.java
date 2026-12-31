package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaLaunch;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaSafeZoneParts;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaSafeZones;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.LaunchArc;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.open;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The safe zones (mod/docs/arenes-gameplay.md, 3.6): allowed at the first entry and at each respawn, the counter open
 * there, no damage either way (blows, arrows, a cloud, a fall), no shot from inside, an intruder sent to the way out
 * and not protected, a soldier and an arrow of a player on a balcony still hurting, the throw-out at the end of the
 * stay, the spawn protection from the exit on.
 * <p>
 * Les Portes, opened without being placed (ArenaSessionTests), with a layout of their own ({@link ArenaLayouts#override}):
 * a zone of 7 by 7 around each spawn point, its pad one block towards the centre, its way out four blocks off. Mock
 * players never move by themselves: the tests check positions after a teleport, and speeds set.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaSafeZoneTests
{
    static final String BATCH = "arene_zones";
    /** A player's spawn invulnerability after joining (ServerPlayer.spawnInvulnerableTime), then a little margin. */
    static final int JOINED = 65;
    /** Half the side of a test zone around its spawn point. */
    static final int HALF = 3;
    /** The test launchpad, and the drop, of the {@code tremplins}. */
    static final BlockPos PAD = new BlockPos(0, 87, 20);
    static final BlockPos PAD_LANDING = new BlockPos(10, 90, 20);
    static final double PAD_APEX = 3;
    static final BlockPos DROP = new BlockPos(0, 95, 30);
    static final BlockPos DROP_LANDING = new BlockPos(0, 87, 30);
    /** A pad laid on packed ice: the first tick of its jump keeps 0.98 * 0.91 of the speed, not 0.6 * 0.91. */
    static final BlockPos ICE_PAD = new BlockPos(20, 87, -25);
    static final BlockPos ICE_PAD_LANDING = new BlockPos(30, 90, -25);

    private static int users;

    private ArenaSafeZoneTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    /** Towards the arena's centre from a spawn point, on its side's axis. */
    private static BlockPos inwards(final ArenaDefinition.Placement spawn)
    {
        return switch (spawn.side())
        {
            case "est" -> new BlockPos(-1, 0, 0);
            case "ouest" -> new BlockPos(1, 0, 0);
            case "sud" -> new BlockPos(0, 0, -1);
            default -> new BlockPos(0, 0, 1);
        };
    }

    static ArenaLayout layout(final ArenaDefinition arena)
    {
        final List<ArenaLayout.SafeZone> zones = new ArrayList<>();
        for (final ArenaDefinition.Placement spawn : arena.spawns())
        {
            final BlockPos at = spawn.pos();
            final BlockPos in = inwards(spawn);
            final BoundingBox box = new BoundingBox(at.getX() - HALF, at.getY(), at.getZ() - HALF, at.getX() + HALF, at.getY() + 3, at.getZ() + HALF);
            zones.add(new ArenaLayout.SafeZone(spawn.side(), box, ArenaLayout.Exit.ARC, at.offset(in.multiply(2)), at.offset(in.multiply(14)), 4,
              at.offset(in.multiply(HALF + 1))));
        }
        return new ArenaLayout(zones, List.of(new ArenaLayout.Launchpad(PAD, ArenaLayout.Exit.ARC, PAD_LANDING, PAD_APEX),
          new ArenaLayout.Launchpad(DROP, ArenaLayout.Exit.DROP, DROP_LANDING, 0),
          new ArenaLayout.Launchpad(ICE_PAD, ArenaLayout.Exit.ARC, ICE_PAD_LANDING, PAD_APEX)), List.of(), null, List.of(), List.of());
    }

    /**
     * Les Portes open with the test zones, for the time of this test: the tests of the batch run side by side, so the
     * layout and the pads stay until the last of them ends, passed or failed.
     */
    static ArenaDefinition useZones(final GameTestHelper helper)
    {
        final ArenaDefinition arena = open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        synchronized (ArenaSafeZoneTests.class)
        {
            if (users++ == 0)
            {
                final ArenaLayout layout = layout(arena);
                ArenaLayouts.override(arena.id(), layout);
                for (final ArenaLaunch.Pad pad : ArenaLaunch.pads(layout))
                {
                    if (pad.type() == ArenaLayout.Exit.ARC)
                    {
                        level.setBlock(pad.pos(), ArenaSafeZoneParts.LAUNCHPAD.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                level.setBlock(ICE_PAD.below(), Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        helper.testInfo.addListener(new GameTestListener()
        {
            @Override
            public void testStructureLoaded(final GameTestInfo info)
            {
            }

            @Override
            public void testPassed(final GameTestInfo info, final GameTestRunner runner)
            {
                release(arena, level);
            }

            @Override
            public void testFailed(final GameTestInfo info, final GameTestRunner runner)
            {
                release(arena, level);
            }

            @Override
            public void testAddedForRerun(final GameTestInfo old, final GameTestInfo info, final GameTestRunner runner)
            {
            }
        });
        return arena;
    }

    private static void release(final ArenaDefinition arena, final ServerLevel level)
    {
        synchronized (ArenaSafeZoneTests.class)
        {
            if (--users == 0)
            {
                for (final ArenaLaunch.Pad pad : ArenaLaunch.pads(ArenaLayouts.get(arena)))
                {
                    if (level.getBlockState(pad.pos()).is(ArenaSafeZoneParts.LAUNCHPAD.get()))
                    {
                        level.setBlock(pad.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                level.setBlock(ICE_PAD.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                // While their layout is still the one in use: afterwards nobody knows where these gates stand
                ArenaSafeZones.removeReturnPortals(level, arena, true);
                ArenaLayouts.clearOverride(arena.id());
            }
        }
    }

    /** A player who enters the arena without a colony: each one in a camp of their own, all enemies. */
    static ServerPlayer fighter(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        enter(helper, player);
        return player;
    }

    static ArenaLayout.SafeZone zone(final ServerPlayer player)
    {
        final ArenaLayout.SafeZone zone = ArenaSafeZones.zoneOf(player);
        if (zone == null)
        {
            throw new GameTestAssertException(player.getGameProfile().getName() + " n'est dans aucune zone sûre : " + player.blockPosition());
        }
        return zone;
    }

    /** Out of every zone, on the arena's floor, a stone under the feet. */
    static void standOut(final ServerPlayer player, final BlockPos pos)
    {
        final ServerLevel level = player.serverLevel();
        if (level.getBlockState(pos.below()).isAir())
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    static void done(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            leave(player);
        }
    }

    /**
     * Whether a blow lands; the hurt cooldown and the arrival invulnerability cleared first (a mock player's are never
     * counted down: that happens in the tick its connection would drive).
     */
    static boolean hurts(final ServerPlayer victim, final ServerPlayer attacker)
    {
        ready(victim);
        final float before = victim.getHealth();
        victim.hurt(victim.damageSources().playerAttack(attacker), 2);
        return victim.getHealth() < before;
    }

    static void ready(final ServerPlayer victim)
    {
        victim.invulnerableTime = 0;
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(victim, 0);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ServerPlayer.spawnInvulnerableTime introuvable", e);
        }
    }

    /** Why a hit may not land, for a failure message that says it. */
    static String why(final ServerPlayer victim)
    {
        return " (victime : protégée " + ArenaDeath.isProtected(victim) + ", à l'abri " + ArenaSafeZones.sheltered(victim) + ", zone "
          + ArenaSafeZones.zoneOf(victim) + ", morte " + ArenaDeath.isDead(victim) + ", change de dimension " + victim.isChangingDimension()
          + ", équipe " + (victim.getTeam() == null ? "aucune" : victim.getTeam().getName()) + ", vie " + victim.getHealth() + ")";
    }

    private static boolean shot(final ServerPlayer victim, final ServerPlayer archer)
    {
        ready(victim);
        final float before = victim.getHealth();
        final Arrow arrow = new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null);
        victim.hurt(victim.damageSources().arrow(arrow, archer), 2);
        return victim.getHealth() < before;
    }

    private static boolean falls(final ServerPlayer victim)
    {
        ready(victim);
        final float before = victim.getHealth();
        victim.hurt(victim.damageSources().fall(), 4);
        return victim.getHealth() < before;
    }

    /**
     * The last-chance totem sends a player fallen into the void back to a balcony: sheltered there, not thrown out as an
     * intruder, which made them fall again and die a second later.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theTotemSheltersWhoeverItSendsBack(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        standOut(player, DROP);
        helper.runAfterDelay(5, () -> {
            helper.assertFalse(ArenaSafeZones.allowed(player), "encore à l'abri une fois sorti");
            helper.assertTrue(ArenaItemParts.give(player, ArenaPickups.TOTEM), "totem pas donné");
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertFalse(ArenaDeath.isDead(player), "le totem n'a pas sauvé");
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(ArenaSafeZones.sheltered(player), "renvoyé sur un balcon, puis repoussé dehors : " + player.position());
                done(player);
                helper.succeed();
            });
        });
    }

    /** Past the protection a player gets on leaving their zone. */
    static int afterProtection()
    {
        return Math.max(JOINED, Config.ARENA_SPAWN_PROTECTION_TICKS.get() + 10);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Getting in

    @GameTest(template = "empty", batch = BATCH)
    public static void theFirstEntryIsAllowedAndTheCounterOpens(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        final BlockPos spawn = player.blockPosition();
        helper.assertTrue(ArenaSafeZones.allowed(player), "pas admis dans sa zone à la première entrée");
        helper.assertTrue(ArenaSafeZones.sheltered(player), "pas à l'abri dans sa zone à la première entrée");
        final ArenaVendor vendor = new ArenaVendor(ArenaKitParts.VENDOR.get(), player.serverLevel());
        vendor.moveTo(player.getX() + 1, player.getY(), player.getZ(), 0, 0);
        final String refusal = ArenaLoadout.openCounter(player, vendor);
        helper.assertTrue(refusal == null, "guichet refusé dans la zone sûre : " + refusal);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(player.blockPosition().equals(spawn), "renvoyé de sa propre zone : " + player.blockPosition() + " au lieu de " + spawn);
            helper.assertTrue(ArenaSafeZones.ticksLeft(player) > 0, "pas de compte à rebours d'éjection");
            done(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void aRespawnIsAllowedAgain(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        helper.runAfterDelay(JOINED, () -> {
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(player), "pas mort");
            helper.assertFalse(ArenaSafeZones.allowed(player), "toujours admis une fois mort");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 3, () -> {
                helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu");
                helper.assertTrue(ArenaSafeZones.allowed(player) && ArenaSafeZones.sheltered(player),
                  "pas admis dans sa zone à la réapparition : " + player.blockPosition());
                done(player);
                helper.succeed();
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // No damage either way

    /** An operator's tablet opens on a balcony; the same click with a weapon, or a tablet that is not his, does not (S29). */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theAdminTabletOpensInAZone(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer admin = fighter(helper);
        helper.runAfterDelay(5, () -> {
            zone(admin);
            final ItemStack tablette = fr.kodistan.interregne.admin.tablette.Tablette.create(admin);
            helper.assertTrue(useRefused(admin, tablette), "la tablette s'ouvre pour un joueur qui n'est pas opérateur");
            // PlayerList.op gives the server's operator level, which is 0 on the GameTest server
            admin.server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(), 4, false));
            final boolean tabletteRefusee = useRefused(admin, tablette);
            final boolean arcRefuse = useRefused(admin, new ItemStack(Items.BOW));
            admin.server.getPlayerList().getOps().remove(admin.getGameProfile());
            done(admin);
            helper.assertTrue(!tabletteRefusee, "la tablette d'un opérateur est refusée dans la zone d'apparition");
            helper.assertTrue(arcRefuse, "une arme sert dans la zone d'apparition");
            helper.succeed();
        });
    }

    private static boolean useRefused(final ServerPlayer player, final ItemStack stack)
    {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
          new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, net.minecraft.world.InteractionHand.MAIN_HAND)).isCanceled();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void blowsAreCancelledBothWays(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        useZones(helper);
        final ServerPlayer sheltered = fighter(helper);
        final ServerPlayer outside = fighter(helper);
        final ServerPlayer witness = fighter(helper);
        standOut(outside, new BlockPos(0, 87, 5));
        standOut(witness, new BlockPos(2, 87, 5));
        helper.runAfterDelay(afterProtection(), () -> {
            zone(sheltered);
            helper.assertTrue(ArenaSafeZones.sheltered(sheltered), "le joueur de la zone n'est plus à l'abri");
            helper.assertFalse(hurts(sheltered, outside), "un coup de dehors touche dans la zone");
            helper.assertTrue(hurts(outside, witness), "témoin : un coup entre deux joueurs dehors ne touche pas" + why(outside));
            helper.assertFalse(hurts(outside, sheltered), "un coup donné depuis la zone touche dehors");
            helper.assertTrue(hurts(witness, outside), "témoin : le joueur dehors ne prend plus de coups" + why(outside));
            helper.assertFalse(falls(sheltered), "une chute dans la zone fait des dégâts");
            done(sheltered, outside, witness);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void arrowsNeitherLeaveNorEnterAZone(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        useZones(helper);
        final ServerPlayer sheltered = fighter(helper);
        final ServerPlayer outside = fighter(helper);
        final ServerPlayer witness = fighter(helper);
        standOut(outside, new BlockPos(0, 87, -5));
        standOut(witness, new BlockPos(2, 87, -5));
        final List<Entity> flying = new ArrayList<>();
        // The zone's chunk and its neighbours kept loaded with their entities shown: a test player keeps none, and the zone's
        // sweep (a lookup by box) missed the arrow of a chunk not shown yet (2026-12-17), then the hook put half a block
        // further, in a neighbouring chunk (2026-12-22)
        helper.runAfterDelay(afterProtection(), () -> ArenaPickupTests.whenAreaTicking(helper, sheltered.serverLevel(), sheltered.blockPosition(), release -> {
            final ServerLevel level = sheltered.serverLevel();
            final Arrow fromInside = new Arrow(level, sheltered, new ItemStack(Items.ARROW), null);
            helper.assertFalse(level.addFreshEntity(fromInside), "une flèche tirée depuis la zone entre dans le monde");

            helper.assertFalse(shot(sheltered, outside), "une flèche de dehors touche dans la zone");
            helper.assertTrue(shot(outside, witness), "témoin : une flèche entre deux joueurs dehors ne touche pas" + why(outside));
            // Shot before its archer got back onto a balcony: the arrow is the direct author, not the player
            helper.assertTrue(shot(outside, sheltered), "une flèche partie avant le retour de son tireur en zone ne touche plus" + why(outside));

            final Vec3 inside = Vec3.atBottomCenterOf(sheltered.blockPosition()).add(0, 1.5, 0);
            final Arrow comingIn = new Arrow(level, outside, new ItemStack(Items.ARROW), null);
            comingIn.moveTo(inside.x, inside.y, inside.z);
            helper.assertTrue(level.addFreshEntity(comingIn), "flèche de dehors refusée à sa création");
            flying.add(comingIn);
            final EntityType<?> hookType = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.fromNamespaceAndPath("donjon", "crochet")).orElse(null);
            if (hookType != null && hookType.create(level) instanceof Projectile hook)
            {
                hook.setOwner(outside);
                hook.moveTo(inside.x + 0.5, inside.y, inside.z);
                level.addFreshEntity(hook);
                flying.add(hook);
            }
            else
            {
                InterregneMod.LOGGER.info("GameTest zones sûres : mod donjon absent, le crochet n'est pas testé (la flèche en tient lieu)");
            }
            helper.runAfterDelay(3, () -> {
                release.run();
                for (final Entity entity : flying)
                {
                    helper.assertTrue(entity.isRemoved(), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()) + " toujours dans la zone");
                }
                done(sheltered, outside, witness);
                helper.succeed();
            });
        }));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aCloudAndHarmfulEffectsDoNothingInAZone(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer sheltered = fighter(helper);
        final ServerPlayer outside = fighter(helper);
        standOut(outside, new BlockPos(-5, 87, 0));
        helper.runAfterDelay(afterProtection(), () -> {
            final ServerLevel level = sheltered.serverLevel();
            helper.assertFalse(sheltered.addEffect(new MobEffectInstance(MobEffects.POISON, 200), outside), "Poison posé dans la zone");
            helper.assertTrue(sheltered.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40), outside),
              "la Darkness d'un gimmick de toute l'arène refusée dans la zone");
            helper.assertTrue(outside.addEffect(new MobEffectInstance(MobEffects.POISON, 40), sheltered) || outside.hasEffect(MobEffects.POISON),
              "témoin : Poison refusé hors zone");
            final AreaEffectCloud cloud = new AreaEffectCloud(level, sheltered.getX(), sheltered.getY(), sheltered.getZ());
            cloud.setRadius(3);
            cloud.setWaitTime(0);
            cloud.setOwner(outside);
            cloud.addEffect(new MobEffectInstance(MobEffects.WITHER, 200));
            helper.assertTrue(level.addFreshEntity(cloud), "nuage de dehors refusé à sa création");
            helper.runAfterDelay(30, () -> {
                helper.assertFalse(sheltered.hasEffect(MobEffects.WITHER), "le nuage a posé son effet dans la zone");
                helper.assertTrue(cloud.isRemoved(), "le nuage est resté dans la zone");
                done(sheltered, outside);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aSoldierOfAPlayerOnABalconyStillFights(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        useZones(helper);
        final ServerPlayer master = fighter(helper);
        final ServerPlayer outside = fighter(helper);
        standOut(outside, new BlockPos(5, 87, 5));
        helper.runAfterDelay(afterProtection(), () -> {
            helper.assertTrue(ArenaSafeZones.sheltered(master), "le maître n'est pas à l'abri");
            final Wolf soldier = EntityType.WOLF.create(master.serverLevel());
            helper.assertTrue(soldier != null, "pas de loup");
            soldier.tame(master);
            soldier.moveTo(outside.getX() + 1, outside.getY(), outside.getZ());
            ready(outside);
            final float before = outside.getHealth();
            outside.hurt(outside.damageSources().mobAttack(soldier), 2);
            helper.assertTrue(outside.getHealth() < before, "le soldat d'un joueur en zone ne fait plus de dégâts" + why(outside));
            done(master, outside);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Intruders, the throw-out, the exit

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void anIntruderIsSentToTheWayOutUnprotected(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        final ArenaDefinition arena = useZones(helper);
        final ServerPlayer intruder = fighter(helper);
        final ServerPlayer enemy = fighter(helper);
        standOut(intruder, new BlockPos(-5, 87, 5));
        standOut(enemy, new BlockPos(-5, 87, 7));
        helper.runAfterDelay(afterProtection(), () -> {
            helper.assertFalse(ArenaSafeZones.allowed(intruder), "toujours admis après être sorti");
            final ArenaLayout.SafeZone target = ArenaLayouts.get(arena).safeZones().getFirst();
            final BlockPos into = new BlockPos(target.box().getCenter().getX(), target.box().minY(), target.box().getCenter().getZ());
            intruder.teleportTo(intruder.serverLevel(), into.getX() + 0.5, into.getY(), into.getZ() + 0.5, 0, 0);
            helper.assertTrue(ArenaSafeZones.zoneOf(intruder) == target, "pas entré dans la zone visée");
            helper.assertTrue(hurts(intruder, enemy), "un intrus est protégé dans une zone qui n'est pas la sienne" + why(intruder));
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(intruder.blockPosition().equals(target.exit()),
                  "intrus pas renvoyé à la sortie : " + intruder.blockPosition() + " au lieu de " + target.exit());
                helper.assertTrue(ArenaSafeZones.zoneOf(intruder) == null, "intrus toujours dans une zone");
                helper.assertFalse(ArenaSafeZones.allowed(intruder), "intrus admis");
                done(intruder, enemy);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1500)
    public static void theStayEndsWithAThrowOutByThePad(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        final ArenaLayout.SafeZone zone = zone(player);
        helper.runAfterDelay(Config.ARENA_SAFE_ZONE_SECONDS.get() * 20 - 10, () -> {
            helper.assertTrue(ArenaSafeZones.sheltered(player), "éjecté avant la fin du séjour");
            helper.assertTrue(player.getDeltaMovement().lengthSqr() < 1e-6, "lancé avant la fin du séjour : " + player.getDeltaMovement());
        });
        helper.runAfterDelay(Config.ARENA_SAFE_ZONE_SECONDS.get() * 20 + 5, () -> {
            final ServerLevel level = player.serverLevel();
            final Vec3 from = ArenaLaunch.standOn(level, zone.pad());
            helper.assertTrue(player.position().distanceTo(from) < 1e-6, "pas posé sur le tremplin de la zone : " + player.position() + " au lieu de " + from);
            final LaunchArc.Solution arc = ArenaLaunch.arc(level, from, zone.landing(), zone.apex());
            final Vec3 speed = player.getDeltaMovement();
            helper.assertTrue(Math.abs(speed.x - arc.vx()) < 1e-6 && Math.abs(speed.y - arc.vy()) < 1e-6 && Math.abs(speed.z - arc.vz()) < 1e-6,
              "vitesse d'éjection " + speed + " au lieu de " + arc);
            helper.assertTrue(ArenaLaunch.inFlight(player), "pas en vol après l'éjection");
            done(player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theSpawnProtectionStartsOnLeavingTheZone(final GameTestHelper helper)
    {
        useZones(helper);
        final ServerPlayer player = fighter(helper);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(ArenaSafeZones.sheltered(player), "pas à l'abri dans sa zone");
            helper.assertFalse(ArenaDeath.isProtected(player), "protégé dès l'entrée, avant d'avoir quitté la zone");
            standOut(player, new BlockPos(-3, 87, -6));
            helper.runAfterDelay(2, () -> {
                helper.assertFalse(ArenaSafeZones.allowed(player), "toujours admis une fois sorti");
                helper.assertTrue(ArenaDeath.isProtected(player), "pas de protection d'apparition à la sortie de la zone");
                helper.assertTrue(ArenaLaunch.inFlight(player), "pas d'atterrissage amorti à la sortie de la zone");
                done(player);
                helper.succeed();
            });
        });
    }
}
