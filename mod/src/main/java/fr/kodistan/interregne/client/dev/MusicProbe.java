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
 * <p>
 * With {@code parcours=domaine} in that file, another run: the limits between the city, its domain and the wide world, then
 * everything that interrupts music (see {@link #domaine}). {@code etape=rechargement} plays its last case alone, from the city.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class MusicProbe
{
    private enum Phase { IDLE, SETTLE, WALK_IN, HOLD_IN, WALK_OUT, HOLD_OUT, TO_STAND, GAME, AFTER_GAME, DOMAINE, ZONES, DONE }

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
    public static final float SILENT = 1.0E-4F;
    /** A walk: 4.3 blocks a second. */
    private static final double STEP = 4.3 / 20;
    /** Height of the glide above the fountain's level: over the bridge's deck. */
    private static final double PATH_Y = 6;
    private static double pathZ;
    private static double musicSlider = -1;
    private static boolean parcoursDomaine;
    private static boolean parcoursZones;
    private static int echecsZones;
    private static int etape;
    private static int etapeTicks;
    private static final int RECHARGEMENT = 24;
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
                if (requested)
                {
                    ArrierePlan.sonderLaMusique();
                    try
                    {
                        final String demande = Files.readString(dir().resolve("request.properties"));
                        parcoursDomaine = demande.contains("parcours=domaine");
                        parcoursZones = demande.contains("parcours=zones");
                        etape = demande.contains("etape=rechargement") ? RECHARGEMENT - 1 : 0;
                    }
                    catch (final IOException e)
                    {
                        InterregneMod.LOGGER.warn("[musicprobe] request", e);
                    }
                }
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
                    next(parcoursZones ? Phase.ZONES : parcoursDomaine ? Phase.DOMAINE : Phase.WALK_IN);
                }
            }
            case ZONES ->
            {
                if (zones(mc))
                {
                    finish(mc, echecsZones == 0 ? "fini : toutes les zones jouent le bon morceau" : "ÉCHEC : " + echecsZones + " zone(s) sans le bon morceau");
                    return;
                }
            }
            case DOMAINE ->
            {
                if (domaine(mc, relZ))
                {
                    finish(mc, "fini");
                    return;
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
          parcoursDomaine ? ClientMusic.zoneImperiale() : ClientMusic.probeInCity() ? "dedans" : "dehors", ClientMusic.probeOwner()));
        if (parcoursDomaine)
        {
            line.append(String.format(Locale.ROOT, "\t%d\t%.4f\t%.2f\t%s", etape, ClientMusic.probeVanilla(),
              mc.options.getSoundSourceVolume(SoundSource.MUSIC), mc.isPaused() ? "pause" : "jeu"));
        }
        for (final String t : ClientMusic.probeTracks())
        {
            line.append('\t').append(t);
        }
        TRACE.add(line.toString());
    }

        private static final int ZONE_TICKS = 300;

    /**
     * City, the stair up to its last flight (still the city), its top terrace, the platform, then the three dungeons one after
     * the other and out of them again: each time the source and the track the music plays are written down, and compared to
     * what the zone must play. Positions are the real ones (the palace's polygon is the plan's, set in the zone as the
     * generation sets it); the dungeons are told by the client's own entry point, as the server's payload does.
     *
     * @return true once over
     */
    private static boolean zones(final Minecraft mc)
    {
        etapeTicks++;
        final Object[][] visites = {
          {"cité, devant l'escalier", fr.kodistan.interregne.music.MusicSource.CITY, "music.cite."},
          {"escalier, palier A sous la dernière volée (z -105)", fr.kodistan.interregne.music.MusicSource.CITY, "music.cite."},
          {"haut des marches, terrasse (z -125)", fr.kodistan.interregne.music.MusicSource.PALAIS, "music.palais.daggerfall_palace"},
          {"plateforme du palais (z -200)", fr.kodistan.interregne.music.MusicSource.PALAIS, "music.palais.daggerfall_palace"},
          {"donjon 1", fr.kodistan.interregne.music.MusicSource.DONJON_1, "music.donjon_1.deku_tree"},
          {"donjon 2", fr.kodistan.interregne.music.MusicSource.DONJON_2, "music.donjon_2.great_bay_temple"},
          {"donjon 3", fr.kodistan.interregne.music.MusicSource.DONJON_3, "music.donjon_3.city_in_the_sky"},
          {"sortie des donjons, retour sur la plateforme", fr.kodistan.interregne.music.MusicSource.PALAIS, "music.palais.daggerfall_palace"},
          {"palais à nouveau quitté vers la cité (z -40)", fr.kodistan.interregne.music.MusicSource.CITY, "music.cite."},
        };
        if (etape >= visites.length)
        {
            return true;
        }
        if (etapeTicks == 1)
        {
            switch (etape)
            {
                case 0 ->
                {
                    final CityZone old = ClientMusic.probeZone();
                    ClientMusic.setCityZone(fr.kodistan.interregne.cite.CiteGenerator.musicZone(CitePlan.load(), old.dimension(), (int) Math.round(fountainX), (int) Math.round(fountainZ)));
                    saute(mc, 100);
                }
                case 1 -> saute(mc, -105);
                case 2 -> saute(mc, -125);
                case 3 -> saute(mc, -200);
                case 4 -> ClientMusic.setDungeon(1);
                case 5 -> ClientMusic.setDungeon(2);
                case 6 -> ClientMusic.setDungeon(3);
                case 7 -> ClientMusic.setDungeon(0);
                default -> saute(mc, -40);
            }
        }
        if (etapeTicks < ZONE_TICKS)
        {
            return false;
        }
        final var attendu = (fr.kodistan.interregne.music.MusicSource) visites[etape][1];
        final String piste = (String) visites[etape][2];
        final List<String> pistes = ClientMusic.probeTracks();
        final String premiere = pistes.isEmpty() ? "aucune" : pistes.get(0);
        final String[] colonnes = premiere.split("\t");
        final boolean joue = colonnes.length >= 6 && colonnes[0].contains(piste) && colonnes[5].equals("joue") && Double.parseDouble(colonnes[1]) > 0.9;
        final boolean bon = ClientMusic.probeOwner() == attendu && joue;
        if (!bon)
        {
            echecsZones++;
        }
        TRACE.add("# RÉSULTAT " + (bon ? "OK" : "ÉCHEC") + " : " + visites[etape][0] + " : attendu " + attendu + " / " + piste + ", obtenu "
                  + ClientMusic.probeOwner() + " / " + premiere.replace('\t', ' ') + " ; palais " + ClientMusic.dansLePalais() + ", donjon " + ClientMusic.donjon());
        etape++;
        etapeTicks = 0;
        return false;
    }

    /** A horse at full gallop: 14 blocks a second. */
    private static final double GALOP = 14.0 / 20;

    /**
     * City → domain → city → domain → along the domain's limit → wide world → domain, then a teleport, a death, the Nether, a
     * pause, the Music slider at zero, a resource reload, each time with the time to hear the theme come back.
     *
     * @return true once over
     */
    private static boolean domaine(final Minecraft mc, final double relZ)
    {
        final CityZone zone = ClientMusic.probeZone();
        final double bord = zone == null ? 0 : zone.distance(fountainX + 0.5, pathZ);
        etapeTicks++;
        final boolean suite = switch (etape)
        {
            case 0 -> etapeTicks > 160;
            case 1 -> va(mc, GALOP, pathZ - fountainZ > 330);
            case 2 -> etapeTicks > 160;
            case 3 -> va(mc, -GALOP, pathZ - fountainZ < 255);
            // back out in the middle of the crossfade
            case 4 -> etapeTicks > 30;
            case 5 -> va(mc, GALOP, pathZ - fountainZ > 330);
            case 6 -> etapeTicks > 160;
            case 7 -> va(mc, GALOP, bord > 295);
            // eight times across the limit, without going far enough
            case 8 -> va(mc, etapeTicks / 30 % 2 == 0 ? GALOP : -GALOP, etapeTicks >= 480);
            case 9 -> va(mc, GALOP, bord > 350);
            // Minecraft's music is allowed back after 10 s; one of its tracks is started to see it leave
            case 10 ->
            {
                if (etapeTicks == 260)
                {
                    mc.getMusicManager().startPlaying(net.minecraft.sounds.Musics.GAME);
                }
                yield etapeTicks > 330;
            }
            case 11 -> va(mc, -GALOP, bord < 200);
            case 12 -> etapeTicks > 200;
            case 13 -> fait(() -> saute(mc, 0), 200);
            case 14 -> fait(() -> saute(mc, 400), 160);
            case 15 -> fait(() -> server(mc, sp ->
            {
                sp.setGameMode(GameType.SURVIVAL);
                sp.kill();
            }), 40);
            case 16 -> fait(() ->
            {
                if (mc.player != null)
                {
                    mc.player.respawn();
                }
                mc.setScreen(null);
            }, 60);
            case 17 -> fait(() -> saute(mc, 400), 200);
            case 18 -> fait(() -> server(mc, sp -> sp.teleportTo(sp.server.getLevel(net.minecraft.world.level.Level.NETHER), 0, 100, 0, 0F, 0F)), 200);
            case 19 -> fait(() -> server(mc, sp -> sp.teleportTo(sp.server.overworld(), fountainX + 0.5, fountainY + PATH_Y, fountainZ + 400, 0F, 0F)), 260);
            case 20 -> fait(() -> mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)), 80);
            case 21 -> fait(() -> mc.setScreen(null), 100);
            case 22 -> fait(() -> mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0), 100);
            case 23 -> fait(() -> mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0), 200);
            case 24 -> fait(mc::reloadResourcePacks, 600);
            default -> etapeTicks > 900;
        };
        if (suite)
        {
            etape++;
            etapeTicks = 0;
            TRACE.add("# étape " + etape);
        }
        return etape > 25;
    }

    private static boolean va(final Minecraft mc, final double pas, final boolean arrive)
    {
        glide(mc, pas);
        return arrive;
    }

    private static boolean fait(final Runnable action, final int puisAttendre)
    {
        if (etapeTicks == 1)
        {
            action.run();
        }
        return etapeTicks > puisAttendre;
    }

    /** Teleports the player to this distance south of the fountain. */
    private static void saute(final Minecraft mc, final double z)
    {
        pathZ = fountainZ + z;
        server(mc, sp ->
        {
            sp.setGameMode(GameType.SPECTATOR);
            sp.teleportTo(sp.server.overworld(), fountainX + 0.5, fountainY + PATH_Y, fountainZ + z, 0F, 0F);
        });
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
        TRACE.add("# tick\tphase\tx\ty\tz (depuis la fontaine)\tzone\tsource\t[piste\tniveau\tvolume\tposition\tsens\tmoteur]...");
        mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, SILENT);
        final MinecraftServer server = mc.getSingleplayerServer();
        final LocalPlayer player = mc.player;
        if (server == null || player == null)
        {
            finish(mc, "ERREUR : il faut un monde solo");
            return;
        }
        final double x = fountainX + 0.5;
        final double z = parcoursDomaine ? fountainZ + 230 : fountainZ + bridgeOut + 6;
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
