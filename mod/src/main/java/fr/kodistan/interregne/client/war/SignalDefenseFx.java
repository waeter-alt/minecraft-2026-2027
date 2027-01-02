package fr.kodistan.interregne.client.war;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.network.SignalDefensePayload;
import fr.kodistan.interregne.war.Camps;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * A call of a town's defence, for the one who gets it: the horn, the banner ({@link BandeauGuerre}) and, for five seconds,
 * light in the world. Each guard called carries a shaft of light; waves run over the ground, out of the ranks when they draw
 * up, in towards the town hall when they fall back. Blue for his side, red for the enemy's, drawn as the siege banner is
 * ({@link SiegeBannerFx}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SignalDefenseFx
{
    private static final long DUREE_MS = 5000;
    private static final int COTES = 96;
    private static final int VAGUES = 3;
    private static final float VAGUE_S = 1.8F;
    private static final float PRES = 3F;
    private static final float LOIN = 30F;
    /** The town hall itself: the waves end at its walls. */
    private static final float HOTEL = 10F;
    private static final float[] BLANC = {1F, 1F, 1F};

    @Nullable
    private static SignalDefensePayload courant;
    private static long debut;

    private SignalDefenseFx()
    {
    }

    public static void recevoir(final SignalDefensePayload signal)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || ClientArena.inArena())
        {
            return;
        }
        courant = signal;
        debut = Util.getMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(son(signal.genre()), 1F, 1F));
        BandeauGuerre.signal(signal);
        InterregneMod.LOGGER.info("[signal] {} de {} ({}), cor {}", signal.genre(), signal.ville(), signal.camp(), son(signal.genre()).getLocation());
    }

    /** Two of the game's goat horns: a short call that leaps up an octave, and a long one that sinks. */
    private static SoundEvent son(final SignalDefensePayload.Genre genre)
    {
        return SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(genre == SignalDefensePayload.Genre.REPLI ? 5 : 1).value();
    }

    static int couleur(final SignalDefensePayload signal)
    {
        return signal.camp() == SignalDefensePayload.Camp.ENNEMI ? Camps.ENNEMI : Camps.ALLIE;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        courant = null;
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (courant == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final long ms = Util.getMillis() - debut;
        if (ms > DUREE_MS || mc.level == null)
        {
            courant = null;
            return;
        }
        final float s = ms / 1000F;
        final float fondu = Mth.clamp(Math.min(s / 0.25F, (DUREE_MS / 1000F - s) / 1.2F), 0F, 1F);
        final boolean repli = courant.genre() == SignalDefensePayload.Genre.REPLI;
        final boolean ennemi = courant.camp() == SignalDefensePayload.Camp.ENNEMI;
        final float[] rgb = SiegeBannerFx.rgb(couleur(courant));
        final RenderType type = ennemi ? SiegeBannerFx.RAYON : RenderType.lightning();
        final Vec3 cam = event.getCamera().getPosition();
        final Matrix4f m = event.getPoseStack().last().pose();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(type);
        final float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (final int id : courant.gardes())
        {
            final Entity garde = mc.level.getEntity(id);
            if (garde != null && garde.isAlive())
            {
                final Vec3 p = garde.getPosition(partial).subtract(cam);
                rayon(out, m, p.add(0, garde.getBbHeight() + 0.3, 0), 0.09F, 0.4F, 7F, rgb, fondu * (0.8F + 0.2F * Mth.sin(s * 9F)));
            }
        }
        final Vec3 centre = Vec3.atBottomCenterOf(courant.ou());
        rayon(out, m, centre.subtract(cam), 0.35F, 1.6F, 45F, rgb, fondu * 0.8F);
        for (int i = 0; i < VAGUES; i++)
        {
            final float k = (s - i * VAGUE_S / VAGUES) / VAGUE_S;
            if (k < 0F)
            {
                continue;
            }
            final float part = k % 1F;
            final float r = repli ? Mth.lerp(part, LOIN + HOTEL, HOTEL) : Mth.lerp(part, PRES, LOIN);
            vague(out, m, mc.level, centre, cam, r, rgb, fondu * Mth.sin(part * Mth.PI));
        }
        buffers.endBatch(type);
    }

    /** An upright shaft of light facing the camera, fading upwards. */
    private static void rayon(final VertexConsumer out, final Matrix4f m, final Vec3 pied, final float coeur, final float halo, final float haut, final float[] rgb, final float alpha)
    {
        final float x = (float) pied.x;
        final float y = (float) pied.y;
        final float z = (float) pied.z;
        final float loin = Mth.sqrt(x * x + z * z);
        final float a = alpha * Mth.clamp((loin - 1F) / 2F, 0F, 1F);
        if (a <= 0F)
        {
            return;
        }
        final float rx = -z / loin;
        final float rz = x / loin;
        final float[] vif = SiegeBannerFx.mix(rgb, BLANC, 0.45F);
        SiegeBannerFx.strip(out, m, x, z, rx, rz, -coeur, coeur, y, y + haut, vif, a, a, 0F, 0F);
        SiegeBannerFx.strip(out, m, x, z, rx, rz, -halo, -coeur, y, y + haut, rgb, 0F, a * 0.6F, 0F, 0F);
        SiegeBannerFx.strip(out, m, x, z, rx, rz, coeur, halo, y, y + haut, rgb, a * 0.6F, 0F, 0F, 0F);
    }

    /** One wave: a low curtain of light on the ground, both faces. */
    private static void vague(final VertexConsumer out, final Matrix4f m, final ClientLevel level, final Vec3 centre, final Vec3 cam, final float r, final float[] rgb, final float alpha)
    {
        final float[] vif = SiegeBannerFx.mix(rgb, BLANC, 0.25F);
        float x0 = 0;
        float y0 = 0;
        float z0 = 0;
        for (int i = 0; i <= COTES; i++)
        {
            final float angle = i * Mth.TWO_PI / COTES;
            final double x = centre.x + Mth.cos(angle) * r;
            final double z = centre.z + Mth.sin(angle) * r;
            final int sol = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
            final float x1 = (float) (x - cam.x);
            final float y1 = (float) ((Math.abs(sol - centre.y) > 8 ? centre.y : sol) + 0.06 - cam.y);
            final float z1 = (float) (z - cam.z);
            // A step up to a roof is left open: the curtain would stand there as a wall
            if (i > 0 && Math.abs(y1 - y0) < 2.5F)
            {
                for (final float[] face : new float[][] {{x0, y0, z0, x1, y1, z1}, {x1, y1, z1, x0, y0, z0}})
                {
                    SiegeBannerFx.vertex(out, m, face[0], face[1], face[2], vif, alpha * 0.85F);
                    SiegeBannerFx.vertex(out, m, face[3], face[4], face[5], vif, alpha * 0.85F);
                    SiegeBannerFx.vertex(out, m, face[3], face[4] + 1.6F, face[5], rgb, 0F);
                    SiegeBannerFx.vertex(out, m, face[0], face[1] + 1.6F, face[2], rgb, 0F);
                }
            }
            x0 = x1;
            y0 = y1;
            z0 = z1;
        }
    }
}
