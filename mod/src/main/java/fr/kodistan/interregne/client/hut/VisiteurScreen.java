package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.IVisitorViewData;
import com.minecolonies.api.colony.interactionhandling.IInteractionResponseHandler;
import com.minecolonies.api.colony.jobs.IJobView;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.core.colony.interactionhandling.RecruitmentInteraction;
import com.minecolonies.core.network.messages.server.colony.InteractionClose;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A visitor of the tavern: what he says, what he asks to stay, and « Recruter ». In place of MineColonies' dialogue window,
 * whose recruiting answer it sends.
 */
public final class VisiteurScreen extends PageScreen
{
    /** The place of « recruit » among MineColonies' answers. */
    private static final int RECRUTER = 1;

    private final IVisitorViewData visiteur;
    private final IInteractionResponseHandler echange;

    private VisiteurScreen(final IVisitorViewData visiteur, final IInteractionResponseHandler echange)
    {
        super(Component.literal(visiteur.getName()), null, 320);
        preferredHeight = 136;
        this.visiteur = visiteur;
        this.echange = echange;
        echange.onOpened(Minecraft.getInstance().player);
    }

    /** Bought guards live in the towers: they take no bed from a visitor, as the server counts (RecruitmentInteractionMixin). */
    private static boolean loge(final ICitizenDataView citizen)
    {
        final IJobView job = citizen.getJobView();
        return job == null || job.getEntry() != ModJobs.knight.get() && job.getEntry() != ModJobs.archer.get();
    }

    /**
     * @return false when this visitor cannot be recruited (nothing asked for yet).
     */
    static boolean open(final IVisitorViewData visiteur)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        for (final IInteractionResponseHandler handler : visiteur.getOrderedInteractions())
        {
            if (handler instanceof RecruitmentInteraction && handler.isVisible(minecraft.level))
            {
                minecraft.setScreen(new VisiteurScreen(visiteur, handler));
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean ajustee()
    {
        return true;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        y = Ui.wrapped(graphics, font, Component.literal("« " + echange.getInquiry(minecraft.player).getString() + " »"), x, y, width, Palette.INK, 10) + 6;

        final ItemStack prix = visiteur.getRecruitCost();
        final boolean creatif = minecraft.player.isCreative();
        final int possede = minecraft.player.getInventory().countItem(prix.getItem());
        final boolean assez = creatif || possede >= prix.getCount();
        final IColonyView colony = (IColonyView) visiteur.getColony();
        final boolean place = colony.getCitizens().values().stream().filter(VisiteurScreen::loge).count() < colony.getCitizenCountLimit();
        final String verbe = "Recruter";
        final int bw = buttonWidth(verbe) + 12;
        Ui.card(graphics, x, y, width, 34, false, false, false);
        Icon.of(prix.copyWithCount(1)).draw(graphics, x + 6, y + 9, 16);
        addSlot(x + 6, y + 9, 16, prix, mouseY);
        graphics.drawString(font, Component.literal(Ui.fitBold(font, prix.getCount() + " × " + prix.getHoverName().getString(), width - bw - 46)).withStyle(ChatFormatting.BOLD),
          x + 28, y + 7, Palette.INK, false);
        graphics.drawString(font, creatif ? "Gratuit en créatif" : "Tu en as " + possede, x + 28, y + 19, assez ? Palette.MUTED : Palette.RED, false);
        final int bx = x + width - 6 - bw;
        final boolean over = Ui.inside(mouseX, mouseY, bx, y + 8, bw, Ui.BUTTON_H);
        Ui.button(graphics, font, bx, y + 8, bw, Ui.BUTTON_H, verbe, Ui.ButtonStyle.PRIMARY, assez && place, over);
        if (assez && place)
        {
            addHit(bx, y + 8, bw, Ui.BUTTON_H, () -> {
                echange.onClientResponseTriggered(RECRUTER, minecraft.player, visiteur, null);
                onClose();
            });
        }
        y += 38;
        if (!place)
        {
            y += Ui.notice(graphics, font, x, y, width, "Aucun lit libre : bâtis ou améliore une résidence.", Ui.State.WAIT) + 4;
        }
        button(graphics, mouseX, mouseY, x, y, "Voir sa fiche", Ui.ButtonStyle.SECONDARY, true, null, () -> CitizenScreen.open(visiteur, this));
        return y + 16;
    }

    @Override
    public void removed()
    {
        super.removed();
        echange.onClosed();
        new InteractionClose(visiteur.getColonyId(), visiteur.getId(), minecraft.level.dimension(), echange.getInquiry()).sendToServer();
    }
}
