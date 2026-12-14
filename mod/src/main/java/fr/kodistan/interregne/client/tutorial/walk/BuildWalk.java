package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.blocks.CropChoiceScreen;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The build mode: presented the first time ({@link Walks#CONSTRUCTION}: the view, the shortcuts, the ghost and its green
 * door arrow, the dock), then the course's actions ({@link Walks#POSE_BUILD}: the ground, « Valider », the farm's crop).
 * After « Valider » the mode closes by itself for the step's building ({@code PlacementClose}), except between two of the
 * five habitations. Every sentence cites the code that makes it true.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BuildWalk
{
    private static final Predicate<Screen> BUILD = s -> s instanceof BuildModeScreen;
    private static final Predicate<Screen> CROPS = s -> s instanceof CropChoiceScreen;

    private BuildWalk()
    {
    }

    /**
     * The mode presented, explanations only.
     */
    static List<GuideStep> visit(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // BuildModeScreen.steer (the player's own movement keys), mouseScrolled (AerialCamera.zoom), button 2 (orbit)
        steps.add(GuideStep.explain(BUILD, null,
          "Le mode construction : ta colonie vue d'en haut. Tes touches de déplacement bougent la caméra, la molette zoome, le clic molette fait tourner la vue."));
        // BuildModeScreen.helpRows: « R F : Tourner, retourner », « Clic droit : Catalogue », « Échap : Quitter »
        steps.add(GuideStep.explain(BUILD, Anchors.BUILD_KEYS,
          "Les raccourcis sont ici : R tourne le bâtiment, F le retourne, Échap quitte le mode."));
        // BuildMode.onRender: the ground under the ghost tinted by the checks (green, amber, red); BuildMode.doorArrow: the
        // green arrow on the side of the entrance (DoorSide)
        steps.add(GuideStep.explain(BUILD, null,
          "Le fantôme montre où ira le bâtiment : son sol est vert si la place convient, orange ou rouge sinon. La flèche verte montre le côté de sa porte d'entrée."));
        // BuildModeScreen.renderDock: the hint, then « Reprendre » (BuildMode.pickUp) and « Valider la construction »
        steps.add(GuideStep.explain(BUILD, Anchors.BUILD_DOCK,
          "En bas, ce que fait ton prochain clic. Une fois le fantôme posé : Valider la construction lance le chantier, Reprendre le remet sous ta souris."));
        return steps;
    }

    /**
     * The course's actions in the mode: the ground, « Valider », and the farm's crop.
     */
    static List<GuideStep> pose(final Walks.Context context)
    {
        final Parcours.Etape etape = context.etape();
        if (etape == null)
        {
            return List.of();
        }
        final boolean townHall = Parcours.HOTEL_DE_VILLE.equals(etape.id());
        final String name = context.name().isEmpty() ? "le bâtiment" : context.name();
        final List<GuideStep> steps = new ArrayList<>();
        // BuildModeScreen.mouseClicked: a click on the ground sets the ghost down (BuildMode.setDown); « Reprendre », and
        // « Valider » between two habitations (BuildMode.pickUp), bring this sub-step back
        steps.add(GuideStep.action(BUILD, null, townHall ? "Clique sur le sol, là où tu veux fonder ta colonie."
          : "Clique sur le sol pour poser " + name + ".", BuildMode::placed));
        steps.add(GuideStep.action(BUILD, Anchors.BUILD_CONFIRM, valider(etape, townHall), () -> false));
        if (Parcours.FERME.equals(etape.id()))
        {
            // FarmChoice.ask: the server opens CropChoiceScreen once the farm is placed
            steps.add(GuideStep.action(CROPS, Anchors.FARM_CROP, "Choisis ce que ta ferme va cultiver.", () -> false));
        }
        return steps;
    }

    private static String valider(final Parcours.Etape etape, final boolean townHall)
    {
        if (townHall)
        {
            // TownHallPlacementMixin: the founding window answers the order
            return "Clique sur Valider la construction, puis confirme la fondation.";
        }
        if (etape.counts())
        {
            // PlacementClose: the mode stays open until the last habitation asked
            final int placed = ClientTutorial.placed(etape.building());
            return "Clique sur Valider la construction. Habitations posées : " + placed + " / " + etape.count()
                   + (placed + 1 < etape.count() ? ". Le mode reste ouvert pour poser la suivante." : ".");
        }
        return "Clique sur Valider la construction : le chantier commence.";
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.CONSTRUCTION, BuildWalk::visit);
        Walks.register(Walks.POSE_BUILD, BuildWalk::pose);
    }
}
