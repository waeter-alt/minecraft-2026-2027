package fr.kodistan.interregne.client.ecurie;

import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.ecurie.EcranEcurie.Onglet;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The client half of the stables: which window a state from the server opens or refreshes.
 */
public final class EcurieClient
{
    /** What UiShot captures: {@code ecurie} for all of it, {@code ecurie:<name>} for one. */
    public static final List<String> CAPTURES = List.of("cadeau", "galerie", "fiche", "fiche-cadeau", "robe", "tapis", "parure", "nom", "confirme", "confirme-cadeau", "porte", "cabre",
      "arrive", "pauvre", "banque", "banque-confirme", "banque-frais", "banque-soin", "box", "box-vide", "cheval", "repos", "apparence", "renommer", "vendre", "ville-1", "ville-3", "ville-5", "ville-ranger", "refus",
      "charrette", "charrette-trait");

    private EcurieClient()
    {
    }

    public static void receive(final EcurieStatePayload etat)
    {
        final Minecraft mc = Minecraft.getInstance();
        switch (etat.ecran())
        {
            case ACHAT -> mc.setScreen(new AchatScreen(etat));
            case BOX -> mc.setScreen(new BoxScreen(etat));
            case ARRIVEE, MAJ -> {
                if (mc.screen instanceof EcranEcurie ouvert && ouvert.etat.entity() == etat.entity())
                {
                    ouvert.maj(etat);
                }
            }
        }
    }

    public static boolean estEcran(final Screen screen)
    {
        return screen instanceof EcranEcurie;
    }

    // ------------------------------------------------------------------------------------------------ UiShot

    private static EcurieStatePayload.Vue vue(final int i, final Race race, final String robe, final String nom, final String tapis, final String armure, final int lien,
      final int reste, final int duree)
    {
        return new EcurieStatePayload.Vue(new UUID(7, i), race, new Style(robe, tapis, armure, true, armure.equals("gold"), nom), lien, new EcurieStatePayload.Repos(reste, duree), i == 0,
          race == Race.BELGE);
    }

    private static EcurieStatePayload etat(final EcurieStatePayload.Ecran ecran, final boolean cadeau, final int niveau, final boolean ville, final int chevaux, final String refus)
    {
        return etat(ecran, cadeau, niveau, ville, chevaux, refus, 0);
    }

    /** {@code actif}: the rank of the mount. */
    private static EcurieStatePayload etat(final EcurieStatePayload.Ecran ecran, final boolean cadeau, final int niveau, final boolean ville, final int chevaux, final String refus,
      final int actif)
    {
        final List<EcurieStatePayload.Vue> tous = List.of(vue(0, Race.ISLANDAIS, "palomino", "Caramel", "red", "", 46, 0, 600),
          vue(1, Race.ANDALOU, "azabache", "Tempête", "purple", "gold", 100, 0, 600), vue(2, Race.PURSANG, "blood_bay", "Comète", "", "", 12, 396, 600),
          vue(3, Race.BELGE, "flaxen_sorrel", "Tonnerre", "green", "", 63, 0, 600), vue(4, Race.APPALOOSA, "brown", "Noisette", "white", "", 40, 0, 600),
          vue(5, Race.FRISON, "jet_black", "Réglisse", "light_blue", "diamond", 5, 0, 600));
        return new EcurieStatePayload(ecran, -1, new EcurieStatePayload.Contexte(cadeau, niveau, ville, cadeau ? Optional.empty() : Optional.of(BannerPatternLayers.EMPTY), refus),
          chevaux == 0 ? Optional.empty() : Optional.of(tous.get(actif).id()), chevaux > 1 ? Optional.of(tous.get(1).id()) : Optional.empty(), tous.subList(0, chevaux));
    }

    public static void openForUiShot(final String quoi)
    {
        DevOverrides.purse = quoi.contains("cadeau") ? 0L : quoi.equals("pauvre") ? 320L : 6_400L;
        if (quoi.startsWith("banque"))
        {
            // The carried gold falls short: the Imperial Bank completes, or (banque-frais) only its fee is missing
            DevOverrides.purse = quoi.equals("banque-soin") ? 20L : 500L;
            DevOverrides.bank = quoi.equals("banque-frais") ? (long) Race.ANDALOU.prix - 500L : 12_000L;
        }
        final Style tempete = new Style("azabache", "red", "gold", true, true, "Tempête");
        final EcranEcurie ecran = switch (quoi)
        {
            case "cadeau" -> achat(true, "").montrer(AchatScreen.Page.GALERIE, Race.ISLANDAIS, null, Onglet.ROBE);
            case "fiche" -> achat(false, "").montrer(AchatScreen.Page.FICHE, Race.ANDALOU, null, Onglet.ROBE);
            case "fiche-cadeau" -> achat(true, "").montrer(AchatScreen.Page.FICHE, Race.ISLANDAIS, null, Onglet.ROBE);
            case "robe", "tapis", "parure", "nom" ->
              achat(false, "").montrer(AchatScreen.Page.PERSO, Race.ANDALOU, tempete, Onglet.valueOf(quoi.toUpperCase(java.util.Locale.ROOT)));
            case "banque", "banque-frais" -> achat(false, "").montrer(AchatScreen.Page.FICHE, Race.ANDALOU, null, Onglet.ROBE);
            case "banque-soin" -> box(0, false, 3).montrer(BoxScreen.Page.FICHE, 2, Onglet.ROBE);
            case "confirme", "banque-confirme" -> achat(false, "").montrer(AchatScreen.Page.CONFIRME, Race.ANDALOU, tempete, Onglet.ROBE);
            case "confirme-cadeau" ->
              achat(true, "").montrer(AchatScreen.Page.CONFIRME, Race.ISLANDAIS, new Style("palomino", "red", "", true, false, "Caramel"), Onglet.ROBE);
            case "refus" -> achat(false, "Tes box sont pleins.").montrer(AchatScreen.Page.CONFIRME, Race.ANDALOU, tempete, Onglet.ROBE);
            case "porte", "cabre", "arrive" ->
              new AchatScreen(etat(EcurieStatePayload.Ecran.ARRIVEE, false, 0, false, 2, "")).montrer(AchatScreen.Page.ARRIVE, Race.ANDALOU, tempete, Onglet.ROBE);
            case "pauvre" -> achat(false, "").montrer(AchatScreen.Page.FICHE, Race.FRISON, null, Onglet.ROBE);
            case "box" -> box(0, false, 3).montrer(BoxScreen.Page.BOX, 0, Onglet.ROBE);
            case "box-vide" -> new BoxScreen(etat(EcurieStatePayload.Ecran.BOX, false, 0, false, 0, ""));
            case "cheval" -> box(0, false, 3).montrer(BoxScreen.Page.FICHE, 1, Onglet.ROBE);
            case "repos" -> box(0, false, 3).montrer(BoxScreen.Page.FICHE, 2, Onglet.ROBE);
            case "apparence" -> box(0, false, 3).montrer(BoxScreen.Page.STYLE, 1, Onglet.ROBE);
            case "renommer" -> box(0, false, 3).montrer(BoxScreen.Page.STYLE, 0, Onglet.NOM);
            case "vendre" -> box(0, false, 3).montrer(BoxScreen.Page.VENDRE, 1, Onglet.ROBE);
            case "ville-1" -> box(1, true, 3).montrer(BoxScreen.Page.BOX, 0, Onglet.ROBE);
            case "ville-3" -> box(3, true, 4).montrer(BoxScreen.Page.BOX, 0, Onglet.ROBE);
            case "ville-5" -> box(5, true, 6).montrer(BoxScreen.Page.BOX, 0, Onglet.ROBE);
            case "ville-ranger" -> box(3, true, 4).montrer(BoxScreen.Page.FICHE, 0, Onglet.ROBE).dehors();
            // The Islandais is no draft horse: the large cart is locked; the Belge is one and pulls it
            case "charrette" -> box(0, false, 3).montrer(BoxScreen.Page.FICHE, 0, Onglet.ROBE).attelage(EcurieStatePayload.Charrette.CHARRETTE);
            case "charrette-trait" -> new BoxScreen(etat(EcurieStatePayload.Ecran.BOX, false, 3, true, 4, "", 3)).montrer(BoxScreen.Page.FICHE, 3, Onglet.ROBE)
              .attelage(EcurieStatePayload.Charrette.CHARIOT);
            default -> achat(false, "");
        };
        ecran.figer(switch (quoi)
        {
            case "porte" -> 0.9F;
            case "cabre" -> 2.75F;
            case "arrive" -> 4.2F;
            default -> 1.5F;
        });
        Minecraft.getInstance().setScreen(ecran);
    }

    private static AchatScreen achat(final boolean cadeau, final String refus)
    {
        return new AchatScreen(etat(EcurieStatePayload.Ecran.ACHAT, cadeau, 0, false, cadeau ? 0 : 2, refus));
    }

    private static BoxScreen box(final int niveau, final boolean ville, final int chevaux)
    {
        return new BoxScreen(etat(EcurieStatePayload.Ecran.BOX, false, niveau, ville, chevaux, ""));
    }
}
