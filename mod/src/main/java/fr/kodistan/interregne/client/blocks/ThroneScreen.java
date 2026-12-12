package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenThronePayload;
import fr.kodistan.interregne.network.ThroneActionPayload;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The Trône impérial. The Empire tab answers what a player comes for: does my colony owe a tithe, what is missing,
 * when is it due; then delivering it in one click; below, the ranking of the colonies by Influence, and the Intendants'
 * edicts last, aimed at any colony through a selector. The treasury tab shows the imperial
 * treasury first, then paying in, then (Intendants) taking out.
 */
public final class ThroneScreen extends CounterScreen
{
    private static final long[] TREASURY_AMOUNTS = {100, 1_000, 10_000};
    private static final int RANK_SHOWN = 8;
    private static final int RANK_ROW = 12;
    private static final int INFLUENCE_INK = 0xFF6B3FA0;

    private OpenThronePayload state;
    private int tab;
    private int influence = 5;
    private int ticks;
    private long secondsLeft;
    /**
     * The colony the edicts aim at, by id; -1 when there is none to aim at.
     */
    private int target = -1;

    private ThroneScreen(final OpenThronePayload state)
    {
        super("Trône impérial", 400, MAX_H);
        show(state);
    }

    /**
     * Opens the throne, or refreshes it when it is already showing.
     */
    public static void open(final OpenThronePayload state)
    {
        if (Minecraft.getInstance().screen instanceof ThroneScreen screen && screen.state.throne().equals(state.throne()))
        {
            screen.show(state);
            return;
        }
        Minecraft.getInstance().setScreen(new ThroneScreen(state));
    }

    private void show(final OpenThronePayload state)
    {
        this.state = state;
        this.secondsLeft = state.secondsLeft();
        if (indexOf(target) < 0)
        {
            target = state.standings().isEmpty() ? -1 : state.standings().getFirst().id();
        }
    }

    private int indexOf(final int colony)
    {
        final List<OpenThronePayload.Standing> standings = state.standings();
        for (int i = 0; i < standings.size(); i++)
        {
            if (standings.get(i).id() == colony)
            {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void tick()
    {
        super.tick();
        if (++ticks % 20 == 0 && secondsLeft > 0)
        {
            secondsLeft--;
        }
    }

    @Override
    protected void init()
    {
        super.init();
        // The field is the treasury's amount; the edicts aim at a colony through the selector
        if (tab == 1)
        {
            amountField();
        }
    }

    private void send(final int action, final String target, final int amount)
    {
        PacketDistributor.sendToServer(new ThroneActionPayload(state.throne(), action, target, amount));
    }

    private int carried(final Crate crate)
    {
        int count = 0;
        for (final ItemStack stack : minecraft.player.getInventory().items)
        {
            if (stack.is(crate.item()))
            {
                count += stack.getCount();
            }
        }
        return count;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        segmented(graphics, mouseX, mouseY, x, y, List.of("Dîme et édits", "Trésor impérial"), tab, index -> {
            tab = index;
            search = null;
            rebuildWidgets();
            resetScroll();
        });
        y += 20;
        return tab == 0 ? tithe(graphics, mouseX, mouseY, x, y, width) : treasury(graphics, mouseX, mouseY, x, y, width);
    }

    private int tithe(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final Crate[] crates = Crate.values();
        int owed = 0;
        int deliverable = 0;
        Crate first = null;
        for (final Crate crate : crates)
        {
            final int left = state.owed()[crate.ordinal()];
            owed += left;
            deliverable += Math.min(left, carried(crate));
            if (left > 0 && first == null)
            {
                first = crate;
            }
        }
        final String weight = Empire.TitheWeight.values()[Math.clamp(state.weight(), 0, Empire.TitheWeight.values().length - 1)].label();
        final String auto = state.autopilot() ? " · pilote automatique" : "";

        // The hero: what the colony owes
        if (!state.titheActive())
        {
            y = hero(graphics, x, y, width, new ItemStack(Items.GOLDEN_HELMET), "DÎME IMPÉRIALE", "Aucune dîme en cours",
              "Prochaine dîme au poids " + weight.toLowerCase() + auto);
        }
        else if (state.colonyName().isEmpty())
        {
            y = hero(graphics, x, y, width, new ItemStack(Items.GOLDEN_HELMET), "DÎME IMPÉRIALE", "Tu n'as pas de colonie",
              "Échéance dans " + BuildCosts.formatSeconds((int) secondsLeft) + " · poids " + weight.toLowerCase() + auto);
        }
        else
        {
            y = hero(graphics, x, y, width, first == null ? new ItemStack(Items.EMERALD) : first.stack(1), "DÎME DE " + state.colonyName().toUpperCase(),
              owed == 0 ? "En règle : tout est livré" : "Il manque " + owed + (owed > 1 ? " caisses" : " caisse"),
              "Échéance dans " + BuildCosts.formatSeconds((int) secondsLeft) + " · poids " + weight.toLowerCase() + auto);

            // What the tithe asks, crate by crate
            final int columnW = (width - 9) / 4;
            int i = 0;
            for (final Crate crate : crates)
            {
                final int asked = state.basket()[crate.ordinal()];
                if (asked <= 0)
                {
                    continue;
                }
                final int left = state.owed()[crate.ordinal()];
                final int cx = x + i * (columnW + 3);
                Ui.plate(graphics, cx, y, cx + columnW, y + 28, left == 0 ? Palette.GREEN_SOFT : Palette.PAPER_LIGHT, Palette.RULE,
                  left == 0 ? Palette.GREEN_SOFT : Palette.PAPER_LIGHT);
                Icon.of(crate.stack(1)).draw(graphics, cx + 4, y + 6, 16);
                addSlot(cx + 4, y + 6, 16, crate.stack(1), mouseY);
                final String done = (asked - left) + " / " + asked;
                graphics.drawString(font, Component.literal(done).withStyle(ChatFormatting.BOLD), cx + 24, y + 5, left == 0 ? Palette.GREEN : Palette.INK, false);
                final int carried = carried(crate);
                graphics.drawString(font, fit(left == 0 ? "livré" : "sur toi " + carried, columnW - 26), cx + 24, y + 16,
                  left == 0 ? Palette.GREEN : carried > 0 ? Palette.MUTED : Palette.RED, false);
                i++;
                if (i == 4)
                {
                    break;
                }
            }
            y += 33;
            final String why = owed == 0 ? "La dîme de ta colonie est complète." : deliverable == 0 ? "Tu ne portes aucune des caisses qui manquent." : null;
            y = bigButton(graphics, mouseX, mouseY, x, y, width,
              deliverable > 0 ? "Livrer " + deliverable + (deliverable > 1 ? " caisses" : " caisse") : "Livrer la dîme", why == null, why == null
                ? "Prend dans ton inventaire les caisses qui manquent." : why, () -> send(ThroneActionPayload.DELIVER, "", 0));
        }
        return y;
    }

    /**
     * The top of the ranking, the player's colony highlighted, with its rank in a last line when it is below the top.
     */
    private int ranking(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final List<OpenThronePayload.Standing> standings = state.standings();
        final int own = indexOf(state.ownColony());
        final boolean ownBelow = own >= RANK_SHOWN;
        final int shown = Math.min(RANK_SHOWN, standings.size());
        // Two columns keep the block short; one when a name would not fit in half the width, so no name is ever cut
        final int halfW = (width - 12 - 10) / 2;
        boolean narrow = false;
        for (int i = 0; i < shown; i++)
        {
            narrow |= nameRoom(standings.get(i), halfW) < font.width(standings.get(i).name());
        }
        final int columnW = narrow ? width - 12 : halfW;
        final int rows = Math.max(1, narrow ? shown : (shown + 1) / 2);
        final int height = 20 + rows * RANK_ROW + (ownBelow ? RANK_ROW + 4 : 0);
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        final String title = "Classement des colonies";
        graphics.drawString(font, Component.literal(title).withStyle(ChatFormatting.BOLD), x + 6, y + 6, Palette.INK, false);
        final String note = own >= 0 ? "Votre colonie : " + rank(own + 1) + " sur " + standings.size()
          : state.ownColony() < 0 ? "Vous n'avez pas de colonie" : "";
        final String fitted = fit(note, width - 12 - font.width(Component.literal(title).withStyle(ChatFormatting.BOLD)) - 10);
        graphics.drawString(font, fitted, x + width - 6 - font.width(fitted), y + 6, Palette.MUTED, false);

        final int top = y + 19;
        if (standings.isEmpty())
        {
            graphics.drawString(font, fit("Aucune colonie fondée pour l'instant.", width - 12), x + 6, top + 1, Palette.MUTED, false);
            return y + height + 5;
        }
        for (int i = 0; i < shown; i++)
        {
            final int cx = x + 6 + (i / rows) * (columnW + 10);
            standing(graphics, mouseX, mouseY, cx, top + (i % rows) * RANK_ROW, columnW, i, i == own);
        }
        if (ownBelow)
        {
            final int ly = top + rows * RANK_ROW + 1;
            graphics.fill(x + 6, ly, x + width - 6, ly + 1, Palette.RULE);
            standing(graphics, mouseX, mouseY, x + 6, ly + 4, width - 12, own, true);
        }
        return y + height + 5;
    }

    /**
     * One line of the ranking: rank, name, then the star and the Influence at the right. Intendants aim their edicts by clicking it.
     */
    private void standing(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final int index,
      final boolean own)
    {
        final OpenThronePayload.Standing standing = state.standings().get(index);
        if (own)
        {
            Ui.plate(graphics, x - 2, y - 2, x + width + 2, y + 10, Palette.AMBER_SOFT, Palette.AMBER, Palette.AMBER_SOFT);
        }
        final String place = (index + 1) + ".";
        graphics.drawString(font, place, x + 19 - font.width(place), y, own ? Palette.INK : Palette.MUTED, false);
        final String value = Wallet.format(standing.influence());
        final int valueX = x + width - font.width(value);
        graphics.drawString(font, value, valueX, y, INFLUENCE_INK, false);
        Ui.influence(graphics, valueX - 10, y, 8);
        final int room = nameRoom(standing, width);
        final Component bold = Component.literal(standing.name()).withStyle(ChatFormatting.BOLD);
        final Component name = own && font.width(bold) <= room ? bold : Component.literal(fit(standing.name(), room));
        graphics.drawString(font, name, x + 23, y, Palette.INK, false);
        if (state.intendant())
        {
            addHit(x - 2, y - 2, width + 4, RANK_ROW, () -> target = standing.id());
            if (Ui.inside(mouseX, mouseY, x - 2, y - 2, width + 4, RANK_ROW))
            {
                hint = "Viser " + standing.name() + " par les édits.";
            }
        }
    }

    /**
     * The room a ranking line leaves for the name, between the rank and the Influence.
     */
    private int nameRoom(final OpenThronePayload.Standing standing, final int width)
    {
        return width - font.width(Wallet.format(standing.influence())) - 14 - 23;
    }

    private static String rank(final int place)
    {
        return place == 1 ? "1re" : place + "e";
    }

    private int edicts(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        Ui.plate(graphics, x, y, x + width, y + 66, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        graphics.drawString(font, Component.literal("Édits de l'Intendance").withStyle(ChatFormatting.BOLD), x + 6, y + 6, Palette.INK, false);
        final int cx = x + 96;
        graphics.drawString(font, "Poids de la dîme", x + 6, y + 19, Palette.MUTED, false);
        segmented(graphics, mouseX, mouseY, cx, y + 16, List.of("Clémente", "Ordinaire", "Écrasante"), state.weight(), index -> send(switch (index)
        {
            case 0 -> ThroneActionPayload.CLEMENTE;
            case 1 -> ThroneActionPayload.ORDINAIRE;
            default -> ThroneActionPayload.ECRASANTE;
        }, "", 0));

        // The colony aimed at, picked among all of them
        final List<OpenThronePayload.Standing> standings = state.standings();
        final int index = indexOf(target);
        final OpenThronePayload.Standing aimed = index < 0 ? null : standings.get(index);
        final int sy = y + 31;
        graphics.drawString(font, "Colonie visée", x + 6, sy + 3, Palette.MUTED, false);
        final boolean many = standings.size() > 1;
        final int arrowW = buttonWidth("◀");
        button(graphics, mouseX, mouseY, cx, sy, "◀", Ui.ButtonStyle.SECONDARY, many, many ? "Colonie précédente" : null,
          () -> target = standings.get((indexOf(target) + standings.size() - 1) % standings.size()).id());
        final int px = cx + arrowW + 2;
        final int pw = x + width - 6 - arrowW - 2 - px;
        Ui.plate(graphics, px, sy, px + pw, sy + 14, Palette.PAPER, Palette.RULE, Palette.PAPER);
        if (aimed == null)
        {
            graphics.drawString(font, fit("Aucune colonie", pw - 8), px + 4, sy + 3, Palette.MUTED, false);
        }
        else
        {
            final String value = Wallet.format(aimed.influence());
            final int valueX = px + pw - 4 - font.width(value);
            graphics.drawString(font, value, valueX, sy + 3, INFLUENCE_INK, false);
            Ui.influence(graphics, valueX - 10, sy + 3, 8);
            graphics.drawString(font, fit((index + 1) + ". " + aimed.name(), valueX - 14 - px - 4), px + 4, sy + 3, Palette.INK, false);
        }
        button(graphics, mouseX, mouseY, px + pw + 2, sy, "▶", Ui.ButtonStyle.SECONDARY, many, many ? "Colonie suivante" : null,
          () -> target = standings.get((indexOf(target) + 1) % standings.size()).id());

        // Favour or disgrace for that colony
        final int ry = y + 47;
        graphics.drawString(font, "Influence", x + 6, ry + 3, Palette.MUTED, false);
        int bx = cx;
        bx += button(graphics, mouseX, mouseY, bx, ry, "−", Ui.ButtonStyle.SECONDARY, influence > 1, "Maj : par 10", () -> influence = Math.max(1, influence - step())) + 2;
        final String amount = String.valueOf(influence);
        Ui.plate(graphics, bx, ry, bx + 26, ry + 14, Palette.PAPER, Palette.RULE, Palette.PAPER);
        graphics.drawString(font, amount, bx + 13 - font.width(amount) / 2, ry + 3, Palette.INK, false);
        bx += 28;
        bx += button(graphics, mouseX, mouseY, bx, ry, "+", Ui.ButtonStyle.SECONDARY, true, "Maj : par 10", () -> influence += step()) + 6;
        final String why = aimed == null ? "Aucune colonie à viser." : null;
        final String id = aimed == null ? "" : String.valueOf(aimed.id());
        bx += button(graphics, mouseX, mouseY, bx, ry, "Faveur", Ui.ButtonStyle.PRIMARY, why == null,
          why == null ? "Donne " + influence + " d'Influence à " + aimed.name() + "." : why, () -> send(ThroneActionPayload.FAVOR, id, influence)) + 3;
        button(graphics, mouseX, mouseY, bx, ry, "Disgrâce", Ui.ButtonStyle.DANGER, why == null,
          why == null ? "Retire " + influence + " d'Influence à " + aimed.name() + "." : why, () -> send(ThroneActionPayload.DISGRACE, id, influence));
        return y + 71;
    }

    private static int step()
    {
        return Screen.hasShiftDown() ? 10 : 1;
    }

    private int treasury(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final long purse = purse();
        y = hero(graphics, x, y, width, null, "TRÉSOR IMPÉRIAL", couronnes(state.treasury()), "Chacun y verse ; seuls les Intendants y prélèvent.");
        y = bigButton(graphics, mouseX, mouseY, x, y, width, purse > 0 ? "Verser mes " + couronnes(purse) : "Rien à verser", purse > 0,
          purse > 0 ? "Toutes les couronnes sur toi vont au trésor impérial." : "Tu ne portes aucune couronne.", () -> send(ThroneActionPayload.FUND, "", 0));
        y = panel(graphics, mouseX, mouseY, x, y, width, "Verser", "sur toi : " + couronnes(purse), TREASURY_AMOUNTS, amount -> notMore(amount, purse, "sur toi"),
          amount -> send(ThroneActionPayload.FUND, "", (int) Math.min(amount, Integer.MAX_VALUE)), true, amount -> "il te restera " + couronnes(purse - amount));
        if (state.intendant())
        {
            final int top = y;
            y = panel(graphics, mouseX, mouseY, x, y, width, "Prélever", null, TREASURY_AMOUNTS, amount -> notMore(amount, state.treasury(), "dans le trésor"),
              amount -> send(ThroneActionPayload.WITHDRAW, "", (int) amount), false, null);
            final String all = "Tout prélever";
            button(graphics, mouseX, mouseY, x + width - 6 - buttonWidth(all), top + 18, all, Ui.ButtonStyle.SECONDARY, state.treasury() > 0,
              state.treasury() > 0 ? null : "Le trésor est vide.", () -> send(ThroneActionPayload.WITHDRAW, "", 0));
        }
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        if (tab != 0)
        {
            return y;
        }
        y = ranking(graphics, mouseX, mouseY, x, y, width);
        return state.intendant() ? edicts(graphics, mouseX, mouseY, x, y, width) : y;
    }
}
