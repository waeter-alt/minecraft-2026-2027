package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.rarete.Rarete;
import net.minecraft.world.item.ItemStack;

/**
 * One article of a {@link CatalogScreen}, whatever window it comes from (a vendor's offer, a lot of the auction house).
 *
 * @param actionId       what the window sends back to the server for it (offer index, lot id)
 * @param title          its name as shown (« 4 × Pain », « Tranchant V »)
 * @param stock          -1 when it never runs out, 0 sold out
 * @param category       its shelf, empty for none
 * @param service        bought once at a time (a night, a repair): shown first, as a wide card
 * @param detail         what the vendor says of it for this player (« Pioche en fer, usée à 63 % »), empty for none
 * @param restockMinutes 0 when it never comes back
 * @param maxCount       the most lots one click may take (1 hides the quantity)
 * @param why            what stops it apart from money, empty for nothing
 */
public record CatalogEntry(int actionId, ItemStack stack, String title, long price, int stock, String category, Rarete rarete, boolean service, String detail,
                           int restockMinutes, int maxCount, boolean enabled, String why)
{
    public boolean soldOut()
    {
        return stock == 0;
    }
}
