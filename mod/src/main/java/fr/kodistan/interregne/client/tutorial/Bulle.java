package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The tutorial's bubble on a screen (conception tuto-refonte 3.3): a parchment with one sentence, a small ✕ in its corner,
 * « Compris » for a bubble that points at nothing, a gold frame breathing on the target and a bouncing arrow. Opaque, and
 * <b>the same under the mouse</b>: nothing here reads the mouse. Placed by {@link BubblePlacement}: never on its target.
 * <p>
 * ✕ turns the sentence into « Passer le tutoriel ? » [Continuer] [Passer]. A click on the bubble's body sends it to another
 * side, so whatever it covers can always be reached; it never goes through to what is under it.
 */
public final class Bulle
{
    public static final int PAD_X     = 7;
    public static final int PAD_Y     = 6;
    public static final int LIGNE     = 10;
    public static final int CROIX     = 7;
    /** Room kept on the right of the text for the ✕. */
    public static final int CROIX_PLACE = 8;
    public static final int BOUTON_H  = 14;
    public static final int VOILE     = 0x4C000000;
    public static final int FLECHE    = 16;
    public static final int FLECHE_MIN = 10;
    private static final int FLECHE_GAP = 4;
    private static final int REBOND   = 3;
    /** How long the bubble takes to appear. */
    public static final long APPARITION_MS = 180;

    public static final String COMPRIS   = "Compris";
    public static final String QUESTION  = "Passer le tutoriel ?";
    public static final String CONTINUER = "Continuer";
    public static final String PASSER    = "Passer";
    public static final String DEFILER   = "Fais défiler : ";
    public static final String PLUS_BAS  = "Plus bas : ";
    public static final String PLUS_HAUT = "Plus haut : ";

    private Bulle()
    {
    }

    /**
     * What the bubble has, measured: the sentence's lines, the small line's, the row of buttons.
     */
    public record Mesure(int lignes, int petites, boolean boutons, boolean titre, boolean etage)
    {
        public Mesure(final int lignes, final int petites, final boolean boutons)
        {
            this(lignes, petites, boutons, false, false);
        }
    }

    /** Room of a link above the main button, when the two do not fit side by side. */
    public static final int ETAGE = 12;

    /**
     * The bubble's height: padding, the sentence, the small line, the buttons. Pure, shared by the drawing and the tests.
     */
    public static int hauteur(final Mesure m)
    {
        return PAD_Y + (m.titre() ? LIGNE : 0) + Math.max(1, m.lignes()) * LIGNE + (m.petites() > 0 ? 2 + m.petites() * LIGNE : 0) + (m.boutons() ? 4 + BOUTON_H : 0) + (m.etage() ? ETAGE : 0) + PAD_Y - 2;
    }

    /**
     * The width the text wraps at inside a bubble this wide.
     */
    public static int interieur(final int largeur)
    {
        return largeur - 2 * PAD_X - CROIX_PLACE;
    }

    /**
     * What was drawn, for the clicks: the bubble and its buttons (null when absent), and the frame's target.
     */
    public record Rendu(@Nullable Box bulle, @Nullable Box croix, @Nullable Box compris, @Nullable Box continuer, @Nullable Box passer,
                        @Nullable Box cible, @Nullable BubblePlacement.Placement placement, boolean surCible, List<String> lignes, @Nullable Box lien,
                        @Nullable Box bouton)
    {
        public static final Rendu RIEN = new Rendu(null, null, null, null, null, null, null, false, List.of(), null, null);
    }

    /**
     * Draws the tip over the screen.
     *
     * @param panel     the window's sheet, or null
     * @param occupe    what a screen without window draws over the world, kept off when possible
     * @param eviter    the box of the bubble before a click on its body sent it elsewhere, or null
     * @param voile     whether to darken the rest
     * @param confirmer the ✕ was clicked: « Passer le tutoriel ? »
     * @param depuis    ms since this tip appeared (its animation)
     */
    public static Rendu dessiner(final GuiGraphics g, final Font font, final int width, final int height, final Conseil conseil, @Nullable final Box panel,
      final List<Box> occupe, @Nullable final Box eviter, final boolean voile, final boolean confirmer, final long depuis, final long now)
    {
        return dessiner(g, font, width, height, conseil, panel, occupe, eviter, voile, confirmer, depuis, now, null, 0);
    }

    /**
     * The same at a place the caller chose.
     *
     * @param impose     where the bubble goes, or null to look for the best place
     * @param coteImpose the side the arrow comes from then (0 right, 1 left, 2 below, 3 above)
     */
    static Rendu dessiner(final GuiGraphics g, final Font font, final int width, final int height, final Conseil conseil, @Nullable final Box panel,
      final List<Box> occupe, @Nullable final Box eviter, final boolean voile, final boolean confirmer, final long depuis, final long now,
      @Nullable final BubblePlacement.Placement impose, final int coteImpose)
    {
        final Anchors.Rect rect = conseil.cible() == null ? null : conseil.cible().resoudre();
        final float entree = Dessin.doux(depuis / (float) APPARITION_MS);
        Box target = null;
        Box core = null;
        Box arrowBox = null;
        // The arrow of a visible target: drawn once the bubble is placed, from the side that faces it
        Anchors.Rect cible = null;
        int cote = -1;
        String texte = conseil.texte();
        if (rect != null && rect.hidden() == 0)
        {
            final int x0 = Math.max(0, rect.x() - 2);
            final int y0 = Math.max(0, rect.y() - 2);
            final int x1 = Math.min(width, rect.x() + rect.width() + 2);
            final int y1 = Math.min(height, rect.y() + rect.height() + 2);
            if (voile)
            {
                final int shade = Dessin.alpha(VOILE, entree);
                g.fill(0, 0, width, y0, shade);
                g.fill(0, y1, width, height, shade);
                g.fill(0, y0, x0, y1, shade);
                g.fill(x1, y0, width, y1, shade);
            }
            Dessin.cadre(g, x0, y0, x1, y1, now, entree);
            target = box(rect);
            if (conseil.fleche())
            {
                cible = rect;
                cote = cote(rect, width, height, panel);
                arrowBox = Box.of(boiteFleche(rect, cote, width, height));
            }
            final Anchors.Rect c = conseil.ancre() == null ? null : Anchors.core(conseil.ancre());
            core = c == null ? null : box(c);
        }
        else if (rect != null)
        {
            // Scrolled out of its area: point at the edge it hides behind
            // What is looked for, and which way (naif-1b, 027-029: « Fais défiler. », towards what? five notches too far)
            final String nom = Anchors.nom(conseil.ancre());
            texte = nom != null ? (rect.hidden() < 0 ? PLUS_HAUT : PLUS_BAS) + nom + "."
                      : texte == null ? DEFILER.substring(0, DEFILER.length() - 3) + "." : DEFILER + lower(texte);
            final int side = rect.hidden() < 0 ? 2 : 3;
            fleche(g, rect, side, rebond(now), width, height, entree);
            cible = null;
            target = box(rect);
            arrowBox = Box.of(boiteFleche(rect, side, width, height));
        }
        else if (voile && conseil.cible() == null && texte != null)
        {
            g.fill(0, 0, width, height, Dessin.alpha(VOILE, entree * 0.6f));
        }
        if (texte == null && !confirmer)
        {
            // A frame alone: its arrow from the first side that hides no other target, or none (the frame is enough)
            final Libre libre = cible == null ? null : coteLibre(cible, width, height, cote);
            if (libre != null)
            {
                fleche(g, libre.rect(), libre.side(), rebond(now), width, height, entree);
            }
            return new Rendu(null, null, null, null, null, target, null, false, List.of(), null, null);
        }
        final List<Box> busy = new ArrayList<>(occupe);
        if (eviter != null)
        {
            busy.add(eviter);
        }
        if (cible != null)
        {
            // The buttons beside the target stay visible whenever another place exists
            busy.addAll(voisins(cible, width, height));
        }
        final String phrase = confirmer ? QUESTION : texte;
        final String petit = confirmer ? null : conseil.petit();
        final Conseil.Choix choix = confirmer ? null : conseil.choix();
        final boolean boutons = confirmer || conseil.compris() || choix != null;
        final boolean titre = choix != null && !choix.titre().isEmpty();
        BubblePlacement.Placement at = impose;
        if (impose != null)
        {
            cote = coteImpose;
        }
        else if (cible != null)
        {
            // First the bubble where it fits best, then the arrow on the target's side that faces it, so the two read as one
            final BubblePlacement.Placement libre = BubblePlacement.placeSized(new BubblePlacement.Scene(width, height, target, core, null, panel, busy),
              w -> hauteur(mesure(font, phrase, petit, boutons, choix, w)));
            final int face = libre == null ? -1 : face(cible, libre.box(), voisins(cible, width, height), width, height);
            if (face >= 0)
            {
                at = libre;
                cote = face;
            }
        }
        if (at == null && cible != null)
        {
            // Each side for the arrow, the window's nearest edge first: the first whose bubble lands on that same side
            final List<Box> voisins = voisins(cible, width, height);
            final int[] sides = {cote, 0, 1, 2, 3};
            for (final int side : sides)
            {
                final Box fleche = Box.of(boiteFleche(cible, side, width, height));
                if (taille(cible, side, width, height) <= 0 || voisins.stream().anyMatch(fleche::intersects))
                {
                    continue;
                }
                final BubblePlacement.Placement p = BubblePlacement.placeSized(new BubblePlacement.Scene(width, height, target, core, fleche, panel, busy),
                  w -> hauteur(mesure(font, phrase, petit, boutons, choix, w)));
                if (p != null && duCote(cible, p.box(), side))
                {
                    at = p;
                    cote = side;
                    arrowBox = fleche;
                    break;
                }
            }
        }
        if (at == null)
        {
            final BubblePlacement.Scene scene = new BubblePlacement.Scene(width, height, target, core, arrowBox, panel, busy);
            at = BubblePlacement.placeSized(scene, w -> hauteur(mesure(font, phrase, petit, boutons, choix, w)));
        }
        if (cible != null)
        {
            fleche(g, cible, cote, rebond(now), width, height, entree);
        }
        final boolean surCible = at == null;
        if (at == null)
        {
            final int w = Math.min(BubblePlacement.WIDTHS[BubblePlacement.WIDTHS.length - 1], width - 2 * BubblePlacement.MARGIN);
            at = new BubblePlacement.Placement(BubblePlacement.MARGIN, BubblePlacement.MARGIN, w, hauteur(mesure(font, phrase, petit, boutons, choix, w)), 1,
              BubblePlacement.Way.ANYWHERE, false);
        }
        final int x = at.x();
        final int y = at.y();
        final int bw = at.width();
        final int bh = at.height();
        final int inner = interieur(bw);

        g.pose().pushPose();
        // Appears with a short rise and a slight growth from its centre
        final float grow = 0.94f + 0.06f * entree;
        g.pose().translate(x + bw / 2f, y + bh / 2f + (1 - entree) * 4, 0);
        g.pose().scale(grow, grow, 1);
        g.pose().translate(-(x + bw / 2f), -(y + bh / 2f), 0);
        Dessin.parchemin(g, x, y, x + bw, y + bh, conseil.alerte());
        // A gold thread along the top: the tutorial's mark, the same on every bubble
        g.fill(x + 3, y + 2, x + bw - 3, y + 3, Dessin.alpha(Dessin.GOLD_DARK, 0.55f));

        final int ink = Dessin.alpha(conseil.alerte() ? 0xFF6E1A1A : Palette.INK, Math.max(0.3f, entree));
        final int muted = Dessin.alpha(Palette.MUTED, Math.max(0.3f, entree));
        int ty = y + PAD_Y;
        final List<String> drawn = new ArrayList<>();
        if (titre)
        {
            g.drawString(font, choix.titre(), x + PAD_X, ty, muted, false);
            ty += LIGNE;
        }
        for (final FormattedCharSequence line : font.split(Component.literal(Dessin.insecables(phrase)), inner))
        {
            g.drawString(font, line, x + PAD_X, ty, ink, false);
            drawn.add(text(line));
            ty += LIGNE;
        }
        if (petit != null)
        {
            ty += 2;
            for (final FormattedCharSequence line : font.split(Component.literal(Dessin.insecables(petit)), inner))
            {
                g.drawString(font, line, x + PAD_X, ty, muted, false);
                drawn.add(text(line));
                ty += LIGNE;
            }
        }
        // ✕, discreet, in the corner
        final Box croix = new Box(x + bw - CROIX - 4, y + 4, CROIX, CROIX);
        croix(g, croix, muted);

        Box compris = null;
        Box continuer = null;
        Box passer = null;
        Box lien = null;
        Box principal = null;
        if (boutons)
        {
            final int by = y + bh - PAD_Y + 2 - BOUTON_H;
            if (choix != null)
            {
                // The mock-up's pair: the link on the left, underlined, the main button on the right
                final int bw2 = largeurBouton(font, choix);
                principal = new Box(x + bw - PAD_X - bw2, by, bw2, BOUTON_H);
                bouton(g, font, principal, choix.bouton(), true);
                final int lw = font.width(choix.lien());
                // Too narrow for both on one row: the link goes just above the button's row
                final int ly = coteACote(font, choix, bw) ? by : by - ETAGE;
                lien = new Box(x + PAD_X - 2, ly, lw + 4, BOUTON_H);
                g.drawString(font, choix.lien(), x + PAD_X, ly + 3, ink, false);
                g.fill(x + PAD_X, ly + 12, x + PAD_X + lw, ly + 13, muted);
            }
            else if (confirmer)
            {
                final int pw = font.width(PASSER) + 12;
                final int cw = font.width(CONTINUER) + 12;
                passer = new Box(x + bw - PAD_X - pw, by, pw, BOUTON_H);
                continuer = new Box(passer.x() - 4 - cw, by, cw, BOUTON_H);
                bouton(g, font, passer, PASSER, false);
                bouton(g, font, continuer, CONTINUER, true);
            }
            else
            {
                final int w = font.width(COMPRIS) + 12;
                compris = new Box(x + bw - PAD_X - w, by, w, BOUTON_H);
                bouton(g, font, compris, COMPRIS, true);
            }
        }
        g.pose().popPose();
        return new Rendu(at.box(), croix.grow(2), compris, continuer, passer, target, at, surCible, drawn, lien, principal);
    }

    /**
     * The sentence's, small line's and buttons' measure for a bubble this wide.
     */
    static Mesure mesure(final Font font, final String phrase, @Nullable final String petit, final boolean boutons, @Nullable final Conseil.Choix choix,
      final int largeur)
    {
        final int inner = interieur(largeur);
        return new Mesure(font.split(Component.literal(Dessin.insecables(phrase)), inner).size(), petit == null ? 0 : font.split(Component.literal(Dessin.insecables(petit)), inner).size(), boutons,
          choix != null && !choix.titre().isEmpty(), choix != null && !coteACote(font, choix, largeur));
    }

    /** The main button's width in a bubble with a choice. */
    static int largeurBouton(final Font font, final Conseil.Choix choix)
    {
        return Math.max(48, font.width(choix.bouton()) + 12);
    }

    /** Whether the link and the main button fit side by side in a bubble this wide. */
    static boolean coteACote(final Font font, final Conseil.Choix choix, final int largeur)
    {
        return font.width(choix.lien()) + 10 + largeurBouton(font, choix) <= largeur - 2 * PAD_X;
    }

    private static String text(final FormattedCharSequence line)
    {
        final StringBuilder out = new StringBuilder();
        line.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    private static String lower(final String text)
    {
        return text.isEmpty() ? text : Character.toLowerCase(text.charAt(0)) + text.substring(1);
    }

    private static void croix(final GuiGraphics g, final Box b, final int color)
    {
        for (int i = 0; i < CROIX; i++)
        {
            g.fill(b.x() + i, b.y() + i, b.x() + i + 1, b.y() + i + 1, color);
            g.fill(b.x() + CROIX - 1 - i, b.y() + i, b.x() + CROIX - i, b.y() + i + 1, color);
        }
    }

    private static void bouton(final GuiGraphics g, final Font font, final Box b, final String label, final boolean principal)
    {
        if (principal)
        {
            fr.kodistan.interregne.client.hud.InterregneHud.roundedPlate(g, b.x(), b.y(), b.right(), b.bottom(), Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            g.drawString(font, label, b.x() + (b.width() - font.width(label)) / 2, b.y() + 3, Palette.GREEN_TEXT, false);
        }
        else
        {
            fr.kodistan.interregne.client.hud.InterregneHud.roundedPlate(g, b.x(), b.y(), b.right(), b.bottom(), Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
            g.drawString(font, label, b.x() + (b.width() - font.width(label)) / 2, b.y() + 3, Palette.INK, false);
        }
    }

    // --- The arrow ---

    private static int rebond(final long now)
    {
        return Math.round(REBOND * (0.5f + 0.5f * Mth.sin(now / 160f)));
    }

    static Box box(final Anchors.Rect rect)
    {
        return new Box(rect.x(), rect.y(), rect.width(), rect.height());
    }

    /**
     * Where the arrow comes from (0 right, 1 left, 2 below, 3 above): from the window's edge closest to the target, so it
     * crosses as little of the window as possible; without a window, the side with the most room.
     */
    /**
     * The side of the target that faces the bubble (0 right, 1 left, 2 below, 3 above), if the arrow fits there without
     * touching the bubble; -1 otherwise.
     */
    static int face(final Anchors.Rect rect, final Box bulle, final List<Box> voisins, final int width, final int height)
    {
        final int dy = bulle.centerY() - (rect.y() + rect.height() / 2);
        final int[] order;
        if (bulle.x() >= rect.x() + rect.width())
        {
            order = dy > 0 && bulle.y() >= rect.y() + rect.height() ? new int[] {0, 2} : dy < 0 && bulle.bottom() <= rect.y() ? new int[] {0, 3} : new int[] {0};
        }
        else if (bulle.right() <= rect.x())
        {
            order = dy > 0 && bulle.y() >= rect.y() + rect.height() ? new int[] {1, 2} : dy < 0 && bulle.bottom() <= rect.y() ? new int[] {1, 3} : new int[] {1};
        }
        else
        {
            order = new int[] {dy >= 0 ? 2 : 3};
        }
        for (final int side : order)
        {
            final Box fleche = Box.of(boiteFleche(rect, side, width, height));
            if (taille(rect, side, width, height) > 0 && !fleche.intersects(bulle) && voisins.stream().noneMatch(fleche::intersects))
            {
                return side;
            }
        }
        return -1;
    }

    /**
     * The other targets marked this frame beside this one (the next category, the next card): the arrow keeps off them.
     * A zone holding the target, or held by it, or as big as a screen's area, is not a neighbour.
     */
    private static List<Box> voisins(final Anchors.Rect rect, final int width, final int height)
    {
        final Box t = box(rect);
        final List<Box> out = new ArrayList<>();
        for (final Anchors.Rect r : Anchors.all().values())
        {
            final Box b = box(r);
            // A whole area (a list, a column) is no neighbour: only things of a target's size
            if (r.hidden() == 0 && !contient(b, t) && !contient(t, b) && b.width() * b.height() <= width * height / 12)
            {
                out.add(b);
            }
        }
        return out;
    }

    /** Where an arrow hides nothing: the side, and the part of the target it points at. */
    record Libre(Anchors.Rect rect, int side)
    {
    }

    /**
     * The first side free of neighbours, the preferred one first. Above or below a wide target the arrow may also stand
     * at a third of it, rather than leave for another side.
     */
    @Nullable
    private static Libre coteLibre(final Anchors.Rect rect, final int width, final int height, final int prefere)
    {
        return coteLibre(rect, voisins(rect, width, height), width, height, prefere);
    }

    @Nullable
    static Libre coteLibre(final Anchors.Rect rect, final List<Box> voisins, final int width, final int height, final int prefere)
    {
        for (final int side : new int[] {prefere, 0, 1, 2, 3})
        {
            final int tiers = rect.width() / 3;
            final List<Anchors.Rect> parts = side < 2 || tiers < FLECHE ? List.of(rect)
              : List.of(rect, new Anchors.Rect(rect.x() + rect.width() - tiers, rect.y(), tiers, rect.height(), 0),
                new Anchors.Rect(rect.x(), rect.y(), tiers, rect.height(), 0));
            for (final Anchors.Rect part : parts)
            {
                final Box fleche = Box.of(boiteFleche(part, side, width, height));
                if (taille(part, side, width, height) > 0 && voisins.stream().noneMatch(fleche::intersects))
                {
                    return new Libre(part, side);
                }
            }
        }
        return null;
    }

    private static boolean duCote(final Anchors.Rect rect, final Box bulle, final int side)
    {
        return switch (side)
        {
            case 0 -> bulle.x() >= rect.x() + rect.width();
            case 1 -> bulle.right() <= rect.x();
            case 2 -> bulle.y() >= rect.y() + rect.height();
            default -> bulle.bottom() <= rect.y();
        };
    }

    private static boolean contient(final Box a, final Box b)
    {
        return a.x() <= b.x() && a.y() <= b.y() && a.right() >= b.right() && a.bottom() >= b.bottom();
    }

    static int cote(final Anchors.Rect rect, final int width, final int height, @Nullable final Box panel)
    {
        if (panel != null && rect.x() >= panel.x() && rect.y() >= panel.y() && rect.x() + rect.width() <= panel.right()
              && rect.y() + rect.height() <= panel.bottom())
        {
            final int[] gap = {panel.right() - (rect.x() + rect.width()), rect.x() - panel.x(), panel.bottom() - (rect.y() + rect.height()), rect.y() - panel.y()};
            int best = -1;
            for (int i = 0; i < gap.length; i++)
            {
                if (taille(rect, i, width, height) > 0 && (best < 0 || gap[i] < gap[best]))
                {
                    best = i;
                }
            }
            if (best >= 0)
            {
                return best;
            }
        }
        final int[] room = {width - (rect.x() + rect.width()), rect.x(), 2 * (height - (rect.y() + rect.height())), 2 * rect.y()};
        int best = 0;
        for (int i = 1; i < room.length; i++)
        {
            if (room[i] > room[best])
            {
                best = i;
            }
        }
        return best;
    }

    private static int place(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        return switch (side)
        {
            case 0 -> width - (rect.x() + rect.width());
            case 1 -> rect.x();
            case 2 -> height - (rect.y() + rect.height());
            default -> rect.y();
        };
    }

    static int taille(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        final int room = place(rect, side, width, height);
        if (room >= FLECHE_GAP + FLECHE + REBOND + 1)
        {
            return FLECHE;
        }
        final int squeezed = Math.min(FLECHE, room + 2 - REBOND - 1);
        return squeezed >= FLECHE_MIN ? squeezed : 0;
    }

    private static int[] centre(final Anchors.Rect rect, final int side, final int size, final int bounce)
    {
        final int reach = (size >= FLECHE ? FLECHE_GAP : -2) + size / 2 + bounce;
        return switch (side)
        {
            case 0 -> new int[] {rect.x() + rect.width() + reach, rect.centerY()};
            case 1 -> new int[] {rect.x() - reach, rect.centerY()};
            case 2 -> new int[] {rect.centerX(), rect.y() + rect.height() + reach};
            default -> new int[] {rect.centerX(), rect.y() - reach};
        };
    }

    static int[] boiteFleche(final Anchors.Rect rect, final int side, final int width, final int height)
    {
        final int size = Math.max(FLECHE_MIN, taille(rect, side, width, height));
        final int[] near = centre(rect, side, size, 0);
        final int[] far = centre(rect, side, size, REBOND);
        final int half = size / 2 + 2;
        final int x0 = Math.min(near[0], far[0]) - half;
        final int y0 = Math.min(near[1], far[1]) - half;
        return new int[] {x0, y0, Math.max(near[0], far[0]) + half - x0, Math.max(near[1], far[1]) + half - y0};
    }

    private static void fleche(final GuiGraphics g, final Anchors.Rect rect, final int side, final int bounce, final int width, final int height,
      final float alpha)
    {
        final int size = Math.max(FLECHE_MIN, taille(rect, side, width, height));
        final int[] c = centre(rect, side, size, bounce);
        final float angle = switch (side)
        {
            case 0 -> Mth.PI;
            case 1 -> 0;
            case 2 -> -Mth.HALF_PI;
            default -> Mth.HALF_PI;
        };
        Dessin.fleche(g, c[0], c[1], size, angle, Dessin.alpha(Dessin.GOLD, alpha), Dessin.alpha(Dessin.GOLD_EDGE, alpha));
    }
}
