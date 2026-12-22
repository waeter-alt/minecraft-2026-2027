package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.client.arena.ArenaKitScreen;
import fr.kodistan.interregne.client.arena.VendorRenderer;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Client side of the kits (T7): the counter clerk's renderer, and the kit menu opened by the server (counter) or by
 * the respawn screen's button (with the content the server sent at the death).
 */
public final class KitClientParts
{
    /** The respawn menu's content, sent at the death, and when it arrived. */
    @Nullable
    private static ArenaKitsPayload respawn;
    private static long respawnAt;

    private KitClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaKitParts.VENDOR.get(), VendorRenderer::new));
    }

    /** The server opens the kit menu, or answers a choice with its new content. */
    public static void onKits(final ArenaKitsPayload payload)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (payload.context() == ArenaKitsPayload.Context.RESPAWN)
        {
            respawn = payload;
            respawnAt = Util.getMillis();
        }
        if (minecraft.screen instanceof ArenaKitScreen screen && screen.context() == payload.context())
        {
            ArenaKitScreen.refresh(screen, payload);
        }
        else if (payload.context() == ArenaKitsPayload.Context.VENDOR && payload.windowTicks() > 0)
        {
            ArenaKitScreen.open(payload, Util.getMillis(), null);
        }
    }

    /** The respawn screen's « Changer de kit »: the menu with what the server sent at this death. */
    public static boolean openFromRespawn(final Screen parent)
    {
        if (respawn == null)
        {
            return false;
        }
        ArenaKitScreen.open(respawn, respawnAt, parent);
        return true;
    }
}
