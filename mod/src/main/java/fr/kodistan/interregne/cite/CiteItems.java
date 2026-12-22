package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.eglise.EgliseBlocks;
import fr.kodistan.interregne.cite.jeux.Jetons;
import fr.kodistan.interregne.cite.kit.KitBlocks;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.region.Crates;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * Every custom block of the Cité impériale, in the order of its creative tab « Cité impériale » ({@link KitBlocks#TAB}):
 * the kit, then the church and the portals, then the city's working blocks registered with the economy, then the casino's token. A block the city
 * generator places must be in this list (CiteItemsTest).
 */
public final class CiteItems
{
    private CiteItems()
    {
    }

    public static List<Item> all()
    {
        final List<Item> items = new ArrayList<>(KitBlocks.items());
        items.addAll(EgliseBlocks.items());
        items.add(Couronnes.GUICHET_ITEM.get());
        items.add(Couronnes.TRONE_ITEM.get());
        items.add(Couronnes.TABLEAU_ITEM.get());
        items.add(Crates.COMPTOIR_ITEM.get());
        items.add(Jetons.JETON.get());
        return items;
    }
}
