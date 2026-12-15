package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.parts.ItemClientParts;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.mixin.client.GuiSubtitlesAccessor;
import fr.kodistan.interregne.mixin.client.SubtitleOverlayAccessor;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.SubtitleOverlay;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * The PvP HUD (mod/docs/mode-pvp.md, 6.1), drawn only in an arena, where the mod's own HUD hides: the arena's name in big
 * at the entry, the announcements, the kill feed under the vanilla effect icons, the streak bottom right, the active
 * bonuses and the session's Influence top left (above the crosshair while a gain is shown). The vanilla HUD stays.
 * <p>
 * The small elements keep the size they have at GUI scale 2 above it, like the mod's HUD; the big texts are sized in
 * GUI scale too, never smaller than a floor in screen pixels, and never wider than 90 % of the screen.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ArenaHudLayer
{
    private static final ResourceLocation INFLUENCE_ICON = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/hud_influence.png");

    private static final int GOLD = 0xFFFFC940;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFF9A9A9A;
    private static final int LOW = 0xFFFF5555;
    private static final int ENEMY = 0xFFFF6B5A;

    private static final int PLATE = 0xC0181410;
    private static final int PLATE_EDGE = 0xFF000000;
    private static final int PLATE_LIGHT = 0xFF4A3B2A;
    private static final int FEED_BACK = 0xB0000000;
    private static final int BAT_ORANGE = 0xFFFF9A1F;
    private static final int BAT_EMPTY = 0x60000000;
    private static final int BAT_RED_TICKS = 100;
    private static final int BAT_RADIUS = 11;
    private static final int BAT_DOTS = 72;

    /** On screen, the size the small elements have at GUI scale 2. */
    private static final double SCREEN_SIZE = 1.95;
    private static final int MARGIN = 6;
    private static final int PLATE_HEIGHT = 16;
    private static final int ICON = 12;
    private static final int FEED_LINE = 12;
    private static final int FEED_ICON = 10;
    /** Longest name a Minecraft account can have: never cut. Longer (a test name) is cut to this width. */
    private static final String LONGEST_NAME = "WWWWWWWWWWWWWWWW";
    /** Big texts: the title's and the line under it's text scale, in GUI pixels, and their floor in screen pixels. */
    private static final float TITLE_SCALE = 2.5F;
    private static final float SUBTITLE_SCALE = 1F;
    private static final float TITLE_MIN_PIXELS = 40F;
    private static final float SUBTITLE_MIN_PIXELS = 18F;
    /**
     * Out of production, the Particular mod writes a debug count at the top left of the screen, down to this GUI y: the
     * top left column starts under it in a dev client, so captures show it whole. Players never see that count.
     */
    private static final int DEV_OVERLAY_BOTTOM = 24;

    private ArenaHudLayer()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_hud"), ArenaHudLayer::render);
    }

    /** The pure part of the layout, tested without a client (ArenaFeedLayoutTest). */
    static final class Layout
    {
        /** Where Minecraft draws the effect icons: a row of beneficial ones, under it a row of harmful ones. */
        static final int EFFECT_TOP = 1;
        static final int EFFECT_DEMO_SHIFT = 15;
        static final int EFFECT_ROW = 26;
        static final int EFFECT_ICON = 24;
        static final int GAP = 3;
        static final long FEED_MS = 6000;
        static final int FEED_LINES = 5;

        private Layout()
        {
        }

        /**
         * The GUI y under the vanilla effect icons: 0 without any. Minecraft puts the harmful row under the beneficial
         * row's place even when no beneficial effect is shown.
         */
        static int effectsBottom(final boolean beneficial, final boolean harmful, final boolean demo)
        {
            if (!beneficial && !harmful)
            {
                return 0;
            }
            return EFFECT_TOP + (demo ? EFFECT_DEMO_SHIFT : 0) + (harmful ? EFFECT_ROW : 0) + EFFECT_ICON;
        }

        /** The GUI y where the kill feed starts. */
        static int feedTop(final boolean beneficial, final boolean harmful, final boolean demo, final int margin)
        {
            final int bottom = effectsBottom(beneficial, harmful, demo);
            return bottom == 0 ? margin : bottom + GAP;
        }

        /**
         * The lines of the kill feed: the last {@link #FEED_LINES} shown events younger than {@link #FEED_MS}, newest
         * first.
         *
         * @param events oldest first
         */
        static <T> List<T> feed(final List<T> events, final ToLongFunction<T> receivedAt, final Predicate<T> shown, final long now)
        {
            final List<T> lines = new ArrayList<>();
            for (int i = events.size() - 1; i >= 0 && lines.size() < FEED_LINES; i--)
            {
                final T event = events.get(i);
                if (shown.test(event) && now - receivedAt.applyAsLong(event) < FEED_MS)
                {
                    lines.add(event);
                }
            }
            return lines;
        }

        /** Below this luminance (0 to 1), a camp colour is lost on the feed's dark background. */
        static final float MIN_LUMINANCE = 0.62F;

        /**
         * A camp colour that reads on the feed's dark background: a dark one is mixed with white until it is light
         * enough, a light one stays as it is (the text shadow outlines it).
         */
        static int readable(final int rgb)
        {
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            final float luminance = luminance(r, g, b);
            if (luminance < MIN_LUMINANCE)
            {
                // The share of white that brings the luminance up to the floor
                final float t = (MIN_LUMINANCE - luminance) / (1F - luminance);
                r = Math.round(r + (255 - r) * t);
                g = Math.round(g + (255 - g) * t);
                b = Math.round(b + (255 - b) * t);
            }
            return 0xFF000000 | r << 16 | g << 8 | b;
        }

        static float luminance(final int r, final int g, final int b)
        {
            return (0.2126F * r + 0.7152F * g + 0.0722F * b) / 255F;
        }

        /** The kill feed shows streaks from this many kills in a row, as the announcements do. */
        static final int FEED_STREAK = 3;

        /** Opacity of a big text shown for {@code total} ms, fading out over its last {@code fade} ms. */
        static float alpha(final long elapsed, final long total, final long fade)
        {
            if (elapsed < 0 || elapsed >= total)
            {
                return 0F;
            }
            return Math.min(1F, (total - elapsed) / (float) fade);
        }

        /** The zoom of a big text coming in: from 1.6 times its size down to its size. */
        static float zoom(final long elapsed, final long zoomMs)
        {
            if (elapsed >= zoomMs)
            {
                return 1F;
            }
            final float t = Math.max(0F, elapsed) / (float) zoomMs;
            return 1F + 0.6F * (1F - t) * (1F - t);
        }

        /** An elimination's announcement starts this far down the screen, as a share of its height. */
        static final float ANNOUNCE_HEIGHT = 0.18F;
        /** Its bottom stays this far above the middle, GUI pixels: the crosshair and the view around it stay clear. */
        static final int ANNOUNCE_AIM_CLEAR = 20;
        /** The same with a vanilla title, drawn from 41 pixels above the middle. */
        static final int ANNOUNCE_TITLE_CLEAR = 43;
        /** An announcement short of room is never drawn smaller than this. */
        static final float ANNOUNCE_MIN_FIT = 0.6F;

        /** The top of an announcement and the share of its size it keeps. */
        record Slot(int top, float fit)
        {
        }

        /** The highest an announcement can start: under the top centre stack. */
        static int announceHighest(final int stackBottom)
        {
            return stackBottom > 0 ? stackBottom + GAP : GimmickHudLayer.TOP;
        }

        /** The bottom of an announcement drawn as high and as small as it goes: what is under it starts below. */
        static int announceLeast(final int stackBottom, final float block)
        {
            return (int) Math.ceil(announceHighest(stackBottom) + block * ANNOUNCE_MIN_FIT);
        }

        /**
         * The lowest thing above the Influence gauge, in the HUD's scaled space ({@code scale}): the top centre stack, or
         * an announcement at its smallest ({@code least}, 0 without one). Rounded so that a gauge {@link
         * InfluenceSpotlight#place placed} under it leaves the announcement its room above it.
         *
         * @param stackBottom the bottom of the top centre stack, in GUI pixels
         * @param least       {@link #announceLeast}, in GUI pixels
         */
        static int aboveGauge(final int stackBottom, final int least, final float scale)
        {
            final int stack = (int) Math.ceil(stackBottom / scale);
            return least <= 0 ? stack : Math.max(stack, (int) Math.ceil((least + GAP) / scale) - InfluenceSpotlight.GAP);
        }

        /**
         * The gauge's top the announcement on screen stays above, in GUI pixels, 0 for none: the highest the gauge has
         * been out above the crosshair, so that the announcement does not drop back as the gauge leaves. A place that
         * leaves it no room is forgotten for the one the gauge has now: out before the announcement, the gauge starts high
         * and moves down to make it room.
         *
         * @param kept     the value the last frame kept, 0 for none
         * @param gaugeTop the top of the gauge above the crosshair now, 0 when it is not there
         */
        static int gaugeKept(final int kept, final int gaugeTop, final int stackBottom, final float block)
        {
            if (gaugeTop <= 0)
            {
                return kept;
            }
            return kept == 0 || gaugeTop < kept || kept - GAP < announceLeast(stackBottom, block) ? gaugeTop : kept;
        }

        /**
         * Where an announcement of this height goes: high on the screen, under the top centre stack, above the Influence
         * gauge when it is out above the crosshair, never over the crosshair; higher, then smaller, when they leave
         * little room. A gauge that leaves it no room even at its smallest is not counted: the gauge is the one to move.
         *
         * @param stackBottom the bottom of the top centre stack, 0 when it is empty
         * @param gaugeTop    the top of the gauge above the crosshair, 0 when it is not there
         */
        static Slot announce(final int screenHeight, final int stackBottom, final float block, final boolean vanillaTitle, final int gaugeTop)
        {
            int limit = screenHeight / 2 - (vanillaTitle ? ANNOUNCE_TITLE_CLEAR : ANNOUNCE_AIM_CLEAR);
            if (gaugeTop > 0 && gaugeTop - GAP >= announceLeast(stackBottom, block))
            {
                limit = Math.min(limit, gaugeTop - GAP);
            }
            final int highest = announceHighest(stackBottom);
            final int top = Math.max(highest, Math.min(Math.round(screenHeight * ANNOUNCE_HEIGHT), (int) Math.floor(limit - block)));
            return new Slot(top, Math.max(ANNOUNCE_MIN_FIT, Math.min(1F, (limit - top) / block)));
        }

        /** A text scale: the wanted one, made smaller if the text would take more than 90 % of the screen's width. */
        static float fit(final float wanted, final int textWidth, final int screenWidth)
        {
            if (textWidth <= 0)
            {
                return wanted;
            }
            return Math.min(wanted, 0.9F * screenWidth / textWidth);
        }
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientArena.inArena() || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen())
        {
            return;
        }
        GimmickHudLayer.newFrame();
        final Font font = mc.font;
        coverTitle(graphics, font);
        final long now = System.currentTimeMillis();
        final double guiScale = mc.getWindow().getGuiScale();
        final float scale = guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
        // Placed before the rest is drawn, above the gauge's place as the last frame had it: the gauge in the spotlight
        // and the kill feed keep out of it
        final int gaugeTop = InfluenceGauge.aimTop();
        final Announced announced = announced(graphics, font, guiScale, now, gaugeTop < 0 ? 0 : (int) (gaugeTop * scale));
        final ArenaStatePayload state = ClientArena.state();

        boolean beneficial = false;
        boolean harmful = false;
        for (final MobEffectInstance effect : mc.player.getActiveEffects())
        {
            if (effect.showIcon() && IClientMobEffectExtensions.of(effect).isVisibleInGui(effect))
            {
                if (effect.getEffect().value().isBeneficial())
                {
                    beneficial = true;
                }
                else
                {
                    harmful = true;
                }
            }
        }

        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);
        final int width = (int) (graphics.guiWidth() / scale);
        final int height = (int) (graphics.guiHeight() / scale);
        // What the last frame drew, for the Influence gauge's spotlight: the top centre stack and the feed come after it
        final InfluenceSpotlight.Scene scene = new InfluenceSpotlight.Scene(width, height, (int) (crosshairPos(graphics)[1] / scale),
          Layout.aboveGauge(GimmickHudLayer.lastCentreBottom(), announced == null ? 0 : announced.least(), scale),
          null, LAST_FEED, titleBand(graphics, scale), announced == null ? null : announced.box(scale));
        topLeft(graphics, font, state, FMLEnvironment.production ? MARGIN : Math.max(MARGIN, (int) Math.ceil(DEV_OVERLAY_BOTTOM / scale)), scene, scale);
        final int feedTop = (int) Math.ceil(Layout.feedTop(beneficial, harmful, mc.isDemo(), (int) (MARGIN * scale)) / scale);
        killFeed(graphics, font, width, feedTop, (int) (subtitlesTop(graphics) / scale),
          (int) ((graphics.guiHeight() / 2 + ANNOUNCE_CLEAR) / scale), now, scale);
        bottomRight(graphics, font, state, width, height, scale);
        graphics.pose().popPose();

        batCircle(graphics, state);
        entryName(graphics, font, guiScale, now);
        if (announced != null)
        {
            announced.draw(graphics, font);
        }
    }

    // Top left: bonuses, then the Influence gauge (InfluenceGauge)

    private static void topLeft(final GuiGraphics graphics, final Font font, final ArenaStatePayload state, final int top,
      final InfluenceSpotlight.Scene scene, final float scale)
    {
        final Minecraft mc = Minecraft.getInstance();
        int y = top;
        int widest = 0;
        for (final ArenaStatePayload.Bonus bonus : state.bonuses())
        {
            final int ticks = ClientArena.ticksLeft(bonus.ticks());
            if (ticks <= 0)
            {
                continue;
            }
            final String seconds = Integer.toString((ticks + 19) / 20);
            final int right = MARGIN + 3 + ICON + 3 + Math.max(font.width(seconds), font.width("00")) + 4;
            InterregneHud.roundedPlate(graphics, MARGIN, y, right, y + PLATE_HEIGHT, PLATE, PLATE_EDGE, PLATE_LIGHT);
            final TextureAtlasSprite sprite = mc.getMobEffectTextures().get(ItemClientParts.bonusEffect(bonus.type()));
            graphics.blit(MARGIN + 3, y + 2, 0, ICON, ICON, sprite);
            // The last 3 seconds in red: the bonus is about to go
            graphics.drawString(font, seconds, MARGIN + 3 + ICON + 3, y + 4, ticks <= 60 ? LOW : WHITE, true);
            widest = Math.max(widest, right);
            y += PLATE_HEIGHT + 2;
        }
        final int right = InfluenceGauge.draw(graphics, font, MARGIN, y, state.influence(), top, widest, scene, scale);
        // The gauge shakes by a pixel during a capture: covered with that pixel
        GimmickHudLayer.cover(MARGIN * scale, top * scale, (Math.max(widest, right) + 1) * scale, (y + InfluenceGauge.HEIGHT + 1) * scale);
    }

    // Pixel icons of the kill feed and the streak, drawn here: at 10 pixels, a vanilla item (a banner) does not read

    /** A banner on its pole: a reinforcement's kill. {@code c} takes the killer's camp colour. */
    private static final String[] BANNER_ICON = {
      "wwwwwwwww.",
      "w.cccccc..",
      "w.cccccc..",
      "w.ccyycc..",
      "w.ccyycc..",
      "w.cccccc..",
      "w.cccccc..",
      "w.cc..cc..",
      "w.c....c..",
      "w........."};
    /** A cog: a trap's kill (the lever's puller is credited). */
    private static final String[] GEAR_ICON = {
      "....gg....",
      ".g.gggg.g.",
      "..gggggg..",
      ".ggg..ggg.",
      "ggg....ggg",
      "ggg....ggg",
      ".ggg..ggg.",
      "..gggggg..",
      ".g.gggg.g.",
      "....gg...."};
    /** A flame: a streak. */
    private static final String[] FLAME_ICON = {
      ".....o....",
      "....oo....",
      "....ooo...",
      "..o.ooo...",
      "..oooyoo..",
      ".oooyyooo.",
      ".ooyyyyoo.",
      ".ooyyyyoo.",
      "..ooyyoo..",
      "...oooo..."};
    private static final int ICON_WOOD = 0xFF8A5A2B;
    private static final int ICON_GOLD = 0xFFFFD34A;
    private static final int ICON_STEEL = 0xFFC8CCD4;
    private static final int ICON_FLAME = 0xFFFF7A1A;
    private static final int ICON_FLAME_CORE = 0xFFFFE066;
    private static final int ICON_SHADOW = 0xFF1A1208;
    private static final int BANNER_RED = 0xFFD8362E;

    /** A 10 by 10 pixel icon, with its shadow one pixel down right so it reads on any background. */
    private static void pixelIcon(final GuiGraphics graphics, final String[] rows, final int x, final int y, final int camp)
    {
        for (int pass = 0; pass < 2; pass++)
        {
            final int shift = pass == 0 ? 1 : 0;
            for (int row = 0; row < rows.length; row++)
            {
                for (int col = 0; col < rows[row].length(); col++)
                {
                    final char c = rows[row].charAt(col);
                    if (c == '.')
                    {
                        continue;
                    }
                    final int color = pass == 0 ? ICON_SHADOW : switch (c)
                    {
                        case 'w' -> ICON_WOOD;
                        case 'y' -> rows == FLAME_ICON ? ICON_FLAME_CORE : ICON_GOLD;
                        case 'g' -> ICON_STEEL;
                        case 'o' -> ICON_FLAME;
                        default -> camp;
                    };
                    graphics.fill(x + col + shift, y + row + shift, x + col + shift + 1, y + row + shift + 1, color);
                }
            }
        }
    }

    // Top right: the kill feed, under the effect icons

    /** The kill feed's lines as the last frame drew them, in the scaled space: the Influence gauge's spotlight reads them. */
    private static List<InfluenceSpotlight.Rect> LAST_FEED = List.of();
    /** The arena's name starts this far under the middle (GUI pixels): a line stepped down never goes past it. */
    private static final int ANNOUNCE_CLEAR = 14;
    /** The bottom of a vanilla title's subtitle under the middle, GUI pixels. */
    private static final int TITLE_SUBTITLE_BOTTOM = 28;

    /**
     * @param bottom the GUI y the feed must not pass: the top of the vanilla subtitles, which stack up the same right
     *               edge; on a short screen the oldest lines give way to them
     * @param stepFloor how far down a line stepped under a box drawn before it may go: the top of the announcements
     */
    private static void killFeed(final GuiGraphics graphics, final Font font, final int screenWidth, final int top, final int bottom,
      final int stepFloor, final long now, final float scale)
    {
        final List<ClientArena.Received> lines = Layout.feed(withoutTrapDoubles(ClientArena.events()), ClientArena.Received::atMillis,
          received -> isFeedLine(received.event().kind()), now);
        final int right = screenWidth - MARGIN;
        // What is drawn before the feed (the column, the Influence gauge in the spotlight): its lines step down under it
        final List<InfluenceSpotlight.Rect> taken = new ArrayList<>();
        for (final GimmickHudLayer.Box box : GimmickHudLayer.covers())
        {
            taken.add(new InfluenceSpotlight.Rect((int) Math.floor(box.left() / scale), (int) Math.floor(box.top() / scale),
              (int) Math.ceil(box.right() / scale), (int) Math.ceil(box.bottom() / scale)));
        }
        final List<InfluenceSpotlight.Rect> drawn = new ArrayList<>();
        int y = top;
        for (final ClientArena.Received line : lines)
        {
            final int lineWidth = feedLineWidth(font, line.event());
            float shrink = 1F;
            final int wanted = y;
            // Smaller beside the top centre stack, lower under what is drawn before: twice, the one may change the other
            for (int pass = 0; pass < 2; pass++)
            {
                shrink = shrink(y, lineWidth, right, scale);
                y = InfluenceSpotlight.dodge(new InfluenceSpotlight.Rect((int) Math.floor(right - lineWidth * shrink), y, right,
                  y + (int) Math.ceil(FEED_LINE * shrink)), taken);
            }
            final int lineBottom = y + (int) Math.ceil(FEED_LINE * shrink);
            if (lineBottom > bottom - Layout.GAP || y != wanted && lineBottom > stepFloor)
            {
                break;
            }
            graphics.pose().pushPose();
            graphics.pose().translate(right, y, 0);
            graphics.pose().scale(shrink, shrink, 1);
            feedLine(graphics, font, line.event(), 0, 0);
            graphics.pose().popPose();
            GimmickHudLayer.cover((right - lineWidth * shrink) * scale, y * scale, right * scale, (y + FEED_LINE * shrink) * scale);
            drawn.add(new InfluenceSpotlight.Rect((int) Math.floor(right - lineWidth * shrink), y, right, lineBottom));
            y = lineBottom + 1;
        }
        LAST_FEED = List.copyOf(drawn);
    }

    /** A long line beside the top centre stack (event, objectives) is drawn smaller rather than over it. */
    private static float shrink(final int y, final int lineWidth, final int right, final float scale)
    {
        final int centre = Math.max(GimmickHudLayer.centreRight(y * scale, (y + FEED_LINE) * scale),
          GimmickHudLayer.announcementRight(y * scale, (y + FEED_LINE) * scale));
        final int room = centre <= 0 ? lineWidth : right - (int) Math.ceil(centre / scale) - Layout.GAP;
        return room >= lineWidth ? 1F : Math.max(0.5F, room / (float) lineWidth);
    }

    /**
     * The vanilla title and its subtitle, drawn after the arena's HUD, as taken: the kill feed steps out of them, the
     * free parts (markers, the bounty's arrow) keep out of them. Minecraft draws the title 4 times the font from 40 GUI
     * pixels above the middle, the subtitle twice the font from 10 under it.
     */
    private static void coverTitle(final GuiGraphics graphics, final Font font)
    {
        final GuiSubtitlesAccessor gui = (GuiSubtitlesAccessor) Minecraft.getInstance().gui;
        final Component title = gui.interregne$title();
        if (title == null || gui.interregne$titleTime() <= 0)
        {
            return;
        }
        final float middleX = graphics.guiWidth() / 2F;
        final int middleY = graphics.guiHeight() / 2;
        final float half = font.width(title) * 2F + 2;
        GimmickHudLayer.cover(Math.max(0, middleX - half), middleY - 41, Math.min(graphics.guiWidth(), middleX + half), middleY - 3);
        final Component subtitle = gui.interregne$subtitle();
        if (subtitle != null)
        {
            final float subHalf = font.width(subtitle) + 2;
            GimmickHudLayer.cover(Math.max(0, middleX - subHalf), middleY + 9, Math.min(graphics.guiWidth(), middleX + subHalf),
              middleY + TITLE_SUBTITLE_BOTTOM + 1);
        }
    }

    /**
     * The band of the vanilla title when one is shown (Minecraft draws it 4 times the font, around 10 GUI pixels above
     * the middle; its subtitle goes under the middle), in the scaled space; null when none is.
     */
    @Nullable
    private static InfluenceSpotlight.Rect titleBand(final GuiGraphics graphics, final float scale)
    {
        final GuiSubtitlesAccessor gui = (GuiSubtitlesAccessor) Minecraft.getInstance().gui;
        if (gui.interregne$title() == null || gui.interregne$titleTime() <= 0)
        {
            return null;
        }
        final int middle = graphics.guiHeight() / 2;
        return new InfluenceSpotlight.Rect(0, (int) Math.floor((middle - 42) / scale), (int) (graphics.guiWidth() / scale),
          (int) Math.ceil((middle - 2) / scale));
    }

    /**
     * The GUI y of the top of the vanilla subtitles, as drawn at the last frame (one line of 10 each, the lowest 35 above
     * the bottom, a 5 pixel half line above its centre); the screen's height when none is shown.
     */
    private static int subtitlesTop(final GuiGraphics graphics)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!mc.options.showSubtitles().get())
        {
            return graphics.guiHeight();
        }
        final SubtitleOverlay overlay = ((GuiSubtitlesAccessor) mc.gui).interregne$subtitleOverlay();
        final int shown = ((SubtitleOverlayAccessor) overlay).interregne$audibleSubtitles().size();
        return shown == 0 ? graphics.guiHeight() : graphics.guiHeight() - 35 - (shown - 1) * 10 - 5;
    }

    /** A death by a player's hand or a trap's: {@code TRAP_KILL} stands for the kill line of a trap's victim. */
    static boolean isFeedLine(final ArenaEventPayload.Kind kind)
    {
        return kind == ArenaEventPayload.Kind.KILL || kind == ArenaEventPayload.Kind.TRAP_KILL;
    }

    /**
     * The server sends a trap's kill twice: the {@code KILL} every credited kill gets, then a {@code TRAP_KILL} for the
     * same killer and victim. The {@code TRAP_KILL} takes the {@code KILL}'s place, so the death shows once, with the gear.
     */
    static List<ClientArena.Received> withoutTrapDoubles(final List<ClientArena.Received> events)
    {
        final List<ClientArena.Received> kept = new ArrayList<>(events);
        for (int i = 0; i < kept.size(); i++)
        {
            final ArenaEventPayload trap = kept.get(i).event();
            if (trap.kind() != ArenaEventPayload.Kind.TRAP_KILL)
            {
                continue;
            }
            for (int j = i - 1; j >= 0; j--)
            {
                final ArenaEventPayload kill = kept.get(j).event();
                if (kill.kind() == ArenaEventPayload.Kind.KILL && kill.victim().equals(trap.victim()))
                {
                    if (kill.killer().equals(trap.killer()))
                    {
                        kept.remove(j);
                        i--;
                    }
                    break;
                }
            }
        }
        return kept;
    }

    /** The width {@link #feedLine} takes for this event. */
    private static int feedLineWidth(final Font font, final ArenaEventPayload event)
    {
        final String victim = name(font, event.victimName());
        if (!event.hasKiller())
        {
            return font.width(Component.translatable("interregne.arena.hud.fell", victim).getString()) + 6;
        }
        final String streak = event.streak() >= Layout.FEED_STREAK ? Integer.toString(event.streak()) : "";
        final int streakWidth = streak.isEmpty() ? 0 : FEED_ICON + 1 + font.width(streak) + 3;
        final int unpaidWidth = event.paid() ? 0 : 2 + 8 + 1 + font.width("0");
        return 3 + font.width(name(font, event.killerName())) + 3 + streakWidth + FEED_ICON + 3 + font.width(victim) + unpaidWidth + 3;
    }

    private static void feedLine(final GuiGraphics graphics, final Font font, final ArenaEventPayload event, final int right, final int y)
    {
        final String victim = name(font, event.victimName());
        if (!event.hasKiller())
        {
            final String fell = Component.translatable("interregne.arena.hud.fell", victim).getString();
            final int left = right - feedLineWidth(font, event);
            graphics.fill(left, y, right, y + FEED_LINE, FEED_BACK);
            graphics.drawString(font, fell, left + 3, y + 2, GREY, true);
            return;
        }
        final String killer = name(font, event.killerName());
        final boolean paid = event.paid();
        final boolean trap = event.kind() == ArenaEventPayload.Kind.TRAP_KILL;
        final String streak = event.streak() >= Layout.FEED_STREAK ? Integer.toString(event.streak()) : "";
        final int left = right - feedLineWidth(font, event);
        graphics.fill(left, y, right, y + FEED_LINE, FEED_BACK);
        // The listener's camp at a glance: its colour on the left edge for its kills, red for its losses
        final int edge = sideEdge(event);
        if (edge != 0)
        {
            graphics.fill(left, y, left + 2, y + FEED_LINE, edge);
        }
        int x = left + 3;
        final int killerColor = paid ? nameColor(event.killer(), event.killerColony()) : GREY;
        graphics.drawString(font, killer, x, y + 2, killerColor, true);
        x += font.width(killer) + 3;
        if (!streak.isEmpty())
        {
            pixelIcon(graphics, FLAME_ICON, x, y + 1, 0);
            x += FEED_ICON + 1;
            graphics.drawString(font, streak, x, y + 2, GOLD, true);
            x += font.width(streak) + 3;
        }
        if (trap)
        {
            pixelIcon(graphics, GEAR_ICON, x, y + 1, 0);
        }
        else if (event.reinforcement())
        {
            pixelIcon(graphics, BANNER_ICON, x, y + 1, killerColor == WHITE || killerColor == GREY ? BANNER_RED : killerColor);
        }
        else
        {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y + 1, 0);
            graphics.pose().scale(FEED_ICON / 16F, FEED_ICON / 16F, 1);
            graphics.renderItem(new ItemStack(Items.IRON_SWORD), 0, 0);
            graphics.pose().popPose();
        }
        x += FEED_ICON + 3;
        graphics.drawString(font, victim, x, y + 2, paid ? nameColor(event.victim(), event.victimColony()) : GREY, true);
        if (!paid)
        {
            // A kill that paid nothing: a grey star and a 0
            x += font.width(victim) + 2;
            graphics.setColor(0.6F, 0.6F, 0.6F, 1F);
            graphics.blit(INFLUENCE_ICON, x, y + 2, 8, 8, 0, 0, 16, 16, 16, 16);
            graphics.setColor(1F, 1F, 1F, 1F);
            graphics.drawString(font, "0", x + 9, y + 2, GREY, true);
        }
    }

    /** Oneself in gold, one's colony in its color (made light enough to read), the others in white. */
    private static int nameColor(final UUID player, final int colony)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(player))
        {
            return GOLD;
        }
        if (Announcer.ownSide(player, colony))
        {
            final Integer color = ColonyColors.ofColony(colony, true);
            return color == null ? WHITE : Layout.readable(color);
        }
        return WHITE;
    }

    /** The left edge of a feed line: the listener's camp colour for a kill of its side, red for a loss, 0 for none. */
    private static int sideEdge(final ArenaEventPayload event)
    {
        if (Announcer.ownSide(event.killer(), event.killerColony()))
        {
            final Minecraft mc = Minecraft.getInstance();
            final Integer own = mc.player == null ? null : ColonyColors.of(mc.player);
            return own == null ? GOLD : Layout.readable(own);
        }
        return Announcer.ownSide(event.victim(), event.victimColony()) ? ENEMY : 0;
    }

    private static String name(final Font font, final String name)
    {
        final int widest = font.width(LONGEST_NAME);
        return font.width(name) <= widest ? name : font.plainSubstrByWidth(name, widest - font.width("…")) + "…";
    }

    // Bottom right: the streak (no ammunition plate since 2026-12-11). One row: the vanilla subtitles stack from 30 GUI
    // pixels above the bottom, a second row would sit under them

    private static void bottomRight(final GuiGraphics graphics, final Font font, final ArenaStatePayload state, final int screenWidth, final int screenHeight,
      final float scale)
    {
        int right = screenWidth - MARGIN;
        final int bottom = screenHeight - MARGIN;
        final int top = bottom - PLATE_HEIGHT;
        if (state.streak() > 0)
        {
            final String streak = Integer.toString(state.streak());
            final int left = right - (3 + ICON + 3 + Math.max(font.width(streak), font.width("00")) + 4);
            InterregneHud.roundedPlate(graphics, left, top, right, bottom, PLATE, PLATE_EDGE, PLATE_LIGHT);
            pixelIcon(graphics, FLAME_ICON, left + 4, top + 3, 0);
            graphics.drawString(font, streak, left + 3 + ICON + 3, top + 4, state.streak() >= Layout.FEED_STREAK ? GOLD : WHITE, true);
            right = left - 2;
            GimmickHudLayer.cover((right - 2) * scale, (top - 1) * scale, (screenWidth - MARGIN) * scale, bottom * scale);
        }
    }

    /**
     * Where the crosshair is, in GUI coordinates: the bat's circle (T10) is drawn around it. The middle of the screen;
     * with Shoulder Surfing's camera the crosshair moves, and this is the one place to read it from.
     */
    public static float[] crosshairPos(final GuiGraphics graphics)
    {
        final float[] pos = {graphics.guiWidth() / 2F, graphics.guiHeight() / 2F};
        if (ModList.get().isLoaded("shouldersurfing"))
        {
            final float[] offset = ShoulderCrosshair.offset();
            if (offset != null)
            {
                pos[0] += offset[0];
                pos[1] -= offset[1];
            }
        }
        return pos;
    }

    /**
     * Shoulder Surfing moves its crosshair by an offset it keeps to itself (no API for it in 5.3.1): read by
     * reflection, in GUI units, the way its own renderer applies it. The public API's getCrosshairRenderer() hands out a
     * legacy adapter without that field, so the renderer is taken from the mod's own client.ShoulderSurfing instead. Any
     * surprise (another version) and the circle stays in the middle, for good. Only loaded with that mod.
     */
    private static final class ShoulderCrosshair
    {
        private static final String CLIENT = "com.github.exopandora.shouldersurfing.client.ShoulderSurfing";
        private static final String RENDERER = "com.github.exopandora.shouldersurfing.client.renderer.CrosshairRenderer";

        private static java.lang.reflect.Method getInstance;
        private static java.lang.reflect.Method getRenderer;
        private static java.lang.reflect.Field field;
        private static boolean broken;

        @org.jetbrains.annotations.Nullable
        static float[] offset()
        {
            if (broken)
            {
                return null;
            }
            try
            {
                if (!com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing.getInstance().isShoulderSurfing())
                {
                    return null;
                }
                if (field == null)
                {
                    final Class<?> client = Class.forName(CLIENT);
                    final Class<?> renderer = Class.forName(RENDERER);
                    getInstance = client.getMethod("getInstance");
                    getRenderer = client.getMethod("getCrosshairRenderer");
                    field = renderer.getDeclaredField("crosshairOffset");
                    field.setAccessible(true);
                }
                final Object renderer = getRenderer.invoke(getInstance.invoke(null));
                if (!(renderer instanceof com.github.exopandora.shouldersurfing.api.client.renderer.ICrosshairRenderer crosshair)
                  || !field.getDeclaringClass().isInstance(renderer))
                {
                    throw new IllegalStateException("renderer inattendu : " + (renderer == null ? "null" : renderer.getClass().getName()));
                }
                // Same rule as its preRenderCrosshair: the offset is kept even when the crosshair stays in the middle
                if (!crosshair.isCrosshairDynamic() && !crosshair.isObstructionCrosshairVisible())
                {
                    return null;
                }
                final Object value = field.get(renderer);
                return value instanceof com.github.exopandora.shouldersurfing.api.math.Vec2f offset ? new float[] {offset.x(), offset.y()} : null;
            }
            catch (final ReflectiveOperationException | RuntimeException | LinkageError e)
            {
                broken = true;
                InterregneMod.LOGGER.warn("Arène : position du viseur de Shoulder Surfing illisible, cercle de la batte au centre", e);
                return null;
            }
        }
    }

    /**
     * The bat's circle around the crosshair: empties over the bat's time, orange, then red for the last 5 seconds. In GUI
     * units, like the crosshair it surrounds.
     */
    private static void batCircle(final GuiGraphics graphics, final ArenaStatePayload state)
    {
        if (state.batTicks() <= 0 || state.batTotalTicks() <= 0)
        {
            return;
        }
        final int left = ClientArena.ticksLeft(state.batTicks());
        if (left <= 0)
        {
            return;
        }
        final float[] center = crosshairPos(graphics);
        final float share = Math.min(1F, left / (float) state.batTotalTicks());
        final int color = left <= BAT_RED_TICKS ? LOW : BAT_ORANGE;
        final int filled = Math.round(share * BAT_DOTS);
        for (int i = 0; i < BAT_DOTS; i++)
        {
            // Clockwise from the top; the full part is the one still to run
            final double angle = 2 * Math.PI * i / BAT_DOTS;
            final int x = Math.round(center[0] + (float) Math.sin(angle) * BAT_RADIUS - 0.5F);
            final int y = Math.round(center[1] - (float) Math.cos(angle) * BAT_RADIUS - 0.5F);
            graphics.fill(x, y, x + 1, y + 1, i < filled ? color : BAT_EMPTY);
            final int x2 = Math.round(center[0] + (float) Math.sin(angle) * (BAT_RADIUS + 1) - 0.5F);
            final int y2 = Math.round(center[1] - (float) Math.cos(angle) * (BAT_RADIUS + 1) - 0.5F);
            graphics.fill(x2, y2, x2 + 1, y2 + 1, i < filled ? color : BAT_EMPTY);
        }
    }

    // The arena's name at the entry, under the crosshair; then the announcements, high on the screen

    private static void entryName(final GuiGraphics graphics, final Font font, final double guiScale, final long now)
    {
        final ArenaEnterPayload arena = ClientArena.arena();
        final long elapsed = now - ClientArena.enteredAtMillis();
        if (arena == null || elapsed >= Announcer.ENTRY_MS)
        {
            return;
        }
        final int a = (int) (Layout.alpha(elapsed, Announcer.ENTRY_MS, Announcer.ENTRY_FADE_MS) * 255);
        // Minecraft draws a text with almost no alpha fully opaque
        if (a < 8)
        {
            return;
        }
        // Under a vanilla title's subtitle (twice the font, 10 to 28 GUI pixels under the middle) when one is shown
        final int top = graphics.guiHeight() / 2 + (titleBand(graphics, 1F) != null ? TITLE_SUBTITLE_BOTTOM + 2 : ANNOUNCE_CLEAR);
        final int screenWidth = graphics.guiWidth();
        final float size = Math.max(TITLE_SCALE, TITLE_MIN_PIXELS / 8F / (float) guiScale);
        final float scale = Layout.fit(size * Layout.zoom(elapsed, Announcer.ZOOM_MS), font.width(arena.name()), screenWidth);
        drawCentered(graphics, font, arena.name(), screenWidth / 2F, top, scale, (a << 24) | (GOLD & 0xFFFFFF));
        final float half = (font.width(arena.name()) / 2F + 1) * scale;
        GimmickHudLayer.coverAnnouncement(screenWidth / 2F - half, top - scale, screenWidth / 2F + half, top + 9 * scale);
    }

    /** The announcement {@link #gaugedTop} is for, and the gauge's top it stays above ({@link Layout#gaugeKept}). */
    private static long gaugedAnnouncement;
    private static int gaugedTop;

    /**
     * An elimination's announcement, placed: its title and the line under it with their scales, its half width and top,
     * and the lowest bottom it could be drawn at ({@link Layout#announceLeast}), in GUI pixels.
     */
    private record Announced(String title, int titleColor, float titleTop, float titleScale, String under, int underColor,
                             float underTop, float underScale, float half, float top, float bottom, int least, float middle)
    {
        /** Its box in the HUD's scaled space. */
        InfluenceSpotlight.Rect box(final float scale)
        {
            return new InfluenceSpotlight.Rect((int) Math.floor((middle - half) / scale), (int) Math.floor(top / scale),
              (int) Math.ceil((middle + half) / scale), (int) Math.ceil(bottom / scale));
        }

        void draw(final GuiGraphics graphics, final Font font)
        {
            drawCentered(graphics, font, title, graphics.guiWidth() / 2F, titleTop, titleScale, titleColor);
            if (!under.isEmpty())
            {
                drawCentered(graphics, font, under, graphics.guiWidth() / 2F, underTop, underScale, underColor);
            }
        }
    }

    /** The announcement of this frame, its box already taken; null when none shows. */
    @Nullable
    private static Announced announced(final GuiGraphics graphics, final Font font, final double guiScale, final long now, final int gaugeTop)
    {
        final Announcer.Announcement shown = Announcer.current();
        if (shown == null || ClientArena.arena() != null && now - ClientArena.enteredAtMillis() < Announcer.ENTRY_MS)
        {
            return null;
        }
        final long elapsed = now - Announcer.currentStartedAt();
        final int a = (int) (Layout.alpha(elapsed, Announcer.SHOWN_MS, Announcer.FADE_MS) * 255);
        if (a < 8)
        {
            return null;
        }
        final String title = Component.translatable(shown.titleKey()).getString();
        final String under = shown.streakKey() == null ? shown.who()
          : Component.translatable("interregne.arena.announce.by", shown.who(), Component.translatable(shown.streakKey()).getString()).getString();
        final int screenWidth = graphics.guiWidth();
        final float titleSize = Layout.fit(Math.max(TITLE_SCALE, TITLE_MIN_PIXELS / 8F / (float) guiScale), font.width(title), screenWidth);
        final float underSize = under.isEmpty() ? 0F
          : Layout.fit(Math.max(SUBTITLE_SCALE, SUBTITLE_MIN_PIXELS / 8F / (float) guiScale), font.width(under), screenWidth);
        final float block = under.isEmpty() ? 9 * titleSize : 8 * titleSize + 3 + 9 * underSize;
        final int stack = GimmickHudLayer.lastCentreBottom();
        // Once above the gauge, it stays there for its time: it does not drop back as the gauge leaves
        if (gaugedAnnouncement != Announcer.currentStartedAt())
        {
            gaugedAnnouncement = Announcer.currentStartedAt();
            gaugedTop = 0;
        }
        gaugedTop = Layout.gaugeKept(gaugedTop, gaugeTop, stack, block);
        final Layout.Slot slot = Layout.announce(graphics.guiHeight(), stack, block, titleBand(graphics, 1F) != null, gaugedTop);
        final float size = titleSize * slot.fit();
        final float titleScale = Layout.fit(size * Layout.zoom(elapsed, Announcer.ZOOM_MS), font.width(title), screenWidth);
        // The zoom grows around the title's middle, not down onto the view, and not up onto the stack
        final float titleTop = Math.max(Math.min(slot.top(), stack), slot.top() - 4 * (titleScale - size));
        final float underTop = slot.top() + 8 * size + 3;
        final float underScale = underSize * slot.fit();
        final float half = Math.max((font.width(title) / 2F + 1) * size, (font.width(under) / 2F + 1) * underScale);
        final float bottom = slot.top() + block * slot.fit();
        // The markers and plates keep out of it, the kill feed too
        GimmickHudLayer.coverAnnouncement(screenWidth / 2F - half, slot.top() - size, screenWidth / 2F + half, bottom);
        final float around = Layout.ANNOUNCE_AIM_CLEAR + Layout.GAP;
        GimmickHudLayer.reserveAnnouncement(block + around, block * Layout.ANNOUNCE_MIN_FIT + around, screenWidth / 2F + half, slot.top() - size, bottom);
        return new Announced(title, (a << 24) | ((shown.mine() ? GOLD : ENEMY) & 0xFFFFFF), titleTop, titleScale, under,
          (a << 24) | 0xFFFFFF, underTop, underScale, half, slot.top() - size, bottom, Layout.announceLeast(stack, block), screenWidth / 2F);
    }

    /** A text with a dark outline, centered on {@code x}, its top at {@code y}. */
    private static void drawCentered(final GuiGraphics graphics, final Font font, final String text, final float x, final float y, final float scale, final int color)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        final int left = -font.width(text) / 2;
        final int outline = (color & 0xFF000000) | 0x1A0A00;
        graphics.drawString(font, text, left - 1, 0, outline, false);
        graphics.drawString(font, text, left + 1, 0, outline, false);
        graphics.drawString(font, text, left, -1, outline, false);
        graphics.drawString(font, text, left, 1, outline, false);
        graphics.drawString(font, text, left, 0, color, false);
        graphics.pose().popPose();
    }
}
