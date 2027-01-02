package fr.kodistan.interregne.client.arena.builds;

import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.ArenaBuildActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * « Reprendre mon équipement » over the player's inventory, anywhere in the arena while a build is worn
 * (docs/oneshot/arenes-combat-conception.md, 6.5). Its tooltip says where to get a build back: away from the counter,
 * the gesture is not undone on the spot.
 */
public final class BoutonInventaire extends AbstractWidget
{
    private static final int ECART = 3;

    private final InventoryScreen ecran;

    private BoutonInventaire(final InventoryScreen ecran)
    {
        super(0, 0, 0, Ui.BUTTON_H, Component.translatable("interregne.arena.builds.resume"));
        this.ecran = ecran;
        setWidth(Minecraft.getInstance().font.width(getMessage()) + 16);
        placer();
    }

    public static void onInit(final ScreenEvent.Init.Post event)
    {
        if (event.getScreen() instanceof InventoryScreen ecran)
        {
            event.addListener(new BoutonInventaire(ecran));
        }
    }

    /** The recipe book pushes the window aside without a new init. */
    private void placer()
    {
        setX(ecran.getGuiLeft() + (ecran.getXSize() - width) / 2);
        setY(Math.max(2, ecran.getGuiTop() - height - ECART));
    }

    @Override
    protected void renderWidget(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick)
    {
        if (!EcranBuilds.sousBuild())
        {
            return;
        }
        placer();
        final boolean sur = Ui.inside(mouseX, mouseY, getX(), getY(), width, height);
        Ui.button(g, Minecraft.getInstance().font, getX(), getY(), width, height, getMessage().getString(), Ui.ButtonStyle.SECONDARY, true, sur);
        if (sur)
        {
            ecran.setTooltipForNextRenderPass(Component.translatable("interregne.arena.builds.resume.hint"));
        }
    }

    @Override
    public boolean isMouseOver(final double mouseX, final double mouseY)
    {
        return EcranBuilds.sousBuild() && super.isMouseOver(mouseX, mouseY);
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        return EcranBuilds.sousBuild() && super.clicked(mouseX, mouseY);
    }

    @Override
    public void onClick(final double mouseX, final double mouseY)
    {
        PacketDistributor.sendToServer(ArenaBuildActionPayload.retirer());
    }

    @Override
    protected void updateWidgetNarration(final NarrationElementOutput narration)
    {
        defaultButtonNarrationText(narration);
    }
}
