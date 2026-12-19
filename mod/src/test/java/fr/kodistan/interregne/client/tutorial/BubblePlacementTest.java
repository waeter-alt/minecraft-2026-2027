package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.tutorial.BubblePlacement.Box;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Placement;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Scene;
import fr.kodistan.interregne.client.tutorial.BubblePlacement.Way;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The bubble never covers its target (conception 5.2): at the sizes of Duncan's screen (1553×1011 at GUI scales 2, 3 and
 * 4) and of a small window (854×480 at scale 2), with the longest texts in a worst-case fixed-width font.
 */
class BubblePlacementTest
{
    /** Screens in GUI units: 1553×1011 at scales 2, 3, 4, and 854×480 at scale 2. */
    private static final int[][] SCREENS = {{776, 505}, {517, 337}, {388, 252}, {427, 240}};
    /** The worst-case font: every character as wide as the game font's widest letters. */
    private static final int CHAR_W = 6;

    private static final String SHORT = "Clique sur Placer.";
    private static final String CAPTURE_30 = "Sur la vue d'ensemble, lance l'amélioration de l'hôtel de ville au niveau 2.";
    /** The longest text of the tutorial n°1 (skill tree). */
    private static final String LONGEST_N1 = "Ici, tes points à dépenser et ta barre d'XP. Chaque niveau gagné rapporte des points. Pour l'instant, l'XP vient des "
      + "créatures que tu bats.";
    /** Longer than any walkthrough text should be: the margin of the proof. */
    private static final String WORST = "L'entrepôt sert de salle des coffres : tout ce que tes citoyens rangent s'y retrouve, et tu peux le reprendre depuis "
      + "cet écran. La barre de recherche trouve un objet par son nom, sans faire défiler les rayons un par un.";
    private static final String[] TEXTS = {SHORT, CAPTURE_30, LONGEST_N1, WORST};
    private static final String TREE  =
      "L'arbre de compétences de ton personnage. Ses niveaux sont les tiens : ce n'est ni le niveau de ta colonie ni celui de ton hôtel de ville.";

    // The overlay's arrow (Overlay: ARROW, ARROW_GAP, BOUNCE, ARROW_MIN)
    private static final int ARROW     = 16;
    private static final int ARROW_GAP = 4;
    private static final int BOUNCE    = 3;
    private static final int ARROW_MIN = 10;

    private static IntUnaryOperator font(final String text)
    {
        return w -> BubblePlacement.fixedWidthLines(text, w, CHAR_W);
    }

    // --- The case of capture 30 ---

    @Test
    void capture30UpgradeButtonAt388x252()
    {
        // Measured on Duncan's capture (1553×1011 at scale 4): the hub's window and « Améliorer (13 s) »
        final Box panel = new Box(7, 6, 375, 240);
        final Box ameliorer = new Box(208, 199, 147, 17);
        for (final String text : TEXTS)
        {
            final Scene scene = scene(388, 252, ameliorer, null, panel, List.of());
            final Placement p = BubblePlacement.place(scene, font(text));
            assertNotNull(p, "pas de place pour « " + text + " »");
            assertValid(scene, p, text);
            assertFalse(p.box().intersects(ameliorer.grow(2)), "la bulle couvre Améliorer : " + p);
        }
    }

    // --- Small targets: a position always exists, and is valid ---

    @Test
    void actionTargetsEverywhereOnEveryScreen()
    {
        final int[][] sizes = {{8, 8}, {20, 12}, {40, 16}, {60, 20}, {100, 20}, {150, 20}};
        int cases = 0;
        for (final int[] screen : SCREENS)
        {
            for (final Box panel : panels(screen))
            {
                for (final int[] size : sizes)
                {
                    for (int y = 0; y + size[1] <= screen[1]; y += 12)
                    {
                        for (int x = 0; x + size[0] <= screen[0]; x += 16)
                        {
                            final Box target = new Box(x, y, size[0], size[1]);
                            for (final String text : TEXTS)
                            {
                                final Scene scene = scene(screen[0], screen[1], target, null, panel, List.of());
                                final Placement p = BubblePlacement.place(scene, font(text));
                                if (p == null)
                                {
                                    fail("aucune place " + screen[0] + "×" + screen[1] + " cible " + target + " fenêtre " + panel + " : " + text);
                                }
                                assertValid(scene, p, text);
                                cases++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(cases > 10_000, "trop peu de cas : " + cases);
    }

    @Test
    void biggerTargetsAreNeverCoveredWhenAPlaceExists()
    {
        final int[][] sizes = {{200, 40}, {120, 120}, {200, 100}, {40, 200}};
        for (final int[] screen : SCREENS)
        {
            for (final Box panel : panels(screen))
            {
                for (final int[] size : sizes)
                {
                    for (int y = 0; y + size[1] <= screen[1]; y += 24)
                    {
                        for (int x = 0; x + size[0] <= screen[0]; x += 32)
                        {
                            final Box target = new Box(x, y, size[0], size[1]);
                            final Scene scene = scene(screen[0], screen[1], target, null, panel, List.of());
                            final Placement p = BubblePlacement.place(scene, font(LONGEST_N1));
                            if (p != null)
                            {
                                assertValid(scene, p, LONGEST_N1);
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Large zones, with their core ---

    /**
     * The large anchors of conception 2.4, as shares of the window ({@code x0, y0, x1, y1}) with their core, measured on
     * Duncan's captures 20 (catalogue) and 23 (warehouse).
     */
    private record Zone(String id, double[] zone, double[] core, boolean window)
    {
    }

    private static final Zone[] ZONES = {
      new Zone("catalogue.liste", new double[] {0.30, 0.24, 0.74, 0.95}, new double[] {0.30, 0.24, 0.74, 0.35}, true),
      new Zone("catalogue.categories", new double[] {0.02, 0.21, 0.29, 0.78}, new double[] {0.02, 0.21, 0.29, 0.33}, true),
      new Zone("hut.corps", new double[] {0.21, 0.07, 0.72, 0.97}, new double[] {0.21, 0.07, 0.72, 0.20}, true),
      new Zone("entrepot.liste", new double[] {0.21, 0.14, 0.72, 0.97}, new double[] {0.21, 0.14, 0.72, 0.24}, true),
      new Zone("construction.fantome", new double[] {0.28, 0.22, 0.72, 0.78}, new double[] {0.38, 0.34, 0.62, 0.66}, false)};

    @Test
    void largeZonesKeepTheirCoreClearAtEverySize()
    {
        for (final int[] screen : SCREENS)
        {
            final int w = screen[0];
            final int h = screen[1];
            final Box fullPanel = new Box(6, 6, w - 12, h - 12);
            for (final Zone z : ZONES)
            {
                final Box frame = z.window() ? fullPanel : new Box(0, 0, w, h);
                final Box zone = share(frame, z.zone());
                final Box core = share(frame, z.core());
                final List<Box> busy = z.id().startsWith("construction") ? buildModePieces(w, h) : List.of();
                for (final String text : TEXTS)
                {
                    final Scene scene = scene(w, h, zone, core, z.window() ? fullPanel : null, busy);
                    assertTrue(scene.largeZone(), z.id() + " devrait être une grande zone");
                    final Placement p = BubblePlacement.place(scene, font(text));
                    assertNotNull(p, z.id() + " " + w + "×" + h + " : aucune place hors du cœur pour « " + text + " »");
                    assertValid(scene, p, text);
                    assertFalse(p.box().intersects(core.grow(2)), z.id() + " " + w + "×" + h + " : la bulle couvre le cœur " + p);
                    // The build mode's pieces are only avoided when possible: at 427×240 the margin text is too tall to fit
                    // between the key card, the ghost's core and the arrow, and may sit on the key card
                    if (!busy.isEmpty() && !WORST.equals(text))
                    {
                        assertFalse(p.onBusy(), z.id() + " " + w + "×" + h + " : la bulle est sur la carte des touches ou le dock " + p);
                    }
                }
            }
        }
    }

    /**
     * The skill tree is lit by the centre of its area only (contrôle 4a: lit whole, the area left the bubble no place off
     * it, ! bubble-over-spot at every scale): that centre is never covered, with the arrow, at every size. Only the text the
     * walk shows on that zone is placed (SkillsWalk): the longest texts of other screens never appear there.
     */
    @Test
    void skillTreeCentreIsNeverCovered()
    {
        for (final int[] screen : SCREENS)
        {
            final int w = screen[0];
            final int h = screen[1];
            // Puffish's content area as measured in contrôle 4a (17 from the sides, 54 to 62 from the top, 17 from the bottom)
            final int left = 17;
            final int top = 58;
            final int aw = w - 2 * left;
            final int ah = h - top - 17;
            // SkillsTreeProbe.CORE_SHARE_W and _H
            final int cw = (int) Math.round(aw * 0.55);
            final int ch = (int) Math.round(ah * 0.42);
            final Box lit = new Box(left + (aw - cw) / 2, top + (ah - ch) / 2, cw, ch);
            for (final String text : new String[] {SHORT, TREE})
            {
                final Scene scene = scene(w, h, lit, null, null, List.of());
                assertFalse(scene.largeZone());
                final Placement p = BubblePlacement.place(scene, font(text));
                assertNotNull(p, "arbre " + w + "×" + h + " : aucune place pour « " + text + " »");
                assertValid(scene, p, text);
                assertFalse(p.box().intersects(lit.grow(2)), "arbre " + w + "×" + h + " : la bulle couvre le centre " + p);
            }
        }
    }

    /**
     * The scenes contrôle 4a reported as {@code ! bubble-cut} / {@code ! bubble-over-spot} (catalogue, hut, warehouse at
     * scales 3 and 4, and 854×480): the bubble the overlay places is narrower than 180 there, wholly on screen and off the
     * target's core. The report came from UiShot measuring a 180-wide bubble at the overlay's position.
     */
    @Test
    void control4aScenesFitOnScreen()
    {
        // {screen w, h, target x, y, w, h, core height}
        final int[][] cases = {
          {389, 253, 50, 47, 187, 192, 44}, {518, 337, 172, 57, 194, 255, 44}, {427, 240, 74, 47, 201, 179, 44},
          {389, 253, 41, 32, 199, 208, 28}, {518, 337, 127, 42, 226, 271, 28}, {427, 240, 41, 32, 237, 195, 28},
          {389, 253, 41, 51, 199, 189, 30}, {518, 337, 127, 61, 226, 252, 30}, {427, 240, 41, 51, 237, 176, 30}};
        for (final int[] c : cases)
        {
            final Box target = new Box(c[2], c[3], c[4], c[5]);
            final Box core = new Box(c[2], c[3], c[4], c[6]);
            final Box panel = new Box(6, 6, c[0] - 12, c[1] - 12);
            for (final String text : TEXTS)
            {
                final Scene scene = scene(c[0], c[1], target, core, panel, List.of());
                final Placement p = BubblePlacement.place(scene, font(text));
                assertNotNull(p, c[0] + "×" + c[1] + " cible " + target + " : aucune place pour « " + text + " »");
                assertValid(scene, p, text);
                assertTrue(p.box().right() <= c[0] - BubblePlacement.MARGIN, "bulle coupée " + p);
                assertFalse(p.box().intersects((scene.largeZone() ? core : target).grow(2)), c[0] + "×" + c[1] + " : bulle sur la cible " + p);
            }
        }
    }

    @Test
    void largeZoneWithoutCoreHasNoPlace()
    {
        // A zone covering the whole screen and no core: a design error the overlay reports (! bubble-over-spot)
        final Box zone = new Box(2, 2, 384, 248);
        assertNull(BubblePlacement.place(scene(388, 252, zone, null, new Box(7, 6, 375, 240), List.of()), font(CAPTURE_30)));
    }

    @Test
    void smallZoneIgnoresItsCore()
    {
        final Box target = new Box(150, 100, 60, 20);
        final Scene scene = scene(388, 252, target, new Box(150, 100, 10, 10), new Box(7, 6, 375, 240), List.of());
        assertFalse(scene.largeZone());
        final Placement p = BubblePlacement.place(scene, font(LONGEST_N1));
        assertNotNull(p);
        assertFalse(p.box().intersects(target.grow(2)));
    }

    // --- Order of the search ---

    @Test
    void outsideTheWindowFirstWhenThereIsRoom()
    {
        final Box panel = new Box(200, 100, 376, 300);
        final Box target = new Box(300, 200, 60, 20);
        final Placement p = BubblePlacement.place(scene(776, 505, target, null, panel, List.of()), font(LONGEST_N1));
        assertNotNull(p);
        assertEquals(Way.OUTSIDE, p.way());
        assertEquals(180, p.width());
        assertFalse(p.box().intersects(panel));
    }

    @Test
    void anArrowOutOfTheWindowKeepsTheBubbleOnItsSide()
    {
        // The town name's window at scale 3: its button on the bottom edge, the arrow below it sticking out of the sheet
        final Box panel = new Box(130, 114, 258, 108);
        final Box target = new Box(206, 195, 106, 20);
        final Box arrow = new Box(250, 215, 20, 26);
        final Placement p = BubblePlacement.place(new Scene(517, 337, target, null, arrow, panel, List.of()), font(SHORT));
        assertNotNull(p);
        assertEquals(Way.OUTSIDE, p.way());
        assertTrue(p.box().y() >= arrow.bottom(), "la bulle sous la flèche, du même côté : " + p.box());
    }

    @Test
    void shrinksBeforeGoingAnywhere()
    {
        // Full window at 388×252, target in the middle of the right half: 180 does not fit beside it, a narrower one does
        final Box panel = new Box(7, 6, 375, 240);
        final Box target = new Box(200, 110, 60, 20);
        final Placement p = BubblePlacement.place(scene(388, 252, target, null, panel, List.of()), font(WORST));
        assertNotNull(p);
        assertTrue(p.way() == Way.INSIDE || p.way() == Way.SIDE, "trouvée par " + p.way());
    }

    @Test
    void noTargetGoesBelowTheWindowThenOffTheBusyPieces()
    {
        final Placement below = BubblePlacement.place(scene(776, 505, null, null, new Box(200, 50, 376, 300), List.of()), font(SHORT));
        assertNotNull(below);
        assertEquals(Way.NO_TARGET, below.way());
        assertEquals(354, below.y());
        // Build mode: the hint sits at the bottom centre, where the bubble would go
        final List<Box> pieces = buildModePieces(388, 252);
        final Scene scene = scene(388, 252, null, null, null, pieces);
        final Placement p = BubblePlacement.place(scene, font(LONGEST_N1));
        assertNotNull(p);
        assertFalse(p.onBusy(), "sur la consigne du mode construction : " + p);
        for (final Box piece : pieces)
        {
            assertFalse(p.box().intersects(piece));
        }
    }

    @Test
    void buttonsRowIsInsideTheBubble()
    {
        final Placement p = BubblePlacement.place(scene(388, 252, new Box(208, 199, 147, 17), null, new Box(7, 6, 375, 240), List.of()),
          font(CAPTURE_30));
        assertNotNull(p);
        assertEquals(p.y() + p.height() - BubblePlacement.PAD + 2 - BubblePlacement.LINE, p.buttonsY());
        assertEquals(BubblePlacement.height(p.lines()), p.height());
    }

    @Test
    void choiceBubbleHasRoomForItsTitleAndItsLink()
    {
        // The binôme's bubble (mock-up bulleTuto): a title line above the sentence, the link and « Inviter » at the bottom,
        // the link on its own row when the bubble is too narrow for both
        final int base = Bulle.hauteur(new Bulle.Mesure(2, 0, true));
        assertEquals(base + Bulle.LIGNE, Bulle.hauteur(new Bulle.Mesure(2, 0, true, true, false)));
        assertEquals(base + Bulle.LIGNE + Bulle.ETAGE, Bulle.hauteur(new Bulle.Mesure(2, 0, true, true, true)));
    }

    @Test
    void fixedWidthWrapping()
    {
        assertEquals(1, BubblePlacement.fixedWidthLines("abc def", 42, 6));
        assertEquals(2, BubblePlacement.fixedWidthLines("abc defg", 42, 6));
        // A word longer than a line is cut
        assertEquals(3, BubblePlacement.fixedWidthLines("abcdefghijklmnopq", 42, 6));
        assertEquals(2, BubblePlacement.fixedWidthLines("abc\ndef", 42, 6));
    }

    // --- Helpers ---

    private static void assertValid(final Scene scene, final Placement p, final String text)
    {
        assertTrue(BubblePlacement.valid(scene, p), "position invalide " + p + " pour " + scene + " : " + text);
        final Box b = p.box();
        assertTrue(b.x() >= BubblePlacement.MARGIN && b.y() >= BubblePlacement.MARGIN, "hors écran " + p);
        assertTrue(b.right() <= scene.width() - BubblePlacement.MARGIN && b.bottom() <= scene.height() - BubblePlacement.MARGIN, "hors écran " + p);
        if (scene.arrow() != null)
        {
            assertFalse(b.intersects(scene.arrow()), "sur la flèche " + p);
        }
        // Measured with the same font as the bubble's text: the text fits
        assertEquals(BubblePlacement.height(BubblePlacement.fixedWidthLines(text, p.width() - 2 * BubblePlacement.PAD, CHAR_W)), p.height());
    }

    private static Scene scene(final int w, final int h, @Nullable final Box target, @Nullable final Box core, @Nullable final Box panel, final List<Box> busy)
    {
        return new Scene(w, h, target, core, target == null ? null : arrowBox(target, w, h, panel), panel, busy);
    }

    /** No window, a window filling the screen, a centred window of 360×220. */
    private static List<Box> panels(final int[] screen)
    {
        final List<Box> out = new ArrayList<>();
        out.add(null);
        out.add(new Box(6, 6, screen[0] - 12, screen[1] - 12));
        final int pw = Math.min(360, screen[0] - 12);
        final int ph = Math.min(220, screen[1] - 12);
        out.add(new Box((screen[0] - pw) / 2, (screen[1] - ph) / 2, pw, ph));
        return out;
    }

    private static Box share(final Box frame, final double[] s)
    {
        final int x0 = frame.x() + (int) Math.round(frame.width() * s[0]);
        final int y0 = frame.y() + (int) Math.round(frame.height() * s[1]);
        final int x1 = frame.x() + (int) Math.round(frame.width() * s[2]);
        final int y1 = frame.y() + (int) Math.round(frame.height() * s[3]);
        return new Box(x0, y0, x1 - x0, y1 - y0);
    }

    /** The build mode's pieces over the world: key card on the left, hint and dock at the bottom centre. */
    private static List<Box> buildModePieces(final int w, final int h)
    {
        return List.of(new Box(4, h / 2 - 60, 90, 120), new Box(w / 2 - 80, h - 44, 160, 14), new Box(w / 2 - 60, h - 26, 120, 22));
    }

    // The overlay's arrow, as Overlay.arrowSide / arrowSize / arrowBox compute it

    private static Box arrowBox(final Box rect, final int width, final int height, @Nullable final Box panel)
    {
        final int side = arrowSide(rect, width, height, panel);
        final int size = Math.max(ARROW_MIN, arrowSize(rect, side, width, height));
        final int[] near = arrowCentre(rect, side, size, 0);
        final int[] far = arrowCentre(rect, side, size, BOUNCE);
        final int half = size / 2 + 2;
        final int x0 = Math.min(near[0], far[0]) - half;
        final int y0 = Math.min(near[1], far[1]) - half;
        return new Box(x0, y0, Math.max(near[0], far[0]) + half - x0, Math.max(near[1], far[1]) + half - y0);
    }

    private static int arrowSide(final Box rect, final int width, final int height, @Nullable final Box panel)
    {
        if (panel != null && rect.x() >= panel.x() && rect.y() >= panel.y() && rect.right() <= panel.right() && rect.bottom() <= panel.bottom())
        {
            final int[] gap = {panel.right() - rect.right(), rect.x() - panel.x(), panel.bottom() - rect.bottom(), rect.y() - panel.y()};
            int best = -1;
            for (int i = 0; i < gap.length; i++)
            {
                if (arrowSize(rect, i, width, height) > 0 && (best < 0 || gap[i] < gap[best]))
                {
                    best = i;
                }
            }
            if (best >= 0)
            {
                return best;
            }
        }
        final int[] room = {width - rect.right(), rect.x(), (height - rect.bottom()) * 2, rect.y() * 2};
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

    private static int room(final Box rect, final int side, final int width, final int height)
    {
        return switch (side)
        {
            case 0 -> width - rect.right();
            case 1 -> rect.x();
            case 2 -> height - rect.bottom();
            default -> rect.y();
        };
    }

    private static int arrowSize(final Box rect, final int side, final int width, final int height)
    {
        final int room = room(rect, side, width, height);
        if (room >= ARROW_GAP + ARROW + BOUNCE + 1)
        {
            return ARROW;
        }
        final int squeezed = Math.min(ARROW, room + 2 - BOUNCE - 1);
        return squeezed >= ARROW_MIN ? squeezed : 0;
    }

    private static int[] arrowCentre(final Box rect, final int side, final int size, final int bounce)
    {
        final int reach = (size >= ARROW ? ARROW_GAP : -2) + size / 2 + bounce;
        return switch (side)
        {
            case 0 -> new int[] {rect.right() + reach, rect.centerY()};
            case 1 -> new int[] {rect.x() - reach, rect.centerY()};
            case 2 -> new int[] {rect.centerX(), rect.bottom() + reach};
            default -> new int[] {rect.centerX(), rect.y() - reach};
        };
    }
}
