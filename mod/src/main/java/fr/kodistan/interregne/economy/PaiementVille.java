package fr.kodistan.interregne.economy;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaSessions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Something a town bought that may still be given back later (a road being studied, a caravan on its way): what was paid,
 * the treasury first then the coins of the player who asked, and by whom. Each part goes back where it came from; the
 * player's goes to the treasury when they cannot receive it, so nothing is ever lost.
 *
 * @param ville  the town, null once it is gone
 * @param payeur who asked, null for a command or anything automatic, which only spends the treasury
 */
public record PaiementVille(@Nullable IColony ville, TreasuryPayment paiement, @Nullable UUID payeur)
{
    /**
     * Pay this cost, or nothing at all.
     *
     * @return the payment, or null, changing nothing, when there is not enough ({@link #manque} says how much)
     */
    @Nullable
    public static PaiementVille payer(final MinecraftServer server, @Nullable final ServerPlayer joueur, final IColony ville, final long cout)
    {
        final TreasuryPayment paiement = joueur != null || cout <= 0 ? TreasuryPayment.pay(joueur, ville, cout)
                                           : RegionalTreasury.get(server).spend(ville, cout) ? new TreasuryPayment(cout, 0) : null;
        return paiement == null ? null : new PaiementVille(ville, paiement, joueur == null ? null : joueur.getUUID());
    }

    /** « Il manque 120 couronnes pour ouvrir la route : … », counting what {@link #payer} would have spent. */
    public static String manque(final MinecraftServer server, @Nullable final ServerPlayer joueur, final IColony ville, final long cout, final String pour)
    {
        final long dispo = joueur == null ? RegionalTreasury.get(server).balance(ville) : TreasuryPayment.available(joueur, ville);
        return "Il manque " + Wallet.couronnes(cout - dispo, null) + " pour " + pour + (joueur == null ? " (Trésor)." : " (Trésor et couronnes sur toi).");
    }

    public long total()
    {
        return paiement.fromTreasury() + paiement.fromPurse();
    }

    /**
     * Gives back this much of it. Less than the whole: the player's coins first, so that the town and the player end up having
     * paid what the rest alone would have cost them.
     *
     * @return « 100 couronnes rendues au Trésor et 300 à Duncan »
     */
    public String rendre(final MinecraftServer server, final long montant)
    {
        final long rendu = Math.clamp(montant, 0, total());
        final ServerPlayer joueur = payeur == null ? null : server.getPlayerList().getPlayer(payeur);
        // Dead, their coins would be lost with their inventory; in an arena, with the arena's
        final boolean recoit = joueur != null && joueur.isAlive() && !ArenaSessions.inGame(joueur) && !ArenaDimensions.isArena(joueur.level());
        final long bourse = recoit ? Math.min(rendu, paiement.fromPurse()) : 0;
        new TreasuryPayment(0, bourse).refund(joueur, ville);
        if (ville != null && rendu > bourse)
        {
            RegionalTreasury.get(server).credit(ville, rendu - bourse);
        }
        return bourse == 0 ? Wallet.couronnes(rendu, "rendue") + " au Trésor"
                 : bourse == rendu ? Wallet.couronnes(rendu, "rendue") + " à " + joueur.getGameProfile().getName()
                 : Wallet.couronnes(rendu - bourse, "rendue") + " au Trésor et " + Wallet.format(bourse) + " à " + joueur.getGameProfile().getName();
    }

    public String rendre(final MinecraftServer server)
    {
        return rendre(server, total());
    }
}
