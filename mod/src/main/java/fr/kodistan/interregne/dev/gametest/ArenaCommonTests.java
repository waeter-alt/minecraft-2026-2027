package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonParser;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBounty;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaEquipment;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaLifeShards;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaScore;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaStreakRewards;
import fr.kodistan.interregne.arena.entity.ArenaLifeShard;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaFrenzy;
import fr.kodistan.interregne.network.ArenaHitPayload;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The common items of the lots 5 to 8 (mod/docs/arenes-gameplay.md, 5) in the real arena, with real mock players (see
 * {@link ArenaSessionTests}): the arena equipment at the entry and at the respawn, the bounty put at 5 kills in a row,
 * claimed with a heal and no extra Influence, lifted at the exit without paying anybody; the series rewards; the life
 * shard dropped by a victim and its health; the Frenzy that fills the crystals and not the bonuses; the hit marker sent
 * to the hitter. One batch per test: the bounty, the score and the hit sink are shared by the whole server.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaCommonTests
{
    /** A player's spawn invulnerability after joining, then a little margin. */
    private static final int JOINED = 65;
    private static final String ARCHER_KIT = """
      {"nom": "Base", "icone": "minecraft:bow", "prix": 0, "ordre": 0,
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:bow"}}]}""";
    private static final ResourceLocation GRAPPLE = ResourceLocation.fromNamespaceAndPath("donjon", "grappin");

    private ArenaCommonTests()
    {
    }

    private static void kill(final ServerPlayer victim, final ServerPlayer attacker)
    {
        // The cooldown of a mock player never counts down
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().playerAttack(attacker), 1000);
    }

    /** Les Portes without the lots 5 to 8 fields (no safe zone around the spawns), until {@link #done}. */
    private static void plain()
    {
        ArenaLayouts.override("portes", ArenaLayout.EMPTY);
    }

    /** The middle of the arena's box: out of every safe zone, whatever the file has. */
    private static Vec3 middle(final ArenaDefinition arena)
    {
        return AABB.of(arena.box()).getCenter();
    }

    private static void done(final ServerPlayer... players)
    {
        ArenaLayouts.clearOverride("portes");
        // The shards of this test's deaths go with it: none heals a player of a later test at the same spawn
        final ArenaDefinition portes = fr.kodistan.interregne.arena.Arenas.get("portes");
        final ServerLevel level = portes == null || players.length == 0 ? null : ArenaImporter.level(players[0].server, portes);
        if (level != null)
        {
            level.getEntitiesOfClass(ArenaLifeShard.class, AABB.of(portes.box()).inflate(2)).forEach(Entity::discard);
        }
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            ArenaSessionTests.leave(player);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /**
     * The equipment of the arena file at the entry (slot 7, unbreakable) and again at the respawn; an unknown id is
     * skipped without stopping the rest; the grapple of the {@code donjon} mod when it is loaded, and its hook taken
     * away at the death.
     */
    @GameTest(template = "empty", batch = "arene_communs_equipement", timeoutTicks = 500)
    public static void theEquipmentComesAtTheEntryAndAtTheRespawn(final GameTestHelper helper)
    {
        final boolean grapple = BuiltInRegistries.ITEM.containsKey(GRAPPLE);
        final String json = "{\"equipement\": ["
          + "{\"case\": \"barre:7\", \"pile\": {\"id\": \"minecraft:fishing_rod\"}},"
          + "{\"case\": \"sac:2\", \"pile\": {\"id\": \"inconnu:objet_absent\"}}"
          + (grapple ? ",{\"case\": \"barre:6\", \"pile\": {\"id\": \"donjon:grappin\"}}" : "")
          + "]}";
        ArenaLayouts.override("portes", ArenaLayout.parse("portes", JsonParser.parseString(json).getAsJsonObject()));
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaLayouts.clearOverride("portes");
            ArenaCamps.setResolver(null);
            done(player);
        };
        ArenaPickupTests.step(cleanup, () -> {
            ArenaSessionTests.enter(helper, player);
            check(helper, player, grapple, "à l'entrée");
            helper.assertTrue(ArenaSessionTests.count(player, Items.IRON_SWORD) == 1, "le kit n'est plus donné à côté de l'équipement");
        });
        // A hook only counts once the player's chunk is loaded with its entities (an entity added before is not seen)
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.whenLoaded(helper, player.serverLevel(), player.blockPosition(), 100,
          () -> ArenaPickupTests.step(cleanup, () -> {
              final EntityType<?> hookType = BuiltInRegistries.ENTITY_TYPE.containsKey(ArenaEquipment.HOOK)
                ? BuiltInRegistries.ENTITY_TYPE.get(ArenaEquipment.HOOK) : null;
              final Entity created = hookType == null ? null : hookType.create(player.serverLevel());
              final Projectile hook = created instanceof Projectile projectile ? projectile : null;
              if (hook != null)
              {
                  hook.setOwner(player);
                  hook.moveTo(player.getX(), player.getY() + 3, player.getZ());
                  helper.assertTrue(player.serverLevel().addFreshEntity(hook), "crochet d'essai refusé");
              }
              final ChunkPos chunk = player.chunkPosition();
              player.serverLevel().setChunkForced(chunk.x, chunk.z, false);
              player.hurt(player.damageSources().fellOutOfWorld(), 1000);
              helper.assertTrue(player.getInventory().isEmpty(), "l'équipement reste au mort");
              if (hook != null)
              {
                  helper.assertTrue(hook.isRemoved(), "le crochet du grappin du mort n'est pas retiré");
              }
              helper.runAfterDelay(Config.ARENA_RESPAWN_SECONDS.get() * 20 + 5, () -> ArenaPickupTests.step(cleanup, () -> {
                  check(helper, player, grapple, "à la réapparition");
                  cleanup.run();
                  helper.succeed();
              }));
          })));
    }

    private static void check(final GameTestHelper helper, final ServerPlayer player, final boolean grapple, final String when)
    {
        helper.assertTrue(player.getInventory().getItem(7).is(Items.FISHING_ROD), "pas de canne en case 7 " + when + " : " + player.getInventory().getItem(7));
        helper.assertTrue(player.getInventory().getItem(7).has(DataComponents.UNBREAKABLE), "l'équipement s'use " + when);
        helper.assertTrue(ArenaSessionTests.count(player, Items.FISHING_ROD) == 1, "équipement donné deux fois " + when);
        if (grapple)
        {
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(player.getInventory().getItem(6).getItem()).equals(GRAPPLE),
              "pas de grappin en case 6 " + when + " : " + player.getInventory().getItem(6));
        }
    }

    /**
     * No bounty under the threshold; one at 5 kills in a row, the leader glowing; the leader killed: the hunter healed
     * in full and paid exactly the kill's own Influence, nothing more; a bounty lifted at its holder's exit, nobody paid.
     */
    @GameTest(template = "empty", batch = "arene_communs_prime", timeoutTicks = 300)
    public static void theBountyComesAtFiveAndPaysNoExtraInfluence(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        plain();
        ArenaSessionTests.open(helper);
        final ServerPlayer leader = ArenaSessionTests.player(helper);
        final ServerPlayer first = ArenaSessionTests.player(helper);
        final ServerPlayer second = ArenaSessionTests.player(helper);
        final ServerPlayer hunter = ArenaSessionTests.player(helper);
        final int[] leaderStreak = {4};
        ArenaBounty.streaksForTest(p -> p == leader ? leaderStreak[0] : 0);
        final AtomicReference<ArenaScore.Result> lastKill = new AtomicReference<>();
        final ArenaScoring.KillListener listener = (victim, killer, result) -> lastKill.set(result);
        ArenaScoring.addKillListener(listener);
        final Runnable cleanup = () -> {
            ArenaScoring.removeKillListener(listener);
            ArenaBounty.resetForTest(server);
            ArenaCamps.setResolver(null);
            done(leader, first, second, hunter);
        };
        for (final ServerPlayer player : List.of(leader, first, second, hunter))
        {
            ArenaSessionTests.enter(helper, player);
        }
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            kill(first, leader);
            helper.assertTrue(ArenaBounty.holder() == null, "prime posée sous le seuil (série 4)");

            leaderStreak[0] = Config.ARENA_BOUNTY_STREAK.get();
            kill(second, leader);
            helper.assertTrue(leader.getUUID().equals(ArenaBounty.holder()), "pas de prime à une série de " + leaderStreak[0]);
            helper.assertTrue(leader.hasGlowingTag(), "le meneur ne brille pas");

            hunter.setHealth(6);
            final long before = ArenaScoring.colonyInfluence(hunter);
            kill(leader, hunter);
            final ArenaScore.Result result = lastKill.get();
            helper.assertTrue(ArenaBounty.holder() == null, "prime pas levée à la mort du meneur");
            helper.assertFalse(leader.hasGlowingTag(), "le meneur abattu brille encore");
            helper.assertTrue(hunter.getHealth() == hunter.getMaxHealth(), "chasseur pas soigné en entier : " + hunter.getHealth());
            final long earned = ArenaScoring.colonyInfluence(hunter) - before;
            helper.assertTrue(result != null && earned == result.influence(),
              "la prime paie en plus du kill : " + earned + " Influence pour un kill qui vaut " + (result == null ? "?" : result.influence()));

            // A bounty lifted at the exit: nobody gets anything
            helper.assertTrue(ArenaBounty.force(hunter) && hunter.getUUID().equals(ArenaBounty.holder()), "pas de prime sur le chasseur à son tour");
            final List<Long> influences = new ArrayList<>();
            for (final ServerPlayer player : List.of(leader, first, second, hunter))
            {
                influences.add(fr.kodistan.interregne.politics.Influence.get(server, ArenaSessionTests.aloneId(player)));
            }
            helper.assertTrue(ArenaSessions.exit(hunter, true), "sortie refusée");
            helper.assertTrue(ArenaBounty.holder() == null, "prime pas levée à la sortie");
            helper.assertFalse(hunter.hasGlowingTag(), "le joueur sorti brille encore");
            final List<ServerPlayer> all = List.of(leader, first, second, hunter);
            for (int i = 0; i < all.size(); i++)
            {
                // read by colony id: the exit ends the session, and with it colonyInfluence
                helper.assertTrue(fr.kodistan.interregne.politics.Influence.get(server, ArenaSessionTests.aloneId(all.get(i))) == influences.get(i),
                  "la sortie du meneur a payé quelqu'un : " + all.get(i).getGameProfile().getName());
            }
            cleanup.run();
            helper.succeed();
        }));
    }

    /** 3: Haste; 5: every cooldown cleared; 7: full heal and cooldowns cleared; nothing for a series without a reward. */
    @GameTest(template = "empty", batch = "arene_communs_serie", timeoutTicks = 200)
    public static void theSeriesRewardsAreGiven(final GameTestHelper helper)
    {
        ArenaPickupTests.kit(ARCHER_KIT);
        plain();
        ArenaSessionTests.open(helper);
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaLayouts.clearOverride("portes");
            ArenaPickupTests.done(player);
        };
        ArenaSessionTests.enter(helper, player);
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            // A boost pedestal near the spawn may have been drawn meanwhile
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
            helper.assertTrue(ArenaStreakRewards.reward(player, 4) == null, "une récompense pour une série de 4");
            // A kill that leaves the series at 3 (unpaid, or by a reinforcement) never pays the step of 3 again
            helper.assertTrue(ArenaStreakRewards.reward(player, new ArenaScore.Result(ArenaScore.Unpaid.SAME_VICTIM, false, false, 0, 0, false, 0)) == null,
              "une récompense pour un kill sans gain");
            helper.assertTrue(ArenaStreakRewards.reward(player, new ArenaScore.Result(null, true, false, 0, 0, false, 5)) == null,
              "une récompense pour un kill de renfort");
            helper.assertTrue(!player.hasEffect(MobEffects.MOVEMENT_SPEED), "vitesse donnée par un kill qui n'avance pas la série");
            helper.assertTrue(ArenaStreakRewards.HASTE.equals(ArenaStreakRewards.reward(player, 3)), "série de 3 sans Hâte");
            helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), "pas de vitesse après la série de 3");

            helper.assertTrue(ArenaSessionTests.count(player, Items.ARROW) == 0, "le kit donne encore des flèches");
            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            helper.assertTrue(ArenaStreakRewards.FULL.equals(ArenaStreakRewards.reward(player, 5)), "série de 5 sans récompense");
            helper.assertTrue(!player.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "série de 5 : recharge pas remise à zéro");

            player.setHealth(5);
            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            helper.assertTrue(ArenaStreakRewards.HEAL.equals(ArenaStreakRewards.reward(player, 7)), "série de 7 sans soin");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "pas soigné en entier : " + player.getHealth());
            helper.assertTrue(!player.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "série de 7 : recharge pas remise à zéro");
            cleanup.run();
            helper.succeed();
        }));
    }

    /**
     * A victim drops a heart where they fell; a wounded fighter gets what a red heart gives (from 4 health to 10, a
     * full hunger bar); a fighter at full health takes it too; it is never saved.
     */
    @GameTest(template = "empty", batch = "arene_communs_eclat", timeoutTicks = 6000)
    public static void aVictimDropsALifeShard(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        plain();
        final ArenaDefinition arena = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(server, arena);
        final ServerPlayer killer = ArenaSessionTests.player(helper);
        final ServerPlayer victim = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaCamps.setResolver(null);
            done(killer, victim);
        };
        ArenaSessionTests.enter(helper, killer);
        ArenaSessionTests.enter(helper, victim);
        // The ground under the victim must tick its entities first, or the heart dropped there is kept out of every lookup
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.whenAreaTicking(helper, level, victim.blockPosition(), release -> ArenaPickupTests.step(() -> {
            release.run();
            cleanup.run();
        }, () -> {
            final Vec3 fell = victim.position();
            // Earlier tests of other batches die at the same spawn points: only the new shard counts
            final List<ArenaLifeShard> earlier = level.getEntitiesOfClass(ArenaLifeShard.class, new AABB(fell, fell).inflate(2));
            kill(victim, killer);
            final List<ArenaLifeShard> shards = new ArrayList<>(level.getEntitiesOfClass(ArenaLifeShard.class, new AABB(fell, fell).inflate(2)));
            shards.removeAll(earlier);
            helper.assertTrue(shards.size() == 1, "éclats lâchés par la victime : " + shards.size());
            final ArenaLifeShard shard = shards.getFirst();
            helper.assertFalse(shard.shouldBeSaved(), "l'éclat est sauvé avec le monde");

            // At the victim's spot, whose chunk is loaded (no safe zone here: the layout of Les Portes is empty)
            killer.teleportTo(level, shard.getX(), shard.getY() - 0.6, shard.getZ(), 0, 0);
            killer.setHealth(4);
            killer.getFoodData().setFoodLevel(8);
            killer.getFoodData().setSaturation(0);
            ArenaLifeShards.tick(shard);
            helper.assertTrue(killer.getHealth() == 10, "vie après le cœur d'un mort : " + killer.getHealth() + " au lieu de 10");
            helper.assertTrue(killer.getFoodData().getFoodLevel() == 8, "faim changée par le cœur d'un mort : " + killer.getFoodData().getFoodLevel());
            helper.assertTrue(shard.isRemoved(), "le cœur reste après avoir été pris");

            killer.setHealth(killer.getMaxHealth());
            final ArenaLifeShard second = ArenaLifeShards.drop(level, killer.position());
            helper.assertTrue(second != null, "second cœur pas posé");
            ArenaLifeShards.tick(second);
            helper.assertTrue(second.isRemoved(), "cœur laissé par un joueur sans blessure");
            release.run();
            cleanup.run();
            helper.succeed();
        })));
    }

    /** The Frenzy fills every empty crystal pedestal with a red heart and clears the cooldowns; the bonus pedestals stay as they are. */
    @GameTest(template = "empty", batch = "arene_communs_frenesie", timeoutTicks = 400)
    public static void theFrenzyFillsTheCrystalsNotTheBonuses(final GameTestHelper helper)
    {
        ArenaPickupTests.kit(ARCHER_KIT);
        plain();
        final ArenaDefinition portes = ArenaSessionTests.open(helper);
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final BlockPos crystal = new BlockPos(3300, 150, 3300);
        final BlockPos bonus = new BlockPos(3304, 150, 3300);
        final ArenaDefinition arena = ArenaPickupTests.arena("test_frenesie", portes, ArenaDefinition.Kind.OUVERTE,
          List.of(new ArenaDefinition.Pedestal(crystal, ArenaPickups.CRYSTAL_SMALL), new ArenaDefinition.Pedestal(bonus, ArenaPickups.BONUS_SMALL)));
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Runnable cleanup = () -> {
            ArenaPickups.forgetForTest(arena);
            ArenaPickupTests.clear(level, crystal.offset(-1, -1, -1), bonus.offset(1, 0, 1));
            level.setChunkForced(crystal.getX() >> 4, crystal.getZ() >> 4, false);
            ArenaLayouts.clearOverride("portes");
            ArenaPickupTests.done(player);
        };
        ArenaPickupTests.whenLoaded(helper, level, crystal, 200, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaPickupTests.floor(level, crystal.offset(-1, -1, -1), bonus.offset(1, -1, 1));
            // Fixed: a red heart and a Haste or Leap
            ArenaPickups.fixForTest(arena, crystal, bonus);
            ArenaPickups.forgetForTest(arena);
            ArenaPickups.place(level, arena);
            ArenaSessionTests.enter(helper, player);
            ArenaPickupTests.standOn(player, level, crystal);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            ArenaPickupTests.standOn(player, level, bonus);
            ArenaPickups.pickupsForTest(level, arena, List.of(player));
            helper.assertTrue("".equals(ArenaPickups.content(arena, crystal)), "cœur pas ramassé avant la Frénésie");
            helper.assertTrue("".equals(ArenaPickups.content(arena, bonus)), "bonus pas ramassé avant la Frénésie");

            ArenaFrenzy.onPhase(level, arena, ArenaEventClock.Phase.ACTIVE);
            helper.assertTrue(ArenaPedestalDraw.HEART.equals(ArenaPickups.content(arena, crystal)), "la Frénésie ne remet pas le cœur : "
              + ArenaPickups.content(arena, crystal));
            helper.assertTrue("".equals(ArenaPickups.content(arena, bonus)), "la Frénésie a rechargé un socle de bonus");

            // Its fighters are those of the open arena: no cooldown left at each top-up
            final Vec3 mid = middle(portes);
            player.teleportTo(level, mid.x, mid.y, mid.z, 0, 0);
            player.getCooldowns().addCooldown(Items.ENDER_PEARL, 200);
            ArenaFrenzy.refillAll(level, portes);
            helper.assertTrue(!player.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "recharge pas remise à zéro pendant la Frénésie");
            cleanup.run();
            helper.succeed();
        }));
    }

    /** A blow that lands sends the hitter (and only them) a hit marker; the kill, the « ding » one. */
    @GameTest(template = "empty", batch = "arene_communs_touche", timeoutTicks = 200)
    public static void theHitterGetsTheHitMarker(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        server.setPvpAllowed(true);
        ArenaScoring.reset();
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        plain();
        ArenaSessionTests.open(helper);
        final ServerPlayer attacker = ArenaSessionTests.player(helper);
        final ServerPlayer victim = ArenaSessionTests.player(helper);
        final List<String> sent = new ArrayList<>();
        ArenaCommonParts.hitsForTest((player, payload) -> sent.add(player.getGameProfile().getName() + ":" + payload.kind()));
        final Runnable cleanup = () -> {
            ArenaCommonParts.resetHitsForTest();
            ArenaCamps.setResolver(null);
            done(attacker, victim);
        };
        ArenaSessionTests.enter(helper, attacker);
        ArenaSessionTests.enter(helper, victim);
        helper.runAfterDelay(JOINED, () -> ArenaPickupTests.step(cleanup, () -> {
            final String name = attacker.getGameProfile().getName();
            victim.invulnerableTime = 0;
            victim.hurt(victim.damageSources().playerAttack(attacker), 2);
            helper.assertTrue(sent.equals(List.of(name + ":" + ArenaHitPayload.Kind.NORMAL)), "coup porté : " + sent);
            kill(victim, attacker);
            helper.assertTrue(sent.size() == 2 && sent.get(1).equals(name + ":" + ArenaHitPayload.Kind.KILL), "kill : " + sent);
            cleanup.run();
            helper.succeed();
        }));
    }
}
