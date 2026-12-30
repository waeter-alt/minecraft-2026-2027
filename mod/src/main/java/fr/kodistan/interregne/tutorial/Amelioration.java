package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps « Améliore une habitation » payable. « niveau2 » brings its price (Couronnes and crates), but nothing keeps the
 * player from spending it on something else first, and a town makes only one kind of crate: he would be stuck. What is
 * missing, and no more, is given while he follows the objective, {@link #AIDES} times at most; then the objective is let
 * go, so that spending elsewhere is neither refilled forever nor a dead end ({@link Doleance} does the same).
 */
public final class Amelioration
{
    private static final String AIDE = "ameliorer.aide";
    public static final int AIDES = 5;
    private static final int NIVEAU = 2;

    private Amelioration()
    {
    }

    /**
     * What is missing for this price.
     */
    static Map<Crate, Integer> manque(final Map<Crate, Integer> prix, final Map<Crate, Integer> possede)
    {
        final Map<Crate, Integer> manque = new EnumMap<>(Crate.class);
        prix.forEach((crate, count) -> {
            final int reste = count - possede.getOrDefault(crate, 0);
            if (reste > 0)
            {
                manque.put(crate, reste);
            }
        });
        return manque;
    }

    /**
     * @param presents the town's online members whose card is at the objective
     */
    public static void aider(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final List<ServerPlayer> presents)
    {
        if (presents.isEmpty() || entry.horsTuto() || entry.payes().contains(Parcours.AMELIORER) || enChantier(colony))
        {
            return;
        }
        if (!CrateStores.lisible(colony))
        {
            // Nobody is in the town: what it owns is unknown, and nothing can be upgraded from afar
            return;
        }
        final Map<Crate, Integer> prix = CrateRequirements.forLevel(NIVEAU);
        // Paid from one player's inventory and the warehouse: the member closest to it is the one helped
        ServerPlayer aide = null;
        Map<Crate, Integer> manque = Map.of();
        long or = 0;
        for (final ServerPlayer player : presents)
        {
            final Map<Crate, Integer> sien = manque(prix, possede(colony, player, prix));
            final long sonOr = Math.max(0, BuildCosts.forLevel("residence", NIVEAU) - TreasuryPayment.available(player, colony));
            if (sien.isEmpty() && sonOr == 0)
            {
                return;
            }
            if (aide == null)
            {
                aide = player;
                manque = sien;
                or = sonOr;
            }
        }
        final TutorialData data = TutorialData.get(server);
        for (int i = 0; i < AIDES; i++)
        {
            if (data.act(entry, AIDE + i))
            {
                if (or > 0)
                {
                    RegionalTreasury.get(server).credit(colony, or);
                }
                for (final Map.Entry<Crate, Integer> each : manque.entrySet())
                {
                    final int range = CrateStores.storeInWarehouse(colony, each.getKey(), each.getValue());
                    if (range < each.getValue())
                    {
                        // No warehouse any more, or a full one
                        ItemHandlerHelper.giveItemToPlayer(aide, each.getKey().stack(each.getValue() - range));
                    }
                }
                return;
            }
        }
        data.act(entry, Parcours.AMELIORATION_LACHEE);
    }

    private static Map<Crate, Integer> possede(final IColony colony, final ServerPlayer player, final Map<Crate, Integer> prix)
    {
        final Map<Crate, Integer> possede = new EnumMap<>(Crate.class);
        prix.keySet().forEach(crate -> possede.put(crate, CrateStores.count(new PlayerMainInvWrapper(player.getInventory()), crate)
                                                            + CrateStores.count(CrateStores.warehouseRacks(colony), crate)));
        return possede;
    }

    /** An upgrade that will meet the objective is paid and rising: nothing more to pay. */
    private static boolean enChantier(final IColony colony)
    {
        for (final IBuilding building : Tutorial.buildings(colony))
        {
            if (building.getBuildingLevel() >= 1 && building.hasWorkOrder() && !building.getBuildingType().getRegistryName().getPath().equals("townhall"))
            {
                return true;
            }
        }
        return false;
    }
}
