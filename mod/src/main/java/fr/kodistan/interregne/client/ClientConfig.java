package fr.kodistan.interregne.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-player display settings. Client config: lives in the game's own config folder, shared by every world.
 */
public final class ClientConfig
{
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue SHOW_LOCAL_STYLE_PACKS = BUILDER
      .comment("List the local Structurize packs (\"Dev\", your own name...) among the styles of the catalogue.",
               "They hold your scans, not a style of the game, so they are hidden unless you test one of your own packs")
      .define("showLocalStylePacks", false);

    static
    {
        BUILDER.push("buildings");
    }

    public static final ModConfigSpec.BooleanValue CLICK_ON_WALLS = BUILDER
      .comment("A right click on any block of a finished building of your town opens its window, as the hut block does.",
               "Empty hand only (or whatever you hold, on the building the tutorial asks to open); never while sneaking,",
               "and a block with a use of its own (door, chest, trapdoor, crafting table...) keeps it")
      .define("clicSurLesMurs", true);

    public static final ModConfigSpec.BooleanValue BORDER_OUTSIDE_BUILD_MODE = BUILDER
      .comment("Draw your town's red border grid whenever the wand is in hand, as MineColonies does.",
               "Off: only in the build mode, where it helps to place (three players took it for a bug in the sky)")
      .define("grilleHorsConstruction", false);

    static
    {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig()
    {
    }

    /**
     * Whether local packs are listed; false while the config is not loaded yet.
     */
    public static boolean showLocalStylePacks()
    {
        try
        {
            return SHOW_LOCAL_STYLE_PACKS.get();
        }
        catch (final IllegalStateException e)
        {
            return false;
        }
    }

    /**
     * Whether the town's border grid shows outside the build mode; false while the config is not loaded yet.
     */
    public static boolean borderOutsideBuildMode()
    {
        try
        {
            return BORDER_OUTSIDE_BUILD_MODE.get();
        }
        catch (final IllegalStateException e)
        {
            return false;
        }
    }

    /**
     * Whether a right click on a building's walls opens its window; true while the config is not loaded yet.
     */
    public static boolean clickOnWalls()
    {
        try
        {
            return CLICK_ON_WALLS.get();
        }
        catch (final IllegalStateException e)
        {
            return true;
        }
    }
}
