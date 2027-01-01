package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.client.arena.ArenaHudLayer;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The one announcement, always at the same height: the message {@link SuiviMatch} shows now, else the notice of the
 * event about to come, its seconds in big. Made smaller where the screen leaves less room above the crosshair. The edges
 * of the screen glow with an event, and when one's own head has a price ({@link #bords}, under the HUD).
 */
public final class AnnonceHud implements HudPart
{
    /** How far down the screen, as a share of its height. */
    private static final float HAUTEUR = 0.186F;
    private static final int VISEUR = 14;
    private static final float ZOOM_MS = 180;
    private static final float FONDU_MS = 400;
    private static final int HALO_TICKS = 60;

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    /** Before the markers and the plates: they keep out of it. */
    @Override
    public int order()
    {
        return -100;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
    {
        final Annonce annonce = SuiviMatch.courante();
        final Font font = Minecraft.getInstance().font;
        if (annonce != null)
        {
            annonce(graphics, font, annonce, SuiviMatch.age());
            return 0;
        }
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state != null && SuiviMatch.preavis())
        {
            preavis(graphics, font, state.event(), GimmickHudLayer.ticksLeft(state.ticksLeft()));
        }
        return 0;
    }

    private static void annonce(final GuiGraphics graphics, final Font font, final Annonce a, final long age)
    {
        final float fondu = Math.min(1F, (a.duree() - age) / FONDU_MS);
        if (fondu <= 0)
        {
            return;
        }
        final Component titre = Toile.gras(a.titre());
        final int icone = a.icone().isEmpty() ? 0 : 64;
        final float large = Toile.largeur(font, titre, 4) + icone;
        final Component sous = vide(a.sous()) ? null : a.sous();
        final Component gain = a.gain() > 0 ? Toile.gras(EtatObjectif.texte("gain", a.gain())) : null;
        // Alone under the title the gain is as big as it; beside a text it is as big as the text
        final int taille = sous == null ? 4 : 3;
        final float gainLarge = gain == null ? 0 : Toile.largeur(font, gain, taille) + 8 * taille + 8;
        final float ligne = (sous == null ? 0 : Toile.largeur(font, sous, 3)) + (sous != null && gain != null ? 24 : 0) + gainLarge;
        final int haut = ligne > 0 ? 84 : 36;
        final float u = poser(graphics, Math.max(large, ligne), haut, age < ZOOM_MS ? 1.5F - 0.5F * age / ZOOM_MS : 1F);
        bande(graphics, Math.max(large, ligne), ligne > 0 ? 104 : 64, fondu);
        IconesMatch.dessiner(graphics, a.icone(), -large / 2, -4, 4, Toile.alpha(a.couleur(), fondu));
        Toile.texte(graphics, font, titre, -large / 2 + icone, 2, 4, Toile.alpha(a.couleur(), fondu));
        float x = -ligne / 2;
        if (sous != null)
        {
            Toile.texte(graphics, font, sous, x, 48, 3, Toile.alpha(Toile.BLANC, fondu));
            x += Toile.largeur(font, sous, 3) + 24;
        }
        if (gain != null)
        {
            Toile.etoile(graphics, x, taille == 4 ? 48 : 47, 8 * taille, fondu);
            Toile.texte(graphics, font, gain, x + 8 * taille + 8, taille == 4 ? 50 : 48, taille, Toile.alpha(Toile.VIOLET, fondu));
        }
        Toile.fermer(graphics);
        couvrir(graphics, Math.max(large, ligne), haut, u);
    }

    private static void preavis(final GuiGraphics graphics, final Font font, final String id, final int ticks)
    {
        final Component titre = Toile.gras(EtatObjectif.texte("announce.event_in", SuiviMatch.nomEvenement(id)));
        final Component conseil = Component.translatableWithFallback("interregne.arena.event." + id + ".advice", "");
        final Component chiffre = Toile.gras(Component.literal(Integer.toString(Math.max(1, Objectifs.secondes(ticks)))));
        final float large = Toile.largeur(font, titre, 4) + 64;
        final float w = Math.max(large, Toile.largeur(font, conseil, 3));
        final float u = poser(graphics, w, 148, 1F);
        bande(graphics, w, 174, 1F);
        IconesMatch.dessiner(graphics, id, -large / 2, -4, 4, SuiviMatch.ORANGE);
        Toile.texte(graphics, font, titre, -large / 2 + 64, 2, 4, SuiviMatch.ORANGE);
        // The figure jumps as it changes
        final float q = (20 - (ticks - 1 + 20) % 20 - 1) / 20F;
        final float saut = q < 0.15F ? 1.4F - 0.4F * q / 0.15F : 1F;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 78, 0);
        graphics.pose().scale(saut, saut, 1);
        Toile.centre(graphics, font, chiffre, 0, -26, 8, Toile.BLANC);
        graphics.pose().popPose();
        Toile.centre(graphics, font, conseil, 0, 124, 3, Toile.BLANC);
        Toile.fermer(graphics);
        couvrir(graphics, w, 148, u);
    }

    private static boolean vide(@Nullable final Component texte)
    {
        return texte == null || texte.getString().isEmpty();
    }

    private static float haut(final GuiGraphics graphics)
    {
        // Its dark band starts 16 mock-up pixels above it
        return Math.max(graphics.guiHeight() * HAUTEUR, GimmickHudLayer.basCentre() + 17 * Toile.unite());
    }

    /** Opens the drawing at the announcement's place. Returns its unit, before the zoom. */
    private static float poser(final GuiGraphics graphics, final float large, final int hauteur, final float zoom)
    {
        final float unite = Toile.unite();
        final float place = ArenaHudLayer.crosshairPos(graphics)[1] - VISEUR - haut(graphics);
        final float u = Math.min(unite, Math.min(Math.max(place, 20) / hauteur, 0.94F * graphics.guiWidth() / large));
        Toile.ouvrir(graphics, graphics.guiWidth() / 2F, haut(graphics), Math.min(u * zoom, 0.98F * graphics.guiWidth() / large));
        return u;
    }

    private static void couvrir(final GuiGraphics graphics, final float large, final int hauteur, final float u)
    {
        final float cx = graphics.guiWidth() / 2F;
        final float top = haut(graphics);
        GimmickHudLayer.coverAnnouncement(cx - large * u / 2, top - 4 * u, cx + large * u / 2, top + hauteur * u);
    }

    /** The dark band behind the text, gone at both ends. */
    private static void bande(final GuiGraphics graphics, final float large, final int hauteur, final float fondu)
    {
        final float demi = large / 2 + 90;
        final float plein = demi * 0.64F;
        final int noir = Toile.alpha(0xC70A0705, fondu);
        final int rien = 0x0A0705;
        Toile.degrade(graphics, -demi, -16, -plein, hauteur - 16, rien, noir);
        Toile.degrade(graphics, -plein, -16, plein, hauteur - 16, noir, noir);
        Toile.degrade(graphics, plein, -16, demi, hauteur - 16, noir, rien);
    }

    /** The glowing edges, a layer of their own under the crosshair. */
    public static void bords(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || Minecraft.getInstance().options.hideGui)
        {
            return;
        }
        final Annonce annonce = SuiviMatch.courante();
        if (state.eventRunning())
        {
            if (state.inSafeZone())
            {
                return;
            }
            final int reste = GimmickHudLayer.ticksLeft(state.ticksLeft());
            final float force = SuiviMatch.preavis() ? 0.45F + 0.3F * Mth.sin(System.currentTimeMillis() % 100_000 / 143F)
              : 0.3F * halo(state.phaseTicks() - reste, reste);
            if (force > 0)
            {
                Toile.bords(graphics, 0xFF6A10, force, 0.3F);
            }
        }
        else if (annonce != null && annonce.sorte() == Annonce.Sorte.PRIME_MOI)
        {
            Toile.bords(graphics, SuiviMatch.OR, 0.22F, 0.3F);
        }
    }

    /**
     * How much an event tints the edges, 0..1: it starts, it ends, and in between the player fights without a veil.
     *
     * @param ecoule ticks since it started
     * @param reste  ticks before it ends
     */
    static float halo(final int ecoule, final int reste)
    {
        return Math.clamp(Math.max(HALO_TICKS - ecoule, reste > 0 && reste <= HALO_TICKS ? HALO_TICKS : 0) / 10F, 0F, 1F);
    }
}
