package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.cite.ServiceScreen;
import fr.kodistan.interregne.client.cite.ShopScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The first-open walks of the city's Hôtel des ventes ({@link Walks#HDV}) and shops ({@link Walks#BOUTIQUE}): the n°1's
 * tutorials turned into explanations read with « Suivant ». Nothing is clicked for the tutorial's sake: a shop's tab
 * stays the player's choice. Every sentence cites the class that makes it true.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ShopWalks
{
    private static final Predicate<Screen> HDV  = s -> s instanceof ServiceScreen service && service.isAuction();
    private static final Predicate<Screen> SHOP = s -> s instanceof ShopScreen;

    /** ServiceScreen and ShopScreen (javadoc, drawRow): the price inside the button, green when the purse holds it, grey otherwise. */
    private static final String PRICE = "Choisis un article : son prix est dans le bouton d'achat, vert si ta bourse suffit, grisé sinon.";

    private ShopWalks()
    {
    }

    static List<GuideStep> hdv()
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(HDV, Anchors.HDV_BUY, PRICE));
        // ServiceScreen: the « Vendre à l'Empire » tab lists what the Empire will take from the bag (state.second())
        steps.add(GuideStep.explain(HDV, Anchors.HDV_TAB_SELL, "L'onglet Vendre à l'Empire : ce que l'Empire t'achète dans ton sac, au prix écrit dans le bouton."));
        // ServiceScreen.emptyText: « elles se remplissent de ce que vous vendez à l'Empire »
        // The shelves' first « Acheter » when there is one; an empty shelf draws ServiceScreen.emptyText and no button
        steps.add(GuideStep.explain(HDV, Anchors.present(Anchors.HDV_BUY) ? Anchors.HDV_BUY : null,
          "Les étagères d'achat se remplissent de ce qui est vendu à l'Empire."));
        return steps;
    }

    static List<GuideStep> boutique()
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(SHOP, Anchors.SHOP_BUY, PRICE));
        final Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof ShopScreen shop && (shop.hasCategories() || shop.hasBuyback()))
        {
            // ShopScreen: category buttons (state's categories) and the « Revendre » tab when the vendor buys things back
            final String text = shop.hasCategories() && shop.hasBuyback() ? "Les catégories trient les articles. Revendre : ce que ce marchand te rachète."
              : shop.hasCategories() ? "Les catégories trient les articles." : "L'onglet Revendre : ce que ce marchand te rachète.";
            steps.add(GuideStep.explain(SHOP, Anchors.SHOP_CATEGORY, text));
        }
        return steps;
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.HDV, ShopWalks::hdv);
        Walks.register(Walks.BOUTIQUE, ShopWalks::boutique);
    }
}
