package fr.kodistan.interregne.client.voix;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.dev.ArrierePlan;
import fr.kodistan.interregne.client.tutorial.VisiteScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Opens Simple Voice Chat's own setup guide on the first connection to a server that has it. The key of its menu is taken
 * away ({@code ReglesTouches}), so nothing else would lead a new player there.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GuideMicro
{
    private static final String VOIX = "voicechat";
    /** The hidden clients of the automated tests do without it, unless the test is about it. */
    private static final boolean VOULU = !ArrierePlan.ACTIF || Boolean.getBoolean("interregne.guideMicro");

    private static final OuvertureGuide OUVERTURE = new OuvertureGuide();
    private static boolean enPanne;

    private GuideMicro()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!VOULU || enPanne || mc.player == null || mc.level == null || mc.isSingleplayer() || !ModList.get().isLoaded(VOIX))
        {
            return;
        }
        try
        {
            final boolean aFaire = VoixMod.aFaire();
            if (OUVERTURE.tick(aFaire && VoixMod.joignable(), aFaire, aFaire && mc.getOverlay() == null && VisiteScreen.calme(mc, mc.player)))
            {
                mc.setScreen(VoixMod.guide(null));
            }
        }
        catch (final LinkageError | RuntimeException e)
        {
            // Another version of the mod: the game goes on without the guide
            enPanne = true;
            InterregneMod.LOGGER.error("[Voix] guide du micro indisponible", e);
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        OUVERTURE.deconnexion();
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Demarrage
    {
        private Demarrage()
        {
        }

        /** After the mod's own setup: its « Config » button led, the guide once done, to a page without the microphone. */
        @SubscribeEvent
        public static void onLoaded(final FMLLoadCompleteEvent event)
        {
            ModList.get().getModContainerById(VOIX).ifPresent(mod -> mod.registerExtensionPoint(IConfigScreenFactory.class,
              (java.util.function.Supplier<IConfigScreenFactory>) () -> (container, parent) -> VoixMod.guide(parent)));
        }
    }
}
