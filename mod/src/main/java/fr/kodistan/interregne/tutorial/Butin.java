package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import fr.kodistan.interregne.region.DepotRegional;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.server.MinecraftServer;

import java.util.Arrays;

/**
 * What the tutorial's rival gives to the player who attacks it: {@link #COURONNES} and {@link #CAISSES} in all, whatever the
 * number of attacks and of buildings that fell. A share with each building, the crates with its Dépôt, the rest at the
 * victory. The Influence of a victory is {@code Diplomacy}'s, as in any war.
 * <p>
 * Counted here and not in a treasury of its own: a war between towns takes what it finds, this one teaches a fixed gain.
 */
public final class Butin
{
    public static final int COURONNES = 300;
    public static final int CAISSES = 6;
    /** Five buildings: each of them brings something, the town hall included. */
    public static final int PAR_BATIMENT = 60;

    private Butin()
    {
    }

    /** {@code WarAssaults}: a building of the rival fell. Returns the Couronnes paid to the attacker. */
    public static long batiment(final MinecraftServer server, final IColony ville, final IColony rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival.getID());
        return e == null ? 0 : couronnes(server, ville, e, PAR_BATIMENT);
    }

    /**
     * {@code WarAssaults}: the rival's Dépôt fell. Returns the crates stored in the town: those without a place wait for the
     * victory.
     */
    public static int depot(final MinecraftServer server, final IColony ville, final IColony rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival.getID());
        return e == null ? 0 : caisses(server, ville, e, false);
    }

    /** Whether some of its crates are still to come: the town had no place for them. */
    public static boolean reste(final MinecraftServer server, final IColony rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival.getID());
        return e != null && e.caissesPrises < CAISSES;
    }

    /** {@code Diplomacy}: the rival's town hall fell, its war not closed yet. Pays what is left, and adds it to the war's tally. */
    public static void solder(final MinecraftServer server, final IColony ville, final IColony rival)
    {
        final RivaleData.Entree e = RivaleData.get(server).deRivale(rival.getID());
        if (e == null || e.ville != ville.getID())
        {
            return;
        }
        final long couronnes = couronnes(server, ville, e, COURONNES);
        final int caisses = caisses(server, ville, e, true);
        Wars.get(server).record(ville.getID(), rival.getID(), 0, 0, 0, couronnes, 0, caisses);
    }

    static void bilan(final MinecraftServer server, final IColony ville, final RivaleData.Entree e)
    {
        InterregneMod.LOGGER.info("Rivale du tuto : butin de {} en tout : {} couronnes et {} caisses ; {} a {} couronnes au Trésor et {} d'Influence", e.nom,
          e.couronnesPrises, e.caissesPrises, ville.getName(), RegionalTreasury.get(server).balance(ville), Influence.get(server, ville.getID()));
    }

    private static long couronnes(final MinecraftServer server, final IColony ville, final RivaleData.Entree e, final int part)
    {
        final int prises = Math.min(part, COURONNES - e.couronnesPrises);
        if (prises <= 0)
        {
            return 0;
        }
        final RegionalTreasury tresor = RegionalTreasury.get(server);
        final long avant = tresor.balance(ville);
        tresor.credit(ville, prises);
        e.couronnesPrises += prises;
        RivaleData.get(server).changer();
        InterregneMod.LOGGER.info("Rivale du tuto : +{} couronnes ({}/{}), Trésor de {} : {} -> {}", prises, e.couronnesPrises, COURONNES, ville.getName(), avant,
          tresor.balance(ville));
        return prises;
    }

    /**
     * As a war's crates: into the town's Dépôt, or without one into its warehouse.
     *
     * @param tout what fits nowhere waits for room in the warehouse, rather than for the victory
     */
    private static int caisses(final MinecraftServer server, final IColony ville, final RivaleData.Entree e, final boolean tout)
    {
        final RegionData regions = RegionData.get(server);
        final Crate region = regions.regionOf(ville);
        // Two kinds the town does not make itself
        final Crate[] sortes = Arrays.stream(Crate.values()).filter(c -> c != region).limit(2).toArray(Crate[]::new);
        final boolean depot = DepotRegional.of(ville) != null;
        int rangees = 0;
        while (e.caissesPrises < CAISSES)
        {
            final Crate sorte = sortes[e.caissesPrises * sortes.length / CAISSES];
            if (depot)
            {
                regions.comptoir(ville).spoils[sorte.ordinal()]++;
                regions.touch();
            }
            else if (CrateStores.storeInWarehouse(ville, sorte, 1) == 0)
            {
                if (!tout)
                {
                    break;
                }
                TutorialData.get(server).queueCrates(Tutorial.entry(server, ville), sorte.id(), 1);
            }
            e.caissesPrises++;
            rangees++;
        }
        if (rangees > 0)
        {
            RivaleData.get(server).changer();
            InterregneMod.LOGGER.info("Rivale du tuto : +{} caisses ({}/{}) pour {}", rangees, e.caissesPrises, CAISSES, ville.getName());
        }
        return rangees;
    }
}
