package fr.kodistan.interregne.client.dev.tuto;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.walk.Walks;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * UiShot {@code tuto} targets of task E2 (chantier tutoriel-1b): town hall hub, common hut screen, warehouse. Only E2 writes here.
 * <ul>
 * <li>{@code tuto:hub:<bulle>}: the hub's visit of step « hub », one target per bubble (treasury, level, each page, tools,
 * banner, next level, « Améliorer »), and {@code tuto:hub:ameliorer}, the action of step « hôtel de ville niveau 2 » (not
 * clicked: it would start the site on the server);</li>
 * <li>{@code tuto:entrepot:<bulle>}: the warehouse's visit of step « entrepot », with the common visit of a hut window
 * first (pages, body, level, repair, tools), then the racks, the search, « Tout ranger » and the starting stock.</li>
 * </ul>
 * The town hall's « Améliorer » only shows when the test world's town hall is below its maximum and has no site running.
 */
public final class HubShots
{
    private static final String NO_UPGRADE = "lancerait le chantier de l'hôtel de ville côté serveur";

    private HubShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        final IColonyView colony = targets.colony();
        final Runnable hub = () -> ColonyHubScreen.openDev(colony.getTownHall(), "overview", 0);
        final Supplier<TutorialSyncPayload> atHub = UiScenarios.at(colony, Parcours.HUB, false);

        hubBubble(targets, hub, atHub, "tresor", Anchors.HUB_TREASURY, "or de l'en-tête");
        hubBubble(targets, hub, atHub, "niveau", Anchors.HUB_LEVEL, "niveau de l'hôtel de ville");
        for (final ColonyHubScreen.Page page : ColonyHubScreen.Page.values())
        {
            hubBubble(targets, hub, atHub, "page-" + page.name().toLowerCase(java.util.Locale.ROOT), Anchors.hubPage(page.name()), "page " + page.name());
        }
        hubBubble(targets, hub, atHub, "outils", Anchors.HUB_TOOLS, "outils");
        hubBubble(targets, hub, atHub, "aregler", Anchors.HUB_SETTLE, "bandeau À régler");
        hubBubble(targets, hub, atHub, "amelioration", Anchors.HUB_UPGRADE, "niveau suivant");
        hubBubble(targets, hub, atHub, "visite-ameliorer", Anchors.HUB_UPGRADE_BUTTON, "Améliorer (explication)");
        // Step 14: the action on « Améliorer », lit and pointed at (Duncan's point 13), never covered (point 14)
        targets.add("hub", "ameliorer", 0, hub, new UiScenarios.Tuto(UiScenarios.at(colony, Parcours.HOTEL_DE_VILLE_2, false),
          UiScenarios.lit(Anchors.HUB_UPGRADE_BUTTON), "Améliorer (action)", List.of(), UiScenarios.Expect.SPOT, NO_UPGRADE, false));

        // The warehouse: the common hut visit is not seen yet, nor the warehouse's own
        final Runnable warehouse = () -> {
            final IBuildingView view = firstOf(colony, "warehouse");
            if (view != null)
            {
                HutScreen.open(view);
            }
        };
        final Supplier<TutorialSyncPayload> atWarehouse = unseen(UiScenarios.at(colony, Parcours.ENTREPOT, true), FirstOpen.HUTTE, FirstOpen.ENTREPOT);
        final String[] hut = {"pages", "corps", "niveau", "reparer", "outils"};
        for (int i = 0; i < hut.length; i++)
        {
            warehouseBubble(targets, warehouse, atWarehouse, hut[i], part(Walks.HUTTE, i), "hutte " + hut[i]);
        }
        final String own = Walks.batiment("warehouse");
        warehouseBubble(targets, warehouse, atWarehouse, "liste", part(own, 0), "rayons");
        warehouseBubble(targets, warehouse, atWarehouse, "recherche", s -> own.equals(s.segment()) && Anchors.WAREHOUSE_SEARCH.equals(s.anchor()), "recherche");
        warehouseBubble(targets, warehouse, atWarehouse, "ranger", s -> own.equals(s.segment()) && Anchors.WAREHOUSE_STORE.equals(s.anchor()), "Tout ranger");
        warehouseBubble(targets, warehouse, atWarehouse, "dotation", s -> own.equals(s.segment()) && s.local() > 0 && Anchors.WAREHOUSE_LIST.equals(s.anchor()),
          "dotation");
    }

    private static void hubBubble(final UiScenarios.TutoTargets targets, final Runnable hub, final Supplier<TutorialSyncPayload> state, final String step,
      final String anchor, final String name)
    {
        targets.add("hub", step, 0, hub, UiScenarios.tutoSpec(state, s -> Walks.HUB.equals(s.segment()) && anchor.equals(s.anchor()), name));
    }

    private static void warehouseBubble(final UiScenarios.TutoTargets targets, final Runnable open, final Supplier<TutorialSyncPayload> state, final String step,
      final Predicate<Guides.Shown> goal, final String name)
    {
        targets.add("entrepot", step, 10, open, UiScenarios.tutoSpec(state, goal, name));
    }

    private static Predicate<Guides.Shown> part(final String segment, final int local)
    {
        return s -> segment.equals(s.segment()) && s.local() == local;
    }

    /**
     * The same state, these first-open walks not seen yet.
     */
    private static Supplier<TutorialSyncPayload> unseen(final Supplier<TutorialSyncPayload> state, final String... ids)
    {
        return () -> {
            final TutorialSyncPayload p = state.get();
            final Set<String> vus = new HashSet<>(p.vus());
            for (final String id : ids)
            {
                vus.remove(id);
            }
            return new TutorialSyncPayload(p.colonyKey(), p.actif(), p.passe(), p.objectifs(), p.visites(), vus, p.accelerated(), p.caisses());
        };
    }

    private static IBuildingView firstOf(final IColonyView colony, final String type)
    {
        for (final IBuildingView building : colony.getBuildings())
        {
            if (building.getBuildingType() != null && type.equals(building.getBuildingType().getRegistryName().getPath()))
            {
                return building;
            }
        }
        return null;
    }
}
