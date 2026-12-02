package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.services.ServiceActionPayload;
import fr.kodistan.interregne.cite.services.ServiceStatePayload;
import fr.kodistan.interregne.cite.services.ServiceStatePayload.Row;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The window of the city's three special vendors, one layout for all: the auction house (a "Acheter" tab with the
 * resale catalogue and a "Vendre" tab with what the Empire will take from the bag), the forge (damaged items with their
 * remaining durability and the repair price on the button) and the stables (five horses with their speed, jump and
 * health bars). The price is inside the button, green when the purse holds it, grey with what you have / what it costs
 * in red otherwise; every click goes to the server, which checks it all again and answers with the new state.
 */
public final class ServiceScreen extends PageScreen
{
    private static final int PRICE_ICON = 12;
    private static final int BUTTON_W   = 92;

    private ServiceStatePayload state;
    private int tab;

    private ServiceScreen(final ServiceStatePayload state)
    {
        super(Component.literal(state.name()), null, 330);
        this.state = state;
    }

    public static void receive(final ServiceStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ServiceScreen open && open.state.entity() == payload.entity())
        {
            open.state = payload;
            return;
        }
        mc.setScreen(new ServiceScreen(payload));
    }

    /**
     * UiShot (screen=services): each window with fake lines.
     */
    public static void openForUiShot(final String which)
    {
        final List<Integer> none = List.of();
        final ServiceStatePayload payload = switch (which)
        {
            case "hdv-vente" -> auction(true);
            case "forge" -> new ServiceStatePayload(-1, "forgeron", "Forgeron", List.of(
              new Row(-1, new ItemStack(Items.ANVIL), "Tout réparer", "3 objets abîmés", 145, true, "", none, 0),
              new Row(0, new ItemStack(Items.DIAMOND_SWORD), "Épée en diamant", "Durabilité 1 151 / 1 561", 21, true, "", List.of(74), 0),
              new Row(36, new ItemStack(Items.IRON_CHESTPLATE), "Plastron en fer", "Durabilité 50 / 240 · portée", 10, true, "", List.of(21), 0),
              new Row(1, new ItemStack(Items.NETHERITE_PICKAXE), "Pioche en netherite", "Durabilité 131 / 2 031", 119, true, "", List.of(6), 0)),
              List.of(), "Réparé : Hache en fer.", true);
            case "ecuries" -> new ServiceStatePayload(-1, "palefrenier", "Palefrenier", List.of(
              new Row(0, new ItemStack(Items.SADDLE), "Roncin", "6,8 blocs/s · saut 1,1 · 16 PV", 150, true, "", List.of(25, 10, 7), 0xFF6B4423),
              new Row(1, new ItemStack(Items.SADDLE), "Alezan", "9,1 blocs/s · saut 1,6 · 20 PV", 400, true, "", List.of(43, 33, 33), 0xFF9A5A2E),
              new Row(2, new ItemStack(Items.SADDLE), "Palefroi", "10,8 blocs/s · saut 2,2 · 24 PV", 900, true, "", List.of(61, 53, 60), 0xFF8E9096),
              new Row(3, new ItemStack(Items.SADDLE), "Destrier", "12,5 blocs/s · saut 3,0 · 28 PV", 2000, true, "", List.of(79, 77, 87), 0xFF2B2624),
              new Row(4, new ItemStack(Items.GOLDEN_HORSE_ARMOR), "Cheval de parade", "14,6 blocs/s · saut 5,3 · 30 PV", 5000, true, "", List.of(100, 100, 100), 0xFFF2EFE6)),
              List.of(), "Roncin vous attend, sellé et à votre nom.", true);
            default -> auction(false);
        };
        final ServiceScreen screen = new ServiceScreen(payload);
        screen.tab = which.equals("hdv-vente") ? 1 : 0;
        Minecraft.getInstance().setScreen(screen);
    }

    private static ServiceStatePayload auction(final boolean selling)
    {
        final List<Integer> none = List.of();
        return new ServiceStatePayload(-1, "commissaire_priseur", "Commissaire-priseur", List.of(
          new Row(1, new ItemStack(Items.DIAMOND), "Diamant", "En stock : 6", 32, true, "", none, 0),
          new Row(2, new ItemStack(Items.IRON_INGOT), "Lingot de fer", "En stock : 140", 4, true, "", none, 0),
          new Row(3, new ItemStack(Items.AMETHYST_SHARD), "Éclat d'améthyste", "En stock : 1", 72, true, "", none, 0),
          new Row(4, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), "Pomme d'or enchantée", "En stock : 2", 400, true, "", none, 0)),
          List.of(
            new Row(0, new ItemStack(Items.WHEAT, 48), "48 × Blé", "1 la pièce", 48, true, "", none, 0),
            new Row(1, new ItemStack(Items.EMERALD, 12), "12 × Émeraude", "8 la pièce", 96, true, "", none, 0),
            new Row(2, new ItemStack(Items.BOOK), "Livre", "", 1, true, "", none, 0)),
          selling ? "Vendu : 48 × Blé pour 48 Couronnes." : "", true);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    private boolean auction()
    {
        return state.vendor().equals("commissaire_priseur");
    }

    private long purse()
    {
        if (fr.kodistan.interregne.client.dev.DevOverrides.purse != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.purse;
        }
        return minecraft == null || minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = y;
        if (auction())
        {
            segmented(graphics, mouseX, mouseY, x, ty, List.of("Acheter", "Vendre à l'Empire"), tab, i -> {
                tab = i;
                resetScroll();
            });
            ty += 18;
        }
        if (!state.notice().isEmpty())
        {
            final String text = Ui.fit(font, state.notice(), width - 8);
            Ui.chip(graphics, font, x, ty, text, state.ok() ? Ui.State.OK : Ui.State.BAD);
            ty += 15;
        }
        return ty;
    }

    private String emptyText(final boolean selling)
    {
        return switch (state.vendor())
        {
            case "forgeron" -> "Rien à réparer : tout ce que vous portez est en bon état.";
            case "palefrenier" -> "Les stalles sont vides pour l'instant.";
            default -> selling ? "Rien que l'Empire puisse acheter dans votre sac." : "Les étagères sont vides : elles se remplissent de ce que vous vendez à l'Empire.";
        };
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final boolean selling = auction() && tab == 1;
        final List<Row> rows = selling ? state.second() : state.first();
        if (rows.isEmpty())
        {
            return Ui.wrapped(graphics, font, Component.literal(emptyText(selling)), x + 2, y + 2, width - 4, Palette.MUTED, 10) + 4;
        }
        final long purse = purse();
        int ry = y;
        for (final Row row : rows)
        {
            final int height = rowHeight(row);
            ry += drawRow(graphics, mouseX, mouseY, x, ry, width, height, row, purse, selling) ;
        }
        return ry;
    }

    private static int rowHeight(final Row row)
    {
        return row.stats().size() >= 3 ? 38 : row.stats().size() == 1 ? 30 : 24;
    }

    private int drawRow(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int ry, final int width, final int height, final Row row,
      final long purse, final boolean selling)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, ry, width, height - 2);
        Ui.card(graphics, x, ry, width, height - 2, false, over, false);
        final int iconY = ry + (height - 2 - 16) / 2;
        graphics.renderItem(row.item(), x + 3, iconY);
        addSlot(x + 3, iconY, 16, row.item(), mouseY);

        final int buttonW = Math.min(BUTTON_W, width / 2);
        final int textX = x + 24;
        final int textW = width - 24 - buttonW - 10;
        int nameX = textX;
        if (row.tint() != 0)
        {
            graphics.fill(nameX, ry + 3, nameX + 8, ry + 11, Palette.EDGE);
            graphics.fill(nameX + 1, ry + 4, nameX + 7, ry + 10, row.tint());
            nameX += 11;
        }
        graphics.drawString(font, Ui.fit(font, row.title(), textW - (nameX - textX)), nameX, ry + 3, Palette.INK, false);
        if (!row.detail().isEmpty())
        {
            graphics.drawString(font, Ui.fit(font, row.detail(), textW), textX, ry + 13, Palette.MUTED, false);
        }
        if (row.stats().size() == 1)
        {
            final int pct = row.stats().getFirst();
            Ui.progressBar(graphics, textX, ry + 23, textW, 3, pct / 100f, pct > 50 ? Palette.GREEN_LIGHT : pct > 20 ? Palette.AMBER : Palette.RED, Palette.RULE);
        }
        else if (row.stats().size() >= 3)
        {
            final ItemStack[] icons = {new ItemStack(Items.SUGAR), new ItemStack(Items.SLIME_BALL), new ItemStack(Items.GOLDEN_APPLE)};
            final int gap = 6;
            final int cell = (textW - 2 * gap) / 3;
            for (int i = 0; i < 3; i++)
            {
                final int cx = textX + i * (cell + gap);
                graphics.pose().pushPose();
                graphics.pose().translate(cx, ry + 23, 0);
                graphics.pose().scale(0.5f, 0.5f, 1);
                graphics.renderItem(icons[i], 0, 0);
                graphics.pose().popPose();
                final int pct = row.stats().get(i);
                Ui.progressBar(graphics, cx + 10, ry + 26, cell - 10, 4, pct / 100f, i == 2 ? Palette.RED : i == 1 ? Palette.GREEN_LIGHT : Palette.AMBER, Palette.RULE);
            }
            if (Ui.inside(mouseX, mouseY, textX, ry + 21, textW, 12))
            {
                hint = "Vitesse, saut, santé : pleine barre = le meilleur des chevaux";
            }
        }

        final int bx = x + width - buttonW - 3;
        final int by = ry + (height - 2 - 18) / 2;
        final String verb = selling ? "Vendre" : state.vendor().equals("forgeron") ? "Réparer" : state.vendor().equals("palefrenier") ? "" : "";
        final boolean payable = selling || (row.price() > 0 && purse >= row.price());
        final int action = selling ? ServiceActionPayload.SELL_SLOT : switch (state.vendor())
        {
            case "forgeron" -> ServiceActionPayload.REPAIR;
            case "palefrenier" -> ServiceActionPayload.BUY_HORSE;
            default -> ServiceActionPayload.BUY_LOT;
        };
        priceButton(graphics, mouseX, mouseY, bx, by, buttonW, verb, row.price(), row.enabled() && payable, row.why().isEmpty() ? null : row.why(),
          payable ? row.price() : purse, selling, () -> PacketDistributor.sendToServer(new ServiceActionPayload(state.entity(), action, row.index(), row.price())));
        return height;
    }

    /**
     * The price inside the button: coin and figure, green when it can be done; grey otherwise, with what the player
     * has / what it costs in red when money is what lacks. A sale shows what the player will receive, never in red.
     */
    private void priceButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String verb, final long cost,
      final boolean enabled, @Nullable final String why, final long have, final boolean earning, final Runnable action)
    {
        final int height = 18;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        if (enabled)
        {
            Ui.plate(graphics, x, y, x + width, y + height, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            addHit(x, y, width, height, action);
        }
        else
        {
            Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final boolean short_ = !earning && have < cost;
        String shownVerb = verb;
        String figure = short_ ? Wallet.format(have) + "/" + Wallet.format(cost) : Wallet.format(cost);
        while ((shownVerb.isEmpty() ? 0 : font.width(Component.literal(shownVerb).withStyle(ChatFormatting.BOLD)) + 6) + PRICE_ICON + 3 + font.width(figure) > width - 8)
        {
            if (!shownVerb.isEmpty())
            {
                shownVerb = "";
            }
            else if (!figure.equals(Wallet.format(cost)))
            {
                figure = Wallet.format(cost);
            }
            else
            {
                break;
            }
        }
        final Component verbText = Component.literal(shownVerb).withStyle(ChatFormatting.BOLD);
        final int total = (shownVerb.isEmpty() ? 0 : font.width(verbText) + 6) + PRICE_ICON + 3 + font.width(figure);
        int cx = x + (width - total) / 2;
        final int textY = y + (height - 8) / 2;
        if (!shownVerb.isEmpty())
        {
            graphics.drawString(font, verbText, cx, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += font.width(verbText) + 6;
        }
        Ui.coinTight(graphics, cx, y + (height - PRICE_ICON) / 2, PRICE_ICON);
        cx += PRICE_ICON + 3;
        graphics.drawString(font, figure, cx, textY, short_ ? Palette.RED : enabled ? Palette.GREEN_TEXT : Palette.INK, false);
        if (over && why != null)
        {
            hint = why;
        }
    }
}
