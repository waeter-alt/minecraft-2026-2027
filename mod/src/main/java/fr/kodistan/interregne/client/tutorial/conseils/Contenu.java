package fr.kodistan.interregne.client.tutorial.conseils;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.catalogue.StyleScreen;
import fr.kodistan.interregne.client.colony.NomVilleScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Conseils;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildingUnlocks;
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
        Conseils.enregistrer(CatalogueScreen.class, (screen, ctx) -> Acte1.catalogue(ctx.avecFaits(catalogue(ctx))));
        Conseils.enregistrer(BuildModeScreen.class, (screen, ctx) -> Acte1.construction(ctx.avecFaits(construction(screen))));
        Conseils.enregistrer(NomVilleScreen.class, (screen, ctx) -> Acte1.nom(ctx.avecFaits(nom(screen))));
        Conseils.enregistrer(ColonyHubScreen.class, (screen, ctx) -> Batiments.hub(ctx.avecFaits(hub())));
        Conseils.enregistrer(HutScreen.class, (screen, ctx) -> Batiments.hutte(ctx.avecFaits(hutte(screen))));
        Conseils.enregistrer(Screen.class, (screen, ctx) -> Premieres.ecran(ctx.avecFait("murailles", murailles(screen) ? "oui" : "non")));
        // A guided tip stands for the first opening of its screen: the founder is not told again what he just did
        Conseils.impliquer("cat.fonder.", Premieres.CATALOGUE);
        Conseils.impliquer("cat.stock.", Premieres.CATALOGUE);
        Conseils.impliquer("pose.fonder.", Premieres.CONSTRUCTION);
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
        return faits;
    }

    private static Map<String, String> construction(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        faits.put("pose", BuildMode.placed() ? "oui" : "non");
        final Object building = read(screen, BuildModeScreen.class, "building");
        final String type = building instanceof String s ? s : "";
        faits.put("batiment", type);
        if (ClientTutorial.colony() != null)
        {
            faits.put("maisons", String.valueOf(ClientTutorial.placed("residence")));
        }
        if (type.equals("barracks") && pire() == Ui.State.BAD)
        {
            faits.put("caserneDeborde", "oui");
        }
        return faits;
    }

    private static Map<String, String> nom(final Screen screen)
    {
        final Map<String, String> faits = new HashMap<>();
        final Object champ = read(screen, NomVilleScreen.class, "champ");
        faits.put("vide", champ instanceof EditBox box && box.getValue().isBlank() ? "oui" : "non");
        faits.put("refus", champ == null ? "oui" : "non");
        return faits;
    }

    private static Map<String, String> hub()
    {
        final Map<String, String> faits = new HashMap<>();
        final IBuildingView hall = ClientTutorial.building("townhall");
        faits.put("chantier", hall != null && hall.isBuilding() ? "oui" : "non");
        faits.put("peutAmeliorer", fr.kodistan.interregne.client.tutorial.CarteHud.peutAmeliorer() ? "oui" : "non");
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
        return faits;
    }

    @Nullable
    private static java.lang.reflect.Method worst;
    private static boolean worstLooked;

    /**
     * The build mode's worst check (package-private there): red for a barracks that overflows the town (8.9).
     */
    @Nullable
    private static Ui.State pire()
    {
        if (!worstLooked)
        {
            worstLooked = true;
            try
            {
                worst = BuildMode.class.getDeclaredMethod("worst");
                worst.setAccessible(true);
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : contrôle de pose illisible", e);
            }
        }
        try
        {
            return worst == null || !BuildMode.hasBuilding() ? null : (Ui.State) worst.invoke(null);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    /**
     * Whether the player stands inside the building (its corners grown by 1), as the warehouse's register asks
     * ({@code Terminal}: « Il faut être dans l'entrepôt ») before it hands anything out.
     */
    private static boolean dedans(final IBuildingView view)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null
              || !(mc.level.getBlockEntity(view.getPosition()) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut))
        {
            return false;
        }
        final var corners = hut.getInWorldCorners();
        if (corners == null || corners.getA() == null || corners.getB() == null)
        {
            return false;
        }
        // The register serves as far as the server allows (8 blocks around the walls): opened by the wall, the bubble shows
        return fr.kodistan.interregne.warehouse.Terminal.aPortee(corners.getA(), corners.getB(), mc.player.position());
    }

    private static boolean murailles(final Screen screen)
    {
        return screen.getClass().getSimpleName().equals("WallPlannerScreen");
    }

    // --- Reflection on private fields of screens kept as they are ---

    private static final Map<String, Field> FIELDS = new HashMap<>();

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
