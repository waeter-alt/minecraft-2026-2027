package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.colony.BuildingUnlocks;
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
 * The catalogue (Duncan's point 1): its sections presented one by one the first time ({@link Walks#CATALOGUE}), then the
 * course's actions for the step's building ({@link Walks#POSE}): its category, its card, its description lit, « Placer ».
 * The catalogue opens with nothing chosen during a placing step ({@code CatalogueScreen}, {@code fresh}): the player
 * clicks the category and the card himself (point 12). Every sentence cites the code that makes it true.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CatalogueWalk
{
    private static final Predicate<Screen> CATALOGUE = s -> s instanceof CatalogueScreen;

    private CatalogueWalk()
    {
    }

    /**
     * The sections, explanations only, in the order of the screen: STYLE, categories, list, description, price, Placer.
     */
    static List<GuideStep> sections(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        // CatalogueScreen.renderStyleButton: « STYLE » and the pack's name; a click opens StyleScreen, the gallery of styles
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_STYLE,
          "STYLE : l'allure de tes bâtiments. Clique dessus pour voir tous les styles et en changer."));
        // CatalogueScreen.renderLeft: one tab per CatalogueIndex.Need, a padlock when categoryLocked (BuildingUnlocks)
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_CATEGORIES,
          "Les bâtiments sont rangés par catégorie. Un cadenas : la catégorie s'ouvre avec un niveau d'hôtel de ville plus haut."));
        // CatalogueScreen.renderCards: a card per building, its price (coin) and crates; « Niveau n » and a padlock when levelLocked
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_LIST,
          "Ici, les bâtiments de la catégorie choisie. Une carte grisée attend un niveau d'hôtel de ville plus haut."));
        // CatalogueScreen.renderDetail: name, about or the hut's description, and the flow (what goes in, what comes out)
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_DESCRIPTION,
          "À droite, la description du bâtiment choisi : à quoi il sert, et ce qu'il utilise et produit."));
        // CatalogueScreen.renderDetail: « PRIX », the Couronnes (Ui.priceLine), the crates (CrateRows) and « ⌛ » the site's length
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_PRICE,
          "Son prix : des Couronnes, des caisses de ressources, et la durée du chantier."));
        // CatalogueScreen.place: BuildMode.begin then BuildModeScreen
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_PLACE,
          "Placer te fait passer en mode construction, pour poser le bâtiment où tu veux."));
        return steps;
    }

    /**
     * The course's actions for the step's building: its category, its card, its description lit (an explanation), Placer.
     */
    static List<GuideStep> pose(final Walks.Context context)
    {
        final Parcours.Etape etape = context.etape();
        final String building = context.building();
        if (etape == null || building == null)
        {
            return List.of();
        }
        final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(building));
        final String name = context.name().isEmpty() ? "ce bâtiment" : context.name();
        final List<GuideStep> steps = new ArrayList<>();
        // Done once the category shows (its signal on this very catalogue; a fresh catalogue fires none): another category
        // clicked afterwards brings the step back
        steps.add(GuideStep.action(CATALOGUE, Anchors.category(need.name()), "Clique sur la catégorie «\u00A0" + need.label() + "\u00A0».",
          () -> need.name().equals(Signals.current(Signals.CATALOGUE_CATEGORY)) || chosen(building) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, Anchors.card(building), "Clique sur " + name + ".", () -> chosen(building) || BuildMode.active()));
        // CatalogueScreen.renderDetail: the chosen card's description, price and site length, the first constructions of
        // the course accelerated (TutorialSpeed, ClientTutorial.isAccelerated)
        steps.add(GuideStep.explain(CATALOGUE, Anchors.CATALOGUE_DESCRIPTION,
          "Voici " + name + " : à quoi il sert. Son prix et la durée du chantier sont juste en dessous."));
        steps.add(GuideStep.action(CATALOGUE, Anchors.CATALOGUE_PLACE, placeText(etape), BuildMode::active));
        return steps;
    }

    private static String placeText(final Parcours.Etape etape)
    {
        if (etape.counts())
        {
            // Parcours: the habitations step is reached at etape.count() placed (ClientTutorial.placed)
            return "Clique sur Placer. Habitations posées : " + ClientTutorial.placed(etape.building()) + " / " + etape.count() + ".";
        }
        return "Clique sur Placer.";
    }

    private static boolean chosen(final String building)
    {
        return building.equals(Signals.current(Signals.CATALOGUE_SELECT));
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.CATALOGUE, CatalogueWalk::sections);
        Walks.register(Walks.POSE, CatalogueWalk::pose);
    }
}
