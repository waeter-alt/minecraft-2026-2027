package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.garrison.Caserne;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;
import java.util.function.Predicate;

/**
 * The own walks ({@code batiment:<type>}) of the course's other buildings: one or a few bubbles each, after the common
 * visit of a hut window. Every sentence cites, in a comment, the class that makes it true.
 * <p>
 * <b>Whose window.</b> The bank and the Relais commercial have a body of ours ({@code BankBody}, {@code RelaisBody}): their
 * bubbles light its zones ({@link BuildingAnchors}). Every other window here is MineColonies' own swapped for our generic
 * hut window by {@code BOWindowMixin} (the barracks' {@code WindowBarracksBuilding}, the others' default
 * {@code WindowHutWorkerModulePlaceholder}, {@code WindowHutMinPlaceholder} or {@code WindowHutLiving}): no zone of its
 * own, so its bubbles light the hut window's middle column ({@link Anchors#HUT_BODY}: the garrison, the inhabitants, the
 * production…) or its pages ({@link Anchors#HUT_NAV}), which {@code HutScreen} marks on every hut window. A bubble never
 * stands alone on these windows (default n° 2 of the fiche: the buildings it names get a lit zone).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BuildingWalks
{
    private BuildingWalks()
    {
    }

    private static Predicate<Screen> window(final String type)
    {
        return Guides.windowOf(type);
    }

    static List<GuideStep> banque(final Walks.Context context)
    {
        final Predicate<Screen> window = window("banque_regionale");
        return List.of(
          // BankBody: hero « TRÉSOR DE LA COLONIE » balance / capacity, « Le trésor est plein : améliore la banque »;
          // InstantBuilder and Garrison.buy pay with TreasuryPayment, the colony's treasury first
          GuideStep.explain(window, BuildingAnchors.BANQUE_TRESOR,
            "Le trésor de ta colonie, jusqu'au plafond de la Banque. Les chantiers et les recrues se paient d'abord avec lui."),
          // BankBody: « Verser mes … au trésor » (members), « Retirer » reserved to the owner and the officers (MANAGERS)
          GuideStep.explain(window, BuildingAnchors.BANQUE_VERSER,
            "Verse ici les couronnes que tu portes. Retirer est réservé au propriétaire et aux officiers de la colonie."));
    }

    static List<GuideStep> relais(final Walks.Context context)
    {
        final Predicate<Screen> window = window("relais_commercial");
        return List.of(
          // RelaisBody.contracts: hero « CONTRATS EN COURS » n / capacity, « Chaque niveau du Relais ouvre deux contrats de plus. »;
          // RelaisBody.form: the buyers are allies linked by a road
          GuideStep.explain(window, BuildingAnchors.RELAIS_CONTRATS,
            "Tes contrats : des caisses vendues ou achetées à une colonie alliée reliée par une route. Chaque niveau du Relais en ouvre deux de plus."),
          // RelaisBody.tabs: « Nouvelle offre » (RelaisBody.form) and « Empire » (RelaisBody.empire: caravans to a Marché impérial)
          GuideStep.explain(window, Anchors.HUT_NAV,
            "Dans les pages à gauche : Nouvelle offre propose des caisses à un allié, Empire les vend à l'Empire par une route jusqu'à un Marché impérial."),
          // RelaisBody.contracts: « Carte du royaume », hint « Voir les routes et les caravanes en route (touche M) »
          GuideStep.explain(window, BuildingAnchors.RELAIS_CARTE, "La carte du royaume montre les routes et les caravanes en route. Touche M."));
    }

    static List<GuideStep> caserne(final Walks.Context context)
    {
        final Predicate<Screen> window = window(Caserne.ID);
        return List.of(
          // Caserne: one building with its four towers, PLACES_PAR_NIVEAU guard places per level; Tourelle.BATIMENTS and
          // Tourelle.ennemi: it shoots hostile monsters and the troops (and players) of an assault on its colony
          GuideStep.explain(window, Anchors.HUT_BODY, "La caserne loge tes gardes : " + Caserne.PLACES_PAR_NIVEAU
            + " places par niveau. Ses quatre tours tirent seules sur les monstres et sur les troupes qui attaquent ta colonie."),
          // Garrison.buy: légionnaires are bought at the combat academy (Garrison.hut)
          GuideStep.explain(window, Anchors.HUT_BODY, "Les gardes ne se recrutent pas ici : on les achète à l'Académie de combat."));
    }

    static List<GuideStep> tour(final Walks.Context context)
    {
        // Tourelle.BATIMENTS and Tourelle.ennemi (never a citizen, never a player of the colony); Garrison.cap counts the
        // tower's guard places, Garrison.buy: « construisez une tour de garde » when the garrison is full
        return List.of(GuideStep.explain(window("guardtower"), Anchors.HUT_BODY,
          "La tour de garde tire seule sur les monstres et sur les troupes qui attaquent ta colonie, jamais sur tes citoyens. Elle ajoute des places à ta garnison."));
    }

    static List<GuideStep> taverne(final Walks.Context context)
    {
        // MineColonies' TavernBuildingModule.spawnVisitor; the visitor's dialogue is kept for recruiting (BOWindowMixin,
        // WindowInteraction) and MineColonies' RecruitmentInteraction asks its price
        return List.of(GuideStep.explain(window("tavern"), Anchors.HUT_BODY,
          "La taverne attire des visiteurs. Parle à l'un d'eux : il peut rejoindre ta colonie, contre ce qu'il demande."));
    }

    static List<GuideStep> residence(final Walks.Context context)
    {
        // MineColonies' residence (LivingBuildingView, WindowHutLiving): its inhabitants, more with each level
        return List.of(GuideStep.explain(window("residence"), Anchors.HUT_BODY, "Une habitation loge tes citoyens. L'améliorer en loge davantage."));
    }

    static List<GuideStep> restaurant(final Walks.Context context)
    {
        // Kitchen: raw food cooked on the spot, no fuel, no recipe; Hunger: hungry citizens work at a reduced pace
        return List.of(GuideStep.explain(window("cook"), Anchors.HUT_BODY,
          "Le restaurant cuit les vivres de ses rayons, sans combustible ni recette, pour nourrir tes citoyens. Un citoyen affamé travaille plus lentement."));
    }

    static List<GuideStep> ferme(final Walks.Context context)
    {
        // Farms: one crop, picked right before each construction and upgrade; HutProduction: once built and staffed, it
        // yields by level
        return List.of(GuideStep.explain(window("farmer"), Anchors.HUT_BODY,
          "Une ferme produit une seule culture, choisie avant chaque construction ou amélioration. Elle produit selon son niveau, dès que son fermier est là."));
    }

    static List<GuideStep> bucheron(final Walks.Context context)
    {
        // Forest: saplings or trees kept around the hut after each construction or upgrade, saplings growing faster with its level
        return List.of(GuideStep.explain(window("lumberjack"), Anchors.HUT_BODY,
          "Le bûcheron a toujours de quoi couper : des arbres sont replantés autour de sa hutte, et poussent plus vite avec son niveau."));
    }

    static List<GuideStep> poulailler(final Walks.Context context)
    {
        // Pens: the herd is scenery, its goods come from HutProduction (by level, once built and staffed)
        return List.of(GuideStep.explain(window("chickenherder"), Anchors.HUT_BODY,
          "Le poulailler produit selon son niveau, dès que son éleveur est là. Les poules autour sont un décor."));
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.batiment("banque_regionale"), BuildingWalks::banque);
        Walks.register(Walks.batiment("relais_commercial"), BuildingWalks::relais);
        Walks.register(Walks.batiment(Caserne.ID), BuildingWalks::caserne);
        Walks.register(Walks.batiment("guardtower"), BuildingWalks::tour);
        Walks.register(Walks.batiment("tavern"), BuildingWalks::taverne);
        Walks.register(Walks.batiment("residence"), BuildingWalks::residence);
        Walks.register(Walks.batiment("cook"), BuildingWalks::restaurant);
        Walks.register(Walks.batiment("farmer"), BuildingWalks::ferme);
        Walks.register(Walks.batiment("lumberjack"), BuildingWalks::bucheron);
        Walks.register(Walks.batiment("chickenherder"), BuildingWalks::poulailler);
    }
}
