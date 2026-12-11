package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.region.RegionData.Comptoir;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * A Dépôt régional brought down by an assault is pillaged: its reserve (its own crates and the spoils it already held)
 * goes to the attacker. Into the attacker's own Dépôt as spoils, uncapped like the mine's gold; without a Dépôt, into
 * its warehouse racks, and what they cannot take is lost. Crates, not Couronnes: the assault's loot is not touched.
 */
public final class DepotPillage
{
    public enum Reason
    {
        /**
         * Everything went to the attacker's Dépôt, as spoils.
         */
        RESERVE,
        /**
         * The attacker has no Dépôt: its warehouse took what it could, the rest is lost.
         */
        WAREHOUSE,
        /**
         * Neither Dépôt nor warehouse: all lost.
         */
        NOWHERE,
        /**
         * No Dépôt, and the warehouse is not loaded (the attacker is away at the assault): all lost.
         */
        UNLOADED
    }

    /**
     * What the assault took, type by type, and where it went.
     */
    public record Pillage(int[] taken, int toReserve, int toWarehouse, int lost, Reason reason)
    {
        public int total()
        {
            int total = 0;
            for (final int count : taken)
            {
                total += count;
            }
            return total;
        }
    }

    private DepotPillage()
    {
    }

    /**
     * Take, empty, then credit, in this order: in the dev slice the attacker is the defender ({@code attackerDepot ==
     * defenderDepot}), and the crates must come back whole as spoils rather than be wiped by the emptying.
     *
     * @param attackerDepot     the attacker's Comptoir when it has a built Dépôt, else null.
     * @param attackerWarehouse where the crates go without a Dépôt.
     * @param defenderCrate     the type of the defender's own reserve; null when it has no region (then only spoils).
     */
    public static Pillage pillage(final Comptoir defenderDepot, @Nullable final Comptoir attackerDepot, final CrateSink attackerWarehouse,
      @Nullable final Crate defenderCrate)
    {
        final Crate[] crates = Crate.values();
        final int[] taken = new int[crates.length];
        final int fromStock = defenderCrate == null ? 0 : Math.max(0, defenderDepot.stock) * DepotTuning.PILLAGE_PERCENT / 100;
        if (defenderCrate != null)
        {
            taken[defenderCrate.ordinal()] += fromStock;
        }
        for (int i = 0; i < crates.length; i++)
        {
            taken[i] += Math.max(0, defenderDepot.spoils[i]);
        }

        defenderDepot.stock -= fromStock;
        Arrays.fill(defenderDepot.spoils, 0);
        defenderDepot.carryMilli = 0;

        int toReserve = 0;
        int toWarehouse = 0;
        int lost = 0;
        final Reason reason;
        if (attackerDepot != null)
        {
            reason = Reason.RESERVE;
            for (int i = 0; i < crates.length; i++)
            {
                attackerDepot.spoils[i] += taken[i];
                toReserve += taken[i];
            }
        }
        else
        {
            final CrateSink.Reach reach = attackerWarehouse.reach();
            reason = reach == CrateSink.Reach.READY ? Reason.WAREHOUSE : reach == CrateSink.Reach.UNLOADED ? Reason.UNLOADED : Reason.NOWHERE;
            for (int i = 0; i < crates.length; i++)
            {
                if (taken[i] <= 0)
                {
                    continue;
                }
                final int stored = reason == Reason.WAREHOUSE ? Math.max(0, Math.min(taken[i], attackerWarehouse.store(crates[i], taken[i]))) : 0;
                toWarehouse += stored;
                lost += taken[i] - stored;
            }
        }
        return new Pillage(taken, toReserve, toWarehouse, lost, reason);
    }

    /**
     * The same in the world, for the defender's active Dépôt that just fell.
     */
    public static Pillage pillage(final MinecraftServer server, final IColony defender, final IColony attacker)
    {
        final RegionData data = RegionData.get(server);
        final Comptoir attackerDepot = DepotRegional.of(attacker) != null ? data.comptoir(attacker) : null;
        final Pillage pillage = pillage(data.comptoir(defender), attackerDepot, CrateStores.sink(attacker), data.regionOf(defender));
        data.touch();
        return pillage;
    }

    /**
     * The assault's line for it, without the leading dash: empty when nothing was taken.
     * "réserve du Dépôt pillée : 34 caisses de bois vers la réserve de Brumeval".
     */
    public static String describe(final Pillage pillage, final String attackerName)
    {
        final int total = pillage.total();
        if (total <= 0)
        {
            return "";
        }
        final String head = "réserve du Dépôt pillée : " + crates(pillage);
        return switch (pillage.reason())
        {
            case RESERVE -> head + " vers la réserve de " + attackerName;
            case WAREHOUSE -> head + " vers l'entrepôt de " + attackerName + (pillage.lost() > 0 ? " (" + pillage.lost() + " perdue" + (pillage.lost() > 1 ? "s" : "") + ")" : "");
            case NOWHERE -> head + (total > 1 ? " perdues" : " perdue") + " : " + attackerName + " n'a ni Dépôt ni entrepôt";
            case UNLOADED -> head + (total > 1 ? " perdues" : " perdue") + " : l'entrepôt de " + attackerName + " est trop loin pour être chargé";
        };
    }

    /**
     * "34 caisses de bois", or "40 caisses (34 caisses de bois, 6 caisses de blé)" when several types were taken.
     */
    private static String crates(final Pillage pillage)
    {
        final Crate[] crates = Crate.values();
        Crate only = null;
        int types = 0;
        final StringBuilder detail = new StringBuilder();
        for (int i = 0; i < crates.length; i++)
        {
            if (pillage.taken()[i] > 0)
            {
                only = crates[i];
                if (types++ > 0)
                {
                    detail.append(", ");
                }
                detail.append(crates[i].count(pillage.taken()[i]));
            }
        }
        if (types == 1)
        {
            return only.count(pillage.total());
        }
        return pillage.total() + " caisses (" + detail + ")";
    }
}
