package fr.kodistan.interregne.client.cite.editeur;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The city NPCs within 64 blocks (Insert in the editor), nearest first, with a filter and an "edited" chip; a click selects
 * one, as a left click on it would. Does not pause the game. Rows wrap a long name instead of cutting it, and the list
 * scrolls row by row so no row is ever half drawn.
 */
public final class PnjListScreen extends Screen
{
    public record Row(int entity, String name, String key, double distance, boolean edited)
    {
    }

    private static final int PAD = 6;
    private static final int LIGNE = 10;

    private final List<Row> all;
    private final List<Row> shown = new ArrayList<>();
    private EditBox filter;
    private int scroll;
    private int left;
    private int top;
    private int width0;
    private int height0;
    private int listTop;
    private final List<int[]> hits = new ArrayList<>();

    public PnjListScreen(final List<Row> rows)
    {
        super(Component.literal("PNJ de la cité"));
        this.all = rows;
    }

    public static List<Row> rows(final Minecraft mc)
    {
        final List<Row> rows = new ArrayList<>();
        if (mc.player == null || mc.level == null)
        {
            return rows;
        }
        for (final ShopkeeperEntity keeper : mc.level.getEntitiesOfClass(ShopkeeperEntity.class, mc.player.getBoundingBox().inflate(PnjEditorMode.LISTE),
          k -> k.isAlive() && !k.citeKey().isEmpty()))
        {
            rows.add(new Row(keeper.getId(), PnjEditorMode.nom(keeper), PnjEditorMode.cleCourte(keeper), keeper.distanceTo(mc.player), keeper.edited()));
        }
        rows.sort(Comparator.comparingDouble(Row::distance));
        return rows;
    }

    /**
     * For UiShot: twelve made-up NPCs, long names among them, some edited.
     */
    public static void openForUiShot()
    {
        final String[] names = {"Maître armurier de la Garde impériale", "Aubergiste", "Commissaire-priseur de l'Hôtel des Ventes", "Banquier",
          "Commis des Entrepôts de la Couronne", "Maître du tir", "Maître archer", "Croupier", "Garde de rue", "Passante du marché aux fleurs",
          "Héraut de la place", "Portier des arènes et des donjons"};
        final List<Row> rows = new ArrayList<>();
        for (int i = 0; i < names.length; i++)
        {
            rows.add(new Row(-1 - i, names[i], names[i].toLowerCase(Locale.ROOT).replace(' ', '_').replace("'", ""), 3 + i * 4.5, i % 3 == 0));
        }
        PnjEditorMode.fakeForUiShot(new PnjEditorMode.Vue(true, null, null, false, 0, 0, 0, 0, false, null, null, false, null, true, 0));
        Minecraft.getInstance().setScreen(new PnjListScreen(rows));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    protected void init()
    {
        width0 = Math.min(300, width - 16);
        height0 = Math.min(260, height - 16);
        left = (width - width0) / 2;
        top = (height - height0) / 2;
        final String old = filter == null ? "" : filter.getValue();
        filter = new EditBox(font, left + PAD, top + PAD + LIGNE + 4, width0 - 2 * PAD, 14, Component.literal("Filtre"));
        filter.setHint(Component.literal("Filtrer par nom ou clé").withStyle(s -> s.withColor(0xFF9A8060)));
        filter.setValue(old);
        filter.setResponder(s -> refilter());
        addRenderableWidget(filter);
        listTop = top + PAD + LIGNE + 4 + 14 + 6;
        refilter();
    }

    private void refilter()
    {
        final String f = filter == null ? "" : filter.getValue().toLowerCase(Locale.ROOT).trim();
        shown.clear();
        for (final Row r : all)
        {
            if (f.isEmpty() || r.name().toLowerCase(Locale.ROOT).contains(f) || r.key().toLowerCase(Locale.ROOT).contains(f))
            {
                shown.add(r);
            }
        }
        scroll = Math.max(0, Math.min(scroll, shown.size() - 1));
    }

    private List<FormattedCharSequence> nameLines(final Row r, final int width)
    {
        return font.split(Component.literal(r.name()), width);
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        Ui.plate(graphics, left, top, left + width0, top + height0, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        final String title = "PNJ de la cité à 64 blocs (" + shown.size() + ")";
        graphics.drawString(font, Ui.fit(font, title, width0 - 2 * PAD), left + PAD, top + PAD, Palette.INK, false);
        super.render(graphics, mouseX, mouseY, partialTick);
        hits.clear();
        final int bottom = top + height0 - PAD - LIGNE - 2;
        final int inner = width0 - 2 * PAD;
        int y = listTop;
        if (shown.isEmpty())
        {
            graphics.drawString(font, Ui.fit(font, all.isEmpty() ? "Aucun PNJ de la cité près d'ici." : "Aucun PNJ ne correspond.", inner), left + PAD, y, Palette.MUTED, false);
        }
        int last = scroll;
        for (int i = scroll; i < shown.size(); i++)
        {
            final Row r = shown.get(i);
            final String chip = r.edited() ? "modifié" : null;
            final int chipW = chip == null ? 0 : font.width(chip) + 8;
            final List<FormattedCharSequence> lines = nameLines(r, inner - chipW - 4);
            final int rowH = lines.size() * LIGNE + LIGNE + 4;
            if (y + rowH > bottom)
            {
                break;
            }
            final boolean hover = Ui.inside(mouseX, mouseY, left + PAD - 2, y - 2, inner + 4, rowH);
            if (hover)
            {
                graphics.fill(left + PAD - 2, y - 2, left + PAD + inner + 2, y + rowH - 2, Palette.CARD_HOVER);
            }
            int ly = y;
            for (final FormattedCharSequence line : lines)
            {
                graphics.drawString(font, line, left + PAD, ly, Palette.INK, false);
                ly += LIGNE;
            }
            if (chip != null)
            {
                Ui.chip(graphics, font, left + PAD + inner - chipW + 2, y - 1, chip, Ui.State.WAIT);
            }
            final String sub = r.key() + " · " + Math.round(r.distance()) + " m";
            graphics.drawString(font, Ui.fit(font, sub, inner), left + PAD, ly, Palette.MUTED, false);
            hits.add(new int[] {i, y - 2, rowH});
            y += rowH;
            last = i;
        }
        final int more = shown.size() - 1 - last;
        final String foot = more > 0 ? more + " de plus : molette" : "Clic : choisir · Échap : fermer";
        graphics.drawString(font, Ui.fit(font, foot, inner), left + PAD, top + height0 - PAD - LIGNE + 2, Palette.MUTED, false);
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // The world stays visible behind the list: it does not pause and the NPCs are right there
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        scroll = Math.max(0, Math.min(shown.size() - 1, scroll - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (super.mouseClicked(mouseX, mouseY, button))
        {
            return true;
        }
        for (final int[] hit : hits)
        {
            if (mouseY >= hit[1] && mouseY < hit[1] + hit[2] && mouseX >= left && mouseX < left + width0)
            {
                final Row r = shown.get(hit[0]);
                final Minecraft mc = Minecraft.getInstance();
                if (mc.level != null && mc.level.getEntity(r.entity()) instanceof ShopkeeperEntity keeper && keeper.isAlive())
                {
                    PnjEditorMode.select(keeper);
                }
                onClose();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (PnjEditorKeys.LISTE.matches(keyCode, scanCode) && !filter.isFocused())
        {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
