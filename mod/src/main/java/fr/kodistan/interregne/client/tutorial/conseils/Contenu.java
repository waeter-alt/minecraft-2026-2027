package fr.kodistan.interregne.client.tutorial.conseils;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import fr.kodistan.interregne.client.hut.ArtisanRecipesScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.hut.membres.MembresScreen;
import fr.kodistan.interregne.client.walls.WallPlannerScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.GesteHud;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.network.OpenComptoirPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * Registers every tip with the engine ({@link Conseils#enregistrer}) and reads, for each screen, the facts its pure
 * provider needs ({@link Acte1}, {@link Batiments}, {@link Premieres}). The order counts: the course's tips first, then the
 * first openings.
 */
public final class Contenu
{

    private Contenu()
    {
    }

    public static void enregistrer()
    {
        Conseils.enregistrer(StyleScreen.class, (screen, ctx) -> Acte1.style(ctx.avecFaits(style(screen))));
        Conseils.enregistrer(CatalogueScreen.class, (screen, ctx) -> {
            final Contexte affiche = affiche(ctx);
            return Acte1.catalogue(affiche.avecFaits(catalogue(affiche)));
        });
        Conseils.enregistrer(BuildModeScreen.class, (screen, ctx) -> Acte1.construction(ctx.avecFaits(construction(screen))));
        Conseils.enregistrer(NomVilleScreen.class, (screen, ctx) -> Acte1.nom(ctx.avecFaits(nom(screen))));
        Conseils.enregistrer(ColonyHubScreen.class, (screen, ctx) -> Batiments.hub(ctx.avecFaits(hub(screen))));
        // Before the building's own tips: it only speaks in the Relais, while its road or a trade is followed
        Conseils.enregistrer(HutScreen.class, (screen, ctx) -> Acte1.relais(defiles(affiche(ctx))));
        Conseils.enregistrer(HutScreen.class, (screen, ctx) -> Batiments.hutte(affiche(ctx).avecFaits(hutte(screen))));
        Conseils.enregistrer(ArtisanRecipesScreen.class, (screen, ctx) -> Acte1.cuisine(defiles(ctx)));
        Conseils.enregistrer(MembresScreen.class, (screen, ctx) -> Batiments.membres(ctx.avecFait("envoyee", invitationPartie() ? "oui" : "non")));
        Conseils.enregistrer(WallPlannerScreen.class, (screen, ctx) -> Acte1.muraille(ctx.avecFait("etape", ((WallPlannerScreen) screen).etapeTuto())));
        // The binôme's bubble: « Je joue seul » is the tutorial's own move (block B, T1), « Inviter » the page's own button
        Conseils.action(Batiments.ACTION_SEUL, screen -> ClientTutorial.seul());
        Conseils.action(Batiments.ACTION_INVITER, screen -> {
            final fr.kodistan.interregne.client.tutorial.Anchors.Rect r = fr.kodistan.interregne.client.tutorial.Anchors.get(
              fr.kodistan.interregne.client.tutorial.Anchors.MEMBERS_INVITE);
            if (r != null)
            {
                screen.mouseClicked(r.x() + r.width() / 2.0, r.y() + r.height() / 2.0, 0);
            }
        });
        // The page leaves out « Vous partagez tout » while the bubble shows, as the mock-up does
        MembresScreen.bulleTuto = () -> {
            final fr.kodistan.interregne.client.tutorial.Conseil c = Conseils.dernier(Minecraft.getInstance().screen);
            return c != null && Batiments.ID_INVITER.equals(c.id());
        };
    }

    /** The context with the task the card writes, which may stand for the followed one ({@link Cartes#tacheAffichee}). */
    private static Contexte affiche(final Contexte ctx)
    {
        return new Contexte(ctx.etat(), ctx.suivi(), GesteHud.tache(), ctx.ancres(), ctx.faits(), ctx.cale(), ctx.ville(), ctx.vus());
    }

    /** The targets scrolled out of their area count too: the tip then points at the edge they hide behind. */
    private static Contexte defiles(final Contexte ctx)
    {
        return ctx.avecAncres(Anchors.all().keySet());
    }

    // --- Facts ---

    private static Map<String, String> style(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        faits.put("premier", read(screen, StyleScreen.class, "apres") != null ? "oui" : "non");
        faits.put("image", read(screen, StyleScreen.class, "selected") != null ? "oui" : "non");
        return faits;
    }

    private static Map<String, String> catalogue(final Contexte ctx)
    {
        final Map<String, String> faits = new HashMap<>();
        final String shown = Signals.current(Signals.CATALOGUE_CATEGORY);
        faits.put("categorie", shown == null ? "" : shown);
        final String selection = Signals.current(Signals.CATALOGUE_SELECT);
        faits.put("selection", selection == null ? "" : selection);
        final String type = !ctx.ville() || ctx.suivi() != null && ctx.suivi().id().equals(fr.kodistan.interregne.tutorial.Parcours.FONDER) ? "townhall"
          : ctx.tache() == null ? null : ctx.tache().cle();
        if (type != null && BuildingUnlocks.known(type))
        {
            final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(type));
            faits.put("categorieCible", need.name());
            faits.put("nomCategorie", need.label());
            faits.put("nomCible", CatalogueIndex.buildingName(type, type));
        }
        String ouvrir = fr.kodistan.interregne.client.tutorial.ClientTutorial.aOuvrir();
        // « diriger » teaches the right click; once stuck the card offers the wand too, so the catalogue frames the town hall's « Ouvrir »
        if (ouvrir == null && ctx.ville() && ctx.cale() && ctx.suit(fr.kodistan.interregne.tutorial.Parcours.DIRIGER))
        {
            ouvrir = "townhall";
        }
        if (ouvrir != null)
        {
            faits.put("ouvrirCible", ouvrir);
            if (BuildingUnlocks.known(ouvrir))
            {
                final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(ouvrir));
                faits.put("categorieOuvrir", need.name());
                faits.put("nomCible", CatalogueIndex.buildingName(ouvrir, ouvrir));
                faits.put("nomCategorie", need.label());
            }
        }
        return faits;
    }

    private static Map<String, String> construction(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        faits.put("pose", BuildMode.placed() ? "oui" : "non");
        faits.put("refuse", BuildMode.refuse() ? "oui" : "non");
        faits.put("regarde", BuildMode.regarde() ? "oui" : "non");
        final Object building = read(screen, BuildModeScreen.class, "building");
        final String type = building instanceof String s ? s : "";
        faits.put("batiment", type);
        if (ClientTutorial.colony() != null)
        {
            faits.put("maisons", String.valueOf(ClientTutorial.placed("residence")));
        }
        // Only when the reason shown IS the edge: « Touche : Mine à couronnes » on the sheet, the bubble spoke of the edge (naif-3, 129)
        if (type.equals("barracks") && BuildMode.caserneDeborde())
        {
            faits.put("caserneDeborde", "oui");
        }
        if (BuildMode.forTerra())
        {
            faits.put("terra", "oui");
        }
        faits.put("ici", String.join(",", faitesIci(screen)));
        return faits;
    }

    /** The screen the actions are watched on, and those already done when it opened. */
    private static java.lang.ref.WeakReference<Screen> ecranSuivi = new java.lang.ref.WeakReference<>(null);
    private static java.util.Set<String> actionsAvant = java.util.Set.of();

    /**
     * The tutorial's actions done since this screen opened: a mode that stays open after its step says so once, and only
     * in the very screen where it was done (« Chemin posé. » was false on a later visit).
     */
    private static java.util.Set<String> faitesIci(final Screen screen)
    {
        final java.util.Set<String> actions = ClientTutorial.etat().actions();
        if (ecranSuivi.get() != screen)
        {
            ecranSuivi = new java.lang.ref.WeakReference<>(screen);
            actionsAvant = java.util.Set.copyOf(actions);
        }
        final java.util.Set<String> faites = new java.util.TreeSet<>(actions);
        faites.removeAll(actionsAvant);
        return faites;
    }

    /** Whether the town has an invitation waiting for its answer (the Membres page then shows « Envoyée »). */
    private static boolean invitationPartie()
    {
        final fr.kodistan.interregne.network.MembresEtatPayload etat = fr.kodistan.interregne.client.hut.membres.ClientMembres.etat();
        return etat != null && !etat.sorties().isEmpty();
    }

    private static Map<String, String> nom(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        final Object champ = read(screen, NomVilleScreen.class, "champ");
        faits.put("vide", champ instanceof EditBox box && box.getValue().isBlank() ? "oui" : "non");
        faits.put("refus", champ == null ? "oui" : "non");
        return faits;
    }

    private static Map<String, String> hub(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        faits.put("finIci", fr.kodistan.interregne.client.tutorial.CarteHud.finIci(screen) ? "oui" : "non");
        final IBuildingView hall = ClientTutorial.building("townhall");
        faits.put("chantier", hall != null && hall.isBuilding() ? "oui" : "non");
        faits.put("peutAmeliorer", fr.kodistan.interregne.client.tutorial.CarteHud.peutAmeliorer() ? "oui" : "non");
        if (ClientTutorial.phaseRivale() != fr.kodistan.interregne.network.RivaleSyncPayload.AUCUNE)
        {
            faits.putAll(ClientTutorial.faitsRivale());
        }
        faits.put("page", screen instanceof fr.kodistan.interregne.client.hut.ColonyHubScreen hubScreen ? hubScreen.pageName() : "");
        return faits;
    }

    private static Map<String, String> hutte(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        final String type = ClientTutorial.hutType(screen);
        faits.put("hutte", type == null ? "" : type);
        final IBuildingView view = (IBuildingView) read(screen, HutScreen.class, "building");
        if (view != null)
        {
            faits.put("niveau", String.valueOf(view.getBuildingLevel()));
            faits.put("achetable", fr.kodistan.interregne.client.hut.Ameliorable.maintenant(view) ? "oui" : "non");
            faits.put("loin", dedans(view) ? "non" : "oui");
        }
        if ("depot_regional".equals(type) && depot() instanceof OpenComptoirPayload depot)
        {
            final boolean caisses = depot.stock() > 0 || java.util.Arrays.stream(depot.spoils()).anyMatch(n -> n > 0);
            faits.put("recoltable", caisses && depot.warehouse() == OpenComptoirPayload.WAREHOUSE_READY && depot.room() > 0 ? "oui" : "non");
        }
        return faits;
    }

    /**
     * Whether the player stands inside the building (its corners grown by 1), as the warehouse's register asks
     * ({@code Terminal}: « Il faut être dans l'entrepôt ») before it hands anything out.
     */
    private static boolean dedans(final IBuildingView view)
    {
        return HutScreen.registreAPortee(view);
    }

    // --- Reflection on private fields of screens kept as they are ---

    private static final Map<String, Field> FIELDS = new HashMap<>();

    /** The reserve the Dépôt's window shows, or null before the server's answer. */
    @Nullable
    private static Object depot()
    {
        try
        {
            final Field field = Class.forName("fr.kodistan.interregne.client.hut.DepotBody").getDeclaredField("state");
            field.setAccessible(true);
            return field.get(null);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    @Nullable
    private static Object read(final Screen screen, final Class<?> owner, final String name)
    {
        if (!owner.isInstance(screen))
        {
            return null;
        }
        final String key = owner.getName() + "#" + name;
        Field field = FIELDS.get(key);
        if (field == null && !FIELDS.containsKey(key))
        {
            try
            {
                field = owner.getDeclaredField(name);
                field.setAccessible(true);
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : champ {} illisible", key, e);
                field = null;
            }
            FIELDS.put(key, field);
        }
        if (field == null)
        {
            return null;
        }
        try
        {
            return field.get(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }
}
