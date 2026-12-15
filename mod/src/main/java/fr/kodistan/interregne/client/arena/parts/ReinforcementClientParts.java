package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaReinforcementParts;
import fr.kodistan.interregne.client.arena.ArenaTroopRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Client side of the reinforcements (T11): the soldiers drawn as level 3 légionnaires and archers, and the banner, planted
 * and as an item.
 */
public final class ReinforcementClientParts
{
    private ReinforcementClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
            event.registerEntityRenderer(ArenaReinforcementParts.SOLDIER.get(), context -> new ArenaTroopRenderer<>(context, "legionnaire"));
            event.registerEntityRenderer(ArenaReinforcementParts.ARCHER.get(), context -> new ArenaTroopRenderer<>(context, "archere"));
            event.registerEntityRenderer(ArenaReinforcementParts.BANNER.get(), ArenaTroopRenderer.BannerRenderer::new);
        });
        modBus.addListener(RegisterClientExtensionsEvent.class, event -> event.registerItem(new IClientItemExtensions()
        {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer()
            {
                if (renderer == null)
                {
                    renderer = new ArenaTroopRenderer.BannerItemRenderer();
                }
                return renderer;
            }
        }, ArenaReinforcementParts.BANNER_ITEM.get()));
    }
}
