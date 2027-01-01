package fr.kodistan.interregne.client.touches;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * The inventory key closes our parchment screens (huts, town hall, shops) as it closes a chest: same effect as Escape. Not
 * while a text field has the focus, nor when the screen has its own use for the key.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FermerParInventaire
{
    /** The screen whose text field had the focus when the key went down: Tab moves the focus before the screen gives its answer. */
    private static Screen saisie;

    private FermerParInventaire()
    {
    }

    @SubscribeEvent
    public static void avant(final ScreenEvent.KeyPressed.Pre event)
    {
        saisie = ecrit(event.getScreen()) || event.getScreen() instanceof ParchmentScreen parchemin && parchemin.saisit() ? event.getScreen() : null;
    }

    @SubscribeEvent
    public static void apres(final ScreenEvent.KeyPressed.Post event)
    {
        final Screen screen = event.getScreen();
        if (screen instanceof ParchmentScreen && screen != saisie && screen == Minecraft.getInstance().screen && screen.shouldCloseOnEsc()
              && Minecraft.getInstance().options.keyInventory.matches(event.getKeyCode(), event.getScanCode()))
        {
            event.setCanceled(screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        }
    }

    private static boolean ecrit(final GuiEventListener element)
    {
        if (element instanceof EditBox champ)
        {
            return champ.canConsumeInput();
        }
        return element instanceof ContainerEventHandler conteneur && conteneur.getFocused() != null && ecrit(conteneur.getFocused());
    }
}
