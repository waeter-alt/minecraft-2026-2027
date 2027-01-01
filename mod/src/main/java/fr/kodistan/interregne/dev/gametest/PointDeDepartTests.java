package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.WarRoad;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.EntArcher;
import fr.kodistan.interregne.war.PointDeDepart;
import fr.kodistan.interregne.war.SiegeBanners;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import fr.kodistan.interregne.war.ZoneDeBataille;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Banner and troops start from one place (S14): on the real march, between two towns 300 blocks apart, whatever lies between
 * them; and the battlefield is given back however it ends.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PointDeDepartTests
{
    private static final int TICKS = 9000;
    private static final int LEGION = 12;
    private static final int ARCHERES = 6;
    /** Of the country: the attacker's town hall, the defender's, and where the defender's land begins. */
    private static final int A = 40;
    private static final int D = 344;
    private static final int BORD = 256;
    private static final int MILIEU = 80;
    private static final int MUR = 24;

    private PointDeDepartTests()
    {
    }

    /** The banner of the assault that has just started, once its troops are checked to stand around it. */
    static BlockPos memeDepart(final GameTestHelper helper, final IColony defenseure, final String tag)
    {
        final BlockPos etendard = SiegeBanners.respawnFor(defenseure.getID());
        helper.assertTrue(etendard != null, tag + " : pas d'étendard");
        final List<AssaultTroop> troupes = WarAssaults.troopsOf(defenseure);
        helper.assertTrue(!troupes.isEmpty(), tag + " : pas de troupe");
        for (final AssaultTroop troupe : troupes)
        {
            final double d = Math.sqrt(troupe.blockPosition().distSqr(etendard));
            helper.assertTrue(d <= PointDeDepart.PRES, tag + " : une troupe à " + (int) d + " blocs de l'étendard");
            helper.assertTrue(helper.getLevel().getFluidState(troupe.blockPosition()).isEmpty() && helper.getLevel().getFluidState(troupe.blockPosition().below()).isEmpty(),
              tag + " : une troupe dans l'eau en " + troupe.blockPosition().toShortString());
        }
        helper.assertTrue(etendard.equals(WarAssaults.rallyPoint(defenseure)), tag + " : l'étendard n'est pas au départ des troupes");
        return etendard;
    }

    private interface Verif
    {
        void lire(BancRoutes banc, IColony a, IColony d, BlockPos etendard);
    }

    private static void bataille(final GameTestHelper helper, final String tag, final boolean route, final java.util.function.Consumer<BancRoutes> relief, final Verif verif)
    {
        bataille(helper, tag, route, new BancRoutes(helper, 400, 160, 6), MILIEU, relief, verif);
    }

    private static void bataille(final GameTestHelper helper, final String tag, final boolean route, final BancRoutes banc, final int milieu,
      final java.util.function.Consumer<BancRoutes> relief, final Verif verif)
    {
        final IColony[] v = new IColony[2];
        final int[] etape = {0};
        banc.etape(() -> {
            relief.accept(banc);
            v[0] = banc.ville("Départ " + tag, A, milieu, 1);
            v[1] = banc.ville("Visée " + tag, D, milieu, 5);
            banc.muraille(v[1], MUR);
        });
        helper.onEachTick(() -> {
            if (etape[0] > 2)
            {
                return;
            }
            try
            {
                if (helper.getTick() > TICKS - 100)
                {
                    helper.fail(tag + " : bloqué à l'étape " + etape[0]);
                }
                if (etape[0] == 0 && helper.getTick() > 40)
                {
                    Wars.get(banc.level.getServer()).declare(v[0].getID(), v[1].getID(), banc.level.getGameTime() - Diplomacy.noticeTicks() - 1);
                    if (route)
                    {
                        WarRoad.start(banc.level, v[0], v[1], null);
                    }
                    etape[0] = 1;
                }
                else if (etape[0] == 1 && (!route || banc.route() >= 0))
                {
                    WarMarches.lancerEssai(v[0], v[1], Collections.nCopies(LEGION, 2), Collections.nCopies(ARCHERES, 2));
                    etape[0] = 2;
                }
                else if (etape[0] == 2 && WarAssaults.hasAssault(v[1]))
                {
                    helper.assertTrue(WarAssaults.troopsOf(v[1]).size() == LEGION + ARCHERES, tag + " : " + WarAssaults.troopsOf(v[1]).size() + " troupes");
                    helper.assertTrue(ZoneDeBataille.tickets(v[0].getID(), v[1].getID()) > 40, tag + " : zone trop petite");
                    final BlockPos etendard = memeDepart(helper, v[1], tag);
                    helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromWorld(banc.level, etendard) == null, tag + " : étendard dans une ville");
                    InterregneMod.LOGGER.info("PointDeDepartTests {} : étendard en {}", tag, etendard.subtract(banc.at(0, 0, 0)).toShortString());
                    verif.lire(banc, v[0], v[1], etendard);
                    WarAssaults.recall(v[0], v[1].getID());
                    fermee(helper, v, tag + ", rappel");
                    etape[0] = 3;
                    banc.fermer();
                    helper.succeed();
                }
            }
            catch (final RuntimeException e)
            {
                etape[0] = 3;
                banc.fermer();
                throw e;
            }
        });
    }

    private static void fermee(final GameTestHelper helper, final IColony[] v, final String quand)
    {
        helper.assertTrue(ZoneDeBataille.tickets(v[0].getID(), v[1].getID()) == 0, quand + " : la zone reste chargée");
    }

    private static int x(final BancRoutes banc, final BlockPos pos)
    {
        return pos.getX() - banc.x0;
    }

    @GameTest(template = "empty", batch = "depart_sans_route", timeoutTicks = TICKS)
    public static void sansRouteLEtendardEstSurLaDroite(final GameTestHelper helper)
    {
        bataille(helper, "sans route", false, banc -> {}, (banc, a, d, etendard) -> {
            helper.assertTrue(x(banc, etendard) > BORD - 60 && x(banc, etendard) < BORD - 25 && Math.abs(etendard.getZ() - banc.z0 - MILIEU) <= 16,
              "étendard en " + etendard.subtract(banc.at(0, 0, 0)).toShortString());
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(d);
            final double legion = troupes.stream().filter(t -> !(t instanceof EntArcher)).mapToDouble(AssaultTroop::getX).average().orElseThrow();
            final double archeres = troupes.stream().filter(t -> t instanceof EntArcher).mapToDouble(AssaultTroop::getX).average().orElseThrow();
            helper.assertTrue(legion > archeres + 1, "les légionnaires ne sont pas devant");
            helper.assertTrue(troupes.stream().map(AssaultTroop::blockPosition).distinct().count() == troupes.size(), "deux troupes à la même place");
            // A town against itself has no direction: north, and never a crash
            final PointDeDepart.Depart soi = PointDeDepart.immediat(banc.level, d, d, 3, 1, null);
            helper.assertTrue(soi != null, "pas de départ contre soi-même");
            // The country stops short to the north: dry ground down there, and no way up. The west is the good side
            helper.assertTrue(soi.etendard().getY() == d.getCenter().getY(), "départ contre soi-même sans chemin vers la ville : " + soi.etendard().toShortString());
        });
    }

    @GameTest(template = "empty", batch = "depart_route", timeoutTicks = TICKS)
    public static void avecUneRouteLEtendardEstAuBord(final GameTestHelper helper)
    {
        bataille(helper, "route", true, banc -> {}, (banc, a, d, etendard) -> {
            final BlockPos[] route = RouteRegistry.get(banc.level.getServer()).pathBetween(a.getID(), d.getID());
            final double loin = Arrays.stream(route).mapToDouble(c -> Math.hypot(c.getX() - etendard.getX(), c.getZ() - etendard.getZ())).min().orElseThrow();
            helper.assertTrue(loin >= 3 && loin <= 24, "étendard à " + (int) loin + " blocs de la route");
            // The road bends along the edge of the town before it goes in: it is the distance to the town that counts
            helper.assertTrue(x(banc, etendard) > BORD - 70 && x(banc, etendard) < BORD - 20, "étendard en " + etendard.subtract(banc.at(0, 0, 0)).toShortString());
        });
    }

    private static void eau(final BancRoutes banc, final int x1, final int x2, final int z1, final int z2)
    {
        for (int x = x1; x <= x2; x++)
        {
            for (int z = z1; z <= z2; z++)
            {
                for (int y = -3; y <= 0; y++)
                {
                    banc.level.setBlock(banc.at(x, y, z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /** A lake where the banner should stand: it goes beside it, dry. */
    @GameTest(template = "empty", batch = "depart_eau", timeoutTicks = TICKS)
    public static void unLacNePorteNiEtendardNiTroupe(final GameTestHelper helper)
    {
        bataille(helper, "eau", false, banc -> eau(banc, 190, 245, 40, 159), (banc, a, d, etendard) ->
          helper.assertTrue(banc.level.getFluidState(etendard.below()).isEmpty(), "étendard dans l'eau"));
    }

    /** A river right across, between the usual place and the wall: they start on the town's side of it. */
    @GameTest(template = "empty", batch = "depart_riviere", timeoutTicks = TICKS)
    public static void laRiviereNEstPasEntreLEtendardEtLeMur(final GameTestHelper helper)
    {
        bataille(helper, "rivière", false, banc -> eau(banc, 232, 236, 0, 159), (banc, a, d, etendard) ->
          helper.assertTrue(x(banc, etendard) > 236, "la rivière sépare l'étendard du mur : " + etendard.subtract(banc.at(0, 0, 0)).toShortString()));
    }

    /** Wide open ground on the attacker's side, but water all round the town except behind it: they start behind it. */
    @GameTest(template = "empty", batch = "depart_autre_cote", timeoutTicks = TICKS)
    public static void unSeulCotePraticableEstTrouve(final GameTestHelper helper)
    {
        final int fin = 2 * D - BORD;
        bataille(helper, "autre côté", false, new BancRoutes(helper, 560, 240, 6), 120, banc -> {
            eau(banc, 200, BORD - 1, 0, 239);
            eau(banc, BORD, fin, 0, 31);
            eau(banc, BORD, fin, 208, 239);
        }, (banc, a, d, etendard) -> helper.assertTrue(x(banc, etendard) >= fin - 16 && etendard.getY() == d.getCenter().getY(),
          "étendard sans chemin vers la ville : " + etendard.subtract(banc.at(0, 0, 0)).toShortString()));
    }

    /** Called back on the road, out of time, all fallen, or its town gone: the ground is given back each time. */
    @GameTest(template = "empty", batch = "depart_fins", timeoutTicks = 1200)
    public static void chaqueFinRendLaZone(final GameTestHelper helper)
    {
        final BancRoutes banc = new BancRoutes(helper, 400, 160, 6);
        final IColony[] v = new IColony[2];
        banc.etape(() -> {
            v[0] = banc.ville("Fins A", A, MILIEU, 1);
            v[1] = banc.ville("Fins D", D, MILIEU, 5);
        });
        final Runnable guerre = () -> Wars.get(banc.level.getServer()).declare(v[0].getID(), v[1].getID(), banc.level.getGameTime() - Diplomacy.noticeTicks() - 1);
        final Runnable assaut = () -> {
            guerre.run();
            Wars.get(banc.level.getServer()).shield(v[0].getID(), 0);
            final String refus = WarAssaults.launch(banc.level, v[0], v[1], null, 3);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            helper.assertTrue(ZoneDeBataille.tickets(v[0].getID(), v[1].getID()) > 40, "pas de zone pendant l'assaut");
        };
        helper.runAfterDelay(40, () -> banc.etape(() -> {
            guerre.run();
            WarMarches.lancerEssai(v[0], v[1], List.of(2), List.of());
        }));
        helper.runAfterDelay(62, () -> banc.etape(() -> {
            helper.assertTrue(ZoneDeBataille.tickets(v[0].getID(), v[1].getID()) > 40, "pas de zone à l'approche");
            WarMarches.recall(banc.level.getServer(), v[0], v[1].getID());
            fermee(helper, v, "marche rappelée");
            assaut.run();
        }));
        helper.runAfterDelay(120, () -> banc.etape(() -> WarAssaults.debugRunOutClock(v[1])));
        helper.runAfterDelay(125, () -> banc.etape(() -> {
            helper.assertTrue(!WarAssaults.hasAssault(v[1]), "le temps écoulé n'a pas fini l'assaut");
            fermee(helper, v, "temps écoulé");
            assaut.run();
        }));
        // A raider shrugs off a blow nobody gives (kill()), or one of its own side
        helper.runAfterDelay(160, () -> banc.etape(() -> WarAssaults.troopsOf(v[1]).forEach(t -> t.hurt(new DamageSource(
          banc.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.GENERIC_KILL), banc.joueurs.get(1)), Float.MAX_VALUE))));
        helper.runAfterDelay(200, () -> banc.etape(() -> {
            helper.assertTrue(!WarAssaults.hasAssault(v[1]), "toutes tombées, et l'assaut dure");
            fermee(helper, v, "troupes tombées");
            assaut.run();
            IColonyManager.getInstance().deleteColonyByWorld(v[1].getID(), false, banc.level);
        }));
        helper.runAfterDelay(220, () -> banc.etape(() -> {
            fermee(helper, v, "ville supprimée");
            banc.fermer();
            helper.succeed();
        }));
    }
}
