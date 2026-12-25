package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * GUE-06 (pré-test 2026-12-22): an assault that runs out its chrono without a blow struck gives no Influence to anyone,
 * so two complicit towns cannot farm it by sending one soldier at each other and waiting. A blow (a troop hit, or a
 * player of one side hitting the other) is combat, and a repelled assault then earns its Influence as before.
 * Either way a repelled assault loses the attacker its war (Duncan, 2026-12-24): closed, attacker shielded.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class AssautSansCombatTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    /** Chunks kept loaded around the defending town, in each direction. */
    private static final int FORCE = 12;

    private AssautSansCombatTests()
    {
    }

    /** The loop: two rounds of "attack, wait for the chrono", each town in turn the defender. Nobody earns anything. */
    @GameTest(template = "empty", batch = "assaut_sans_combat", timeoutTicks = 300)
    public static void theChronoWithoutCombatGivesNoInfluence(final GameTestHelper helper)
    {
        scenario(helper, "nc", (attacker, defender, town) -> {
        }, false);
    }

    /** A troop hit by a defender is combat: the repelled assault pays the defender. */
    @GameTest(template = "empty", batch = "assaut_sans_combat_troupe", timeoutTicks = 300)
    public static void aTroopHitMakesItCombat(final GameTestHelper helper)
    {
        scenario(helper, "tr", (attacker, defender, town) -> {
            final List<AssaultTroop> troops = WarAssaults.troopsOf(town);
            helper.assertTrue(!troops.isEmpty(), "aucune troupe sur le terrain");
            final AssaultTroop troop = troops.get(0);
            troop.invulnerableTime = 0;
            final float before = troop.getHealth();
            // A raider just spawned is invulnerable a moment (MineColonies), and its chunk may unload before that is
            // over: the blow, still struck by the defender, goes through that protection
            final boolean hurt = troop.hurt(new DamageSource(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
              .getHolderOrThrow(DamageTypes.GENERIC_KILL), defender), 1.0F);
            helper.assertTrue(WarAssaults.engaged(town), "coup au soldat non compté (hurt=" + hurt + ", vie " + before + " -> "
                                                                             + troop.getHealth() + ", invulnérable=" + troop.isInvulnerable() + ")");
        }, true);
    }

    /** Duncan, 2026-12-24: the attacker whose assault is repelled loses the war, the defender's victory paid as usual. */
    @GameTest(template = "empty", batch = "assaut_repousse_defaite", timeoutTicks = 300)
    public static void aRepelledAssaultLosesTheWar(final GameTestHelper helper)
    {
        scenario(helper, "rd", (attacker, defender, town) -> {
            // Every troop falls to the defender: the other way an assault is repelled, before its chrono
            final List<AssaultTroop> troops = WarAssaults.troopsOf(town);
            helper.assertTrue(!troops.isEmpty(), "aucune troupe sur le terrain");
            for (final AssaultTroop troop : troops)
            {
                troop.invulnerableTime = 0;
                troop.hurt(new DamageSource(helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                  .getHolderOrThrow(DamageTypes.GENERIC_KILL), defender), Float.MAX_VALUE);
            }
            helper.assertTrue(!WarAssaults.hasAssault(town), "toutes les troupes tombées, l'assaut continue");
        }, true);
    }

    /** A troop standing still without a foe nor a wall to hit is put back on its way, again and again until it strikes. */
    @GameTest(template = "empty", batch = "assaut_troupe_bloquee", timeoutTicks = 300)
    public static void aStuckTroopIsNoticed(final GameTestHelper helper)
    {
        scenario(helper, "bl", (attacker, defender, town) -> {
            final AssaultTroop troop = WarAssaults.troopsOf(town).get(0);
            troop.setTarget(null);
            helper.assertTrue(secondesAvantBlocage(troop) == AssaultTroop.BLOQUE / 20 + 1, "troupe immobile non repérée à temps");
            troop.avance();
            troop.blocages(20);
            for (int i = 0; i < 40; i++)
            {
                troop.setPos(troop.getX() + 0.5D, troop.getY(), troop.getZ());
                helper.assertTrue(troop.blocages(20) == 0, "troupe en marche prise pour bloquée");
            }
        }, false);
    }

    /** Set down inside a shut building, a légionnaire was put back at the same place for five minutes without a blow. */
    @GameTest(template = "empty", batch = "assaut_troupe_postee", timeoutTicks = 300)
    public static void aTroopSetDownTwiceStrikesFromThere(final GameTestHelper helper)
    {
        scenario(helper, "po", (attacker, defender, town) -> {
            final AssaultTroop troop = WarAssaults.troopsOf(town).get(0);
            final BlockPos cible = town.getCenter();
            helper.assertTrue(!troop.frappeDIci(cible), "une troupe qui n'a pas été posée frappe déjà de loin");
            troop.poster(cible);
            helper.assertTrue(troop.frappeDIci(cible), "posée, elle ne frappe pas");
            helper.assertTrue(!troop.frappeDIci(cible.above()), "elle frappe un autre bâtiment que le sien");
            troop.setPos(troop.getX() + 5.0D, troop.getY(), troop.getZ());
            helper.assertTrue(!troop.frappeDIci(cible), "repartie, elle frappe encore de loin");
        }, false);
    }

    /** A sword's sweep reached the player's own soldiers, and the others killed him for it. */
    @GameTest(template = "empty", batch = "assaut_tir_ami", timeoutTicks = 300)
    public static void aPlayerAndHisTroopsDoNotHurtEachOther(final GameTestHelper helper)
    {
        scenario(helper, "ami", (attacker, defender, town) -> {
            final AssaultTroop troop = WarAssaults.troopsOf(town).get(0);
            // A kind of damage that goes through the moment of protection of a raider just spawned: only the rule may refuse it
            final var kind = helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.GENERIC_KILL);
            troop.invulnerableTime = 0;
            troop.hurt(new DamageSource(kind, attacker), 1.0F);
            helper.assertTrue(troop.getHealth() == troop.getMaxHealth(), "le joueur blesse sa propre troupe");
            helper.assertTrue(troop.getLastHurtByMob() != attacker, "la troupe garde rancune à son joueur");
            attacker.invulnerableTime = 0;
            attacker.hurt(new DamageSource(kind, troop), 1.0F);
            helper.assertTrue(attacker.getHealth() == attacker.getMaxHealth(), "la troupe blesse son propre joueur");
            troop.invulnerableTime = 0;
            troop.hurt(new DamageSource(kind, defender), 1.0F);
            helper.assertTrue(troop.getHealth() < troop.getMaxHealth(), "le défenseur ne blesse plus la troupe");
        }, true);
    }

    private static int secondesAvantBlocage(final AssaultTroop troop)
    {
        for (int i = 1; i < 100; i++)
        {
            if (troop.blocages(20) > 0)
            {
                return i;
            }
        }
        return -1;
    }

    /** Two players of the two sides trading a blow is combat too, without any troop touched. */
    @GameTest(template = "empty", batch = "assaut_sans_combat_joueur", timeoutTicks = 300)
    public static void aPlayerHitMakesItCombat(final GameTestHelper helper)
    {
        scenario(helper, "pj", (attacker, defender, town) -> {
            // The GameTest server has PvP off (a real server reads it from server.properties)
            final MinecraftServer server = helper.getLevel().getServer();
            final boolean pvp = server.isPvpAllowed();
            server.setPvpAllowed(true);
            defender.invulnerableTime = 0;
            // A GameTest player never ticks: its 3 s of protection after joining would never run out
            ArenaBatTests.setSpawnInvulnerability(defender, 0);
            final var source = helper.getLevel().damageSources().playerAttack(attacker);
            final String state = "pvp=" + server.isPvpAllowed() + ", mode=" + defender.gameMode.getGameModeForPlayer() + ", invulnérable="
                                 + defender.isInvulnerableTo(source) + ", équipes=" + attacker.canHarmPlayer(defender) + ", zone sûre="
                                 + (fr.kodistan.interregne.pvp.SafeZones.get(server).at(defender.level().dimension(), defender.blockPosition()) != null)
                                 + ", cité=" + fr.kodistan.interregne.cite.CiteGarde.protege(defender);
            final boolean hurt = defender.hurt(source, 2.0F);
            server.setPvpAllowed(pvp);
            helper.assertTrue(hurt, "le coup entre joueurs des deux camps est refusé (" + state + ")");
            helper.assertTrue(WarAssaults.engaged(town), "coup entre joueurs non compté");
        }, true);
    }

    private static void scenario(final GameTestHelper helper, final String tag, final Blow blow, final boolean paid)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-20, 1, -20)), helper.absolutePos(new BlockPos(60, 1, 60))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer pa = player(helper, "gue06_a_" + tag, new BlockPos(1, 2, 1));
        final ServerPlayer pd = player(helper, "gue06_d_" + tag, new BlockPos(39, 2, 39));
        final IColony a = AdminTests.town(helper, pa, "Complice A " + tag, new BlockPos(2, 2, 2));
        final IColony d = AdminTests.town(helper, pd, "Complice B " + tag, new BlockPos(40, 2, 40));
        final Wars wars = Wars.get(server);
        final long t0 = server.overworld().getGameTime();
        wars.declare(a.getID(), d.getID(), t0 - Diplomacy.noticeTicks() - 1);
        wars.declare(d.getID(), a.getID(), t0 - Diplomacy.noticeTicks() - 1);
        final long[] before = {Influence.get(server, a.getID()), Influence.get(server, d.getID())};
        // The troops spawn on a ring around the town: its chunks are loaded first, or a troop may land in one that is not
        final int ccx = d.getCenter().getX() >> 4;
        final int ccz = d.getCenter().getZ() >> 4;
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                helper.getLevel().setChunkForced(ccx + dx, ccz + dz, true);
            }
        }
        final Runnable clean = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                WarAssaults.recall(pair[0], pair[1].getID());
            }
            for (final IColony town : new IColony[] {a, d})
            {
                wars.removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    helper.getLevel().setChunkForced(ccx + dx, ccz + dz, false);
                }
            }
        };
        // Round 1: A attacks B, once the players' 3 s of protection after joining are over; the blow (if any) falls
        // at once, while the troops stand in loaded chunks
        helper.runAfterDelay(70, () -> step(helper, clean, () -> {
            final String first = WarAssaults.launch(helper.getLevel(), a, d, null, 1);
            helper.assertTrue(first == null, "premier assaut refusé : " + first);
            blow.strike(pa, pd, d);
            WarAssaults.debugRunOutClock(d);
        }));
        helper.runAfterDelay(80, () -> step(helper, clean, () -> {
            helper.assertTrue(!WarAssaults.hasAssault(d), "le premier assaut n'est pas fini au chrono");
            helper.assertTrue(!wars.declaredBy(a.getID(), d.getID()), "assaut repoussé : la guerre de l'attaquant dure encore");
            helper.assertTrue(wars.shieldLeft(a.getID(), server.overworld().getGameTime()) > 0, "assaut repoussé : l'attaquant, vaincu, n'a pas le bouclier");
            final long repelled = Config.INFLUENCE_REPELLED.get() + Config.WAR_VICTORY_INFLUENCE.get();
            final long gainD = Influence.get(server, d.getID()) - before[1];
            if (paid)
            {
                helper.assertTrue(gainD == repelled, "assaut avec combat : le défenseur devait gagner " + repelled + " (repoussé + victoire), il a " + gainD);
                helper.succeed();
                clean.run();
                return;
            }
            helper.assertTrue(gainD == 0, "assaut sans combat : le défenseur a gagné " + gainD + " d'Influence");
            // Round 2: B attacks A back, the other half of the loop
            final String second = WarAssaults.launch(helper.getLevel(), d, a, null, 1);
            helper.assertTrue(second == null, "second assaut refusé : " + second);
        }));
        if (paid)
        {
            return;
        }
        helper.runAfterDelay(90, () -> step(helper, clean, () -> WarAssaults.debugRunOutClock(a)));
        helper.runAfterDelay(100, () -> step(helper, clean, () -> {
            helper.assertTrue(!WarAssaults.hasAssault(a), "le second assaut n'est pas fini au chrono");
            final long gainA = Influence.get(server, a.getID()) - before[0];
            final long gainD = Influence.get(server, d.getID()) - before[1];
            helper.assertTrue(gainA == 0 && gainD == 0, "boucle entre complices : A +" + gainA + ", B +" + gainD + " d'Influence");
            helper.succeed();
            clean.run();
        }));
    }

    /** A blow (or none) struck while the assault on {@code town} runs. */
    private interface Blow
    {
        void strike(ServerPlayer attacker, ServerPlayer defender, IColony town);
    }

    private static void step(final GameTestHelper helper, final Runnable clean, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }
}
