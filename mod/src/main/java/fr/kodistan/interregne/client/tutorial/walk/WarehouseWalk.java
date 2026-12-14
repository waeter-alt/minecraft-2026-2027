package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.tutorial.TutorialRewards;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The warehouse's own walk ({@code batiment:warehouse}, conception tutoriel-1b, 2.11, Duncan's point 7): its racks, the
 * search, « Tout ranger », and in the course its starting stock. Every sentence cites the class that makes it true.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WarehouseWalk
{
    /** The engine restricts the walk to the warehouse's window. */
    private static final Predicate<Screen> WINDOW = s -> s instanceof HutScreen;

    private WarehouseWalk()
    {
    }

    static List<GuideStep> steps(final Walks.Context context)
    {
        // A server setting: the same answer for the whole visit, so the bubbles keep their places
        final boolean magic = MagicNetwork.enabled();
        final List<GuideStep> steps = new ArrayList<>();
        // HutScreen.renderStock: every line of TerminalScreen.stockOf (the racks); with the magic network, « Un » / « Un stack »
        // (« 1 » / « 64 » when narrow) take one item or a stack (TerminalWithdrawPayload)
        steps.add(GuideStep.explain(WINDOW, Anchors.WAREHOUSE_LIST, "L'entrepôt est la salle des coffres de ta colonie : tout ce que ses rayons contiennent est listé ici."
          + (magic ? " Les boutons de chaque ligne te donnent un objet ou une pile." : "")));
        // HutScreen.renderStock: the query filters the lines by the item's name
        steps.add(GuideStep.explain(WINDOW, Anchors.WAREHOUSE_SEARCH, "La recherche : tape un nom pour ne garder que les objets qui le portent."));
        if (magic)
        {
            // HutScreen.renderStock: TerminalDepositPayload, its hint; offered within DEPOSIT_RANGE of the hut block only
            steps.add(GuideStep.explain(WINDOW, Anchors.WAREHOUSE_STORE,
              "Tout ranger range ici tout ce que tu portes, sauf ta barre d'action. Il faut être dans l'entrepôt."));
        }
        if (context.etape() != null && Parcours.ENTREPOT.equals(context.etape().id()))
        {
            // TutorialRewards.DOTATION_CAISSES and DOTATION_OBJETS, paid when the warehouse is built (Tutorial.reach); what does
            // not fit in the racks waits and is stored as room comes (Tutorial.flushItems)
            steps.add(GuideStep.explain(WINDOW, Anchors.WAREHOUSE_LIST, "Pour démarrer, le tuto offre à ta colonie "
              + TutorialRewards.DOTATION_CAISSES.getOrDefault("bois", 0) + " caisses de bois, " + TutorialRewards.DOTATION_CAISSES.getOrDefault("pierre", 0)
              + " de pierre, " + TutorialRewards.DOTATION_OBJETS.getOrDefault("minecraft:bread", 0)
              + " pains, une pioche, une hache et une pelle en pierre. Ils sont rangés ici dès qu'il y a de la place."));
        }
        return steps;
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.batiment("warehouse"), WarehouseWalk::steps);
    }
}
