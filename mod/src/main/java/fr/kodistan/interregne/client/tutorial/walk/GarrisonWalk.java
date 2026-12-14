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
 * The Académie de combat: its own walk ({@code batiment:combatacademy}, places and recruits' level), then the course's
 * step « recrutement » ({@link Walks#RECRUTEMENT}: the price in the button, then the real « Recruter un légionnaire »).
 * The recruit is an action validated by the server ({@code Tutorial.onRecrutement}), never by « Suivant »; a 2nd player
 * (the colony already recruited) only gets the explanation and is never made to pay again.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GarrisonWalk
{
    private static final Predicate<Screen> WINDOW = Guides.windowOf("combatacademy");

    private GarrisonWalk()
    {
    }

    static List<GuideStep> academie(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // Garrison (javadoc): a légionnaire is bought at the combat academy and goes to a free place in a guard tower or a
        // barracks; Garrison.cap counts those places; GarrisonBody: « Places dans la garnison : n / m »
        steps.add(GuideStep.explain(WINDOW, Anchors.GARRISON_PLACES,
          "L'Académie forme tes légionnaires. Chaque recrue prend une place dans la garnison : la caserne et les tours de garde en donnent."));
        // GarrisonBody: « Niveau des recrues : n. Montez l'académie de combat pour des recrues plus fortes, et plus chères. »
        // (Garrison.troopLevel, Garrison.PRICE). The next level's panel is lit: that is where the Académie is upgraded
        steps.add(GuideStep.explain(WINDOW, Anchors.HUT_LEVEL,
          "Les recrues ont le niveau de l'Académie : améliore-la pour des recrues plus fortes, et plus chères."));
        return steps;
    }

    static List<GuideStep> recrutement(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // BodyKit.priceButton: the price inside the button, green when payable, grey with « have / cost » otherwise;
        // Garrison.buy pays with TreasuryPayment: the colony's treasury first, the coins carried make up the rest
        steps.add(GuideStep.explain(WINDOW, Anchors.GARRISON_RECRUIT,
          "Le prix est dans le bouton. Le trésor de la colonie paie d'abord, les couronnes que tu portes complètent. Vert si c'est assez, grisé sinon."));
        if (!context.actionDone())
        {
            steps.add(GuideStep.action(WINDOW, Anchors.GARRISON_RECRUIT, "Clique sur Recruter un légionnaire.", () -> false));
        }
        return steps;
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.batiment("combatacademy"), GarrisonWalk::academie);
        Walks.register(Walks.RECRUTEMENT, GarrisonWalk::recrutement);
    }
}
