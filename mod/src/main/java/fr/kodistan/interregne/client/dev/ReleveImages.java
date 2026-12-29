package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Ce qu'un joueur voit saccader : avec la variable d'environnement {@code INTERREGNE_IMAGES}, un client de test écrit dans
 * {@code images.csv}, chaque seconde, son nombre d'images et la plus longue. L'heure est celle de {@code ReleveTicks}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ReleveImages
{
    private static final boolean ACTIF = System.getenv("INTERREGNE_IMAGES") != null;

    @Nullable
    private static PrintWriter sortie;
    private static long derniere;
    private static long seconde;
    private static int images;
    private static long pire;

    private ReleveImages()
    {
    }

    @SubscribeEvent
    public static void onImage(final RenderFrameEvent.Post event) throws IOException
    {
        if (!ACTIF || Minecraft.getInstance().level == null)
        {
            return;
        }
        final long maintenant = System.nanoTime();
        if (sortie == null)
        {
            sortie = new PrintWriter(Files.newBufferedWriter(Minecraft.getInstance().gameDirectory.toPath().resolve("images.csv"), StandardCharsets.UTF_8));
            sortie.println("heure;images;pire");
            derniere = maintenant;
            seconde = maintenant;
        }
        images++;
        pire = Math.max(pire, maintenant - derniere);
        derniere = maintenant;
        if (maintenant - seconde >= 1_000_000_000L)
        {
            sortie.printf(Locale.ROOT, "%d;%d;%.1f%n", System.currentTimeMillis(), images, pire / 1e6);
            sortie.flush();
            seconde = maintenant;
            images = 0;
            pire = 0;
        }
    }
}
