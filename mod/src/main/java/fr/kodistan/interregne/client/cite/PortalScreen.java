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
 * its line. The arena row names the arena open now and how many play in it; while it is being placed it says "En
 * préparation", closed "Fermée", its button grey with the server's reason. A portal whose dimension is missing says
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
     * UiShot (screen=portails): the arena with the longest name, open with 3 players; one dungeon open, one closed with
     * a line you are in, one whose dimension is missing.
     */
    public static void openForUiShot()
    {
        openForUiShot(PortalStatePayload.ACTIVE);
    }

    /**
     * UiShot: the same list with the arena {@link PortalStatePayload#ACTIVE}, {@link PortalStatePayload#PREPARING} or
     * {@link PortalStatePayload#CLOSED} (closed by an admin), and the notice the server would give.
     */
    public static void openForUiShot(final int arena)
    {
        final String why = switch (arena)
        {
            case PortalStatePayload.PREPARING -> "Arène en préparation : elle ouvre dans un instant.";
            case PortalStatePayload.CLOSED -> "L'arène est fermée par un intendant.";
            default -> "";
        };
        final String name = arena == PortalStatePayload.CLOSED ? "Arène du jour" : "Arène du jour : Les Ténèbres";
        final List<PortalStatePayload.Row> rows = List.of(
          new PortalStatePayload.Row(0, name, false, arena, arena == PortalStatePayload.ACTIVE ? 3 : 0, 0, why),
          new PortalStatePayload.Row(7, "Donjon Suspendu", true, PortalStatePayload.ACTIVE, 0, 0, ""),
          new PortalStatePayload.Row(8, "Donjon de la Station", true, PortalStatePayload.PREPARING, 2, 1, ""),
          new PortalStatePayload.Row(9, "Tour des Souffles", true, PortalStatePayload.SOON, 0, 0, ""));
        final String notice = arena == PortalStatePayload.ACTIVE
          ? "Donjon de la Station se prépare. Tu es inscrit : place 1. Tu y seras envoyé dès son ouverture." : why;
        Minecraft.getInstance().setScreen(new PortalScreen(new PortalStatePayload(-1, rows, notice, arena == PortalStatePayload.ACTIVE)));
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
          "Un portail ouvert t'y envoie tout de suite. L'arène est celle du jour : ton inventaire y est mis à l'abri et tu reviens ici en sortant. Un donjon « Bientôt » n'est pas encore ouvert : inscris-toi, tu y seras envoyé dès qu'il s'ouvre, dans l'ordre.");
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
        // The arena has no line, a missing dimension cannot be used: a disabled button
        final boolean blocked = !row.active() && row.mine() == 0 && (row.status() == PortalStatePayload.UNAVAILABLE || !row.dungeon());
        final String label = row.active() || blocked ? "Entrer" : row.mine() > 0 ? "Quitter" : "S'inscrire";
        final int bw = buttonWidth(label);
        final int textX = x + 26;
        final int textW = width - 26 - bw - 14;
        graphics.drawString(font, Component.literal(Ui.fit(font, row.name(), textW)).withStyle(ChatFormatting.BOLD), textX, ry + 4, Palette.INK, false);
        final String sub;
        final int color;
        if (row.active() && !row.dungeon())
        {
            sub = row.queue() == 0 ? "Ouverte" : "Ouverte · " + row.queue() + (row.queue() == 1 ? " joueur" : " joueurs");
            color = Palette.GREEN;
        }
        else if (row.active())
        {
            sub = "Ouvert";
            color = Palette.GREEN;
        }
        else if (row.mine() > 0)
        {
            sub = "Ta place : " + row.mine() + (row.queue() > 1 ? " sur " + row.queue() : "");
            color = Palette.AMBER_TEXT;
        }
        else if (row.status() == PortalStatePayload.UNAVAILABLE)
        {
            sub = "Indisponible";
            color = Palette.RED;
        }
        else if (row.status() == PortalStatePayload.PREPARING)
        {
            sub = "En préparation";
            color = Palette.AMBER_TEXT;
        }
        else if (!row.dungeon())
        {
            sub = "Fermée";
            color = Palette.MUTED;
        }
        else if (row.status() == PortalStatePayload.SOON)
        {
            sub = row.queue() == 0 ? "Bientôt" : "Bientôt · " + row.queue() + " en file";
            color = Palette.MUTED;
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
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.PRIMARY, true, row.dungeon() ? "Traverser le portail maintenant." : "Entrer dans l'arène : ton inventaire est mis à l'abri jusqu'à ta sortie.", () -> send(PortalActionPayload.ENTER, row.index()));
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
            button(graphics, mouseX, mouseY, bx, by, label, Ui.ButtonStyle.SECONDARY, true, "Attendre l'ouverture : tu y seras envoyé automatiquement.",
              () -> send(PortalActionPayload.JOIN, row.index()));
        }
        return ry + ROW_H;
    }

    private void send(final int action, final int index)
    {
        PacketDistributor.sendToServer(new PortalActionPayload(state.entity(), action, index));
    }
}
