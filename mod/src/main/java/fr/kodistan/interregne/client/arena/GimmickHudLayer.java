package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The HUD layer of the lots 5 to 8 (mod/docs/arenes-gameplay.md, 2.5), above the PvP HUD of the lots 1 to 4: it keeps
 * the last {@link ArenaGimmickPayload} and draws the {@link HudPart}s the features add. Hit markers
 * ({@link ArenaHitPayload}) go to the listeners of {@link #addHitListener}.
 */
public final class GimmickHudLayer
{
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_gimmick_hud");
    private static final ResourceLocation ARENA_HUD = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_hud");
    /** Where the top-centre parts start. */
    public static final int TOP = 6;
    /** How far above the screen's bottom the parts above the hotbar start: hotbar, health and food, a margin. */
    public static final int ABOVE_HOTBAR = 59;

    /** The top centre stack stops this far above the crosshair: the hit marker and the « +PV » sit around it. */
    private static final int CROSSHAIR_CLEAR = 12;
    /** A part under the announcement is never drawn smaller than this to fit: it waits instead. */
    private static final float MIN_FIT = 0.75F;
    private static final float OUT_OF_SIGHT = 100_000F;
    /** Between a free element moved aside and what it moved away from. */
    private static final int GAP = 2;
    /**
     * The share of the screen's width a centred part may take ({@link EventBannerHud}, {@link BountyHud.Banner}...): its
     * box for the free elements, whatever its real width.
     */
    static final float CENTRE_SHARE = 0.44F;

    private static final List<HudPart> PARTS = new CopyOnWriteArrayList<>();
    /** Render thread only. */
    private static final List<Box> COVERS = new ArrayList<>();
    /** The top centre stack's boxes, this frame's and the last one's. */
    private static final List<Box> CENTRE = new ArrayList<>();
    private static final List<Box> LAST_CENTRE = new ArrayList<>();
    /** Where the top centre stack must stop this frame: a box starting above it belongs to the stack. */
    private static int LAST_TOP_LIMIT;
    private static int centreBottom;
    /** The announcement high on the screen this frame: the height the stack leaves it above the middle, and its box. */
    private static float announcementRoom;
    private static float announcementLeastRoom;
    @Nullable
    private static Box announcement;
    private static float spanLeft = Float.NaN;
    private static float spanRight;
    private static boolean measuring;
    private static final List<Consumer<ArenaHitPayload>> HIT_LISTENERS = new CopyOnWriteArrayList<>();
    /** True between the first and the last {@link RenderGuiEvent.Post} listener of a frame where the GUI was hidden for them. */
    private static boolean postGuiHidden;

    @Nullable
    private static ArenaGimmickPayload state;
    /** Client game time when the state came, to run its countdowns on. */
    private static long stateGameTime;

    private GimmickHudLayer()
    {
    }

    /** From {@code ArenaClientParts}: the layer above {@code interregne:arena_hud}, once that one is there. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EventPriority.LOWEST, RegisterGuiLayersEvent.class,
          event -> event.registerAbove(ARENA_HUD, ID, GimmickHudLayer::render));
        if (!FMLLoader.isProduction())
        {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderGuiEvent.Post.class, event -> hidePostGui());
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderGuiEvent.Post.class, event -> restorePostGui());
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, event -> restorePostGui());
        }
    }

    /**
     * Dev client only: the Particular mod writes « Cascades: n » at the top left in {@link RenderGuiEvent.Post} out of
     * production, over the kill count and the Influence, and every capture of the arena showed it. Its handler can be
     * neither cancelled nor configured but gives up when the GUI is hidden, so the GUI is hidden for the Post listeners
     * only, in the arena. Players (production) never see that text and never go through here.
     */
    private static void hidePostGui()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!postGuiHidden && !mc.options.hideGui && ClientArena.inArena())
        {
            mc.options.hideGui = true;
            postGuiHidden = true;
        }
    }

    /** At the end of the Post listeners, and at the next frame's start should one of them have thrown in between. */
    private static void restorePostGui()
    {
        if (postGuiHidden)
        {
            Minecraft.getInstance().options.hideGui = false;
            postGuiHidden = false;
        }
    }

    public static void add(final HudPart part)
    {
        PARTS.add(part);
    }

    public static void addHitListener(final Consumer<ArenaHitPayload> listener)
    {
        HIT_LISTENERS.add(listener);
    }

    public static void onState(final ArenaGimmickPayload payload)
    {
        state = payload;
        stateGameTime = gameTime();
    }

    public static void onHit(final ArenaHitPayload payload)
    {
        for (final Consumer<ArenaHitPayload> listener : HIT_LISTENERS)
        {
            try
            {
                listener.accept(payload);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : marqueur de touche en échec", e);
            }
        }
    }

    /** The last state received in this arena, null out of an arena or before the first one. */
    @Nullable
    public static ArenaGimmickPayload state()
    {
        final ArenaGimmickPayload current = state;
        final var arena = ClientArena.arena();
        if (current == null || arena == null || !arena.arena().equals(current.arena()))
        {
            return null;
        }
        return current;
    }

    /** What is left now of a countdown the last state carried, never below 0. */
    public static int ticksLeft(final int ticksWhenSent)
    {
        if (EventBannerHud.frozen())
        {
            return Math.max(0, ticksWhenSent);
        }
        return (int) Math.max(0, ticksWhenSent - Math.max(0, gameTime() - stateGameTime));
    }

    /** Fake data for the UiShot captures, as if the server had sent it now. */
    public static void demo(final ArenaGimmickPayload payload)
    {
        onState(payload);
    }

    private static long gameTime()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientArena.inArena() || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || PARTS.isEmpty())
        {
            return;
        }
        final List<HudPart> parts = new ArrayList<>(PARTS);
        parts.sort(Comparator.comparingInt(HudPart::order));
        final int width = graphics.guiWidth();
        final int height = graphics.guiHeight();
        // With an announcement, the movable parts leave it its room and go under the crosshair. The others only on a
        // screen so short that they would leave it no room at all, even drawn smaller
        final int fixedLimit = announcementLeastRoom > 0 ? height / 2 - (int) Math.ceil(announcementLeastRoom) : Integer.MAX_VALUE;
        final int topLimit = height / 2 - Math.max(CROSSHAIR_CLEAR, (int) Math.ceil(announcementRoom));
        LAST_TOP_LIMIT = topLimit;
        final List<HudPart> waiting = new ArrayList<>();
        int top = TOP;
        int bottom = height - ABOVE_HOTBAR;
        for (final HudPart part : parts)
        {
            if (part.anchor() == HudPart.Anchor.TOP_CENTER)
            {
                final int limit = part.movable() ? topLimit : fixedLimit;
                final int needed = limit == Integer.MAX_VALUE ? 0 : measure(graphics, delta, part, top);
                if (needed > 0 && top + needed > limit)
                {
                    waiting.add(part);
                    continue;
                }
                final int used = draw(graphics, delta, part, top);
                coverCentre(width, top, top + used);
                top += used;
            }
            else if (part.anchor() == HudPart.Anchor.ABOVE_HOTBAR)
            {
                final int used = draw(graphics, delta, part, bottom);
                coverCentre(width, bottom - used, bottom);
                bottom -= used;
            }
        }
        // Under the announcement: what comes with it, then what the top had no room for, down to the bars
        final int floor = bottom < height - ABOVE_HOTBAR ? bottom : barsTop(mc, height) - 2;
        int under = Math.max(height / 2 + CROSSHAIR_CLEAR, centreBottom + 2);
        for (final HudPart part : parts)
        {
            if (part.anchor() == HudPart.Anchor.UNDER_CENTRE)
            {
                under += drawUnder(graphics, delta, part, under, floor);
            }
        }
        for (final HudPart part : waiting)
        {
            under += drawUnder(graphics, delta, part, under, floor);
        }
        // The crosshair stays clear of the markers and plates
        final float[] crosshair = ArenaHudLayer.crosshairPos(graphics);
        cover(crosshair[0] - CROSSHAIR_CLEAR, crosshair[1] - CROSSHAIR_CLEAR, crosshair[0] + CROSSHAIR_CLEAR, crosshair[1] + CROSSHAIR_CLEAR);
        for (final HudPart part : parts)
        {
            if (part.anchor() == HudPart.Anchor.FREE)
            {
                draw(graphics, delta, part, 0);
            }
        }
    }

    /**
     * The GUI y of the top of the vanilla bars above the hotbar as Minecraft lays them out: the hearts (more rows, closer
     * together, with absorption), the armour above them, the food, and the air above it when it shows (the Abysses).
     */
    private static int barsTop(final Minecraft mc, final int height)
    {
        final Player player = mc.player;
        if (player == null)
        {
            return height - ABOVE_HOTBAR;
        }
        final float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH),
          player.getHealth());
        final int rows = Mth.ceil((maxHealth + Mth.ceil(player.getAbsorptionAmount())) / 2.0F / 10.0F);
        final int rowHeight = Math.max(10 - (rows - 2), 3);
        int left = height - 39 - (rows - 1) * rowHeight;
        if (player.getArmorValue() > 0)
        {
            left -= 10;
        }
        final boolean air = player.isEyeInFluid(FluidTags.WATER) || player.getAirSupply() < player.getMaxAirSupply();
        final int right = height - (air ? 49 : 39);
        return Math.min(left, right);
    }

    /** A part under the announcement, made smaller to fit above {@code bottom}, or left out when it would get too small. */
    private static int drawUnder(final GuiGraphics graphics, final DeltaTracker delta, final HudPart part, final int y, final int bottom)
    {
        final int needed = measure(graphics, delta, part, y);
        if (needed <= 0)
        {
            return 0;
        }
        final float fit = Math.min(1F, (bottom - y) / (float) needed);
        if (fit < MIN_FIT)
        {
            return 0;
        }
        final float cx = graphics.guiWidth() / 2F;
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0);
        graphics.pose().scale(fit, fit, 1);
        graphics.pose().translate(-cx, -y, 0);
        final int used = draw(graphics, delta, part, y);
        graphics.pose().popPose();
        final int shown = (int) Math.ceil(used * fit);
        if (!Float.isNaN(spanLeft))
        {
            spanLeft = cx + (spanLeft - cx) * fit;
            spanRight = cx + (spanRight - cx) * fit;
        }
        coverCentre(graphics.guiWidth(), y, y + shown);
        return shown;
    }

    private static int draw(final GuiGraphics graphics, final DeltaTracker delta, final HudPart part, final int y)
    {
        spanLeft = Float.NaN;
        try
        {
            return Math.max(0, part.render(graphics, delta, y));
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : élément de HUD {} en échec", part.getClass().getSimpleName(), e);
            PARTS.remove(part);
            return 0;
        }
    }

    /**
     * The height a part would take. A part that can tell it without drawing does so when {@link #measuring()}; any
     * other draws far above the screen, where nothing of it shows.
     */
    private static int measure(final GuiGraphics graphics, final DeltaTracker delta, final HudPart part, final int y)
    {
        measuring = true;
        graphics.pose().pushPose();
        graphics.pose().translate(0, -OUT_OF_SIGHT, 0);
        try
        {
            return draw(graphics, delta, part, y);
        }
        finally
        {
            graphics.pose().popPose();
            measuring = false;
        }
    }

    /** True while a part is asked only for its height: it returns it without drawing. */
    public static boolean measuring()
    {
        return measuring;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What the HUD covers this frame: the free elements (markers, arrows, plates) keep out of it

    /** A box drawn this frame, in GUI pixels. */
    public record Box(int left, int top, int right, int bottom)
    {
        boolean hits(final int l, final int t, final int r, final int b)
        {
            return l < right && r > left && t < bottom && b > top;
        }
    }

    /**
     * From {@link ArenaHudLayer}, at the start of each frame (it draws first): forgets the last frame's boxes. The top
     * centre stack of the last frame stays known, for the kill feed to keep out of it ({@link #centreRight}).
     */
    static void newFrame()
    {
        LAST_CENTRE.clear();
        LAST_CENTRE.addAll(CENTRE);
        CENTRE.clear();
        COVERS.clear();
        centreBottom = 0;
        announcementRoom = 0;
        announcementLeastRoom = 0;
        announcement = null;
    }

    /** From {@link ArenaHudLayer}, before this frame's stack is drawn: an elimination's announcement shows above the middle. */
    static void reserveAnnouncement(final float room, final float leastRoom, final float right, final float top, final float bottom)
    {
        announcementRoom = room;
        announcementLeastRoom = leastRoom;
        announcement = new Box(0, (int) Math.floor(top), (int) Math.ceil(right), (int) Math.ceil(bottom));
    }

    /** Whether an elimination's announcement shows this frame. */
    static boolean announcing()
    {
        return announcement != null;
    }

    /** The right of this frame's announcement between these two GUI y, 0 when it is not there. */
    static int announcementRight(final float top, final float bottom)
    {
        return announcement != null && announcement.top() < bottom && announcement.bottom() > top ? announcement.right() : 0;
    }

    /** Marks a box as taken: the free elements drawn after it keep out of it. */
    public static void cover(final float left, final float top, final float right, final float bottom)
    {
        if (right > left && bottom > top)
        {
            COVERS.add(new Box((int) Math.floor(left), (int) Math.floor(top), (int) Math.ceil(right), (int) Math.ceil(bottom)));
        }
    }

    /** A big centred text (the arena's name, an announcement), from {@link ArenaHudLayer}: the parts under the centre go below it. */
    static void coverAnnouncement(final float left, final float top, final float right, final float bottom)
    {
        cover(left, top, right, bottom);
        centreBottom = Math.max(centreBottom, (int) Math.ceil(bottom));
    }

    /**
     * The rightmost x the top centre stack reached between these two GUI y at the last frame, 0 when it did not reach
     * there: the kill feed, drawn first at the right, keeps to the right of it.
     */
    static int centreRight(final float top, final float bottom)
    {
        int right = 0;
        for (final Box box : LAST_CENTRE)
        {
            if (box.top() < bottom && box.bottom() > top)
            {
                right = Math.max(right, box.right());
            }
        }
        return right;
    }

    /**
     * The bottom of the top centre stack at the last frame, in GUI pixels, 0 when it was empty: the Influence gauge in
     * the spotlight keeps under it (it is drawn before the stack).
     */
    static int lastCentreBottom()
    {
        int bottom = 0;
        for (final Box box : LAST_CENTRE)
        {
            bottom = Math.max(bottom, box.bottom());
        }
        return bottom;
    }

    /** The boxes taken so far this frame, in GUI pixels: the kill feed steps down under them. */
    static List<Box> covers()
    {
        return Collections.unmodifiableList(COVERS);
    }

    /**
     * Where a free element of this size, wanted with its top left at (x, y), can go without covering anything drawn
     * before it this frame: there when it is clear, else the nearest clear place just beside one of the boxes in the
     * way, inside the given limits; null when there is none. The element is then marked as taken.
     */
    @Nullable
    public static int[] place(final float x, final float y, final float w, final float h, final float minY, final float maxY)
    {
        final float screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        final List<float[]> tried = new ArrayList<>();
        final List<float[]> queue = new ArrayList<>();
        queue.add(new float[] {x, y});
        float[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < queue.size() && i < 64; i++)
        {
            final float[] at = queue.get(i);
            if (at[0] < 0 || at[0] + w > screenWidth || at[1] < minY || at[1] + h > maxY || seen(tried, at))
            {
                continue;
            }
            tried.add(at);
            final double distance = Math.abs(at[0] - x) + Math.abs(at[1] - y);
            if (distance >= bestDistance)
            {
                continue;
            }
            Box hit = null;
            for (final Box box : COVERS)
            {
                if (box.hits((int) Math.floor(at[0]), (int) Math.floor(at[1]), (int) Math.ceil(at[0] + w), (int) Math.ceil(at[1] + h)))
                {
                    hit = box;
                    break;
                }
            }
            if (hit == null)
            {
                best = at;
                bestDistance = distance;
                continue;
            }
            queue.add(new float[] {at[0], hit.bottom() + GAP});
            queue.add(new float[] {at[0], hit.top() - h - GAP});
            queue.add(new float[] {hit.right() + GAP, at[1]});
            queue.add(new float[] {hit.left() - w - GAP, at[1]});
        }
        if (best == null)
        {
            return null;
        }
        cover(best[0], best[1], best[0] + w, best[1] + h);
        return new int[] {Math.round(best[0]), Math.round(best[1])};
    }

    private static boolean seen(final List<float[]> tried, final float[] at)
    {
        for (final float[] other : tried)
        {
            if (Math.abs(other[0] - at[0]) < 0.5F && Math.abs(other[1] - at[1]) < 0.5F)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * From a centred part while it draws: how far left and right it went, in GUI pixels. Without it, its box is the whole
     * middle share it may use ({@link #CENTRE_SHARE}).
     */
    public static void span(final float left, final float right)
    {
        spanLeft = left;
        spanRight = right;
    }

    /** The box of the centred part just drawn: the free elements keep out of it, the kill feed too when it is at the top. */
    private static void coverCentre(final int width, final int top, final int bottom)
    {
        if (bottom <= top)
        {
            return;
        }
        final Box box = Float.isNaN(spanLeft)
          ? new Box((int) (width * (0.5F - CENTRE_SHARE / 2)), top, (int) Math.ceil(width * (0.5F + CENTRE_SHARE / 2)), bottom)
          : new Box((int) Math.floor(spanLeft), top, (int) Math.ceil(spanRight), bottom);
        COVERS.add(box);
        if (top < LAST_TOP_LIMIT)
        {
            CENTRE.add(box);
        }
    }
}
