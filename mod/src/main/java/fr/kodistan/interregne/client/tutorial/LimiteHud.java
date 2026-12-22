package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.hud.InterregneHud;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Draws {@link LimiteEmpire} at the top centre, in red. Never said before the limit is crossed, and nothing holds the player back.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LimiteHud
{
    static final String TITRE  = "Tu sors des limites de\u00A0l'Empire";
    static final String TEXTE  = "Tu ne peux pas fonder de ville ici.";
    static final String MARQUE = "Hors de l'Empire";

    private static final int ROUGE  = 0xFFFF5544;
    private static final int BORD   = 0xFFB3261E;
    private static final int FOND   = 0xD0200A08;
    private static final int REFLET = 0x40FF5544;

    private static LimiteEmpire limite = new LimiteEmpire();
    private static long dernier;
    @Nullable
    private static int[] boite;
    private static boolean message;

    private LimiteHud()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tuto_limite"), LimiteHud::render);
    }

    /** What is drawn now, {x0, y0, x1, y1}, or null: the card and the arrow step aside for it. */
    @Nullable
    static int[] boite()
    {
        return boite;
    }

    /** The big message is on screen: the banners wait for it. */
    static boolean message()
    {
        return message;
    }

    /** UiShot, between two captures. */
    public static void oublier()
    {
        limite = new LimiteEmpire();
    }

    private static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        boite = null;
        message = false;
        if (minecraft.player == null || minecraft.level == null)
        {
            oublier();
            return;
        }
        final long now = Util.getMillis();
        final boolean visible = minecraft.screen == null && !minecraft.options.hideGui;
        final LimiteEmpire.Etat etat = limite.maj(ClientTutorial.guide() && !ClientTutorial.villeFondee(),
          ClientFondation.horsEmpire(minecraft.level, minecraft.player.getX(), minecraft.player.getZ()), visible ? Math.min(250, now - dernier) : 0);
        dernier = now;
        if (!visible || etat == LimiteEmpire.Etat.RIEN)
        {
            return;
        }
        // Below a banner already there
        final int[] petit = Bandeaux.boitePetit();
        final int[] grand = Bandeaux.boiteGrand();
        final int[] bandeau = petit != null ? petit : grand;
        final int top = bandeau != null ? bandeau[3] + 4 : Bandeaux.haut(minecraft);
        if (etat == LimiteEmpire.Etat.MARQUE)
        {
            // Never over the plate of a change of task (« Reviens dans l'Empire » enters at the top centre): under it
            final int[] plaque = CarteHud.boitePlaque();
            marque(g, minecraft.font, g.guiWidth(), plaque != null && plaque[1] < top + 16 ? Math.max(top, plaque[3] + 4) : top);
            return;
        }
        message = true;
        final long t = limite.lu();
        final long reste = LimiteEmpire.MESSAGE_MS - t;
        message(g, minecraft.font, g.guiWidth(), top, Math.max(0.05f, Math.min(Dessin.doux(t / 260f), Math.min(1f, reste / 450f))));
    }

    private static void marque(final GuiGraphics g, final Font font, final int width, final int top)
    {
        final int w = font.width(MARQUE) + 12;
        final int x = (width - w) / 2;
        boite = new int[] {x, top, x + w, top + 14};
        InterregneHud.roundedPlate(g, x, top, x + w, top + 14, 0xA0200A08, Dessin.alpha(BORD, 0.7f), 0x20FF5544);
        g.drawString(font, MARQUE, x + 6, top + 3, ROUGE, false);
    }

    private static void message(final GuiGraphics g, final Font font, final int width, final int top, final float alpha)
    {
        // Clear of the gold and Influence plates, top right, as the network's banner
        final double echelle = Math.max(2, Minecraft.getInstance().getWindow().getGuiScale());
        final int max = Math.min(420, width - 2 * (int) Math.ceil(82 * 2 / echelle + 5));
        final List<FormattedCharSequence> titre = font.split(Component.literal(TITRE).withStyle(ChatFormatting.BOLD), (max - 20) / 2);
        final List<FormattedCharSequence> texte = font.split(Component.literal(TEXTE), max - 20);
        int inner = 0;
        for (final FormattedCharSequence line : titre)
        {
            inner = Math.max(inner, 2 * font.width(line));
        }
        for (final FormattedCharSequence line : texte)
        {
            inner = Math.max(inner, font.width(line));
        }
        final int w = inner + 20;
        final int h = 8 + titre.size() * 19 + 2 + texte.size() * 10 + 6;
        final int x = (width - w) / 2;
        boite = new int[] {x, top, x + w, top + h};
        InterregneHud.roundedPlate(g, x, top, x + w, top + h, Dessin.alpha(FOND, alpha), Dessin.alpha(BORD, alpha), Dessin.alpha(REFLET, alpha));
        int y = top + 8;
        for (final FormattedCharSequence line : titre)
        {
            g.pose().pushPose();
            g.pose().translate((width - 2 * font.width(line)) / 2f, y, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, line, 0, 0, Dessin.alpha(ROUGE, alpha), true);
            g.pose().popPose();
            y += 19;
        }
        y += 2;
        for (final FormattedCharSequence line : texte)
        {
            g.drawString(font, line, (width - font.width(line)) / 2, y, Dessin.alpha(0xFFFFFFFF, alpha), true);
            y += 10;
        }
    }
}
