package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads Puffish Skills' tree screen (key K) for the tutorial, by reflection: the mod is not a compile dependency, and
 * its screen keeps everything private. It finds the active category ({@code optActiveCategoryId}), fires
 * {@link Signals#SKILLS_CATEGORY} when it changes, and marks three targets: the tree's area ({@link Anchors#SKILLS_ZONE},
 * with its core), the row of category tabs and the points / XP band.
 * <p>
 * The geometry is Puffish Skills 0.19.2's own (read in its bytecode): tabs 28 wide every 32 from x 8, y 8 to 40, shifted
 * by 15 when the tab row scrolls; points at the top right on line 42; XP bar 182 wide, centred on line 43, or at the right
 * on line 53 in the small layout ({@code small}). The tree's area is Puffish's own content area ({@code isInsideContent}):
 * its four {@code contentPadding*} fields, read as they are, so a change of layout follows. Its {@code bounds} field is in the tree's own coordinates (how far it
 * can be dragged), not on screen: it is read only to check the screen still looks like the one this was written for.
 * <p>
 * If any of it fails (Puffish Skills changed), there is no spotlight: the guide keeps its bubble alone, and one log line
 * says so.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SkillsTreeProbe
{
    public static final String SCREEN_CLASS = "net.puffish.skillsmod.client.gui.SkillsScreen";
    /** Path of the class category of the RPG pack ({@code skill_tree_rpgs:class_skills}). */
    public static final String CLASS_CATEGORY = "class_skills";

    private static final int TAB_X      = 8;
    private static final int TAB_Y      = 8;
    private static final int TAB_W      = 28;
    private static final int TAB_STEP   = 32;
    private static final int TAB_H      = 32;
    private static final int TAB_SHIFT  = 15;
    /** Room Puffish keeps at the right of the tab row for its arrows (8 + 12 + 3). */
    private static final int TAB_RIGHT  = 23;
    private static final int XP_W       = 182;
    /**
     * Shares of the tree's area kept as its core (the part lit), around the centre where Puffish opens the tree. Wide
     * enough to take in the first ring of skills at GUI scale 4: at 0.3 the lit rectangle fell between them, on nothing.
     */
    private static final double CORE_SHARE_W = 0.55;
    private static final double CORE_SHARE_H = 0.42;

    private static boolean resolved;
    private static boolean failed;
    @Nullable
    private static Field categoryField;
    @Nullable
    private static Field smallField;
    @Nullable
    private static Field dataField;
    /** Puffish's {@code contentPaddingTop}, {@code Left}, {@code Right}, {@code Bottom}. */
    @Nullable
    private static Field[] paddingFields;
    @Nullable
    private static Method countMethod;
    @Nullable
    private static Method offsetMethod;

    private static WeakReference<Screen> tracked = new WeakReference<>(null);
    @Nullable
    private static String initial;
    private static boolean changed;

    private SkillsTreeProbe()
    {
    }

    /**
     * Whether this is Puffish Skills' tree screen, by its class name.
     */
    public static boolean isSkillsScreen(@Nullable final Screen screen)
    {
        return screen != null && SCREEN_CLASS.equals(screen.getClass().getName());
    }

    /**
     * Whether the screen can be read: false once a reflection failed, and the guide then shows its bubble alone.
     */
    public static boolean available(final Screen screen)
    {
        return isSkillsScreen(screen) && resolve(screen);
    }

    /**
     * The path of the active category ({@code class_skills}, {@code weapon_skills}), or null.
     */
    @Nullable
    public static String category(final Screen screen)
    {
        if (!available(screen))
        {
            return null;
        }
        try
        {
            final Object value = Objects.requireNonNull(categoryField).get(screen);
            if (value instanceof Optional<?> optional && optional.isPresent() && optional.get() instanceof ResourceLocation id)
            {
                return id.getPath();
            }
            return null;
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
            return null;
        }
    }

    /**
     * How many categories the tree has (tabs), or -1 when unknown.
     */
    public static int categoryCount(final Screen screen)
    {
        if (!available(screen))
        {
            return -1;
        }
        try
        {
            return (Integer) Objects.requireNonNull(countMethod).invoke(Objects.requireNonNull(dataField).get(screen));
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
            return -1;
        }
    }

    /**
     * Whether the player switched category since this screen opened.
     */
    public static boolean categoryChanged(final Screen screen)
    {
        return tracked.get() == screen && changed;
    }

    // After the screen drew (its anchors were cleared before), before the overlay reads them (lowest priority)
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderPost(final ScreenEvent.Render.Post event)
    {
        final Screen screen = event.getScreen();
        if (!available(screen))
        {
            return;
        }
        final String current = category(screen);
        if (tracked.get() != screen)
        {
            tracked = new WeakReference<>(screen);
            initial = current;
            changed = false;
        }
        else if (!Objects.equals(current, initial))
        {
            changed = true;
        }
        if (current != null && !current.equals(Signals.current(Signals.SKILLS_CATEGORY)))
        {
            Signals.fire(Signals.SKILLS_CATEGORY, current);
        }
        markZone(screen);
        markTabs(screen);
        markPoints(screen);
    }

    // The large zone of the tree, its core in the middle (the bubble may sit on the rest of it, never on the core)
    private static void markZone(final Screen screen)
    {
        final int top;
        final int left;
        final int right;
        final int bottom;
        try
        {
            final Field[] padding = Objects.requireNonNull(paddingFields);
            top = padding[0].getInt(screen);
            left = padding[1].getInt(screen);
            right = padding[2].getInt(screen);
            bottom = padding[3].getInt(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
            return;
        }
        final int width = screen.width - left - right;
        final int height = screen.height - top - bottom;
        if (width <= 0 || height <= 0)
        {
            return;
        }
        final int coreW = Math.max(1, (int) Math.round(width * CORE_SHARE_W));
        final int coreH = Math.max(1, (int) Math.round(height * CORE_SHARE_H));
        Anchors.mark(Anchors.SKILLS_ZONE, left, top, width, height, left + (width - coreW) / 2, top + (height - coreH) / 2, coreW, coreH);
    }

    private static void markTabs(final Screen screen)
    {
        final int count = categoryCount(screen);
        if (count <= 0)
        {
            return;
        }
        final int offset;
        try
        {
            offset = (Integer) Objects.requireNonNull(offsetMethod).invoke(Objects.requireNonNull(dataField).get(screen));
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
            return;
        }
        // Same test as SkillsScreen.forEachVisibleTab
        int left = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        for (int i = 0; i < count; i++)
        {
            final int tx = TAB_X + (i - offset) * TAB_STEP + (offset > 0 ? TAB_SHIFT : 0);
            if (tx >= TAB_X && tx + TAB_W <= screen.width - TAB_RIGHT)
            {
                left = Math.min(left, tx);
                right = Math.max(right, tx + TAB_W);
            }
        }
        if (right > left)
        {
            Anchors.mark(Anchors.SKILLS_TABS, left, TAB_Y, right - left, TAB_H);
        }
    }

    private static void markPoints(final Screen screen)
    {
        final boolean small;
        try
        {
            small = Objects.requireNonNull(smallField).getBoolean(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
            return;
        }
        final int right = screen.width - 8;
        if (small)
        {
            // Points on line 42, the XP bar under them at the right on line 53
            final int left = screen.width - 16 - XP_W - 2;
            Anchors.mark(Anchors.SKILLS_POINTS, left, 40, right - left, 20);
        }
        else
        {
            // XP bar centred on line 43, points at the right on line 42: one band from the bar to the right edge
            final int left = (screen.width - XP_W) / 2 - 2;
            Anchors.mark(Anchors.SKILLS_POINTS, left, 40, right - left, 12);
        }
    }

    private static boolean resolve(final Screen screen)
    {
        if (resolved)
        {
            return !failed;
        }
        resolved = true;
        try
        {
            final Class<?> type = screen.getClass();
            categoryField = open(type.getDeclaredField("optActiveCategoryId"));
            smallField = open(type.getDeclaredField("small"));
            dataField = open(type.getDeclaredField("data"));
            open(type.getDeclaredField("bounds"));
            paddingFields = new Field[] {open(type.getDeclaredField("contentPaddingTop")), open(type.getDeclaredField("contentPaddingLeft")),
              open(type.getDeclaredField("contentPaddingRight")), open(type.getDeclaredField("contentPaddingBottom"))};
            final Class<?> data = Objects.requireNonNull(dataField).getType();
            countMethod = data.getMethod("getCategoriesCount");
            offsetMethod = data.getMethod("getOffset");
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            fail(e);
        }
        return !failed;
    }

    private static Field open(final Field field)
    {
        field.setAccessible(true);
        return field;
    }

    private static void fail(final Throwable e)
    {
        if (!failed)
        {
            failed = true;
            InterregneMod.LOGGER.warn("Tutoriel : arbre de compétences illisible (Puffish Skills a changé ?) ; le guide garde sa bulle seule, "
              + "sans projecteur : {}", e.toString());
        }
    }
}
