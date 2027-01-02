package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.dev.gametest.RivaleTests.Monde;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.tutorial.Butin;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.tutorial.RivaleData;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

import static fr.kodistan.interregne.dev.gametest.RivaleTests.etape;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.monde;
import static fr.kodistan.interregne.dev.gametest.RivaleTests.rivale;

/** What the tutorial's rival gives ({@link Butin}): the same total to the unit, in one attack or several, whatever fell. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ButinTests
{
    private ButinTests()
    {
    }

    /** What the town owns of the three, the Couronnes paid by the tutorial's objectives left out. */
    private record Soldes(long couronnes, int caisses, long influence)
    {
        static Soldes de(final Monde m)
        {
            final long objectifs = Tutorial.entry(m.server(), m.ville()).payes().stream().mapToLong(id -> TutorialRewards.of(id).couronnes()).sum();
            return new Soldes(RegionalTreasury.get(m.server()).balance(m.ville()) - objectifs, Arrays.stream(RegionData.get(m.server()).comptoir(m.ville()).spoils).sum(),
              Influence.get(m.server(), m.ville().getID()));
        }

        String depuis(final Soldes avant)
        {
            return "+" + (couronnes - avant.couronnes) + " couronnes, +" + (caisses - avant.caisses) + " caisses, +" + (influence - avant.influence) + " Influence";
        }
    }

    private static void gagne(final GameTestHelper helper, final Soldes avant, final Soldes apres, final long couronnes, final int caisses, final long influence, final String quand)
    {
        helper.assertTrue(apres.depuis(avant).equals("+" + couronnes + " couronnes, +" + caisses + " caisses, +" + influence + " Influence"), quand + " : " + apres.depuis(avant));
    }

    /** What the windows say is still to take. */
    private static void reste(final GameTestHelper helper, final Monde m, final RivaleData.Entree e, final boolean depot, final int couronnes, final int caisses, final String quand)
    {
        final var vu = Rivale.etat(m.level(), m.ville(), e);
        helper.assertTrue(vu.depot() == depot && vu.couronnes() == couronnes && vu.caisses() == caisses, quand + ", il reste : " + vu);
    }

    private static void depot(final Monde m)
    {
        final BlockPos pos = m.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, m.ville().getCenter().offset(-20, 0, -20));
        final var bloc = Crates.DEPOT.get().defaultBlockState();
        m.level().setBlock(pos, bloc, Block.UPDATE_ALL);
        bloc.getBlock().setPlacedBy(m.level(), pos, bloc, null, ItemStack.EMPTY);
        final var hut = (AbstractTileEntityColonyBuilding) m.level().getBlockEntity(pos);
        hut.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack("Couronne Vacante"));
        hut.setBlueprintPath("regions/depot1.blueprint");
        m.ville().getBuildingManager().addNewBuilding(hut, m.level());
        m.ville().getBuildingManager().getBuilding(pos).setBuildingLevel(1);
        RegionData.get(m.server()).setRegion(m.ville(), Crate.values()[0]);
    }

    private static void attaquer(final GameTestHelper helper, final Monde m, final RivaleData.Entree e)
    {
        final IColony rival = rivale(m, e);
        final String refus = GuerreEssai.attaquer(m.joueur(), m.ville(), rival, 0, 0);
        helper.assertTrue(refus == null, "attaque refusée : " + refus);
        m.joueur().teleportTo(m.level(), rival.getCenter().getX() + 80.5, rival.getCenter().getY() + 30, rival.getCenter().getZ() + 0.5, 0, 0);
    }

    private static boolean fait(final Monde m, final String action)
    {
        return Tutorial.entry(m.server(), m.ville()).actions().contains(action);
    }

    private static void tomber(final GameTestHelper helper, final IColony rival, final Class<?> type)
    {
        final List<IBuilding> tous = rival.getBuildingManager().getBuildings().values().stream().filter(type::isInstance).toList();
        helper.assertTrue(!tous.isEmpty(), "aucun " + type.getSimpleName() + " chez la rivale");
        WarAssaults.debugFell(rival, tous.getFirst().getPosition());
    }

    /** Its Dépôt taken, then the player gives up; a second attack takes a house and the town hall: the total is the same. */
    @GameTest(template = "empty", batch = "tuto_butin", timeoutTicks = 2400)
    public static void leMemeTotalEnDeuxAttaques(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "bt");
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        final Soldes[] avant = {null};
        final boolean[] bati = {false};
        etape(helper, m, () -> {
            depot(m);
            helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
            final BlockPos c = rivale(m, e).getCenter();
            for (int dx = -8; dx <= 8; dx++)
            {
                for (int dz = -8; dz <= 8; dz++)
                {
                    if (m.level().setChunkForced((c.getX() >> 4) + dx, (c.getZ() >> 4) + dz, true))
                    {
                        e.forces.add(new long[] {(c.getX() >> 4) + dx, (c.getZ() >> 4) + dz});
                    }
                }
            }
        });
        for (int t = 20; t <= 1000; t += 10)
        {
            helper.runAfterDelay(t, () -> etape(helper, m, () -> bati[0] = bati[0] || Rivale.batir(m.level(), m.ville(), rivale(m, e), e)));
        }
        helper.runAfterDelay(1010, () -> etape(helper, m, () -> {
            helper.assertTrue(bati[0], "la rivale n'est pas finie");
            e.batie = true;
            e.phase = RivaleData.VENGEANCE;
            helper.assertTrue(rivale(m, e).getBuildingManager().getBuildings().size() == 5, "bâtiments : " + rivale(m, e).getBuildingManager().getBuildings().size());
            helper.assertTrue(Rivale.etat(m.level(), m.ville(), e).depot(), "la page ne dira pas de détruire le dépôt");
            avant[0] = Soldes.de(m);
            attaquer(helper, m, e);
            helper.assertTrue(fait(m, Parcours.ATTAQUE), "« attaque » pas comptée");
        }));
        helper.runAfterDelay(1150, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(WarAssaults.hasAssault(rival), "l'assaut ne part pas");
            tomber(helper, rival, BuildingDepotRegional.class);
            gagne(helper, avant[0], Soldes.de(m), Butin.PAR_BATIMENT, Butin.CAISSES, 0, "le dépôt détruit");
            reste(helper, m, e, false, Butin.COURONNES - Butin.PAR_BATIMENT, 0, "le dépôt détruit");
            // Fallen without room for its crates: they no longer wait in it
            e.caissesPrises = 0;
            reste(helper, m, e, false, Butin.COURONNES - Butin.PAR_BATIMENT, Butin.CAISSES, "le dépôt détruit, ses caisses sans place");
            e.caissesPrises = Butin.CAISSES;
            helper.assertTrue(RegionData.get(m.server()).comptoir(m.ville()).spoils[0] == 0, "des caisses que la ville produit déjà");
            final String refus = Diplomacy.apply(m.joueur(), m.ville(), rival, DiplomacyActionPayload.SE_RENDRE);
            helper.assertTrue(refus == null && !fait(m, Parcours.ATTAQUE), "l'échec ne redemande pas l'attaque : " + refus);
            gagne(helper, avant[0], Soldes.de(m), Butin.PAR_BATIMENT, Butin.CAISSES, 0, "après la reddition");
        }));
        helper.runAfterDelay(1160, () -> etape(helper, m, () -> attaquer(helper, m, e)));
        helper.runAfterDelay(1300, () -> etape(helper, m, () -> {
            final IColony rival = rivale(m, e);
            helper.assertTrue(WarAssaults.hasAssault(rival), "le second assaut ne part pas");
            m.hotelRival()[0] = rival.getCenter();
            tomber(helper, rival, com.minecolonies.core.colony.buildings.workerbuildings.BuildingTownHall.class);
            gagne(helper, avant[0], Soldes.de(m), 2L * Butin.PAR_BATIMENT, Butin.CAISSES, 0, "l'hôtel de ville détruit");
        }));
        helper.runAfterDelay(1310, () -> etape(helper, m, () -> {
            helper.assertTrue(e.phase == RivaleData.DETRUITE, "phase " + e.phase);
            gagne(helper, avant[0], Soldes.de(m), Butin.COURONNES, Butin.CAISSES, Config.WAR_VICTORY_INFLUENCE.get(), "la guerre gagnée");
            helper.succeed();
            m.nettoyer().run();
        }));
    }

    /** No Dépôt nor warehouse of his own: nothing is lost, the crates come with the victory and wait for a place. */
    @GameTest(template = "empty", batch = "tuto_butin_attente", timeoutTicks = 200)
    public static void lesCaissesSansPlaceViennentALaVictoire(final GameTestHelper helper)
    {
        final Monde m = monde(helper, "ba");
        final RivaleData.Entree e = m.data().entree(m.ville().getID());
        etape(helper, m, () -> {
            helper.assertTrue(Rivale.fonder(m.level(), m.ville(), e), "la rivale n'a pas pu être fondée");
            e.batie = true;
            e.phase = RivaleData.VENGEANCE;
            final IColony rival = rivale(m, e);
            helper.assertFalse(Rivale.etat(m.level(), m.ville(), e).depot(), "pas de dépôt, et la page dit de le détruire");
            final Soldes avant = Soldes.de(m);
            GuerreEssai.ouvrir(m.server(), m.ville(), rival);
            helper.assertTrue(Butin.depot(m.server(), m.ville(), rival) == 0 && Butin.reste(m.server(), rival), "des caisses rangées nulle part");
            m.hotelRival()[0] = rival.getCenter();
            Diplomacy.victory(m.server(), m.ville(), rival);
            gagne(helper, avant, Soldes.de(m), Butin.COURONNES, 0, Config.WAR_VICTORY_INFLUENCE.get(), "la guerre gagnée");
            final var attente = Tutorial.entry(m.server(), m.ville()).caissesEnAttente();
            helper.assertTrue(attente.values().stream().mapToInt(Integer::intValue).sum() == Butin.CAISSES, "caisses en attente : " + attente);
            Rivale.etape(m.server(), m.ville());
            helper.succeed();
            m.nettoyer().run();
        });
    }
}
