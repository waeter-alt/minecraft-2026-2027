package fr.kodistan.interregne.client.rpg.classes;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.puffish.skillsmod.client.SkillsClientMod;
import net.puffish.skillsmod.client.gui.SkillsScreen;

import java.util.Optional;

/**
 * K, the first time: Puffish Skills opens its tree itself (its key handler is not cancellable), so its screen is swapped
 * for the class gallery as it opens, as long as the player neither received an outfit nor chose « Plus tard ». After
 * that, K opens the tree as before. Only wired when Puffish Skills is loaded (RpgClientCompat).
 * <p>
 * Nothing is swapped before the server sent the class state ({@link ClientClasses#connu()}): on a server without our
 * classes the tree keeps opening as it always did.
 */
public final class ClassesTouche
{
    static final ResourceLocation CLASSES = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills");

    /** Set while {@link #ouvrirArbre()} opens the tree, so its own opening is not swapped for the gallery. */
    private static boolean laisser;

    private ClassesTouche()
    {
    }

    public static void register()
    {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Opening.class, ClassesTouche::opening);
    }

    private static void opening(final ScreenEvent.Opening event)
    {
        if (!(event.getNewScreen() instanceof SkillsScreen))
        {
            return;
        }
        // K pressed: the reminder has done its job
        ArbreGuide.effacerRappel();
        if (laisser || !ClientClasses.connu() || ClientClasses.vu() || Minecraft.getInstance().player == null)
        {
            return;
        }
        event.setCanceled(true);
        Minecraft.getInstance().tell(() -> EcranClasses.ouvrir(EcranClasses.Depart.GALERIE));
    }

    /**
     * Opens Puffish's tree on the class category, never swapped for the gallery.
     */
    public static void ouvrirArbre()
    {
        laisser = true;
        try
        {
            SkillsClientMod.getInstance().openScreen(Optional.of(CLASSES));
        }
        finally
        {
            laisser = false;
        }
    }
}
