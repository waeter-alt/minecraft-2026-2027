package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.network.WarRecapPayload;
import fr.kodistan.interregne.tutorial.Rivale;
import net.minecraft.server.MinecraftServer;

/**
 * Who wins a war, and what each side gets out of it: one place for the four outcomes ({@link WarRecapPayload}). {@code engage}
 * is whether a blow was struck ({@code WarAssaults.engaged}): without one, two complicit towns could farm Influence and shields.
 */
public final class WarRules
{
    /** {@link #shielded}: nobody. */
    public static final int PERSONNE = -1;

    private WarRules()
    {
    }

    /**
     * The tribute a treasury of {@code balance} pays: {@code percent} of it.
     */
    public static long tribute(final int percent, final long balance)
    {
        return Math.max(0L, balance * percent / 100);
    }

    /** What {@code ville} pays if it loses a war against {@code autre} now: nothing to, nor from, the tutorial's rival. */
    public static long tributSiPerdu(final MinecraftServer server, final IColony ville, final IColony autre)
    {
        return Rivale.estRivaleDe(server, ville.getID(), autre.getID()) || Rivale.estRivaleDe(server, autre.getID(), ville.getID()) ? 0L
                 : tribute(Config.WAR_TRIBUTE_PERCENT.get(), RegionalTreasury.get(server).balance(ville));
    }

    /**
     * Moves the tribute from the loser's treasury to the winner's.
     *
     * @return the couronnes moved
     */
    public static long takeTribute(final RegionalTreasury treasury, final IColony from, final IColony to, final long tribute)
    {
        if (tribute <= 0 || !treasury.spend(from, tribute))
        {
            return 0L;
        }
        treasury.credit(to, tribute);
        return tribute;
    }

    /**
     * Which outcomes are won by the defender: the attacker was repelled, or gave up.
     */
    public static boolean defenderWins(final int outcome)
    {
        return outcome == WarRecapPayload.REPOUSSEE || outcome == WarRecapPayload.REDDITION_ATTAQUANTE;
    }

    /** Whether the winner gets the Influence of a victory. */
    public static boolean influence(final int outcome, final boolean engage)
    {
        return outcome == WarRecapPayload.CONQUETE || engage;
    }

    /**
     * The colony that gets the shield: the one that lost. An attacker only after a blow: it would otherwise attack and give up
     * at once to be out of reach. {@link #PERSONNE} for nobody.
     */
    public static int shielded(final int outcome, final int attacker, final int defender, final boolean engage)
    {
        return !defenderWins(outcome) ? defender : engage ? attacker : PERSONNE;
    }

    /** Whether a town of this player is at war with that one, whoever declared it. */
    public static boolean enGuerreContre(final net.minecraft.world.entity.player.Player player, final IColony ville)
    {
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return false;
        }
        final Wars wars = Wars.get(server);
        for (final IColony sienne : com.minecolonies.api.colony.IColonyManager.getInstance().getAllColonies())
        {
            if (sienne != ville && sienne.getPermissions().isColonyMember(player) && wars.between(sienne.getID(), ville.getID()))
            {
                return true;
            }
        }
        return false;
    }
}
