package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The town hall's hub (conception tutoriel-1b, 2.12, Duncan's points 5, 13 and 14): its real visit ({@link Walks#HUB}),
 * and the action on « Améliorer » of step « hôtel de ville niveau 2 » ({@link Walks#HUB_AMELIORER}). Every sentence
 * cites the class that makes it true.
 * <p>
 * The overview's anchors (banner, next level, « Améliorer ») only exist on the « Vue d'ensemble » page: both walks start
 * with the action of opening it, done as soon as that page is drawn (skipped when the hub opens on it). An explanation
 * lets only « Suivant » through, so the page stays put during the visit.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HubWalk
{
    private static final Predicate<Screen> HUB = s -> s instanceof ColonyHubScreen;

    private HubWalk()
    {
    }

    /**
     * Opens the « Vue d'ensemble » page: done while it is drawn (its next-level block is marked on every state of the town
     * hall: offer, site or maximum).
     */
    private static GuideStep overview()
    {
        return GuideStep.action(HUB, Anchors.hubPage(ColonyHubScreen.Page.OVERVIEW.name()), "Ouvre la Vue d'ensemble.",
          () -> Anchors.present(Anchors.HUB_UPGRADE));
    }

    static List<GuideStep> visit(final Walks.Context context)
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(overview());
        // ParchmentScreen.walletHint: carried + Banque impériale + trésor régional; InstantBuilder / TreasuryPayment.pay: the
        // colony's treasury pays first, the coins carried make up the rest
        steps.add(GuideStep.explain(HUB, Anchors.HUB_TREASURY,
          "Ton or : ce que tu portes, ton compte à la Banque impériale et le trésor de ta colonie. Un chantier se paie d'abord avec le trésor, puis avec ce que tu portes."));
        // TownHallCap.refusal: no building above the town hall's level; BuildingUnlocks: types unlocked by its level
        steps.add(GuideStep.explain(HUB, Anchors.HUB_LEVEL,
          "Le niveau de ton hôtel de ville. Aucun bâtiment ne le dépasse, et le monter débloque d'autres bâtiments dans le catalogue."));
        // HubOverviewPage.renderOverview: banner, the town hall's next level, the colony's tiles
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.OVERVIEW),
          "Vue d'ensemble : l'état de ta colonie en un coup d'œil, et le passage de l'hôtel de ville au niveau suivant."));
        // HubBuildingsPage: every building and its state, a click opens its window (HutScreen.openWith)
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.BUILDINGS),
          "Bâtiments : tous les bâtiments de ta colonie et leur état. Un clic sur l'un d'eux ouvre sa fenêtre."));
        // HubCitizensPage: name, job, chips of what troubles each one; a click opens the sheet
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.CITIZENS),
          "Citoyens : chaque habitant, son métier et ce qui ne va pas pour lui. Un clic ouvre sa fiche."));
        // HubIntendancePage: DOLÉANCES (sick, hungry), FOURNITURES DES TRAVAILLEURS, paid from the treasury then the purse;
        // its first line, word for word
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.INTENDANCE),
          "Intendance : soigner tes malades, nourrir tes affamés et livrer ce qui manque à tes travailleurs, contre de l'or. Construire le bon bâtiment revient toujours moins cher."));
        // HubWallsPage: trace the enclosure, raise its level; locked below BuildingUnlocks.WALLS_LEVEL
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.WALLS),
          "Murailles : tracer l'enceinte de ta colonie, puis la monter de niveau. Elles se débloquent au niveau " + BuildingUnlocks.WALLS_LEVEL
            + " de l'hôtel de ville."));
        // HubDiplomacyPage: every other colony of the server, propose or break an alliance, war
        steps.add(GuideStep.explain(HUB, page(ColonyHubScreen.Page.DIPLOMACY),
          "Diplomatie : les autres colonies du serveur et ton lien avec chacune, alliance ou guerre."));
        // ColonyHubScreen.tools: Carte, Statistiques, Réglages, Permissions, Apparence, Tutoriel
        steps.add(GuideStep.explain(HUB, Anchors.HUB_TOOLS,
          "Les outils : carte, statistiques, réglages, permissions, apparence, et Tutoriel pour revoir ton avancement."));
        // HubOverviewPage.renderOverview: À régler (blocked or unbuilt buildings), À surveiller (grievances) or Tout va bien;
        // the first two open the page concerned
        steps.add(GuideStep.explain(HUB, Anchors.HUB_SETTLE,
          "Ce bandeau dit ce qui demande ton attention : bâtiment bloqué ou à construire, doléances. Un clic dessus ouvre la page concernée."));
        // HubOverviewPage.renderSeat: DÉBLOQUE and PRIX (Couronnes, crates); the site's bar while one runs
        steps.add(GuideStep.explain(HUB, Anchors.HUB_UPGRADE,
          "Le niveau suivant de l'hôtel de ville : ce qu'il débloque et son prix. Pendant un chantier, son avancement."));
        // UpgradeOffer.action: « Améliorer (durée) », or what is missing when it cannot be bought (grey)
        steps.add(upgradeButton());
        return steps;
    }

    /**
     * « Améliorer » when it is drawn; the next-level block otherwise (a site running, the town hall at its maximum), so the
     * bubble always has its zone.
     */
    private static GuideStep upgradeButton()
    {
        final String anchor = Anchors.present(Anchors.HUB_UPGRADE_BUTTON) ? Anchors.HUB_UPGRADE_BUTTON : Anchors.HUB_UPGRADE;
        return GuideStep.explain(HUB, anchor, "Améliorer lance le chantier du niveau suivant. Grisé, le bouton dit ce qui manque.");
    }

    /**
     * Step « hôtel de ville niveau 2 » (Duncan's points 13 and 14): the overview, then the click on « Améliorer », validated by
     * the server (the site started, then level 2).
     */
    static List<GuideStep> upgrade(final Walks.Context context)
    {
        // UpgradeOffer.buy: BuildRequestMessage, then the hub closes (HubOverviewPage.renderSeat)
        return List.of(overview(), GuideStep.action(HUB, Anchors.HUB_UPGRADE_BUTTON,
          "Clique sur Améliorer : le chantier du niveau 2 de l'hôtel de ville commence.", () -> false));
    }

    private static String page(final ColonyHubScreen.Page page)
    {
        return Anchors.hubPage(page.name());
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.HUB, HubWalk::visit);
        Walks.register(Walks.HUB_AMELIORER, HubWalk::upgrade);
    }
}
