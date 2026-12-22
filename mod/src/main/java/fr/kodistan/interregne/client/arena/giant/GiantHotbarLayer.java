package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The giant's greyed hotbar (docs/oneshot/arenes-geant-conception.md, 4.4): during the Rage the items cannot be used, so
 * a grey veil lies over every slot that holds one, off hand included. Same coordinates as the vanilla hotbar, so it
 * follows the GUI scale.
 */
public final class GiantHotbarLayer
{
    private static final int VEIL = 0xA0303030;
    private static final int SLOT = 16;
    /** Above the items (drawn around z 150) and their counts (z 200). */
    private static final float Z = 300F;

    /** UiShot: the veil drawn without the Rage. */
    private static boolean demo;

    private GiantHotbarLayer()
    {
    }

    /** Called once from the mod constructor on a client. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.HOTBAR,
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_giant_hotbar"), GiantHotbarLayer::render));
    }

    /** UiShot only. */
    public static void setDemo(final boolean on)
    {
        demo = on;
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        // A modded layer does not inherit the vanilla hotbar's conditions: F1 and spectator (no hotbar) by hand
        if (mc.options.hideGui || player == null || player.isSpectator() || !demo && !GiantInput.isGiant(player))
        {
            return;
        }
        final int center = graphics.guiWidth() / 2;
        final int top = graphics.guiHeight() - 19;
        final Inventory inventory = player.getInventory();
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, Z);
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            if (!inventory.getItem(i).isEmpty())
            {
                veil(graphics, center - 91 + 3 + i * 20, top);
            }
        }
        if (!player.getOffhandItem().isEmpty())
        {
            final boolean left = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
            veil(graphics, left ? center - 91 - 26 : center + 91 + 10, top);
        }
        graphics.pose().popPose();
    }

    private static void veil(final GuiGraphics graphics, final int x, final int y)
    {
        graphics.fill(x, y, x + SLOT, y + SLOT, VEIL);
    }
}
