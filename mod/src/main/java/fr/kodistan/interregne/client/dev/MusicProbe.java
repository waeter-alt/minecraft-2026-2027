package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.music.CityZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dev-only: walks the player across the south gate's bridge into the imperial city and back out, and writes, tick after
 * tick, where the player is, whether the music counts them inside, and the volume of every zone track
 * ({@code musicprobe/trace.tsv}). It proves the theme starts three quarters across the bridge with a fade in, and stops
 * with a fade out on the way out. Then it plays a whole game at the shooting stand, paid like a player would, from inside
 * the city: the theme must fade away before the game's track is heard, and come back with a fade in after the game. The listener's gain stays at -80 dB the whole time (not in the options: the tracks still
 * play, at their own volume, for nobody), so a hidden test client is silent too.
 * <p>
 * Start: open a world with a city zone (UiShot {@code world=Cite_test_80}, {@code screen=none}), then drop an empty
 * {@code musicprobe/request.properties} in the client's game directory. Done: {@code musicprobe/done.txt}; the client quits.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class MusicProbe
{
    private enum Phase { IDLE, SETTLE, WALK_IN, HOLD_IN, WALK_OUT, HOLD_OUT, TO_STAND, GAME, AFTER_GAME, DONE }

    private static final int SETTLE_TICKS = 80;
    private static final int HOLD_TICKS   = 120;
    /** Two blocks in front of the shooting stand's master, from the fountain (Cite_test_80: fountain at Y -42, master's floor at -27). */
    private static final double STAND_X = 50.5;
    private static final double STAND_Y = 15;
    private static final double STAND_Z = 69.5;
    /** The whole game (its track lasts 1 252 ticks), then the theme's return. */
    private static final int GAME_TICKS  = 1400;
    private static final int AFTER_TICKS = 200;

    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static boolean requested;
    private static int phaseTicks;
    private static double fountainX;
    private static double fountainZ;
    private static double fountainY = -42;
    private static double bridgeOut;
    /**
     * The listener's gain for the whole run: -80 dB, nothing anyone hears. Not zero, which makes the engine skip every new
     * sound ("master volume was zero"), so nothing would play at all.
     */
    private static final float SILENT = 1.0E-4F;
    /** A walk: 4.3 blocks a second. */
    private static final double STEP = 4.3 / 20;
    /** Height of the glide above the fountain's level: over the bridge's deck. */
    private static final double PATH_Y = 6;
    private static double pathZ;
    private static double musicSlider = -1;
    private static GameType gameMode = GameType.CREATIVE;
    private static final List<String> TRACE = java.util.Collections.synchronizedList(new ArrayList<>());

    private MusicProbe()
    {
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("musicprobe");
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (FMLEnvironment.production)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (phase == Phase.IDLE)
        {
            if (!requested)
            {
                requested = Files.exists(dir().resolve("request.properties"));
            }
            if (requested)
            {
                // Silent from the title screen on, before the world is even open
                mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, SILENT);
                if (ticks % 20 == 0 && mc.player != null && ClientMusic.probeZone() != null)
                {
                    start(mc);
                }
            }
            return;
        }
        // Silent for whoever sits at the PC: the listener's gain, not the options (nothing written to options.txt)
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, SILENT);
        final LocalPlayer player = mc.player;
        if (player == null)
        {
            finish(mc, "joueur perdu");
            return;
        }
        phaseTicks++;
        final double relZ = player.getZ() - fountainZ;
        switch (phase)
        {
            case SETTLE ->
            {
                if (phaseTicks >= SETTLE_TICKS)
                {
                    next(Phase.WALK_IN);
                }
            }
            case WALK_IN ->
            {
                glide(mc, -STEP);
                if (relZ < 190 || phaseTicks > 1200)
                {
                    next(Phase.HOLD_IN);
                }
            }
            case HOLD_IN ->
            {
                if (phaseTicks >= HOLD_TICKS)
                {
                    next(Phase.WALK_OUT);
                }
            }
            case WALK_OUT ->
            {
                glide(mc, STEP);
                if (relZ > bridgeOut - 8 || phaseTicks > 1200)
                {
                    next(Phase.HOLD_OUT);
                }
            }
            case HOLD_OUT ->
            {
                if (phaseTicks >= HOLD_TICKS)
                {
                    server(mc, sp -> {
                        sp.setGameMode(gameMode);
                        sp.teleportTo(sp.serverLevel(), fountainX + STAND_X, fountainY + STAND_Y, fountainZ + STAND_Z, 0F, 0F);
                    });
                    next(Phase.TO_STAND);
                }
            }
            case TO_STAND ->
            {
                // Long enough for the theme to be back at full volume before the game
                if (phaseTicks >= 200)
                {
                    server(mc, sp -> {
                        final var cmds = sp.server.getCommands();
                        final var src = sp.createCommandSourceStack().withPermission(4).withSuppressedOutput();
                        cmds.performPrefixedCommand(src, "clear @s");
                        cmds.performPrefixedCommand(src, "couronnes frapper @s 500");
                        final ArcheryGame.Start start = ArcheryGame.start(sp);
                        TRACE.add("# partie au stand de tir : " + (start.ok() ? "lancée" : "REFUSÉE") + " " + start.notice());
                    });
                    next(Phase.GAME);
                }
            }
            case GAME ->
            {
                if (phaseTicks >= GAME_TICKS)
                {
                    next(Phase.AFTER_GAME);
                }
            }
            case AFTER_GAME ->
            {
                if (phaseTicks >= AFTER_TICKS)
                {
                    finish(mc, "fini");
                    return;
                }
            }
            default ->
            {
                return;
            }
        }
        final StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%d\t%s\t%.2f\t%.2f\t%.2f\t%s\t%s", ticks, phase, player.getX() - fountainX, player.getY(), relZ,
          ClientMusic.probeInCity() ? "dedans" : "dehors", ClientMusic.probeOwner()));
        for (final String t : ClientMusic.probeTracks())
        {
            line.append('\t').append(t);
        }
        TRACE.add(line.toString());
    }

    private static void start(final Minecraft mc)
    {
        try
        {
            Files.delete(dir().resolve("request.properties"));
            Files.deleteIfExists(dir().resolve("done.txt"));
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[musicprobe] request", e);
        }
        final CitePlan plan = CitePlan.load();
        final CityZone zone = ClientMusic.probeZone();
        if (zone == null || zone.walls().isEmpty())
        {
            finish(mc, "ERREUR : la zone de la cité n'a pas d'enceinte (monde généré avant le 2026-12-12 ?)");
            return;
        }
        fountainX = zone.walls().get(0).x() - plan.hexagon[0][0];
        fountainZ = zone.walls().get(0).z() - plan.hexagon[0][1];
        final CitePlan.Element bridge = plan.element("pont_de_la_porte");
        bridgeOut = bridge == null ? 330 : bridge.shape().bounds()[3];
        TRACE.clear();
        TRACE.add("# fontaine " + fountainX + " " + fountainZ + ", bout du pont côté campagne z " + bridgeOut + ", curseur Musique "
                  + mc.options.getSoundSourceVolume(SoundSource.MUSIC) + ", fondu entrée/sortie " + fr.kodistan.interregne.music.Fade.IN_TICKS + "/"
                  + fr.kodistan.interregne.music.Fade.OUT_TICKS + " ticks");
        TRACE.add("# tick\tphase\tx\ty\tz (depuis la fontaine)\tzone\tsource\t[piste\tniveau\tvolume\tsens\tmoteur]...");
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, SILENT);
        final MinecraftServer server = mc.getSingleplayerServer();
        final LocalPlayer player = mc.player;
        if (server == null || player == null)
        {
            finish(mc, "ERREUR : il faut un monde solo");
            return;
        }
        final double x = fountainX + 0.5;
        final double z = fountainZ + bridgeOut + 6;
        pathZ = z;
        musicSlider = mc.options.getSoundSourceVolume(SoundSource.MUSIC);
        // The engine skips every track with the Music slider at zero: at full for the probe, put back at the end (the master
        // volume, at zero, keeps it silent)
        mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0);
        server(mc, sp -> {
            gameMode = sp.gameMode.getGameModeForPlayer();
            // Through the bridge's chains and the bank's kerb at the speed of a walk: the zone only looks at x and z
            sp.setGameMode(GameType.SPECTATOR);
            sp.teleportTo(sp.serverLevel(), x, fountainY + PATH_Y, z, 180F, 0F);
        });
        next(Phase.SETTLE);
        InterregneMod.LOGGER.info("[musicprobe] départ : {} {} (fontaine {} {})", x, z, fountainX, fountainZ);
    }

    /** Whether the mod's tracks reach the sound engine, or another mod cancels them on the way (logged once per track). */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onPlay(final net.neoforged.neoforge.client.event.sound.PlaySoundEvent event)
    {
        if (phase == Phase.IDLE || phase == Phase.DONE || event.getOriginalSound() == null)
        {
            return;
        }
        final net.minecraft.resources.ResourceLocation id = event.getOriginalSound().getLocation();
        if (id.getNamespace().equals(InterregneMod.MODID))
        {
            TRACE.add("# PlaySoundEvent " + id + " -> " + (event.getSound() == null ? "ANNULÉ par un mod" : event.getSound() == event.getOriginalSound() ? "inchangé" : "remplacé par " + event.getSound().getLocation())
                      + ", curseur Musique " + Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MUSIC)
                      + ", événement connu : " + (Minecraft.getInstance().getSoundManager().getSoundEvent(id) != null));
        }
    }

    /** Runs this on the integrated server's thread, with the player's server side. */
    private static void server(final Minecraft mc, final java.util.function.Consumer<ServerPlayer> action)
    {
        final MinecraftServer server = mc.getSingleplayerServer();
        final LocalPlayer player = mc.player;
        if (server == null || player == null)
        {
            return;
        }
        server.execute(() -> {
            final ServerPlayer sp = server.getPlayerList().getPlayer(player.getUUID());
            if (sp != null)
            {
                action.accept(sp);
            }
        });
    }

    private static void glide(final Minecraft mc, final double dz)
    {
        pathZ += dz;
        final double x = fountainX + 0.5;
        final double z = pathZ;
        server(mc, sp -> sp.teleportTo(sp.serverLevel(), x, fountainY + PATH_Y, z, dz < 0 ? 180F : 0F, 0F));
    }

    private static void next(final Phase p)
    {
        phase = p;
        phaseTicks = 0;
    }

    private static void finish(final Minecraft mc, final String why)
    {
        phase = Phase.DONE;
        if (musicSlider >= 0)
        {
            mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(musicSlider);
        }
        try
        {
            Files.createDirectories(dir());
            Files.write(dir().resolve("trace.tsv"), TRACE, StandardCharsets.UTF_8);
            Files.writeString(dir().resolve("done.txt"), why + "\n", StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[musicprobe] écriture", e);
        }
        InterregneMod.LOGGER.info("[musicprobe] {} ({} lignes)", why, TRACE.size());
        mc.stop();
    }
}
