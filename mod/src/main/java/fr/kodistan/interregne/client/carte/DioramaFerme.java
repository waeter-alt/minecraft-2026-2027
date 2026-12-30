package fr.kodistan.interregne.client.carte;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.SansRadar;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Diorama is only the ground of our kingdom map. Everything it brings for itself is closed: its map (which would open below
 * town hall level 2), its mini-map, its waypoints and its settings. Its keys: {@code ReglesTouches.RETIREES}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class DioramaFerme
{
    static final String DIORAMA = "diorama";
    private static final String CLASSES = "dev.diorama.";

    private DioramaFerme()
    {
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Demarrage
    {
        private Demarrage()
        {
        }

        @SubscribeEvent
        public static void onConstruct(final FMLConstructModEvent event)
        {
            if (ModList.get().isLoaded(DIORAMA))
            {
                DioramaReglages.imposer(FMLPaths.GAMEDIR.get());
            }
        }

        @SubscribeEvent
        public static void onSetup(final FMLClientSetupEvent event)
        {
            // The mods list greys its « Config » button
            ModList.get().getModContainerById(DIORAMA).ifPresent(mod -> mod.registerExtensionPoint(IConfigScreenFactory.class,
              (java.util.function.Supplier<IConfigScreenFactory>) () -> null));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScreen(final ScreenEvent.Opening event)
    {
        final Screen ecran = event.getNewScreen();
        if (ecran != null && ecran.getClass().getName().startsWith(CLASSES))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLayer(final RenderGuiLayerEvent.Pre event)
    {
        if (DIORAMA.equals(event.getName().getNamespace()))
        {
            event.setCanceled(true);
        }
    }

    /** The order « no radar » is for Diorama, which has read it by now: not an empty line in the player's chat. */
    @SubscribeEvent
    public static void onChat(final ClientChatReceivedEvent.System event)
    {
        if (event.getMessage().getString().equals(SansRadar.FAIR_PLAY))
        {
            event.setCanceled(true);
        }
    }
}
