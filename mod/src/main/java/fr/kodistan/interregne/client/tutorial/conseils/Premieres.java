package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Conseil;
import fr.kodistan.interregne.client.tutorial.Contexte;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The first openings (conception tuto-refonte 4, « Plus tard, à la première ouverture »): ONE bubble per screen, once per
 * player, never a series. Each sentence was checked in the game's code (sources in the comments). Pure.
 */
public final class Premieres
{
    public static final String CATALOGUE    = "premiere.catalogue";
    public static final String CONSTRUCTION = "premiere.construction";
    public static final String HUTTE        = "premiere.hutte";
    public static final String ARBRE        = "premiere.arbre";
    public static final String HDV          = "premiere.hdv";
    public static final String BOUTIQUE     = "premiere.boutique";
    public static final String MURAILLES    = "premiere.murailles";

    /**
     * Building type → its first-opening bubble: anchor (null for none) and sentence.
     */
    record Texte(@Nullable String ancre, String texte)
    {
    }

    static final Map<String, Texte> BATIMENTS = Map.of(
      // BankBody « TRÉSOR » card; InstantBuilder pays a site from the regional treasury first
      "banque_regionale", new Texte(Anchors.BANQUE_TRESOR, "Le trésor de ta ville : il paie tes chantiers."),
      // Caserne: 8 places per level, its towers shoot; GarrisonBody: guards are bought at the Académie
      "barracks", new Texte(Anchors.HUT_BODY, "Ta caserne loge tes gardes. On les recrute à l'académie."),
      // Tower: turret, places in the garrison
      "guardtower", new Texte(Anchors.HUT_BODY, "La tour tire seule et ajoute des places de gardes."),
      // GarrisonBody « Recruter un légionnaire », price in the button
      "combatacademy", new Texte(Anchors.GARRISON_RECRUIT, "Ici, tu recrutes des légionnaires contre des Couronnes."),
      // MineColonies tavern: visitors recruitable for what they ask
      "tavern", new Texte(null, "Des visiteurs s'arrêtent ici. Parle-leur : ils peuvent rejoindre ta ville."),
      // RelaisBody: crate contracts with allies linked by a road
      "relais_commercial", new Texte(Anchors.RELAIS_CONTRATS, "Échange des caisses avec tes alliés, reliés par une route."));

    private Premieres()
    {
    }

    /**
     * The first-opening bubble of a building window, or null. Any other built building: « Améliore ce bâtiment ici. » on its
     * right column (HutScreen's « Passer au niveau n »), once, and only when that button can be pressed now (T7).
     */
    @Nullable
    public static Conseil batiment(final Contexte ctx, final String type)
    {
        final String id = "premiere." + type;
        final Texte texte = BATIMENTS.get(type);
        if (texte != null)
        {
            if (ctx.vu(id) || texte.ancre() != null && !ctx.visible(texte.ancre()))
            {
                return null;
            }
            return Conseil.premiere(id, texte.ancre(), texte.texte());
        }
        if (ctx.vu(HUTTE) || !ctx.visible(Anchors.HUT_LEVEL) || type.equals("warehouse") || type.equals("townhall") || ctx.nombre("niveau") < 1
            || !ctx.oui("achetable"))
        {
            return null;
        }
        return Conseil.premiere(HUTTE, Anchors.HUT_LEVEL, "Améliore ce bâtiment ici.");
    }

    /**
     * The bubbles of screens recognised by what they mark (skill tree, auction house, shops), or by their name.
     */
    @Nullable
    public static Conseil ecran(final Contexte ctx)
    {
        // SkillsTreeProbe marks the points; Puffish Skills gives points per level, the XP comes from the creatures beaten and
        // from the town's progress (rpg/xp/XpColonie: buildings, roads, sieges won)
        if (ctx.visible(Anchors.SKILLS_POINTS) && !ctx.vu(ARBRE))
        {
            return Conseil.premiere(ARBRE, Anchors.SKILLS_POINTS, "Tes points à dépenser : un niveau en rapporte. L'XP vient des créatures battues et des progrès de ta ville.");
        }
        // ServiceScreen / ShopScreen: the price is in the button, green when the purse is enough
        if (ctx.visible(Anchors.HDV_BUY) && !ctx.vu(HDV))
        {
            return Conseil.premiere(HDV, Anchors.HDV_BUY, "Choisis un article : son prix est dans le bouton d'achat, vert si ta bourse suffit.");
        }
        if (ctx.visible(Anchors.SHOP_BUY) && !ctx.vu(BOUTIQUE))
        {
            return Conseil.premiere(BOUTIQUE, Anchors.SHOP_BUY, "Choisis un article : son prix est dans le bouton d'achat, vert si ta bourse suffit.");
        }
        // The walls' category: « tracez-la vue du ciel, en deux clics »
        if (ctx.oui("murailles") && !ctx.vu(MURAILLES))
        {
            return Conseil.premiere(MURAILLES, null, "Trace ton enceinte vue du ciel, en deux clics.");
        }
        return null;
    }
}
