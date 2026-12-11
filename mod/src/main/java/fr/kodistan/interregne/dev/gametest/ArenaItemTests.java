package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import fr.kodistan.interregne.arena.entity.ArenaThrownItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The pedestals' arena items and effects (retours 1, point 10, mod/docs/arenes-retours-1/10-socles-objets.md): grenade,
 * smoke bomb, lightning flask, jump pearl, last-chance totem, Vampirisme and Peau de fer. Real mock players of two
 * colonies in Les Portes opened without its safe zones, each test on a stone floor of its own inside the arena's box.
 * Landings are called directly ({@link ArenaThrownItem#land}): a mock player throws nothing, and a flight would only
 * test vanilla's snowball. One batch per test: the resolver, the kits and the layout of Les Portes are global.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaItemTests
{
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    private static final String KIT = """
      {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0, "munition": {"recharge": true},
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}}]}""";
    private static final int RED = 9_701;
    private static final int BLUE = 9_702;

    private ArenaItemTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up

    private static IColony officerOf(final int id)
    {
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        return colony(id, officer);
    }

    /** A player in the arena for this colony. */
    private static ServerPlayer fighter(final GameTestHelper helper, final int colony)
    {
        final ServerPlayer player = player(helper);
        COLONIES.put(player.getUUID(), officerOf(colony));
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    /** The test's own spot, on the stone floor it gets, inside the box of Les Portes and above its death height. */
    private static BlockPos spot(final int index)
    {
        return new BlockPos(-40 + 12 * (index % 6), 100, -40 + 20 * (index / 6));
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final Vec3 at)
    {
        player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        endSpawnInvulnerability(player);
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
    }

    private static Vec3 at(final BlockPos center, final double x, final double z)
    {
        return Vec3.atBottomCenterOf(center).add(x, 0, z);
    }

    /** ServerPlayer.spawnInvulnerableTime, private, counted down only when the player ticks (see ArenaCombatTests). */
    private static void endSpawnInvulnerability(final ServerPlayer player)
    {
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            field.setInt(player, 0);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("ServerPlayer.spawnInvulnerableTime introuvable", e);
        }
    }

    /**
     * Les Portes (opened by {@link #portes}), these players in it, the spot's chunk loaded and floored; then {@code body} with a cleanup
     * that takes everything away. A failure in the body cleans up too.
     */
    private static void run(final GameTestHelper helper, final int index, final List<ServerPlayer> players, final BiConsumer<ServerLevel, Runnable> body)
    {
        final ArenaDefinition portes = fr.kodistan.interregne.arena.Arenas.get("portes");
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos center = spot(index);
        final Runnable cleanup = () -> {
            final AABB area = new AABB(center).inflate(16, 8, 16);
            for (final Entity entity : level.getEntities((Entity) null, area,
              entity -> entity instanceof ItemEntity || entity instanceof ArmorStand || entity instanceof ItemFrame || entity instanceof ArenaSmokeCloud))
            {
                entity.discard();
            }
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                COLONIES.remove(player.getUUID());
                leave(player);
            }
            ArenaCamps.setResolver(null);
            ArenaKits.resetForTest();
            ArenaLayouts.override("portes", ArenaLayout.EMPTY);
            ArenaPickupTests.clear(level, center.offset(-4, -1, -4), center.offset(12, 4, 4));
            level.setChunkForced(center.getX() >> 4, center.getZ() >> 4, false);
        };
        ArenaPickupTests.whenLoaded(helper, level, center, 200, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaPickupTests.floor(level, center.offset(-4, -1, -4), center.offset(12, -1, 4));
            body.accept(level, cleanup);
        }));
    }

    /** Les Portes open as the lots 1 to 4 tests knew it (no safe zone), with this file's kit and PvP allowed. */
    private static ArenaDefinition portes(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        ArenaPickupTests.kit(KIT);
        return openPlain(helper);
    }

    private static ArenaThrownItem thrown(final ServerPlayer thrower, final String kind, final BlockPos center)
    {
        final ArenaThrownItem thrown = ArenaThrownItem.thrownBy(thrower, kind, new ItemStack(ArenaItemParts.GRENADE.get()));
        thrown.moveTo(Vec3.atBottomCenterOf(center).add(0, 1, 0));
        return thrown;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Grenade

    /** No block broken (the glass next to it stays), the enemy hurt to death and the kill the thrower's. */
    @GameTest(template = "empty", batch = "arene_objets_grenade", timeoutTicks = 400)
    public static void aGrenadeHurtsWithoutBreakingBlocks(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        final ServerPlayer enemy = fighter(helper, BLUE);
        run(helper, 0, List.of(thrower, enemy), (level, cleanup) -> {
            final BlockPos center = spot(0);
            final BlockPos glass = center.offset(1, 0, 1);
            level.setBlock(glass, Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
            standAt(thrower, level, at(center, -4, 0));
            standAt(enemy, level, at(center, 1.5, 0));
            enemy.setHealth(1);
            thrown(thrower, ArenaThrownItem.GRENADE, center).land(at(center, 0.5, 0).add(0, 0.5, 0));
            helper.assertTrue(level.getBlockState(glass).is(Blocks.GLASS), "la grenade a cassé le verre");
            helper.assertTrue(ArenaDeath.isDead(enemy), "l'ennemi à 1 PV n'est pas mort de la grenade");
            final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(enemy.getUUID());
            helper.assertTrue(kill != null && thrower.getUUID().equals(kill.killer()), "kill pas donné au lanceur : " + kill);
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> {
                cleanup.run();
                helper.succeed();
            });
        });
    }

    /** The thrower takes no damage from their own grenade, and is still pushed (a grenade jump). */
    @GameTest(template = "empty", batch = "arene_objets_grenade_lanceur", timeoutTicks = 400)
    public static void aGrenadeSparesItsThrower(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        run(helper, 1, List.of(thrower), (level, cleanup) -> {
            final BlockPos center = spot(1);
            standAt(thrower, level, at(center, 0, 0));
            thrown(thrower, ArenaThrownItem.GRENADE, center).land(at(center, 0.3, 0).add(0, 0.2, 0));
            helper.assertTrue(thrower.getHealth() == thrower.getMaxHealth(), "le lanceur s'est blessé : " + thrower.getHealth());
            helper.assertFalse(ArenaDeath.isDead(thrower), "le lanceur est mort de sa grenade");
            helper.assertTrue(thrower.getDeltaMovement().length() > 0.05, "le lanceur n'est pas poussé : " + thrower.getDeltaMovement());
            cleanup.run();
            helper.succeed();
        });
    }

    /** An armour stand and a framed item next to the explosion stay as they were, and nothing falls on the ground. */
    @GameTest(template = "empty", batch = "arene_objets_grenade_decor", timeoutTicks = 400)
    public static void aGrenadeLeavesTheDecorEntities(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        run(helper, 2, List.of(thrower), (level, cleanup) -> {
            final BlockPos center = spot(2);
            standAt(thrower, level, at(center, 8, 0));
            final ArmorStand stand = new ArmorStand(level, center.getX() - 0.5, center.getY(), center.getZ() + 0.5);
            stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            level.addFreshEntity(stand);
            final BlockPos wall = center.offset(2, 1, 0);
            level.setBlock(wall, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            final ItemFrame frame = new ItemFrame(level, wall.west(), Direction.WEST);
            frame.setItem(new ItemStack(Items.DIAMOND), false);
            level.addFreshEntity(frame);
            thrown(thrower, ArenaThrownItem.GRENADE, center).land(at(center, 0.5, 0).add(0, 0.5, 0));
            helper.assertTrue(stand.isAlive() && !stand.isRemoved(), "le porte-armure a été cassé");
            helper.assertTrue(!frame.isRemoved() && frame.getItem().is(Items.DIAMOND), "le cadre a été cassé ou vidé");
            final List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(8));
            helper.assertTrue(dropped.isEmpty(), "objets tombés au sol : " + dropped.size());
            cleanup.run();
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Smoke bomb and lightning flask

    /** In the cloud, the enemy is blinded; the ally and the thrower are not. */
    @GameTest(template = "empty", batch = "arene_objets_fumigene", timeoutTicks = 400)
    public static void aSmokeCloudBlindsEnemiesOnly(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        final ServerPlayer ally = fighter(helper, RED);
        final ServerPlayer enemy = fighter(helper, BLUE);
        run(helper, 3, List.of(thrower, ally, enemy), (level, cleanup) -> {
            final BlockPos center = spot(3);
            standAt(thrower, level, at(center, 0, 1));
            standAt(ally, level, at(center, -1, 0));
            standAt(enemy, level, at(center, 1, 0));
            thrown(thrower, ArenaThrownItem.SMOKE, center).land(at(center, 0, 0));
            final List<ArenaSmokeCloud> clouds = level.getEntitiesOfClass(ArenaSmokeCloud.class, new AABB(center).inflate(4));
            helper.assertTrue(clouds.size() == 1, "nuages posés : " + clouds.size());
            helper.assertTrue(enemy.hasEffect(MobEffects.BLINDNESS), "l'ennemi dans le nuage n'est pas aveuglé");
            helper.assertFalse(ally.hasEffect(MobEffects.BLINDNESS), "l'allié est aveuglé");
            helper.assertFalse(thrower.hasEffect(MobEffects.BLINDNESS), "le lanceur est aveuglé");
            helper.assertTrue(!clouds.getFirst().shouldBeSaved(), "le nuage serait sauvé");
            cleanup.run();
            helper.succeed();
        });
    }

    /** The lightning hurts the enemy at the impact for 7, neither the far enemy nor the ally nor the thrower. */
    @GameTest(template = "empty", batch = "arene_objets_foudre", timeoutTicks = 400)
    public static void aLightningFlaskHurtsAroundItsImpact(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        final ServerPlayer ally = fighter(helper, RED);
        final ServerPlayer enemy = fighter(helper, BLUE);
        final ServerPlayer far = fighter(helper, BLUE);
        run(helper, 4, List.of(thrower, ally, enemy, far), (level, cleanup) -> {
            final BlockPos center = spot(4);
            standAt(thrower, level, at(center, 0, 1.5));
            standAt(ally, level, at(center, -1, 0));
            standAt(enemy, level, at(center, 1, 0));
            standAt(far, level, at(center, 7, 0));
            thrown(thrower, ArenaThrownItem.FLASK, center).land(at(center, 0, 0).add(0, 0.1, 0));
            final float lost = enemy.getMaxHealth() - enemy.getHealth();
            helper.assertTrue(Math.abs(lost - ArenaItemParts.LIGHTNING_DAMAGE) < 0.01, "l'ennemi à l'impact a perdu " + lost + " au lieu de 7");
            helper.assertTrue(far.getHealth() == far.getMaxHealth(), "l'ennemi à 7 blocs est touché");
            helper.assertTrue(ally.getHealth() == ally.getMaxHealth(), "l'allié est touché");
            helper.assertTrue(thrower.getHealth() == thrower.getMaxHealth(), "le lanceur est touché");
            cleanup.run();
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Jump pearl

    /** The thrower lands where the pearl does, unhurt; a landing in a safe zone does nothing. */
    @GameTest(template = "empty", batch = "arene_objets_perle", timeoutTicks = 400)
    public static void aJumpPearlTeleportsWithoutDamage(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        run(helper, 5, List.of(thrower), (level, cleanup) -> {
            final BlockPos center = spot(5);
            standAt(thrower, level, at(center, 0, 0));
            thrower.fallDistance = 6;
            final Vec3 landing = at(center, 5, 0).add(0, 0.2, 0);
            thrown(thrower, ArenaThrownItem.PEARL, center).land(landing);
            helper.assertTrue(thrower.position().distanceTo(landing) < 0.01, "pas téléporté à l'impact : " + thrower.position());
            helper.assertTrue(thrower.getHealth() == thrower.getMaxHealth(), "la perle a blessé : " + thrower.getHealth());
            helper.assertTrue(thrower.fallDistance == 0, "chute gardée : " + thrower.fallDistance);

            // A safe zone of the test's own around x + 8..12: the pearl bursts there without effect
            final BoundingBox box = new BoundingBox(center.getX() + 8, center.getY() - 1, center.getZ() - 2, center.getX() + 12, center.getY() + 3,
              center.getZ() + 2);
            final ArenaLayout.SafeZone zone = new ArenaLayout.SafeZone("est", box, ArenaLayout.Exit.ARC, center.offset(10, 0, 0),
              center.offset(4, 0, 0), 4, center.offset(7, 0, 0));
            ArenaLayouts.override("portes", new ArenaLayout(List.of(zone), List.of(), List.of(), null, List.of(), List.of()));
            final Vec3 before = thrower.position();
            thrown(thrower, ArenaThrownItem.PEARL, center).land(at(center, 10, 0).add(0, 0.2, 0));
            helper.assertTrue(thrower.position().distanceTo(before) < 0.01, "la perle a emmené dans une zone sûre : " + thrower.position());
            cleanup.run();
            helper.succeed();
        });
    }

    /** A thrower dead while their pearl flies stays at the death view point. */
    @GameTest(template = "empty", batch = "arene_objets_perle_mort", timeoutTicks = 400)
    public static void aJumpPearlIgnoresADeadThrower(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        run(helper, 6, List.of(thrower), (level, cleanup) -> {
            final BlockPos center = spot(6);
            standAt(thrower, level, at(center, 0, 0));
            final ArenaThrownItem pearl = thrown(thrower, ArenaThrownItem.PEARL, center);
            thrower.hurt(thrower.damageSources().genericKill(), 1000);
            helper.assertTrue(ArenaDeath.isDead(thrower), "le lanceur n'est pas en mort d'arène");
            final Vec3 dead = thrower.position();
            pearl.land(at(center, 4, 0).add(0, 0.2, 0));
            helper.assertTrue(thrower.position().distanceTo(dead) < 0.01, "un mort a été téléporté par sa perle : " + thrower.position());
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> {
                cleanup.run();
                helper.succeed();
            });
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Last-chance totem

    /** A deadly blow leaves 2 PV and uses the totem up, rids of poison, credits nobody; the next one kills. */
    @GameTest(template = "empty", batch = "arene_objets_totem", timeoutTicks = 400)
    public static void theLastChanceTotemSavesOnce(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer saved = fighter(helper, RED);
        final ServerPlayer hitter = fighter(helper, BLUE);
        run(helper, 7, List.of(saved, hitter), (level, cleanup) -> {
            final BlockPos center = spot(7);
            standAt(saved, level, at(center, 0, 0));
            standAt(hitter, level, at(center, 2, 0));
            helper.assertTrue(ArenaItemParts.give(saved, ArenaPickups.TOTEM), "totem pas donné");
            saved.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 0));
            saved.hurt(saved.damageSources().playerAttack(hitter), 1000);
            helper.assertFalse(ArenaDeath.isDead(saved), "le totem n'a pas sauvé");
            helper.assertTrue(Math.abs(saved.getHealth() - ArenaItemParts.TOTEM_HEALTH) < 0.01, "PV après le totem : " + saved.getHealth());
            helper.assertTrue(ArenaSessionTests.count(saved, ArenaItemParts.TOTEM.get()) == 0, "le totem n'est pas consommé");
            helper.assertFalse(saved.hasEffect(MobEffects.POISON), "le poison reste après le totem");
            helper.assertTrue(ArenaKillCredit.lastKill(saved.getUUID()) == null, "un kill est compté alors que personne n'est mort");
            helper.assertTrue(saved.position().distanceTo(at(center, 0, 0)) < 0.5, "sauvé d'un coup, il a été déplacé : " + saved.position());

            saved.invulnerableTime = 0;
            saved.hurt(saved.damageSources().playerAttack(hitter), 1000);
            helper.assertTrue(ArenaDeath.isDead(saved), "le second coup mortel ne tue pas");
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10, () -> {
                cleanup.run();
                helper.succeed();
            });
        });
    }

    /** Crushed by a press with a totem: saved, sent to a spawn point of the arena, still alive 40 ticks later. */
    @GameTest(template = "empty", batch = "arene_objets_totem_presse", timeoutTicks = 400)
    public static void theTotemTakesYouOutOfThePress(final GameTestHelper helper)
    {
        final ArenaDefinition portes = portes(helper);
        final ServerPlayer saved = fighter(helper, RED);
        run(helper, 8, List.of(saved), (level, cleanup) -> {
            final BlockPos center = spot(8);
            standAt(saved, level, at(center, 0, 0));
            helper.assertTrue(ArenaItemParts.give(saved, ArenaPickups.TOTEM), "totem pas donné");
            final DamageSource press = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
              .getHolderOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_presse"))));
            saved.hurt(press, 1000);
            helper.assertFalse(ArenaDeath.isDead(saved), "le totem n'a pas sauvé de la presse");
            final boolean atSpawn = portes.spawns().stream()
              .anyMatch(spawn -> Vec3.atBottomCenterOf(spawn.pos()).distanceTo(saved.position()) < 1);
            helper.assertTrue(atSpawn, "pas renvoyé à un point d'apparition : " + saved.position());
            helper.runAfterDelay(40, () -> ArenaPickupTests.step(cleanup, () -> {
                helper.assertFalse(ArenaDeath.isDead(saved), "mort dans les 40 ticks après le totem");
                helper.assertTrue(saved.isAlive() && saved.getHealth() > 0, "plus en vie 40 ticks après le totem");
                cleanup.run();
                helper.succeed();
            }));
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Effects

    /** Under Vampirisme, a hit heals its author by 30 % of the damage done. */
    @GameTest(template = "empty", batch = "arene_objets_vampirisme", timeoutTicks = 400)
    public static void vampirismHealsTheHitter(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer hitter = fighter(helper, RED);
        final ServerPlayer victim = fighter(helper, BLUE);
        run(helper, 9, List.of(hitter, victim), (level, cleanup) -> {
            final BlockPos center = spot(9);
            standAt(hitter, level, at(center, 0, 0));
            standAt(victim, level, at(center, 1.5, 0));
            hitter.setHealth(10);
            helper.assertTrue(ArenaBonuses.apply(hitter, ArenaBonuses.VAMPIRISM), "Vampirisme refusé");
            helper.assertTrue(hitter.hasEffect(ArenaItemParts.VAMPIRISM), "pas d'effet Vampirisme");
            victim.hurt(victim.damageSources().playerAttack(hitter), 10);
            final float dealt = victim.getMaxHealth() - victim.getHealth();
            final float expected = 10 + (float) (dealt * Config.ARENA_BONUSES_VAMPIRISM_SHARE.get());
            helper.assertTrue(dealt > 0, "le coup n'a pas porté");
            helper.assertTrue(Math.abs(hitter.getHealth() - expected) < 0.01, "PV du vampire : " + hitter.getHealth() + " au lieu de " + expected);
            cleanup.run();
            helper.succeed();
        });
    }

    /** Under Peau de fer, the same hit does 40 % less. */
    @GameTest(template = "empty", batch = "arene_objets_peau_de_fer", timeoutTicks = 400)
    public static void ironSkinReducesDamage(final GameTestHelper helper)
    {
        portes(helper);
        final ServerPlayer hitter = fighter(helper, RED);
        final ServerPlayer victim = fighter(helper, BLUE);
        run(helper, 10, List.of(hitter, victim), (level, cleanup) -> {
            final BlockPos center = spot(10);
            standAt(hitter, level, at(center, 0, 0));
            standAt(victim, level, at(center, 1.5, 0));
            victim.hurt(victim.damageSources().playerAttack(hitter), 10);
            final float bare = victim.getMaxHealth() - victim.getHealth();
            victim.setHealth(victim.getMaxHealth());
            victim.invulnerableTime = 0;
            helper.assertTrue(ArenaBonuses.apply(victim, ArenaBonuses.IRON_SKIN), "Peau de fer refusée");
            victim.hurt(victim.damageSources().playerAttack(hitter), 10);
            final float skinned = victim.getMaxHealth() - victim.getHealth();
            helper.assertTrue(bare > 0 && Math.abs(skinned - bare * 0.6F) < 0.05, "dégâts : " + bare + " sans, " + skinned + " avec Peau de fer");
            cleanup.run();
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pedestal

    /**
     * An item on a pedestal: a full bag leaves it there, a free grapple slot (barre:7) too; a free slot of the hotbar
     * takes it.
     */
    @GameTest(template = "empty", batch = "arene_objets_sac_plein", timeoutTicks = 400)
    public static void aFullBagLeavesTheItemOnItsPedestal(final GameTestHelper helper)
    {
        final ArenaDefinition portes = portes(helper);
        final ServerPlayer player = fighter(helper, RED);
        final BlockPos pedestal = spot(11);
        final ArenaDefinition arena = ArenaPickupTests.arena("test_socle_objet", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(pedestal, ArenaPickups.CRYSTAL_SMALL)));
        run(helper, 11, List.of(player), (level, cleanup) -> {
            final Runnable all = () -> {
                ArenaPickups.forgetForTest(arena);
                cleanup.run();
            };
            ArenaPickupTests.step(all, () -> {
                ArenaPickups.forgetForTest(arena);
                ArenaPickups.place(level, arena);
                ArenaPickups.setForTest(level, arena, pedestal, ArenaPickups.GRENADE);
                helper.assertTrue(ArenaPickups.entity(level, pedestal) != null
                  && ArenaPickups.entity(level, pedestal).display().equals("interregne:arena_grenade"),
                  "le socle ne montre pas la grenade : " + (ArenaPickups.entity(level, pedestal) == null ? "aucun" : ArenaPickups.entity(level, pedestal).display()));
                final Inventory inventory = player.getInventory();
                for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
                {
                    inventory.setItem(slot, new ItemStack(Items.DIRT));
                }
                ArenaPickupTests.standOn(player, level, pedestal);
                ArenaPickups.pickupsForTest(level, arena, List.of(player));
                helper.assertTrue(ArenaPickups.GRENADE.equals(ArenaPickups.content(arena, pedestal)), "pris avec un sac plein");

                inventory.setItem(7, ItemStack.EMPTY);
                ArenaPickups.pickupsForTest(level, arena, List.of(player));
                helper.assertTrue(ArenaPickups.GRENADE.equals(ArenaPickups.content(arena, pedestal)), "rangé dans la case du grappin");

                inventory.setItem(3, ItemStack.EMPTY);
                ArenaPickups.pickupsForTest(level, arena, List.of(player));
                helper.assertTrue("".equals(ArenaPickups.content(arena, pedestal)), "pas pris avec une case libre");
                helper.assertTrue(inventory.getItem(3).is(ArenaItemParts.GRENADE.get()), "la grenade n'est pas dans la case libre : " + inventory.getItem(3));
                all.run();
                helper.succeed();
            });
        });
    }
}
