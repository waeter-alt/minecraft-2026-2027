package fr.kodistan.interregne.client.camera;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Keeps the aerial view readable at night and in the rain: while the AerialCamera is active, each frame is drawn at noon under a
 * dry sky with the fog pushed back, then the real time and weather are put back. Minecraft.runTick handles packets and ticks
 * before RenderFrameEvent.Pre, so only drawing ever sees the fake values; the server's time and weather are never touched and
 * leaving the view is immediate. The lightmap is rebuilt at most once per tick, always inside a frame, so it is lit as by day.
 * Rain sounds and splashes come from LevelRenderer.tickRain during the client tick: the same swap around the tick mutes them.
 * No gamma or night vision is forced: indoors and caves keep their torchlight.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class VueClaire
{
    private static final long NOON = 6000;
    private static final long DAY = 24000;
    private static final float FOG_NEAR = 4;
    private static final float FOG_FAR = 5;

    private static final Etat FRAME = new Etat();
    private static final Etat TICK = new Etat();

    private VueClaire()
    {
    }

    @SubscribeEvent
    public static void onFramePre(final RenderFrameEvent.Pre event)
    {
        FRAME.rendre();
        final ClientLevel level = Minecraft.getInstance().level;
        if (AerialCamera.active() && level != null)
        {
            FRAME.prendre(level, true);
        }
    }

    @SubscribeEvent
    public static void onFramePost(final RenderFrameEvent.Post event)
    {
        FRAME.rendre();
    }

    @SubscribeEvent
    public static void onTickPre(final ClientTickEvent.Pre event)
    {
        TICK.rendre();
        final ClientLevel level = Minecraft.getInstance().level;
        if (AerialCamera.active() && level != null)
        {
            TICK.prendre(level, false);
        }
    }

    @SubscribeEvent
    public static void onTickPost(final ClientTickEvent.Post event)
    {
        TICK.rendre();
    }

    @SubscribeEvent
    public static void onFog(final ViewportEvent.RenderFog event)
    {
        if (!AerialCamera.active() || event.getType() != FogType.NONE)
        {
            return;
        }
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN && event.getMode() != FogRenderer.FogMode.FOG_SKY)
        {
            return;
        }
        final var player = Minecraft.getInstance().player;
        if (player != null && (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)))
        {
            return;
        }
        final float far = event.getFarPlaneDistance();
        event.setNearPlaneDistance(far * FOG_NEAR);
        event.setFarPlaneDistance(far * FOG_FAR);
        event.setCanceled(true);
    }

    /**
     * One swap of real values for clear ones. Values are put back only where nothing else changed them meanwhile, so a time or
     * weather update that lands inside the swap is kept.
     */
    private static final class Etat
    {
        private ClientLevel level;
        private boolean time;
        private long dayTime;
        private long fakeTime;
        private float rain;
        private float oRain;
        private float thunder;
        private float oThunder;

        void prendre(final ClientLevel at, final boolean withTime)
        {
            level = at;
            time = withTime;
            rain = at.rainLevel;
            oRain = at.oRainLevel;
            thunder = at.thunderLevel;
            oThunder = at.oThunderLevel;
            at.setRainLevel(0);
            at.setThunderLevel(0);
            if (withTime)
            {
                dayTime = at.getLevelData().getDayTime();
                fakeTime = Math.floorDiv(dayTime, DAY) * DAY + NOON;
                // Written straight into the client data: ClientLevel.setDayTime would also flip the daylight game rule.
                at.getLevelData().setDayTime(fakeTime);
            }
        }

        void rendre()
        {
            if (level == null)
            {
                return;
            }
            if (level == Minecraft.getInstance().level)
            {
                if (level.rainLevel == 0 && level.oRainLevel == 0)
                {
                    level.rainLevel = rain;
                    level.oRainLevel = oRain;
                }
                if (level.thunderLevel == 0 && level.oThunderLevel == 0)
                {
                    level.thunderLevel = thunder;
                    level.oThunderLevel = oThunder;
                }
                if (time && level.getLevelData().getDayTime() == fakeTime)
                {
                    level.getLevelData().setDayTime(dayTime);
                }
            }
            level = null;
        }
    }
}
