package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.eglise.PortalActionPayload;
import fr.kodistan.interregne.cite.eglise.PortalStatePayload;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The portal keeper's window: what the four portals of the hall are, which ones are open, and a line to wait in for the
 * closed dungeons. An open portal has an "Entrer" button; a closed dungeon "S'inscrire", then "Quitter" once you are in
 * its line. The arena without a destination says "Bientôt", with no line; a portal whose dimension is missing says
 * "Indisponible". Every click goes to the server, which answers with the new list and a notice.
 */
public final class PortalScreen extends PageScreen
{
    private static final int ROW_H = 26;

    private PortalStatePayload state;

    private PortalScreen(final PortalStatePayload state)
    {
        super(Component.literal("Salle des portails"), null, 330);
        this.state = state;
    }

    public static void receive(final PortalStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PortalScreen open && open.state.entity() == payload.entity())
        {
            open.state = payload;
            return;
        }
        mc.setScreen(new PortalScreen(payload));
    }

    /**
     * UiShot (screen=portails): the arena of the day with the longest name, not open yet; one dungeon open, one closed
     * with a line you are in, one whose dimension is missing.
     */
    public static void openForUiShot()
    {
        final List<PortalStatePayload.Row> rows = List.of(
          new PortalStatePayload.Row(0, "Arène du jour : Les Ténèbres", false, PortalStatePayload.SOON, 0, 0, "L'arène n'est pas encore ouverte. Revenez bientôt."),
          new PortalStatePayload.Row(7, "Donjon 1", true, PortalStatePayload.ACTIVE, 0, 0, ""),
          new PortalStatePayload.Row(8, "Donjon 2", true, PortalStatePayload.SOON, 5, 2, ""),
          new PortalStatePayload.Row(9, "Donjon 3", true, PortalStatePayload.UNAVAILABLE, 0, 0,
            "Donjon 3 mène à une dimension qui n'existe pas (interregne:donjon_3). Prévenez un intendant."));
        Minecraft.getInstance().setScreen(new PortalScreen(new PortalStatePayload(-1, rows,
          "Donjon 2 n'est pas encore ouvert. Vous êtes inscrit : place 2. Vous y serez envoyé dès son ouverture.", true)));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = y;
        final int extra = Ui.banner(graphics, font, x, ty, width, Ui.State.WAIT, "Les portails",
          "Un portail ouvert vous y envoie tout de suite. Un donjon fermé n'a pas encore sa destination : inscrivez-vous, vous y serez envoyé dès qu'il s'ouvre, dans l'ordre. L'arène n'est pas encore ouverte.");
        ty += 14 + extra + 4;
        if (!state.notice().isEmpty())
        {
            ty += Ui.notice(graphics, font, x, ty, width, state.notice(), state.ok() ? Ui.State.OK : Ui.State.BAD) + 4;
        }
        return ty;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ry = y;
        boolean arenasDone = false;
        boolean dungeonsDone = false;
        for (final PortalStatePayload.Row row : state.rows())
        {
            if (!row.dungeon() && !arenasDone)
            {
                Ui.label(graphics, font, "ARÈNES", x + 2, ry + 1);
                ry += 11;
                arenasDone = true;
            }
            if (row.dungeon() && !dungeonsDone)
            {
                Ui.label(graphics, font, "DONJONS", x + 2, ry + 3);
                ry += 13;
                dungeonsDone = true;
            }
            ry = row(graphics, mouseX, mouseY, x, ry, width, row);
        }
        return ry;
    }

    private int row(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int ry, final int width, final PortalStatePayload.Row row)
    {
        Ui.card(graphics, x, ry, width, ROW_H - 2, row.mine() > 0, Ui.inside(mouseX, mouseY, x, ry, width, ROW_H - 2), false);
        final ItemStack icon = new ItemStack(row.dungeon() ? Items.ENDER_EYE : Items.IRON_SWORD);
        graphics.renderItem(icon, x + 4, ry + 4);
        // The arena without a destination and a missing dimension cannot be used: no line, a disabled button
        final boolean blocked = !row.active() && row.mine() == 0 && (row.status() == PortalStatePayload.UNAVAILABLE || !row.dungeon());
        final String label = row.active() || blocked ? "Entrer" : row.mine() > 0 ? "Quitter" : "S'inscrire";
        final int bw = buttonWidth(label);
        final int textX = x + 26;
        final int textW = width - 26 - bw - 14;
        graphics.drawString(font, Component.literal(Ui.fit(font, row.name(), textW)).withStyle(ChatFormatting.BOLD), textX, ry + 4, Palette.INK, false);
        final String sub;
        final int color;
        if (row.active())
        {
            sub = "Ouvert";
            color = Palette.GREEN;
        }
        else if (row.mine() > 0)
        {
            sub = "Votre place : " + row.mine() + (row.queue() > 1 ? " sur " + row.queue() : "");
            color = Palette.AMBER_TEXT;
        }
        else if (row.status() == PortalStatePayload.UNAVAILABLE)
        {
            sub = "Indisponible";
            color = Palette.RED;
        }
        else if (!row.dungeon())
        {
            sub = "Bientôt";
            color = Palette.AMBER_TEXT;
        }
        else
        {
            sub = row.queue() == 0 ? "Fermé" : "Fermé · " + row.queue() + " en file";
            color = Palette.MUTED;
        }
        graphics.drawString(font, Ui.fit(font, sub, textW), textX, ry + 14, color, false);
        final int bx = x + width - bw - 5;
        final int by = ry + (ROW_H - 2 - 14) / 2;
        if (row.active())
        {
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.PRIMARY, true, "Traverser le portail maintenant.", () -> send(PortalActionPayload.ENTER, row.index()));
        }
        else if (blocked)
        {
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.SECONDARY, false, row.why().isEmpty() ? null : row.why(), () -> { });
        }
        else if (row.mine() > 0)
        {
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.DANGER, true, "Quitter la file d'attente.", () -> send(PortalActionPayload.LEAVE, row.index()));
        }
        else
        {
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.SECONDARY, true, "Attendre l'ouverture : vous y serez envoyé automatiquement.",
              () -> send(PortalActionPayload.JOIN, row.index()));
        }
        return ry + ROW_H;
    }

    private void send(final int action, final int index)
    {
        PacketDistributor.sendToServer(new PortalActionPayload(state.entity(), action, index));
    }
}
