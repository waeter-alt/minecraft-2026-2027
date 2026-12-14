package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.arena.InfluenceSpotlight.Rect;
import fr.kodistan.interregne.client.arena.InfluenceSpotlight.Scene;
import net.minecraft.world.phys.Vec3;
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
 * ArenaHudLayer measures them, in its scaled space. Then the trip a capture makes (retours 3, point 14) and the room
 * it shares with an elimination's announcement.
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
        return new Scene(width, height, height / 2, stackBottom, columnBox, lines, band, null);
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
            final Scene giant = new Scene(base.width(), base.height(), base.aimY(), base.aimY() - 20, base.column(), base.feed(), null, null);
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
            final Scene full = new Scene(base.width(), base.height(), base.aimY(), base.aimY() - 20, new Rect(6, 10, 50, y + 18), List.of(), null, null);
            assertNull(InfluenceSpotlight.place(full, REST));
            final Rect grown = InfluenceSpotlight.inPlace(full, 6, y, REST);
            assertTrue(grown.right() <= full.width() / 2 - InfluenceSpotlight.AIM_CLEAR, "short of the aim: " + grown);
            assertTrue(grown.width() >= REST, "never narrower than at rest: " + grown);
            // Under the aim too, the middle belongs to the parts under the crosshair
            final Rect low = InfluenceSpotlight.inPlace(full, 6, base.aimY() + 40, REST);
            assertTrue(low.right() <= full.width() * (0.5F - InfluenceSpotlight.CENTRE_SHARE / 2), "beside the middle: " + low);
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
            final Scene stackGrew = new Scene(scene.width(), scene.height(), scene.aimY(), place.top() + 2, scene.column(), scene.feed(), null, null);
            assertTrue(InfluenceSpotlight.collides(place, stackGrew), "the top centre stack came down on it");
            final Scene titled = scene(size, true, true, true, true);
            final Rect band = new Rect(0, place.top() + 3, scene.width(), place.bottom() + 20);
            assertTrue(InfluenceSpotlight.collides(place,
              new Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), scene.feed(), band, null)), "a title came over it");
            assertFalse(InfluenceSpotlight.collides(InfluenceSpotlight.place(titled, REST), titled), "placed with the title: stays");
            final Scene smaller = new Scene(place.right() - 10, scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), scene.feed(), null, null);
            assertTrue(InfluenceSpotlight.collides(place, smaller), "the screen got smaller");
            // The feed alone never sends it back: it steps down under the gauge
            final List<Rect> over = List.of(new Rect(place.left(), place.top(), place.right(), place.bottom()));
            assertFalse(InfluenceSpotlight.collides(place, new Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), over, null, null)));
        }
    }

    /** The objective rows' bottom and an elimination's announcement (title and the line under it), in GUI pixels. */
    private static final int OBJECTIVES = 30;
    private static final float ANNOUNCEMENT = 33F;

    /** As ArenaHudLayer: the gauge's scene counts the announcement at its smallest with the stack. */
    private static Scene announced(final int[] size, final int stack)
    {
        final Scene base = scene(size, false, true, true, false);
        final int above = ArenaHudLayer.Layout.aboveGauge(stack, ArenaHudLayer.Layout.announceLeast(stack, ANNOUNCEMENT), scale(size[2]));
        return new Scene(base.width(), base.height(), base.aimY(), above, base.column(), base.feed(), null, null);
    }

    @Test
    void wheneverTheGaugeHasAPlaceTheAnnouncementFitsAboveIt()
    {
        for (final int[] size : SIZES)
        {
            final int screenHeight = (int) Math.ceil(size[1] / (double) size[2]);
            for (int stack = 0; stack <= 90; stack++)
            {
                for (final boolean title : new boolean[] {false, true})
                {
                    final Scene base = announced(size, stack);
                    final Rect band = title ? new Rect(0, (int) Math.floor((screenHeight / 2 - 42) / scale(size[2])), base.width(),
                      (int) Math.ceil((screenHeight / 2 - 2) / scale(size[2]))) : null;
                    final Scene scene = new Scene(base.width(), base.height(), base.aimY(), base.stackBottom(), base.column(), base.feed(), band, null);
                    final Rect place = InfluenceSpotlight.place(scene, REST);
                    if (place == null)
                    {
                        continue;
                    }
                    assertFalse(InfluenceSpotlight.collides(place, scene), "collides at once: " + place + " in " + scene);
                    final int gaugeTop = (int) (place.top() * scale(size[2]));
                    final ArenaHudLayer.Layout.Slot slot = ArenaHudLayer.Layout.announce(screenHeight, stack, ANNOUNCEMENT, title, gaugeTop);
                    assertTrue(slot.top() + ANNOUNCEMENT * slot.fit() <= gaugeTop - ArenaHudLayer.Layout.GAP + 0.01F,
                      "the announcement over the gauge: " + slot + ", gauge at " + gaugeTop + ", stack " + stack + ", title " + title + ", " + size[0]
                        + "x" + size[1] + "@" + size[2]);
                }
            }
        }
    }

    @Test
    void fromTheTopTheStackTheAnnouncementAndTheGaugeNeverOverlap()
    {
        for (final int[] size : SIZES)
        {
            final Rect place = InfluenceSpotlight.place(announced(size, OBJECTIVES), REST);
            assertNotNull(place, "room for both at " + size[0] + "x" + size[1] + "@" + size[2]);
            final int screenHeight = (int) Math.ceil(size[1] / (double) size[2]);
            final float gaugeTop = place.top() * scale(size[2]);
            final ArenaHudLayer.Layout.Slot slot = ArenaHudLayer.Layout.announce(screenHeight, OBJECTIVES, ANNOUNCEMENT, false, (int) gaugeTop);
            assertTrue(slot.top() >= OBJECTIVES + ArenaHudLayer.Layout.GAP, "under the objective rows: " + slot);
            assertTrue(slot.top() + ANNOUNCEMENT * slot.fit() <= gaugeTop - ArenaHudLayer.Layout.GAP + 1,
              "the announcement ends above the gauge: " + slot + " over " + gaugeTop);
            assertTrue(slot.fit() >= ArenaHudLayer.Layout.ANNOUNCE_MIN_FIT, "still readable: " + slot);
            assertTrue(place.bottom() <= announced(size, OBJECTIVES).aimY() - InfluenceSpotlight.AIM_CLEAR, "above the crosshair: " + place);
        }
    }

    @Test
    void aTallStackOnAShortScreenLeavesNoRoomForBoth()
    {
        // 854x480 in GUI 2 with a banner over the objective rows: the gauge gives way, not the announcement
        final Scene scene = announced(SIZES[0], 52);
        assertNull(InfluenceSpotlight.place(scene, REST));
        // Grown where it is, it stops short of the announcement's box when that comes over its row
        final int y = scene.column().bottom() - InfluenceSpotlight.ROW;
        final Rect box = new Rect(130, y - 10, scene.width() - 130, y + 30);
        final Scene boxed = new Scene(scene.width(), scene.height(), scene.aimY(), scene.stackBottom(), scene.column(), List.of(), null, box);
        final Rect grown = InfluenceSpotlight.inPlace(boxed, 6, y, REST);
        assertFalse(grown.hits(box), "grown short of the announcement: " + grown);
        assertTrue(grown.width() >= REST);
        assertFalse(InfluenceSpotlight.collidesInPlace(grown, boxed));
        assertTrue(InfluenceSpotlight.collidesInPlace(new Rect(6, y, box.left() + 5, y + 18), boxed), "an announcement over it cuts it");
    }

    @Test
    void aCaptureSendsTheGaugeOutHoldsItThenSendsItBack()
    {
        final long start = 1_000_000L;
        InfluenceGauge.reset();
        InfluenceGauge.clock(start);
        InfluenceGauge.captureTrip(start, false);
        assertEquals(InfluenceGauge.Phase.REST, InfluenceGauge.phase());
        InfluenceGauge.captureTrip(start, true);
        assertEquals(InfluenceGauge.Phase.GO, InfluenceGauge.phase(), "the same trip as a gain");
        // A capture far longer than a gain's hold
        long now = start;
        while (now < start + 20_000)
        {
            now += 50;
            InfluenceGauge.captureTrip(now, true);
        }
        assertEquals(InfluenceGauge.Phase.HOLD, InfluenceGauge.phase(), "out for the whole capture");
        // A step on the edge: still out, then back
        InfluenceGauge.captureTrip(now + InfluenceGauge.CAPTURE_LINGER_MS - 1, false);
        assertEquals(InfluenceGauge.Phase.HOLD, InfluenceGauge.phase());
        InfluenceGauge.captureTrip(now + InfluenceGauge.CAPTURE_LINGER_MS, false);
        assertEquals(InfluenceGauge.Phase.RETURN, InfluenceGauge.phase());
        InfluenceGauge.captureTrip(now + InfluenceGauge.CAPTURE_LINGER_MS + InfluenceGauge.RETURN_MS, false);
        assertEquals(InfluenceGauge.Phase.REST, InfluenceGauge.phase());
        InfluenceGauge.reset();
    }

    @Test
    void aGainDuringACaptureShowsThenMakesRoomForTheCaptureAgain()
    {
        final long start = 2_000_000L;
        InfluenceGauge.reset();
        InfluenceGauge.clock(start);
        InfluenceGauge.captureTrip(start, true);
        long now = start;
        while (now < start + 8_000)
        {
            now += 50;
            InfluenceGauge.captureTrip(now, true);
        }
        InfluenceGauge.clock(now);
        InfluenceGauge.onGain("kill", 5);
        InfluenceGauge.onGain("prime", 12);
        assertEquals(17, InfluenceGauge.shownGain(), "added up, however long the capture already ran");
        InfluenceGauge.captureTrip(now + InfluenceGauge.HOLD_MS - 1, true);
        assertEquals(17, InfluenceGauge.shownGain());
        InfluenceGauge.captureTrip(now + InfluenceGauge.HOLD_MS, true);
        assertEquals(0, InfluenceGauge.shownGain(), "the percentage again");
        assertEquals(InfluenceGauge.Phase.HOLD, InfluenceGauge.phase());
        // The capture pays and ends: the gain keeps it out past the capture
        final long paid = now + 5_000;
        InfluenceGauge.captureTrip(paid, true);
        InfluenceGauge.clock(paid);
        InfluenceGauge.onGain("objectif", 30);
        InfluenceGauge.captureTrip(paid + InfluenceGauge.HOLD_MS - 1, false);
        assertEquals(InfluenceGauge.Phase.HOLD, InfluenceGauge.phase());
        assertEquals(30, InfluenceGauge.shownGain());
        InfluenceGauge.captureTrip(paid + InfluenceGauge.HOLD_MS, false);
        assertEquals(InfluenceGauge.Phase.RETURN, InfluenceGauge.phase());
        InfluenceGauge.reset();
    }

    @Test
    void aHillIsAsTallAsTheServerSays()
    {
        final Vec3 centre = new Vec3(0, 80, 0);
        final Vec3 high = new Vec3(1, 85.5, 1);
        assertFalse(InfluenceGauge.inHill(centre, 5, high), "4 blocks when not told");
        assertTrue(InfluenceGauge.inHill(centre, 5, 6, high), "the Abysses' hill");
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
        final Scene tight = new Scene(scene.width(), scene.height(), scene.aimY(), 0, column, List.of(), null, null);
        assertNull(InfluenceSpotlight.place(tight, REST), "never under 3.5 times the rest width");
    }
}
