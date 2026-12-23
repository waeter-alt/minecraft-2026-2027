package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ecurie.ExpositionClient;
import fr.kodistan.interregne.client.ecurie.ExpositionRendu;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.ecurie.EcurieData;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import fr.kodistan.interregne.ecurie.EcurieVille;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.Montures;
import icy.betterhorses.net.ModItems;
import icy.betterhorses.net.inventory.GearSlot;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Dev-only bench of the horses shown in the boxes of the Écurie (client/ecurie/ExpositionRendu): what they cost a frame,
 * and that they add no entity, plus the pictures that prove them, on the model of {@link ShaderBench}.
 * <p>
 * Drop {@code ecuriebench/request.properties} in the client's game directory (a world whose colony 1 belongs to the
 * client's player, a copy of SandboxV2 for instance):
 * <pre>
 * world=EcurieBench              (opened from the title screen when no world is loaded)
 * colonie=1                      (the town the Écurie is built in: /playtest hutte &lt;colonie&gt; ecurie &lt;niveau&gt;)
 * niveau=5                       (its level, so its places: 3, 4, 5, 6, 8)
 * chevaux=belge:4,frison:4       (/interregne ecurie donner, breed by breed, as far as the places go)
 * equiper=true                   (the rank 0 horse wears horseshoes and the stabilizer: every gear slot is drawn)
 * frames=600                     (frames measured per window)
 * repeat=4                       (windows with, then without, the horses, this many times over: drift is read from it)
 * visite=false                   (true: built level after level from 1, every level shot outside and in, see below)
 * charrette=                     (charrette or chariot: the rank 0 horse leaves hitched to it, given for free, through the
 *                                 same Montures.partir as the window's button; attele-cote.png, attele-trois-quarts.png)
 * quit=true                      (close the game once done)
 * </pre>
 * With {@code visite=true} the Écurie goes up one level at a time and, at each, the camera takes the pictures of the
 * finished-hut check ({@code n<niveau>-<vue>.png}): front, back (outside, behind the back wall, a little to the east), back three-quarters, front
 * gable and its sign, aisle, the rank 0 box, loft (level 2+, on the east and west lofts), tack room, forge
 * (level 3+), cupola (level 5). The spots are written in the generator's plan coordinates ({@code gen_ecurie_blueprints.py})
 * and placed through the boxes the server sends (ranks 0, 1 and 2 give the hut's origin, axes and floor), so a hut turned or
 * mirrored is shot the same. At level 1 a second plan is previewed beside it, build tool in hand, for MineColonies' ghost of
 * the Écurie at its maximum level ({@code voisins.png}). The measure then stands where every horse in its box is in view
 * ({@code ensemble.png}), and the report compares the gap with the spread between windows of the same kind.
 * <p>
 * Steps: the Écurie is built for real to its level, the horses given, then the camera stands in the aisle in front of
 * the rank 0 box ({@code box-cheval.png}, closer {@code box-cheval-proche.png}, crosshair on the horse: its name shows) and
 * from above its back, inside the box ({@code box-dessus.png});
 * frames are measured with the horses drawn and not ({@link ExpositionRendu#actif}), alternated; then the rank 0 horse
 * leaves its box for real ({@code Montures.partir}) and the same box is shot empty ({@code box-vide.png}) once the
 * server's exhibition shows it gone ({@code box-vide-proche.png} too). For each window: {@code cpu_ms}, the CPU time of a frame from
 * {@link RenderFrameEvent.Pre} to {@link RenderFrameEvent.Post} (the background mode's frame cap is outside it),
 * {@code gpu_ms} from OpenGL timer queries, the level's entity count, the horses drawn, and the horse entities and
 * negative ids among the level's entities (the drawn ones must never be there: 0 horses while all are in their boxes). Results in
 * {@code ecuriebench/out/results.csv}, pictures in {@code ecuriebench/out/}, the report in {@code ecuriebench/done.txt},
 * and one line in the log: {@code [EcurieBench] entites avec=… sans=… | cpu_ms avec=… sans=… ecart=…}.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class EcurieBench
{
    private static final int LOAD_TIMEOUT_TICKS  = 20 * 180;
    private static final int BUILD_TIMEOUT_TICKS = 20 * 360;
    private static final int WAIT_TIMEOUT_TICKS  = 20 * 30;
    private static final int SETTLE_TICKS        = 100;
    private static final int WARMUP_FRAMES       = 20;
    private static final int RING                = 16;
    /** How far in front of its box the camera stands, and at what height above the horse's feet. */
    private static final double DEVANT = 4;
    private static final double HAUT   = 2.3;

    private enum Phase
    {
        IDLE, LOADING, BUILD, DONNER, EXPO, POSE, SETTLE, SUIVANT, VOISINS_FIN, ENSEMBLE, MEASURE, SORTIE, VIDE, DONE
    }

    private static Phase   phase = Phase.IDLE;
    private static int     ticks;
    private static String  world;
    private static boolean worldAsked;
    private static boolean quit;
    private static boolean equiper;
    private static int     colonie;
    private static int     niveau;
    private static int     frames;
    private static int     repeat;
    private static String  chevaux;
    private static int     donnes;
    private static boolean visite;
    /** The cart the rank 0 horse leaves hitched to, AUCUNE for none. */
    private static fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette attelage = fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.AUCUNE;
    /** The level being built or shot, up to {@link #niveau}. */
    private static int     courant;
    private static boolean chevauxDonnes;
    private static boolean voisinsFaits;
    /** The measuring spot: candidates still to try, the best one so far and how many horses it drew. */
    private static final List<double[]> essais = new ArrayList<>();
    private static double[] meilleur;
    private static int      meilleurDessines;
    private static int      attendus;
    private static boolean savedTutorial;
    private static long    started;
    private static Vec3    dehors = Vec3.ZERO;
    /** The hitched horse once out, so that the camera follows it and its cart wherever they stand. */
    private static UUID    cheval;
    private static final List<String> report = new ArrayList<>();
    private static final List<String> csv    = new ArrayList<>();

    /** The camera spots still to go to, the current one and its picture, and what comes once they are done. */
    private static final List<Vue> file = new ArrayList<>();
    private static double[] pose;
    private static String   shot;
    private static int      attente = SETTLE_TICKS;
    private static Phase    apres;

    private static int     window;
    private static boolean measuring;
    private static int[]   startQueries;
    private static int[]   endQueries;
    private static final boolean[] pending = new boolean[RING];
    private static int     frameIndex;
    private static long    frameStartNanos;
    private static final List<Double> gpuMs = new ArrayList<>();
    private static final List<Double> cpuMs = new ArrayList<>();
    private static final List<double[]> avec = new ArrayList<>();
    private static final List<double[]> sans = new ArrayList<>();
    private static int     versionSortie;

    private EcurieBench()
    {
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("ecuriebench");
    }

    @SubscribeEvent
    public static void onFrameStart(final RenderFrameEvent.Pre event)
    {
        if (!measuring)
        {
            return;
        }
        if (startQueries == null)
        {
            startQueries = new int[RING];
            endQueries = new int[RING];
            GL15C.glGenQueries(startQueries);
            GL15C.glGenQueries(endQueries);
        }
        final int slot = frameIndex % RING;
        if (pending[slot])
        {
            final long begin = GL33C.glGetQueryObjecti64(startQueries[slot], GL15C.GL_QUERY_RESULT);
            final long end = GL33C.glGetQueryObjecti64(endQueries[slot], GL15C.GL_QUERY_RESULT);
            pending[slot] = false;
            if (frameIndex - RING >= WARMUP_FRAMES)
            {
                gpuMs.add((end - begin) / 1_000_000.0);
            }
        }
        frameStartNanos = System.nanoTime();
        GL33C.glQueryCounter(startQueries[slot], GL33C.GL_TIMESTAMP);
    }

    @SubscribeEvent
    public static void onFrameEnd(final RenderFrameEvent.Post event)
    {
        if (!measuring)
        {
            return;
        }
        final int slot = frameIndex % RING;
        GL33C.glQueryCounter(endQueries[slot], GL33C.GL_TIMESTAMP);
        if (frameStartNanos != 0 && frameIndex >= WARMUP_FRAMES)
        {
            cpuMs.add((System.nanoTime() - frameStartNanos) / 1_000_000.0);
        }
        frameStartNanos = 0;
        pending[slot] = true;
        frameIndex++;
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
        try
        {
            switch (phase)
            {
                case IDLE ->
                {
                    if (ticks % 20 == 0 && Files.exists(dir().resolve("request.properties")))
                    {
                        start();
                    }
                }
                case LOADING -> load(mc);
                case BUILD -> build(mc);
                case DONNER -> donner(mc);
                case EXPO -> expo(mc);
                case POSE -> poser(mc);
                case SETTLE -> settle(mc);
                case SUIVANT -> suivant(mc);
                case VOISINS_FIN -> voisinsFin(mc);
                case ENSEMBLE -> ensemble(mc);
                case MEASURE -> measure(mc);
                case SORTIE -> sortie(mc);
                case VIDE -> vide(mc);
                case DONE -> finish(mc);
            }
        }
        catch (final Exception e)
        {
            report.add("ERROR in " + phase + ": " + e);
            InterregneMod.LOGGER.error("EcurieBench failed", e);
            measuring = false;
            phase = Phase.DONE;
        }
    }

    private static void start() throws IOException
    {
        final Path request = dir().resolve("request.properties");
        final Properties props = new Properties();
        try (var reader = Files.newBufferedReader(request, StandardCharsets.UTF_8))
        {
            props.load(reader);
        }
        Files.delete(request);
        Files.deleteIfExists(dir().resolve("done.txt"));
        final Path out = dir().resolve("out");
        if (Files.exists(out))
        {
            try (Stream<Path> files = Files.list(out))
            {
                for (final Path f : files.toList())
                {
                    Files.deleteIfExists(f);
                }
            }
        }
        Files.createDirectories(out);
        world = props.getProperty("world", "EcurieBench").trim();
        colonie = Integer.parseInt(props.getProperty("colonie", "1").trim());
        niveau = Integer.parseInt(props.getProperty("niveau", "5").trim());
        chevaux = props.getProperty("chevaux", "belge:4,frison:4").trim();
        equiper = Boolean.parseBoolean(props.getProperty("equiper", "true").trim());
        frames = Integer.parseInt(props.getProperty("frames", "600").trim());
        repeat = Integer.parseInt(props.getProperty("repeat", "4").trim());
        visite = Boolean.parseBoolean(props.getProperty("visite", "false").trim());
        final String charrette = props.getProperty("charrette", "").trim().toLowerCase(Locale.ROOT);
        attelage = charrette.equals("chariot") ? fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.CHARIOT
          : charrette.equals("charrette") ? fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.CHARRETTE
          : fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.AUCUNE;
        courant = visite ? 1 : niveau;
        chevauxDonnes = false;
        voisinsFaits = false;
        quit = Boolean.parseBoolean(props.getProperty("quit", "true").trim());
        report.clear();
        csv.clear();
        csv.add("fenetre,exposition,cpu_ms,cpu_p95,gpu_ms,gpu_p95,images,entites,entites_rendu,chevaux_dessines,chevaux_entites,ids_negatifs");
        avec.clear();
        sans.clear();
        worldAsked = false;
        window = 0;
        started = System.currentTimeMillis();
        savedTutorial = ClientTutorial.suspended();
        ClientTutorial.setSuspended(true);
        ticks = 0;
        phase = Phase.LOADING;
        InterregneMod.LOGGER.info("[EcurieBench] requête lue : monde {}, niveau {}, chevaux {}", world, niveau, chevaux);
    }

    private static void load(final Minecraft mc)
    {
        if (ticks > LOAD_TIMEOUT_TICKS)
        {
            report.add("ERROR timed out opening the world");
            phase = Phase.DONE;
            return;
        }
        if (mc.level == null || mc.player == null)
        {
            if (!worldAsked && mc.getOverlay() == null && mc.screen instanceof TitleScreen)
            {
                worldAsked = true;
                mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
            }
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayer(mc.player.getUUID()) == null)
        {
            return;
        }
        mc.options.hideGui = true;
        mc.options.pauseOnLostFocus = false;
        mc.options.cloudStatus().set(CloudStatus.OFF);
        final UUID id = mc.player.getUUID();
        server.submit(() -> {
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            server.overworld().setWeatherParameters(100000, 0, false, false);
            server.overworld().setDayTime(6000);
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setGameMode(GameType.CREATIVE);
                dehors = player.position();
            }
            commande(server, id, "playtest hutte " + colonie + " ecurie " + courant);
        }).join();
        ticks = 0;
        phase = Phase.BUILD;
    }

    private static void commande(final IntegratedServer server, final UUID id, final String cmd)
    {
        final ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null)
        {
            report.add("/" + cmd);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), cmd);
        }
    }

    /** The Écurie is built by the building site, level after level: waited for on the server's side. */
    private static void build(final Minecraft mc)
    {
        if (ticks % 20 != 0)
        {
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        final int fait = server.submit(() -> Montures.niveauEcurie(server, id)).join();
        if (fait >= courant)
        {
            report.add("Écurie niveau " + fait + " en " + ticks / 20 + " s");
            ticks = 0;
            // Given again at each level: the command stops at the places of the level, the new boxes are filled now
            phase = Phase.DONNER;
        }
        else if (ticks > BUILD_TIMEOUT_TICKS)
        {
            report.add("ERROR the Écurie stays at level " + fait + " (" + courant + " wanted)");
            phase = Phase.DONE;
        }
        else if (ticks % 600 == 0)
        {
            // Refused while another building site of the command was still running: asked again, it builds on what stands
            server.submit(() -> commande(server, id, "playtest hutte " + colonie + " ecurie " + courant)).join();
        }
    }

    private static void donner(final Minecraft mc)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        final String nom = mc.player.getGameProfile().getName();
        server.submit(() -> {
            for (final String part : chevaux.split(","))
            {
                final String[] p = part.trim().split(":");
                if (!p[0].isEmpty())
                {
                    commande(server, id, "interregne ecurie donner " + nom + " " + p[0] + " " + (p.length > 1 ? p[1] : "1"));
                }
            }
            final EcurieData.Ecurie ecurie = EcurieData.get(server).trouver(id);
            donnes = ecurie == null ? 0 : ecurie.montures().size();
            if (equiper && !chevauxDonnes && ecurie != null && !ecurie.montures().isEmpty())
            {
                ferrer(ecurie.montures().get(0).apparence(), server);
                EcurieData.get(server).setDirty();
            }
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                EcurieVille.envoyer(player);
            }
        }).join();
        report.add(donnes + " chevaux au box");
        chevauxDonnes = true;
        ticks = 0;
        phase = Phase.EXPO;
    }

    /** Horseshoes and the stabilizer, as Better Horses keeps them: in their gear slots and in the flags the client reads. */
    private static void ferrer(final CompoundTag apparence, final IntegratedServer server)
    {
        final ListTag equipement = apparence.getList("equipement", Tag.TAG_COMPOUND);
        while (equipement.size() < GearSlot.values().length)
        {
            equipement.add(new CompoundTag());
        }
        equipement.set(GearSlot.HOOVES.ordinal(), new ItemStack(ModItems.HORSE_HOOVES).saveOptional(server.registryAccess()));
        equipement.set(GearSlot.STABILIZER.ordinal(), new ItemStack(ModItems.HORSE_STABILIZER).saveOptional(server.registryAccess()));
        apparence.put("equipement", equipement);
        apparence.putInt("equipement_drapeaux", apparence.getInt("equipement_drapeaux") | 1 << GearSlot.HOOVES.ordinal() | 1 << GearSlot.STABILIZER.ordinal());
    }

    private static int auBox(final EcurieExpositionPayload expo)
    {
        return (int) expo.boxes().stream().filter(b -> b.cheval().isPresent()).count();
    }

    private static void expo(final Minecraft mc)
    {
        final EcurieExpositionPayload expo = ExpositionClient.ecurie();
        if (expo != null && expo.niveau() >= courant && auBox(expo) >= Math.min(donnes, expo.boxes().size()) && expo.box(0) != null)
        {
            report.add("exposition reçue : niveau " + expo.niveau() + ", " + expo.boxes().size() + " box, " + auBox(expo) + " chevaux");
            final EcurieExpositionPayload.Box zero = expo.box(0);
            final List<Vue> vues = new ArrayList<>();
            final Repere repere = expo.box(2) == null ? null : Repere.de(expo);
            if (visite && repere != null)
            {
                vues.addAll(visite(repere, zero, courant));
            }
            if (courant < niveau)
            {
                suite(vues, Phase.SUIVANT);
                return;
            }
            vues.add(new Vue(devant(zero, DEVANT, HAUT), "box-cheval"));
            vues.add(new Vue(devant(zero, 2.8, 2.0), "box-cheval-proche"));
            vues.add(new Vue(dessus(zero), "box-dessus"));
            essais.clear();
            if (repere != null)
            {
                essais.addAll(ensembles(repere, expo));
            }
            essais.add(devant(zero, DEVANT, HAUT));
            meilleur = null;
            meilleurDessines = -1;
            attendus = auBox(expo);
            suite(vues, Phase.ENSEMBLE);
            return;
        }
        if (ticks > WAIT_TIMEOUT_TICKS)
        {
            report.add("ERROR no exhibition with the horses (" + (expo == null ? "none" : auBox(expo) + " horses, level " + expo.niveau()) + ")");
            phase = Phase.DONE;
        }
    }

    /** A camera spot {x, y, z, yaw, pitch}, the picture taken there once settled (null: none) and how long it settles. */
    private record Vue(double[] pose, String shot, int attente)
    {
        Vue(final double[] pose, final String shot)
        {
            this(pose, shot, SETTLE_TICKS);
        }
    }

    /**
     * The hut's own frame, read from the boxes the server placed: {@code ecurie_ancres.json} puts rank 0 at (-3.5, -5.5), rank 1
     * at (4.5, -5.5) and rank 2 at (-3.5, -1.5) in the generator's plan coordinates (x east, z from the front gable to the back),
     * where y 1 is the floor the horses stand on. Turned or mirrored, the hut keeps these, so a spot written in the plan lands
     * on the same wall in the world.
     */
    private record Repere(double ox, double oz, double rx, double rz, double bx, double bz, double sol)
    {
        static Repere de(final EcurieExpositionPayload expo)
        {
            final EcurieExpositionPayload.Box a = expo.box(0);
            final EcurieExpositionPayload.Box b = expo.box(1);
            final EcurieExpositionPayload.Box c = expo.box(2);
            final double rx = (b.x() - a.x()) / 8;
            final double rz = (b.z() - a.z()) / 8;
            final double bx = (c.x() - a.x()) / 4;
            final double bz = (c.z() - a.z()) / 4;
            return new Repere(a.x() + rx * 3.5 + bx * 5.5, a.z() + rz * 3.5 + bz * 5.5, rx, rz, bx, bz, a.y() - 0.0625);
        }

        Vec3 monde(final double x, final double y, final double z)
        {
            return new Vec3(ox + rx * x + bx * z, sol + y - 1, oz + rz * x + bz * z);
        }

        /** The camera at {@code oeil}, looking at {@code cible}, both in plan coordinates. */
        double[] vue(final double[] oeil, final double[] cible)
        {
            return regard(monde(oeil[0], oeil[1], oeil[2]), monde(cible[0], cible[1], cible[2]));
        }
    }

    private static double[] regard(final Vec3 oeil, final Vec3 cible)
    {
        final double dx = cible.x - oeil.x;
        final double dy = cible.y - oeil.y;
        final double dz = cible.z - oeil.z;
        final float yaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        final float pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        return new double[] {oeil.x, oeil.y, oeil.z, yaw, pitch};
    }

    private static Vue vue(final Repere repere, final String nom, final double[] oeil, final double[] cible)
    {
        return new Vue(repere.vue(oeil, cible), nom);
    }

    /**
     * The pictures of one level, from the plan ({@code gen_ecurie_blueprints.py}): barn x -7..7, z -8..4, forecourt to z -9,
     * back row z 10..15 from level 3, loft floor at y 5 from level 2, tack room x -6..6 z 1..3, forge x -2..2 in the back row.
     */
    private static List<Vue> visite(final Repere r, final EcurieExpositionPayload.Box zero, final int n)
    {
        final String p = "n" + n + "-";
        final double fond = n >= 3 ? 16 : 5;
        final List<Vue> vues = new ArrayList<>();
        vues.add(vue(r, p + "face", new double[] {0.5, 9, -23}, new double[] {0.5, 8.5, fond / 2 - 4}));
        // Not straight behind: the town hall of the test town stands there, a few blocks past the back wall
        vues.add(vue(r, p + "dos", new double[] {7, 11, fond + 10}, new double[] {0.5, 6, fond / 2 - 3}));
        vues.add(vue(r, p + "dos-trois-quarts", new double[] {21, 14, fond + 15}, new double[] {0.5, 6, fond / 2 - 3}));
        vues.add(vue(r, p + "pignon", new double[] {0.5, 6.5, -19}, new double[] {0.5, 9.5, -8}));
        // Close enough for the horseshoe to read: it hangs at y 8 on the front gable (SIGN_AT in the generator)
        vues.add(vue(r, p + "enseigne", new double[] {0.5, 8.2, -12.5}, new double[] {0.5, 8.5, -8.5}));
        vues.add(vue(r, p + "allee", new double[] {0.5, 2.6, -7.3}, new double[] {0.5, 2.0, 4}));
        vues.add(new Vue(devant(zero, DEVANT, HAUT), p + "box"));
        if (n >= 2)
        {
            vues.add(vue(r, p + "grenier", new double[] {4.0, 7.6, -7.2}, new double[] {4.0, 6.4, 3}));
            vues.add(vue(r, p + "grenier-ouest", new double[] {-4.0, 7.6, -7.2}, new double[] {-4.0, 6.4, 1}));
        }
        vues.add(vue(r, p + "sellerie", new double[] {-5.3, 2.6, 2.5}, new double[] {6, 1.8, 2.5}));
        if (n >= 3)
        {
            vues.add(vue(r, p + "forge", new double[] {0.5, 2.6, 6.0}, new double[] {0.5, 2.0, 13}));
        }
        if (n >= 5)
        {
            vues.add(vue(r, p + "lanternon", new double[] {0.5, 16, -17}, new double[] {0.5, 17, -2}));
        }
        return vues;
    }

    /**
     * Where to measure from: spots in front of the hut and over it, looking at the middle of the horses, nearest first; the
     * first that draws every horse in its box is kept (the renderer culls on the frustum only, walls do not hide a horse).
     */
    private static List<double[]> ensembles(final Repere r, final EcurieExpositionPayload expo)
    {
        double x = 0;
        double z = 0;
        double y = 0;
        int n = 0;
        for (final EcurieExpositionPayload.Box box : expo.boxes())
        {
            if (box.cheval().isPresent())
            {
                x += box.x();
                y += box.y();
                z += box.z();
                n++;
            }
        }
        final Vec3 milieu = n == 0 ? r.monde(0.5, 1, 3) : new Vec3(x / n, y / n + 1, z / n);
        final List<double[]> spots = new ArrayList<>();
        for (final double[] oeil : new double[][] {{0.5, 3.0, -12}, {0.5, 4.5, -16}, {0.5, 6, -20}, {0.5, 12, -26}, {0.5, 20, -12}})
        {
            spots.add(regard(r.monde(oeil[0], oeil[1], oeil[2]), milieu));
        }
        final Vec3 dessus = milieu.add(0, 28, 0);
        spots.add(new double[] {dessus.x, dessus.y, dessus.z, 0, 89.9});
        return spots;
    }

    /** Between two levels: MineColonies' ghost of the level 5 beside another plan once (level 1), then the next level. */
    private static void suivant(final Minecraft mc)
    {
        if (!voisinsFaits && courant < niveau)
        {
            voisinsFaits = true;
            final Vue v = voisins(mc);
            if (v != null)
            {
                suite(List.of(v), Phase.VOISINS_FIN);
                return;
            }
        }
        monter(mc);
    }

    private static void monter(final Minecraft mc)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        courant++;
        server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setGameMode(GameType.CREATIVE);
            }
            commande(server, id, "playtest hutte " + colonie + " ecurie " + courant);
        }).join();
        ticks = 0;
        phase = Phase.BUILD;
    }

    /**
     * The build tool in hand and a second plan (the Mine's first level, else the Écurie's own) previewed beside the hut, along
     * its east side: MineColonies then draws the hut at its maximum level ({@code NearBuildPreview}), the ghost to check.
     */
    private static Vue voisins(final Minecraft mc)
    {
        final EcurieExpositionPayload expo = ExpositionClient.ecurie();
        if (expo == null || expo.box(2) == null)
        {
            report.add("voisins : pas d'exposition");
            return null;
        }
        final IColonyView ville = IColonyManager.getInstance().getClosestColonyView(mc.level, expo.hutte());
        final IBuildingView ecurie = ville == null ? null : ville.getBuilding(expo.hutte());
        if (ecurie == null)
        {
            report.add("voisins : pas de vue du bâtiment en " + expo.hutte().toShortString());
            return null;
        }
        final String pack = ecurie.getStructurePack();
        final String chemin = ecurie.getStructurePath();
        Blueprint plan = null;
        String charge = null;
        for (final String essai : List.of(chemin.replaceAll("ecurie/ecurie\\d\\.blueprint$", "mine/mine1.blueprint"), chemin.replaceAll("\\d\\.blueprint$", "1.blueprint")))
        {
            try
            {
                final var future = StructurePacks.getBlueprintFuture(pack, essai, mc.level.registryAccess());
                plan = future == null ? null : future.get(30, TimeUnit.SECONDS);
            }
            catch (final Exception e)
            {
                plan = null;
            }
            if (plan != null)
            {
                charge = essai;
                break;
            }
        }
        if (plan == null)
        {
            report.add("voisins : aucun plan à prévisualiser (" + pack + " " + chemin + ")");
            return null;
        }
        final Repere r = Repere.de(expo);
        // Two blocks past the east edge of the hut's ground (x 11), the plan's near side on that line, centred on z 3
        final Vec3 bord = r.monde(14, 1, 3);
        final int sx = plan.getSizeX();
        final int sz = plan.getSizeZ();
        final double minX = Math.abs(r.rx()) > 0.5 ? (r.rx() > 0 ? bord.x : bord.x - sx + 1) : bord.x - sx / 2.0;
        final double minZ = Math.abs(r.rz()) > 0.5 ? (r.rz() > 0 ? bord.z : bord.z - sz + 1) : bord.z - sz / 2.0;
        final BlockPos offset = plan.getPrimaryBlockOffset();
        final BlockPos pos = new BlockPos(Mth.floor(minX) + offset.getX(), Mth.floor(r.sol()) - 1 + offset.getY(), Mth.floor(minZ) + offset.getZ());
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.ldtteam.structurize.items.ModItems.buildTool.get()));
            }
        }).join();
        final BlueprintPreviewData data = RenderingCache.getOrCreateBlueprintPreviewData("blueprint");
        data.setBlueprint(plan);
        data.setPos(pos);
        report.add("voisins : écurie niveau " + ecurie.getBuildingLevel() + "/" + ecurie.getBuildingMaxLevel() + ", plan " + charge + " ("
                     + sx + "x" + plan.getSizeY() + "x" + sz + ") prévisualisé en " + pos.toShortString() + ", outil de construction en main");
        return new Vue(r.vue(new double[] {30, 24, -26}, new double[] {6, 5, 4}), "voisins", 240);
    }

    private static void voisinsFin(final Minecraft mc)
    {
        final boolean enMain = mc.player.getMainHandItem().getItem() == com.ldtteam.structurize.items.ModItems.buildTool.get();
        report.add("voisins : outil de construction en main côté client à la capture : " + enMain);
        RenderingCache.removeBlueprint("blueprint");
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
        }).join();
        monter(mc);
    }

    /** Tries the measuring spots one by one; keeps the first that draws every horse, else the one that draws the most. */
    private static void ensemble(final Minecraft mc) throws IOException
    {
        if (ticks == 1)
        {
            if (essais.isEmpty())
            {
                report.add("ATTENTION aucun point de vue ne dessine les " + attendus + " chevaux : mesure là où " + meilleurDessines + " le sont");
                pose = meilleur;
            }
            else
            {
                pose = essais.remove(0);
            }
            teleporter(mc, pose);
            return;
        }
        if (ticks < 60)
        {
            return;
        }
        final int vus = ExpositionRendu.dessines();
        if (vus > meilleurDessines)
        {
            meilleur = pose;
            meilleurDessines = vus;
        }
        if (vus >= attendus || essais.isEmpty() && pose == meilleur)
        {
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
            {
                image.writeToFile(dir().resolve("out").resolve("ensemble.png"));
            }
            report.add(String.format(Locale.ROOT, "point de mesure (%.1f %.1f %.1f, cap %.0f, inclinaison %.0f) : %d cheval(aux) dessiné(s) sur %d au box",
              pose[0], pose[1], pose[2], pose[3], pose[4], vus, attendus));
            ticks = 0;
            phase = Phase.MEASURE;
            return;
        }
        ticks = 0;
    }

    /** In front of this box, {@code devant} blocks out in the aisle, looking at its horse's chest. */
    private static double[] devant(final EcurieExpositionPayload.Box box, final double devant, final double haut)
    {
        final double rad = box.lacet() * Mth.DEG_TO_RAD;
        final double x = box.x() - Math.sin(rad) * devant;
        final double z = box.z() + Math.cos(rad) * devant;
        final float pitch = (float) (Math.atan2(haut - 1.2, devant) * Mth.RAD_TO_DEG);
        return new double[] {x, box.y() + haut, z, Mth.wrapDegrees(box.lacet() + 180), pitch};
    }

    /** Inside the box, beside the horse and above its back, looking down on its flank: saddle, stabilizer, hooves. */
    private static double[] dessus(final EcurieExpositionPayload.Box box)
    {
        final double rad = box.lacet() * Mth.DEG_TO_RAD;
        final double x = box.x() - Math.sin(rad) * 0.3 + Math.cos(rad) * 1.2;
        final double z = box.z() + Math.cos(rad) * 0.3 + Math.sin(rad) * 1.2;
        final float yaw = (float) (Mth.atan2(-(box.x() - x), box.z() - z) * Mth.RAD_TO_DEG);
        return new double[] {x, box.y() + 3.0, z, yaw, 55};
    }

    private static void suite(final List<Vue> vues, final Phase ensuite)
    {
        file.clear();
        file.addAll(vues);
        apres = ensuite;
        prochaine();
    }

    private static void prochaine()
    {
        if (file.isEmpty())
        {
            ticks = 0;
            phase = apres;
            return;
        }
        final Vue vue = file.remove(0);
        pose = vue.pose();
        shot = vue.shot();
        attente = vue.attente();
        phase = Phase.POSE;
    }

    private static void poser(final Minecraft mc)
    {
        if (shot != null && shot.startsWith("attele-"))
        {
            final double[] suivie = vueAttelage(mc.getSingleplayerServer(), shot.equals("attele-cote"));
            if (suivie != null)
            {
                pose = suivie;
            }
        }
        teleporter(mc, pose);
        ticks = 0;
        phase = Phase.SETTLE;
    }

    /** The player's eyes on this spot; in the visit a spectator, so that a spot near a wall or a beam is never pushed aside. */
    private static void teleporter(final Minecraft mc, final double[] p)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        // The player's own eyes: a camera behind the shoulder would stand outside the aisle, the player in the picture
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.stopRiding();
                if (visite)
                {
                    player.setGameMode(GameType.SPECTATOR);
                }
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(server.overworld(), p[0], p[1] - player.getEyeHeight(), p[2], (float) p[3], (float) p[4]);
            }
        }).join();
    }

    private static void settle(final Minecraft mc) throws IOException
    {
        if (mc.screen != null)
        {
            mc.setScreen(null);
        }
        if (ticks < attente)
        {
            return;
        }
        if (shot != null)
        {
            // The crosshair is not drawn (hideGui) but still picks: the name of the horse it is on shows
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
            {
                image.writeToFile(dir().resolve("out").resolve(shot + ".png"));
            }
            report.add("capture " + shot + ".png : " + ExpositionRendu.dessines() + " cheval(aux) dessiné(s), " + ExpositionRendu.faux() + " faux chevaux");
            if (shot.startsWith("attele-"))
            {
                report.add("  " + cadre(mc.getSingleplayerServer(), pose));
            }
        }
        prochaine();
    }

    private static void ouvrir(final boolean expose)
    {
        ExpositionRendu.actif = expose;
        gpuMs.clear();
        cpuMs.clear();
        frameIndex = 0;
        Arrays.fill(pending, false);
        measuring = true;
        ticks = 0;
    }

    private static void measure(final Minecraft mc)
    {
        final boolean expose = window % 2 == 0;
        if (!measuring)
        {
            ouvrir(expose);
            return;
        }
        if (gpuMs.size() < frames && ticks < 20 * 60)
        {
            return;
        }
        measuring = false;
        final int entites = mc.level.getEntityCount();
        int rendu = 0;
        int chevaux = 0;
        int negatifs = 0;
        for (final Entity e : mc.level.entitiesForRendering())
        {
            rendu++;
            chevaux += e instanceof AbstractHorse ? 1 : 0;
            negatifs += e.getId() < 0 ? 1 : 0;
        }
        final double[] cpu = cpuMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final double[] gpu = gpuMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final double[] ligne = {moyenne(cpu), p95(cpu), moyenne(gpu), p95(gpu), cpu.length, entites, rendu, expose ? ExpositionRendu.dessines() : 0, chevaux, negatifs};
        (expose ? avec : sans).add(ligne);
        csv.add(String.format(Locale.ROOT, "%d,%s,%.3f,%.3f,%.3f,%.3f,%d,%d,%d,%d,%d,%d", window, expose ? "avec" : "sans", ligne[0], ligne[1], ligne[2], ligne[3], cpu.length,
          entites, rendu, (int) ligne[7], chevaux, negatifs));
        window++;
        if (window < 2 * repeat)
        {
            return;
        }
        ExpositionRendu.actif = true;
        final double cpuAvec = avec.stream().mapToDouble(l -> l[0]).average().orElse(0);
        final double cpuSans = sans.stream().mapToDouble(l -> l[0]).average().orElse(0);
        final double gpuAvec = avec.stream().mapToDouble(l -> l[2]).average().orElse(0);
        final double gpuSans = sans.stream().mapToDouble(l -> l[2]).average().orElse(0);
        final String bilan = String.format(Locale.ROOT, "[EcurieBench] entites avec=%s sans=%s | chevaux entites avec=%s sans=%s, ids negatifs avec=%s | chevaux dessines=%d | cpu_ms avec=%.3f sans=%.3f ecart=%+.3f | gpu_ms avec=%.3f sans=%.3f ecart=%+.3f",
          avec.stream().map(l -> String.valueOf((int) l[5])).toList(), sans.stream().map(l -> String.valueOf((int) l[5])).toList(),
          avec.stream().map(l -> String.valueOf((int) l[8])).toList(), sans.stream().map(l -> String.valueOf((int) l[8])).toList(),
          avec.stream().map(l -> String.valueOf((int) l[9])).toList(),
          avec.isEmpty() ? 0 : (int) avec.get(0)[7], cpuAvec, cpuSans, cpuAvec - cpuSans, gpuAvec, gpuSans, gpuAvec - gpuSans);
        InterregneMod.LOGGER.info(bilan);
        report.add(bilan);
        // Each window with the horses against the window without that follows it: the drift of the world (mobs leaving,
        // chunks settling) moves both alike. A gap is a cost only when every pair says the same; the spread between
        // windows of the same kind is written beside it
        report.add(String.format(Locale.ROOT, "[EcurieBench] %d images par fenêtre, %d paires | CPU : écarts par paire %s ms, bruit entre fenêtres de même sorte %.3f ms -> %s"
                                                + " | GPU : écarts par paire %s ms, bruit %.3f ms -> %s",
          frames, Math.min(avec.size(), sans.size()), paires(0), Math.max(ecart(avec, 0), ecart(sans, 0)), verdict(0), paires(2),
          Math.max(ecart(avec, 2), ecart(sans, 2)), verdict(2)));
        phase = Phase.SORTIE;
    }

    /** How far apart the windows of one kind are, on column {@code col} (max - min). */
    private static double ecart(final List<double[]> lignes, final int col)
    {
        final double min = lignes.stream().mapToDouble(l -> l[col]).min().orElse(0);
        final double max = lignes.stream().mapToDouble(l -> l[col]).max().orElse(0);
        return max - min;
    }

    private static double[] diffs(final int col)
    {
        final int n = Math.min(avec.size(), sans.size());
        final double[] d = new double[n];
        for (int i = 0; i < n; i++)
        {
            d[i] = avec.get(i)[col] - sans.get(i)[col];
        }
        return d;
    }

    private static String paires(final int col)
    {
        return Arrays.stream(diffs(col)).mapToObj(d -> String.format(Locale.ROOT, "%+.3f", d)).toList().toString();
    }

    private static String verdict(final int col)
    {
        final double[] d = diffs(col);
        final double min = Arrays.stream(d).min().orElse(0);
        final double max = Arrays.stream(d).max().orElse(0);
        final double moy = Arrays.stream(d).average().orElse(0);
        if (d.length > 0 && (min > 0 || max < 0))
        {
            return String.format(Locale.ROOT, "coût mesuré, %+.3f ms par image en moyenne (de %+.3f à %+.3f)", moy, min, max);
        }
        return String.format(Locale.ROOT, "pas de coût mesurable (paires de signes contraires, moyenne %+.3f ms)", moy);
    }

    private static double moyenne(final double[] v)
    {
        return Arrays.stream(v).average().orElse(0);
    }

    private static double p95(final double[] v)
    {
        return v.length == 0 ? 0 : v[Math.min(v.length - 1, (int) (v.length * 0.95))];
    }

    /** The rank 0 horse leaves its box for real, set down where the player came in, far from the camera. */
    private static void sortie(final Minecraft mc)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        versionSortie = ExpositionClient.version();
        final String refus = server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            final EcurieData.Ecurie ecurie = EcurieData.get(server).trouver(id);
            if (player == null || ecurie == null || ecurie.montures().isEmpty())
            {
                return "pas de cheval";
            }
            if (visite)
            {
                player.setGameMode(GameType.CREATIVE);
            }
            final Monture premier = ecurie.montures().get(0);
            // The player came in flying: the horse is set down on the ground under them, not in the air it would fall from
            final BlockPos sol = player.serverLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(dehors));
            final Vec3 ou = Vec3.atBottomCenterOf(sol);
            if (attelage != fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.AUCUNE)
            {
                player.getInventory().add(fr.kodistan.interregne.ecurie.MontureEntites.objet(attelage));
            }
            final String r = Montures.partir(player, premier.id, h -> ou, 0, attelage, 0);
            cheval = player.getVehicle() instanceof AbstractHorse monte ? monte.getUUID() : null;
            player.stopRiding();
            return r;
        }).join();
        report.add("sortie du cheval du rang 0" + (attelage == fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.AUCUNE ? "" : ", attelé : " + attelage.nom)
          + " : " + (refus == null ? "faite" : "refusée (" + refus + ")"));
        ticks = 0;
        phase = refus == null ? Phase.VIDE : Phase.DONE;
    }

    /** Waits for the server's exhibition (its 10-tick check) to show the box empty, then shoots it. */
    private static void vide(final Minecraft mc)
    {
        final EcurieExpositionPayload expo = ExpositionClient.ecurie();
        if (ExpositionClient.version() != versionSortie && expo != null && expo.box(0) != null && expo.box(0).cheval().isEmpty())
        {
            report.add("exposition mise à jour en " + ticks + " ticks : box 0 vide, " + auBox(expo) + " chevaux au box");
            final List<Vue> vues = new ArrayList<>(List.of(new Vue(devant(expo.box(0), DEVANT, HAUT), "box-vide"), new Vue(devant(expo.box(0), 2.8, 2.0), "box-vide-proche")));
            if (attelage != fr.kodistan.interregne.ecurie.EcurieStatePayload.Charrette.AUCUNE)
            {
                // Placeholder poses: poser() aims them at the horse and its cart where they stand at that moment
                vues.add(new Vue(regard(dehors.add(7, 2.5, 0), dehors), "attele-cote"));
                vues.add(new Vue(regard(dehors.add(6, 4, 6), dehors), "attele-trois-quarts"));
            }
            suite(vues, Phase.DONE);
            return;
        }
        if (ticks > WAIT_TIMEOUT_TICKS)
        {
            report.add("ERROR the box stays full after the horse left");
            phase = Phase.DONE;
        }
    }

    /** The hitched horse and its cart, or null when the horse is not in the world. */
    @org.jetbrains.annotations.Nullable
    private static Entity[] attele(final IntegratedServer server)
    {
        if (cheval == null || !(server.overworld().getEntity(cheval) instanceof AbstractHorse horse))
        {
            return null;
        }
        return new Entity[] {horse, fr.kodistan.interregne.ecurie.MontureEntites.charretteDe(horse)};
    }

    /**
     * A camera spot on the hitched team as it stands now: beside it ({@code cote}, square to the line from the cart to the horse,
     * 7 blocks off) or at three quarters in front, higher up; looking at the middle of the team, never under the ground.
     */
    @org.jetbrains.annotations.Nullable
    private static double[] vueAttelage(final IntegratedServer server, final boolean cote)
    {
        return server.submit(() -> {
            final Entity[] e = attele(server);
            if (e == null)
            {
                report.add("ERROR the hitched horse is not in the world");
                return null;
            }
            final Vec3 h = e[0].position();
            final Vec3 c = e[1] == null ? h : e[1].position();
            final Vec3 centre = h.add(c).scale(0.5);
            Vec3 axe = new Vec3(h.x - c.x, 0, h.z - c.z);
            if (axe.length() < 0.1)
            {
                axe = Vec3.directionFromRotation(0, e[0].getYRot());
                axe = new Vec3(axe.x, 0, axe.z);
            }
            axe = axe.normalize();
            final Vec3 travers = new Vec3(-axe.z, 0, axe.x);
            final double portee = 7 + c.distanceTo(h) / 2;
            Vec3 oeil = cote ? centre.add(travers.scale(portee)).add(0, 2.5, 0) : centre.add(axe.add(travers).normalize().scale(portee + 1)).add(0, 4, 0);
            final int sol = server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(oeil.x), Mth.floor(oeil.z));
            oeil = new Vec3(oeil.x, Math.max(oeil.y, sol + 2.0), oeil.z);
            return regard(oeil, centre.add(0, 1, 0));
        }).join();
    }

    /** Whether the horse and its cart sit inside the picture taken from {@code p}, read from where they stand now. */
    private static String cadre(final IntegratedServer server, final double[] p)
    {
        return server.submit(() -> {
            final Entity[] e = attele(server);
            if (e == null)
            {
                return "cadre : cheval absent du monde";
            }
            final Vec3 oeil = new Vec3(p[0], p[1], p[2]);
            final StringBuilder b = new StringBuilder("cadre :");
            final String[] noms = {"cheval", "charrette"};
            for (int i = 0; i < 2; i++)
            {
                if (e[i] == null)
                {
                    b.append(' ').append(noms[i]).append(" absente");
                    continue;
                }
                final Vec3 cible = e[i].position().add(0, e[i].getBbHeight() / 2, 0);
                final double[] vise = regard(oeil, cible);
                final double dLacet = Math.abs(Mth.wrapDegrees(vise[3] - p[3]));
                final double dInclinaison = Math.abs(vise[4] - p[4]);
                // Horizontal half field of a 70° vertical field at 16:10 is about 48°, vertical half 35°: a margin on both
                final boolean dedans = dLacet < 40 && dInclinaison < 28;
                b.append(String.format(Locale.ROOT, " %s %s à %.1f %.1f %.1f (%.1f blocs, écart %.0f°/%.0f°)", noms[i], dedans ? "dans l'image" : "HORS de l'image",
                  e[i].getX(), e[i].getY(), e[i].getZ(), oeil.distanceTo(cible), dLacet, dInclinaison));
            }
            return b.toString();
        }).join();
    }

    private static void finish(final Minecraft mc)
    {
        measuring = false;
        ExpositionRendu.actif = true;
        report.add("ran in " + (System.currentTimeMillis() - started) / 1000 + " s");
        try
        {
            Files.createDirectories(dir().resolve("out"));
            Files.write(dir().resolve("out").resolve("results.csv"), csv, StandardCharsets.UTF_8);
            Files.write(dir().resolve("done.txt"), report, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("EcurieBench could not write its report", e);
        }
        InterregneMod.LOGGER.info("[EcurieBench] fini");
        ClientTutorial.setSuspended(savedTutorial);
        phase = Phase.IDLE;
        if (quit)
        {
            mc.stop();
        }
    }
}
