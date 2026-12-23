package fr.kodistan.interregne.client.arena.giant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.giant.GiantAnimatable;
import fr.kodistan.interregne.client.arena.parts.BatGauge;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.Set;

/**
 * The fists that glow while the hammer charges (docs/oneshot/arenes-geant-conception.md, 4.3): the fist bones' cubes
 * drawn again, a little bigger, emissive, in the bat gauge's colours (white, yellow from half, red when full). Not
 * GeckoLib's auto glow layer: it derives a mask from the model's texture, and ours is the player's skin.
 */
public final class GiantGlowLayer extends GeoRenderLayer<GiantAnimatable>
{
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/geant/lueur.png");
    private static final Set<String> FISTS = Set.of("poing_droit", "poing_gauche");
    /** How much bigger than the fist, around its middle. */
    private static final float GROW = 1.15F;
    /** Opacity from a bare start to a full charge, and the red's pulse on top. */
    private static final float ALPHA_MIN = 0.35F;
    private static final float ALPHA_MAX = 0.8F;
    private static final float PULSE = 0.15F;

    private final GiantRenderer giant;

    public GiantGlowLayer(final GiantRenderer renderer)
    {
        super(renderer);
        this.giant = renderer;
    }

    @Override
    public void renderForBone(final PoseStack pose, final GiantAnimatable animatable, final GeoBone bone, final RenderType renderType,
      final MultiBufferSource buffers, final VertexConsumer buffer, final float partialTick, final int packedLight, final int packedOverlay)
    {
        if (!FISTS.contains(bone.getName()) || bone.isHidden())
        {
            return;
        }
        final Entity entity = giant.getCurrentEntity();
        final GiantClientParts.GiantView view = entity == null ? null : GiantClientParts.view(entity.getId());
        if (view == null || !view.charging())
        {
            return;
        }
        final double charge = view.charge();
        float alpha = ALPHA_MIN + (ALPHA_MAX - ALPHA_MIN) * (float) Math.min(1, charge);
        if (charge >= 1)
        {
            alpha = Math.min(1, alpha + PULSE * Mth.sin((entity.tickCount + partialTick) * 0.6F));
        }
        final int color = ((int) (alpha * 255) << 24) | (BatGauge.color(charge) & 0xFFFFFF);
        final Vector3f middle = middle(bone);
        pose.pushPose();
        pose.translate(middle.x, middle.y, middle.z);
        pose.scale(GROW, GROW, GROW);
        pose.translate(-middle.x, -middle.y, -middle.z);
        renderer.renderCubesOfBone(pose, bone, buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)), LightTexture.FULL_BRIGHT,
          OverlayTexture.NO_OVERLAY, color);
        pose.popPose();
    }

    /** The middle of the bone's cubes, in the model's units, to grow the glow around the fist and not the wrist. */
    private static Vector3f middle(final GeoBone bone)
    {
        final Vector3f min = new Vector3f(Float.MAX_VALUE);
        final Vector3f max = new Vector3f(-Float.MAX_VALUE);
        for (final GeoCube cube : bone.getCubes())
        {
            for (final GeoQuad quad : cube.quads())
            {
                if (quad == null)
                {
                    continue;
                }
                for (final GeoVertex vertex : quad.vertices())
                {
                    min.min(vertex.position());
                    max.max(vertex.position());
                }
            }
        }
        return min.x > max.x ? new Vector3f() : min.add(max).mul(0.5F);
    }
}
