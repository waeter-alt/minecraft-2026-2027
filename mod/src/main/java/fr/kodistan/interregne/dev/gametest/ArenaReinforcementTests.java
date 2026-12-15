package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.arena.ArenaScoring;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaReinforcementParts;
import fr.kodistan.interregne.arena.ArenaReinforcements;
import fr.kodistan.interregne.arena.ArenaRewards;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The reinforcement banner and its soldiers (mod/docs/mode-pvp.md, 5.6): three soldiers land, spare the owner's colony
 * and strike an enemy, go after 30 s and at the owner's exit but stay through the owner's death, their kill pays the
 * reduced rate, they join no scoreboard team and nothing of MineColonies is in their hierarchy. Each test in its own
 * batch: all play in the same arena, and soldiers would go after the players of a test running beside theirs.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaReinforcementTests
{
    /** How long a check is tried again, tick after tick, before it fails: a joined player's spawn invulnerability (60 ticks) and more. */
    private static final int POLL_TICKS = 200;
    /** The soldiers are down: landed, and fallen the drop height. */
    private static final int LANDED = ArenaReinforcements.LAND_TICKS + 25;
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();

    private ArenaReinforcementTests()
    {
    }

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
        endSpawnInvulnerability(player);
        return player;
    }

    /**
     * A stone floor around the owner, clear of anything above (the arena may be bare void around its spawn points, or
     * hold what an import test placed there): the soldiers land on it and see the enemy.
     */
    private static void floor(final ServerPlayer owner)
    {
        final ServerLevel level = owner.serverLevel();
        final BlockPos under = owner.blockPosition().below();
        for (int dx = -8; dx <= 8; dx++)
        {
            for (int dz = -8; dz <= 8; dz++)
            {
                level.setBlock(under.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                // Up to above the roof of the spawn balcony (Y98 since the rebuild): soldiers dropped there would stay on it
                for (int dy = 1; dy <= 10; dy++)
                {
                    level.setBlock(under.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static void standBy(final ServerPlayer player, final ServerPlayer owner, final double dx, final double dz)
    {
        player.teleportTo(owner.serverLevel(), owner.getX() + dx, owner.getY(), owner.getZ() + dz, 0, 0);
    }

    /** Plants through the item, as a player would. */
    private static void plantBanner(final GameTestHelper helper, final ServerPlayer owner)
    {
        final ItemStack banner = ArenaRewards.get("banniere");
        helper.assertTrue(banner.is(ArenaReinforcementParts.BANNER_ITEM.get()), "bannière absente des objets rares : " + ArenaRewards.ids());
        owner.setItemInHand(InteractionHand.MAIN_HAND, banner);
        banner.use(owner.level(), owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().isEmpty(), "la bannière n'a pas été consommée");
        helper.assertTrue(ArenaReinforcements.bannersOf(owner.getUUID()).size() == 1, "pas de bannière plantée");
    }

    private static void done(final ServerPlayer... players)
    {
        ArenaCamps.setResolver(null);
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
    }

    /** Runs a step; a failure there still takes the players out. */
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

    /**
     * Runs the check each tick until it passes (then the test succeeds) or {@code ticksLeft} runs out (then the players are
     * taken out and its last failure is the test's). The check takes the players out itself once it passed.
     */
    private static void poll(final GameTestHelper helper, final int ticksLeft, final Runnable check, final ServerPlayer... players)
    {
        try
        {
            check.run();
        }
        catch (final RuntimeException e)
        {
            if (ticksLeft <= 0)
            {
                done(players);
                throw e;
            }
            helper.runAfterDelay(1, () -> poll(helper, ticksLeft - 1, check, players));
            return;
        }
        helper.succeed();
    }

    private static boolean hurtBy(final ServerPlayer victim, final Runnable blow)
    {
        // Full health first: the soldiers' own blows since the landing must not make this one a death
        victim.setHealth(victim.getMaxHealth());
        victim.invulnerableTime = 0;
        final float before = victim.getHealth();
        blow.run();
        return victim.getHealth() < before;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** Three soldiers land; they spare the owner and their colony, go after and strike the enemy, and join no team. */
    @GameTest(template = "empty", batch = "arene_renforts_camps", timeoutTicks = 300)
    public static void threeSoldiersSpareTheOwnersColonyAndStrikeAnEnemy(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        openPlain(helper);
        final ServerPlayer owner = fighter(helper, 501);
        final ServerPlayer ally = fighter(helper, 501);
        final ServerPlayer enemy = fighter(helper, 502);
        step(() -> {
            floor(owner);
            standBy(ally, owner, -4, 0);
            standBy(enemy, owner, 0, 7);
            plantBanner(helper, owner);
        }, owner, ally, enemy);
        // One callback for both checks: two scheduled at the same tick run in no set order, and the second one's exit of
        // the players (once it passed) left the first counting the soldiers of an owner already gone
        helper.runAfterDelay(LANDED, () -> {
            step(() -> landed(helper, owner, ally, enemy), owner, ally, enemy);
            strikes(helper, owner, ally, enemy);
        });
    }

    /** Three soldiers down, two légionnaires and an archer, sparing the owner's colony and after the enemy, in no team. */
    private static void landed(final GameTestHelper helper, final ServerPlayer owner, final ServerPlayer ally, final ServerPlayer enemy)
    {
        final List<ArenaSoldier> troops = ArenaReinforcements.troopsOf(owner.getUUID());
        helper.assertTrue(troops.size() == 3, troops.size() + " soldats au lieu de 3 : " + state(owner));
        helper.assertTrue(troops.stream().filter(t -> t.getClass() == ArenaSoldier.class).count() == 2, "pas 2 légionnaires");
        helper.assertTrue(troops.stream().filter(t -> t.getClass() == ArenaArcher.class).count() == 1, "pas 1 archère");
        for (final ArenaSoldier troop : troops)
        {
            helper.assertTrue(troop.getOwner() == owner, "propriétaire faux");
            helper.assertTrue(troop.getTeam() == null && helper.getLevel().getScoreboard().getPlayersTeam(troop.getScoreboardName()) == null,
              "un soldat est dans une équipe de tableau des scores");
            helper.assertTrue(troop.isAlliedTo(owner) && troop.isAlliedTo(ally), "le propriétaire ou sa colonie n'est pas allié");
            helper.assertFalse(troop.isAlliedTo(enemy), "l'ennemi est allié");
            helper.assertFalse(ArenaReinforcements.isEnemy(troop, owner), "le propriétaire est une cible");
            helper.assertFalse(ArenaReinforcements.isEnemy(troop, ally), "un allié est une cible");
            helper.assertTrue(ArenaReinforcements.isEnemy(troop, enemy), "l'ennemi n'est pas une cible");
        }
    }

    /** Their blows on the enemy land, none on their side; then the players leave. */
    private static void strikes(final GameTestHelper helper, final ServerPlayer owner, final ServerPlayer ally, final ServerPlayer enemy)
    {
        // A joined player is spawn-invulnerable for a while that only runs down while their chunk ticks: tried each tick until
        // the enemy can be hurt at all, each refusal checked against a control blow that does land
        poll(helper, POLL_TICKS, () -> {
            final List<ArenaSoldier> troops = ArenaReinforcements.troopsOf(owner.getUUID());
            final ArenaSoldier soldier = troops.stream().filter(t -> t.getClass() == ArenaSoldier.class).findFirst().orElseThrow();
            final ArenaSoldier archer = troops.stream().filter(t -> t instanceof ArenaArcher).findFirst().orElseThrow();
            // Their own AI: some soldier went after the enemy, none after the owner or the ally
            helper.assertTrue(troops.stream().anyMatch(t -> t.getTarget() == enemy), "aucun soldat ne vise l'ennemi : " + describe(troops, enemy));
            helper.assertTrue(troops.stream().noneMatch(t -> t.getTarget() == owner || t.getTarget() == ally), "un soldat vise son camp");
            helper.assertTrue(hurtBy(enemy, () -> soldier.doHurtTarget(enemy)), "un légionnaire ne blesse pas l'ennemi : " + describe(troops, enemy));
            helper.assertTrue(hurtBy(enemy, () -> enemy.hurt(enemy.damageSources().arrow(new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null), archer), 4)),
              "une flèche de l'archère ne blesse pas l'ennemi");
            helper.assertTrue(hurtBy(ally, () -> ally.hurt(ally.damageSources().magic(), 1)) && hurtBy(owner, () -> owner.hurt(owner.damageSources().magic(), 1)),
              "témoin : l'allié ou le propriétaire ne peut encore rien prendre");
            helper.assertFalse(hurtBy(ally, () -> soldier.doHurtTarget(ally)), "un légionnaire blesse un joueur de la colonie du propriétaire");
            helper.assertFalse(hurtBy(owner, () -> soldier.doHurtTarget(owner)), "un légionnaire blesse son propriétaire");
            helper.assertFalse(hurtBy(owner, () -> owner.hurt(owner.damageSources().arrow(new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null), archer), 4)),
              "une flèche de l'archère blesse son propriétaire");
            // Nor are the soldiers hurt by their own side, while the enemy does hurt them
            soldier.setHealth(soldier.getMaxHealth());
            soldier.invulnerableTime = 0;
            soldier.hurt(soldier.damageSources().playerAttack(ally), 4);
            helper.assertTrue(soldier.getHealth() == soldier.getMaxHealth(), "un allié blesse un soldat de son camp");
            soldier.invulnerableTime = 0;
            soldier.hurt(soldier.damageSources().playerAttack(enemy), 4);
            helper.assertTrue(soldier.getHealth() < soldier.getMaxHealth(), "témoin : l'ennemi ne blesse pas un soldat");
            done(owner, ally, enemy);
            helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).isEmpty(), "soldats restés après la sortie");
        }, owner, ally, enemy);
    }

    /** A kill by a soldier is the owner's, at the reduced rate. */
    @GameTest(template = "empty", batch = "arene_renforts_score", timeoutTicks = 300)
    public static void aSoldiersKillPaysTheReducedRate(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        openPlain(helper);
        final ServerPlayer owner = fighter(helper, 511);
        final ServerPlayer enemy = fighter(helper, 512);
        // Far from the soldiers: their own blows must not be the kill measured here
        step(() -> {
            floor(owner);
            standBy(enemy, owner, 0, 7);
            plantBanner(helper, owner);
        }, owner, enemy);
        final long[] before = new long[1];
        helper.runAfterDelay(LANDED, () -> {
            before[0] = ArenaScoring.colonyInfluence(owner);
            poll(helper, POLL_TICKS, () -> {
                final ArenaSoldier soldier = ArenaReinforcements.troopsOf(owner.getUUID()).get(0);
                if (!ArenaDeath.isDead(enemy))
                {
                    // Spawn-invulnerable at first (see above): the blow is tried again each tick
                    enemy.invulnerableTime = 0;
                    enemy.hurt(enemy.damageSources().mobAttack(soldier), 1000);
                }
                helper.assertTrue(ArenaDeath.isDead(enemy), "l'ennemi n'est pas mort : " + describe(List.of(soldier), enemy));
                final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(enemy.getUUID());
                helper.assertTrue(kill != null && owner.getUUID().equals(kill.killer()), "kill pas crédité au propriétaire : " + kill);
                final long earned = ArenaScoring.colonyInfluence(owner) - before[0];
                final long expected = Config.ARENA_INFLUENCE_REINFORCEMENT_KILL.get();
                helper.assertTrue(earned == expected, "kill par renfort payé " + earned + " au lieu de " + expected);
                done(owner, enemy);
            }, owner, enemy);
        });
    }

    /** The owner's death leaves them standing; 30 s after landing they go, the banner long before. */
    @GameTest(template = "empty", batch = "arene_renforts_duree", timeoutTicks = 900)
    public static void soldiersOutliveTheOwnersDeathAndGoAfterTheirTime(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer owner = fighter(helper, 521);
        step(() -> {
            floor(owner);
            plantBanner(helper, owner);
        }, owner);
        final int life = Config.ARENA_REINFORCEMENT_SECONDS.get() * 20;
        helper.runAfterDelay(LANDED, () -> step(() -> {
            helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).size() == 3, "pas 3 soldats");
            owner.invulnerableTime = 0;
            owner.hurt(owner.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(owner), "le propriétaire n'est pas en mort d'arène");
        }, owner));
        helper.runAfterDelay(ArenaReinforcements.BANNER_TICKS + 5, () -> step(() -> {
            helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).size() == 3, "soldats partis à la mort du propriétaire");
            helper.assertTrue(ArenaReinforcements.bannersOf(owner.getUUID()).isEmpty(), "bannière toujours plantée");
        }, owner));
        helper.runAfterDelay(ArenaReinforcements.LAND_TICKS + life - 20, () -> step(() ->
          helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).size() == 3, "soldats partis avant leur temps"), owner));
        helper.runAfterDelay(ArenaReinforcements.LAND_TICKS + life + 5, () -> step(() -> {
            helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).isEmpty(), "soldats encore là après " + life / 20 + " s");
            helper.assertTrue(remaining(owner).isEmpty(), "entités de soldats restées dans le monde : " + remaining(owner));
            done(owner);
            helper.succeed();
        }, owner));
    }

    /** While their owner waits out an arena death, the soldiers' blows and arrows still land on an enemy. */
    @GameTest(template = "empty", batch = "arene_renforts_orphelins", timeoutTicks = 300)
    public static void soldiersStillStrikeWhileTheirOwnerIsDead(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        openPlain(helper);
        final ServerPlayer owner = fighter(helper, 541);
        final ServerPlayer enemy = fighter(helper, 542);
        step(() -> {
            floor(owner);
            standBy(enemy, owner, 0, 7);
            plantBanner(helper, owner);
        }, owner, enemy);
        helper.runAfterDelay(LANDED, () -> poll(helper, POLL_TICKS, () -> {
            if (!ArenaDeath.isDead(owner))
            {
                // Killed again should the countdown have run out while the enemy was still spawn-protected
                owner.invulnerableTime = 0;
                owner.hurt(owner.damageSources().fellOutOfWorld(), 1000);
            }
            helper.assertTrue(ArenaDeath.isDead(owner), "le propriétaire n'est pas en mort d'arène");
            final List<ArenaSoldier> troops = ArenaReinforcements.troopsOf(owner.getUUID());
            helper.assertTrue(troops.size() == 3, troops.size() + " soldats au lieu de 3 après la mort du propriétaire");
            final ArenaSoldier soldier = troops.stream().filter(t -> t.getClass() == ArenaSoldier.class).findFirst().orElseThrow();
            final ArenaSoldier archer = troops.stream().filter(t -> t instanceof ArenaArcher).findFirst().orElseThrow();
            helper.assertTrue(ArenaReinforcements.isEnemy(soldier, enemy), "l'ennemi n'est plus une cible");
            helper.assertTrue(hurtBy(enemy, () -> soldier.doHurtTarget(enemy)),
              "propriétaire mort : un légionnaire ne blesse pas l'ennemi : " + describe(troops, enemy));
            helper.assertTrue(hurtBy(enemy, () -> enemy.hurt(enemy.damageSources().arrow(new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null), archer), 4)),
              "propriétaire mort : une flèche de l'archère ne blesse pas l'ennemi");
            done(owner, enemy);
        }, owner, enemy));
    }

    /** The owner leaves the arena: soldiers and banner go at once. */
    @GameTest(template = "empty", batch = "arene_renforts_sortie", timeoutTicks = 200)
    public static void soldiersGoAtTheOwnersExit(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer owner = fighter(helper, 531);
        step(() -> {
            floor(owner);
            plantBanner(helper, owner);
        }, owner);
        helper.runAfterDelay(ArenaReinforcements.LAND_TICKS + 5, () -> step(() -> {
            final List<ArenaSoldier> troops = ArenaReinforcements.troopsOf(owner.getUUID());
            helper.assertTrue(troops.size() == 3, "pas 3 soldats");
            final List<Entity> all = new ArrayList<>(troops);
            all.addAll(ArenaReinforcements.bannersOf(owner.getUUID()));
            ArenaSessions.exit(owner, true);
            helper.assertTrue(all.stream().allMatch(Entity::isRemoved), "soldats ou bannière restés après la sortie");
            helper.assertTrue(ArenaReinforcements.troopsOf(owner.getUUID()).isEmpty(), "soldats encore suivis après la sortie");
            done(owner);
            helper.succeed();
        }, owner));
    }

    /** Nothing of MineColonies anywhere in the soldiers' or the banner's classes, superclasses and interfaces. */
    @GameTest(template = "empty", batch = "arene_renforts_classes")
    public static void noMineColoniesInTheSoldiersHierarchy(final GameTestHelper helper)
    {
        for (final Class<?> type : List.of(ArenaSoldier.class, ArenaArcher.class, ArenaBannerEntity.class))
        {
            final List<String> found = new ArrayList<>();
            walk(type, found);
            helper.assertTrue(found.isEmpty(), type.getSimpleName() + " hérite de MineColonies : " + found);
        }
        helper.succeed();
    }

    private static void walk(final Class<?> type, final List<String> found)
    {
        if (type == null)
        {
            return;
        }
        if (type.getName().startsWith("com.minecolonies") || type.getName().startsWith("com.ldtteam"))
        {
            found.add(type.getName());
        }
        walk(type.getSuperclass(), found);
        for (final Class<?> implemented : type.getInterfaces())
        {
            walk(implemented, found);
        }
    }

    /** What a failure needs to tell: difficulty, the target's state, each soldier's tick, place and target. */
    private static String describe(final List<ArenaSoldier> troops, final ServerPlayer enemy)
    {
        final StringBuilder text = new StringBuilder("difficulté ").append(enemy.level().getDifficulty())
          .append(", ennemi ").append(enemy.getHealth()).append(" PV en ").append(enemy.blockPosition())
          .append(enemy.isInvulnerable() ? " invulnérable" : "").append(" mode ").append(enemy.gameMode.getGameModeForPlayer())
          .append(" mort d'arène ").append(ArenaDeath.isDead(enemy)).append(" invulnérable au coup ").append(troops.isEmpty() ? "?" : enemy.isInvulnerableTo(enemy.damageSources().mobAttack(troops.get(0))))
          .append(" naissance ").append(spawnInvulnerable(enemy)).append(" ennemi ").append(troops.isEmpty() ? "?" : ArenaReinforcements.isEnemy(troops.get(0), enemy));
        for (final ArenaSoldier troop : troops)
        {
            text.append(" ; ").append(troop.getClass().getSimpleName()).append(" tick ").append(troop.tickCount).append(" en ").append(troop.blockPosition())
              .append(" sol ").append(troop.onGround()).append(" cible ").append(troop.getTarget() == null ? "-" : troop.getTarget().getScoreboardName())
              .append(" voit ").append(troop.hasLineOfSight(enemy)).append(" attaque ").append(troop.canAttack(enemy));
        }
        return text.toString();
    }

    /**
     * A joined player cannot be hurt for 60 ticks, counted down as the player ticks; a mock player in the arena does not
     * always tick, so it can stay invulnerable for the whole test (as its hurt cooldown, which the tests clear too).
     */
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

    private static String spawnInvulnerable(final ServerPlayer player)
    {
        try
        {
            final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            field.setAccessible(true);
            return String.valueOf(field.get(player));
        }
        catch (final ReflectiveOperationException e)
        {
            return "?";
        }
    }

    /** Where the owner and their banners stand, when the soldiers are not there. */
    private static String state(final ServerPlayer owner)
    {
        final StringBuilder text = new StringBuilder("tick ").append(owner.server.getTickCount()).append(", propriétaire en partie ")
          .append(ArenaCamps.hasSession(owner)).append(" mort ").append(ArenaDeath.isDead(owner)).append(" monde ").append(owner.level().dimension().location())
          .append(" en ").append(owner.blockPosition()).append(" retiré ").append(owner.isRemoved());
        for (final ArenaBannerEntity banner : ArenaReinforcements.bannersOf(owner.getUUID()))
        {
            text.append(" ; bannière plantée au tick ").append(banner.plantedAt()).append(" posée ").append(banner.landed())
              .append(" monde ").append(banner.level().dimension().location()).append(" en ").append(banner.blockPosition());
        }
        text.append(" ; entités de soldats : ").append(remaining(owner));
        return text.toString();
    }

    private static List<Entity> remaining(final ServerPlayer owner)
    {
        final List<Entity> left = new ArrayList<>();
        for (final Entity entity : owner.serverLevel().getAllEntities())
        {
            if (entity instanceof ArenaSoldier soldier && owner.getUUID().equals(soldier.getOwnerUUID()))
            {
                left.add(entity);
            }
        }
        return left;
    }
}
