package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;

import java.util.List;
import java.util.Set;

/**
 * Nothing else talks over the tutorial's banners (conception 6.6): while it shows, the « new recipe » and advancement
 * toasts and vanilla's own tutorial hints are dropped, not delayed (the recipe book and the advancements screen still
 * have them), and so are MineColonies' long chat lines on founding and on the town's land growing, which the banners
 * already say in a few words. Our own lines on a building order go too (« Payé », « Chantier lancé / terminé »,
 * « Écarte-toi du chantier », « … devient la Région … »): the site's bar, the banners and the HUD's purse already show
 * them, and in a row they covered the tutorial's card (naif-1, 013-014). The build mode still reads them (BuildMode.onChat
 * receives cancelled lines) to say on its plate that the order went through.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BruitDuDebut
{
    /** Chat lines the tutorial says better: the founding story, the land claimed at each level, the advancements. */
    private static final Set<String> TUS = Set.of(
      "com.minecolonies.coremod.progress.colony_founded",
      "com.minecolonies.coremod.colonysizechange",
      "chat.type.advancement.task",
      "chat.type.advancement.goal",
      "chat.type.advancement.challenge");

    /** Starts of our own lines on a building order, muted during the tutorial. */
    private static final List<String> DEBUTS_TUS = List.of("Payé", "Chantier lancé", "Chantier terminé", "Écarte-toi du chantier", "Caisses livrées au chantier");
    /** Middle of the line that names a town's region (Regions), for every player on the server. */
    private static final String REGION = " devient la Région";

    private BruitDuDebut()
    {
    }

    @SubscribeEvent
    public static void onToast(final ToastAddEvent event)
    {
        if ((event.getToast() instanceof RecipeToast || event.getToast() instanceof AdvancementToast || event.getToast() instanceof TutorialToast) && ClientTutorial.actif())
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChat(final ClientChatReceivedEvent event)
    {
        if (tu(event.getMessage()) && ClientTutorial.actif())
        {
            event.setCanceled(true);
        }
    }

    static boolean tu(final Component message)
    {
        if (message.getContents() instanceof TranslatableContents translatable && TUS.contains(translatable.getKey()))
        {
            return true;
        }
        // MineColonies may wrap its line in an empty text carrying a coloured prefix
        return message.getSiblings().stream().anyMatch(BruitDuDebut::tu) || ligneTue(message.getString());
    }

    /** One of our plain lines the tutorial mutes, by its text. */
    static boolean ligneTue(final String ligne)
    {
        return DEBUTS_TUS.stream().anyMatch(ligne::startsWith) || ligne.contains(REGION);
    }
}
