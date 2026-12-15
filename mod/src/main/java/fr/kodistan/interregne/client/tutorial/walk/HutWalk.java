package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;
import java.util.function.Predicate;

/**
 * The common visit of a hut's window ({@link Walks#HUTTE}, conception tutoriel-1b, 2.14): its pages, its body, the next
 * level, « Réparer, démolir… » and its tools. Once only, on the first hut window the player opens (in the course, the
 * warehouse's): the server remembers it ({@code SEEN hutte}). Every sentence cites the class that makes it true.
 * <p>
 * Only on our hut window ({@link HutScreen}): a MineColonies window kept as it is has none of these zones, and the visit
 * then waits for the next {@link HutScreen} rather than holding the building's own walk behind bubbles it cannot show.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HutWalk
{
    private static final Predicate<Screen> HUT = s -> s instanceof HutScreen;

    private HutWalk()
    {
    }

    static List<GuideStep> steps(final Walks.Context context)
    {
        if (!(Minecraft.getInstance().screen instanceof HutScreen))
        {
            return List.of();
        }
        // « Réparer, démolir… » is not drawn while a site runs (HutScreen.renderSide → renderSite): the level column instead
        final String repair = Anchors.present(Anchors.HUT_REPAIR) ? Anchors.HUT_REPAIR : Anchors.HUT_LEVEL;
        return List.of(
          // HutNav.nav: « Vue d'ensemble », the body's own pages, MineColonies' module pages
          GuideStep.explain(HUT, Anchors.HUT_NAV, "À gauche, les pages du bâtiment, Vue d'ensemble en tête."),
          // HutScreen.renderMain: the body (bank, depot…), workers, residents, production, requests, or the warehouse's stock
          GuideStep.explain(HUT, Anchors.HUT_BODY,
            "Au milieu, la vie du bâtiment : selon lui, ses ouvriers, ses habitants, sa production, ses demandes ou son stock."),
          // HutScreen.renderSide: DÉBLOQUE, PRIX and the main button (UpgradeOffer); TownHallCap.refusal above the town hall
          GuideStep.explain(HUT, Anchors.HUT_LEVEL,
            "À droite, le niveau suivant : ce qu'il débloque, son prix et le bouton qui lance le chantier. Un bâtiment ne dépasse jamais le niveau de l'hôtel de ville."),
          // HutScreen.openBuildWindow: MineColonies' WindowBuildBuilding
          GuideStep.explain(HUT, repair, "Réparer, démolir… : pour réparer le bâtiment ou le démolir."),
          // HutNav.tools: Coffre (not for the bank, the depot, the relais), Tout le stock, Aide, Colonie, Carte
          GuideStep.explain(HUT, Anchors.HUT_TOOLS, "En bas à gauche, les outils : selon le bâtiment, son coffre, son stock, l'aide, la colonie et la carte."));
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.HUTTE, HutWalk::steps);
    }
}
