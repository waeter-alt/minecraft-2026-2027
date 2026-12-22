package fr.kodistan.interregne.cite.kit;

import net.minecraft.world.level.block.IronBarsBlock;

/**
 * A kit pane (kind {@code pane}, the leaded glass): joins its neighbours like glass panes, which only needs
 * {@code instanceof IronBarsBlock}.
 */
public class KitPaneBlock extends IronBarsBlock
{
    public KitPaneBlock(final Properties properties)
    {
        super(properties);
    }
}
