package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The Dépôt régional's own walk ({@code batiment:depot_regional}): its reserve, then « Encaisser ». « Récolter » is the
 * course's next step (an action, in {@code Guides}), so it is only named here. Every sentence cites the class that makes
 * it true.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DepotWalk
{
    private static final Predicate<Screen> WINDOW = Guides.windowOf("depot_regional");

    private DepotWalk()
    {
    }

    static List<GuideStep> steps(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // DepotBody.reserve: the hero « RÉSERVE · <région> » n / cap, « Prochaine dans … », « Production arrêtée : encaisse la
        // réserve pour la relancer » when full
        steps.add(GuideStep.explain(WINDOW, Anchors.DEPOT_RESERVE,
          "La réserve : le Dépôt produit seul des caisses de ta région, une à la fois, jusqu'à son plafond. Pleine, la production s'arrête."));
        // DepotBody.reserve: « Encaisser n » sends the reserve to the warehouse « sans bonus »; « Récolter » plays La récolte
        // first (DepotBody.HOW: the game never takes a crate away)
        steps.add(GuideStep.explain(WINDOW, Anchors.DEPOT_CASH, context.etape() != null
          ? "Encaisser envoie la réserve à l'entrepôt, sans jeu ni bonus. Récolter, à côté, ajoute un petit jeu et son bonus : c'est la prochaine étape."
          : "Encaisser envoie la réserve à l'entrepôt, sans jeu ni bonus. Récolter, à côté, ajoute un petit jeu et son bonus."));
        return steps;
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.batiment("depot_regional"), DepotWalk::steps);
    }
}
