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
 * The portal keeper's window: what the ten portals of the hall are, which ones are open, and a line to wait in for the
 * closed ones. An open portal has an "Entrer" button; a closed one "S'inscrire", then "Quitter" once you are in its
 * line. Every click goes to the server, which answers with the new list and a notice.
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
     * UiShot (screen=portails): a hall with one portal open, one with a line you are in, and the others closed.
     */
    public static void openForUiShot()
    {
        final List<PortalStatePayload.Row> rows = List.of(
          new PortalStatePayload.Row(0, "Arène 1", false, true, 0, 0),
          new PortalStatePayload.Row(1, "Arène 2", false, false, 3, 2),
          new PortalStatePayload.Row(2, "Arène 3", false, false, 0, 0),
          new PortalStatePayload.Row(3, "Arène 4", false, false, 12, 0),
          new PortalStatePayload.Row(4, "Arène 5", false, false, 0, 0),
          new PortalStatePayload.Row(5, "Arène 6", false, false, 1, 0),
          new PortalStatePayload.Row(6, "Arène 7", false, false, 0, 0),
          new PortalStatePayload.Row(7, "Donjon 1", true, false, 0, 0),
          new PortalStatePayload.Row(8, "Donjon 2", true, false, 5, 0),
          new PortalStatePayload.Row(9, "Donjon 3", true, false, 0, 0));
        Minecraft.getInstance().setScreen(new PortalScreen(new PortalStatePayload(-1, rows, "Arène 2 n'est pas encore ouvert. Vous êtes inscrit : place 2.", true)));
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
          "Un portail ouvert vous y envoie tout de suite. Un portail fermé n'a pas encore sa destination : inscrivez-vous, vous y serez envoyé dès qu'il s'ouvre, dans l'ordre.");
        ty += 14 + extra + 4;
        if (!state.notice().isEmpty())
        {
            Ui.chip(graphics, font, x, ty, Ui.fit(font, state.notice(), width - 8), state.ok() ? Ui.State.OK : Ui.State.BAD);
            ty += 15;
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
        final String label = row.active() ? "Entrer" : row.mine() > 0 ? "Quitter" : "S'inscrire";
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
        else
        {
            sub = row.queue() == 0 ? "Fermé" : "Fermé · " + row.queue() + (row.queue() > 1 ? " en file" : " en file");
            color = Palette.MUTED;
        }
        graphics.drawString(font, Ui.fit(font, sub, textW), textX, ry + 14, color, false);
        final int bx = x + width - bw - 5;
        final int by = ry + (ROW_H - 2 - 14) / 2;
        if (row.active())
        {
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.PRIMARY, true, "Traverser le portail maintenant.", () -> send(PortalActionPayload.ENTER, row.index()));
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
