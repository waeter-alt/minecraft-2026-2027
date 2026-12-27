package fr.kodistan.interregne.client.camera;

import com.mojang.logging.LogUtils;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * L'orientation que le joueur a donnée lui-même à la vue aérienne (R32) : une seule pour bâtiments, chemins, murailles et
 * terrain, gardée sur ce PC pour tous les mondes et serveurs. Le jeu et les captures tournent la caméra sans passer par ici.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class OrientationVue
{
    /** Le nord en haut de l'écran, tant que le joueur n'a jamais tourné la vue. */
    public static final float NORD = 180;
    public static final float INCLINAISON = 58;
    private static final String FICHIER = "vue-aerienne.txt";

    public record Vue(float lacet, float inclinaison)
    {
    }

    @Nullable
    private static Vue choisie;
    private static boolean lue;
    private static boolean aEcrire;
    private static boolean ignoree;

    private OrientationVue()
    {
    }

    /** Ce que le joueur a choisi, null s'il n'a jamais tourné la vue. */
    @Nullable
    public static Vue choisie()
    {
        if (ignoree)
        {
            return null;
        }
        if (!lue)
        {
            lue = true;
            try
            {
                choisie = Files.exists(fichier()) ? lire(Files.readString(fichier())) : null;
            }
            catch (final Exception e)
            {
                LogUtils.getLogger().warn("Vue aérienne : {} illisible, nord en haut", FICHIER, e);
            }
        }
        return choisie;
    }

    /** À chaque ouverture : la vue du joueur, sinon le nord et cette inclinaison. */
    public static Vue ouverture(final float inclinaison)
    {
        final Vue vue = choisie();
        return vue != null ? vue : new Vue(NORD, inclinaison);
    }

    /** Le geste du joueur, et lui seul. Rien n'est écrit avant {@link #garder}. */
    public static void tourner(final double lacet, final double inclinaison)
    {
        AerialCamera.rotate(lacet, inclinaison);
        choisie();
        choisie = new Vue(Mth.wrapDegrees(AerialCamera.yaw()), AerialCamera.pitch());
        aEcrire = true;
    }

    /** À la fin du geste, et à la fermeture de la vue si le bouton est encore tenu. */
    public static void garder()
    {
        if (!aEcrire || ignoree || choisie == null)
        {
            return;
        }
        aEcrire = false;
        try
        {
            Files.createDirectories(fichier().getParent());
            Files.writeString(fichier(), ecrire(choisie));
        }
        catch (final Exception e)
        {
            LogUtils.getLogger().warn("Vue aérienne : {} pas écrit", FICHIER, e);
        }
    }

    @SubscribeEvent
    public static void onArret(final GameShuttingDownEvent event)
    {
        garder();
    }

    /** Captures de développement : toujours le nord, rien de gardé. */
    public static void ignorer(final boolean oui)
    {
        ignoree = oui;
    }

    /** Null si le texte est abîmé ou hors limites. */
    @Nullable
    static Vue lire(final String texte)
    {
        final String[] mots = texte.trim().split("\\s+");
        if (mots.length != 2)
        {
            return null;
        }
        try
        {
            final float lacet = Float.parseFloat(mots[0]);
            final float inclinaison = Float.parseFloat(mots[1]);
            // Écrit ainsi, NaN est refusé aussi
            return Math.abs(lacet) <= 180 && inclinaison >= AerialCamera.MIN_PITCH && inclinaison <= AerialCamera.MAX_PITCH ? new Vue(lacet, inclinaison) : null;
        }
        catch (final NumberFormatException e)
        {
            return null;
        }
    }

    static String ecrire(final Vue vue)
    {
        return String.format(Locale.ROOT, "%.2f %.2f", vue.lacet(), vue.inclinaison());
    }

    private static Path fichier()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("interregne").resolve(FICHIER);
    }
}
