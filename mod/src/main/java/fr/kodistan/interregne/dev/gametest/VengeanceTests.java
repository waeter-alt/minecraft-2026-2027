package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.dev.gametest.RivaleTests.Monde;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.EntArcher;
import fr.kodistan.interregne.war.DefenseVille;
import fr.kodistan.interregne.war.Force;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.ZoneDeBataille;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static fr.kodistan.interregne.dev.gametest.RivaleTests.etape;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.monde;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.rivale;

/**
 * « Venge-toi »: a real assault on the rival, wall included, fought by the offered troops alone. In easy, the difficulty of
 * our server, they had 5 of health and all fell in five seconds for one guard at most: the player lost a war he had not fought.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class VengeanceTests
{
    /** Half side of the ground laid under the rival: its troops start about 130 blocks out. */
    private static final int R = 150;
    /** The guards fell 30 to 50 seconds after the start in every measured fight. */
    private static final int DUREE_MAX = 3600;

    private VengeanceTests()
    {
    }

    private static void sol(final ServerLevel level, final BlockPos o, final boolean oter)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++)
        {
            for (int dz = -R; dz <= R; dz++)
            {
                for (int y = o.getY() - 6; y <= o.getY() + (oter ? 50 : 0); y++)
                {
                    final Block b = oter ? Blocks.AIR : y == o.getY() ? Blocks.GRASS_BLOCK : Blocks.STONE;
                    if (!level.getBlockState(pos.set(o.getX() + dx, y, o.getZ() + dz)).is(b))
                    {
                        level.setBlock(pos, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
    }

    private static void garder(final ServerLevel level, final BlockPos o, final boolean oui)
    {
        for (int cx = o.getX() - R >> 4; cx <= o.getX() + R >> 4; cx++)
        {
            for (int cz = o.getZ() - R >> 4; cz <= o.getZ() + R >> 4; cz++)
            {
                level.setChunkForced(cx, cz, oui);
            }
        }
    }

    private static List<AbstractEntityCitizen> gardes(final IColony rival)
    {
        return rival.getCitizenManager().getCitizens().stream().flatMap(c -> c.getEntity().stream()).filter(Entity::isAlive).toList();
    }

    @GameTest(template = "empty", batch = "tuto_vengeance", timeoutTicks = 8000)
    public static void lesRenfortsSeulsBattentLesGardes(final GameTestHelper helper)
    {
        final Monde monde = monde(helper, "ve");
        final ServerLevel level = monde.level();
        final BlockPos o = monde.ville().getCenter().offset(Rivale.DISTANCE, 0, 0);
        final Difficulty avant = level.getDifficulty();
        final Monde m = new Monde(monde.server(), level, monde.joueur(), monde.ville(), () -> {
            monde.server().setDifficulty(avant, true);
            monde.nettoyer().run();
            sol(level, o, true);
            garder(level, o, false);
        }, monde.hotelRival());
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        etape(helper, m, () -> {
            m.server().setDifficulty(Difficulty.EASY, true);
            garder(level, o, true);
            sol(level, o, false);
            helper.assertTrue(Rivale.fonder(level, m.ville(), e, o), "la rivale n'a pas pu être fondée");
        });
        final long[] assaut = {-1};
        final boolean[] parti = {false};
        final boolean[] venu = {false};
        final boolean[] fini = {false};
        helper.onEachTick(() -> {
            if (fini[0])
            {
                return;
            }
            etape(helper, m, () -> {
                try
                {
                    fini[0] = pas(helper, m, e, parti, venu, assaut);
                }
                catch (final RuntimeException ex)
                {
                    fini[0] = true;
                    throw ex;
                }
            });
            if (fini[0])
            {
                final int rival = e.rivale;
                m.nettoyer().run();
                // A building hit last may still be falling: its ground is given back once it is down
                helper.succeedWhen(() -> helper.assertTrue(ZoneDeBataille.tickets(m.ville().getID(), rival) == 0, "la rivale reste chargée après la bataille"));
            }
        });
    }

    /** @return whether the guards are beaten */
    private static boolean pas(final GameTestHelper helper, final Monde m, final RivaleData.Entree e, final boolean[] parti, final boolean[] venu, final long[] assaut)
    {
        final long t = helper.getTick();
        final ServerLevel level = m.level();
        final IColony rival = rivale(m, e);
        if (!e.batie)
        {
            e.batie = t % 10 == 0 && Rivale.batir(level, m.ville(), rival, e);
            helper.assertTrue(t < 3000, "la rivale n'est pas finie");
            return false;
        }
        if (!parti[0])
        {
            parti[0] = true;
            e.phase = RivaleData.VENGEANCE;
            // From here on nothing but the battle's own zone keeps the rival going: nobody online there, its player at home
            garder(level, m.ville().getCenter().offset(Rivale.DISTANCE, 0, 0), false);
            final String refus = GuerreEssai.attaquer(m.joueur(), m.ville(), rival, 0, 0);
            helper.assertTrue(refus == null, "attaque refusée : " + refus);
            m.joueur().setGameMode(GameType.CREATIVE);
            return false;
        }
        // The player takes his time. The guards come from 90 blocks away behind their wall, drawn by the game, and wait there for hours without a meal
        if (!venu[0])
        {
            helper.assertTrue(t < 3900, "les gardes de la rivale ne prennent pas leur poste avant la venue du joueur");
            if (DefenseVille.postes(rival.getID()).stream().filter(DefenseVille.Poste::arrive).count() == Rivale.DEFENSEURS)
            {
                venu[0] = true;
                helper.assertTrue(!WarAssaults.hasAssault(rival), "l'assaut n'a pas attendu le joueur");
                rival.getCitizenManager().getCitizens().forEach(c -> c.setSaturation(0));
                m.joueur().teleportTo(level, rival.getCenter().getX() + 0.5, rival.getCenter().getY() + 40, rival.getCenter().getZ() + 0.5, 0, 0);
            }
            return false;
        }
        if (assaut[0] < 0)
        {
            if (WarAssaults.hasAssault(rival))
            {
                PointDeDepartTests.memeDepart(helper, rival, "rivale");
                assaut[0] = t;
            }
            helper.assertTrue(t < 4200, "l'assaut ne part pas");
            return false;
        }
        final List<AbstractEntityCitizen> gardes = gardes(rival);
        final List<AssaultTroop> troupes = WarAssaults.troopsOf(rival);
        // A few ticks in: MineColonies writes its raiders' health on their first one
        if (t == assaut[0] + 5)
        {
            helper.assertTrue(gardes.size() == Rivale.DEFENSEURS && gardes.stream().allMatch(g -> g.getHealth() == Force.VIE_DEFENSEUR_RIVALE),
              "gardes : " + gardes.stream().map(AbstractEntityCitizen::getHealth).toList());
            helper.assertTrue(gardes.stream().allMatch(g -> g.getCitizenData().getSaturation() > 19), "des gardes se battent affamés : "
              + gardes.stream().map(g -> g.getCitizenData().getSaturation()).toList());
            helper.assertTrue(troupes.size() == Rivale.RENFORTS_LEGION.size() + Rivale.RENFORTS_ARCHERES.size(), troupes.size() + " renforts");
            for (final AssaultTroop troupe : troupes)
            {
                final int arme = troupe instanceof EntArcher ? Garrison.ARCHERE : Garrison.LEGIONNAIRE;
                helper.assertTrue(troupe.getHealth() == (float) Garrison.health(arme, 2), "un renfort a " + troupe.getHealth() + " de vie");
            }
        }
        if (t == assaut[0] + 25)
        {
            final List<SignalDefensePayload> lus = DefenseTests.signaux(m.joueur());
            helper.assertTrue(lus.size() == 1 && lus.getFirst().genre() == SignalDefensePayload.Genre.FORMATION && lus.getFirst().camp() == SignalDefensePayload.Camp.ENNEMI,
              "le joueur venu voir la rivale a reçu " + lus);
            m.joueur().teleportTo(level, m.ville().getCenter().getX() + 0.5, m.ville().getCenter().getY() + 5, m.ville().getCenter().getZ() + 0.5, 0, 0);
        }
        final long duree = t - assaut[0];
        if (gardes.isEmpty())
        {
            InterregneMod.LOGGER.info("Venge-toi : gardes battus en {} s, {} renforts debout", duree / 20, troupes.size());
            return true;
        }
        helper.assertTrue(WarAssaults.hasAssault(rival) || e.phase == RivaleData.DETRUITE,
          "renforts tous tombés en " + duree / 20 + " s, " + gardes.size() + " gardes debout");
        helper.assertTrue(duree < DUREE_MAX, gardes.size() + " gardes debout après " + duree / 20 + " s");
        // The town hall taken past the guards is a win too
        return e.phase == RivaleData.DETRUITE;
    }
}
