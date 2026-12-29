package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.conseils.Cartes;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * « Prends ton sceptre. » (R56, mock-up {@code barre.html}): a gold arrow bouncing over the slot of the hotbar that really
 * holds the wand, and a gold frame around it. Only while the card says so; gone once the wand is in hand.
 */
public final class FlecheSceptreHud
{
    private static final int OR = 0xF2B430;
    private static final int BORD = 0xFF5A3A10;
    /** Radians a second: arrow and frame beat together. */
    private static final float RYTHME = 5;

    private FlecheSceptreHud()
    {
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null || minecraft.player.isSpectator()
              || !Cartes.FONDER_ICI.equals(CarteHud.consigneAffichee()) || !Cartes.DANS_LA_BARRE.equals(ClientTutorial.faitsFondation().get(Cartes.SCEPTRE)))
        {
            return;
        }
        final int place = GesteHud.caseDuSceptre(minecraft);
        if (place >= 0)
        {
            dessiner(g, g.guiWidth() / 2 - 91 + place * 20, g.guiHeight() - 22, Util.getMillis());
        }
    }

    /** (x0, y0): the slot's corner; it is 22 wide with its edges. */
    private static void dessiner(final GuiGraphics g, final int x0, final int y0, final long now)
    {
        final float battement = Mth.sin((float) (now % 1_000_000L / 1000.0 * RYTHME));
        final int cadre = (int) ((0.55f + 0.45f * battement) * 255) << 24 | OR;
        g.fill(x0, y0, x0 + 22, y0 + 2, cadre);
        g.fill(x0, y0 + 20, x0 + 22, y0 + 22, cadre);
        g.fill(x0, y0 + 2, x0 + 2, y0 + 20, cadre);
        g.fill(x0 + 20, y0 + 2, x0 + 22, y0 + 20, cadre);

        final int cx = x0 + 11;
        // The base of its head; its tip is 9 lower
        final int y = y0 - 16;
        g.pose().pushPose();
        g.pose().translate(0, battement * 7 / 3f, 0);
        g.fill(cx - 5, y - 12, cx + 5, y, BORD);
        for (int i = -1; i <= 9; i++)
        {
            final int demi = 10 - Math.max(i, 0);
            g.fill(cx - demi, y + i, cx + demi, y + i + 1, BORD);
        }
        g.fill(cx - 4, y - 11, cx + 4, y, 0xFF000000 | OR);
        for (int i = 0; i < 9; i++)
        {
            g.fill(cx - 9 + i, y + i, cx + 9 - i, y + i + 1, 0xFF000000 | OR);
        }
        g.pose().popPose();
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Calque
    {
        private Calque()
        {
        }

        @SubscribeEvent
        public static void onRegisterLayers(final RegisterGuiLayersEvent event)
        {
            // Over the food bar, which its tip touches
            event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tuto_fleche_sceptre"), FlecheSceptreHud::render);
        }
    }
}
