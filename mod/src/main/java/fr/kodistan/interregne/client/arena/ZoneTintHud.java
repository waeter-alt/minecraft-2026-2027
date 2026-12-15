package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Standing in a capture zone, the edges of the screen take its colour (retours 3, critère 5): the middle stays clear,
 * and it is drawn under the whole HUD.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ZoneTintHud
{
    private static final ResourceLocation TINT = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/misc/zone_tint.png");
    private static final int SIZE = 256;
    private static final float OPACITY = 0.55F;

    private ZoneTintHud()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_zone_tint"),
          ZoneTintHud::render);
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientArena.inArena() || mc.player == null || mc.options.hideGui)
        {
            return;
        }
        final Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (final ZoneRenderer.Zone zone : ZoneRenderer.zones())
        {
            // A hill that has not opened yet at this place is not one to be in
            if (zone.state() == ZoneStyle.State.WAITING || !ZoneRenderer.within(eye, zone))
            {
                continue;
            }
            final int rgb = zone.state().rgb();
            final float alpha = OPACITY * ZoneStyle.alpha(zone.state(), System.currentTimeMillis());
            RenderSystem.enableBlend();
            graphics.setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F, alpha);
            graphics.blit(TINT, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0F, 0F, SIZE, SIZE, SIZE, SIZE);
            graphics.setColor(1F, 1F, 1F, 1F);
            RenderSystem.disableBlend();
            return;
        }
    }
}
