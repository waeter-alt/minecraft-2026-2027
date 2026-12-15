package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBatParts;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.BatKnockback;
import fr.kodistan.interregne.arena.item.ArenaBatItem;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.network.ArenaBatHitPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Map;

/**
 * Client side of the bat (T10, mod/docs/mode-pvp.md, 5.5): the freeze frame of a hit (camera and inputs held for its
 * ticks), the charge that shakes the bat (in hand, and the whole batter seen from outside) and makes it glow once full,
 * the tick-tock of the last 5 seconds, « HOME RUN » in big for the batter and the victim, and a stand-in look while
 * the bat has no model of its own.
 */
public final class BatClientParts
{
    /** Shake at full charge, in blocks: the hand in first person, the body seen from outside. */
    private static final float HAND_SHAKE = 0.025F;
    private static final float BODY_SHAKE = 0.03F;
    private static final int TICK_TOCK_TICKS = 100;

    private static final RandomSource RANDOM = RandomSource.create();

    /** Client game time until which the camera and inputs are held; 0 when not frozen. */
    private static long frozenUntil;
    private static float frozenYaw;
    private static float frozenPitch;
    private static float cameraYaw = Float.NaN;
    private static float cameraPitch = Float.NaN;
    /** The main hand's shake, taken back before the off hand is drawn (both share one pose). */
    private static float[] handShake;
    private static int lastTickTock = -1;

    /**
     * « HOME RUN » at a hit: punched in, held, faded out, in real time (the freeze frame holds the game, not this).
     * Above the crosshair, so it never covers the announcements, which are written under it.
     */
    private static final long HOME_RUN_ZOOM_MS = 150;
    private static final long HOME_RUN_MS = 1600;
    private static final long HOME_RUN_FADE_MS = 450;
    /** Text scale in GUI pixels, its floor in screen pixels (big at any GUI scale), and the widest it may be. */
    private static final float HOME_RUN_SCALE = 3F;
    private static final float HOME_RUN_MIN_PIXELS = 48F;
    private static final float HOME_RUN_MAX_WIDTH = 0.9F;
    private static final int HOME_RUN_GAP = 14;
    private static final int HOME_RUN_COLOR = 0xFFC940;
    /** Real time of the last hit, 0 without one. */
    private static long homeRunAt;
    /** UiShot: client ticks left during which the text is shown held, 0 otherwise. */
    private static int homeRunDemoTicks;

    private BatClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
        ArenaBatItem.setFoil(BatClientParts::glows);
        modBus.addListener(ModelEvent.ModifyBakingResult.class, BatClientParts::standInModel);
        modBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_home_run"),
              BatClientParts::renderHomeRun);
            event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_bat_gauge"),
              BatClientParts::renderGauge);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> attackReleases());
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, BatClientParts::holdInputs);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, BatClientParts::holdClicks);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, BatClientParts::holdCamera);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, BatClientParts::shakeHand);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderPlayerEvent.Pre.class, BatClientParts::shakeBodyStart);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, BatClientParts::shakeBodyEnd);
    }

    /** A bat hit this player gave or took: freeze frame. */
    public static void onBatHit(final ArenaBatHitPayload payload)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.level() == null)
        {
            return;
        }
        frozenUntil = player.level().getGameTime() + payload.freezeTicks();
        frozenYaw = player.getYRot();
        frozenPitch = player.getXRot();
        cameraYaw = Float.NaN;
        cameraPitch = Float.NaN;
        homeRunAt = Util.getMillis();
        homeRunDemoTicks = 0;
    }

    private static boolean frozen()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (frozenUntil == 0 || player == null)
        {
            return false;
        }
        if (player.level().getGameTime() >= frozenUntil)
        {
            frozenUntil = 0;
            return false;
        }
        return true;
    }

    private static void holdInputs(final MovementInputUpdateEvent event)
    {
        if (frozen())
        {
            event.getInput().forwardImpulse = 0;
            event.getInput().leftImpulse = 0;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        }
    }

    private static void holdClicks(final InputEvent.InteractionKeyMappingTriggered event)
    {
        if (frozen())
        {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** The view stays as it was at the impact, whatever the mouse does (Shoulder Surfing's camera included). */
    private static void holdCamera(final ViewportEvent.ComputeCameraAngles event)
    {
        if (!frozen())
        {
            return;
        }
        final LocalPlayer player = Minecraft.getInstance().player;
        player.setYRot(frozenYaw);
        player.setXRot(frozenPitch);
        player.yRotO = frozenYaw;
        player.xRotO = frozenPitch;
        if (Float.isNaN(cameraYaw))
        {
            cameraYaw = event.getYaw();
            cameraPitch = event.getPitch();
        }
        event.setYaw(cameraYaw);
        event.setPitch(cameraPitch);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Charge

    /** How charged the player's swing is, 0 when not charging the bat. */
    private static double charge(final Player player)
    {
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof ArenaBatItem))
        {
            return 0;
        }
        return BatKnockback.charge(player.getTicksUsingItem());
    }

    /**
     * A left click while charging swings at once, as a release of the right click would (demande du 2026-12-12). The
     * game drops the attack clicks of a player using an item: this runs before it, at the start of the client tick, and
     * the release goes to the server like any other (ArenaBatItem#releaseUsing).
     */
    private static void attackReleases()
    {
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || mc.screen != null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof ArenaBatItem))
        {
            return;
        }
        if (mc.options.keyAttack.consumeClick())
        {
            while (mc.options.keyAttack.consumeClick())
            {
                // One swing per release: the other clicks of this tick go with it
            }
            mc.gameMode.releaseUsingItem(player);
        }
    }

    /** UiShot: the charge shown by the gauge, NaN when it reads the player's own. */
    private static double demoCharge = Double.NaN;

    public static void demoCharge(final double charge)
    {
        demoCharge = charge;
    }

    /**
     * The charge gauge beside the crosshair (BatGauge), only while charging: rises, white then yellow, red and shaking
     * once full. Under the vanilla crosshair's rules: hidden with the GUI, and moved with Shoulder Surfing's crosshair.
     */
    private static void renderGauge(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null)
        {
            return;
        }
        final double charge = Double.isNaN(demoCharge) ? (mc.player.isUsingItem() && mc.player.getUseItem().getItem() instanceof ArenaBatItem
          ? BatKnockback.charge(mc.player.getTicksUsingItem()) : -1) : demoCharge;
        if (charge < 0)
        {
            return;
        }
        final float[] center = fr.kodistan.interregne.client.arena.ArenaHudLayer.crosshairPos(graphics);
        int left = Math.round(center[0]) + BatGauge.GAP;
        int top = Math.round(center[1] - BatGauge.HEIGHT / 2F);
        if (BatGauge.shakes(charge))
        {
            left += RANDOM.nextInt(BatGauge.SHAKE * 2 + 1) - BatGauge.SHAKE;
            top += RANDOM.nextInt(BatGauge.SHAKE * 2 + 1) - BatGauge.SHAKE;
        }
        final int right = left + BatGauge.WIDTH;
        final int bottom = top + BatGauge.HEIGHT;
        graphics.fill(left, top, right, bottom, BatGauge.FRAME);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, BatGauge.BACK);
        final int filled = BatGauge.filled(charge);
        if (filled > 0)
        {
            graphics.fill(left + 1, bottom - 1 - filled, right - 1, bottom - 1, BatGauge.color(charge));
        }
    }

    /** The local player's bat glows once the swing is fully charged. */
    private static boolean glows(final ItemStack stack)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && stack.getItem() instanceof ArenaBatItem && charge(player) >= 1;
    }

    private static float shake(final float amplitude)
    {
        return (RANDOM.nextFloat() * 2 - 1) * amplitude;
    }

    private static void shakeHand(final RenderHandEvent event)
    {
        if (event.getHand() == InteractionHand.OFF_HAND && handShake != null)
        {
            event.getPoseStack().translate(-handShake[0], -handShake[1], -handShake[2]);
            handShake = null;
            return;
        }
        handShake = null;
        final LocalPlayer player = Minecraft.getInstance().player;
        if (event.getHand() != InteractionHand.MAIN_HAND || player == null)
        {
            return;
        }
        final double charge = charge(player);
        if (charge <= 0)
        {
            return;
        }
        final float amplitude = (float) (HAND_SHAKE * charge);
        handShake = new float[] {shake(amplitude), shake(amplitude), shake(amplitude)};
        event.getPoseStack().translate(handShake[0], handShake[1], handShake[2]);
    }

    private static final Map<Player, Boolean> SHAKEN = new java.util.WeakHashMap<>();

    private static void shakeBodyStart(final RenderPlayerEvent.Pre event)
    {
        final double charge = charge(event.getEntity());
        if (charge <= 0)
        {
            return;
        }
        final float amplitude = (float) (BODY_SHAKE * charge);
        event.getPoseStack().pushPose();
        event.getPoseStack().translate(shake(amplitude), 0, shake(amplitude));
        SHAKEN.put(event.getEntity(), true);
    }

    private static void shakeBodyEnd(final RenderPlayerEvent.Post event)
    {
        if (SHAKEN.remove(event.getEntity()) != null)
        {
            event.getPoseStack().popPose();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Each tick

    /** Tick-tock once a second over the bat's last 5 seconds, from the HUD state's countdown. */
    private static void tick()
    {
        if (homeRunDemoTicks > 0)
        {
            homeRunDemoTicks--;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ClientArena.inArena())
        {
            lastTickTock = -1;
            return;
        }
        final ArenaStatePayload state = ClientArena.state();
        final int left = state.batTicks() > 0 ? ClientArena.ticksLeft(state.batTicks()) : 0;
        if (left <= 0 || left > TICK_TOCK_TICKS)
        {
            lastTickTock = -1;
            return;
        }
        final int second = (left + 19) / 20;
        if (second != lastTickTock)
        {
            lastTickTock = second;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ArenaSounds.BAT_TICK, 1F));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // HOME RUN

    /** For UiShot: the text held in full for 2 seconds, long enough for a capture and gone before the next one. */
    public static void demoHomeRun(final boolean shown)
    {
        homeRunDemoTicks = shown ? 40 : 0;
        homeRunAt = 0;
    }

    private static void renderHomeRun(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !ClientArena.inArena())
        {
            return;
        }
        final long elapsed;
        if (homeRunDemoTicks > 0)
        {
            elapsed = HOME_RUN_ZOOM_MS;
        }
        else if (homeRunAt != 0 && Util.getMillis() - homeRunAt < HOME_RUN_MS)
        {
            elapsed = Util.getMillis() - homeRunAt;
        }
        else
        {
            homeRunAt = 0;
            return;
        }
        final float fadeLeft = (HOME_RUN_MS - elapsed) / (float) HOME_RUN_FADE_MS;
        final int alpha = (int) (Math.min(1F, fadeLeft) * 255);
        // Minecraft draws a text with almost no alpha fully opaque
        if (alpha < 8)
        {
            return;
        }
        final Font font = mc.font;
        final String text = Component.translatableWithFallback("interregne.arena.announce.home_run", "HOME RUN").getString();
        final int screenWidth = graphics.guiWidth();
        final float size = Math.max(HOME_RUN_SCALE, HOME_RUN_MIN_PIXELS / font.lineHeight / (float) mc.getWindow().getGuiScale());
        // Punched in: from half again as big down to its size; never wider than the screen allows
        final float zoom = elapsed < HOME_RUN_ZOOM_MS ? 1.5F - 0.5F * elapsed / HOME_RUN_ZOOM_MS : 1F;
        final float scale = Math.min(size * zoom, screenWidth * HOME_RUN_MAX_WIDTH / Math.max(1, font.width(text) + 2));
        final float bottom = graphics.guiHeight() / 2F - HOME_RUN_GAP;
        final int color = (alpha << 24) | HOME_RUN_COLOR;
        final int outline = (alpha << 24) | 0x1A0A00;
        graphics.pose().pushPose();
        graphics.pose().translate(screenWidth / 2F, bottom - font.lineHeight * scale, 0);
        graphics.pose().scale(scale, scale, 1);
        final int left = -font.width(text) / 2;
        graphics.drawString(font, text, left - 1, 0, outline, false);
        graphics.drawString(font, text, left + 1, 0, outline, false);
        graphics.drawString(font, text, left, -1, outline, false);
        graphics.drawString(font, text, left, 1, outline, false);
        graphics.drawString(font, text, left, 0, color, false);
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Look

    /**
     * Until the bat has a model of its own (Blockbench, lots 5 to 8), it looks like a stick instead of the missing-model
     * cube. A model put in the assets later wins on its own: this only fills a missing one.
     */
    private static void standInModel(final ModelEvent.ModifyBakingResult event)
    {
        final Map<ModelResourceLocation, BakedModel> models = event.getModels();
        final ModelResourceLocation bat = ModelResourceLocation.inventory(ArenaBatParts.BAT.getId());
        final BakedModel missing = models.get(ModelBakery.MISSING_MODEL_VARIANT);
        final BakedModel own = models.get(bat);
        if (own == null || own == missing)
        {
            final BakedModel stick = models.get(ModelResourceLocation.inventory(ResourceLocation.withDefaultNamespace("stick")));
            if (stick != null)
            {
                models.put(bat, stick);
                InterregneMod.LOGGER.info("Arène : la batte n'a pas encore de modèle, elle prend celui du bâton");
            }
        }
    }
}
