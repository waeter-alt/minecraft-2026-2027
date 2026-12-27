package fr.kodistan.interregne.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/**
 * No haze over the loaded chunks when no shader is on. Distant Horizons pushes the game's fog away, then Atmospherics writes
 * its own at the end of the same method (turquoise from 15 to 350 blocks over the plains): the loaded chunks were veiled and
 * the distant ones, drawn by Distant Horizons, were not. Pushing Atmospherics' distances away in its config would do, but
 * Solas reads them too and its nights, sunsets and rain change: hence this, which leaves the shaders alone.
 * Only the overworld's surface: water, lava, powder snow, blindness, caves, the Nether, the End and our own dimensions keep
 * their fog. The priority puts it after Atmospherics (1000).
 */
@Mixin(value = FogRenderer.class, remap = false, priority = 2000)
public abstract class BrouillardSansShaderMixin
{
    /** Past the corner of the largest render distance (32 chunks). */
    @Unique
    private static final float INTERREGNE$DEBUT = 1000F;
    @Unique
    private static final float INTERREGNE$FIN = 1100F;
    @Unique
    private static final float INTERREGNE$FONDU_S = 1F;

    @Unique
    private static Method interregne$shaderActif;
    @Unique
    private static Object interregne$iris;
    @Unique
    private static boolean interregne$irisCherche;
    /** 0 = Atmospherics' fog, 1 = none: slides over a second at the mouth of a cave biome instead of jumping. */
    @Unique
    private static float interregne$part;
    @Unique
    private static long interregne$dernier;

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void interregne$sansVoile(final Camera camera, final FogRenderer.FogMode mode, final float viewDistance, final boolean thick,
      final float partialTick, final CallbackInfo ci)
    {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || camera.getFluidInCamera() != FogType.NONE)
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        final LocalPlayer player = mc.player;
        if (level == null || level.dimension() != Level.OVERWORLD || interregne$shader()
              || player != null && (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)))
        {
            return;
        }
        final Holder<Biome> biome = level.getBiome(camera.getBlockPosition());
        final boolean grotte = biome.is(Biomes.DRIPSTONE_CAVES) || biome.is(Biomes.LUSH_CAVES) || biome.is(Biomes.DEEP_DARK);
        final long now = System.nanoTime();
        final float pas = (now - interregne$dernier) / 1.0E9F / INTERREGNE$FONDU_S;
        interregne$dernier = now;
        interregne$part = Mth.clamp(interregne$part + (grotte ? -pas : pas), 0F, 1F);
        if (interregne$part > 0)
        {
            RenderSystem.setShaderFogStart(Mth.lerp(interregne$part, RenderSystem.getShaderFogStart(), INTERREGNE$DEBUT));
            RenderSystem.setShaderFogEnd(Mth.lerp(interregne$part, RenderSystem.getShaderFogEnd(), INTERREGNE$FIN));
        }
    }

    /** Through its public API and by reflection: Iris is not a dependency of the mod. */
    @Unique
    private static boolean interregne$shader()
    {
        try
        {
            if (!interregne$irisCherche)
            {
                interregne$irisCherche = true;
                final Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                interregne$iris = api.getMethod("getInstance").invoke(null);
                interregne$shaderActif = api.getMethod("isShaderPackInUse");
            }
            return interregne$shaderActif != null && (boolean) interregne$shaderActif.invoke(interregne$iris);
        }
        catch (final ReflectiveOperationException e)
        {
            return false;
        }
    }
}
