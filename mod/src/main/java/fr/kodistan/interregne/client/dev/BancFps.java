package fr.kodistan.interregne.client.dev;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/**
 * Dev-only frame-rate bench: replays the same script in the same world and writes, for each measure, what a player feels:
 * the real time between two images (ticks, chunk uploads and garbage collection included), its average, the slowest 1 % and
 * the worst one. {@link ShaderBench} times the GPU of still views; this one is for what stutters while playing.
 * <p>
 * Started by {@code tools/fps_banc.sh}, which writes {@code fpsbanc/request.properties} ({@code world}, {@code size},
 * {@code distance}, {@code simulation}, {@code tuto}, {@code profil}, {@code script}). Script, one order per line:
 * <pre>
 * tp x y z yaw pitch            attendre ticks            image nom
 * mode creative|spectator       heure 6000
 * dire commande                 (sent as the player, without the slash)
 * ouvrir townhall [variante]    (the build mode with this building of the catalogue, as picked there)
 * camera yaw pitch distance     fermer       touche 257     clic x% y%       souris x% y%
 * tresor 88                     (the town's treasury holds exactly this)
 * raccourci nom|nom             (the first of these key bindings that exists, whatever its key; also a gesture, 1 s into the measure)
 * sansfantome                   (the same view without the ghost: the reference of the 10 % target)
 * mesure nom secondes geste     geste: fixe | souris rx% ry% tour_s | tourner ms | changer ms id,id,id | aller x y z
 * </pre>
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BancFps
{
    private static final int RING = 8;
    private static final int CHAUFFE_MS = 500;

    private static boolean marche;
    private static boolean pret;
    private static boolean demande;
    private static int ticks;
    private static int attente;
    private static Properties props = new Properties();
    private static final List<String> SCRIPT = new ArrayList<>();
    private static int ligne;
    private static final List<String> CSV = new ArrayList<>();
    private static final List<String> RAPPORT = new ArrayList<>();
    private static List<CatalogueIndex.Entry> catalogue = List.of();

    // The measure at work, render thread only
    private static volatile boolean mesure;
    private static String nom = "";
    private static String[] geste = {};
    private static long debut;
    private static long fin;
    private static long derniereImage;
    private static long derniereAction;
    private static int action;
    private static double[] depart;
    private static final List<Double> IMAGES = new ArrayList<>();
    private static final List<Double> CPU = new ArrayList<>();
    private static final List<Double> GPU = new ArrayList<>();
    private static long alloueAvant;
    private static long gcAvant;
    private static int[] q0;
    private static int[] q1;
    private static final boolean[] ENVOL = new boolean[RING];
    private static int tour;
    private static long cpuDebut;

    // Server thread
    private static long tickServeur;
    private static final List<Double> SERVEUR = java.util.Collections.synchronizedList(new ArrayList<>());

    // Sampler: the render thread's and the server thread's stacks, all frames and slow ones apart
    @Nullable
    private static Thread sondeur;
    private static final Map<String, Integer> PILES = new HashMap<>();

    private BancFps()
    {
    }

    /** A measure is on: the background mode's frame-rate cap is lifted, entirely. */
    public static boolean mesure()
    {
        return mesure;
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("fpsbanc");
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
            if (!marche)
            {
                if (ticks % 20 == 0 && Files.exists(dir().resolve("request.properties")))
                {
                    commencer();
                }
                return;
            }
            if (!pret)
            {
                charger(mc);
                return;
            }
            if (mesure)
            {
                return;
            }
            if (attente > 0)
            {
                attente--;
                return;
            }
            if (ligne >= SCRIPT.size())
            {
                finir(mc);
                return;
            }
            ordre(mc, SCRIPT.get(ligne++));
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.error("BancFps", e);
            RAPPORT.add("ERREUR " + e);
            finir(mc);
        }
    }

    private static void commencer() throws IOException
    {
        final Path demandeFichier = dir().resolve("request.properties");
        props = new Properties();
        try (var in = Files.newBufferedReader(demandeFichier, StandardCharsets.UTF_8))
        {
            props.load(in);
        }
        Files.delete(demandeFichier);
        Files.createDirectories(dir().resolve("out"));
        SCRIPT.clear();
        for (final String l : Files.readAllLines(dir().resolve(props.getProperty("script", "script.txt").trim()), StandardCharsets.UTF_8))
        {
            if (!l.isBlank() && !l.startsWith("#"))
            {
                SCRIPT.add(l.trim());
            }
        }
        CSV.clear();
        CSV.add("mesure,images,fps_moyen,fps_1pct,pire_ms,images_plus_33ms,images_plus_100ms,cpu_ms,gpu_ms,alloue_mo_s,gc_ms,serveur_ms,serveur_pire_ms");
        marche = true;
        pret = false;
        demande = false;
        ligne = 0;
        ticks = 0;
    }

    private static void charger(final Minecraft mc) throws IOException
    {
        if (ticks > 20 * 240)
        {
            throw new IOException("monde pas ouvert");
        }
        if (mc.level == null || mc.player == null)
        {
            if (!demande && mc.getOverlay() == null && mc.screen instanceof TitleScreen)
            {
                demande = true;
                mc.createWorldOpenFlows().openWorld(props.getProperty("world").trim(), () -> mc.setScreen(new TitleScreen()));
            }
            return;
        }
        final IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayer(mc.player.getUUID()) == null)
        {
            return;
        }
        final String[] taille = props.getProperty("size", "1920x1080").trim().split("x");
        ArrierePlan.redimensionner(mc.getWindow().getWindow(), Integer.parseInt(taille[0]), Integer.parseInt(taille[1]));
        mc.resizeDisplay();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.pauseOnLostFocus = false;
        mc.options.renderDistance().set(Integer.parseInt(props.getProperty("distance", "20").trim()));
        mc.options.simulationDistance().set(Integer.parseInt(props.getProperty("simulation", "12").trim()));
        mc.options.enableVsync().set(false);
        mc.getWindow().updateVsync(false);
        mc.options.framerateLimit().set(260);
        ClientTutorial.setSuspended(!Boolean.parseBoolean(props.getProperty("tuto", "false").trim()));
        server.execute(() -> {
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            server.overworld().setWeatherParameters(100000, 0, false, false);
            server.overworld().setDayTime(6000);
        });
        fr.kodistan.interregne.client.catalogue.ChoixStyle.forcer(props.getProperty("style", "Pagoda").trim());
        StructurePacks.ensureSelectedPack();
        fr.kodistan.interregne.client.catalogue.StylePacks.ensureOfferedSelection();
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        if (pack != null)
        {
            CatalogueIndex.of(pack.getName(), mc.level.registryAccess()).whenCompleteAsync((entries, error) -> catalogue = entries == null ? List.of() : entries, mc);
        }
        RAPPORT.add("monde " + props.getProperty("world") + ", pack " + (pack == null ? "?" : pack.getName()) + ", distance " + mc.options.renderDistance().get()
                      + ", memoire " + Runtime.getRuntime().maxMemory() / 1048576 + " Mo, GPU " + GL15C.glGetString(GL15C.GL_RENDERER));
        attente = 200;
        pret = true;
    }

    private static void ordre(final Minecraft mc, final String l) throws IOException
    {
        final String[] a = l.split("\\s+");
        final IntegratedServer server = mc.getSingleplayerServer();
        final UUID id = mc.player.getUUID();
        switch (a[0])
        {
            case "attendre" -> attente = Integer.parseInt(a[1]);
            case "tp" -> server.execute(() -> {
                final ServerPlayer p = server.getPlayerList().getPlayer(id);
                p.teleportTo(server.overworld(), Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]), Float.parseFloat(a[4]),
                  Float.parseFloat(a[5]));
            });
            case "mode" -> server.execute(() -> server.getPlayerList().getPlayer(id).setGameMode(GameType.byName(a[1])));
            case "heure" -> server.execute(() -> server.overworld().setDayTime(Long.parseLong(a[1])));
            case "dire" -> mc.player.connection.sendCommand(l.substring(5));
            case "ouvrir" -> ouvrir(mc, a[1], a.length > 2 ? Integer.parseInt(a[2]) : 0);
            case "sansfantome" -> RenderingCache.removeBlueprint("blueprint");
            case "camera" -> AerialCamera.cadrer(Float.parseFloat(a[1]), Float.parseFloat(a[2]), Double.parseDouble(a[3]), AerialCamera.MAX_DISTANCE);
            case "fermer" -> mc.setScreen(null);
            case "touche" -> {
                if (mc.screen != null)
                {
                    mc.screen.keyPressed(Integer.parseInt(a[1]), 0, 0);
                }
            }
            case "raccourci" -> raccourci(mc, a[1]);
            case "ecrire" -> {
                if (mc.screen != null)
                {
                    l.substring(7).chars().forEach(c -> mc.screen.charTyped((char) c, 0));
                }
            }
            case "souris" -> souris(mc, Double.parseDouble(a[1]), Double.parseDouble(a[2]));
            case "clic" -> {
                souris(mc, Double.parseDouble(a[1]), Double.parseDouble(a[2]));
                SimulatedMouse.click(mc.screen, DevOverrides.hover[0], DevOverrides.hover[1]);
            }
            case "hutte" -> hutte(mc, a[1]);
            case "deplacer" -> deplacer(mc, a[1]);
            case "etat" -> RAPPORT.add("etat " + (mc.screen == null ? "jeu" : mc.screen.getClass().getSimpleName()) + " vue_aerienne=" + AerialCamera.active()
                                         + " pose=" + BuildMode.placed() + " pos=" + mc.player.blockPosition().toShortString() + " tuto=" + ClientTutorial.actif()
                                         + " tresor=" + fr.kodistan.interregne.client.ClientTreasury.of(ClientTutorial.colony()));
            case "tresor" -> tresor(mc, Long.parseLong(a[1]));
            case "image" -> image(mc, a[1]);
            case "mesure" -> demarrer(mc, a);
            default -> throw new IOException("ordre inconnu : " + l);
        }
    }

    /** Presses the first of these shortcuts that exists, by its name: several mods may share the key itself (M opens three maps). */
    private static void raccourci(final Minecraft mc, final String noms) throws IOException
    {
        for (final String nom : noms.split("\\|"))
        {
            for (final KeyMapping touche : mc.options.keyMappings)
            {
                if (touche.getName().equals(nom))
                {
                    touche.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F25));
                    KeyMapping.resetMapping();
                    KeyMapping.click(touche.getKey());
                    return;
                }
            }
        }
        throw new IOException("touche inconnue : " + noms);
    }

    private static void ouvrir(final Minecraft mc, final String id, final int variante) throws IOException
    {
        final CatalogueIndex.Entry entry = catalogue.stream()
                                             .filter(e -> id.equals(e.buildingId()) || e.hut() == null && id.equalsIgnoreCase(e.name().replace(' ', '_'))).findFirst()
                                             .orElseThrow(() -> new IOException("pas au catalogue : " + id + " parmi " + catalogue.stream().map(e -> e.hut() == null ? e.name().replace(' ', '_') : e.buildingId()).toList()));
        if (!BuildMode.begin(entry, variante))
        {
            throw new IOException("plan illisible : " + id);
        }
        mc.setScreen(new BuildModeScreen(entry.hut() != null ? entry.buildingId() : null));
    }

    /** Prend le premier bâtiment de ce type, comme le bouton « Déplacer » de sa fiche. */
    private static void deplacer(final Minecraft mc, final String type) throws IOException
    {
        final var ville = com.minecolonies.api.colony.IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
        final var batiment = ville == null ? null
          : ville.getBuildings().stream().filter(b -> b.getBuildingType().getRegistryName().getPath().equals(type)).findFirst().orElse(null);
        if (batiment == null)
        {
            // Mesurer la suite sans bâtiment en main donnerait des chiffres sans objet
            throw new IOException("deplacer : aucun " + type + " dans la ville la plus proche");
        }
        fr.kodistan.interregne.client.build.DeplacementMode.prendre(batiment, null);
    }

    /**
     * Opens the window of the town's first building of this type, as a click on it does.
     */
    private static void hutte(final Minecraft mc, final String type)
    {
        final var ville = com.minecolonies.api.colony.IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
        if (ville != null)
        {
            ville.getBuildings().stream()
              .filter(b -> b.getBuildingType().getRegistryName().getPath().equals(type)).findFirst().ifPresent(b -> b.openGui(false));
        }
    }

    /** The treasury of the player's town holds exactly this much. */
    private static void tresor(final Minecraft mc, final long montant)
    {
        final var serveur = mc.getSingleplayerServer();
        final var pos = mc.player.blockPosition();
        serveur.execute(() -> {
            final var ville = com.minecolonies.api.colony.IColonyManager.getInstance().getClosestColony(serveur.overworld(), pos);
            final var tresors = fr.kodistan.interregne.economy.RegionalTreasury.get(serveur);
            if (ville != null && tresors.spend(ville, tresors.balance(ville)))
            {
                tresors.credit(ville, montant);
            }
        });
    }

    private static void souris(final Minecraft mc, final double px, final double py)
    {
        DevOverrides.hover = new int[] {(int) (mc.getWindow().getGuiScaledWidth() * px / 100), (int) (mc.getWindow().getGuiScaledHeight() * py / 100)};
    }

    private static void image(final Minecraft mc, final String nomImage) throws IOException
    {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            image.writeToFile(dir().resolve("out").resolve(nomImage + ".png"));
        }
    }

    // --- Measure ---

    private static void demarrer(final Minecraft mc, final String[] a)
    {
        nom = a[1];
        geste = Arrays.copyOfRange(a, 3, a.length);
        IMAGES.clear();
        CPU.clear();
        GPU.clear();
        SERVEUR.clear();
        PILES.clear();
        Arrays.fill(ENVOL, false);
        tour = 0;
        action = 0;
        derniereImage = 0;
        cpuDebut = 0;
        depart = new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()};
        debut = System.nanoTime();
        derniereAction = debut;
        fin = debut + (long) (Double.parseDouble(a[2]) * 1e9) + CHAUFFE_MS * 1_000_000L;
        alloueAvant = alloue();
        gcAvant = gc();
        mesure = true;
        if (Boolean.parseBoolean(props.getProperty("profil", "false").trim()))
        {
            sonder(Thread.currentThread(), mc.getSingleplayerServer() == null ? null : mc.getSingleplayerServer().getRunningThread());
        }
    }

    private static long alloue()
    {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    private static long gc()
    {
        long total = 0;
        for (final GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans())
        {
            total += Math.max(0, bean.getCollectionTime());
        }
        return total;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onImage(final RenderFrameEvent.Pre event)
    {
        if (!mesure)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final long t = System.nanoTime();
        final boolean chaud = t - debut > CHAUFFE_MS * 1_000_000L;
        if (chaud && derniereImage != 0)
        {
            IMAGES.add((t - derniereImage) / 1e6);
        }
        derniereImage = t;
        if (t >= fin)
        {
            mesure = false;
            ecrire();
            return;
        }
        agir(mc, t);
        if (q0 == null)
        {
            q0 = new int[RING];
            q1 = new int[RING];
            GL15C.glGenQueries(q0);
            GL15C.glGenQueries(q1);
        }
        final int s = tour % RING;
        if (ENVOL[s] && GL15C.glGetQueryObjecti(q1[s], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0)
        {
            final double ms = (GL33C.glGetQueryObjecti64(q1[s], GL15C.GL_QUERY_RESULT) - GL33C.glGetQueryObjecti64(q0[s], GL15C.GL_QUERY_RESULT)) / 1e6;
            if (chaud)
            {
                GPU.add(ms);
            }
        }
        GL33C.glQueryCounter(q0[s], GL33C.GL_TIMESTAMP);
        cpuDebut = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onImageFinie(final RenderFrameEvent.Post event)
    {
        if (!mesure || cpuDebut == 0)
        {
            return;
        }
        CPU.add((System.nanoTime() - cpuDebut) / 1e6);
        GL33C.glQueryCounter(q1[tour % RING], GL33C.GL_TIMESTAMP);
        ENVOL[tour % RING] = true;
        tour++;
    }

    /** What the player does during the measure, a function of the time only: the same path at 30 or 300 images a second. */
    private static void agir(final Minecraft mc, final long t)
    {
        final double s = (t - debut) / 1e9;
        final double duree = (fin - debut) / 1e9;
        switch (geste[0])
        {
            case "souris" -> {
                final double angle = 2 * Math.PI * s / Double.parseDouble(geste[3]);
                souris(mc, 55 + Double.parseDouble(geste[1]) * Math.cos(angle), 50 + Double.parseDouble(geste[2]) * Math.sin(angle));
            }
            case "tourner" -> {
                if (t - derniereAction > Long.parseLong(geste[1]) * 1_000_000L)
                {
                    derniereAction = t;
                    BuildModeScreen.class.cast(mc.screen).keyPressed(GLFW.GLFW_KEY_R, 0, 0);
                }
            }
            case "avancer" -> {
                // The aerial view, as with the movement keys held
                final double pas = AerialCamera.distance() * 0.9 * (t - derniereAction) / 1e9;
                derniereAction = t;
                AerialCamera.move(Double.parseDouble(geste[1]) * pas, Double.parseDouble(geste[2]) * pas, 0.016);
            }
            case "changer" -> {
                if (t - derniereAction > Long.parseLong(geste[1]) * 1_000_000L)
                {
                    derniereAction = t;
                    final String[] ids = geste[2].split(",");
                    try
                    {
                        ouvrir(mc, ids[action++ % ids.length], 0);
                    }
                    catch (final IOException e)
                    {
                        RAPPORT.add("ERREUR " + e.getMessage());
                    }
                }
            }
            case "raccourci" -> {
                if (s > 1.5 && action++ == 0)
                {
                    try
                    {
                        raccourci(mc, geste[1]);
                    }
                    catch (final IOException e)
                    {
                        RAPPORT.add("ERREUR " + e.getMessage());
                    }
                }
            }
            case "aller" -> {
                final double f = Math.min(1, s / duree);
                mc.player.setPos(depart[0] + (Double.parseDouble(geste[1]) - depart[0]) * f, depart[1] + (Double.parseDouble(geste[2]) - depart[1]) * f,
                  depart[2] + (Double.parseDouble(geste[3]) - depart[2]) * f);
                mc.player.xo = mc.player.xOld = mc.player.getX();
                mc.player.yo = mc.player.yOld = mc.player.getY();
                mc.player.zo = mc.player.zOld = mc.player.getZ();
                mc.player.setDeltaMovement(0, 0, 0);
            }
            default ->
            {
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServeurAvant(final ServerTickEvent.Pre event)
    {
        tickServeur = mesure ? System.nanoTime() : 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServeurApres(final ServerTickEvent.Post event)
    {
        if (mesure && tickServeur != 0)
        {
            SERVEUR.add((System.nanoTime() - tickServeur) / 1e6);
        }
    }

    private static void ecrire()
    {
        final double[] images = IMAGES.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final double total = Arrays.stream(images).sum();
        final int lentes = Math.max(1, images.length / 100);
        final double pct = Arrays.stream(images, images.length - lentes, images.length).average().orElse(0);
        final double[] gpu = GPU.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        final double[] serveur;
        synchronized (SERVEUR)
        {
            serveur = SERVEUR.stream().mapToDouble(Double::doubleValue).toArray();
        }
        CSV.add(String.format(Locale.ROOT, "%s,%d,%.1f,%.1f,%.1f,%d,%d,%.2f,%.2f,%.1f,%d,%.1f,%.1f", nom, images.length, images.length * 1000 / total, 1000 / pct,
          images[images.length - 1], Arrays.stream(images).filter(ms -> ms > 33.4).count(), Arrays.stream(images).filter(ms -> ms > 100).count(),
          CPU.stream().mapToDouble(Double::doubleValue).average().orElse(0), gpu.length == 0 ? 0 : gpu[gpu.length / 2],
          (alloue() - alloueAvant) / 1048576.0 / (total / 1000), gc() - gcAvant, Arrays.stream(serveur).average().orElse(0),
          Arrays.stream(serveur).max().orElse(0)));
        final StringBuilder brut = new StringBuilder();
        IMAGES.forEach(ms -> brut.append(String.format(Locale.ROOT, "%.2f%n", ms)));
        try
        {
            Files.writeString(dir().resolve("out").resolve(nom + "_images.txt"), brut);
            Files.write(dir().resolve("out").resolve("mesures.csv"), CSV, StandardCharsets.UTF_8);
            if (sondeur != null)
            {
                sondeur.join(1000);
                sondeur = null;
                final List<String> piles = new ArrayList<>();
                PILES.forEach((pile, n) -> piles.add(pile + " " + n));
                Files.write(dir().resolve("out").resolve(nom + "_piles.txt"), piles, StandardCharsets.UTF_8);
            }
        }
        catch (final IOException | InterruptedException e)
        {
            RAPPORT.add("ERREUR écriture " + e);
        }
    }

    /** Every 4 ms, where the two threads are; a render stack of an image already longer than 25 ms is counted apart (« LENT »). */
    private static void sonder(final Thread rendu, @Nullable final Thread serveur)
    {
        sondeur = new Thread(() -> {
            while (mesure)
            {
                final long image = derniereImage;
                noter(image != 0 && System.nanoTime() - image > 25_000_000L ? "LENT" : "RENDU", rendu.getStackTrace());
                if (serveur != null)
                {
                    noter(tickServeur != 0 && System.nanoTime() - tickServeur > 50_000_000L ? "SERVEUR_LENT" : "SERVEUR", serveur.getStackTrace());
                }
                try
                {
                    Thread.sleep(4);
                }
                catch (final InterruptedException e)
                {
                    return;
                }
            }
        }, "interregne-banc-fps");
        sondeur.setDaemon(true);
        sondeur.start();
    }

    private static void noter(final String fil, final StackTraceElement[] pile)
    {
        final StringBuilder s = new StringBuilder(fil);
        for (int i = pile.length - 1; i >= 0; i--)
        {
            final String classe = pile[i].getClassName();
            s.append(';').append(classe.substring(classe.lastIndexOf('.') + 1)).append('.').append(pile[i].getMethodName());
        }
        PILES.merge(s.toString().replace(' ', '_'), 1, Integer::sum);
    }

    private static void finir(final Minecraft mc)
    {
        marche = false;
        mesure = false;
        DevOverrides.hover = null;
        try
        {
            Files.write(dir().resolve("out").resolve("mesures.csv"), CSV, StandardCharsets.UTF_8);
            Files.write(dir().resolve("done.txt"), RAPPORT, StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("BancFps", e);
        }
        mc.stop();
    }
}
