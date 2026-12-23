package fr.kodistan.interregne.client.tutorial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * One-line signals from screens whose state is private (the catalogue's category and selection, the hub's page, a shop's
 * tab): {@code Signals.fire(Signals.HUB_PAGE, page.name())}. The guides read them to know what the player really did;
 * nothing here moves a step forward by itself.
 * <p>
 * A signal belongs to the screen that was open when it fired: once another screen opens, it reads as never fired, so a
 * catalogue closed on « Fondamentaux » does not count for the next one.
 */
public final class Signals
{
    /** The catalogue's category shown: {@code CatalogueIndex.Need} name. */
    public static final String CATALOGUE_CATEGORY = "catalogue.categorie";
    /** The catalogue's selected card: building id ({@code "warehouse"}), or the plan name for a plan without hut. */
    public static final String CATALOGUE_SELECT   = "catalogue.select";
    /** The hub's page: {@code ColonyHubScreen.Page} name. */
    public static final String HUB_PAGE           = "hub.page";
    /** A {@code ServiceScreen}'s tab (Hôtel des ventes): the tab's id. */
    public static final String SERVICE_TAB        = "service.onglet";
    /** A {@code ShopScreen}'s category, or {@code "revendre"}. */
    public static final String SHOP_CATEGORY      = "boutique.categorie";
    /** The skill tree's category ({@code class_skills}…), read by reflection on Puffish Skills. */
    public static final String SKILLS_CATEGORY    = "arbre.categorie";
    /**
     * The building type ({@code "tavern"}) of a hut window that is not our {@code HutScreen} (a MineColonies window kept as
     * it is): fired by the screen when it opens, so the course knows whose window the player opened. Our {@code HutScreen}
     * and the hub need not fire it: the engine reads their building itself.
     */
    public static final String HUT_TYPE           = "hutte.type";

    private record Fired(WeakReference<Screen> screen, String value, Set<String> history)
    {
    }

    private static final Map<String, Fired> FIRED = new HashMap<>();

    private Signals()
    {
    }

    /**
     * The open screen's state changed. Call it at the line where the private field changes.
     */
    public static void fire(final String key, final String value)
    {
        final Screen screen = Minecraft.getInstance().screen;
        final Fired before = FIRED.get(key);
        final Set<String> history = before != null && before.screen().get() == screen && screen != null ? before.history() : new HashSet<>();
        history.add(value);
        FIRED.put(key, new Fired(new WeakReference<>(screen), value, history));
    }

    /**
     * The last value fired on the open screen, or null if the open screen never fired it.
     */
    @Nullable
    public static String current(final String key)
    {
        final Fired fired = live(key);
        return fired == null ? null : fired.value();
    }

    /**
     * Whether this value was fired at some point on the open screen (the hub's « Bâtiments » page was visited, even if
     * the player has moved on to another page since).
     */
    public static boolean seen(final String key, final String value)
    {
        final Fired fired = live(key);
        return fired != null && fired.history().contains(value);
    }

    /**
     * How many different values were fired on the open screen (catalogue categories tried: the Secours counts them).
     */
    public static int count(final String key)
    {
        final Fired fired = live(key);
        return fired == null ? 0 : fired.history().size();
    }

    /**
     * Forgets everything: logout, or a test that sets the state itself.
     */
    public static void clear()
    {
        FIRED.clear();
    }

    @Nullable
    private static Fired live(final String key)
    {
        final Fired fired = FIRED.get(key);
        final Screen screen = Minecraft.getInstance().screen;
        return fired != null && screen != null && fired.screen().get() == screen ? fired : null;
    }
}
