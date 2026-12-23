package fr.kodistan.interregne.client.zone;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.ColonyBanner;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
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
 * The sign at the top of the screen when the player walks into the imperial city, the domain, the wide world or the
 * imperial palace (from the middle of its great stair, {@link ClientMusic#dansLePalais()}). Its pixels
 * are the mockup's own ({@code .claude/manager/maquettes/panneaux-zones.html}, rendered at native size into
 * {@code textures/gui/panneau_zone_*.png}; the palace's from {@code panneau-palais.html}, proposal A), drawn one GUI pixel per texel so the GUI scale keeps them whole. The mockup's
 * motion: slides down from above the screen with an overshoot, stays, slides back up; same durations and curve.
 * Each entry into a zone plays it once.
 * <p>
 * Never two signs at once (Duncan, 2026-12-22: a town's and « Vaste monde » over each other at login). A town's sign
 * ({@link ColonyBanner}) wins: this one is dropped when the town's comes, and never starts while the town's plays. Just
 * after joining a world it waits {@link #DELAI_CONNEXION} for the server to say whether the player stands in a town. The
 * tutorial's banners and this sign wait for each other, like the town's.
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
    /** After joining a world, how long the sign waits for a town's (the server checks every second). */
    static final int DELAI_CONNEXION = 2500;

    /** The sign of where the player stood at the last tick, null outside every zone. */
    private static Panneau vue;
    /** The sign playing, null when none. */
    private static Panneau joue;
    private static long debut;
    /** Set by {@link #apercu}: the sign stands at rest, for the captures. */
    private static boolean figee;
    /** The world the last tick saw: a new one is a login (or a change of dimension). */
    private static Object monde;
    /** When the player arrived in this world. */
    private static long arrivee;
    private static boolean inscrit;

    private PanneauZone()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (!inscrit)
        {
            inscrit = true;
            Bandeaux.attendre(PanneauZone::enCours);
        }
        final Minecraft mc = Minecraft.getInstance();
        final long maintenant = System.currentTimeMillis();
        if (mc.level != monde)
        {
            monde = mc.level;
            arrivee = maintenant;
        }
        if (figee)
        {
            return;
        }
        if (ColonyBanner.prevu())
        {
            // The town's sign holds the top of the screen
            joue = null;
        }
        else if (joue != null && maintenant >= debut && maintenant - debut < 100 && Bandeaux.occupe())
        {
            // Due now and not seen yet: it waits, out of sight, behind the tutorial's banners
            debut = maintenant + 100;
        }
        final Panneau ici = ClientMusic.dansLePalais() ? Panneau.PALAIS : Panneau.de(ClientMusic.zoneImperiale());
        if (ici == vue)
        {
            return;
        }
        vue = ici;
        if (ici != null && !ColonyBanner.prevu())
        {
            joue = ici;
            debut = Math.max(maintenant, arrivee + DELAI_CONNEXION);
        }
    }

    /** Whether the sign is on screen now (the tutorial's banners wait for it). */
    public static boolean enCours()
    {
        if (joue == null)
        {
            return false;
        }
        final long ecoule = System.currentTimeMillis() - debut;
        return figee || (ecoule >= 0 && ecoule < ENTREE + TENUE + SORTIE);
    }

    /** Test hook for UiShot: the sign of {@code zone} at rest, whatever the player's position. */
    public static void apercu(final ZoneImperiale zone)
    {
        vue = Panneau.de(zone);
        joue = vue;
        figee = true;
    }

    /** Test hook for UiShot: the palace's sign at rest. */
    public static void apercuPalais()
    {
        vue = Panneau.PALAIS;
        joue = vue;
        figee = true;
    }

    /** Draws the sign while it plays. */
    public static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Panneau panneau = joue;
        if (panneau == null || mc.options.hideGui || mc.level == null || (!figee && ColonyBanner.prevu()))
        {
            return;
        }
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
                joue = null;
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
        VASTE(ZoneImperiale.VASTE_MONDE, "panneau_zone_vaste.png", 190, 84),
        PALAIS(ZoneImperiale.CITE, "panneau_zone_palais.png", 190, 84);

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

        /** The sign of a zone, null for AUCUNE; the palace, inside the city, is never found here. */
        static Panneau de(final ZoneImperiale zone)
        {
            for (final Panneau panneau : values())
            {
                if (panneau.zone == zone && panneau != PALAIS)
                {
                    return panneau;
                }
            }
            return null;
        }
    }
}
