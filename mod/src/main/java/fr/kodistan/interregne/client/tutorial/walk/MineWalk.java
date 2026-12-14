package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.economy.mine.MineTuning;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The Mine à couronnes' own walk ({@code batiment:mine_couronnes}): the gold that piles up, then « Ramasser ». The stock
 * card has no anchor id of its own: its bubble lights the hut window's middle column ({@link Anchors#HUT_BODY}), whose
 * core is the card's title and first line. The Filons game itself
 * is the course's next step (an action, in {@code Guides}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MineWalk
{
    private static final Predicate<Screen> WINDOW = Guides.windowOf("mine_couronnes");

    private MineWalk()
    {
    }

    static List<GuideStep> steps(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // MineBody (javadoc, overview): the gold waiting in the mine against its cap, extracted per hour by its miner;
        // MineBody.fullIn's hint: « ramassez avant, sinon elle s'arrête »
        steps.add(GuideStep.explain(WINDOW, Anchors.HUT_BODY,
          "Le mineur extrait de l'or, qui s'accumule dans la mine jusqu'à son plafond. Pleine, elle s'arrête : ramasse avant."));
        // MineBody.overview: Ramasser plays Les filons, then pays the stock and the bonus into the colony treasury
        // (MineBody.HOW, MineTuning.BONUS_MAX); MineBody.shortWhy: « Banque requise »
        steps.add(GuideStep.explain(WINDOW, Anchors.MINE_PLAY,
          "Ramasser verse l'or au trésor de la colonie, avec jusqu'à +" + MineTuning.BONUS_MAX + " % de bonus grâce au jeu des Filons. Il faut une Banque."));
        return steps;
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.batiment("mine_couronnes"), MineWalk::steps);
    }
}
