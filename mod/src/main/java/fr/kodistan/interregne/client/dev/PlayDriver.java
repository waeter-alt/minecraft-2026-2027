package fr.kodistan.interregne.client.dev;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.AbstractTextElement;
import com.ldtteam.blockui.controls.Button;
import com.ldtteam.blockui.controls.TextField;
import com.ldtteam.blockui.views.View;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.mixin.client.MouseHandlerJoueurAccess;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.arena.ArenaDeathCamera;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Dev-only remote hands for a test client, so one person (or Claude) can play two clients at once against a real
 * server: every action goes through the same path a player's mouse and keyboard would take (packets, screens, the
 * mod's own buttons), nothing is set server side.
 * <p>
 * Active only in a dev run started with {@code -Dinterregne.playdriver=true} (runPilote1/runPilote2), never in a plain runClient. Write actions, one per line,
 * into {@code playdriver/inbox.txt} (write another file and rename it, so the client never reads half a file); they
 * run one after the other and each one's result is appended to {@code playdriver/outbox.txt}, with every chat line,
 * action bar message and screen change the client sees in between.
 * <pre>
 * connect localhost:25565      disconnect      quit
 * say /cmd args | say text     (a command or chat message, sent as the player)
 * wait 40                      waitchat 600 text      waitscreen 200 ScreenName
 * screen                       (open screen, its title, the buttons it drew last frame)
 * click Label                  (the first enabled button whose label contains Label, clicked in its middle)
 * clicknth 2 Label             (the second such button: seven arenas each have their « Ouvrir »)
 * double Label                 (a double click: the button clicked, then the same spot again two ticks later)
 * scroll 3                     (mouse wheel down 3 notches on the open screen, up when negative)
 * waitnote 200 text            (like waitchat, from the start of the order before: a screen's answer to the click just made)
 * clickat x y                  (GUI coordinates)     type text     key 256 [2] (GLFW key on the open screen, 2 = with Ctrl)
 * press key.map                (a key binding whose name contains the text, as if tapped)
 * tape 66 [30]                 (that GLFW key pressed for real, whatever is bound to it, held 3 ticks or that many)
 * enfonce 66 | relache 66      (the same key pressed and left down, until released: what it does while held is read in between)
 * molette on|off               (the same with the middle button)
 * fenetre on|off               (the window gets or loses the focus, as with Alt+Tab)
 * ecurie <page>                (a stable screen with the fake data of UiShot, EcurieClient.CAPTURES)
 * clicdroit on|off             (the right mouse button pressed and left down on the world, then released)
 * sorts                        (hotbar slot, spell bar with its keys and cooldowns, roll, food and position)
 * use x y z [face]             (right-click that block's face, default up: opens huts, places the held block)
 * useitem      hit [type]      (attack the nearest entity in reach, optionally whose type id contains [type])
 * slot 0-8     look yaw pitch     walk ticks     sneak on|off
 * liste name                   (like shot, the player list open: the Tab key)
 * shot name                    (playdriver/out/name.png)      state      inv      close      log text
 * escrevive                    (Escape on the kit menu in the very frame an arena respawn arrives, before the screen ticks)
 * tuto on|off                  (the tutorial's overlay, HUD card and arrows; off by default in a driven client)
 * useent text                  (right-click the nearest entity within 6 blocks whose type id or shown name contains text: shops, NPCs)
 * mine x y z                   (left-click and hold on that block until it breaks or the server refuses, 10 s at most)
 * waitbar 200 text             (like waitnote, for the action bar: the city's « pas touche » and the portal's answer)
 * vue                          (the aerial view: its yaw, pitch and distance)
 * survoler f r ticks          (the aerial view slid as with the movement keys held, f forward and r right, -1 to 1; answers where it
 *                               is, how far from the player, and how many of the 49 chunks around it the client has)
 * glisser x1 y1 x2 y2 ticks [droit|milieu] [nom]
 *                              (button down at x1 y1 on the open screen, the mouse slid to x2 y2 over that many ticks, then up:
 *                               the terraforming brush; with a name, six images nom-1 to nom-6 taken during the gesture)
 * maintenir x y ticks [droit] [nom]   (the same without moving)
 * survol x y                   (the mouse moved there and left there, no button; « survol » alone lets it go)
 * fps 200                      (frame rate over that many ticks, average and mean of the slowest 1 %; the background cap is lifted meanwhile)
 * caravane 1300 fichier        (for that many ticks, the client's position of every horse, cart, driver and soldier of the caravan in
 *                               view, one line each per tick in playdriver/fichier.csv, the player kept above it; read by
 *                               tools/caravane_recul.py)
 * geste                        (the tutorial's gesture on screen now, the block under the crosshair and its distance, the step)
 * monde name                   (open that singleplayer world of the client's saves, from the title screen)
 * waitent 3000 text            (until an entity whose type id or shown name contains text is in the client's world: a caravan coming into view)
 * </pre>
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PlayDriver
{
    private record Seen(String label, int x, int y, int w, int h, boolean enabled) {}

    private static final Deque<String> QUEUE    = new ArrayDeque<>();
    private static final List<String>  OUT      = new ArrayList<>();
    private static final List<String>  CHAT     = new ArrayList<>();
    /** Action bar messages, for « waitbar ». */
    private static final List<String>  BAR      = new ArrayList<>();
    private static int                 barMark;
    /** Where the action bar stood when the order before started: « waitbar » also sees what that order caused. */
    private static int                 barPrevMark;
    private static final List<Seen>    DRAWING  = new ArrayList<>();
    private static List<Seen>          lastFrame = List.of();

    /** « escrevive » armed: waiting for the respawn with the kit menu open. */
    private static boolean escapeOnRevive;

    private static Boolean active;
    private static String  current;
    private static int     waited;
    private static int     seq;
    private static int     chatMark;
    private static int     previousMark;
    /** Where « double » clicked first. */
    private static int[]   doubleAt;
    /** The forced mouse before « glisser » took it over, given back at the end. */
    private static int[]   avantGlisser;
    private static long    ticks;
    /** « fps » : the length of each frame, in ns, while it measures. */
    private static final List<Long> IMAGES = new ArrayList<>();
    private static boolean mesure;
    /** « caravane » : the lines written at its end. */
    private static final List<String> SUIVI = new ArrayList<>();
    private static long    derniereImage;

    private PlayDriver()
    {
    }

    public static boolean active()
    {
        if (active == null)
        {
            active = !FMLEnvironment.production && Boolean.getBoolean("interregne.playdriver");
            if (active)
            {
                try
                {
                    Files.createDirectories(dir());
                }
                catch (final IOException e)
                {
                    InterregneMod.LOGGER.warn("[playdriver] dossier", e);
                }
                InterregneMod.LOGGER.info("[playdriver] actif ({})", dir());
                // A driven client plays scripted tests: the tutorial would come over its screens (« tuto on » shows it)
                ClientTutorial.setSuspended(true);
            }
        }
        return active;
    }

    /** « fps » at work: the background client must not hold its frame rate down. */
    public static boolean mesureFps()
    {
        return mesure;
    }

    private static Path dir()
    {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("playdriver");
    }

    /**
     * A line of the client's own (an admin screen's answer…), written to the outbox and searchable like chat by
     * {@code waitchat} and {@code waitnote}.
     */
    public static void note(final String line)
    {
        if (active())
        {
            CHAT.add(line);
            log(line);
        }
    }

    /** Called by the mod's button painters ({@code Ui}) so a button can be found by its label. */
    public static void seen(final String label, final int x, final int y, final int w, final int h, final boolean enabled)
    {
        JoueurDirect.vu(label, x, y, w, h, enabled);
        if (active())
        {
            DRAWING.add(new Seen(ChatFormatting.stripFormatting(label), x, y, w, h, enabled));
        }
    }

    /**
     * A player's key comes between two ticks, our orders during one: the only way to press Escape between the respawn
     * packet and the kit menu's next tick, where the menu used to give back a respawn screen nothing closed any more.
     */
    @SubscribeEvent
    public static void onFrame(final RenderFrameEvent.Pre event)
    {
        if (mesure)
        {
            final long t = System.nanoTime();
            if (derniereImage != 0)
            {
                IMAGES.add(t - derniereImage);
            }
            derniereImage = t;
        }
        if (escapeOnRevive && !ArenaDeathCamera.active())
        {
            escapeOnRevive = false;
            final Screen screen = Minecraft.getInstance().screen;
            final boolean inTime = screen != null && screen.getClass().getSimpleName().equals("ArenaKitScreen");
            log("[escrevive] " + (inTime ? "échap dans l'intervalle" : "trop tard, écran " + describe(screen)));
            if (inTime)
            {
                screen.keyPressed(256, 0, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPre(final ScreenEvent.Render.Pre event)
    {
        if (active())
        {
            DRAWING.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderPost(final ScreenEvent.Render.Post event)
    {
        if (active())
        {
            lastFrame = List.copyOf(DRAWING);
        }
    }

    @SubscribeEvent
    public static void onScreen(final ScreenEvent.Opening event)
    {
        if (active())
        {
            log("[écran] " + describe(event.getNewScreen()));
        }
    }

    @SubscribeEvent
    public static void onChat(final ClientChatReceivedEvent event)
    {
        if (!active())
        {
            return;
        }
        final String text = event.getMessage().getString();
        final boolean overlay = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
        if (!overlay)
        {
            CHAT.add(text);
        }
        else
        {
            BAR.add(text);
        }
        log((overlay ? "[barre] " : "[chat] ") + text);
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (!active())
        {
            return;
        }
        ticks++;
        final Minecraft mc = Minecraft.getInstance();
        // Two clients side by side: the one without focus must not open its pause menu
        mc.options.pauseOnLostFocus = false;
        readInbox();
        if (current == null && !QUEUE.isEmpty())
        {
            current = QUEUE.poll();
            waited = 0;
            seq++;
            previousMark = chatMark;
            chatMark = CHAT.size();
            barPrevMark = barMark;
            barMark = BAR.size();
        }
        if (current != null)
        {
            String result;
            try
            {
                result = step(mc, current.trim());
            }
            catch (final Exception e)
            {
                result = "ERREUR " + e;
                InterregneMod.LOGGER.warn("[playdriver] {} a échoué", current, e);
            }
            if (result == null)
            {
                waited++;
            }
            else
            {
                log("#" + seq + " " + current + " -> " + result);
                current = null;
            }
        }
        flush();
    }

    /** One tick of the current action: its result once done, null while it is still at work. */
    private static String step(final Minecraft mc, final String line)
    {
        final int space = line.indexOf(' ');
        final String verb = (space < 0 ? line : line.substring(0, space)).toLowerCase(Locale.ROOT);
        final String arg = space < 0 ? "" : line.substring(space + 1).trim();
        final String[] a = arg.isEmpty() ? new String[0] : arg.split("\\s+");
        final LocalPlayer player = mc.player;
        switch (verb)
        {
            case "log":
                return "ok";
            case "tuto":
                ClientTutorial.setSuspended(!arg.trim().equals("on"));
                return ClientTutorial.suspended() ? "ok, tuto caché" : "ok, tuto visible";
            case "wait":
                return waited >= Integer.parseInt(a[0]) ? "ok" : null;
            case "connect":
                if (waited == 0)
                {
                    if (mc.level != null)
                    {
                        return "déjà connecté";
                    }
                    ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(arg), new ServerData("essai", arg, ServerData.Type.OTHER),
                      false, null);
                }
                if (mc.player != null && mc.level != null)
                {
                    return "ok, connecté en " + waited + " ticks";
                }
                return waited > 2400 ? "ERREUR connexion trop longue, écran " + describe(mc.screen) : null;
            case "disconnect":
                if (waited == 0 && mc.level != null)
                {
                    mc.level.disconnect();
                    mc.disconnect();
                    mc.setScreen(new TitleScreen());
                }
                return mc.level == null ? "ok" : null;
            case "monde":
                if (waited == 0)
                {
                    if (mc.level != null)
                    {
                        return "ERREUR déjà en jeu";
                    }
                    mc.createWorldOpenFlows().openWorld(arg, () -> mc.setScreen(new TitleScreen()));
                }
                return mc.player != null && mc.level != null ? "ok, en jeu en " + waited + " ticks" : waited > 2400 ? "ERREUR monde trop long, écran " + describe(mc.screen) : null;
            case "geste":
            {
                if (player == null)
                {
                    return "ERREUR pas en jeu";
                }
                final String vise = mc.hitResult instanceof BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                  ? BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(hit.getBlockPos()).getBlock()) + " " + hit.getBlockPos().toShortString()
                      + String.format(Locale.ROOT, " à %.1f", player.getEyePosition().distanceTo(hit.getLocation())) : "rien à portée";
                return "ok geste « " + fr.kodistan.interregne.client.tutorial.GesteHud.affiche() + " » · vise " + vise + " · " + ArbitreTuto.etape();
            }
            case "quit":
                mc.stop();
                return "ok";
            case "say":
                if (player == null)
                {
                    return "ERREUR pas en jeu";
                }
                if (arg.startsWith("/"))
                {
                    player.connection.sendCommand(arg.substring(1));
                }
                else
                {
                    player.connection.sendChat(arg);
                }
                return "ok";
            case "waitchat":
            {
                final String needle = arg.substring(arg.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
                for (int i = chatMark; i < CHAT.size(); i++)
                {
                    if (CHAT.get(i).toLowerCase(Locale.ROOT).contains(needle))
                    {
                        return "ok : " + CHAT.get(i);
                    }
                }
                return waited >= Integer.parseInt(a[0]) ? "ERREUR rien reçu contenant « " + needle + " »" : null;
            }
            case "waitnote":
            {
                final String needle = arg.substring(arg.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
                for (int i = Math.min(previousMark, CHAT.size()); i < CHAT.size(); i++)
                {
                    if (CHAT.get(i).toLowerCase(Locale.ROOT).contains(needle))
                    {
                        return "ok : " + CHAT.get(i);
                    }
                }
                return waited >= Integer.parseInt(a[0]) ? "ERREUR rien reçu contenant « " + needle + " »" : null;
            }
            case "waitscreen":
            {
                final String needle = arg.substring(arg.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
                if (describe(mc.screen).toLowerCase(Locale.ROOT).contains(needle))
                {
                    return "ok : " + describe(mc.screen);
                }
                return waited >= Integer.parseInt(a[0]) ? "ERREUR écran : " + describe(mc.screen) : null;
            }
            case "screen":
                return describe(mc.screen) + " | gui x" + (int) mc.getWindow().getGuiScale() + " " + mc.getWindow().getGuiScaledWidth() + "x"
                         + mc.getWindow().getGuiScaledHeight() + " | " + buttons(mc.screen);
            case "click":
            {
                final Screen screen = mc.screen;
                if (screen instanceof BOScreen bo)
                {
                    final Pane pane = findPane(bo.getWindow(), arg.toLowerCase(Locale.ROOT), Button.class);
                    if (pane != null)
                    {
                        pane.handleClick(pane.getX() + pane.getWidth() / 2.0, pane.getY() + pane.getHeight() / 2.0);
                        return "ok (BlockUI " + pane.getID() + ")";
                    }
                }
                if (screen != null)
                {
                    final int[] at = find(screen, arg);
                    if (at != null)
                    {
                        click(screen, at[0], at[1]);
                        return "ok (" + at[0] + "," + at[1] + ")";
                    }
                }
                return waited >= 40 ? "ERREUR pas de bouton « " + arg + " » sur " + describe(screen) + " | " + buttons(screen) : null;
            }
            case "clicknth":
            {
                final Screen screen = mc.screen;
                final int[] at = screen == null ? null : find(screen, arg.substring(arg.indexOf(' ') + 1), Integer.parseInt(a[0]));
                if (at != null)
                {
                    click(screen, at[0], at[1]);
                    return "ok (" + at[0] + "," + at[1] + ")";
                }
                return waited >= 40 ? "ERREUR pas de bouton n°" + a[0] + " « " + arg + " » sur " + describe(screen) + " | " + buttons(screen) : null;
            }
            case "double":
            {
                final Screen screen = mc.screen;
                if (waited == 0)
                {
                    doubleAt = screen == null ? null : find(screen, arg);
                    if (doubleAt == null)
                    {
                        return "ERREUR pas de bouton « " + arg + " » sur " + describe(screen) + " | " + buttons(screen);
                    }
                    click(screen, doubleAt[0], doubleAt[1]);
                    return null;
                }
                if (waited < 2)
                {
                    return null;
                }
                if (screen != null)
                {
                    click(screen, doubleAt[0], doubleAt[1]);
                }
                return "ok (" + doubleAt[0] + "," + doubleAt[1] + ") ×2";
            }
            case "survol":
                // The mouse stays there (forced), as a hand resting on the desk: what the hover shows can be photographed; « survol » alone lets go
                DevOverrides.hover = a.length < 2 ? null : new int[] {Integer.parseInt(a[0]), Integer.parseInt(a[1])};
                return "ok";
            case "fps":
            {
                if (waited == 0)
                {
                    IMAGES.clear();
                    derniereImage = 0;
                    mesure = true;
                    mc.options.enableVsync().set(false);
                }
                if (waited < Integer.parseInt(a[0]))
                {
                    return null;
                }
                mesure = false;
                final List<Long> tri = IMAGES.stream().sorted(Comparator.reverseOrder()).toList();
                final int pire = Math.max(1, tri.size() / 100);
                return String.format(Locale.ROOT, "%d images, moyenne %.1f fps, 1 %% bas %.1f fps, pire image %.1f ms", tri.size(),
                  1e9 / tri.stream().mapToLong(Long::longValue).average().orElse(1e9), 1e9 / tri.stream().limit(pire).mapToLong(Long::longValue).average().orElse(1e9),
                  tri.isEmpty() ? 0 : tri.get(0) / 1e6);
            }
            case "glisser":
                return glisser(mc, Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]),
                  a.length > 5 ? a[5] : null, a.length > 6 ? a[6] : null);
            case "maintenir":
                return glisser(mc, Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]),
                  a.length > 3 ? a[3] : null, a.length > 4 ? a[4] : null);
            case "scroll":
                if (mc.screen == null)
                {
                    return "ERREUR aucun écran";
                }
                mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -Double.parseDouble(a[0]));
                return "ok";
            case "clickat":
                if (mc.screen == null)
                {
                    return "ERREUR aucun écran";
                }
                click(mc.screen, Integer.parseInt(a[0]), Integer.parseInt(a[1]));
                return "ok";
            case "type":
                if (mc.screen == null)
                {
                    return "ERREUR aucun écran";
                }
                for (final char c : arg.toCharArray())
                {
                    mc.screen.charTyped(c, 0);
                }
                return "ok";
            case "settext":
            {
                if (!(mc.screen instanceof BOScreen bo))
                {
                    return "ERREUR pas une fenêtre BlockUI";
                }
                final Pane field = findPane(bo.getWindow(), a[0].toLowerCase(Locale.ROOT), TextField.class);
                if (field == null)
                {
                    return "ERREUR pas de champ " + a[0];
                }
                ((TextField) field).setText(arg.substring(a[0].length()).trim());
                return "ok";
            }
            case "key":
                if (mc.screen == null)
                {
                    return "ERREUR aucun écran";
                }
                // key <code> [modifiers] : 2 is Ctrl, 1 is Shift, as GLFW hands them to the screen
                final int mods = a.length > 1 ? Integer.parseInt(a[1]) : 0;
                mc.screen.keyPressed(Integer.parseInt(a[0]), 0, mods);
                if (mc.screen != null)
                {
                    mc.screen.keyReleased(Integer.parseInt(a[0]), 0, mods);
                }
                return "ok";
            case "escrevive":
                escapeOnRevive = true;
                return "ok";
            case "tape":
                // A real key press, as GLFW hands it to the game (GLFW code), held three ticks unless told otherwise
                final int tenue = a.length > 1 ? Integer.parseInt(a[1]) : 3;
                if (waited == 0 || waited == tenue)
                {
                    final int code = Integer.parseInt(a[0]);
                    mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, org.lwjgl.glfw.GLFW.glfwGetKeyScancode(code), waited == 0 ? 1 : 0, 0);
                }
                return waited < tenue ? null : "ok";
            case "enfonce", "relache":
            {
                final int code = Integer.parseInt(a[0]);
                mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, org.lwjgl.glfw.GLFW.glfwGetKeyScancode(code), verb.equals("enfonce") ? 1 : 0, 0);
                return "ok";
            }
            case "clicdroit", "molette":
                ((MouseHandlerJoueurAccess) mc.mouseHandler).interregne$onPress(mc.getWindow().getWindow(), verb.equals("molette") ? 2 : 1, arg.equals("on") ? 1 : 0, 0);
                return "ok";
            case "fenetre":
                // What GLFW does when another window takes the focus: the game is told, then every key held is released (relache)
                mc.setWindowActive(arg.equals("on"));
                return "ok";
            case "ecurie":
                fr.kodistan.interregne.client.ecurie.EcurieClient.openForUiShot(arg.trim());
                return "ok";
            case "sorts":
                return player == null ? "ERREUR pas en jeu" : SortsEtat.lire(player);
            case "press":
                for (final KeyMapping mapping : mc.options.keyMappings)
                {
                    if (mapping.getName().contains(arg))
                    {
                        // Held three ticks, as a finger does: some mods watch the key being down, not the click
                        if (waited == 0)
                        {
                            KeyMapping.click(mapping.getKey());
                        }
                        mapping.setDown(waited < 3);
                        return waited < 3 ? null : "ok " + mapping.getName();
                    }
                }
                return "ERREUR touche inconnue";
            case "close":
                if (mc.screen != null)
                {
                    mc.screen.onClose();
                }
                return "ok";
            case "use":
            {
                if (player == null || mc.gameMode == null)
                {
                    return "ERREUR pas en jeu";
                }
                final BlockPos pos = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                final Direction face = a.length > 3 ? Direction.byName(a[3]) : Direction.UP;
                final Vec3 hit = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
                return "ok " + mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
            }
            case "useitem":
                if (player == null || mc.gameMode == null)
                {
                    return "ERREUR pas en jeu";
                }
                return "ok " + mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            case "waitbar":
            {
                final String needle = arg.substring(arg.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
                for (int i = Math.min(barPrevMark, BAR.size()); i < BAR.size(); i++)
                {
                    if (BAR.get(i).toLowerCase(Locale.ROOT).contains(needle))
                    {
                        return "ok : " + BAR.get(i);
                    }
                }
                return waited >= Integer.parseInt(a[0]) ? "ERREUR rien en barre contenant « " + needle + " »" : null;
            }
            case "waitent":
            {
                final String needle = arg.substring(arg.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
                if (mc.level != null)
                {
                    for (final Entity e : mc.level.entitiesForRendering())
                    {
                        if (e.isAlive() && (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().contains(needle)
                                              || e.getDisplayName().getString().toLowerCase(Locale.ROOT).contains(needle)))
                        {
                            return String.format(Locale.ROOT, "ok : %s en %.0f %.0f %.0f", e.getDisplayName().getString(), e.getX(), e.getY(), e.getZ());
                        }
                    }
                }
                return waited >= Integer.parseInt(a[0]) ? "ERREUR aucune entité « " + needle + " »" : null;
            }
            case "caravane":
            {
                if (player == null || mc.level == null)
                {
                    return "ERREUR pas en jeu";
                }
                if (waited == 0)
                {
                    SUIVI.clear();
                    SUIVI.add("tick;type;id;x;y;z;yaw");
                }
                Entity guide = null;
                for (final Entity e : mc.level.entitiesForRendering())
                {
                    final String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
                    final String role = e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse && e.getName().getString().startsWith("Caravane") ? "cheval"
                                          : type.equals("conducteur") || type.equals("escorte") ? type : type.contains("cart") && !type.contains("minecart") ? "charrette" : null;
                    if (role != null)
                    {
                        SUIVI.add(String.format(Locale.ROOT, "%d;%s;%d;%.4f;%.4f;%.4f;%.2f", waited, role, e.getId(), e.getX(), e.getY(), e.getZ(), e.getYRot()));
                        guide = role.equals("cheval") ? e : guide;
                    }
                }
                if (guide != null && waited % 60 == 0)
                {
                    player.connection.sendCommand(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f", guide.getX(), guide.getY() + 14, guide.getZ()));
                }
                if (waited < Integer.parseInt(a[0]))
                {
                    return null;
                }
                try
                {
                    Files.write(dir().resolve(a[1] + ".csv"), SUIVI, StandardCharsets.UTF_8);
                }
                catch (final IOException e)
                {
                    return "ERREUR " + e.getMessage();
                }
                return "ok " + (SUIVI.size() - 1) + " positions";
            }
            case "useent":
            {
                if (player == null || mc.gameMode == null || mc.level == null)
                {
                    return "ERREUR pas en jeu";
                }
                final String needle = arg.toLowerCase(Locale.ROOT);
                final Entity target = mc.level.getEntities(player, player.getBoundingBox().inflate(6), e -> e.isAlive()
                                                     && (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().contains(needle)
                                                           || e.getDisplayName().getString().toLowerCase(Locale.ROOT).contains(needle)))
                                        .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                if (target == null)
                {
                    return "ERREUR aucune entité « " + arg + " » à 6 blocs";
                }
                final Vec3 at = target.getBoundingBox().getCenter();
                final net.minecraft.world.phys.EntityHitResult hit = new net.minecraft.world.phys.EntityHitResult(target, at);
                net.minecraft.world.InteractionResult result = mc.gameMode.interactAt(player, target, hit, InteractionHand.MAIN_HAND);
                if (!result.consumesAction())
                {
                    result = mc.gameMode.interact(player, target, InteractionHand.MAIN_HAND);
                }
                player.swing(InteractionHand.MAIN_HAND);
                return "ok " + result + " " + target.getDisplayName().getString() + " #" + target.getId();
            }
            case "mine":
            {
                if (player == null || mc.gameMode == null || mc.level == null)
                {
                    return "ERREUR pas en jeu";
                }
                final BlockPos pos = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                if (waited == 0)
                {
                    mc.gameMode.startDestroyBlock(pos, Direction.UP);
                }
                else if (!mc.level.getBlockState(pos).isAir())
                {
                    mc.gameMode.continueDestroyBlock(pos, Direction.UP);
                }
                player.swing(InteractionHand.MAIN_HAND);
                if (mc.level.getBlockState(pos).isAir())
                {
                    return "ok cassé (côté client) en " + waited + " ticks";
                }
                if (waited >= 200)
                {
                    mc.gameMode.stopDestroyBlock();
                    return "ok pas cassé en 200 ticks : " + mc.level.getBlockState(pos);
                }
                return null;
            }
            case "hit":
            {
                if (player == null || mc.gameMode == null || mc.level == null)
                {
                    return "ERREUR pas en jeu";
                }
                final Entity target = mc.level.getEntities(player, player.getBoundingBox().inflate(4.5), e -> e.isAlive() && e.isPickable()
                                                     && (arg.isEmpty() || BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().contains(arg)))
                                        .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                if (target == null)
                {
                    return "ERREUR aucune cible";
                }
                mc.gameMode.attack(player, target);
                player.swing(InteractionHand.MAIN_HAND);
                return "ok " + BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()) + " #" + target.getId();
            }
            case "slot":
                if (player == null)
                {
                    return "ERREUR pas en jeu";
                }
                player.getInventory().selected = Integer.parseInt(a[0]);
                player.connection.send(new ServerboundSetCarriedItemPacket(player.getInventory().selected));
                return "ok " + player.getMainHandItem();
            case "look":
                if (player == null)
                {
                    return "ERREUR pas en jeu";
                }
                player.setYRot(Float.parseFloat(a[0]));
                player.setXRot(Float.parseFloat(a[1]));
                return "ok";
            case "sneak":
                mc.options.keyShift.setDown(arg.equals("on"));
                return "ok";
            case "walk":
                mc.options.keyUp.setDown(waited < Integer.parseInt(a[0]));
                return waited >= Integer.parseInt(a[0]) ? "ok" : null;
            case "liste":
                // The player list is drawn as long as its key is down
                mc.options.keyPlayerList.setDown(true);
                if (waited < 4)
                {
                    return null;
                }
                mc.options.keyPlayerList.setDown(false);
                // fall through: the frame just drawn still shows it
            case "shot":
            {
                final Path file = dir().resolve("out").resolve(arg + ".png");
                try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
                {
                    Files.createDirectories(file.getParent());
                    image.writeToFile(file);
                }
                catch (final IOException e)
                {
                    return "ERREUR " + e.getMessage();
                }
                return "ok " + file;
            }
            case "taille":
            {
                // taille <largeur> <hauteur> <échelle>: the window a later « shot » is taken at
                ArrierePlan.redimensionner(mc.getWindow().getWindow(), Integer.parseInt(a[0]), Integer.parseInt(a[1]));
                mc.options.guiScale().set(Integer.parseInt(a[2]));
                mc.resizeDisplay();
                return "ok";
            }
            case "vue":
                return !fr.kodistan.interregne.client.camera.AerialCamera.active() ? "pas de vue aérienne, écran " + describe(mc.screen)
                  : String.format(Locale.ROOT, "lacet %.1f inclinaison %.1f recul %.1f, écran %s", net.minecraft.util.Mth.wrapDegrees(fr.kodistan.interregne.client.camera.AerialCamera.yaw()),
                    fr.kodistan.interregne.client.camera.AerialCamera.pitch(), fr.kodistan.interregne.client.camera.AerialCamera.distance(), describe(mc.screen));
            // Attend que les 49 chunks autour du joueur soient chez lui (400 ticks au plus) : ce que la vue lui a pris lui est rendu
            case "sol":
            {
                int la = 0;
                for (int i = 0; i < 49; i++)
                {
                    la += mc.level.getChunkSource().hasChunk(player.chunkPosition().x + i % 7 - 3, player.chunkPosition().z + i / 7 - 3) ? 1 : 0;
                }
                return la == 49 || waited >= 400 ? String.format(Locale.ROOT, "%s : %d/49 chunks autour du joueur après %d ticks", la == 49 ? "ok" : "ERREUR", la, waited) : null;
            }
            case "survoler":
            {
                if (!AerialCamera.active())
                {
                    return "ERREUR pas de vue aérienne";
                }
                final double pas = AerialCamera.distance() * 0.9 / 20;
                AerialCamera.move(Double.parseDouble(a[0]) * pas, Double.parseDouble(a[1]) * pas, 0.05);
                if (waited < Integer.parseInt(a[2]))
                {
                    return null;
                }
                final net.minecraft.world.level.ChunkPos sous = AerialCamera.foyer();
                int la = 0;
                for (int i = 0; i < 49; i++)
                {
                    la += mc.level.getChunkSource().hasChunk(sous.x + i % 7 - 3, sous.z + i / 7 - 3) ? 1 : 0;
                }
                return String.format(Locale.ROOT, "vue sur le chunk %d %d, à %d chunks du joueur, %d/49 chunks autour, sol du joueur %s", sous.x, sous.z,
                  sous.getChessboardDistance(player.chunkPosition()), la, mc.level.getChunkSource().hasChunk(player.chunkPosition().x, player.chunkPosition().z) ? "là" : "absent");
            }
            case "state":
                if (player == null)
                {
                    return "hors jeu, écran " + describe(mc.screen);
                }
                return String.format(Locale.ROOT, "%s pos %.1f %.1f %.1f, vie %.1f%s, %s, %s, main %s, vue %s, écran %s", player.getName().getString(), player.getX(),
                  player.getY(), player.getZ(), player.getHealth(), player.isDeadOrDying() ? " (MORT)" : "", mc.gameMode == null ? "?" : mc.gameMode.getPlayerMode(),
                  player.level().dimension().location(), player.getMainHandItem(), mc.options.getCameraType(), describe(mc.screen));
            case "inv":
            {
                if (player == null)
                {
                    return "ERREUR pas en jeu";
                }
                final StringBuilder sb = new StringBuilder();
                for (int i = 0; i < player.getInventory().getContainerSize(); i++)
                {
                    final ItemStack stack = player.getInventory().getItem(i);
                    if (!stack.isEmpty())
                    {
                        sb.append(i).append('=').append(stack.getCount()).append(' ').append(BuiltInRegistries.ITEM.getKey(stack.getItem())).append("; ");
                    }
                }
                return sb.toString();
            }
            default:
                return "ERREUR action inconnue : " + verb;
        }
    }

    /**
     * One tick of « glisser » / « maintenir »: the button goes down on the first tick, the mouse (forced, as the screens read it)
     * moves a step each tick, the button comes up after {@code duree} ticks. {@code bouton}: « droit » for the right button,
     * anything else (or nothing) for the left; {@code nom}: six images taken along the way.
     */
    private static String glisser(final Minecraft mc, final int x1, final int y1, final int x2, final int y2, final int duree, final String bouton,
      final String nom)
    {
        final Screen screen = mc.screen;
        if (screen == null)
        {
            return "ERREUR aucun écran";
        }
        // A name alone in fifth place is not a button
        final boolean droit = "droit".equals(bouton);
        final boolean milieu = "milieu".equals(bouton);
        final String images = droit || milieu || bouton == null || "gauche".equals(bouton) ? nom : bouton;
        final int b = droit ? 1 : milieu ? 2 : 0;
        final int n = Math.max(1, duree);
        final double t = Math.min(1, waited / (double) n);
        final int x = (int) Math.round(x1 + (x2 - x1) * t);
        final int y = (int) Math.round(y1 + (y2 - y1) * t);
        if (waited == 0)
        {
            avantGlisser = DevOverrides.hover;
            DevOverrides.hover = new int[] {x1, y1};
            screen.mouseClicked(x1, y1, b);
            return null;
        }
        final int[] avant = DevOverrides.hover;
        DevOverrides.hover = new int[] {x, y};
        if (avant != null && (avant[0] != x || avant[1] != y))
        {
            screen.mouseDragged(x, y, b, x - avant[0], y - avant[1]);
        }
        if (images != null && waited % Math.max(1, n / 6) == 0 && waited / Math.max(1, n / 6) <= 6)
        {
            final Path file = dir().resolve("out").resolve(images + "-" + waited / Math.max(1, n / 6) + ".png");
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget()))
            {
                Files.createDirectories(file.getParent());
                image.writeToFile(file);
            }
            catch (final IOException e)
            {
                log("[glisser] image " + file + " : " + e.getMessage());
            }
        }
        if (waited < n)
        {
            return null;
        }
        screen.mouseReleased(x2, y2, b);
        DevOverrides.hover = avantGlisser;
        avantGlisser = null;
        return "ok (" + x1 + "," + y1 + ") → (" + x2 + "," + y2 + ") en " + n + " ticks" + (images != null ? ", images " + images + "-1 à 6" : "");
    }

    private static int[] find(final Screen screen, final String label)
    {
        return find(screen, label, 1);
    }

    /** The middle of the nth enabled button whose label contains {@code label}, painted buttons first. */
    private static int[] find(final Screen screen, final String label, final int nth)
    {
        final String needle = label.toLowerCase(Locale.ROOT);
        int left = nth;
        for (final Seen seen : lastFrame)
        {
            if (seen.enabled() && seen.label() != null && seen.label().toLowerCase(Locale.ROOT).contains(needle) && --left == 0)
            {
                return new int[] {seen.x() + seen.w() / 2, seen.y() + seen.h() / 2};
            }
        }
        if (nth > 1)
        {
            return null;
        }
        for (final GuiEventListener child : screen.children())
        {
            if (child instanceof AbstractWidget widget && widget.active && widget.visible
                  && widget.getMessage().getString().toLowerCase(Locale.ROOT).contains(needle))
            {
                return new int[] {widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2};
            }
        }
        return null;
    }

    /** The first visible, enabled pane of that type (and its sub-panes) whose id or text contains the needle. */
    private static Pane findPane(final Pane pane, final String needle, final Class<? extends Pane> type)
    {
        if (!pane.isVisible())
        {
            return null;
        }
        if (type.isInstance(pane) && pane.isEnabled() && (pane.getID().toLowerCase(Locale.ROOT).contains(needle)
              || pane instanceof AbstractTextElement text && text.getTextAsString().toLowerCase(Locale.ROOT).contains(needle)))
        {
            return pane;
        }
        if (pane instanceof View view)
        {
            for (final Pane child : view.getChildren())
            {
                final Pane found = findPane(child, needle, type);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void describePanes(final Pane pane, final StringBuilder sb)
    {
        if (!pane.isVisible())
        {
            return;
        }
        if (pane instanceof Button || pane instanceof TextField)
        {
            final String text = pane instanceof AbstractTextElement t ? t.getTextAsString() : "";
            sb.append(pane.isEnabled() ? "{" : "(").append(pane.getID()).append(text.isEmpty() ? "" : ":" + text).append(pane.isEnabled() ? "} " : ") ");
        }
        if (pane instanceof View view)
        {
            for (final Pane child : view.getChildren())
            {
                describePanes(child, sb);
            }
        }
    }

    private static void click(final Screen screen, final int x, final int y)
    {
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    private static String buttons(final Screen screen)
    {
        final StringBuilder sb = new StringBuilder();
        for (final Seen seen : lastFrame)
        {
            sb.append(seen.enabled() ? "[" : "(").append(seen.label()).append(seen.enabled() ? "]" : ")").append('@').append(seen.x() + seen.w() / 2)
              .append(',').append(seen.y() + seen.h() / 2).append(' ');
        }
        if (screen instanceof BOScreen bo)
        {
            describePanes(bo.getWindow(), sb);
        }
        if (screen != null)
        {
            for (final GuiEventListener child : screen.children())
            {
                if (child instanceof AbstractWidget widget && widget.visible)
                {
                    sb.append(widget.active ? "<" : "(").append(widget.getMessage().getString()).append(widget.active ? ">" : ")").append('@')
                      .append(widget.getX() + widget.getWidth() / 2).append(',').append(widget.getY() + widget.getHeight() / 2).append(' ');
                }
            }
        }
        return sb.toString().trim();
    }

    private static String describe(final Screen screen)
    {
        return screen == null ? "aucun" : screen.getClass().getSimpleName() + " « " + screen.getTitle().getString() + " »";
    }

    private static void log(final String line)
    {
        OUT.add(ticks + " " + line);
    }

    private static void readInbox()
    {
        final Path inbox = dir().resolve("inbox.txt");
        if (!Files.exists(inbox))
        {
            return;
        }
        try
        {
            for (final String line : Files.readAllLines(inbox, StandardCharsets.UTF_8))
            {
                if (!line.isBlank() && !line.trim().startsWith("#"))
                {
                    QUEUE.add(line);
                }
            }
            Files.delete(inbox);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[playdriver] inbox illisible", e);
        }
    }

    private static void flush()
    {
        if (OUT.isEmpty())
        {
            return;
        }
        try
        {
            Files.writeString(dir().resolve("outbox.txt"), String.join("\n", OUT) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
              StandardOpenOption.APPEND);
            OUT.clear();
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.warn("[playdriver] outbox", e);
        }
    }
}
