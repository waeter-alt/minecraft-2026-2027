package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * The tutorial outside screens, as a GUI layer of its own (so {@code InterregneHud}, which another chantier changes, is
 * untouched): the step's card on the left edge, the arrow on the screen's edge when the target is out of sight, and the
 * end message.
 * <p>
 * Everything is in GUI units and follows the GUI scale. Outside screens the mouse belongs to the game: nothing here can be
 * clicked, so the card says how to skip with the command, and the end message closes by itself.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TutorialHud
{
    private static final int CARD_MAX_W = 120;
    private static final int CARD_MIN_W = 84;
    private static final int PAD        = 5;
    private static final int LINE       = 10;
    private static final int ICON       = 16;
    private static final int EDGE_ARROW = 22;
    private static final int EDGE_MARGIN = 22;
    /** Room kept between the edge arrow (or its distance) and the step's card or the key hints. */
    private static final int CARD_CLEAR = 4;
    /**
     * The key hints InterregneHud glues to the right edge at mid-height (Diplomacy, then the Skill Tree when its mod is
     * there), mirrored here so the edge arrow keeps off them: their mapping name, their scale on a big GUI, and their
     * widest tab (4 + the widest keycap + 1 + icon 16 + 2), 20 high, 2 apart.
     */
    private static final String SKILL_TREE_KEY = "key.puffish_skills.open";
    private static final double HINTS_SCREEN_SIZE = 1.95;
    private static final int HINTS_MAX_W = 4 + 52 + 5 + 1 + 16 + 2;
    private static final int HINTS_TAB_H = 20;
    private static final int HINTS_GAP = 2;
    private static final int HALO       = 0xB0000000;
    private static final int FIN_MAX_W  = 220;
    private static final int GOLD       = 0xFFFFC940;
    private static final int GOLD_EDGE  = 0xFF6B4A00;
    private static final String SKIP_LINE = "Passer : /tuto passer";

    @Nullable
    private static Method cityZone;
    private static boolean cityZoneLooked;

    private TutorialHud()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial"), TutorialHud::render);
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null || !ClientTutorial.showing())
        {
            return;
        }
        final Font font = minecraft.font;
        final int width = graphics.guiWidth();
        final int height = graphics.guiHeight();
        if (Guides.finShowing())
        {
            fin(graphics, font, width, minecraft);
            return;
        }
        final Guides.Card card = Guides.card();
        final int[] cardBox = card == null ? null : card(graphics, font, width, height, card);
        final BlockPos target = Guides.worldTarget();
        if (target != null)
        {
            final List<int[]> obstacles = new ArrayList<>();
            if (cardBox != null)
            {
                obstacles.add(cardBox);
            }
            obstacles.add(keyHintsBox(minecraft, width, height));
            edgeArrow(graphics, font, width, height, minecraft, WorldArrows.arrowPoint(target), obstacles);
        }
    }

    // --- The step's card ---

    /**
     * Draws the card and returns where it is ({@code left, top, right, bottom}), for the edge arrow to keep off it.
     */
    private static int[] card(final GuiGraphics graphics, final Font font, final int width, final int height, final Guides.Card card)
    {
        final int cw = Math.min(width - 8, Math.max(CARD_MIN_W, Math.min(CARD_MAX_W, width / 3)));
        final int textW = cw - 2 * PAD;
        final List<FormattedCharSequence> action = font.split(Component.literal(card.action()), textW);
        final List<FormattedCharSequence> status = card.status() == null ? List.of() : font.split(Component.literal(card.status()), textW);
        final TutorialSyncPayload state = ClientTutorial.state();
        final int caisses = state == null ? 0 : state.caisses();
        final List<FormattedCharSequence> crates = caisses <= 0 ? List.of()
          : font.split(Component.literal(caisses + (caisses > 1 ? " caisses en attente" : " caisse en attente") + " : fais de la place dans l'entrepôt."), textW);
        final List<FormattedCharSequence> skip = font.split(Component.literal(SKIP_LINE), textW);

        final int headH = Math.max(ICON, 2 * LINE);
        final int ch = PAD + headH + 3 + (action.size() + status.size() + crates.size()) * LINE + 2 + skip.size() * LINE + PAD - 2;
        final int x = 4;
        final int y = Math.max(4, (height - ch) / 2);

        InterregneHud.roundedPlate(graphics, x, y, x + cw, y + ch, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        graphics.renderItem(card.icon(), x + PAD, y + PAD);
        final int tx = x + PAD + ICON + 4;
        final int tw = x + cw - PAD - tx;
        graphics.drawString(font, Ui.fit(font, "Étape " + ClientTutorial.number(card.etape()) + "/" + ClientTutorial.total(), tw), tx, y + PAD, Palette.MUTED, false);
        graphics.drawString(font, Ui.fit(font, card.title(), tw), tx, y + PAD + LINE, Palette.INK, false);
        int ly = y + PAD + headH + 3;
        for (final FormattedCharSequence line : action)
        {
            graphics.drawString(font, line, x + PAD, ly, Palette.INK, false);
            ly += LINE;
        }
        for (final FormattedCharSequence line : status)
        {
            graphics.drawString(font, line, x + PAD, ly, Palette.AMBER_TEXT, false);
            ly += LINE;
        }
        for (final FormattedCharSequence line : crates)
        {
            graphics.drawString(font, line, x + PAD, ly, Palette.RED, false);
            ly += LINE;
        }
        ly += 2;
        for (final FormattedCharSequence line : skip)
        {
            graphics.drawString(font, line, x + PAD, ly, Palette.MUTED, false);
            ly += LINE;
        }
        return new int[] {x, y, x + cw, y + ch};
    }

    // --- The arrow on the screen's edge ---

    private static void edgeArrow(final GuiGraphics graphics, final Font font, final int width, final int height, final Minecraft minecraft, final Vec3 target,
      final List<int[]> obstacles)
    {
        final Camera camera = minecraft.gameRenderer.getMainCamera();
        final Vec3 eye = camera.getPosition();
        final Vec3 d = target.subtract(eye);
        final double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        final float yawTo = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        final float pitchTo = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        final float dyaw = Mth.wrapDegrees(yawTo - camera.getYRot());
        final float dpitch = pitchTo - camera.getXRot();
        final double vfov = minecraft.options.fov().get();
        final double aspect = (double) width / Math.max(1, height);
        final double hfov = Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(vfov / 2)) * aspect));
        if (Math.abs(dyaw) < hfov / 2 * 0.85 && Math.abs(dpitch) < vfov / 2 * 0.85)
        {
            // In sight: the arrow in the world shows it
            return;
        }
        // On screen: right for a target to the right, down for one below; behind, straight to the side it is closer to
        final double sx = Math.abs(dyaw) > 90 ? Math.signum(dyaw) : Math.sin(Math.toRadians(dyaw));
        final double sy = Math.abs(dyaw) > 90 ? 0 : Mth.clamp(dpitch / 90.0, -1, 1);
        final double angle = Math.atan2(sy, sx == 0 && sy == 0 ? 1 : sx);
        final double cos = Math.cos(angle);
        final double sin = Math.sin(angle);
        final double halfW = width / 2.0 - EDGE_MARGIN;
        final double halfH = height / 2.0 - EDGE_MARGIN;
        final double t = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : halfW / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : halfH / Math.abs(sin));
        final float cx = (float) (width / 2.0 + cos * t);
        float cy = (float) (height / 2.0 + sin * t);
        final String distance = Math.round(Math.sqrt(horizontal * horizontal + d.y * d.y)) + " blocs";
        final int dw = font.width(distance);
        int[] label = label(cx, cy, cos, sin, dw, width, height);
        for (final int[] box : obstacles)
        {
            if (hits(arrowBox(cx, cy), box) || hits(label, box))
            {
                // The card holds the left edge at mid-height, the key hints the right one: the arrow slides along the
                // edge, just above or below
                final float half = EDGE_ARROW / 2f + 3 + CARD_CLEAR;
                final float above = box[1] - half;
                final float below = box[3] + half;
                final boolean aboveFits = above >= EDGE_MARGIN / 2f;
                final boolean belowFits = below <= height - EDGE_MARGIN / 2f;
                cy = aboveFits && (!belowFits || Math.abs(cy - above) <= Math.abs(cy - below)) ? above : belowFits ? below : cy;
                label = label(cx, cy, cos, sin, dw, width, height);
            }
        }
        final float bounce = 2 * (0.5f + 0.5f * Mth.sin(System.currentTimeMillis() / 160f));
        // A dark halo under the gold, so the arrow reads on a bright sky, sand or a parchment alike
        Overlay.arrow(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW + 4, (float) angle, HALO, HALO);
        Overlay.arrow(graphics, cx + (float) cos * bounce, cy + (float) sin * bounce, EDGE_ARROW, (float) angle, GOLD, GOLD_EDGE);
        graphics.fill(label[0], label[1], label[2], label[3], HALO);
        graphics.drawString(font, distance, label[0] + 2, label[1] + 2, GOLD, false);
    }

    /**
     * The distance's box ({@code left, top, right, bottom}, its 2 px of dark padding included): on the inner side of the
     * arrow, toward the centre, always on screen, and far enough that it never runs under the arrow, whatever its length.
     */
    private static int[] label(final float cx, final float cy, final double cos, final double sin, final int dw, final int width, final int height)
    {
        // Half the arrow with its halo, then the half-box of the label plus 2 px, on each axis: going toward the centre,
        // the first axis cleared is enough
        final double arrowHalf = EDGE_ARROW / 2.0 + 2;
        final double clearX = arrowHalf + dw / 2.0 + 2 + 2;
        final double clearY = arrowHalf + 6.5 + 2;
        final double k = Math.min(Math.abs(cos) < 1e-4 ? Double.MAX_VALUE : clearX / Math.abs(cos), Math.abs(sin) < 1e-4 ? Double.MAX_VALUE : clearY / Math.abs(sin));
        final int lx = Mth.clamp((int) Math.round(cx - cos * k) - dw / 2, 2, width - dw - 2);
        final int ly = Mth.clamp((int) Math.round(cy - sin * k) - 4, 2, height - 10);
        return new int[] {lx - 2, ly - 2, lx + dw + 2, ly + 9};
    }

    /**
     * Where InterregneHud's key hints sit ({@code left, top, right, bottom}, in GUI units), as wide as their widest
     * possible keycap.
     */
    private static int[] keyHintsBox(final Minecraft minecraft, final int width, final int height)
    {
        boolean skillTree = false;
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            if (SKILL_TREE_KEY.equals(mapping.getName()))
            {
                skillTree = true;
                break;
            }
        }
        final int tabs = skillTree ? 2 : 1;
        final double guiScale = minecraft.getWindow().getGuiScale();
        final double scale = guiScale > 2 ? HINTS_SCREEN_SIZE / guiScale : 1;
        final double stack = (tabs * HINTS_TAB_H + (tabs - 1) * HINTS_GAP) * scale;
        final int left = (int) Math.floor(width - HINTS_MAX_W * scale);
        final int top = (int) Math.floor(height / 2.0 - stack / 2 - scale);
        return new int[] {left, top, width, (int) Math.ceil(top + stack + 2 * scale)};
    }

    /**
     * The arrow's box, its bounce and halo included.
     */
    private static int[] arrowBox(final float cx, final float cy)
    {
        final int r = EDGE_ARROW / 2 + 2 + 2;
        return new int[] {Math.round(cx) - r, Math.round(cy) - r, Math.round(cx) + r, Math.round(cy) + r};
    }

    private static boolean hits(final int[] a, final int[] box)
    {
        return a[0] < box[2] + CARD_CLEAR && box[0] - CARD_CLEAR < a[2] && a[1] < box[3] + CARD_CLEAR && box[1] - CARD_CLEAR < a[3];
    }

    // --- The end message ---

    private static void fin(final GuiGraphics graphics, final Font font, final int width, final Minecraft minecraft)
    {
        final int bw = Math.min(FIN_MAX_W, width - 16);
        final List<String> paragraphs = new ArrayList<>();
        paragraphs.add("Bravo : ta colonie est lancée, le tuto est fini.");
        // Brouillon (fiche tutoriel-1) : la seule phrase d'envie, sans rien décrire de la cité ni montrer le chemin
        final String direction = cityDirection(minecraft);
        paragraphs.add(direction == null ? "Pense à aller visiter la cité impériale." : "Pense à aller visiter la cité impériale, " + direction + ".");
        final List<FormattedCharSequence> lines = new ArrayList<>();
        for (final String paragraph : paragraphs)
        {
            lines.addAll(font.split(Component.literal(paragraph), bw - 2 * PAD - 2));
        }
        final int bh = PAD + 1 + lines.size() * LINE + PAD - 1;
        final int x = (width - bw) / 2;
        final int y = 28;
        InterregneHud.roundedPlate(graphics, x, y, x + bw, y + bh, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        int ly = y + PAD + 1;
        for (final FormattedCharSequence line : lines)
        {
            graphics.drawString(font, line, x + (bw - font.width(line)) / 2, ly, Palette.INK, false);
            ly += LINE;
        }
    }

    /**
     * Where the imperial city lies from the player, as one of 8 points of the compass (« au nord-est »), or null when its
     * zone is unknown (only {@code /interregne musique cite definir} sets it), in another dimension, or around the player.
     * Only the direction: no distance, no path (Duncan, 2026-12-11).
     */
    @Nullable
    static String cityDirection(final Minecraft minecraft)
    {
        final CityZone zone = cityZone();
        if (zone == null || minecraft.player == null || minecraft.level == null
              || !zone.dimension().equals(minecraft.level.dimension().location().toString()))
        {
            return null;
        }
        final double px = minecraft.player.getX();
        final double pz = minecraft.player.getZ();
        if (zone.contains(zone.dimension(), px, pz, false))
        {
            return null;
        }
        final double[] bounds = zone.bounds();
        return compass((bounds[0] + bounds[2]) / 2 - px, (bounds[1] + bounds[3]) / 2 - pz);
    }

    /**
     * The point of the compass of a horizontal direction: north is -z, east is +x.
     */
    static String compass(final double dx, final double dz)
    {
        final double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        final int sector = Math.floorMod((int) Math.round(degrees / 45.0), 8);
        return switch (sector)
        {
            case 0 -> "au nord";
            case 1 -> "au nord-est";
            case 2 -> "à l'est";
            case 3 -> "au sud-est";
            case 4 -> "au sud";
            case 5 -> "au sud-ouest";
            case 6 -> "à l'ouest";
            default -> "au nord-ouest";
        };
    }

    /**
     * The city's zone the music already knows ({@code ClientMusic.cityZone()}, package-private: read by reflection rather
     * than touching the music's class for one getter).
     */
    @Nullable
    private static CityZone cityZone()
    {
        if (!cityZoneLooked)
        {
            cityZoneLooked = true;
            try
            {
                cityZone = ClientMusic.class.getDeclaredMethod("cityZone");
                cityZone.setAccessible(true);
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : zone de la cité illisible, la bulle de fin ne donnera pas de direction", e);
                cityZone = null;
            }
        }
        if (cityZone == null)
        {
            return null;
        }
        try
        {
            return (CityZone) cityZone.invoke(null);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }
}
