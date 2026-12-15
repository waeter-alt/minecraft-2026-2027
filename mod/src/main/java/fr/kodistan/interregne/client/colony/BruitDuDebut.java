package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ToastAddEvent;

/**
 * Nothing else talks while the player founds his town (conception 6.6): the « new recipe » and advancement toasts, and
 * vanilla's own tutorial hints, wait until act 1 is over. They are dropped, not delayed: the recipe book and the
 * advancements screen still have them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BruitDuDebut
{
    private BruitDuDebut()
    {
    }

    /**
     * Act 1, « Fonde ta ville »: the tutorial shows and the town is not founded yet, or its objective followed is of act 1.
     */
    public static boolean acte1()
    {
        if (!ClientTutorial.actif())
        {
            return false;
        }
        if (!ClientTutorial.villeFondee())
        {
            return true;
        }
        final Parcours.Objectif suivi = ClientTutorial.suivi();
        return suivi != null && suivi.acte() == Parcours.Acte.FONDER;
    }

    @SubscribeEvent
    public static void onToast(final ToastAddEvent event)
    {
        if ((event.getToast() instanceof RecipeToast || event.getToast() instanceof AdvancementToast || event.getToast() instanceof TutorialToast) && acte1())
        {
            event.setCanceled(true);
        }
    }
}
