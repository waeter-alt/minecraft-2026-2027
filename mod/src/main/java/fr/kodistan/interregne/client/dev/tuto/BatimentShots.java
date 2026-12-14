package fr.kodistan.interregne.client.dev.tuto;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.dev.UiScenarios.Expect;
import fr.kodistan.interregne.client.dev.UiScenarios.Tuto;
import fr.kodistan.interregne.client.hut.HutBodies;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.walk.BuildingAnchors;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.economy.mine.BuildingMineCouronnes;
import fr.kodistan.interregne.garrison.GarrisonStatePayload;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import fr.kodistan.interregne.network.OpenRegionalBankPayload;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * UiShot {@code tuto} targets of task E3 (chantier tutoriel-1b): the course's visits of the Dépôt, the Mine, the Banque,
 * the Relais commercial, the Caserne, the Tour de garde and the Académie de combat, and the recruit. Only E3 writes here.
 * <p>
 * Each window opens with fake data that the server never replaces, on the colony's real building of that type: the
 * colony needs them, e.g. {@code commands=playtest hutte {colony} depot 1;playtest hutte {colony} mine 1;playtest hutte
 * {colony} banque 1;playtest hutte {colony} relais 1;garnison poser {colony} academie 1;garnison poser {colony} caserne
 * 1;garnison poser {colony} tour 1}. The explanations are passed with « Suivant » ({@code suivant #n ok}); the recruit
 * is an action without « Suivant », never clicked (it would buy a légionnaire on the server). The shops' walks
 * ({@code ShopWalks}) are captured by the targets {@code tuto:hdv} and {@code tuto:boutique}.
 */
public final class BatimentShots
{
    private BatimentShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        final IColonyView colony = targets.colony();

        final Runnable depot = () -> open(colony, "depot_regional", b -> HutBodies.previewComptoir(new OpenComptoirPayload(b.getPosition(), "Val-de-Loire", "bois", 2, 90,
          60, 1_500, 30, 60, 80, OpenComptoirPayload.WAREHOUSE_READY, 200, 450, new int[Crate.values().length], false, 37, 2_340)));
        targets.add("visite-depot", "reserve", 0, depot, explain(colony, Parcours.DEPOT, Anchors.DEPOT_RESERVE));
        targets.add("visite-depot", "encaisser", 0, depot, explain(colony, Parcours.DEPOT, Anchors.DEPOT_CASH));

        final Runnable mine = () -> open(colony, "mine_couronnes", b -> {
            if (b instanceof BuildingMineCouronnes.View view)
            {
                view.preview(640, 2_000, 200, 1.0, true, true, 25_000);
            }
        });
        targets.add("visite-mine", "or", 0, mine, bubble(colony, Parcours.MINE, "l'or de la mine"));
        targets.add("visite-mine", "ramasser", 0, mine, explain(colony, Parcours.MINE, Anchors.MINE_PLAY));

        final Runnable bank = () -> open(colony, "banque_regionale", b -> HutBodies.receive(
          new OpenRegionalBankPayload(b.getPosition(), "dev", "Val-de-Loire", 8_400, 10_000, 2, 2_500, 25_000, true, true)));
        targets.add("visite-banque", "tresor", 0, bank, explain(colony, Parcours.BANQUE, BuildingAnchors.BANQUE_TRESOR));
        targets.add("visite-banque", "verser", 0, bank, explain(colony, Parcours.BANQUE, BuildingAnchors.BANQUE_VERSER));

        final Runnable relais = () -> open(colony, "relais_commercial", b -> HutBodies.preview(new RelaisStatePayload(b.getColony().getID(), "Vielle Ville", 1, 2,
          5_000, "", List.of(), List.of(), List.of(new RelaisStatePayload.Tier(150, 2, 1)), RelaisStatePayload.Imperial.NONE), 0));
        targets.add("visite-relais", "contrats", 0, relais, explain(colony, Parcours.RELAIS, BuildingAnchors.RELAIS_CONTRATS));
        targets.add("visite-relais", "pages", 0, relais, bubble(colony, Parcours.RELAIS, "pages Nouvelle offre et Empire"));
        targets.add("visite-relais", "carte", 0, relais, explain(colony, Parcours.RELAIS, BuildingAnchors.RELAIS_CARTE));

        // Generic hut windows (MineColonies' own, swapped by BOWindowMixin): bubbles without a zone
        targets.add("visite-caserne", "places", 0, () -> open(colony, "barracks", b -> {
        }), bubble(colony, Parcours.CASERNE, "places de la caserne"));
        targets.add("visite-tour", "tir", 0, () -> open(colony, "guardtower", b -> {
        }), bubble(colony, Parcours.TOUR_DE_GARDE, "tir de la tour"));

        // Académie de combat: its visit, then the recruit (3 légionnaires, 7 / 12 places, 5 000 available for 220)
        final Runnable academy = () -> open(colony, "combatacademy", b -> HutBodies.preview(new GarrisonStatePayload(b.getColony().getID(), 0, 3, 220, 5_000, 4, 7, 12, "")));
        targets.add("visite-academie", "places", 0, academy, explain(colony, Parcours.ACADEMIE, Anchors.GARRISON_PLACES));
        targets.add("visite-academie", "niveau", 0, academy, bubble(colony, Parcours.ACADEMIE, "niveau des recrues"));
        targets.add("recrutement", "prix", 0, academy, new Tuto(UiScenarios.at(colony, Parcours.RECRUTEMENT, false),
          UiScenarios.lit(Anchors.GARRISON_RECRUIT).and(Guides.Shown::explain), "prix dans le bouton (explication)", List.of(), Expect.SPOT, null, false));
        // The action: reached by « Suivant » on the price, no « Suivant » of its own (goal fails on an explanation)
        targets.add("recrutement", "recruter", 0, academy, new Tuto(UiScenarios.at(colony, Parcours.RECRUTEMENT, false),
          UiScenarios.lit(Anchors.GARRISON_RECRUIT).and(s -> !s.explain()), "Recruter un légionnaire (action)", List.of(), Expect.SPOT,
          "achèterait un légionnaire sur le serveur", false));
        // A 2nd player (the colony already recruited): the explanation only, never the action
        targets.add("recrutement", "2e-joueur", 0, academy, new Tuto(UiScenarios.at(colony, Parcours.RECRUTEMENT, true),
          UiScenarios.lit(Anchors.GARRISON_RECRUIT).and(Guides.Shown::explain), "prix (2e joueur, sans action)", List.of(), Expect.SPOT, null, false));
    }

    /** The visit's explanation lighting {@code anchor}, passed with « Suivant ». */
    private static Tuto explain(final IColonyView colony, final String step, final String anchor)
    {
        return new Tuto(UiScenarios.at(colony, step, true), UiScenarios.lit(anchor).and(Guides.Shown::explain), anchor, List.of(), Expect.SPOT, null, false);
    }

    /** The visit's explanation without a zone, on a hut window. */
    private static Tuto bubble(final IColonyView colony, final String step, final String name)
    {
        final Predicate<Guides.Shown> goal = UiScenarios.bubbleOn(HutScreen.class).and(Guides.Shown::explain);
        return new Tuto(UiScenarios.at(colony, step, true), goal, name, List.of(), Expect.BUBBLE, null, false);
    }

    /**
     * Feeds the building's body with fake data, then opens the hut window of the colony's first building of this type.
     */
    private static void open(final IColonyView colony, final String type, final Consumer<IBuildingView> feed)
    {
        for (final IBuildingView building : colony.getBuildings())
        {
            if (type.equals(building.getBuildingType().getRegistryName().getPath()))
            {
                feed.accept(building);
                HutScreen.open(building);
                return;
            }
        }
        throw new IllegalArgumentException("No " + type + " in the colony: build one first");
    }
}
