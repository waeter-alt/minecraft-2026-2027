package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.server.level.ServerPlayer;

/**
 * The croupier sells nothing: a right-click opens the casino's window (slot machine and roulette).
 */
public final class CroupierBehaviour implements ShopBehaviour
{
    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        CasinoService.open(player, vendor);
        return true;
    }
}
