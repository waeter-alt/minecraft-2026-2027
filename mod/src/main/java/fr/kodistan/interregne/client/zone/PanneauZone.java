package fr.kodistan.interregne.client.zone;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.zone.ZoneImperiale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The sign at the top of the screen when the player walks into the city, the domain or the wide world: its name, drawn in
 * the zone's own style (the chosen proposals: « Le château », « La haie taillée », « Les cimes »). It shows while the player
 * stays in the zone, then fades out; leaving the zone hides it at once. The zone comes from the music's detector, which
 * already has the limits right.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PanneauZone
{
    /** How long the sign stays fully shown after entering, in milliseconds. */
    static final long AFFICHAGE_MS = 4000;
    /** Fade in and fade out, in milliseconds. */
    static final long FONDU_MS = 600;
    /** Top of the sign, in GUI pixels. */
    private static final int HAUT = 6;
    private static final int HAUTEUR = 28;
    private static final int MARGE_ICONE = 26;

    /** The zone seen at the last tick. */
    private static ZoneImperiale vue = ZoneImperiale.AUCUNE;
    /** The zone the sign is for. */
    private static ZoneImperiale montre = ZoneImperiale.AUCUNE;
    private static long debut;
    /** Set by {@link #apercu}: the sign stays up, fully shown. */
    private static boolean figee;

    private PanneauZone()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final ZoneImperiale zone = ClientMusic.zoneImperiale();
        if (figee || zone == vue)
        {
            return;
        }
        vue = zone;
        if (zone != ZoneImperiale.AUCUNE)
        {
            montre = zone;
            debut = System.currentTimeMillis();
        }
    }

    /**
     * Test hook for UiShot: shows the sign of {@code zone}, fully and until the next call, whatever the player's position.
     */
    public static void apercu(final ZoneImperiale zone)
    {
        vue = zone;
        montre = zone;
        figee = true;
    }

    /** Draws the sign, if the player is still in the zone it was made for and the time is not up. */
    public static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (montre == ZoneImperiale.AUCUNE || vue != montre || mc.options.hideGui || mc.level == null)
        {
            return;
        }
        final long ecoule = System.currentTimeMillis() - debut;
        if (!figee && ecoule >= AFFICHAGE_MS)
        {
            return;
        }
        final float fondu = figee ? 1F : Math.min(1F, Math.min(ecoule / (float) FONDU_MS, (AFFICHAGE_MS - ecoule) / (float) FONDU_MS));
        final int a = (int) (fondu * 255);
        if (a < 8)
        {
            return;
        }
        final Font font = mc.font;
        final String nom = montre.nom();
        final int tw = font.width(nom);
        final int largeur = Math.max(140, tw + 2 * MARGE_ICONE + 16);
        final int x0 = (graphics.guiWidth() - largeur) / 2;
        final int x1 = x0 + largeur;
        final int y0 = HAUT;
        final int y1 = HAUT + HAUTEUR;
        final Style style = Style.de(montre);

        graphics.fill(x0, y0, x1, y1, teinte(style.bord, a));
        graphics.fill(x0 + 2, y0 + 2, x1 - 2, y1 - 2, teinte(style.fond, a));
        graphics.fill(x0 + 2, y0 + 2, x1 - 2, y0 + 3, teinte(style.reflet, a));
        icone(graphics, style, x0 + MARGE_ICONE / 2 + 2, a);
        icone(graphics, style, x1 - MARGE_ICONE / 2 - 2, a);
        graphics.drawString(font, nom, x0 + (largeur - tw) / 2, y0 + (HAUTEUR - 8) / 2 + 1, teinte(style.texte, a), true);
    }

    /** One side ornament, centred on {@code cx}. */
    private static void icone(final GuiGraphics g, final Style style, final int cx, final int a)
    {
        switch (style)
        {
            case CITE ->
            {
                // Une tour aux toits rouges
                g.fill(cx - 4, HAUT + 11, cx + 4, HAUT + HAUTEUR - 4, teinte(0xFFB8B0A0, a));
                g.fill(cx - 1, HAUT + 15, cx + 1, HAUT + 19, teinte(0xFF3A2A2A, a));
                triangle(g, cx, HAUT + 4, 5, 7, teinte(0xFFC0302A, a));
                g.fill(cx - 5, HAUT + 11, cx + 5, HAUT + 12, teinte(0xFFD4AF37, a));
            }
            case DOMAINE ->
            {
                // Une haie taillée au cordeau, sur un bac de pierre
                g.fill(cx - 7, HAUT + 10, cx + 7, HAUT + HAUTEUR - 6, teinte(0xFF2E7D32, a));
                g.fill(cx - 7, HAUT + 10, cx + 7, HAUT + 12, teinte(0xFF4CAF50, a));
                g.fill(cx - 8, HAUT + HAUTEUR - 6, cx + 8, HAUT + HAUTEUR - 4, teinte(0xFF8A8A7A, a));
            }
            case VASTE_MONDE ->
            {
                // Des cimes enneigées au-dessus d'un sapin
                triangle(g, cx, HAUT + 3, 7, 13, teinte(0xFF6B7D8C, a));
                triangle(g, cx, HAUT + 8, 3, 5, teinte(0xFFEEF6FF, a));
                g.fill(cx - 6, HAUT + HAUTEUR - 6, cx + 6, HAUT + HAUTEUR - 4, teinte(0xFF1F5A2A, a));
            }
            default ->
            {
            }
        }
    }

    /** A filled triangle: its point at ({@code cx}, {@code haut}), its base {@code hauteur} rows lower. */
    private static void triangle(final GuiGraphics g, final int cx, final int haut, final int demi, final int hauteur, final int couleur)
    {
        for (int i = 0; i < hauteur; i++)
        {
            final int k = demi * (i + 1) / hauteur;
            g.fill(cx - k, haut + i, cx + k + 1, haut + i + 1, couleur);
        }
    }

    /** The colour, its alpha scaled by {@code a} (0 to 255). */
    private static int teinte(final int argb, final int a)
    {
        final int alpha = (argb >>> 24) * a / 255;
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    /** The colours of one zone's sign, ARGB. */
    private enum Style
    {
        CITE(0xFFD4AF37, 0xD83A1640, 0x66FFFFFF, 0xFFFFD86B),
        DOMAINE(0xFFB07A2A, 0xD81E3A1C, 0x55FFFFFF, 0xFFF0D890),
        VASTE_MONDE(0xFF9FB8C8, 0xD813263A, 0x55FFFFFF, 0xFFE8F4FF);

        final int bord;
        final int fond;
        final int reflet;
        final int texte;

        Style(final int bord, final int fond, final int reflet, final int texte)
        {
            this.bord = bord;
            this.fond = fond;
            this.reflet = reflet;
            this.texte = texte;
        }

        static Style de(final ZoneImperiale zone)
        {
            return switch (zone)
            {
                case CITE -> CITE;
                case DOMAINE -> DOMAINE;
                default -> VASTE_MONDE;
            };
        }
    }
}
