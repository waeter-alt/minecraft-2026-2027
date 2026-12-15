package fr.kodistan.interregne.cite.boutiques;

import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.ImperialMarket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The town crier explains the Entrepôts de la Couronne and reads out today's prices, taken live from the Empire's stock.
 */
final class CrieurMarche implements ShopBehaviour
{
    @Override
    public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
    {
        say(player, "Oyez, oyez ! Aux Entrepôts de la Couronne, on achète et on vend des caisses de marchandises.");
        say(player, "L'Empire vend cher et rachète bas : plus un stock s'épuise, plus son prix monte ; plus il déborde, plus il baisse.");
        final ImperialMarket market = ImperialMarket.get(player.server);
        for (final Crate crate : Crate.values())
        {
            player.sendSystemMessage(Component.literal("  • " + crate.displayName() + " : l'Empire la vend " + market.buyPrice(crate) + ", la rachète " + market.sellPrice(crate)
                                                         + " (stock " + market.stock(crate) + ")").withStyle(ChatFormatting.YELLOW));
        }
        say(player, "Pour les grosses cargaisons, passe par le Relais commercial de ta colonie : les caravanes font le trajet pour toi.");
        return true;
    }

    private static void say(final ServerPlayer player, final String text)
    {
        player.sendSystemMessage(Component.literal("Le crieur : « " + text + " »").withStyle(ChatFormatting.GOLD));
    }
}
