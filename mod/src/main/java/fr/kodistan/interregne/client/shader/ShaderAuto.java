package fr.kodistan.interregne.client.shader;

import com.mojang.blaze3d.platform.GlUtil;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Picks Solas's settings for the player's graphics card, once, at the first title screen: the pack installs the
 * Kodistan settings (tier HAUT), which a small laptop cannot hold. The settings file is only replaced while it is still
 * the pack's or the one written here last time ({@link ShaderTier#ours}); a choice made in the shader menu is never
 * overwritten, and the shader is turned off at most once, on cards too weak for any profile.
 * <p>
 * In the dev client it does nothing unless a card is simulated ({@code INTERREGNE_SHADER_GPU}, system property
 * {@code interregne.shaderGpu}), so test runs keep the settings syncEnv installed.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ShaderAuto
{
    private static final String PACK_PREFIX = "Solas Shader";
    private static final String MEMO = "interregne-shader.properties";

    private static boolean done;

    private ShaderAuto()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (done)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null)
        {
            return;
        }
        done = true;
        final String simulated = System.getProperty("interregne.shaderGpu", "").trim();
        if (!FMLEnvironment.production && simulated.isEmpty())
        {
            return;
        }
        try
        {
            apply(mc, simulated.isEmpty() ? GlUtil.getRenderer() : simulated);
        }
        catch (final Exception e)
        {
            // Never in the way of the game: the pack's settings simply stay
            InterregneMod.LOGGER.warn("Shader profile not chosen automatically", e);
        }
    }

    private static void apply(final Minecraft mc, final String renderer) throws Exception
    {
        if (!Iris.present())
        {
            return;
        }
        final String pack = Iris.packName();
        if (pack == null || !pack.startsWith(PACK_PREFIX))
        {
            return;
        }
        final Path file = Iris.shaderpacks().resolve(pack + ".txt");
        final Path memoFile = mc.gameDirectory.toPath().resolve("config").resolve(MEMO);
        final Properties memo = new Properties();
        if (Files.exists(memoFile))
        {
            try (Reader reader = Files.newBufferedReader(memoFile, StandardCharsets.UTF_8))
            {
                memo.load(reader);
            }
        }
        final String current = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
        final String lastWritten = memo.containsKey("ecrit") ? memo.getProperty("ecrit").replace("|", "\n") : null;
        final ShaderTier.Tier tier = ShaderTier.forRenderer(renderer);
        InterregneMod.LOGGER.info("Shader profile: card '{}' -> {}", renderer, tier);
        if (!ShaderTier.ours(current, resource("haut"), lastWritten))
        {
            InterregneMod.LOGGER.info("Shader profile: settings changed by the player, left as they are");
            return;
        }

        boolean changed = false;
        if (tier == ShaderTier.Tier.AUCUN && !Boolean.parseBoolean(memo.getProperty("coupe", "false")) && Iris.shadersEnabled())
        {
            Iris.setShadersEnabled(false);
            memo.setProperty("coupe", "true");
            changed = true;
        }
        // A card too weak for any profile still gets the lightest one, in case the player turns the shader back on
        final String target = resource(tier == ShaderTier.Tier.HAUT ? "haut" : tier == ShaderTier.Tier.MOYEN ? "moyen" : "bas");
        if (!ShaderTier.normalize(target).equals(ShaderTier.normalize(current)))
        {
            Files.writeString(file, target, StandardCharsets.UTF_8);
            changed = true;
        }
        memo.setProperty("carte", renderer);
        memo.setProperty("profil", tier.name());
        memo.setProperty("ecrit", ShaderTier.normalize(target).replace("\n", "|"));
        Files.createDirectories(memoFile.getParent());
        try (Writer writer = Files.newBufferedWriter(memoFile, StandardCharsets.UTF_8))
        {
            memo.store(writer, "Profil du shader choisi par Interregne selon la carte graphique (supprimer ce fichier pour refaire le choix)");
        }
        if (!changed)
        {
            return;
        }
        // Also when the shader was just turned off: Iris only drops its pipeline on a reload
        Iris.reload();
        SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
          Component.translatable("interregne.shader.auto.title"),
          Component.translatable("interregne.shader.auto." + tier.name().toLowerCase(java.util.Locale.ROOT)));
    }

    private static String resource(final String name) throws IOException
    {
        try (InputStream in = ShaderAuto.class.getResourceAsStream("/assets/interregne/shader/solas/" + name + ".txt"))
        {
            if (in == null)
            {
                throw new IOException("missing shader settings " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Iris comes with the launcher pack, not with the build classpath: reached by reflection. */
    private static final class Iris
    {
        static boolean present()
        {
            try
            {
                Class.forName("net.irisshaders.iris.Iris");
                return true;
            }
            catch (final ClassNotFoundException e)
            {
                return false;
            }
        }

        private static Object config() throws ReflectiveOperationException
        {
            return Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
        }

        @SuppressWarnings("unchecked")
        static String packName() throws ReflectiveOperationException
        {
            final Object config = config();
            return ((java.util.Optional<String>) config.getClass().getMethod("getShaderPackName").invoke(config)).orElse(null);
        }

        static Path shaderpacks() throws ReflectiveOperationException
        {
            return (Path) Class.forName("net.irisshaders.iris.Iris").getMethod("getShaderpacksDirectory").invoke(null);
        }

        static boolean shadersEnabled() throws ReflectiveOperationException
        {
            final Object config = config();
            return (boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
        }

        static void setShadersEnabled(final boolean on) throws ReflectiveOperationException
        {
            final Object config = config();
            config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, on);
            config.getClass().getMethod("save").invoke(config);
        }

        static void reload() throws ReflectiveOperationException
        {
            Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
        }
    }
}
