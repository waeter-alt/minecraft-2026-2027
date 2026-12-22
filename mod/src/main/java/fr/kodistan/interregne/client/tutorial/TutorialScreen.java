package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.hut.ModuleScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The hub's « Tutoriel » page: the objectives, ticked, the followed one lit, and the tutorial's own controls: skip it or take
 * it back, and see the tips again. Shows in the hub's frame, like Permissions.
 */
public final class TutorialScreen extends ModuleScreen
{
    /** The tool's label in the hub's left column, and this page's title (the hub lights the tool by it). */
    public static final String TITLE = "Tutoriel";

    /** Shows again the visit of the counters top right. */
    private static final String VISITE = "Revoir la visite de l'or";

    private static final int ROW_H = 14;

    private TutorialScreen(final IBuildingView townHall, @Nullable final Screen parent)
    {
        super(TITLE, townHall, parent, 360);
    }

    public static void open(final IBuildingView townHall, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new TutorialScreen(townHall, parent));
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final TutorialSyncPayload state = ClientTutorial.state();
        if (state == null)
        {
            y += 14 + Ui.banner(graphics, font, x, y, width, Ui.State.WAIT, "Tutoriel", "en chargement…");
            return y + 6;
        }
        if (!state.actif())
        {
            y += 14 + Ui.banner(graphics, font, x, y, width, Ui.State.WAIT, "Tutoriel", "coupé sur ce serveur");
            return y + 6;
        }
        final Parcours.Objectif current = ClientTutorial.suivi();
        // The task of the moment, as the HUD writes it, rather than the objective's title
        final Parcours.Tache tache = ClientTutorial.tache();
        // The end card followed, or nothing left: over, never « en cours » (naif-2, 186: « Tuto en cours · parcours terminé »)
        final boolean termine = current == null || current.id().equals(Parcours.FIN);
        final String where = termine ? "tous les objectifs sont faits" : tache != null ? tache.texte() : current.titre();
        y += 14 + Ui.banner(graphics, font, x, y, width, state.passe() ? Ui.State.WAIT : Ui.State.OK,
          state.passe() ? "Tuto passé" : termine ? "Tutoriel terminé" : "Tuto en cours", state.passe() ? "rien ne s'affiche plus" : where);
        y += 5;

        // Side by side when they fit, one under the other otherwise: never cut
        final String toggle = state.passe() ? "Reprendre le tuto" : "Passer le tuto";
        final String replay = "Revoir les conseils";
        final boolean stacked = buttonWidth(toggle) + 4 + buttonWidth(replay) > width;
        final int toggleW = button(graphics, mouseX, mouseY, x, y, toggle, state.passe() ? Ui.ButtonStyle.PRIMARY : Ui.ButtonStyle.SECONDARY, true,
          state.passe() ? "Les bulles, la carte et les flèches reviennent." : "Plus de bulle, de carte ni de flèche. La ville avance quand même.",
          state.passe() ? ClientTutorial::resume : ClientTutorial::skip);
        final int rx = stacked ? x : x + toggleW + 4;
        final int ry = stacked ? y + 16 : y;
        button(graphics, mouseX, mouseY, rx, ry, replay, Ui.ButtonStyle.SECONDARY, true,
          "Les conseils reviennent. Ce qui est construit reste construit.", () -> {
            ClientTutorial.replay();
            Conseils.oublier();
        });
        button(graphics, mouseX, mouseY, x, ry + 16, VISITE, Ui.ButtonStyle.SECONDARY, true,
          "Revoir à quoi servent l'Influence et tes réserves d'or.", () -> VisiteScreen.revoir(this));
        y = ry + 34;
        y = Ui.wrapped(graphics, font, Component.literal("Objectifs : pour toute la ville. Conseils : pour chaque joueur."),
          x + 2, y, width - 4, Palette.MUTED, 10);
        return y + 4;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final TutorialSyncPayload state = ClientTutorial.state();
        if (state == null || !state.actif())
        {
            return y;
        }
        final Parcours.Etat etat = ClientTutorial.etat();
        final Parcours.Objectif current = ClientTutorial.suivi();
        for (final Parcours.Objectif objectif : Parcours.objectifs())
        {
            final boolean done = Parcours.fait(objectif, etat);
            final boolean lit = objectif.equals(current);
            final String status = done ? "fait" : lit ? "en cours" : objectif.facultatif() ? "à découvrir" : "";
            final int statusW = status.isEmpty() ? 0 : font.width(status) + 8;
            final Component text = lit ? Component.literal(objectif.titre()).withStyle(ChatFormatting.BOLD) : Component.literal(objectif.titre());
            // A title too long for the row goes on a second line, never cut by « … » (GUI scale 4)
            final List<FormattedCharSequence> lines = font.split(text, Math.max(40, width - 20 - statusW));
            final int rowH = ROW_H + 10 * (lines.size() - 1);
            if (lit)
            {
                Ui.plate(graphics, x, y, x + width, y + rowH, Palette.CARD_HOVER, Palette.SELECTED, Palette.CARD_HOVER);
            }
            graphics.drawString(font, done ? "✔" : "☐", x + 4, y + 3, done ? Palette.GREEN : lit ? Palette.INK : Palette.MUTED, false);
            int ly = y + 3;
            for (final FormattedCharSequence line : lines)
            {
                graphics.drawString(font, line, x + 16, ly, done ? Palette.MUTED : Palette.INK, false);
                ly += 10;
            }
            if (!status.isEmpty())
            {
                graphics.drawString(font, status, x + width - 4 - font.width(status), y + 3,
                  done ? Palette.GREEN : lit ? Palette.SELECTED : Palette.AMBER_TEXT, false);
            }
            y += rowH + 1;
        }
        return y + 2;
    }
}
