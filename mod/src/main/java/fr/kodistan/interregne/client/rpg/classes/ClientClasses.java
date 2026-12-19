package fr.kodistan.interregne.client.rpg.classes;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ClasseEtatPayload;
import fr.kodistan.interregne.network.ClasseGuideVuPayload;
import fr.kodistan.interregne.network.ClasseReponsePayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.function.Consumer;

/**
 * What this client knows of its class: the outfit received (or none) and « Plus tard », as the server last sent them,
 * and the hook through which the class screen hears the server's answer to its choice. Emptied when leaving a world.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientClasses
{
    private static boolean connu;
    private static ClasseRpg recue;
    private static boolean plusTard;
    private static boolean tardCompris;
    private static boolean ouverteVue;
    private static Consumer<ClasseReponsePayload> ecoute;

    private ClientClasses()
    {
    }

    /** Class whose outfit this player received, null if none yet. */
    public static ClasseRpg recue()
    {
        return recue;
    }

    /** True once the player chose « Plus tard » (and has not received an outfit since). */
    public static boolean plusTard()
    {
        return plusTard;
    }

    /** « Compris » on the tree's « Plus tard » bubble, kept by the server. */
    public static boolean tardCompris()
    {
        return tardCompris;
    }

    /** « Ta voie est ouverte » already seen, kept by the server. */
    public static boolean ouverteVue()
    {
        return ouverteVue;
    }

    /** A tree bubble dismissed for good ({@link ClasseGuideVuPayload} constants): known at once here, kept by the server. */
    public static void guideVu(final int quoi)
    {
        if (quoi == ClasseGuideVuPayload.TARD_COMPRIS ? tardCompris : ouverteVue)
        {
            return;
        }
        if (quoi == ClasseGuideVuPayload.TARD_COMPRIS)
        {
            tardCompris = true;
        }
        else
        {
            ouverteVue = true;
        }
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new ClasseGuideVuPayload(quoi));
        }
    }

    /**
     * True when the player already went through the gallery (outfit received, or « Plus tard »): K then opens the tree.
     * False also before the server's state arrived.
     */
    public static boolean vu()
    {
        return recue != null || plusTard;
    }

    /** True once the server sent the state for this world. */
    public static boolean connu()
    {
        return connu;
    }

    /** The class screen's listener for the answer to its choice; one at a time, null to stop listening. */
    public static void surReponse(final Consumer<ClasseReponsePayload> listener)
    {
        ecoute = listener;
    }

    /** From the network thread's handler ({@code Net.toClient}), on the client thread. */
    public static void recevoir(final ClasseEtatPayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            connu = true;
            recue = ClasseRpg.parId(payload.recue());
            plusTard = payload.plusTard();
            tardCompris = payload.tardCompris();
            ouverteVue = payload.ouverteVue();
        });
    }

    public static void recevoir(final ClasseReponsePayload payload)
    {
        Minecraft.getInstance().execute(() -> {
            final Consumer<ClasseReponsePayload> listener = ecoute;
            if (listener != null)
            {
                listener.accept(payload);
            }
        });
    }

    /** For UiShot and tests: set the state by hand. */
    public static void forcer(final ClasseRpg classe, final boolean tard)
    {
        connu = true;
        recue = classe;
        plusTard = tard;
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        connu = false;
        recue = null;
        plusTard = false;
        tardCompris = false;
        ouverteVue = false;
        ecoute = null;
    }
}
