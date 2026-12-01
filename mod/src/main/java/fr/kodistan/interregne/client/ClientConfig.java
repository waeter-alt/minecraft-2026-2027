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
}
