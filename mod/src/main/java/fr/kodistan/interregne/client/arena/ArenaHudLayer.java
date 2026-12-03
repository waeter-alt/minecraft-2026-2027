package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * The PvP HUD (mod/docs/mode-pvp.md, 6.1), drawn only in an arena, where the mod's own HUD hides: the arena's name in big
 * at the entry, the announcements, the kill feed under the vanilla effect icons, the ammunition and the streak bottom
 * right, the active bonuses and the session's Influence top left. The vanilla HUD stays.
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
    private static final int PURPLE = 0xFFB27CFF;
    private static final int LOW = 0xFFFF5555;
    private static final int ENEMY = 0xFFFF6B5A;

    private static final int PLATE = 0xC0181410;
    private static final int PLATE_EDGE = 0xFF000000;
    private static final int PLATE_LIGHT = 0xFF4A3B2A;
    private static final int VELVET = 0xE02E1A52;
    private static final int VELVET_EDGE = 0xFF140A28;
    private static final int VELVET_LIGHT = 0xFF4E3282;
    private static final int FEED_BACK = 0x90000000;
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

        /** Under 20 % of the cap: the count turns red. */
        static boolean lowAmmo(final int ammo, final int cap)
        {
            return cap > 0 && ammo * 5 < cap;
        }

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
        final Font font = mc.font;
        final long now = System.currentTimeMillis();
        final double guiScale = mc.getWindow().getGuiScale();
        final float scale = guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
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
        topLeft(graphics, font, state, FMLEnvironment.production ? MARGIN : Math.max(MARGIN, (int) Math.ceil(DEV_OVERLAY_BOTTOM / scale)));
        final int feedTop = (int) Math.ceil(Layout.feedTop(beneficial, harmful, mc.isDemo(), (int) (MARGIN * scale)) / scale);
        killFeed(graphics, font, width, feedTop, now);
        bottomRight(graphics, font, state, width, height);
        graphics.pose().popPose();

        batCircle(graphics, state);
        center(graphics, font, guiScale, now);
    }

    // Top left: bonuses, then the session's Influence

    private static void topLeft(final GuiGraphics graphics, final Font font, final ArenaStatePayload state, final int top)
    {
        final Minecraft mc = Minecraft.getInstance();
        int y = top;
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
            final TextureAtlasSprite sprite = mc.getMobEffectTextures().get(bonusEffect(bonus.type()));
            graphics.blit(MARGIN + 3, y + 2, 0, ICON, ICON, sprite);
            // The last 3 seconds in red: the bonus is about to go
            graphics.drawString(font, seconds, MARGIN + 3 + ICON + 3, y + 4, ticks <= 60 ? LOW : WHITE, true);
            y += PLATE_HEIGHT + 2;
        }
        final String earned = "+" + state.influence();
        final int right = MARGIN + 3 + ICON + 3 + font.width(earned) + 4;
        InterregneHud.roundedPlate(graphics, MARGIN, y, right, y + PLATE_HEIGHT, VELVET, VELVET_EDGE, VELVET_LIGHT);
        graphics.blit(INFLUENCE_ICON, MARGIN + 3, y + 2, ICON, ICON, 0, 0, 16, 16, 16, 16);
        graphics.drawString(font, earned, MARGIN + 3 + ICON + 3, y + 4, PURPLE, true);
    }

    private static Holder<MobEffect> bonusEffect(final String type)
    {
        return switch (type)
        {
            case "hate" -> MobEffects.MOVEMENT_SPEED;
            case "bond" -> MobEffects.JUMP;
            case "rage" -> MobEffects.DAMAGE_BOOST;
            case "bouclier" -> MobEffects.ABSORPTION;
            default -> MobEffects.LUCK;
        };
    }

    // Top right: the kill feed, under the effect icons

    private static void killFeed(final GuiGraphics graphics, final Font font, final int screenWidth, final int top, final long now)
    {
        final List<ClientArena.Received> lines = Layout.feed(ClientArena.events(), ClientArena.Received::atMillis,
          received -> received.event().kind() == ArenaEventPayload.Kind.KILL, now);
        int y = top;
        for (final ClientArena.Received line : lines)
        {
            feedLine(graphics, font, line.event(), screenWidth - MARGIN, y);
            y += FEED_LINE + 1;
        }
    }

    private static void feedLine(final GuiGraphics graphics, final Font font, final ArenaEventPayload event, final int right, final int y)
    {
        final String victim = name(font, event.victimName());
        if (!event.hasKiller())
        {
            final String fell = Component.translatable("interregne.arena.hud.fell", victim).getString();
            final int left = right - font.width(fell) - 6;
            graphics.fill(left, y, right, y + FEED_LINE, FEED_BACK);
            graphics.drawString(font, fell, left + 3, y + 2, GREY, true);
            return;
        }
        final String killer = name(font, event.killerName());
        final boolean paid = event.paid();
        final int unpaidWidth = paid ? 0 : 2 + 8 + 1 + font.width("0");
        final int lineWidth = 3 + font.width(killer) + 3 + FEED_ICON + 3 + font.width(victim) + unpaidWidth + 3;
        final int left = right - lineWidth;
        graphics.fill(left, y, right, y + FEED_LINE, FEED_BACK);
        int x = left + 3;
        graphics.drawString(font, killer, x, y + 2, paid ? nameColor(event.killer(), event.killerColony()) : GREY, true);
        x += font.width(killer) + 3;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y + 1, 0);
        graphics.pose().scale(FEED_ICON / 16F, FEED_ICON / 16F, 1);
        graphics.renderItem(new ItemStack(event.reinforcement() ? Items.WHITE_BANNER : Items.IRON_SWORD), 0, 0);
        graphics.pose().popPose();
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

    /** Oneself in gold, one's colony in its color, the others in white. */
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
            return color == null ? WHITE : 0xFF000000 | color;
        }
        return WHITE;
    }

    private static String name(final Font font, final String name)
    {
        final int widest = font.width(LONGEST_NAME);
        return font.width(name) <= widest ? name : font.plainSubstrByWidth(name, widest - font.width("…")) + "…";
    }

    // Bottom right: the streak over the ammunition

    private static void bottomRight(final GuiGraphics graphics, final Font font, final ArenaStatePayload state, final int screenWidth, final int screenHeight)
    {
        final int right = screenWidth - MARGIN;
        int bottom = screenHeight - MARGIN;
        final ItemStack ammo = ammoIcon(state);
        if (!ammo.isEmpty())
        {
            final String count = state.recharge() ? "" : state.ammo() + "/" + state.ammoCap();
            final int left = right - (3 + ICON + (count.isEmpty() ? 0 : 3 + font.width(count)) + 4);
            InterregneHud.roundedPlate(graphics, left, bottom - PLATE_HEIGHT, right, bottom, PLATE, PLATE_EDGE, PLATE_LIGHT);
            item(graphics, ammo, left + 3, bottom - PLATE_HEIGHT + 2);
            if (!count.isEmpty())
            {
                graphics.drawString(font, count, left + 3 + ICON + 3, bottom - PLATE_HEIGHT + 4,
                  Layout.lowAmmo(state.ammo(), state.ammoCap()) ? LOW : WHITE, true);
            }
            bottom -= PLATE_HEIGHT + 2;
        }
        if (state.streak() > 0)
        {
            final String streak = Integer.toString(state.streak());
            final int left = right - (3 + ICON + 3 + Math.max(font.width(streak), font.width("00")) + 4);
            InterregneHud.roundedPlate(graphics, left, bottom - PLATE_HEIGHT, right, bottom, PLATE, PLATE_EDGE, PLATE_LIGHT);
            item(graphics, new ItemStack(Items.SKELETON_SKULL), left + 3, bottom - PLATE_HEIGHT + 2);
            graphics.drawString(font, streak, left + 3 + ICON + 3, bottom - PLATE_HEIGHT + 4, state.streak() >= 3 ? GOLD : WHITE, true);
        }
    }

    /** The kit's ammunition item; a melee kit shows a clock: its crystals shorten the cooldowns, there is nothing to count. */
    private static ItemStack ammoIcon(final ArenaStatePayload state)
    {
        if (state.recharge())
        {
            return new ItemStack(Items.CLOCK);
        }
        final ResourceLocation id = ResourceLocation.tryParse(state.ammoItem());
        if (state.ammoItem().isEmpty() || id == null || !BuiltInRegistries.ITEM.containsKey(id))
        {
            return ItemStack.EMPTY;
        }
        final Item item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item);
    }

    private static void item(final GuiGraphics graphics, final ItemStack stack, final int x, final int y)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(ICON / 16F, ICON / 16F, 1);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popPose();
    }

    /**
     * Where the crosshair is, in GUI coordinates: the bat's circle (T10) is drawn around it. The middle of the screen;
     * with Shoulder Surfing's camera the crosshair moves, and this is the one place to read it from.
     */
    static float[] crosshairPos(final GuiGraphics graphics)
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

    // Middle: the arena's name at the entry, then the announcements, under the crosshair

    private static void center(final GuiGraphics graphics, final Font font, final double guiScale, final long now)
    {
        final int top = graphics.guiHeight() / 2 + 14;
        final ArenaEnterPayload arena = ClientArena.arena();
        final long sinceEntry = now - ClientArena.enteredAtMillis();
        if (arena != null && sinceEntry < Announcer.ENTRY_MS)
        {
            bigText(graphics, font, guiScale, top, arena.name(), GOLD, null, sinceEntry, Announcer.ENTRY_MS, Announcer.ENTRY_FADE_MS);
            return;
        }
        final Announcer.Announcement shown = Announcer.current();
        if (shown == null)
        {
            return;
        }
        final String title = Component.translatable(shown.titleKey()).getString();
        final String who = shown.streakKey() == null ? shown.who()
          : Component.translatable("interregne.arena.announce.by", shown.who(), Component.translatable(shown.streakKey()).getString()).getString();
        bigText(graphics, font, guiScale, top, title, shown.mine() ? GOLD : ENEMY, who, now - Announcer.currentStartedAt(),
          Announcer.SHOWN_MS, Announcer.FADE_MS);
    }

    private static void bigText(final GuiGraphics graphics, final Font font, final double guiScale, final int top, final String title,
                                final int color, final String under, final long elapsed, final long total, final long fade)
    {
        final float alpha = Layout.alpha(elapsed, total, fade);
        final int a = (int) (alpha * 255);
        // Minecraft draws a text with almost no alpha fully opaque
        if (a < 8)
        {
            return;
        }
        final int screenWidth = graphics.guiWidth();
        final float titleSize = Math.max(TITLE_SCALE, TITLE_MIN_PIXELS / 8F / (float) guiScale);
        final float titleScale = Layout.fit(titleSize * Layout.zoom(elapsed, Announcer.ZOOM_MS), font.width(title), screenWidth);
        drawCentered(graphics, font, title, screenWidth / 2F, top, titleScale, (a << 24) | (color & 0xFFFFFF));
        if (under != null && !under.isEmpty())
        {
            final float underScale = Layout.fit(Math.max(SUBTITLE_SCALE, SUBTITLE_MIN_PIXELS / 8F / (float) guiScale), font.width(under), screenWidth);
            drawCentered(graphics, font, under, screenWidth / 2F, top + 8 * Layout.fit(titleSize, font.width(title), screenWidth) + 3, underScale,
              (a << 24) | 0xFFFFFF);
        }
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
