package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.hut.ModuleScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The hub's « Tutoriel » page: the colony course's steps, ticked, the current one lit, and the only controls the tutorial has of
 * its own: skip it or take it back, and replay the guided visits. Shows in the hub's frame, like Permissions.
 * <p>
 * Constructions belong to the colony and are never undone; visits and first-open tutorials belong to the player, which is what
 * « Rejouer les visites guidées » forgets.
 */
public final class TutorialScreen extends ModuleScreen
{
    /** The tool's label in the hub's left column, and this page's title (the hub lights the tool by it). */
    public static final String TITLE = "Tutoriel";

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
        final Parcours.Etape current = ClientTutorial.current();
        final String where = current == null ? "parcours terminé"
          : "étape " + ClientTutorial.number(current) + "/" + ClientTutorial.total() + " · " + Guides.title(current.id());
        y += 14 + Ui.banner(graphics, font, x, y, width, state.passe() ? Ui.State.WAIT : Ui.State.OK, state.passe() ? "Tuto passé" : "Tuto en cours",
          state.passe() ? "rien ne s'affiche plus" : where);
        y += 5;

        // Side by side when they fit, one under the other otherwise: never cut
        final String toggle = state.passe() ? "Reprendre le tuto" : "Passer le tuto";
        final String replay = "Rejouer les visites guidées";
        final boolean stacked = buttonWidth(toggle) + 4 + buttonWidth(replay) > width;
        final int toggleW = button(graphics, mouseX, mouseY, x, y, toggle, state.passe() ? Ui.ButtonStyle.PRIMARY : Ui.ButtonStyle.SECONDARY, true,
          state.passe() ? "Les bulles, la carte et les flèches reviennent." : "Plus de bulle, de carte ni de flèche. La colonie avance quand même.",
          state.passe() ? () -> send(TutorialActionPayload.Kind.RESUME) : ClientTutorial::skip);
        final int rx = stacked ? x : x + toggleW + 4;
        final int ry = stacked ? y + 16 : y;
        button(graphics, mouseX, mouseY, rx, ry, Ui.fit(font, replay, width - 10), Ui.ButtonStyle.SECONDARY, true,
          "Revoir les visites des menus. Les constructions déjà faites restent faites.", () -> send(TutorialActionPayload.Kind.REPLAY));
        y = ry + 18;
        y = Ui.wrapped(graphics, font, Component.literal("Constructions : pour toute la colonie. Visites des menus : pour chaque joueur."),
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
        final Set<String> objectifs = state.objectifs();
        final Set<String> visites = state.visites();
        final Parcours.Etape current = ClientTutorial.current();
        final List<Parcours.Etape> steps = Parcours.steps(Parcours.Chapitre.COLONIE);
        for (int i = 0; i < steps.size(); i++)
        {
            final Parcours.Etape etape = steps.get(i);
            final boolean done = Parcours.done(etape, objectifs, visites);
            final boolean lit = etape == current;
            if (lit)
            {
                Ui.plate(graphics, x, y, x + width, y + ROW_H, Palette.CARD_HOVER, Palette.SELECTED, Palette.CARD_HOVER);
            }
            graphics.drawString(font, done ? "✔" : "☐", x + 4, y + 3, done ? Palette.GREEN : lit ? Palette.INK : Palette.MUTED, false);
            final String status = done ? "fait" : lit ? "en cours"
              : etape.hasObjective() && objectifs.contains(etape.id()) && etape.visit() ? "visite à faire" : "";
            final int statusW = status.isEmpty() ? 0 : font.width(status) + 8;
            final String label = (i + 1) + ". " + Guides.title(etape.id());
            final Component text = lit ? Component.literal(Ui.fitBold(font, label, width - 20 - statusW)).withStyle(ChatFormatting.BOLD)
              : Component.literal(Ui.fit(font, label, width - 20 - statusW));
            graphics.drawString(font, text, x + 16, y + 3, done ? Palette.MUTED : Palette.INK, false);
            if (!status.isEmpty())
            {
                graphics.drawString(font, status, x + width - 4 - font.width(status), y + 3,
                  done ? Palette.GREEN : lit ? Palette.SELECTED : Palette.AMBER_TEXT, false);
            }
            y += ROW_H + 1;
        }
        return y + 2;
    }

    private void send(final TutorialActionPayload.Kind kind)
    {
        if (minecraft.getConnection() != null)
        {
            PacketDistributor.sendToServer(TutorialActionPayload.of(kind));
        }
    }
}
