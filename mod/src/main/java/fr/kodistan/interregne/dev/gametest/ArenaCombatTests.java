package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonParser;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaKillCredit;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTeams;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.politics.Alliances;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.near;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * Fighting in the arena (mod/docs/mode-pvp.md, 3.6 to 3.8): the arena death state and the respawn at the chosen point,
 * spawn protection, no damage within a colony (blows, arrows, Spell Engine area spells), the camp teams Spell Engine
 * needs, the colony color kept in the arena, and who gets the kill. Real mock players (see ArenaSessionTests); their
 * colonies come from the resolver, MineColonies knows none of them.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaCombatTests
{
    private static final String BATCH = "arene_combat";
    /** Tests of one batch run side by side: one resolver for them all, each test adds its own players. */
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    /** A player's spawn invulnerability after joining (ServerPlayer.spawnInvulnerableTime), then a little margin. */
    private static final int JOINED = 65;

    private ArenaCombatTests()
    {
    }

    private static IColony officerOf(final int id)
    {
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        return colony(id, officer);
    }

    /** A player who enters the arena for this colony (null: without one). */
    private static ServerPlayer fighter(final GameTestHelper helper, final Integer colony)
    {
        final ServerPlayer player = player(helper);
        if (colony != null)
        {
            COLONIES.put(player.getUUID(), officerOf(colony));
        }
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final BlockPos pos)
    {
        if (level.getBlockState(pos.below()).isAir())
        {
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    private static void done(final ServerPlayer... players)
    {
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            COLONIES.remove(player.getUUID());
            leave(player);
        }
    }

    /**
     * Whether a blow lands. The hurt cooldown is cleared first: a mock player's is never counted down (that happens in
     * the tick its connection would drive), so one earlier hit would block every later one.
     */
    private static boolean hurts(final ServerPlayer victim, final ServerPlayer attacker)
    {
        victim.invulnerableTime = 0;
        final float before = victim.getHealth();
        victim.hurt(victim.damageSources().playerAttack(attacker), 4);
        return victim.getHealth() < before;
    }

    /** ServerPlayer.spawnInvulnerableTime, private, counted down only when the player ticks. */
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

    private static boolean shoots(final ServerPlayer victim, final ServerPlayer archer)
    {
        victim.invulnerableTime = 0;
        final float before = victim.getHealth();
        final Arrow arrow = new Arrow(archer.level(), archer, new ItemStack(Items.ARROW), null);
        victim.hurt(victim.damageSources().arrow(arrow, archer), 4);
        return victim.getHealth() < before;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Death state and respawn

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aDeathIsTheArenaDeathStateThenTheChosenSpawn(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer player = fighter(helper, null);
        final ServerPlayer enemy = fighter(helper, null);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final String camp = ArenaTeams.campOf(player);
        helper.assertTrue(player.getTeam() != null && camp.equals(player.getTeam().getName()), "pas dans son équipe de camp : " + player.getTeam());

        // Mock players are only ticked where they joined: their 3 s of spawn invulnerability must run out there first
        helper.runAfterDelay(JOINED, () -> {
            player.hurt(player.damageSources().fellOutOfWorld(), 1000);
            helper.assertTrue(ArenaDeath.isDead(player), "pas dans l'état de mort d'arène");
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "mode " + player.gameMode.getGameModeForPlayer() + " au lieu d'Aventure");
            helper.assertTrue(player.isInvisible(), "visible");
            helper.assertTrue(player.getMainHandItem().isEmpty() && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && player.getInventory().isEmpty(),
              "objets encore sur le mort");
            final float health = player.getHealth();
            // The fatal blow left a hurt cooldown that would refuse these on its own: cleared before each one, the void too
            for (final DamageSource source : List.of(player.damageSources().playerAttack(enemy), player.damageSources().generic(),
              player.damageSources().fellOutOfWorld()))
            {
                player.invulnerableTime = 0;
                helper.assertFalse(player.hurt(source, 6), "le mort prend des dégâts : " + source.getMsgId());
            }
            helper.assertTrue(player.getHealth() == health, "le mort a perdu de la vie");
            helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0 && player.getAttributeValue(Attributes.JUMP_STRENGTH) == 0
              && player.getAttributeValue(Attributes.GRAVITY) == 0, "le mort peut bouger");
            final PlayerTeam dead = player.getTeam();
            helper.assertTrue(dead != null && ArenaTeams.DEAD.equals(dead.getName()) && dead.getCollisionRule() == Team.CollisionRule.NEVER,
              "pas dans l'équipe des morts sans collision : " + dead);
            helper.assertTrue(player.blockPosition().equals(arena.deathViewOrDefault()), "pas au point de vue des morts : " + player.blockPosition());
            helper.assertFalse(arena.box().isInside(player.blockPosition()), "le mort attend dans l'espace de jeu : " + player.blockPosition());
            helper.assertFalse(player.canBeHitByProjectile(), "un projectile peut toucher le mort");

            // Another point than the preselected one, or a choice that is never taken would still pass
            final int preselected = ArenaDeath.chosenSpawn(player);
            final int count = arena.spawns().size();
            helper.assertTrue(preselected >= 0 && preselected < count, "point présélectionné hors bornes : " + preselected);
            for (final int outOfRange : new int[] {-1, count})
            {
                ArenaDeath.choose(player, outOfRange);
                helper.assertTrue(ArenaDeath.chosenSpawn(player) == preselected, "choix hors bornes " + outOfRange + " pris : " + ArenaDeath.chosenSpawn(player));
            }
            final int pick = (preselected + 1) % count;
            ArenaDeath.choose(player, pick);
            helper.assertTrue(ArenaDeath.chosenSpawn(player) == pick, "choix " + pick + " ignoré : " + ArenaDeath.chosenSpawn(player));
            final BlockPos chosen = arena.spawns().get(pick).pos();
            helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 2, () -> {
                helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu après le compte à rebours");
                helper.assertTrue(player.blockPosition().equals(chosen), "pas au point choisi : " + player.blockPosition() + " au lieu de " + chosen);
                helper.assertFalse(player.isInvisible(), "toujours invisible");
                helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && player.getAttributeValue(Attributes.GRAVITY) > 0, "toujours immobile");
                helper.assertTrue(player.getMainHandItem().is(Items.IRON_SWORD), "pas de kit à la réapparition");
                helper.assertTrue(player.getTeam() != null && camp.equals(player.getTeam().getName()), "pas revenu dans son équipe de camp");
                helper.assertTrue(ArenaDeath.isProtected(player), "pas protégé à la réapparition");
                helper.assertTrue(player.getHealth() == player.getMaxHealth(), "pas réapparu en pleine vie");
                helper.assertTrue(player.canBeHitByProjectile(), "les projectiles traversent le réapparu");

                standAt(enemy, level, chosen.offset(2, 0, 0));
                helper.assertFalse(hurts(player, enemy), "la protection n'arrête pas un coup");
                helper.assertTrue(hurts(enemy, player), "le coup du protégé ne porte pas");
                helper.assertFalse(ArenaDeath.isProtected(player), "la protection n'a pas sauté au premier coup donné");
                helper.assertTrue(hurts(player, enemy), "toujours protégé après avoir frappé");
                done(player, enemy);
                helper.succeed();
            });
        });
    }

    /** Dead, then sent to a player of the Overworld: the exit gives everything back and sends home, not there. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aDeadPlayerSentAwayLeavesAndGoesHome(final GameTestHelper helper)
    {
        openPlain(helper);
        final ServerPlayer player = player(helper);
        player.getInventory().setItem(4, new ItemStack(Items.EMERALD, 7));
        final ArenaSessionTests.ResourceKeyPos departure = ArenaSessionTests.ResourceKeyPos.of(player);
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        final ServerPlayer target = player(helper);
        target.teleportTo(helper.getLevel(), target.getX() + 300, target.getY(), target.getZ() + 300, 0, 0);

        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(ArenaDeath.isDead(player), "pas mort d'arène");
        player.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), 0, 0);
        helper.assertFalse(ArenaSessions.inGame(player), "pas de sortie");
        helper.assertFalse(ArenaDeath.isDead(player), "toujours mort d'arène");
        near(helper, player, departure, "renvoi");
        helper.assertFalse(player.isInvisible(), "toujours invisible");
        helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0 && player.getAttributeValue(Attributes.GRAVITY) > 0, "toujours immobile");
        helper.assertTrue(player.getTeam() == null, "équipe d'arène restée : " + player.getTeam());
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 7, "inventaire non rendu");
        leave(player);
        leave(target);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Camps

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void noDamageWithinAColonyButBetweenAllies(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        openPlain(helper);
        final ServerPlayer one = fighter(helper, 9_401);
        final ServerPlayer two = fighter(helper, 9_401);
        final ServerPlayer ally = fighter(helper, 9_402);
        final Alliances alliances = Alliances.get(server);
        alliances.doPropose(9_401, 9_402);
        alliances.doAccept(9_402, 9_401);
        helper.assertTrue(alliances.areAllied(9_401, 9_402), "alliance non signée");
        helper.assertTrue(one.getTeam() != null && one.getTeam() == two.getTeam() && "arene_c9401".equals(one.getTeam().getName()),
          "pas dans l'équipe de leur colonie : " + one.getTeam());
        helper.assertFalse(one.getTeam().isAllowFriendlyFire(), "tir ami permis");
        helper.assertTrue(ally.getTeam() != null && "arene_c9402".equals(ally.getTeam().getName()), "équipe de l'allié : " + ally.getTeam());

        helper.runAfterDelay(JOINED, () -> {
            helper.assertFalse(hurts(two, one), "un coup blesse un joueur de la même colonie");
            helper.assertFalse(shoots(one, two), "une flèche blesse un joueur de la même colonie");
            helper.assertTrue(hurts(one, ally), "un allié d'une autre colonie ne blesse pas");
            helper.assertTrue(shoots(two, ally), "la flèche d'un allié d'une autre colonie ne blesse pas");
            alliances.doBreak(9_401, 9_402);
            done(one, two, ally);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void areaSpellsHitOtherCampsAndEnemyHealsMiss(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer caster = fighter(helper, 9_411);
        final ServerPlayer mate = fighter(helper, 9_411);
        final ServerPlayer enemy = fighter(helper, 9_412);
        final ServerPlayer loner = fighter(helper, null);
        // In the open air above the east balcony (Y98 since the rebuild), clear of its walls and roof
        final BlockPos at = arena.spawns().getFirst().pos().offset(-6, 8, 0);
        // Spell Engine only reaches targets in line of sight: no piece of the arena between the caster and them
        BlockPos.betweenClosed(at.offset(-3, 0, -3), at.offset(3, 2, 3)).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        standAt(caster, level, at);
        standAt(mate, level, at.offset(2, 0, 0));
        standAt(enemy, level, at.offset(0, 0, 2));
        standAt(loner, level, at.offset(-2, 0, 0));

        helper.runAfterDelay(JOINED, () -> {
            // Up there, out of the chunk they joined in, mock players may not tick: their spawn invulnerability would stay
            for (final ServerPlayer player : List.of(caster, mate, enemy, loner))
            {
                endSpawnInvulnerability(player);
            }
            final float mateBefore = mate.getHealth();
            final float enemyBefore = enemy.getHealth();
            final float lonerBefore = loner.getHealth();
            areaImpact(helper, caster, "fire", "{\"type\": \"DAMAGE\", \"damage\": {\"spell_power_coefficient\": 1.0}}");
            if (enemy.getHealth() >= enemyBefore)
            {
                // What Spell Engine looks at before an area hit: where, line of sight, teams; then a plain blow as control
                final String seen = "lanceur " + caster.blockPosition().toShortString() + " équipe " + (caster.getTeam() == null ? "-" : caster.getTeam().getName())
                  + ", ennemi " + enemy.blockPosition().toShortString() + " équipe " + (enemy.getTeam() == null ? "-" : enemy.getTeam().getName())
                  + ", voit " + caster.hasLineOfSight(enemy) + ", allié " + caster.isAlliedTo(enemy) + ", protégé " + ArenaDeath.isProtected(enemy)
                  + ", sans colonie touché " + (loner.getHealth() < lonerBefore) + ", coup direct " + hurts(enemy, caster);
                throw new GameTestAssertException("le sort de zone ne blesse pas l'autre colonie : " + seen);
            }
            helper.assertTrue(loner.getHealth() < lonerBefore, "le sort de zone ne blesse pas le joueur sans colonie");
            helper.assertTrue(mate.getHealth() == mateBefore, "le sort de zone blesse la colonie du lanceur");

            final float hurtLoner = loner.getHealth();
            mate.hurt(mate.damageSources().generic(), 6);
            final float hurtMate = mate.getHealth();
            // The enemy's area heal reaches neither the player without a colony nor the other colony; the caster's heals his own
            areaImpact(helper, enemy, "healing", "{\"type\": \"HEAL\", \"heal\": {\"spell_power_coefficient\": 1.0}}");
            helper.assertTrue(loner.getHealth() == hurtLoner, "le soin de zone ennemi soigne le joueur sans colonie");
            helper.assertTrue(mate.getHealth() == hurtMate, "le soin de zone ennemi soigne l'autre colonie");
            areaImpact(helper, caster, "healing", "{\"type\": \"HEAL\", \"heal\": {\"spell_power_coefficient\": 1.0}}");
            helper.assertTrue(mate.getHealth() > hurtMate, "le soin de zone ne soigne pas sa propre colonie");
            done(caster, mate, enemy, loner);
            helper.succeed();
        });
    }

    /**
     * A Spell Engine area impact around the caster, as an area spell lands: Spell Engine is not a compile dependency, so
     * by reflection, on a spell decoded by Spell Engine's own codec.
     */
    private static void areaImpact(final GameTestHelper helper, final ServerPlayer caster, final String school, final String action)
    {
        try
        {
            final Class<?> registry = Class.forName("net.spell_engine.api.spell.registry.SpellRegistry");
            final Codec<?> codec = (Codec<?>) registry.getField("CODEC").get(null);
            final Object spell = codec.parse(JsonOps.INSTANCE, JsonParser.parseString(
              "{\"school\": \"" + school + "\", \"range\": 0, \"area_impact\": {\"radius\": 5, \"area\": {}}, \"impacts\": [{\"action\": " + action + "}]}"))
              .getOrThrow();
            final Class<?> spellClass = Class.forName("net.spell_engine.api.spell.Spell");
            final Object area = spellClass.getField("area_impact").get(spell);
            final List<?> impacts = (List<?>) spellClass.getField("impacts").get(spell);
            final Class<?> schoolClass = Class.forName("net.spell_power.api.SpellSchool");
            final Object spellSchool = Class.forName("net.spell_power.api.SpellSchools").getMethod("getSchool", String.class).invoke(null, school);
            final Class<?> resultClass = Class.forName("net.spell_power.api.SpellPower$Result");
            final Object power = resultClass.getConstructor(schoolClass, double.class, double.class, double.class).newInstance(spellSchool, 10.0, 0.0, 0.0);
            final Class<?> contextClass = Class.forName("net.spell_engine.internals.SpellExecution$ImpactContext");
            Object context = contextClass.getConstructor().newInstance();
            context = contextClass.getMethod("power", resultClass).invoke(context, power);
            context = contextClass.getMethod("position", Vec3.class).invoke(context, caster.position());
            final Method perform = Class.forName("net.spell_engine.internals.impact.SpellImpacts").getMethod("lookupAndPerformAreaImpact",
              Class.forName("net.spell_engine.api.spell.Spell$AreaImpact"), Holder.class, LivingEntity.class, Entity.class, Entity.class, List.class,
              contextClass, boolean.class);
            for (final ServerPlayer player : caster.serverLevel().players())
            {
                player.invulnerableTime = 0;
            }
            perform.invoke(null, area, registered(caster.server, registry, spell), caster, null, caster, impacts, context, false);
        }
        catch (final InvocationTargetException e)
        {
            InterregneMod.LOGGER.error("Sort de zone Spell Engine en échec", e.getCause());
            throw new GameTestAssertException("sort de zone Spell Engine en échec : " + e.getCause());
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            throw new GameTestAssertException("Spell Engine absent ou API changée (cible gametest de env/mods.txt) : " + e);
        }
    }

    /** A holder with a key, as a spell from the registry has: Spell Engine reads the spell's id from it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Holder<?> registered(final MinecraftServer server, final Class<?> registry, final Object spell) throws ReflectiveOperationException
    {
        final ResourceKey key = (ResourceKey) registry.getField("KEY").get(null);
        final Registry<?> spells = server.registryAccess().registryOrThrow(key);
        final Holder.Reference reference = Holder.Reference.createStandAlone((HolderOwner) spells.holderOwner(),
          ResourceKey.create(key, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_test_zone")));
        final Method bindValue = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
        bindValue.setAccessible(true);
        bindValue.invoke(reference, spell);
        final Method bindTags = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bindTags.setAccessible(true);
        bindTags.invoke(reference, List.of());
        return reference;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theColonyColorStaysInTheArena(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        openPlain(helper);
        final ColonyColors colors = ColonyColors.get(server);
        colors.assign(officerOf(9_421));
        final ServerPlayer player = fighter(helper, 9_421);
        ColonyColors.sync(server);
        final Integer color = ColonyColors.of(player);
        helper.assertTrue(color != null && color.equals(ColonyColors.ofColony(9_421, false)),
          "couleur du joueur en arène : " + color + " au lieu de " + ColonyColors.ofColony(9_421, false));
        ArenaSessions.exit(player, true);
        ColonyColors.sync(server);
        helper.assertTrue(ColonyColors.of(player) == null, "couleur d'arène restée après la sortie");
        COLONIES.remove(player.getUUID());
        leave(player);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Kill credit

    /** A victim pushed under the arena's deathBelow height {@code delay} ticks after a hit. */
    private static void voidAfterAHit(final GameTestHelper helper, final int delay, final boolean credited)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer victim = fighter(helper, null);
        final ServerPlayer attacker = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> {
            helper.assertTrue(hurts(victim, attacker), "le coup ne porte pas");
            helper.runAfterDelay(delay, () -> {
                victim.teleportTo(victim.getX(), arena.deathBelow() - 5, victim.getZ());
                helper.runAfterDelay(2, () -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "pas mort sous la hauteur de mort de l'arène");
                    final UUID expected = credited ? attacker.getUUID() : null;
                    helper.assertTrue(java.util.Objects.equals(kill.killer(), expected), "kill crédité à " + kill.killer() + " au lieu de " + expected);
                    done(victim, attacker);
                    helper.succeed();
                });
            });
        });
    }

    /** A fall under deathBelow is watched from where the player last stood, not from the void under the arena. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aFallIsWatchedFromWhereThePlayerLastStood(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final ArenaDefinition arena = openPlain(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer player = fighter(helper, null);
        final BlockPos edge = arena.spawns().get(0).pos().offset(3, 0, 3);
        helper.runAfterDelay(JOINED, () -> {
            level.setBlock(edge.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            standAt(player, level, edge);
            helper.runAfterDelay(2, () -> {
                player.teleportTo(player.getX(), arena.deathBelow() - 1, player.getZ());
                helper.runAfterDelay(2, () -> {
                    helper.assertTrue(ArenaDeath.isDead(player), "pas mort sous la hauteur de mort de l'arène");
                    final Vec3 focus = ArenaDeath.deathFocus(player);
                    helper.assertTrue(focus != null && focus.distanceTo(Vec3.atBottomCenterOf(edge)) < 0.01,
                      "la caméra de mort regarde " + focus + " au lieu du dernier sol " + edge);
                    done(player);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void theVoidFiveSecondsAfterAHitIsCredited(final GameTestHelper helper)
    {
        voidAfterAHit(helper, 5 * 20, true);
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void theVoidFifteenSecondsAfterAHitIsNobodys(final GameTestHelper helper)
    {
        voidAfterAHit(helper, 15 * 20, false);
    }

    /**
     * The attacker leaves right after the hit, by the exit (still online) or by logging out: the victim's fall then is
     * nobody's, nor is the victim's logout.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void anAttackerWhoLeftKillsNobody(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        final ArenaDefinition arena = openPlain(helper);
        final ServerPlayer victim = fighter(helper, null);
        final ServerPlayer attacker = fighter(helper, null);
        final ServerPlayer quitter = fighter(helper, null);
        final ServerPlayer runaway = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> {
            helper.assertTrue(hurts(victim, attacker), "le coup ne porte pas");
            helper.assertTrue(hurts(quitter, runaway), "le coup ne porte pas");
            ArenaSessions.exit(attacker, true);
            done(runaway);
            helper.runAfterDelay(20, () -> {
                victim.teleportTo(victim.getX(), arena.deathBelow() - 5, victim.getZ());
                leave(quitter);
                helper.assertTrue(ArenaKillCredit.lastKill(quitter.getUUID()) == null, "déconnexion créditée à un joueur sorti : " + ArenaKillCredit.lastKill(quitter.getUUID()));
                helper.runAfterDelay(2, () -> {
                    final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                    helper.assertTrue(kill != null && ArenaDeath.isDead(victim), "pas mort sous la hauteur de mort de l'arène");
                    helper.assertTrue(kill.killer() == null, "kill crédité à un joueur sorti : " + kill.killer());
                    done(victim, attacker);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void aLogoutFiveSecondsAfterAHitIsCredited(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        openPlain(helper);
        final ServerPlayer victim = fighter(helper, null);
        final ServerPlayer attacker = fighter(helper, null);
        helper.runAfterDelay(JOINED, () -> {
            helper.assertTrue(hurts(victim, attacker), "le coup ne porte pas");
            helper.runAfterDelay(5 * 20, () -> {
                leave(victim);
                final ArenaKillCredit.Kill kill = ArenaKillCredit.lastKill(victim.getUUID());
                helper.assertTrue(kill != null && kill.logout() && attacker.getUUID().equals(kill.killer()), "déconnexion non créditée : " + kill);
                done(attacker);
                helper.succeed();
            });
        });
    }
}
