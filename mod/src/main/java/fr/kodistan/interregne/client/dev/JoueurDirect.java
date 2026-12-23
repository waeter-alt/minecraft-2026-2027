package fr.kodistan.interregne.client.dev;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.AbstractTextElement;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.client.BOScreenJoueurAccess;
import fr.kodistan.interregne.mixin.client.KeyboardHandlerJoueurAccess;
import fr.kodistan.interregne.mixin.client.MinecraftJoueurAccess;
import fr.kodistan.interregne.mixin.client.MouseHandlerJoueurAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * A client an agent plays live, like a person with a mouse, a keyboard and a screen (tool of the tutorial's naive
 * players, doc: {@code docs/outils-de-test.md}, « Jouer en direct »). Dev only, with {@code -Dinterregne.joueur=true}
 * (Gradle run {@code piloteJoueur}, started by {@code tools/joueur_arbitre.sh}).
 * <p>
 * Every gesture goes through the GLFW callbacks of a real mouse and keyboard ({@code MouseHandler.onMove/onPress/onScroll},
 * {@code KeyboardHandler.keyPress/charTyped}), so through NeoForge's events, the tutorial's gate and the screens' own
 * handlers, never through a label or a block position. In the hidden window the focus, the grabbed mouse and the held
 * keys are faked ({@code MouseHandlerMixin}, {@code MinecraftArrierePlanMixin}, {@code InputConstantsJoueurMixin}),
 * nothing reaches the PC's real cursor or keyboard. Coordinates are pixels of the capture (the framebuffer).
 * <p>
 * Time: the game is frozen between two orders ({@link JoueurHorloge}), runs during an order and one second after it,
 * then the capture is taken on the frozen frame.
 * <p>
 * Files, in {@code <game dir>/pilote/}: {@code partie.txt} (partie=, journal=) written by the referee script,
 * {@code ordre.txt} (id=, then one order per line) written by {@code tools/joueur.sh}, {@code reponse.txt} written back
 * (id=, capture=, etat=), {@code etat.txt} (en-jeu once the player can play). Captures in {@code <game dir>/parties/<partie>/}.
 * The referee's journal ({@code journal=}) says what the player never sees: screens, element under the cursor, refused
 * clicks, clicks without effect, targeted block, chat, tutorial step.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class JoueurDirect
{
    public static final boolean ACTIF = !FMLEnvironment.production && Boolean.getBoolean("interregne.joueur");

    /** One second of game after the last gesture: what a person sees happen right after acting. */
    private static final long APRES_MS = 1000;
    /** Two ticks before the first gesture, so a click right after a screen closed is not swallowed by the grab's miss time. */
    private static final long AVANT_MS = 100;
    private static final long ORDRE_MAX_MS = 180_000;
    private static final long ENTREE_MS = 6000;

    private static final Set<Integer> TENUES = ConcurrentHashMap.newKeySet();
    private static boolean toucheEnCours;

    private enum Mode
    {
        ATTENTE_JEU, PRET, ORDRE, CAPTURE, DECONNEXION, QUITTER
    }

    private static Mode mode = Mode.ATTENTE_JEU;
    private static boolean dansCadre;
    private static long entreeJeu = -1;
    private static int frames;

    private static String partie = "partie";
    private static Path journal;
    private static int numero = -1;
    private static NativeImage derniere;

    // The order at work
    private static long ordreId = -1;
    private static String ordreTexte = "";
    private static String incompris;
    private static final List<Geste> GESTES = new ArrayList<>();
    private static int geste;
    private static long gesteDebut;
    private static long ordreDebut;
    private static long finGestes = -1;
    private static long apres = APRES_MS;
    private static final StringBuilder JOURNAL = new StringBuilder();
    private static String avant = "";
    private static boolean premiereCapture = true;
    private static boolean reconnexion;
    private static long horlogeLimite;

    private record Vu(String label, int x, int y, int w, int h, boolean enabled)
    {
    }

    private static final List<Vu> VUS = new ArrayList<>();
    private static List<Vu> vusDernier = List.of();

    private JoueurDirect()
    {
    }

    // ------------------------------------------------------------------ hooks called by the mixins

    public static boolean tenue(final int key)
    {
        return TENUES.contains(key);
    }

    public static boolean toucheEnCours()
    {
        return toucheEnCours;
    }

    /** {@code MouseHandler.grabMouse} without the GLFW cursor mode: same fields, same effects on the game. */
    public static void capturerSouris(final MouseHandler mouse)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mouse.isMouseGrabbed())
        {
            return;
        }
        KeyMapping.setAll();
        final MouseHandlerJoueurAccess access = (MouseHandlerJoueurAccess) mouse;
        access.interregne$setGrabbed(true);
        access.interregne$setX(mc.getWindow().getScreenWidth() / 2);
        access.interregne$setY(mc.getWindow().getScreenHeight() / 2);
        mc.setScreen(null);
        ((MinecraftJoueurAccess) mc).interregne$setMissTime(10000);
        access.interregne$setIgnoreFirstMove(true);
    }

    public static void relacherSouris(final MouseHandler mouse)
    {
        if (mouse.isMouseGrabbed())
        {
            final Minecraft mc = Minecraft.getInstance();
            final MouseHandlerJoueurAccess access = (MouseHandlerJoueurAccess) mouse;
            access.interregne$setGrabbed(false);
            access.interregne$setX(mc.getWindow().getScreenWidth() / 2);
            access.interregne$setY(mc.getWindow().getScreenHeight() / 2);
        }
    }

    /** Called by {@code PlayDriver.seen}, i.e. by the mod's own button painters: the referee can name what is under the cursor. */
    public static void vu(final String label, final int x, final int y, final int w, final int h, final boolean enabled)
    {
        if (ACTIF)
        {
            VUS.add(new Vu(label == null ? "" : ChatFormatting.stripFormatting(label), x, y, w, h, enabled));
        }
    }

    // ------------------------------------------------------------------ main loop, once per frame

    @SubscribeEvent
    public static void onFrame(final RenderFrameEvent.Post event)
    {
        if (!ACTIF || dansCadre)
        {
            return;
        }
        dansCadre = true;
        try
        {
            JoueurHorloge.installer();
            cadre(Minecraft.getInstance());
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.warn("[joueur] erreur", e);
            note("ERREUR de l'outil : " + e);
            if (mode == Mode.ORDRE)
            {
                GESTES.clear();
                finGestes = JoueurHorloge.millis();
            }
        }
        finally
        {
            dansCadre = false;
        }
    }

    private static void cadre(final Minecraft mc)
    {
        frames++;
        mc.options.pauseOnLostFocus = false;
        switch (mode)
        {
            case ATTENTE_JEU -> {
                if (!enJeu(mc))
                {
                    entreeJeu = -1;
                    return;
                }
                if (entreeJeu < 0)
                {
                    entreeJeu = JoueurHorloge.millis();
                    lirePartie(mc);
                    note("en jeu, le monde se charge (" + ENTREE_MS / 1000 + " s de jeu avant la première capture)");
                }
                if (JoueurHorloge.millis() - entreeJeu >= ENTREE_MS)
                {
                    JoueurHorloge.figer();
                    mode = Mode.CAPTURE;
                }
            }
            case PRET -> {
                if (frames % 3 == 0)
                {
                    lireOrdre(mc);
                }
            }
            case ORDRE -> avancer(mc);
            case CAPTURE -> capturer(mc);
            case DECONNEXION, QUITTER -> {
                if (mc.level == null && mc.screen instanceof TitleScreen)
                {
                    if (mode == Mode.QUITTER)
                    {
                        note("monde quitté et enregistré, fermeture du jeu");
                        ecrireJournal();
                        repondre(null);
                        mc.stop();
                        mode = Mode.PRET;
                        return;
                    }
                    note("monde quitté, retour dans « " + partie + " »");
                    entreeJeu = -1;
                    mode = Mode.ATTENTE_JEU;
                    mc.createWorldOpenFlows().openWorld(partie, () -> mc.setScreen(new TitleScreen()));
                }
            }
        }
    }

    private static boolean enJeu(final Minecraft mc)
    {
        return mc.player != null && mc.level != null && mc.getOverlay() == null
               && !(mc.screen instanceof ReceivingLevelScreen || mc.screen instanceof LevelLoadingScreen || mc.screen instanceof GenericMessageScreen
                    || mc.screen instanceof ProgressScreen || mc.screen instanceof ConnectScreen);
    }

    // ------------------------------------------------------------------ files

    private static Path dossier(final Minecraft mc)
    {
        return mc.gameDirectory.toPath().resolve("pilote");
    }

    private static void lirePartie(final Minecraft mc)
    {
        final Path fichier = dossier(mc).resolve("partie.txt");
        try
        {
            if (Files.exists(fichier))
            {
                for (final String ligne : Files.readAllLines(fichier, StandardCharsets.UTF_8))
                {
                    if (ligne.startsWith("partie="))
                    {
                        partie = ligne.substring(7).trim();
                    }
                    else if (ligne.startsWith("journal="))
                    {
                        journal = Path.of(ligne.substring(8).trim());
                    }
                }
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] partie.txt illisible", e);
        }
        if (numero < 0)
        {
            numero = 0;
            try (Stream<Path> existantes = Files.exists(captures(mc)) ? Files.list(captures(mc)) : Stream.empty())
            {
                numero = existantes.map(p -> p.getFileName().toString()).filter(n -> n.matches("\\d{3,}\\.png"))
                           .mapToInt(n -> Integer.parseInt(n.substring(0, n.length() - 4)) + 1).max().orElse(0);
            }
            catch (final IOException e)
            {
                InterregneMod.LOGGER.warn("[joueur] captures", e);
            }
        }
    }

    private static Path captures(final Minecraft mc)
    {
        return mc.gameDirectory.toPath().resolve("parties").resolve(partie);
    }

    private static void lireOrdre(final Minecraft mc)
    {
        final Path fichier = dossier(mc).resolve("ordre.txt");
        if (!Files.exists(fichier))
        {
            return;
        }
        final List<String> lignes;
        try
        {
            lignes = Files.readAllLines(fichier, StandardCharsets.UTF_8);
            Files.delete(fichier);
        }
        catch (final IOException e)
        {
            return;
        }
        lirePartie(mc);
        ordreId = -1;
        final List<String> ordres = new ArrayList<>();
        for (final String ligne : lignes)
        {
            if (ligne.startsWith("id="))
            {
                try
                {
                    ordreId = Long.parseLong(ligne.substring(3).trim());
                }
                catch (final NumberFormatException e)
                {
                    ordreId = -1;
                }
            }
            else if (!ligne.isBlank())
            {
                ordres.add(ligne.trim());
            }
        }
        commencer(mc, ordres);
    }

    private static void repondre(final Path capture)
    {
        final Minecraft mc = Minecraft.getInstance();
        final StringBuilder sb = new StringBuilder("id=" + ordreId + "\n");
        if (capture != null)
        {
            sb.append("capture=").append(capture.toAbsolutePath().normalize()).append('\n');
        }
        sb.append("etat=").append(incompris == null ? "fait" : "incompris " + incompris).append('\n');
        try
        {
            final Path tmp = dossier(mc).resolve("reponse.tmp");
            Files.createDirectories(tmp.getParent());
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, dossier(mc).resolve("reponse.txt"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] réponse", e);
        }
    }

    // ------------------------------------------------------------------ orders

    private static void commencer(final Minecraft mc, final List<String> ordres)
    {
        GESTES.clear();
        JOURNAL.setLength(0);
        incompris = null;
        apres = APRES_MS;
        ordreTexte = String.join(" ; ", ordres);
        boolean speciale = false;
        boolean seulementVoir = true;
        for (final String ordre : ordres)
        {
            try
            {
                final String verbe = ordre.split("\\s+")[0].toLowerCase(Locale.ROOT);
                if (verbe.equals("__reconnecter") || verbe.equals("__quitter"))
                {
                    speciale = true;
                    deconnecter(mc, verbe.equals("__quitter"));
                    break;
                }
                if (verbe.equals("__commande"))
                {
                    // Referee only: a server command (money, speed…) on the integrated server, unseen by the player;
                    // queued on the server thread, which runs during the second of game time that follows.
                    final String commande = ordre.substring(ordre.indexOf(' ') + 1).trim();
                    final var serveur = mc.getSingleplayerServer();
                    if (serveur != null)
                    {
                        serveur.execute(() -> serveur.getCommands().performPrefixedCommand(
                          serveur.createCommandSourceStack().withSuppressedOutput(), commande));
                    }
                    GESTES.add(Geste.lire("attendre 1"));
                    seulementVoir = false;
                    continue;
                }
                final Geste g = Geste.lire(ordre);
                if (g != null)
                {
                    GESTES.add(g);
                    seulementVoir = false;
                }
            }
            catch (final IllegalArgumentException e)
            {
                incompris = "« " + ordre + " » : " + e.getMessage();
                GESTES.clear();
                break;
            }
        }
        avant = etatLisible(mc);
        if (speciale)
        {
            return;
        }
        if (incompris != null)
        {
            note("ordre non compris : " + incompris);
            ecrireJournal();
            repondre(null);
            return;
        }
        if (seulementVoir)
        {
            mode = Mode.CAPTURE;
            return;
        }
        if (!GESTES.isEmpty() && GESTES.get(GESTES.size() - 1) instanceof Geste.Attente)
        {
            apres = 0;
        }
        geste = 0;
        gesteDebut = -1;
        finGestes = -1;
        JoueurHorloge.reprendre();
        ordreDebut = JoueurHorloge.millis();
        horlogeLimite = ordreDebut + ORDRE_MAX_MS;
        mode = Mode.ORDRE;
    }

    private static void avancer(final Minecraft mc)
    {
        final long now = JoueurHorloge.millis();
        if (finGestes < 0)
        {
            if (now - ordreDebut < AVANT_MS)
            {
                return;
            }
            while (geste < GESTES.size())
            {
                if (gesteDebut < 0)
                {
                    gesteDebut = now;
                }
                if (!GESTES.get(geste).cadre(mc, now - gesteDebut))
                {
                    break;
                }
                geste++;
                gesteDebut = -1;
            }
            if (geste >= GESTES.size() || now > horlogeLimite)
            {
                if (now > horlogeLimite)
                {
                    note("ordre coupé : plus de " + ORDRE_MAX_MS / 1000 + " s");
                }
                relacherTout(mc);
                finGestes = now;
            }
            return;
        }
        if (now - finGestes >= apres)
        {
            JoueurHorloge.figer();
            mode = Mode.CAPTURE;
        }
    }

    private static void relacherTout(final Minecraft mc)
    {
        for (final Integer key : List.copyOf(TENUES))
        {
            touche(mc, key, GLFW.GLFW_RELEASE);
        }
    }

    private static void deconnecter(final Minecraft mc, final boolean quitter)
    {
        JoueurHorloge.reprendre();
        relacherTout(mc);
        note(quitter ? "l'arbitre ferme le jeu (enregistrer et quitter)" : "l'arbitre fait quitter le monde puis y revenir (reconnexion)");
        mode = quitter ? Mode.QUITTER : Mode.DECONNEXION;
        reconnexion = !quitter;
        // Exactly the pause menu's « Save and Quit », outside of this frame (disconnect renders frames itself while the server stops)
        mc.execute(() -> {
            if (mc.level != null)
            {
                mc.level.disconnect();
                mc.disconnect(new GenericMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel")));
            }
            mc.setScreen(new TitleScreen());
        });
    }

    private static void capturer(final Minecraft mc)
    {
        Path fichier = null;
        if (numero < 0)
        {
            lirePartie(mc);
        }
        final NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        try
        {
            final double changement = derniere == null ? 1 : difference(derniere, image, -1, -1, -1);
            final NativeImage aEcrire = new NativeImage(image.getWidth(), image.getHeight(), false);
            aEcrire.copyFrom(image);
            if (mc.screen != null)
            {
                dessinerCurseur(aEcrire, (int) Math.round(sourisImageX(mc)), (int) Math.round(sourisImageY(mc)));
            }
            fichier = captures(mc).resolve(String.format(Locale.ROOT, "%03d.png", numero));
            Files.createDirectories(fichier.getParent());
            aEcrire.writeToFile(fichier);
            aEcrire.close();
            if (derniere != null)
            {
                derniere.close();
            }
            derniere = image;
            final String apresEtat = etatLisible(mc);
            if (premiereCapture)
            {
                premiereCapture = false;
                entete(mc, fichier);
                ecrireEtat(mc, "en-jeu " + fichier.toAbsolutePath().normalize());
            }
            else
            {
                JOURNAL.insert(0, String.format(Locale.ROOT, "== #%03d %s | jeu %s | ordre%s : %s%n   avant : %s%n", numero,
                  LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), tempsDeJeu(mc), ordreTexte.contains(";") ? "s" : "", ordreTexte.isEmpty() ? "voir" : ordreTexte, avant));
                JOURNAL.append(String.format(Locale.ROOT, "   après : %s | image changée : %s%n", apresEtat, pourcent(changement)));
                ecrireJournal();
                if (reconnexion)
                {
                    reconnexion = false;
                    ecrireEtat(mc, "en-jeu " + fichier.toAbsolutePath().normalize());
                }
            }
            numero++;
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] capture", e);
            image.close();
        }
        mode = Mode.PRET;
        repondre(fichier);
        ordreTexte = "";
    }

    /** An image during a gesture (glisser … images N): {@code <numéro de la capture à venir>-<k>.png}, pointer drawn over a menu. */
    static void captureIntermediaire(final Minecraft mc, final int k)
    {
        if (numero < 0)
        {
            lirePartie(mc);
        }
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
        {
            if (mc.screen != null)
            {
                dessinerCurseur(image, (int) Math.round(sourisImageX(mc)), (int) Math.round(sourisImageY(mc)));
            }
            final Path fichier = captures(mc).resolve(String.format(Locale.ROOT, "%03d-%d.png", numero, k));
            Files.createDirectories(fichier.getParent());
            image.writeToFile(fichier);
            note("image " + k + " pendant le geste : " + fichier.getFileName());
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] capture intermédiaire", e);
        }
    }

    private static void entete(final Minecraft mc, final Path fichier)
    {
        final StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "Partie « %s », journal d'arbitre (jamais montré au joueur). Début %s.%n", partie, java.time.LocalDateTime.now().withNano(0)));
        sb.append(String.format(Locale.ROOT, "Fenêtre %dx%d (capture = framebuffer), échelle GUI %d, sensibilité souris %.2f, champ de vision %d°.%n",
          mc.getWindow().getWidth(), mc.getWindow().getHeight(), (int) mc.getWindow().getGuiScale(), mc.options.sensitivity().get(), mc.options.fov().get()));
        sb.append(String.format(Locale.ROOT, "== #%03d entrée en jeu | jeu %s%n   %s%n", numero, tempsDeJeu(mc), etatLisible(mc)));
        sb.append(JOURNAL);
        JOURNAL.setLength(0);
        JOURNAL.append(sb);
        ecrireJournal();
    }

    private static void ecrireEtat(final Minecraft mc, final String texte)
    {
        try
        {
            Files.createDirectories(dossier(mc));
            Files.writeString(dossier(mc).resolve("etat.txt"), texte + "\n", StandardCharsets.UTF_8);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] etat.txt", e);
        }
    }

    private static void ecrireJournal()
    {
        if (JOURNAL.isEmpty())
        {
            return;
        }
        final Path cible = journal != null ? journal : Minecraft.getInstance().gameDirectory.toPath().resolve("pilote").resolve("journal.txt");
        try
        {
            Files.createDirectories(cible.getParent());
            Files.writeString(cible, JOURNAL.toString(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[joueur] journal", e);
        }
        JOURNAL.setLength(0);
    }

    /** A line of the journal for the order at work, with its time since the order began (game time, frozen between orders). */
    static void note(final String texte)
    {
        if (mode == Mode.ATTENTE_JEU && entreeJeu < 0)
        {
            return;
        }
        final long t = mode == Mode.ORDRE ? JoueurHorloge.millis() - ordreDebut : 0;
        JOURNAL.append(String.format(Locale.ROOT, "   [+%.2f s] %s%n", t / 1000.0, texte));
    }

    private static String tempsDeJeu(final Minecraft mc)
    {
        return mc.level == null ? "hors monde" : mc.level.getGameTime() + " ticks";
    }

    // ------------------------------------------------------------------ what the referee reads

    static String etatLisible(final Minecraft mc)
    {
        return "écran " + ecran(mc.screen) + " | tuto : " + ArbitreTuto.etape() + (mc.player == null ? ""
          : String.format(Locale.ROOT, " | pos %.1f %.1f %.1f, regard %.0f/%.0f, main « %s »", mc.player.getX(), mc.player.getY(), mc.player.getZ(),
          Mth.wrapDegrees(camYaw(mc)), camPitch(mc), mc.player.getMainHandItem().getHoverName().getString()));
    }

    static String ecran(final Screen screen)
    {
        if (screen == null)
        {
            return "aucun (en jeu)";
        }
        String nom = screen.getClass().getSimpleName();
        if (screen instanceof BOScreen bo && bo.getWindow() != null)
        {
            nom += "/" + bo.getWindow().getClass().getSimpleName();
        }
        final String titre = screen.getTitle().getString();
        return nom + (titre.isBlank() ? "" : " « " + titre + " »");
    }

    /** Everything known under the cursor, at GUI coordinates. */
    static String sousCurseur(final Minecraft mc, final double gx, final double gy)
    {
        final Screen screen = mc.screen;
        if (screen == null)
        {
            return "aucun écran";
        }
        final Set<String> parts = new LinkedHashSet<>();
        for (final Vu vu : vusDernier)
        {
            if (gx >= vu.x() && gx < vu.x() + vu.w() && gy >= vu.y() && gy < vu.y() + vu.h())
            {
                parts.add("bouton du mod « " + vu.label() + " »" + (vu.enabled() ? "" : " (grisé)"));
            }
        }
        if (screen instanceof AbstractContainerScreen<?> container)
        {
            final Slot slot = container.getSlotUnderMouse();
            if (slot != null)
            {
                final ItemStack stack = slot.getItem();
                parts.add("case " + slot.index + (stack.isEmpty() ? " vide" : " : " + stack.getCount() + " × " + stack.getHoverName().getString()));
            }
        }
        if (screen instanceof BOScreen bo && bo.getWindow() != null)
        {
            final BOScreenJoueurAccess access = (BOScreenJoueurAccess) bo;
            final Pane pane = bo.getWindow().findPaneForClick(access.interregne$relX(gx), access.interregne$relY(gy));
            if (pane != null)
            {
                final String texte = pane instanceof AbstractTextElement t ? t.getTextAsString() : "";
                parts.add("BlockUI " + pane.getClass().getSimpleName() + (pane.getID().isEmpty() ? "" : " #" + pane.getID()) + (texte.isBlank() ? "" : " « " + texte + " »")
                          + (pane.isEnabled() ? "" : " (désactivé)"));
            }
        }
        screen.getChildAt(gx, gy).ifPresent(child -> {
            if (child instanceof AbstractWidget widget)
            {
                parts.add("widget " + widget.getClass().getSimpleName() + " « " + widget.getMessage().getString() + " »" + (widget.active ? "" : " (inactif)"));
            }
            else
            {
                parts.add(child.getClass().getSimpleName());
            }
        });
        return parts.isEmpty() ? "rien de connu" : String.join(" ; ", parts);
    }

    /** The block or entity at the crosshair, as the game's last pick saw it. */
    static String cible(final Minecraft mc)
    {
        final HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS || mc.level == null || mc.player == null)
        {
            return "rien à portée (dans le vide)";
        }
        final double distance = Math.sqrt(hit.getLocation().distanceToSqr(mc.player.getEyePosition()));
        if (hit instanceof BlockHitResult block)
        {
            return String.format(Locale.ROOT, "bloc %s @ %s face %s, à %.1f blocs", BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(block.getBlockPos()).getBlock()),
              block.getBlockPos().toShortString(), block.getDirection().getName(), distance);
        }
        if (hit instanceof EntityHitResult entity)
        {
            return String.format(Locale.ROOT, "entité %s #%d « %s », à %.1f blocs", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getEntity().getType()), entity.getEntity().getId(),
              entity.getEntity().getName().getString(), distance);
        }
        return hit.getType().toString();
    }

    // ------------------------------------------------------------------ the real input path

    static long fenetre()
    {
        return Minecraft.getInstance().getWindow().getWindow();
    }

    static double sourisImageX(final Minecraft mc)
    {
        return mc.mouseHandler.xpos() * mc.getWindow().getWidth() / mc.getWindow().getScreenWidth();
    }

    static double sourisImageY(final Minecraft mc)
    {
        return mc.mouseHandler.ypos() * mc.getWindow().getHeight() / mc.getWindow().getScreenHeight();
    }

    static double guiX(final Minecraft mc, final double imageX)
    {
        return imageX * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getWidth();
    }

    static double guiY(final Minecraft mc, final double imageY)
    {
        return imageY * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getHeight();
    }

    /** GLFW cursor callback, at a pixel of the capture. */
    static void bouger(final Minecraft mc, final double imageX, final double imageY)
    {
        ((MouseHandlerJoueurAccess) mc.mouseHandler).interregne$onMove(fenetre(), imageX * mc.getWindow().getScreenWidth() / mc.getWindow().getWidth(),
          imageY * mc.getWindow().getScreenHeight() / mc.getWindow().getHeight());
    }

    /** GLFW cursor callback, by a relative amount of screen pixels (a grabbed mouse: the head turns). */
    static void bougerDe(final Minecraft mc, final double dx, final double dy)
    {
        ((MouseHandlerJoueurAccess) mc.mouseHandler).interregne$onMove(fenetre(), mc.mouseHandler.xpos() + dx, mc.mouseHandler.ypos() + dy);
    }

    static Temoin temoin;

    /** What the game made of one press or key, seen through NeoForge's events. */
    static final class Temoin
    {
        boolean ecran;
        boolean annule;
        Boolean consomme;
        boolean monde;
        boolean mondeAnnule;
        boolean toucheAnnulee;
    }

    static Temoin bouton(final Minecraft mc, final int bouton, final int action)
    {
        final Temoin t = new Temoin();
        temoin = t;
        try
        {
            ((MouseHandlerJoueurAccess) mc.mouseHandler).interregne$onPress(fenetre(), bouton, action, modificateurs());
        }
        finally
        {
            temoin = null;
        }
        return t;
    }

    static void molette(final Minecraft mc, final double crans)
    {
        ((MouseHandlerJoueurAccess) mc.mouseHandler).interregne$onScroll(fenetre(), 0, crans);
    }

    static Temoin touche(final Minecraft mc, final int key, final int action)
    {
        if (action == GLFW.GLFW_PRESS)
        {
            TENUES.add(key);
        }
        else if (action == GLFW.GLFW_RELEASE)
        {
            TENUES.remove(key);
        }
        final Temoin t = new Temoin();
        temoin = t;
        toucheEnCours = true;
        try
        {
            mc.keyboardHandler.keyPress(fenetre(), key, GLFW.glfwGetKeyScancode(key), action, modificateurs());
        }
        finally
        {
            toucheEnCours = false;
            temoin = null;
        }
        return t;
    }

    static void caractere(final Minecraft mc, final int codePoint)
    {
        ((KeyboardHandlerJoueurAccess) mc.keyboardHandler).interregne$charTyped(fenetre(), codePoint, modificateurs());
    }

    static int modificateurs()
    {
        int mods = 0;
        if (tenue(GLFW.GLFW_KEY_LEFT_SHIFT) || tenue(GLFW.GLFW_KEY_RIGHT_SHIFT))
        {
            mods |= GLFW.GLFW_MOD_SHIFT;
        }
        if (tenue(GLFW.GLFW_KEY_LEFT_CONTROL) || tenue(GLFW.GLFW_KEY_RIGHT_CONTROL))
        {
            mods |= GLFW.GLFW_MOD_CONTROL;
        }
        if (tenue(GLFW.GLFW_KEY_LEFT_ALT) || tenue(GLFW.GLFW_KEY_RIGHT_ALT))
        {
            mods |= GLFW.GLFW_MOD_ALT;
        }
        return mods;
    }

    // ------------------------------------------------------------------ keyboard layout (the PC's own, as the game shows key names)

    private static Map<String, Integer> parLabel;
    private static Map<Integer, Integer> parCaractere;

    private static void clavier()
    {
        if (parLabel != null)
        {
            return;
        }
        parLabel = new HashMap<>();
        parCaractere = new HashMap<>();
        final List<Integer> imprimables = new ArrayList<>();
        for (int k = GLFW.GLFW_KEY_SPACE; k <= GLFW.GLFW_KEY_GRAVE_ACCENT; k++)
        {
            imprimables.add(k);
        }
        imprimables.add(GLFW.GLFW_KEY_WORLD_1);
        imprimables.add(GLFW.GLFW_KEY_WORLD_2);
        for (final int k : imprimables)
        {
            final String nom = k == GLFW.GLFW_KEY_SPACE ? " " : GLFW.glfwGetKeyName(k, 0);
            if (nom != null && nom.codePointCount(0, nom.length()) == 1)
            {
                parLabel.putIfAbsent(nom.toLowerCase(Locale.ROOT), k);
                parCaractere.putIfAbsent(nom.codePointAt(0), k);
            }
        }
    }

    /** A key by the name written on it (layout of this PC), or a few named keys. -1: unknown. */
    static int toucheNommee(final String nom)
    {
        clavier();
        final String n = nom.toLowerCase(Locale.ROOT);
        switch (n)
        {
            case "echap", "échap", "esc", "escape": return GLFW.GLFW_KEY_ESCAPE;
            case "espace", "space": return GLFW.GLFW_KEY_SPACE;
            case "entree", "entrée", "enter", "retour-chariot": return GLFW.GLFW_KEY_ENTER;
            case "tab", "tabulation": return GLFW.GLFW_KEY_TAB;
            case "retour", "effacer", "backspace": return GLFW.GLFW_KEY_BACKSPACE;
            case "suppr", "delete": return GLFW.GLFW_KEY_DELETE;
            case "maj", "shift": return GLFW.GLFW_KEY_LEFT_SHIFT;
            case "ctrl", "control": return GLFW.GLFW_KEY_LEFT_CONTROL;
            case "alt": return GLFW.GLFW_KEY_LEFT_ALT;
            case "haut", "flechehaut": return GLFW.GLFW_KEY_UP;
            case "bas", "flechebas": return GLFW.GLFW_KEY_DOWN;
            case "gauche", "flechegauche": return GLFW.GLFW_KEY_LEFT;
            case "droite", "flechedroite": return GLFW.GLFW_KEY_RIGHT;
            case "debut", "début", "home": return GLFW.GLFW_KEY_HOME;
            case "fin", "end": return GLFW.GLFW_KEY_END;
            case "pagehaut": return GLFW.GLFW_KEY_PAGE_UP;
            case "pagebas": return GLFW.GLFW_KEY_PAGE_DOWN;
            default: break;
        }
        if (n.matches("f([1-9]|1[0-2])"))
        {
            // F11 would make the hidden window full screen, so visible: refused
            final int f = Integer.parseInt(n.substring(1));
            return f == 11 ? -2 : GLFW.GLFW_KEY_F1 + f - 1;
        }
        if (n.length() == 1 && n.charAt(0) >= '0' && n.charAt(0) <= '9')
        {
            // The digit row, by position (as the hotbar keys are bound), whatever the layout prints on it
            return GLFW.GLFW_KEY_0 + (n.charAt(0) - '0');
        }
        final Integer k = parLabel.get(n);
        return k == null ? -1 : k;
    }

    /** The key that types this character on this PC's layout, and whether Shift is needed. Null: none (typed as text only). */
    static int[] toucheDuCaractere(final int codePoint)
    {
        clavier();
        final Integer k = parCaractere.get(codePoint);
        if (k != null)
        {
            return new int[] {k, 0};
        }
        final int bas = Character.toLowerCase(codePoint);
        final Integer kb = parCaractere.get(bas);
        if (kb != null && bas != codePoint)
        {
            return new int[] {kb, 1};
        }
        return null;
    }

    /** The character a key types (layout of this PC, Shift for letters), or -1. */
    static int caractereDeLaTouche(final int key)
    {
        clavier();
        for (final Map.Entry<Integer, Integer> e : parCaractere.entrySet())
        {
            if (e.getValue() == key)
            {
                final int c = e.getKey();
                return (modificateurs() & GLFW.GLFW_MOD_SHIFT) != 0 ? Character.toUpperCase(c) : c;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ images

    /** Share of pixels that changed, in a square of radius r around (cx, cy), or over the whole image (sampled) when r < 0. */
    static double difference(final NativeImage a, final NativeImage b, final int cx, final int cy, final int r)
    {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight())
        {
            return 1;
        }
        final int x0 = r < 0 ? 0 : Math.max(0, cx - r);
        final int y0 = r < 0 ? 0 : Math.max(0, cy - r);
        final int x1 = r < 0 ? a.getWidth() : Math.min(a.getWidth(), cx + r + 1);
        final int y1 = r < 0 ? a.getHeight() : Math.min(a.getHeight(), cy + r + 1);
        final int pas = r < 0 ? 3 : 1;
        int total = 0;
        int changes = 0;
        for (int y = y0; y < y1; y += pas)
        {
            for (int x = x0; x < x1; x += pas)
            {
                total++;
                final int p = a.getPixelRGBA(x, y);
                final int q = b.getPixelRGBA(x, y);
                if (Math.abs((p & 0xFF) - (q & 0xFF)) > 6 || Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) > 6 || Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)) > 6)
                {
                    changes++;
                }
            }
        }
        return total == 0 ? 0 : (double) changes / total;
    }

    static String pourcent(final double part)
    {
        return part == 0 ? "non (identique)" : String.format(Locale.ROOT, "%.1f %%", part * 100);
    }

    static NativeImage image(final Minecraft mc)
    {
        return Screenshot.takeScreenshot(mc.getMainRenderTarget());
    }

    private static final String[] CURSEUR = {
        "X",
        "XX",
        "X.X",
        "X..X",
        "X...X",
        "X....X",
        "X.....X",
        "X......X",
        "X.......X",
        "X........X",
        "X.........X",
        "X......XXXXX",
        "X...X..X",
        "X..XX..X",
        "X.X  X..X",
        "XX   X..X",
        "X     X..X",
        "      X..X",
        "       XX",
    };

    /** A person sees the mouse pointer over a menu: drawn on the saved capture only, never in the game. */
    private static void dessinerCurseur(final NativeImage image, final int x, final int y)
    {
        for (int dy = 0; dy < CURSEUR.length; dy++)
        {
            final String ligne = CURSEUR[dy];
            for (int dx = 0; dx < ligne.length(); dx++)
            {
                final char c = ligne.charAt(dx);
                final int px = x + dx;
                final int py = y + dy;
                if (c != ' ' && px >= 0 && py >= 0 && px < image.getWidth() && py < image.getHeight())
                {
                    image.setPixelRGBA(px, py, c == 'X' ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
        }
    }

    // ------------------------------------------------------------------ head turn

    /** Mouse pixels (screen) for one degree of head turn, from the game's own formula ({@code MouseHandler.turnPlayer}, {@code Entity.turn}). */
    static double degresParPixel(final Minecraft mc)
    {
        final double s = mc.options.sensitivity().get() * 0.6 + 0.2;
        return s * s * s * 8.0 * 0.15;
    }

    /** Vertical field of view in degrees, as the camera renders it (setting × the player's modifier: sprint, bow). */
    static double champVertical(final Minecraft mc)
    {
        final LocalPlayer player = mc.player;
        return mc.options.fov().get() * (player == null ? 1 : player.getFieldOfViewModifier());
    }

    /** Yaw and pitch changes (degrees) that bring the pixel (x, y) of the capture under the crosshair. */
    static double[] versPixel(final Minecraft mc, final double x, final double y)
    {
        final double w = mc.getWindow().getWidth();
        final double h = mc.getWindow().getHeight();
        final double t = Math.tan(Math.toRadians(champVertical(mc)) / 2);
        final double a = (2 * x / w - 1) * t * (w / h);
        final double b = (1 - 2 * y / h) * t;
        final double yaw = Math.toRadians(camYaw(mc));
        final double pitch = Math.toRadians(camPitch(mc));
        final double fx = -Math.sin(yaw) * Math.cos(pitch);
        final double fy = -Math.sin(pitch);
        final double fz = Math.cos(yaw) * Math.cos(pitch);
        final double ux = -Math.sin(yaw) * Math.sin(pitch);
        final double uy = Math.cos(pitch);
        final double uz = Math.cos(yaw) * Math.sin(pitch);
        final double rx = -Math.cos(yaw);
        final double rz = -Math.sin(yaw);
        final double dx = fx + b * ux + a * rx;
        final double dy = fy + b * uy;
        final double dz = fz + b * uz + a * rz;
        final double cible = Math.toDegrees(Math.atan2(-dx, dz));
        final double ciblePitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new double[] {Mth.wrapDegrees(cible - camYaw(mc)), ciblePitch - camPitch(mc)};
    }

    /**
     * The camera's yaw, not the player's: with Shoulder Surfing (in the pack) the mouse turns a camera behind the
     * shoulder and the body follows on its own, so what the capture shows is the camera's view.
     */
    static float camYaw(final Minecraft mc)
    {
        return mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getYRot() : mc.player.getYRot();
    }

    static float camPitch(final Minecraft mc)
    {
        return mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getXRot() : mc.player.getXRot();
    }

    // ------------------------------------------------------------------ event witnesses

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onPressEcran(final ScreenEvent.MouseButtonPressed.Pre event)
    {
        if (ACTIF && temoin != null)
        {
            temoin.ecran = true;
            temoin.annule |= event.isCanceled();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPressEcranApres(final ScreenEvent.MouseButtonPressed.Post event)
    {
        if (ACTIF && temoin != null)
        {
            temoin.consomme = event.getClickResult();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onPressMonde(final InputEvent.MouseButton.Pre event)
    {
        if (ACTIF && temoin != null && event.isCanceled())
        {
            temoin.mondeAnnule = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onToucheEcran(final ScreenEvent.KeyPressed.Pre event)
    {
        if (ACTIF && temoin != null)
        {
            temoin.ecran = true;
            temoin.toucheAnnulee |= event.isCanceled();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAction(final InputEvent.InteractionKeyMappingTriggered event)
    {
        if (ACTIF && mode == Mode.ORDRE)
        {
            final String quoi = event.isAttack() ? "frapper / casser" : event.isUseItem() ? "utiliser (clic droit)" : "choisir le bloc visé";
            note("dans le monde : " + quoi + " sur " + cible(Minecraft.getInstance()) + (event.isCanceled() ? " -> ANNULÉ par le jeu" : ""));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onEcranOuvert(final ScreenEvent.Opening event)
    {
        if (ACTIF)
        {
            note("écran ouvert : " + ecran(event.getNewScreen()) + (event.isCanceled() ? " (ouverture ANNULÉE)" : ""));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEcranFerme(final ScreenEvent.Closing event)
    {
        if (ACTIF)
        {
            note("écran fermé : " + ecran(event.getScreen()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onChat(final ClientChatReceivedEvent event)
    {
        if (ACTIF)
        {
            final boolean barre = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
            note((barre ? "barre d'action : " : "chat : ") + event.getMessage().getString() + (event.isCanceled() ? " (masqué)" : ""));
        }
    }

    @SubscribeEvent
    public static void onRenduAvant(final ScreenEvent.Render.Pre event)
    {
        if (ACTIF)
        {
            VUS.clear();
        }
    }

    @SubscribeEvent
    public static void onRenduApres(final ScreenEvent.Render.Post event)
    {
        if (ACTIF)
        {
            vusDernier = List.copyOf(VUS);
        }
    }
}
