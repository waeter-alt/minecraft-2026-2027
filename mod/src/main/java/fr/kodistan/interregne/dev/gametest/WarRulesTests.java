package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Pause;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.PrixAttaque;
import fr.kodistan.interregne.politics.WarRules;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.RuinCapture;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One war is one battle: what an attack costs and what a refusal leaves, the four outcomes and who gets what, the wars called
 * off, on two real towns; then the rules alone (tribute, save, taking of a ruined town hall).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class WarRulesTests
{
    private static final int A = 9301;
    private static final int D = 9303;
    /** Chunks kept loaded around the defender: the troops gather up to 120 blocks out. */
    private static final int FORCE = 9;
    private static final AtomicInteger NEXT = new AtomicInteger();

    private WarRulesTests()
    {
    }

    private static IColony colony(final int id)
    {
        return (IColony) Proxy.newProxyInstance(WarRulesTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) -> switch (method.getName())
        {
            case "getID" -> id;
            case "getDimension" -> Level.OVERWORLD;
            case "getName", "toString" -> "colonie-test-" + id;
            case "hashCode" -> id;
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void expect(final GameTestHelper helper, final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            helper.fail(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void check(final GameTestHelper helper, final boolean ok, final String what)
    {
        if (!ok)
        {
            helper.fail(what);
        }
    }

    /** Two real towns forty blocks apart, a road between them, two soldiers and an archer in the attacker's barracks. */
    private record Duel(GameTestHelper helper, ServerPlayer pa, ServerPlayer pd, IColony a, IColony d, long[] avant)
    {
        static Duel de(final GameTestHelper helper)
        {
            final ServerLevel level = helper.getLevel();
            sol(helper, Blocks.STONE);
            final int n = NEXT.incrementAndGet();
            final ServerPlayer pa = joueur(helper, "duel_a" + n, new BlockPos(1, 2, 1));
            final ServerPlayer pd = joueur(helper, "duel_d" + n, new BlockPos(39, 2, 39));
            final Duel duel = new Duel(helper, pa, pd, AdminTests.town(helper, pa, "Assaut " + n, new BlockPos(2, 2, 2)),
              AdminTests.town(helper, pd, "Rempart " + n, new BlockPos(40, 2, 40)), new long[4]);
            duel.etape(() -> {
                duel.garder(true);
                GuerreEssai.garnison(level, duel.a, 2, 1);
                GuerreEssai.route(level, duel.a, duel.d);
                RegionalTreasury.get(duel.server()).credit(duel.a, 1000);
                RegionalTreasury.get(duel.server()).credit(duel.d, 400);
                Influence.add(duel.server(), duel.a.getID(), 100, "essai");
                duel.relever();
            });
            return duel;
        }

        /** The floor of the two towns, or air: left there, it stands a block high across the next tests' ground. */
        private static void sol(final GameTestHelper helper, final Block bloc)
        {
            for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-20, 1, -20)), helper.absolutePos(new BlockPos(60, 1, 60))))
            {
                helper.getLevel().setBlock(pos, bloc.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        private static ServerPlayer joueur(final GameTestHelper helper, final String nom, final BlockPos rel)
        {
            final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom));
            final BlockPos at = helper.absolutePos(rel);
            player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            player.setGameMode(GameType.SURVIVAL);
            return player;
        }

        MinecraftServer server()
        {
            return helper.getLevel().getServer();
        }

        Wars wars()
        {
            return Wars.get(server());
        }

        long influence(final IColony ville)
        {
            return Influence.get(server(), ville.getID());
        }

        long tresor(final IColony ville)
        {
            return RegionalTreasury.get(server()).balance(ville);
        }

        boolean bouclier(final IColony ville)
        {
            return wars().shieldLeft(ville.getID(), server().overworld().getGameTime()) > 0;
        }

        int soldats()
        {
            return Garrison.count(a, Garrison.LEGIONNAIRE) * 10 + Garrison.count(a, Garrison.ARCHERE);
        }

        void relever()
        {
            avant[0] = influence(a);
            avant[1] = influence(d);
            avant[2] = tresor(a);
            avant[3] = tresor(d);
        }

        /** What moved since {@link #relever}: Influence then couronnes, of the attacker then of the defender. */
        void gains(final String quand, final long ia, final long id, final long ca, final long cd)
        {
            expect(helper, ia, influence(a) - avant[0], quand + " : Influence de l'attaquante");
            expect(helper, id, influence(d) - avant[1], quand + " : Influence de la défenseure");
            expect(helper, ca, tresor(a) - avant[2], quand + " : couronnes de l'attaquante");
            expect(helper, cd, tresor(d) - avant[3], quand + " : couronnes de la défenseure");
        }

        void attaquer()
        {
            final String refus = GuerreEssai.attaquer(pa, a, d, 2, 1);
            check(helper, refus == null, "attaque refusée : " + refus);
        }

        /** The defender strikes a troop on the field: the blow that makes the war count. */
        void frapper()
        {
            final AssaultTroop troupe = WarAssaults.troopsOf(d).getFirst();
            troupe.invulnerableTime = 0;
            troupe.hurt(new DamageSource(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
              .getHolderOrThrow(DamageTypes.GENERIC_KILL), pd), 1.0F);
            check(helper, WarAssaults.engaged(d), "le coup porté à une troupe ne compte pas");
        }

        void etape(final Runnable corps)
        {
            try
            {
                corps.run();
            }
            catch (final RuntimeException e)
            {
                ranger();
                throw e;
            }
        }

        /** Runs {@code corps} once the battle is on. */
        void enBataille(final Runnable corps)
        {
            final boolean[] fait = {false};
            helper.onEachTick(() -> {
                if (!fait[0] && WarAssaults.assaulting(a.getID(), d.getID()))
                {
                    fait[0] = true;
                    etape(corps);
                }
            });
        }

        void fini()
        {
            ranger();
            helper.succeed();
        }

        private void garder(final boolean oui)
        {
            for (int dx = -FORCE; dx <= FORCE; dx++)
            {
                for (int dz = -FORCE; dz <= FORCE; dz++)
                {
                    helper.getLevel().setChunkForced((d.getCenter().getX() >> 4) + dx, (d.getCenter().getZ() >> 4) + dz, oui);
                }
            }
        }

        private void ranger()
        {
            final Wars.War war = wars().entre(a.getID(), d.getID());
            if (war != null)
            {
                Guerres.annuler(server(), war, "Essai.");
            }
            GuerreEssai.nettoyer(helper.getLevel(), a, d);
            for (final IColony ville : new IColony[] {a, d})
            {
                wars().unshield(ville.getID());
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, helper.getLevel());
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pd);
            sol(helper, Blocks.AIR);
            garder(false);
        }
    }

    /** Every check comes before the payment: a refused attack takes no Influence, no couronne and no soldier. */
    @GameTest(template = "empty", batch = "guerre_refus", timeoutTicks = 300)
    public static void unRefusNeCouteRien(final GameTestHelper helper)
    {
        final Duel m = Duel.de(helper);
        m.etape(() -> {
            final PrixAttaque prix = PrixAttaque.pour(m.server(), m.a.getID(), m.d.getID());
            expect(helper, Config.WAR_DECLARATION_COST.get(), prix.influence(), "Influence demandée");
            expect(helper, 0, prix.route(), "la route est déjà là");
            expect(helper, Config.WAR_ROAD_COST.get(), PrixAttaque.pour(m.server(), m.a.getID(), 987_654).route(), "sans route, son prix s'ajoute");
            refuse(m, "trop de soldats", Guerres.attaquer(m.pa, m.a, m.d, 3, 0, 1000, 1000), "Pas assez de soldats");
            refuse(m, "aucun soldat", Guerres.attaquer(m.pa, m.a, m.d, 0, 0, 1000, 1000), "au moins un soldat");
            refuse(m, "prix plus haut que vu", Guerres.attaquer(m.pa, m.a, m.d, 2, 1, prix.influence() - 1, 0), "prix");
            refuse(m, "un étranger", Guerres.attaquer(m.pd, m.a, m.d, 2, 1, 1000, 1000), "membres");
            m.wars().shield(m.d.getID(), m.server().overworld().getGameTime() + 2400);
            refuse(m, "bouclier", Guerres.attaquer(m.pa, m.a, m.d, 2, 1, 1000, 1000), "protégée encore 2 min");
            m.wars().unshield(m.d.getID());
            GuerreEssai.ouvrir(m.server(), 987_654, m.d.getID());
            refuse(m, "cible déjà attaquée", Guerres.attaquer(m.pa, m.a, m.d, 2, 1, 1000, 1000), "déjà attaquée");
            m.wars().end(987_654, m.d.getID());
            GuerreEssai.ouvrir(m.server(), m.a.getID(), 987_654);
            refuse(m, "déjà en attaque", Guerres.attaquer(m.pa, m.a, m.d, 2, 1, 1000, 1000), "attaquent déjà");
            m.wars().end(m.a.getID(), 987_654);
            final long tout = m.influence(m.a);
            Influence.remove(m.server(), m.a.getID(), tout, "essai");
            m.relever();
            refuse(m, "Influence", Guerres.attaquer(m.pa, m.a, m.d, 2, 1, 1000, 1000), "il lui en manque");
            Influence.add(m.server(), m.a.getID(), tout, "essai");
            m.relever();

            m.attaquer();
            m.gains("attaque", -Config.WAR_DECLARATION_COST.get(), 0, 0, 0);
            final Wars.War war = m.wars().war(m.a.getID(), m.d.getID());
            expect(helper, Guerres.marche(), war.arrivee() - war.declaredAt(), "durée de la marche");
            expect(helper, Config.WAR_DECLARATION_COST.get(), war.influence(), "Influence retenue par la guerre");
            expect(helper, 3, WarMarches.effectif(m.a.getID(), m.d.getID()), "soldats en marche");
            expect(helper, 0, m.soldats(), "soldats restés");
            check(helper, Guerres.attaquer(m.pa, m.a, m.d, 0, 1, 1000, 1000) != null, "seconde attaque acceptée");
            m.fini();
        });
    }

    private static void refuse(final Duel m, final String quoi, final String refus, final String mot)
    {
        check(m.helper, refus != null && refus.contains(mot), quoi + " : " + refus);
        m.gains(quoi, 0, 0, 0, 0);
        expect(m.helper, 21, m.soldats(), quoi + " : soldats de la garnison");
        check(m.helper, !m.wars().between(m.a.getID(), m.d.getID()), quoi + " : une guerre est ouverte");
    }

    /** On the road nobody struck: the tribute is paid, no Influence, and only the defender who gives up gets a shield. */
    @GameTest(template = "empty", batch = "guerre_reddition_marche", timeoutTicks = 300)
    public static void seRendrePendantLaMarche(final GameTestHelper helper)
    {
        final Duel m = Duel.de(helper);
        m.etape(() -> {
            m.attaquer();
            m.relever();
            check(helper, Diplomacy.apply(m.pa, m.a, m.d, DiplomacyActionPayload.SE_RENDRE) == null, "reddition de l'attaquante refusée");
            m.gains("l'attaquante se rend en marche", 0, 0, -250, 250);
            check(helper, !m.bouclier(m.a) && !m.bouclier(m.d), "un bouclier sans un coup");
            apres(m);

            m.attaquer();
            m.relever();
            check(helper, Diplomacy.apply(m.pd, m.d, m.a, DiplomacyActionPayload.SE_RENDRE) == null, "reddition de la défenseure refusée");
            m.gains("la défenseure se rend en marche", 0, 0, 162, -162);
            check(helper, !m.bouclier(m.a) && m.bouclier(m.d), "la défenseure n'a pas son bouclier, ou l'attaquante en a un");
            apres(m);
            check(helper, Diplomacy.apply(m.pd, m.d, m.a, DiplomacyActionPayload.SE_RENDRE) != null, "reddition sans guerre acceptée");
            m.fini();
        });
    }

    private static void apres(final Duel m)
    {
        check(m.helper, !m.wars().between(m.a.getID(), m.d.getID()), "la guerre dure après la reddition");
        check(m.helper, !WarMarches.marching(m.a.getID(), m.d.getID()) && !WarAssaults.hasAssault(m.d), "des troupes restent en campagne");
        expect(m.helper, 21, m.soldats(), "soldats rentrés");
    }

    @GameTest(template = "empty", batch = "guerre_reddition_bataille_a", timeoutTicks = 1200)
    public static void lAttaquanteSeRendEnBataille(final GameTestHelper helper)
    {
        enBataille(helper, true, true);
    }

    @GameTest(template = "empty", batch = "guerre_reddition_bataille_d", timeoutTicks = 1200)
    public static void laDefenseureSeRendEnBataille(final GameTestHelper helper)
    {
        enBataille(helper, false, true);
    }

    @GameTest(template = "empty", batch = "guerre_reddition_sans_coup_a", timeoutTicks = 1200)
    public static void lAttaquanteSeRendSansUnCoup(final GameTestHelper helper)
    {
        enBataille(helper, true, false);
    }

    @GameTest(template = "empty", batch = "guerre_reddition_sans_coup_d", timeoutTicks = 1200)
    public static void laDefenseureSeRendSansUnCoup(final GameTestHelper helper)
    {
        enBataille(helper, false, false);
    }

    private static void enBataille(final GameTestHelper helper, final boolean attaquante, final boolean coup)
    {
        final Duel m = Duel.de(helper);
        m.etape(() -> {
            m.attaquer();
            check(helper, Guerres.faireArriver(m.server(), m.a, m.d) == null, "arrivée refusée");
            m.relever();
        });
        m.enBataille(() -> {
            check(helper, m.wars().war(m.a.getID(), m.d.getID()).etat() == Wars.Etat.BATAILLE, "la guerre n'est pas passée en bataille");
            if (coup)
            {
                m.frapper();
            }
            check(helper, WarAssaults.engaged(m.d) == coup, "coup échangé : " + WarAssaults.engaged(m.d));
            final String refus = attaquante ? Diplomacy.apply(m.pa, m.a, m.d, DiplomacyActionPayload.SE_RENDRE) : Diplomacy.apply(m.pd, m.d, m.a, DiplomacyActionPayload.SE_RENDRE);
            check(helper, refus == null, "reddition refusée : " + refus);
            final long victoire = coup ? Config.WAR_VICTORY_INFLUENCE.get() : 0;
            final long tribut = attaquante ? 250 : 100;
            m.gains("reddition en bataille", attaquante ? 0 : victoire, attaquante ? victoire : 0, attaquante ? -tribut : tribut, attaquante ? tribut : -tribut);
            check(helper, m.bouclier(m.a) == (attaquante && coup) && m.bouclier(m.d) == !attaquante, "boucliers : attaquante " + m.bouclier(m.a) + ", défenseure " + m.bouclier(m.d));
            apres(m);
            m.fini();
        });
    }

    /** The pause, a restart and the Intendance give back what was really paid, nothing for a free attack; the soldiers are home. */
    @GameTest(template = "empty", batch = "guerre_annulee", timeoutTicks = 400)
    public static void uneGuerreAnnuleeRendCeQuiEtaitPaye(final GameTestHelper helper)
    {
        final Duel m = Duel.de(helper);
        m.etape(() -> {
            m.attaquer();
            check(helper, Pause.pause(m.server(), "essai") == null && Pause.resume(m.server(), "essai") == null, "pause refusée");
            m.gains("pause", 0, 0, 0, 0);
            apres(m);

            m.attaquer();
            Guerres.onServerStarted(new net.neoforged.neoforge.event.server.ServerStartedEvent(m.server()));
            m.gains("redémarrage", 0, 0, 0, 0);
            apres(m);

            // The price may have changed since: the war remembers what this one cost
            final long now = m.server().overworld().getGameTime();
            m.wars().ouvrir(m.a.getID(), m.d.getID(), now, now + 1000, 7, 0);
            check(helper, Guerres.annuler(m.server(), m.wars().war(m.a.getID(), m.d.getID()), "Essai."), "annulation refusée");
            m.gains("prix changé", 7, 0, 0, 0);
            m.relever();

            check(helper, Guerres.attaquerGratuitement(m.server(), m.a, m.d) == null, "attaque de l'Intendance refusée");
            check(helper, Diplomacy.forceEnd(m.server(), m.a, m.d, Diplomacy.Issue.SANS_VAINQUEUR) == null, "clôture refusée");
            m.gains("attaque gratuite", 0, 0, 0, 0);
            apres(m);
            check(helper, !m.bouclier(m.a) && !m.bouclier(m.d), "un bouclier après une guerre annulée");

            // No march nor battle: nothing would ever end it
            m.wars().ouvrir(m.a.getID(), m.d.getID(), now, now + 1000, 7, 0);
        });
        helper.runAfterDelay(30, () -> m.etape(() -> {
            m.gains("guerre sans troupes", 7, 0, 0, 0);
            check(helper, !m.wars().between(m.a.getID(), m.d.getID()), "une guerre sans troupes dure encore");
            m.fini();
        }));
    }

    /** In battle, the pause sends the troops home with the Influence. */
    @GameTest(template = "empty", batch = "guerre_annulee_bataille", timeoutTicks = 1200)
    public static void laPauseAnnuleLaBataille(final GameTestHelper helper)
    {
        final Duel m = Duel.de(helper);
        m.etape(() -> {
            m.attaquer();
            Guerres.faireArriver(m.server(), m.a, m.d);
        });
        m.enBataille(() -> {
            m.frapper();
            check(helper, Pause.pause(m.server(), "essai") == null && Pause.resume(m.server(), "essai") == null, "pause refusée");
            m.gains("pause en bataille", 0, 0, 0, 0);
            check(helper, !m.bouclier(m.a) && !m.bouclier(m.d), "un bouclier après la pause");
            apres(m);
            m.fini();
        });
    }

    /** What the war knows survives a save: the restart gives back what it says was paid. */
    @GameTest(template = "empty")
    public static void warsSurviveASave(final GameTestHelper helper)
    {
        final Wars wars = new Wars();
        wars.ouvrir(A, D, 100, 3700, 20, 5);
        wars.combattre(A, D);
        wars.shield(A, 900);
        final HolderLookup.Provider registries = helper.getLevel().registryAccess();
        final CompoundTag tag = wars.save(new CompoundTag(), registries);
        try
        {
            final var load = Wars.class.getDeclaredMethod("load", CompoundTag.class, HolderLookup.Provider.class);
            load.setAccessible(true);
            final Wars loaded = (Wars) load.invoke(null, tag, registries);
            check(helper, new Wars.War(A, D, 100, Wars.Etat.BATAILLE, 3700, 20, 5).equals(loaded.war(A, D)), "war after a reload: " + loaded.war(A, D));
            expect(helper, 800, loaded.shieldLeft(A, 100), "shield after a reload");
        }
        catch (final ReflectiveOperationException e)
        {
            helper.fail("Wars.load is not reachable: " + e);
            return;
        }
        helper.succeed();
    }

    /** The tribute is a share of the loser's whole treasury. */
    @GameTest(template = "empty")
    public static void tributeIsAShareOfTheTreasury(final GameTestHelper helper)
    {
        expect(helper, 2500, WarRules.tribute(25, 10_000), "a quarter of a rich treasury");
        expect(helper, 0, WarRules.tribute(25, 3), "nothing of a handful");

        final RegionalTreasury treasury = RegionalTreasury.get(helper.getLevel().getServer());
        final IColony loser = colony(9311);
        final IColony winner = colony(9312);
        treasury.spend(loser, treasury.balance(loser));
        treasury.spend(winner, treasury.balance(winner));
        treasury.credit(loser, 100);
        expect(helper, 25, WarRules.takeTribute(treasury, loser, winner, WarRules.tribute(25, 100)), "tribute, even under the reserve of the loot");
        expect(helper, 75, treasury.balance(loser), "loser's treasury");
        expect(helper, 25, treasury.balance(winner), "winner's treasury");
        expect(helper, 0, WarRules.takeTribute(treasury, loser, winner, 0), "nothing to take");
        treasury.spend(loser, treasury.balance(loser));
        treasury.spend(winner, treasury.balance(winner));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void whoWinsAndWhoIsShielded(final GameTestHelper helper)
    {
        check(helper, WarRules.defenderWins(WarRecapPayload.REPOUSSEE) && WarRules.defenderWins(WarRecapPayload.REDDITION_ATTAQUANTE), "the defender wins when the attacker fails");
        check(helper, !WarRules.defenderWins(WarRecapPayload.CONQUETE) && !WarRules.defenderWins(WarRecapPayload.REDDITION_DEFENSEURE), "the attacker wins the others");
        for (final boolean engage : new boolean[] {true, false})
        {
            expect(helper, D, WarRules.shielded(WarRecapPayload.CONQUETE, A, D, engage), "the defender after a conquest");
            expect(helper, D, WarRules.shielded(WarRecapPayload.REDDITION_DEFENSEURE, A, D, engage), "the defender after its surrender");
            expect(helper, engage ? A : WarRules.PERSONNE, WarRules.shielded(WarRecapPayload.REPOUSSEE, A, D, engage), "the repelled attacker, after a blow");
            expect(helper, engage ? A : WarRules.PERSONNE, WarRules.shielded(WarRecapPayload.REDDITION_ATTAQUANTE, A, D, engage), "the attacker who gives up, after a blow");
            check(helper, WarRules.influence(WarRecapPayload.CONQUETE, engage), "a conquest always pays");
            check(helper, WarRules.influence(WarRecapPayload.REDDITION_DEFENSEURE, engage) == engage, "a surrender pays after a blow");
        }
        helper.succeed();
    }

    /** A ruined town hall is the last target of the assault, to be taken; a standing one stays a normal target. */
    @GameTest(template = "empty")
    public static void ruinedTownHallIsPlannedAsTheLastTarget(final GameTestHelper helper)
    {
        final BlockPos hall = new BlockPos(0, 64, 0);
        final List<BlockPos> targets = new ArrayList<>(List.of(new BlockPos(10, 64, 0), new BlockPos(20, 64, 5)));

        check(helper, RuinCapture.plan(targets, hall, false, 1200) == null && targets.size() == 2, "a standing town hall is not planned as a capture");
        final RuinCapture capture = RuinCapture.plan(targets, hall, true, 1200);
        check(helper, capture != null, "a ruined town hall is planned as a capture");
        expect(helper, 3, targets.size(), "the ruin joins the targets");
        check(helper, targets.get(2).equals(hall), "the ruin is the last target");
        check(helper, RuinCapture.plan(targets, hall, true, 1200) == null && targets.size() == 3, "never planned twice");
        helper.succeed();
    }

    /** Cumulated presence: it grows with troops around, waits without, never falls back, and completes at the needed time. */
    @GameTest(template = "empty")
    public static void captureProgressPausesAndNeverResets(final GameTestHelper helper)
    {
        final RuinCapture capture = new RuinCapture(60L * 20);
        check(helper, !capture.advance(0, 200) && capture.doneTicks() == 0, "nobody around: no progress");
        capture.advance(2, 600);
        expect(helper, 600, capture.doneTicks(), "10 s with two troops count once");
        capture.advance(0, 300);
        expect(helper, 600, capture.doneTicks(), "the progress waits while the zone is empty");
        check(helper, capture.progress() == 0.5F, "half done");
        check(helper, !capture.advance(1, 590), "not done a step before the end");
        check(helper, capture.advance(1, 10) && capture.complete(), "done once 60 s have been spent around the ruin");
        capture.advance(0, 100);
        check(helper, capture.complete() && capture.progress() == 1F, "a taken ruin stays taken");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void captureZone(final GameTestHelper helper)
    {
        check(helper, RuinCapture.inZone(0, 0, 0), "the centre is inside");
        check(helper, RuinCapture.inZone(RuinCapture.RADIUS - 0.5, 3, 0), "inside near the edge");
        check(helper, !RuinCapture.inZone(RuinCapture.RADIUS + 0.5, 0, 0), "outside past the radius");
        check(helper, !RuinCapture.inZone(4, 0, 4.5), "the radius is measured on the diagonal too");
        check(helper, !RuinCapture.inZone(0, RuinCapture.HEIGHT + 1, 0), "too high above counts as outside");
        helper.succeed();
    }
}
