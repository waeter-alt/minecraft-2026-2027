package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.network.IntendanceQuotePayload;
import org.jetbrains.annotations.Nullable;

/**
 * Fake client data for {@link UiShot} captures. Every field is null outside a capture, and the readers then use the
 * real data.
 */
public final class DevOverrides
{
    @Nullable
    public static IntendanceQuotePayload quote;
    /**
     * True to show the Intendance as still waiting for the server's prices.
     */
    public static boolean quoteLoading;
    @Nullable
    public static Long treasury;
    @Nullable
    public static Long purse;
    /** The Imperial Bank balance believed with a faked purse (none when null). */
    @Nullable
    public static Long bank;
    @Nullable
    public static Long influence;
    /**
     * Key of the crate whose colony sign is shown at rest, with the name written on it.
     */
    @Nullable
    public static String bannerCrate;
    public static String bannerName = "Brumeval";
    /**
     * True to show the HUD war indicator without a real war.
     */
    public static boolean war;
    /**
     * Crates shown as carried by the HUD, without a real inventory.
     */
    @Nullable
    public static Integer crates;
    /**
     * Town hall level the build catalogue believes in, to photograph its locks without levelling a real town hall.
     */
    @Nullable
    public static Integer townHallLevel;
    /**
     * How many copies of a hut the town hall caps (the mines) the build catalogue believes the colony has.
     */
    @Nullable
    public static Integer hutCount;
    /**
     * Forced mouse position in GUI pixels for our screens, so captures never show a stray hover.
     */
    @Nullable
    public static int[] hover;
    /**
     * The 36 inventory slots (0-8 hotbar, 9-35 bag) the shop windows' selling tab believes the player holds.
     */
    @Nullable
    public static java.util.List<net.minecraft.world.item.ItemStack> bag;

    /** The regional bank's window believes the player this far (true) or near (false); the real distance when null. */
    @Nullable
    public static Boolean bankFar;

    /** What the warehouse's window believes its racks hold; the real stock when null. */
    @Nullable
    public static java.util.List<com.minecolonies.api.crafting.ItemStorage> stock;

    private DevOverrides()
    {
    }

    public static void clear()
    {
        quote = null;
        quoteLoading = false;
        treasury = null;
        purse = null;
        bank = null;
        influence = null;
        bannerCrate = null;
        hover = null;
        townHallLevel = null;
        hutCount = null;
        war = false;
        crates = null;
        bag = null;
        bankFar = null;
        stock = null;
    }
}
