package fr.kodistan.interregne.client.zone;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.ColonyBanner;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.consigne.ConsigneMise;
import fr.kodistan.interregne.zone.ZoneImperiale;
import net.minecraft.Util;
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
 * Each entry into a zone plays it once. It never covers the tutorial's quest card nor its central plate: it waits for a
 * change of task to end, and hangs beside or under the card, or the card steps aside for it ({@link #place}).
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
    /** Not started yet: just arrived in the world, or a banner or a change of task held the screen when the zone was entered. */
    private static boolean attend;
    /** Where this play hangs, {x, y}; kept for the whole play once moved, the sign never jumps back. */
    private static int[] accroche;
    /** No free place on this screen: the quest card steps aside until the sign has gone. */
    private static boolean carteCede;
    /** The world the last tick saw: a new one is a login (or a change of dimension). */
    private static Object monde;
    /** When the player arrived in this world. */
    private static long arrivee;

    private PanneauZone()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        // Bandeaux asks enCours() itself before it starts a banner: nothing to register here
        final Minecraft mc = Minecraft.getInstance();
        final long maintenant = Util.getMillis();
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
        if ((joue == Panneau.VASTE || joue == Panneau.DOMAINE) && enVille(mc))
        {
            // A town's land is neither the wide world nor the domain, wherever the reading of the zone started (back from a death, a login)
            joue = null;
        }
        final Panneau ici = ClientMusic.dansLePalais() ? Panneau.PALAIS : Panneau.de(ClientMusic.zoneImperiale());
        if (ici == vue)
        {
            return;
        }
        vue = ici;
        // The tutorial's captures move the player from zone to zone: no sign of its own over them
        if (ici != null && !ColonyBanner.prevu() && !fr.kodistan.interregne.client.dev.TutoShots.enCours())
        {
            joue = ici;
            // Just after a login the server has yet to say whether the player stands in a town
            debut = Math.max(maintenant, arrivee + DELAI_CONNEXION);
            attend = debut > maintenant || Bandeaux.occupe();
            accroche = null;
            carteCede = false;
        }
    }

    private static boolean enVille(final Minecraft mc)
    {
        return mc.player != null && mc.level != null
                 && com.minecolonies.api.colony.IColonyManager.getInstance().getIColony(mc.level, mc.player.blockPosition()) != null;
    }

    /** Whether the sign is on screen now: the tutorial's banners and its change of task wait for it, as it waits for them. */
    public static boolean enCours()
    {
        return joue != null && !figee && !attend && Util.getMillis() - debut < ENTREE + TENUE + SORTIE;
    }

    /** Whether the quest card is to step aside at this frame: the sign found no place clear of it. */
    public static boolean carteCede()
    {
        return carteCede && (figee || enCours());
    }

    /** Where the sign was drawn at this frame, {x0, y0, x1, y1}, or null (the captures' check of the quest card). */
    @org.jetbrains.annotations.Nullable
    public static int[] boite()
    {
        return boite;
    }

    private static int[] boite;

    /** Test hook for UiShot: the sign held by {@link #apercu} goes. */
    public static void relacher()
    {
        figee = false;
        joue = null;
        carteCede = false;
        accroche = null;
    }

    /** Test hook for UiShot: the sign of {@code zone} at rest, whatever the player's position. */
    public static void apercu(final ZoneImperiale zone)
    {
        vue = Panneau.de(zone);
        joue = vue;
        figee = true;
        accroche = null;
        carteCede = false;
    }

    /** Test hook for UiShot: the palace's sign at rest. */
    public static void apercuPalais()
    {
        vue = Panneau.PALAIS;
        joue = vue;
        figee = true;
        accroche = null;
        carteCede = false;
    }

    /** Draws the sign while it plays. */
    public static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Panneau panneau = joue;
        boite = null;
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
            if (attend)
            {
                if (Util.getMillis() < debut || Bandeaux.occupe())
                {
                    return;
                }
                attend = false;
                debut = Util.getMillis();
            }
            final long ecoule = Util.getMillis() - debut;
            if (ecoule >= ENTREE + TENUE + SORTIE + PAUSE)
            {
                joue = null;
                return;
            }
            haut = (int) Math.round(-(panneau.hauteur() + 1) * cache(Math.max(0, ecoule)));
        }
        final int[] p = place(graphics.guiWidth(), graphics.guiHeight(), panneau.largeur, panneau.hauteur());
        // The texture's first rows (the chains above the sign) sit above the sign's own top: at rest they are off the screen,
        // or cut at the line the sign hangs from when it hangs under the card
        if (p[1] > 0)
        {
            graphics.enableScissor(0, p[1], graphics.guiWidth(), graphics.guiHeight());
        }
        graphics.blit(panneau.texture, p[0], p[1] + haut - MARGE, 0F, 0F, panneau.largeur, panneau.total, panneau.largeur, panneau.total);
        boite = new int[] {p[0], p[1], p[0] + panneau.largeur, Math.max(p[1], p[1] + haut + panneau.hauteur())};
        if (p[1] > 0)
        {
            graphics.disableScissor();
        }
    }

    /**
     * Where the sign hangs, {x, y}: the top centre, or clear of the tutorial's card and plate. Once moved it stays there for
     * the play; with no free place it keeps the top centre and the card steps aside.
     */
    private static int[] place(final int width, final int height, final int w, final int h)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final int[] centre = {(width - w) / 2, 0};
        if (carteCede)
        {
            return new int[] {centre[0], fr.kodistan.interregne.client.tutorial.Bandeaux.sousLesBarres(minecraft)};
        }
        final int[] ici = accroche != null ? accroche : centre;
        final int[] libre = ConsigneMise.degager(fr.kodistan.interregne.client.tutorial.Bandeaux.sousQuoiPendre(minecraft), ici[0], w, h, CarteHud.droiteLibre(), height);
        if (libre == null)
        {
            carteCede = true;
            return new int[] {centre[0], fr.kodistan.interregne.client.tutorial.Bandeaux.sousLesBarres(minecraft)};
        }
        if (libre != null && (libre[0] != centre[0] || libre[1] != 0))
        {
            accroche = libre;
        }
        return accroche != null ? accroche : centre;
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
