package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.eglise.BoardActionPayload;
import fr.kodistan.interregne.cite.eglise.BoardStatePayload;
import fr.kodistan.interregne.cite.eglise.GroupPosts;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The group board: at the top, a small form to announce that you look for a group (arena or dungeon, which one or "au
 * choix", an optional note), and below it everybody's live announcements, newest first. Yours has a button to take it
 * down. Announcements last twenty minutes; the server owns the list and the note is sanitised there.
 */
public final class GroupBoardScreen extends PageScreen
{
    private static final int ROW_H = 26;

    private BoardStatePayload state;
    private boolean dungeon;
    private int target;

    private GroupBoardScreen(final BoardStatePayload state)
    {
        super(Component.literal("Tableau des groupes"), null, 330);
        this.state = state;
    }

    public static void receive(final BoardStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof GroupBoardScreen open && open.state.pos().equals(payload.pos()))
        {
            open.state = payload;
            return;
        }
        mc.setScreen(new GroupBoardScreen(payload));
    }

    /**
     * UiShot (screen=tableau): a board with a few announcements, one of them yours.
     */
    public static void openForUiShot()
    {
        final List<BoardStatePayload.Row> rows = List.of(
          new BoardStatePayload.Row("Aelith", false, 3, "Cherche soigneur, niveau 40 et plus", 18_000, true),
          new BoardStatePayload.Row("Borik_le_Rouge", true, 1, "", 11_000, false),
          new BoardStatePayload.Row("Nym", false, 0, "Duo pour s'entraîner, sans pression", 4_800, false),
          new BoardStatePayload.Row("Tharn", true, 2, "Tank cherche groupe", 900, false));
        Minecraft.getInstance().setScreen(new GroupBoardScreen(new BoardStatePayload(BlockPos.ZERO, rows, "Votre annonce est affichée pour vingt minutes.", true)));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    protected void init()
    {
        super.init();
        addField(left(), contentTop() + 36, innerWidth(), "Un mot pour les autres (facultatif)");
        search.setMaxLength(GroupPosts.MAX_NOTE);
    }

    private boolean mine()
    {
        return state.posts().stream().anyMatch(BoardStatePayload.Row::mine);
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        // Row 1: arena or dungeon. Row 2: which one. Row 3 is the note field (placed in init). Row 4: the button and the notice.
        segmented(graphics, mouseX, mouseY, x, y, List.of("Arène", "Donjon"), dungeon ? 1 : 0, i -> {
            dungeon = i == 1;
            target = 0;
        });
        final List<String> choices = new ArrayList<>();
        choices.add("Au choix");
        for (int i = 1; i <= GroupPosts.maxTarget(dungeon); i++)
        {
            choices.add(Integer.toString(i));
        }
        segmented(graphics, mouseX, mouseY, x, y + 18, choices, target, i -> target = i);
        final int by = y + 52;
        final String label = mine() ? "Remplacer mon annonce" : "Afficher mon annonce";
        final int bw = button(graphics, mouseX, mouseY, x, by, label, Ui.ButtonStyle.PRIMARY, true, "Visible par tous pendant vingt minutes.", this::post);
        int bx = x + bw + 4;
        if (mine())
        {
            bx += button(graphics, mouseX, mouseY, bx, by, "Retirer", Ui.ButtonStyle.DANGER, true, "Enlever mon annonce du tableau.",
              () -> PacketDistributor.sendToServer(new BoardActionPayload(state.pos(), BoardActionPayload.WITHDRAW, false, 0, ""))) + 4;
        }
        int ty = by + 18;
        if (!state.notice().isEmpty())
        {
            ty += Ui.notice(graphics, font, x, ty, width, state.notice(), state.ok() ? Ui.State.OK : Ui.State.BAD) + 4;
        }
        return ty + 2;
    }

    private void post()
    {
        PacketDistributor.sendToServer(new BoardActionPayload(state.pos(), BoardActionPayload.POST, dungeon, target, search == null ? "" : search.getValue()));
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        if (state.posts().isEmpty())
        {
            graphics.drawString(font, Ui.fit(font, "Aucune annonce pour l'instant : soyez le premier.", width - 4), x + 2, y + 2, Palette.MUTED, false);
            return y + 14;
        }
        int ry = y;
        for (final BoardStatePayload.Row row : state.posts())
        {
            Ui.card(graphics, x, ry, width, ROW_H - 2, row.mine(), Ui.inside(mouseX, mouseY, x, ry, width, ROW_H - 2), false);
            graphics.renderItem(new ItemStack(row.dungeon() ? Items.ENDER_EYE : Items.IRON_SWORD), x + 4, ry + 4);
            final String left = remaining(row.remaining());
            final int leftW = font.width(left);
            final int textX = x + 26;
            final int textW = width - 26 - leftW - 12;
            final String where = (row.dungeon() ? "Donjon" : "Arène") + (row.target() == 0 ? " au choix" : " " + row.target());
            graphics.drawString(font, Component.literal(Ui.fit(font, row.name(), textW / 2)).withStyle(ChatFormatting.BOLD), textX, ry + 4, Palette.INK, false);
            final int nameW = Math.min(font.width(Component.literal(row.name()).withStyle(ChatFormatting.BOLD)), textW / 2) + 6;
            graphics.drawString(font, Ui.fit(font, where, textW - nameW), textX + nameW, ry + 4, row.mine() ? Palette.GREEN : Palette.MUTED, false);
            if (!row.note().isEmpty())
            {
                graphics.drawString(font, Ui.fit(font, "« " + row.note() + " »", textW), textX, ry + 14, Palette.INK, false);
            }
            graphics.drawString(font, left, x + width - leftW - 6, ry + 4, Palette.MUTED, false);
            ry += ROW_H;
        }
        return ry;
    }

    private static String remaining(final int ticks)
    {
        final int minutes = (ticks + 1199) / 1200;
        return minutes <= 1 ? "< 1 min" : minutes + " min";
    }
}
