package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Where the tutorial's targets are on screen this frame. The mod's screens draw in immediate mode (their {@code Hit}s are
 * rebuilt every frame), so there is no widget to point at: a screen calls {@link #mark} on the same line, with the same
 * values, as the {@code Hit} of the button. Cleared before each screen render, read by the {@link Overlay} after it.
 * <p>
 * Ids are a closed list (the constants and builders below): a typo in a screen would otherwise leave a guide without its
 * spotlight and nobody would notice. Unknown ids are dropped with a log line.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Anchors
{
    // --- Catalogue and build mode ---
    /** Prefix of a catalogue category: {@link #category(String)}. */
    public static final String CATALOGUE_CATEGORY = "catalogue.categorie.";
    /** Prefix of a catalogue card: {@link #card(String)}. */
    public static final String CATALOGUE_CARD     = "catalogue.carte.";
    public static final String CATALOGUE_PLACE    = "catalogue.placer";
    public static final String BUILD_CONFIRM      = "construction.valider";
    // --- Huts ---
    public static final String FARM_CROP          = "ferme.culture";
    public static final String DEPOT_HARVEST      = "depot.recolter";
    /** The Mine's big « Ramasser » button, which starts the Filons game. */
    public static final String MINE_PLAY          = "mine.jouer";
    /** The first button of the Filons' result screen, which cashes with the bonus. */
    public static final String MINE_CASH          = "mine.encaisser";
    // --- Hub ---
    /** Prefix of a hub page: {@link #hubPage(String)}. */
    public static final String HUB_PAGE           = "hub.page.";
    public static final String HUB_TOOL_TUTORIAL  = "hub.outil.tutoriel";
    // --- City ---
    public static final String HDV_BUY            = "hdv.acheter";
    public static final String HDV_TAB_SELL       = "hdv.onglet.vendre";
    public static final String SHOP_BUY           = "boutique.acheter";
    public static final String SHOP_CATEGORY      = "boutique.categorie";
    // --- Skill tree (computed by reflection on Puffish Skills) ---
    public static final String SKILLS_TABS        = "arbre.onglets";
    public static final String SKILLS_POINTS      = "arbre.points";

    private static final Set<String> FIXED = Set.of(CATALOGUE_PLACE, BUILD_CONFIRM, FARM_CROP, DEPOT_HARVEST, MINE_PLAY, MINE_CASH,
      HUB_TOOL_TUTORIAL, HDV_BUY, HDV_TAB_SELL, SHOP_BUY, SHOP_CATEGORY, SKILLS_TABS, SKILLS_POINTS);
    private static final Set<String> PREFIXES = Set.of(CATALOGUE_CATEGORY, CATALOGUE_CARD, HUB_PAGE);

    /**
     * A target on screen, in GUI units.
     *
     * @param hidden -1 when the target is scrolled above its clip area, 1 below, 0 when it shows
     */
    public record Rect(int x, int y, int width, int height, int hidden)
    {
        public boolean contains(final double mx, final double my)
        {
            return hidden == 0 && mx >= x && mx < x + width && my >= y && my < y + height;
        }

        public int centerX()
        {
            return x + width / 2;
        }

        public int centerY()
        {
            return y + height / 2;
        }
    }

    private static final Map<String, Rect> FRAME = new HashMap<>();
    private static final Set<String> warned = new java.util.HashSet<>();

    private Anchors()
    {
    }

    public static String category(final String need)
    {
        return CATALOGUE_CATEGORY + need.toLowerCase(Locale.ROOT);
    }

    public static String card(final String buildingId)
    {
        return CATALOGUE_CARD + buildingId;
    }

    public static String hubPage(final String page)
    {
        return HUB_PAGE + page.toLowerCase(Locale.ROOT);
    }

    /**
     * The target {@code id} is drawn at this rectangle this frame, fully on screen.
     */
    public static void mark(final String id, final int x, final int y, final int width, final int height)
    {
        if (known(id))
        {
            FRAME.put(id, new Rect(x, y, width, height, 0));
        }
    }

    /**
     * The target {@code id} is drawn inside a scrolled area whose visible band is {@code clipTop..clipBottom}: it only
     * counts as shown if it is wholly inside, otherwise the overlay points at the edge with « Fais défiler ».
     */
    public static void mark(final String id, final int x, final int y, final int width, final int height, final int clipTop, final int clipBottom)
    {
        if (!known(id))
        {
            return;
        }
        final int hidden = y < clipTop ? -1 : y + height > clipBottom ? 1 : 0;
        FRAME.put(id, hidden == 0 ? new Rect(x, y, width, height, 0)
          : new Rect(x, hidden < 0 ? clipTop : clipBottom - 1, width, 1, hidden));
    }

    /**
     * The target as marked during this frame's render, or null. Read after the screen drew (the overlay, the guides).
     */
    @Nullable
    public static Rect get(final String id)
    {
        return FRAME.get(id);
    }

    /**
     * Whether the target shows on screen, not scrolled away.
     */
    public static boolean visible(final String id)
    {
        final Rect rect = FRAME.get(id);
        return rect != null && rect.hidden() == 0;
    }

    /**
     * Whether the target was marked this frame at all, shown or scrolled away: the screen that holds it is open.
     */
    public static boolean present(final String id)
    {
        return FRAME.containsKey(id);
    }

    /**
     * Every target marked this frame (UiShot reports them).
     */
    public static Map<String, Rect> all()
    {
        return Map.copyOf(FRAME);
    }

    public static boolean known(final String id)
    {
        if (FIXED.contains(id))
        {
            return true;
        }
        for (final String prefix : PREFIXES)
        {
            if (id.startsWith(prefix) && id.length() > prefix.length())
            {
                return true;
            }
        }
        if (warned.add(id))
        {
            InterregneMod.LOGGER.warn("Tutoriel : ancre inconnue « {} », ignorée", id);
        }
        return false;
    }

    // Before every listener: the screen's render marks this frame's targets after it
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderPre(final ScreenEvent.Render.Pre event)
    {
        FRAME.clear();
    }

    @SubscribeEvent
    public static void onClosing(final ScreenEvent.Closing event)
    {
        FRAME.clear();
    }
}
