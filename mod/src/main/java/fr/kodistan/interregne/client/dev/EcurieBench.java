package fr.kodistan.interregne.client.dev;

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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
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
 * frames=240                     (frames measured per window)
 * repeat=3                       (windows with, then without, the horses, this many times over: drift is read from it)
 * quit=true                      (close the game once done)
 * </pre>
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
        IDLE, LOADING, BUILD, DONNER, EXPO, POSE, SETTLE, MEASURE, SORTIE, VIDE, DONE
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
    private static boolean savedTutorial;
    private static long    started;
    private static Vec3    dehors = Vec3.ZERO;
    private static final List<String> report = new ArrayList<>();
    private static final List<String> csv    = new ArrayList<>();

    /** The camera spots still to go to, the current one and its picture, and what comes once they are done. */
    private static final List<Vue> file = new ArrayList<>();
    private static double[] pose;
    private static String   shot;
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
        frames = Integer.parseInt(props.getProperty("frames", "240").trim());
        repeat = Integer.parseInt(props.getProperty("repeat", "3").trim());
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
            commande(server, id, "playtest hutte " + colonie + " ecurie " + niveau);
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
        if (fait >= niveau)
        {
            report.add("Écurie niveau " + fait + " en " + ticks / 20 + " s");
            phase = Phase.DONNER;
        }
        else if (ticks > BUILD_TIMEOUT_TICKS)
        {
            report.add("ERROR the Écurie stays at level " + fait + " (" + niveau + " wanted)");
            phase = Phase.DONE;
        }
        else if (ticks % 600 == 0)
        {
            // Refused while another building site of the command was still running: asked again, it builds on what stands
            server.submit(() -> commande(server, id, "playtest hutte " + colonie + " ecurie " + niveau)).join();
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
            if (equiper && ecurie != null && !ecurie.montures().isEmpty())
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
        if (expo != null && expo.niveau() >= niveau && auBox(expo) >= Math.min(donnes, expo.boxes().size()) && expo.box(0) != null)
        {
            report.add("exposition reçue : niveau " + expo.niveau() + ", " + expo.boxes().size() + " box, " + auBox(expo) + " chevaux");
            final EcurieExpositionPayload.Box zero = expo.box(0);
            suite(List.of(new Vue(devant(zero, DEVANT, HAUT), "box-cheval"), new Vue(devant(zero, 2.8, 2.0), "box-cheval-proche"),
              new Vue(dessus(zero), "box-dessus"),
              new Vue(devant(zero, DEVANT, HAUT), null)), Phase.MEASURE);
            return;
        }
        if (ticks > WAIT_TIMEOUT_TICKS)
        {
            report.add("ERROR no exhibition with the horses (" + (expo == null ? "none" : auBox(expo) + " horses, level " + expo.niveau()) + ")");
            phase = Phase.DONE;
        }
    }

    /** A camera spot {x, y, z, yaw, pitch} and the picture taken there once settled (null: none). */
    private record Vue(double[] pose, String shot)
    {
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
        phase = Phase.POSE;
    }

    private static void poser(final Minecraft mc)
    {
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        final double[] p = pose;
        // The player's own eyes: a camera behind the shoulder would stand outside the aisle, the player in the picture
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        server.submit(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.stopRiding();
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(server.overworld(), p[0], p[1] - player.getEyeHeight(), p[2], (float) p[3], (float) p[4]);
            }
        }).join();
        ticks = 0;
        phase = Phase.SETTLE;
    }

    private static void settle(final Minecraft mc) throws IOException
    {
        if (mc.screen != null)
        {
            mc.setScreen(null);
        }
        if (ticks < SETTLE_TICKS)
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
        phase = Phase.SORTIE;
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
            final Monture premier = ecurie.montures().get(0);
            final Vec3 ou = dehors;
            final String r = Montures.partir(player, premier.id, h -> ou, 0);
            player.stopRiding();
            return r;
        }).join();
        report.add("sortie du cheval du rang 0 : " + (refus == null ? "faite" : "refusée (" + refus + ")"));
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
            suite(List.of(new Vue(devant(expo.box(0), DEVANT, HAUT), "box-vide"), new Vue(devant(expo.box(0), 2.8, 2.0), "box-vide-proche")), Phase.DONE);
            return;
        }
        if (ticks > WAIT_TIMEOUT_TICKS)
        {
            report.add("ERROR the box stays full after the horse left");
            phase = Phase.DONE;
        }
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
