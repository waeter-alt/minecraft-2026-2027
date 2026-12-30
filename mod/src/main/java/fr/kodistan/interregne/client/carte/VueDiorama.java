package fr.kodistan.interregne.client.carte;

import dev.diorama.api.DioramaAddon;
import dev.diorama.api.DioramaApi;
import dev.diorama.api.DioramaEntrypoint;
import dev.diorama.api.Hud;
import dev.diorama.api.MapView;
import dev.diorama.api.ScreenPos;
import dev.diorama.api.ViewPlace;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

/**
 * The only class that touches Diorama's types: Diorama itself makes it, and {@link Relief} calls it once it knows the mod is
 * there. The view shows the ground alone: no radar, no waypoints, not even the player, whom our map draws over it.
 */
@DioramaEntrypoint
public final class VueDiorama implements DioramaAddon
{
    @Nullable
    private static DioramaApi api;
    @Nullable
    private static MapView vue;

    @Override
    public void onReady(final DioramaApi api)
    {
        VueDiorama.api = api;
        api.hud().hide(EnumSet.allOf(Hud.Part.class));
    }

    /** See {@link Relief#dessiner}; null when Diorama has no ground to show yet. */
    @Nullable
    static Relief.Vue dessiner(final GuiGraphics graphics, final int gauche, final int haut, final int largeur, final int hauteur, final double x, final double y,
      final double z, final double echelle)
    {
        if (api == null)
        {
            return null;
        }
        if (vue == null || !vue.isOpen())
        {
            vue = api.openView(Set.of());
        }
        final ViewPlace place = ViewPlace.builder(gauche, haut, largeur, hauteur).center(x, y, z).zoom(echelle).build();
        if (!vue.render(graphics, place, 1.0F))
        {
            return null;
        }
        final ScreenPos milieu = vue.project(place, x, y, z);
        return new Relief.Vue(vue.zoom(place), vue.project(place, x, y, z + 1).y() - milieu.y(), vue.project(place, x, y + 1, z).y() - milieu.y());
    }

    static void fermer()
    {
        if (vue != null)
        {
            vue.close();
            vue = null;
        }
    }
}
