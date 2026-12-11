package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.arena.InfluenceSpotlight.Rect;
import fr.kodistan.interregne.client.arena.InfluenceSpotlight.Scene;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Influence gauge in the spotlight (docs/oneshot/arenes-retours-2-conception.md, 3.4): at 854x480 in GUI 2 and at
 * 1553x1011 in GUI 2, 3 and 4, with or without the top centre stack, the bonus column, a four line kill feed under both
 * rows of effect icons and the vanilla title, the place is on screen, about five times the gauge at rest, and cuts
 * neither the aim, the stack, the column, the feed (once stepped down) nor the title. The scenes are built the way
 * ArenaHudLayer measures them, in its scaled space.
 */
class InfluenceSpotlightTest
{
    /** The gauge at rest: icon, a three digit figure, its edges. */
    private static final int REST = 40;
    private static final int[][] SIZES = {{854, 480, 2}, {1553, 1011, 2}, {1553, 1011, 3}, {1553, 1011, 4}};

    /** ArenaHudLayer's scale: the small elements keep their GUI 2 size above it. */
    private static float scale(final int gui)
    {
        return gui > 2 ? 1.95F / gui : 1F;
    }

    private static Scene scene(final int[] size, final boolean stack, final boolean column, final boolean feed, final boolean title)
    {
        final int guiW = (int) Math.ceil(size[0] / (double) size[2]);
        final int guiH = (int) Math.ceil(size[1] / (double) size[2]);
        final float scale = scale(size[2]);
        final int width = (int) (guiW / scale);
        final int height = (int) (guiH / scale);
        // The bounty's banner and an event's: about 44 GUI pixels from the top
        final int stackBottom = stack ? (int) Math.ceil(44 / scale) : 0;
        Rect columnBox = null;
        if (column)
        {
            // Under the dev overlay (24 GUI pixels), two bonuses then the gauge's place at rest
            final int top = Math.max(6, (int) Math.ceil(24 / scale));
            columnBox = new Rect(6, top, 6 + REST + 4, top + 2 * 18 + 18);
        }
        final List<Rect> lines = new ArrayList<>();
        if (feed)
        {
            // Under both rows of effect icons (54 GUI pixels), the widest lines a kill can make
            int y = (int) Math.ceil(54 / scale);
            for (final int w : new int[] {230, 190, 150, 120})
            {
                lines.add(new Rect(width - 6 - w, y, width - 6, y + 12));
                y += 13;
            }
        }
        // The vanilla title: 4 times the font around 10 GUI pixels above the middle, as wide as the screen
        final Rect band = title ? new Rect(0, (int) Math.floor((guiH / 2 - 40) / scale), width, (int) Math.ceil((guiH / 2 - 4) / scale)) : null;
        return new Scene(width, height, height / 2, stackBottom, columnBox, lines, band);
    }

    private static List<Scene> scenes()
    {
        final List<Scene> scenes = new ArrayList<>();
        for (final int[] size : SIZES)
        {
            for (int mask = 0; mask < 16; mask++)
            {
                scenes.add(scene(size, (mask & 1) != 0, (mask & 2) != 0, (mask & 4) != 0, (mask & 8) != 0));
            }
        }
        return scenes;
    }

    @Test
    void theSpotlightFitsEveryScene()
    {
        for (final Scene scene : scenes())
        {
            final Rect place = InfluenceSpotlight.place(scene, REST);
            assertNotNull(place, "no place in " + scene);
            assertTrue(place.left() >= 0 && place.top() >= 0 && place.right() <= scene.width() && place.bottom() <= scene.height(),
              "off screen: " + place + " in " + scene);
            assertTrue(place.width() >= 4 * REST, "under 4 times the rest width: " + place + " in " + scene);
            assertTrue(place.width() <= Math.round(InfluenceSpotlight.WANTED * REST), "wider than wanted: " + place);
            assertTrue(place.height() >= InfluenceSpotlight.ROW, "too short: " + place);
            assertEquals(scene.width() / 2, (place.left() + place.right()) / 2, 1, "not centred: " + place);
            assertTrue(place.bottom() <= scene.aimY() - InfluenceSpotlight.AIM_CLEAR, "in the aim: " + place + " in " + scene);
            assertTrue(place.top() >= scene.stackBottom(), "under the top centre stack: " + place + " in " + scene);
            assertFalse(place.hits(scene.column()), "over the column: " + place + " in " + scene);
            assertFalse(place.hits(scene.title()), "over the title: " + place + " in " + scene);
            assertFalse(InfluenceSpotlight.collides(place, scene), "collides at once: " + place + " in " + scene);
            assertFalse(feedAfter(scene, place).stream().anyMatch(place::hits), "the feed stays under it: " + place + " in " + scene);
        }
    }

    /** The feed drawn after the gauge, each line stepped under the boxes declared before it, as ArenaHudLayer does. */
    private static List<Rect> feedAfter(final Scene scene, final Rect place)
    {
        final List<Rect> boxes = new ArrayList<>();
        boxes.add(place);
        if (scene.column() != null)
        {
            boxes.add(scene.column());
        }
        final List<Rect> drawn = new ArrayList<>();
        int y = scene.feed().isEmpty() ? 0 : scene.feed().get(0).top();
        for (final Rect line : scene.feed())
        {
            final Rect wanted = new Rect(line.left(), y, line.right(), y + line.height());
            final int top = InfluenceSpotlight.dodge(wanted, boxes);
            final Rect at = new Rect(line.left(), top, line.right(), top + line.height());
            drawn.add(at);
            boxes.add(at);
            y = at.bottom() + 1;
        }
        return drawn;
    }

    @Test
    void theFeedIsLeftWhereItIsWhenThereIsRoom()
    {
        // 1553x1011 in GUI 4: the feed is far to the right of the middle
        final Scene scene = scene(SIZES[3], true, true, true, true);
        final Rect place = InfluenceSpotlight.place(scene, REST);
        assertNotNull(place);
        assertEquals(scene.feed(), feedAfter(scene, place), "no line moves");
    }

    @Test
    void aGiantStackLeavesNoPlace()
    {
        for (final int[] size : SIZES)
        {
            final Scene base = scene(size, false, true, true, false);
            final Scene giant = new Scene(base.width(), base.height(), base.aimY(), base.aimY() - 20, base.column(), base.feed(), null);
            assertNull(InfluenceSpotlight.place(giant, REST), "a stack down to the crosshair leaves no place");
            // The gauge then grows where it is, as far as the feed and the stack let it
            final Rect column = base.column();
            final int y = column.bottom() - InfluenceSpotlight.ROW;
            final Rect grown = InfluenceSpotlight.inPlace(giant, 6, y, REST);
            assertTrue(grown.width() >= REST && grown.right() <= giant.width() * (0.5F - InfluenceSpotlight.CENTRE_SHARE / 2),
              "grown short of the stack: " + grown);
            assertFalse(giant.feed().stream().anyMatch(grown::hits), "grown short of the feed: " + grown);
            assertFalse(InfluenceSpotlight.collidesInPlace(grown, giant), "grown in place collides at once: " + grown);
        }
    }

    @Test
    void grownInPlaceItStopsShortOfTheAim()
    {
        for (final int[] size : SIZES)
        {
            // Five bonuses and a stack down to the crosshair (an event, two objectives, a waiting part): the gauge at
            // rest is at the crosshair's height
            final Scene base = scene(size, false, false, false, false);
            final int y = base.aimY() - 6;
            final Scene full = new Scene(base.width(), base.height(), base.aimY(), base.aimY() - 20, new Rect(6, 10, 50, y + 18), List.of(), null);
            assertNull(InfluenceSpotlight.place(full, REST));
            final Rect grown = InfluenceSpotlight.inPlace(full, 6, y, REST);
            assertTrue(grown.right() <= full.width() / 2 - InfluenceSpotlight.AIM_CLEAR, "short of the aim: " + grown);
            assertTrue(grown.width() >= REST, "never narrower than at rest: " + grown);
        }
    }

    @Test
    void theGaugeGoesBackWhenItsPlaceIsCut()
    {
        for (final int[] size : SIZES)
        {
            final Scene scene = scene(size, true, true, true, false);
            final Rect place = InfluenceSpotlight.place(scene, REST);
            assertNotNull(place);
            assertFalse(InfluenceSpotlight.collides(place, scene), "unchanged: stays");
            final Scene stackGrew = new Scene(scene.width(), scene.height(), scene.aimY(), place.top() + 2, scene.column(), scene.feed(), null);
            assertTrue(InfluenceSpotlight.collides(place, stackGrew), "the top centre stack came down on it");
            final Scene titled = scene(size, true, true, true, true);
            final Rect band = new Rect(0, place.top() + 3, scene.width(), place.bottom() + 20);
            assertTrue(InfluenceSpotlight.collides(place,
              new Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), scene.feed(), band)), "a title came over it");
            assertFalse(InfluenceSpotlight.collides(InfluenceSpotlight.place(titled, REST), titled), "placed with the title: stays");
            final Scene smaller = new Scene(place.right() - 10, scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), scene.feed(), null);
            assertTrue(InfluenceSpotlight.collides(place, smaller), "the screen got smaller");
            // The feed alone never sends it back: it steps down under the gauge
            final List<Rect> over = List.of(new Rect(place.left(), place.top(), place.right(), place.bottom()));
            assertFalse(InfluenceSpotlight.collides(place, new Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), over, null)));
        }
    }

    @Test
    void aLineStepsUnderEveryBoxInItsWay()
    {
        final List<Rect> boxes = List.of(new Rect(100, 50, 300, 77), new Rect(200, 78, 260, 90));
        assertEquals(91, InfluenceSpotlight.dodge(new Rect(220, 54, 420, 66), boxes), "under both");
        assertEquals(40, InfluenceSpotlight.dodge(new Rect(220, 40, 420, 49), boxes), "above: stays");
        assertEquals(54, InfluenceSpotlight.dodge(new Rect(310, 54, 420, 66), boxes), "beside: stays");
    }

    @Test
    void theWidthIsCappedByTheScreenAndNeverUnderTheFloor()
    {
        // A wide figure: the screen's share caps it, still over 3.5 times
        final Scene scene = scene(SIZES[0], false, false, false, false);
        final Rect wide = InfluenceSpotlight.place(scene, 60);
        assertNotNull(wide);
        assertTrue(wide.width() <= InfluenceSpotlight.SCREEN_SHARE * scene.width() + 1, "capped by the screen: " + wide);
        assertTrue(wide.width() >= InfluenceSpotlight.LEAST * 60, "never under 3.5 times: " + wide);
        // Wider still, the screen's share is under 3.5 times: no place
        assertNull(InfluenceSpotlight.place(scene, 90));
        // Column and feed both close to the middle at the same height, nowhere else to go: no place under 3.5 times
        final Rect column = new Rect(6, 0, scene.width() / 2 - 40, scene.height());
        final Scene tight = new Scene(scene.width(), scene.height(), scene.aimY(), 0, column, List.of(), null);
        assertNull(InfluenceSpotlight.place(tight, REST), "never under 3.5 times the rest width");
    }
}
