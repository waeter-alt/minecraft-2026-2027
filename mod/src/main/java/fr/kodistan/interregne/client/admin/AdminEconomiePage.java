package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.net.AdminEconomiePayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * « Économie »: the imperial Treasury, what the Hôtel des Ventes bought and resold today and the margin its resales
 * brought to the Treasury, the caravans on their way to it, its dearest lots. Read only.
 */
final class AdminEconomiePage extends AdminPage
{
    private static final int ROW_H = 26;

    AdminEconomiePage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminEconomiePayload p = ClientAdmin.economie;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        // The Treasury, big
        Ui.card(g, x, y, width, 30, false, false, false);
        Ui.coin(g, x + 7, y + 8, 14);
        final Component amount = Component.literal(Wallet.format(p.tresor())).withStyle(ChatFormatting.BOLD);
        g.pose().pushPose();
        g.pose().translate(x + 27, y + 8, 0);
        g.pose().scale(1.5F, 1.5F, 1F);
        g.drawString(s.font(), amount, 0, 0, Palette.INK, false);
        g.pose().popPose();
        final int after = x + 27 + (int) (s.font().width(amount) * 1.5F) + 8;
        g.drawString(s.font(), s.fitText("Trésor impérial", x + width - 6 - after), after, y + 12, Palette.MUTED, false);
        y += 36;

        y = s.section(g, x, y, width, "Hôtel des Ventes, aujourd'hui");
        y = line(g, x, y, width, "Rachats", Wallet.format(p.rachetes()) + " objets", "-" + Wallet.format(p.rachatsPayes()));
        y = line(g, x, y, width, "Reventes", Wallet.format(p.revendus()) + " objets", "+" + Wallet.format(p.reventesEncaissees()));
        y = line(g, x, y, width, "Marge versée au Trésor", "", "+" + Wallet.format(p.marge()));
        y = s.note(g, "Remis à zéro chaque jour à minuit. Le rachat ne prend rien au Trésor ; seule la marge de chaque revente y entre.", x, y + 2, width) + 8;

        y = s.section(g, x, y, width, "Caravanes vers l'Hôtel des Ventes (" + p.caravanes().size() + ")");
        if (p.caravanes().isEmpty())
        {
            y = s.note(g, "Aucune caravane en route.", x, y, width) + 8;
        }
        for (final AdminEconomiePayload.CaravaneRow row : p.caravanes())
        {
            Ui.card(g, x, y, width, ROW_H, false, false, false);
            final String value = Wallet.format(row.valeur());
            final int vw = 12 + s.font().width(value);
            final int right = x + width - 6 - vw;
            g.drawString(s.font(), Component.literal(s.fitText(row.ville(), right - x - 12)).withStyle(ChatFormatting.BOLD), x + 5, y + 4, Palette.INK, false);
            Ui.coinTight(g, right, y + 3, 9);
            g.drawString(s.font(), value, right + 12, y + 4, Palette.INK, false);
            final String status = row.objets() + " objets · " + row.pourcent() + " % · arrivée dans " + duree(row.secondes());
            g.drawString(s.font(), s.fitText(status, width - 10), x + 5, y + 15, Palette.MUTED, false);
            y += ROW_H + 3;
        }
        y += 4;

        y = s.section(g, x, y, width, "En rayon : " + p.lotsEnRayon() + " / " + p.lotsMax() + " lots");
        if (p.lots().isEmpty())
        {
            return s.note(g, "Rayons vides.", x, y, width) + 4;
        }
        for (final AdminEconomiePayload.LotRow lot : p.lots())
        {
            final ResourceLocation id = ResourceLocation.tryParse(lot.item());
            final ItemStack icon = id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id));
            g.renderItem(icon, x + 2, y);
            final String price = Wallet.format(lot.prix());
            final int pw = 12 + s.font().width(price);
            final int right = x + width - 4 - pw;
            final String name = lot.nombre() + " × " + lot.nom();
            g.drawString(s.font(), s.fitText(name, right - x - 26), x + 22, y + 4, Palette.INK, false);
            Ui.coinTight(g, right, y + 3, 9);
            g.drawString(s.font(), price, right + 12, y + 4, Palette.INK, false);
            y += 18;
        }
        return y + 2;
    }

    /** Label on the left, a count after it, the amount on the right. */
    private int line(final GuiGraphics g, final int x, final int y, final int width, final String label, final String count, final String amount)
    {
        final int aw = 12 + s.font().width(amount);
        final int right = x + width - 4 - aw;
        g.drawString(s.font(), s.fitText(label, right - x - 8), x + 2, y, Palette.INK, false);
        if (!count.isEmpty())
        {
            final int cx = x + 2 + s.font().width(label) + 8;
            if (cx + s.font().width(count) < right - 6)
            {
                g.drawString(s.font(), count, cx, y, Palette.MUTED, false);
            }
        }
        Ui.coinTight(g, right, y - 1, 9);
        g.drawString(s.font(), amount, right + 12, y, amount.startsWith("-") ? Palette.RED : Palette.GREEN, false);
        return y + 12;
    }
}
