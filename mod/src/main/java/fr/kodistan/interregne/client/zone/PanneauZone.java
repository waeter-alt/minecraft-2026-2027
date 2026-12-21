package fr.kodistan.interregne.client.zone;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.zone.ZoneImperiale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The sign at the top of the screen when the player walks into the imperial city, the domain or the wide world. Its pixels
 * are the mockup's own ({@code .claude/manager/maquettes/panneaux-zones.html}, rendered at native size into
 * {@code textures/gui/panneau_zone_*.png}), drawn one GUI pixel per texel so the GUI scale keeps them whole. The mockup's
 * motion: slides down from above the screen with an overshoot, stays, slides back up; same durations and curve.
 * Each entry into a zone plays it once.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PanneauZone
{
    /** Rows of the texture above the sign: the chains that run off the top of the screen at rest. */
    static final int MARGE = 10;
    /** The mockup's timeline, in milliseconds: slide in, hold, slide out, pause. */
    static final int ENTREE = 700;
    static final int TENUE = 4500;
    static final int SORTIE = 800;
    static final int PAUSE = 900;

    /** The zone seen at the last tick. */
    private static ZoneImperiale vue = ZoneImperiale.AUCUNE;
    /** The zone whose sign is playing, AUCUNE when none. */
    private static ZoneImperiale joue = ZoneImperiale.AUCUNE;
    private static long debut;
    /** Set by {@link #apercu}: the sign stands at rest, for the captures. */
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
            joue = zone;
            debut = System.currentTimeMillis();
        }
    }

    /** Test hook for UiShot: the sign of {@code zone} at rest, whatever the player's position. */
    public static void apercu(final ZoneImperiale zone)
    {
        vue = zone;
        joue = zone;
        figee = true;
    }

    /** Draws the sign while it plays. */
    public static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (joue == ZoneImperiale.AUCUNE || mc.options.hideGui || mc.level == null)
        {
            return;
        }
        final Panneau panneau = Panneau.de(joue);
        final int haut;
        if (figee)
        {
            haut = 0;
        }
        else
        {
            final long ecoule = System.currentTimeMillis() - debut;
            if (ecoule >= ENTREE + TENUE + SORTIE + PAUSE)
            {
                joue = ZoneImperiale.AUCUNE;
                return;
            }
            haut = (int) Math.round(-(panneau.hauteur() + 1) * cache(Math.max(0, ecoule)));
        }
        final int x = (graphics.guiWidth() - panneau.largeur) / 2;
        // The texture's first rows (the chains above the sign) sit above the sign's own top: at rest they are off the screen
        graphics.blit(panneau.texture, x, haut - MARGE, 0F, 0F, panneau.largeur, panneau.total, panneau.largeur, panneau.total);
    }

    /** The mockup's curve: 1 hidden above the screen, 0 at rest (with an overshoot), 1 again when gone. */
    static double cache(final double t)
    {
        if (t < ENTREE)
        {
            final double u = t / ENTREE - 1;
            final double o = 1.70158;
            return 1 - (1 + (o + 1) * u * u * u + o * u * u);
        }
        if (t < ENTREE + TENUE)
        {
            return 0;
        }
        final double u = (t - ENTREE - TENUE) / SORTIE;
        return Math.min(1, u * u);
    }

    /** One sign: its texture (the mockup's canvas, MARGE rows above the sign), its width and its full height. */
    private enum Panneau
    {
        CITE(ZoneImperiale.CITE, "panneau_zone_cite.png", 190, 82),
        DOMAINE(ZoneImperiale.DOMAINE, "panneau_zone_domaine.png", 190, 84),
        VASTE(ZoneImperiale.VASTE_MONDE, "panneau_zone_vaste.png", 190, 84);

        final ZoneImperiale zone;
        final ResourceLocation texture;
        final int largeur;
        final int total;

        Panneau(final ZoneImperiale zone, final String fichier, final int largeur, final int total)
        {
            this.zone = zone;
            this.texture = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/" + fichier);
            this.largeur = largeur;
            this.total = total;
        }

        /** The sign's own height, as the mockup's {@code p.h}. */
        int hauteur()
        {
            return total - MARGE;
        }

        static Panneau de(final ZoneImperiale zone)
        {
            for (final Panneau panneau : values())
            {
                if (panneau.zone == zone)
                {
                    return panneau;
                }
            }
            return CITE;
        }
    }
}
