package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaScoring;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.arena.build.ArenaBuildsData;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaBuildActionPayload.Action;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildStatePayload.Resultat;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import fr.kodistan.interregne.rpg.classes.ClassesServeur;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The counter's rules on the builds (docs/oneshot/arenes-combat-conception.md, 5): what is locked, what is paid and
 * once only, what is kept, where each gesture is allowed. What happens to the player's own belongings is in
 * {@link ArenaOwnGearTests}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildTests
{
    private static final String BATCH = "arene_builds_guichet";
    private static final String REFUS = "interregne.arena.builds.refused.";
    /** Between two requests of a test: the server ignores closer ones. */
    static final int GAP = ArenaLoadout.ACTION_TICKS + 2;

    private ArenaBuildTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Set-up, shared with ArenaOwnGearTests

    static int respawnTicks()
    {
        return Config.ARENA_RESPAWN_SECONDS.get() * 20 + 10;
    }

    static ArenaBuild build(final ClasseRpg classe, final int rang)
    {
        return ArenaBuilds.deClasse(classe).get(rang);
    }

    /** Runs the steps one after the other, {@code gap} ticks apart; a failed one still takes the player out. */
    static void steps(final GameTestHelper helper, final ServerPlayer player, final int gap, final Runnable... steps)
    {
        steps(helper, player, 0, gap, steps);
    }

    /**
     * The same from this tick of the test on. Never called from a step: the game goes through its list of delayed steps
     * while it runs them, and adding several there can break it.
     */
    static void steps(final GameTestHelper helper, final ServerPlayer player, final long start, final int gap, final Runnable... steps)
    {
        for (int i = 0; i < steps.length; i++)
        {
            final Runnable step = steps[i];
            final Runnable guarded = () -> {
                try
                {
                    step.run();
                }
                catch (final RuntimeException e)
                {
                    ArenaSessions.exit(player, true);
                    ArenaSessionTests.leave(player);
                    throw e;
                }
            };
            if (i == 0 && start == 0)
            {
                guarded.run();
            }
            else
            {
                helper.runAfterDelay(start + (long) i * gap, guarded);
            }
        }
    }

    static void finish(final GameTestHelper helper, final ServerPlayer player)
    {
        ArenaSessions.exit(player, true);
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    static void kill(final GameTestHelper helper, final ServerPlayer player)
    {
        // A mock player never ticks: the hurt cooldown of the last death would still swallow this one
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(ArenaDeath.isDead(player), "pas en mort d'arène");
    }

    static ArenaVendor vendor(final ServerPlayer player)
    {
        final ArenaVendor vendor = new ArenaVendor(ArenaKitParts.VENDOR.get(), player.serverLevel());
        vendor.moveTo(player.getX() + 1, player.getY(), player.getZ(), 0, 0);
        return vendor;
    }

    /** In the arena with a town holding this much, the counter open where the player stands for as long as they live. */
    static void enterWith(final GameTestHelper helper, final ServerPlayer player, final int influence)
    {
        ArenaSessionTests.openPlain(helper);
        ArenaCamps.setResolver(ArenaSessionTests::alone);
        if (influence > 0)
        {
            Influence.add(player.server, ArenaSessionTests.aloneId(player), influence, "test");
        }
        ArenaSessionTests.enter(helper, player);
        ArenaLoadout.openCounterForDev(player);
    }

    static ArenaBuildStatePayload ok(final ServerPlayer player, final Action action, final ArenaBuild build)
    {
        final ArenaBuildStatePayload etat = ArenaLoadout.agir(player, action, build == null ? "" : build.id());
        if (etat.resultat() == Resultat.REFUS || etat.resultat() == Resultat.AUCUN)
        {
            throw new GameTestAssertException(action + " " + (build == null ? "" : build.id()) + " refusé : " + etat.resultat() + " " + cle(etat));
        }
        return etat;
    }

    private static ArenaBuildStatePayload refused(final ServerPlayer player, final Action action, final ArenaBuild build, final String why)
    {
        final ArenaBuildStatePayload etat = ArenaLoadout.agir(player, action, build == null ? "" : build.id());
        if (etat.resultat() != Resultat.REFUS || !(REFUS + why).equals(cle(etat)))
        {
            throw new GameTestAssertException(action + " : refus « " + why + " » attendu, obtenu " + etat.resultat() + " " + cle(etat));
        }
        return etat;
    }

    private static String cle(final ArenaBuildStatePayload etat)
    {
        return etat.refus().map(Component::getContents).map(contents -> contents instanceof TranslatableContents t ? t.getKey() : contents.toString()).orElse("");
    }

    private static long influence(final ServerPlayer player)
    {
        return ArenaScoring.colonyInfluence(player);
    }

    private static int prixDebloquer()
    {
        return Config.ARENA_BUILD_UNLOCK_PRICE.get();
    }

    private static int prixAmeliorer()
    {
        return Config.ARENA_BUILD_UPGRADE_PRICE.get();
    }

    static boolean wears(final ServerPlayer player, final ArenaBuild build, final int niveau)
    {
        final ArenaBuildLoan.Porte porte = ArenaBuildLoan.worn(player);
        return porte != null && porte.build().id().equals(build.id()) && porte.niveau() == niveau && build.id().equals(ArenaLoadout.porte(player))
          && build.id().equals(ArenaBuildItems.marque(player.getInventory().getItem(0)));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Locks

    /** The two builds of the player's class are theirs at level 1, the fourteen others locked; nothing is paid or written. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void onlyTheBuildsOfTheClassAreOpen(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        steps(helper, player, GAP, () -> {
            helper.assertTrue(ClassesServeur.choisir(player, ClasseRpg.FEU.id).ok(), "classe refusée");
            enterWith(helper, player, 500);
            final ArenaBuildStatePayload etat = ArenaLoadout.etat(player);
            helper.assertTrue(etat.niveaux().size() == 2 && etat.niveau(build(ClasseRpg.FEU, 0).id()) == 1 && etat.niveau(build(ClasseRpg.FEU, 1).id()) == 1,
              "builds ouverts : " + etat.niveaux());
            helper.assertTrue(etat.classe().equals(ClasseRpg.FEU.id) && etat.porte().isEmpty() && etat.ville(), "état à l'entrée : " + etat);
            refused(player, Action.EQUIPER, build(ClasseRpg.GIVRE, 0), "locked");
        }, () -> refused(player, Action.AMELIORER, build(ClasseRpg.GIVRE, 0), "locked"), () -> {
            ok(player, Action.EQUIPER, build(ClasseRpg.FEU, 0));
            helper.assertTrue(wears(player, build(ClasseRpg.FEU, 0), 1), "premier build de sa classe pas porté");
        }, () -> {
            ok(player, Action.EQUIPER, build(ClasseRpg.FEU, 1));
            helper.assertTrue(wears(player, build(ClasseRpg.FEU, 1), 1), "second build de sa classe pas porté");
            helper.assertTrue(influence(player) == 500, "Influence touchée : " + influence(player));
            helper.assertTrue(ArenaBuildsData.get(player.server).niveau(player.getUUID(), build(ClasseRpg.FEU, 0).id()) == 0, "build de classe écrit comme un achat");
        }, () -> {
            refused(player, Action.DEBLOQUER, build(ClasseRpg.FEU, 0), "owned");
            finish(helper, player);
        });
    }

    /** No class: nothing is open. No town: nothing can be bought, and it is said. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void withoutClassNorTownNothingOpens(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        steps(helper, player, GAP, () -> {
            ArenaSessionTests.openPlain(helper);
            ArenaCamps.setResolver(p -> p == player ? null : ArenaSessionTests.alone(p));
            ArenaSessionTests.enter(helper, player);
            ArenaCamps.setResolver(ArenaSessionTests::alone);
            ArenaLoadout.openCounterForDev(player);
            final ArenaBuildStatePayload etat = ArenaLoadout.etat(player);
            helper.assertTrue(etat.niveaux().isEmpty() && etat.classe().isEmpty() && !etat.ville(), "état sans classe ni ville : " + etat);
            refused(player, Action.DEBLOQUER, build(ClasseRpg.FEU, 0), "town");
        }, () -> {
            final ArenaBuildStatePayload etat = ArenaLoadout.agir(player, Action.EQUIPER, "nimporte_quoi");
            helper.assertTrue((REFUS + "unknown").equals(cle(etat)), "build inconnu : " + cle(etat));
            finish(helper, player);
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Paying

    /**
     * Unlocked then improved: each debited once, asked again refused without a debit, level 2 of the build worn put on at
     * once; kept after the exit, and after the world's data is written and read again.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void aBuildIsPaidOnceAndKept(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = build(ClasseRpg.GUERRIER, 0);
        final int dote = prixDebloquer() + prixAmeliorer() + 7;
        steps(helper, player, GAP, () -> {
            enterWith(helper, player, dote);
            final ArenaBuildStatePayload etat = ok(player, Action.DEBLOQUER, build);
            helper.assertTrue(etat.resultat() == Resultat.DEBLOQUE && etat.niveau(build.id()) == 1 && etat.build().equals(build.id()), "réponse : " + etat);
            helper.assertTrue(influence(player) == dote - prixDebloquer(), "débit du déblocage : reste " + influence(player));
            helper.assertTrue(ArenaLoadout.porte(player).isEmpty() && ArenaBuildLoan.worn(player) == null, "débloquer a équipé le build");
        }, () -> {
            refused(player, Action.DEBLOQUER, build, "owned");
            helper.assertTrue(influence(player) == dote - prixDebloquer(), "débité deux fois : reste " + influence(player));
        }, () -> {
            ok(player, Action.EQUIPER, build);
            helper.assertTrue(wears(player, build, 1), "build pas porté au niveau 1");
        }, () -> {
            ok(player, Action.AMELIORER, build);
            helper.assertTrue(influence(player) == 7, "débit de l'amélioration : reste " + influence(player));
            helper.assertTrue(wears(player, build, 2), "le build porté n'est pas passé au niveau 2");
        }, () -> {
            refused(player, Action.AMELIORER, build, "max");
            final ArenaBuildsData data = ArenaBuildsData.get(player.server);
            final ArenaBuildsData relu = ArenaBuildsData.load(data.save(new CompoundTag(), player.registryAccess()), player.registryAccess());
            helper.assertTrue(relu.niveau(player.getUUID(), build.id()) == 2 && relu.porte(player.getUUID()).equals(build.id()),
              "acquis perdus à la relecture : " + relu.niveau(player.getUUID(), build.id()) + " " + relu.porte(player.getUUID()));
            helper.assertTrue(ArenaSessions.exit(player, true), "sortie refusée");
            helper.assertTrue(ArenaBuildLoan.worn(player) == null, "build encore porté hors de l'arène");
            ArenaSessionTests.enter(helper, player);
            helper.assertTrue(wears(player, build, 2), "le dernier build équipé ne revient pas à l'entrée suivante");
            helper.assertTrue(influence(player) == 7, "repayé à l'entrée suivante : reste " + influence(player));
            finish(helper, player);
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void notEnoughInfluenceTouchesNothing(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = build(ClasseRpg.VOLEUR, 0);
        steps(helper, player, GAP, () -> {
            enterWith(helper, player, prixDebloquer() - 1);
            refused(player, Action.DEBLOQUER, build, "influence");
            helper.assertTrue(influence(player) == prixDebloquer() - 1, "solde touché : " + influence(player));
            helper.assertTrue(ArenaBuildsData.get(player.server).niveau(player.getUUID(), build.id()) == 0, "débloqué sans payer");
            finish(helper, player);
        });
    }

    /** A double click, or a client that sends twenty requests at once: one is treated, one is paid. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void twentyRequestsInATickPayOnce(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        steps(helper, player, GAP, () -> {
            final int dote = 10 * prixDebloquer();
            enterWith(helper, player, dote);
            int traitees = 0;
            for (int i = 0; i < 20; i++)
            {
                final ArenaBuild build = ArenaBuilds.all().get(i % ArenaBuilds.all().size());
                traitees += ArenaLoadout.agir(player, Action.DEBLOQUER, build.id()).resultat() == Resultat.AUCUN ? 0 : 1;
            }
            helper.assertTrue(traitees == 1, traitees + " demandes traitées dans le même tick");
            helper.assertTrue(influence(player) == dote - prixDebloquer(), "débits : reste " + influence(player) + " sur " + dote);
            helper.assertTrue(ArenaLoadout.etat(player).niveaux().size() == 1, "débloqués : " + ArenaLoadout.etat(player).niveaux());
            finish(helper, player);
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Where

    /**
     * The counter: open on a click from close by just after appearing, closed from too far and once the time is over; what
     * it allowed is refused away from it, and after a death until the clerk is clicked again.
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void equippingIsForTheCounterOfOnesRoom(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = build(ClasseRpg.ARCHER, 0);
        ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), build.id(), 1);
        steps(helper, player, GAP, () -> {
            ArenaSessionTests.openPlain(helper);
            ArenaCamps.setResolver(ArenaSessionTests::alone);
            ArenaSessionTests.enter(helper, player);
            refused(player, Action.EQUIPER, build, "far");
            final ArenaVendor loin = vendor(player);
            loin.moveTo(player.getX() + ArenaLoadout.COUNTER_REACH + 1, player.getY(), player.getZ(), 0, 0);
            helper.assertTrue((REFUS + "far").equals(ArenaLoadout.openCounter(player, loin)), "guichet ouvert de trop loin");
            helper.assertTrue(ArenaLoadout.openCounter(player, vendor(player)) == null, "guichet fermé juste après l'entrée");
        }, () -> {
            ok(player, Action.EQUIPER, build);
            kill(helper, player);
        }, () -> refused(player, Action.EQUIPER, build, "dead"), () -> refused(player, Action.RETIRER, null, "dead"));
        steps(helper, player, GAP + respawnTicks(), GAP, () -> {
            helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu");
            helper.assertTrue(wears(player, build, 1), "le build équipé ne revient pas à la réapparition");
            refused(player, Action.EQUIPER, build, "far");
        });
        steps(helper, player, GAP + respawnTicks() + Config.ARENA_SPAWN_PROTECTION_TICKS.get() + 20, GAP, () -> {
            helper.assertTrue((REFUS + "room").equals(ArenaLoadout.openCounter(player, vendor(player))), "guichet ouvert hors de sa salle");
            refused(player, Action.EQUIPER, build, "room");
            finish(helper, player);
        });
    }

    /** Far from any counter and right after a hit: the build comes off, and stays off at the next respawn. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 500)
    public static void takingTheBuildOffWorksAnywhere(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild build = build(ClasseRpg.PALADIN, 0);
        ArenaBuildsData.get(player.server).setNiveau(player.getUUID(), build.id(), 1);
        final Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        steps(helper, player, 70, () -> {
            enterWith(helper, player, 0);
            ok(player, Action.EQUIPER, build);
        }, () -> {
            // Towards the centre (0, 0) of Les Portes: out of the box, they would die
            player.teleportTo(player.getX() / 2, player.getY(), player.getZ() / 2);
            // Counted down only when the player ticks: on a busy machine the arena's chunks may load later than that
            ArenaBatTests.setSpawnInvulnerability(player, 0);
            player.invulnerableTime = 0;
            helper.assertTrue(player.hurt(player.damageSources().mobAttack(zombie), 1), "le coup n'a pas porté");
            zombie.discard();
            helper.assertTrue(ArenaSessions.combatLockTicks(player) > 0, "pas en combat : le test ne prouve rien");
            final ArenaBuildStatePayload etat = ok(player, Action.RETIRER, null);
            helper.assertTrue(etat.resultat() == Resultat.RETIRE && etat.porte().isEmpty(), "réponse : " + etat);
            helper.assertTrue(ArenaBuildLoan.worn(player) == null && player.getInventory().countItem(Items.IRON_SWORD) == 1, "pas de kit de base au retrait");
            helper.assertTrue(ArenaBuildsData.get(player.server).porte(player.getUUID()).isEmpty(), "build encore écrit comme porté");
        }, () -> {
            refused(player, Action.EQUIPER, build, "far");
            kill(helper, player);
        });
        steps(helper, player, 140 + respawnTicks(), GAP, () -> {
            helper.assertFalse(ArenaDeath.isDead(player), "pas réapparu");
            helper.assertTrue(ArenaBuildLoan.worn(player) == null && player.getInventory().getItem(0).is(Items.IRON_SWORD), "le build retiré est revenu");
            finish(helper, player);
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Free kits (/arene freekit): for everyone on the server, so a batch of their own

    /**
     * An evening of free kits: everything can be worn at both levels, nothing is paid nor written. Once over, what is not
     * owned is lost at the next respawn, and a build owned at level 1 comes back at level 1.
     */
    @GameTest(template = "empty", batch = "arene_builds_gratuits", timeoutTicks = 600)
    public static void freeKitsAreTriedAndNotKept(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ArenaBuild essaye = build(ClasseRpg.ARCANE, 0);
        final ArenaBuild possede = build(ClasseRpg.ARCANE, 1);
        final ArenaBuildsData data = ArenaBuildsData.get(player.server);
        data.setNiveau(player.getUUID(), possede.id(), 1);
        steps(helper, player, GAP, () -> {
            enterWith(helper, player, 0);
            ArenaLoadout.setFreeKits(player.server, true);
            final ArenaBuildStatePayload etat = ArenaLoadout.etat(player);
            helper.assertTrue(etat.prixDebloquer() == 0 && etat.prixAmeliorer() == 0 && etat.niveaux().size() == ArenaBuilds.all().size(), "état gratuit : " + etat);
            ok(player, Action.EQUIPER, possede);
        }, () -> {
            ok(player, Action.AMELIORER, possede);
            helper.assertTrue(wears(player, possede, 2), "niveau 2 gratuit pas porté");
            helper.assertTrue(data.niveau(player.getUUID(), possede.id()) == 1, "niveau 2 gratuit écrit comme payé");
            ArenaLoadout.setFreeKits(player.server, false);
            kill(helper, player);
        });
        steps(helper, player, GAP + respawnTicks(), GAP, () -> {
            helper.assertTrue(wears(player, possede, 1), "le niveau non payé est revenu à la réapparition");
            ArenaLoadout.setFreeKits(player.server, true);
            ArenaLoadout.openCounterForDev(player);
            ok(player, Action.EQUIPER, essaye);
            helper.assertTrue(wears(player, essaye, 1), "build gratuit pas porté");
            helper.assertTrue(data.porte(player.getUUID()).equals(possede.id()), "build essayé écrit comme porté : " + data.porte(player.getUUID()));
            helper.assertTrue(data.niveau(player.getUUID(), essaye.id()) == 0, "build essayé écrit comme débloqué");
            ArenaLoadout.setFreeKits(player.server, false);
            kill(helper, player);
        });
        steps(helper, player, GAP + 2L * respawnTicks(), GAP, () -> {
            helper.assertTrue(ArenaBuildLoan.worn(player) == null && ArenaLoadout.porte(player).isEmpty(), "build non possédé gardé une fois les kits payants");
            final Inventory inventory = player.getInventory();
            helper.assertTrue(inventory.getItem(0).is(Items.IRON_SWORD), "pas de kit de base : " + inventory.getItem(0));
            finish(helper, player);
        });
    }
}
