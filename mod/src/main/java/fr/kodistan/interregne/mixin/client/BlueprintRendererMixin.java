package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.Structurize;
import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.client.BlueprintRenderer;
import com.ldtteam.structurize.client.fakelevel.BlueprintBlockAccess;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import fr.kodistan.interregne.client.build.FantomeEnFond;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A ghost not built yet is built in the background ({@link FantomeEnFond}) instead of holding the frame. Meanwhile, a building
 * just turned shows its last mesh, turned by the graphics card: it does not blink.
 */
@Mixin(value = BlueprintRenderer.class, remap = false)
public abstract class BlueprintRendererMixin
{
    @Shadow
    @Final
    @Mutable
    private BlueprintBlockAccess blockAccess;
    @Shadow
    List<Entity> entities;
    @Shadow
    private List<BlockEntity> tileEntities;
    @Shadow
    private Map<RenderType, VertexBuffer> vertexBuffers;

    @Unique
    private FantomeEnFond interregne$travail;
    @Unique
    private boolean interregne$sansFond;
    /** The plan, turned as it was when this mesh was last drawn. */
    @Unique
    private RotationMirror interregne$rotation;
    @Unique
    private BlockPos interregne$ancre;
    @Unique
    private static final Map<Integer, WeakReference<BlueprintRendererMixin>> INTERREGNE$DERNIERS = new HashMap<>();

    @Shadow
    private void renderBlockLayer(final RenderType type, final Matrix4f mv, final Matrix4f p, final Vector3f pos, final BlueprintPreviewData data, final Minecraft mc)
    {
        throw new AssertionError();
    }

    @Inject(method = "drawUnsafe", at = @At("HEAD"), cancellable = true)
    private void interregne$enFond(final BlueprintPreviewData data, final BlockPos pos, final RenderLevelStageEvent ctx,
      final CallbackInfoReturnable<Map<Object, Exception>> cir)
    {
        final Blueprint plan = data.getBlueprint();
        if (vertexBuffers == null && !interregne$sansFond)
        {
            try
            {
                if (interregne$travail != null && interregne$travail.perime(data))
                {
                    interregne$travail = null;
                }
                if (interregne$travail == null)
                {
                    interregne$travail = new FantomeEnFond(data, pos.subtract(plan.getPrimaryBlockOffset()));
                }
                final FantomeEnFond.Pret pret = interregne$travail.avancer();
                if (pret == null)
                {
                    interregne$enAttendant(data, pos, ctx);
                    cir.setReturnValue(Map.of());
                    return;
                }
                blockAccess = pret.acces();
                blockAccess.setLevelSource(plan);
                blockAccess.setSolidSubstitutionOverride(null);
                blockAccess.setRenderBlocksNiceOverride(Structurize.getConfig().getClient().renderPlaceholdersNice.get());
                entities = pret.entites();
                tileEntities = pret.objets();
                vertexBuffers = pret.tampons();
            }
            catch (final RuntimeException e)
            {
                interregne$sansFond = true;
                FantomeEnFond.signaler(e, plan);
            }
            interregne$travail = null;
        }
        interregne$rotation = plan.getRotationMirror();
        interregne$ancre = plan.getPrimaryBlockOffset();
        final WeakReference<BlueprintRendererMixin> dernier = INTERREGNE$DERNIERS.get(plan.hashCode());
        if (dernier == null || dernier.get() != (Object) this)
        {
            INTERREGNE$DERNIERS.values().removeIf(r -> r.get() == null);
            INTERREGNE$DERNIERS.put(plan.hashCode(), new WeakReference<>((BlueprintRendererMixin) (Object) this));
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void interregne$abandonner(final CallbackInfo ci)
    {
        if (interregne$travail != null)
        {
            interregne$travail.abandonner();
            interregne$travail = null;
        }
    }

    @Unique
    private void interregne$enAttendant(final BlueprintPreviewData data, final BlockPos pos, final RenderLevelStageEvent ctx)
    {
        final WeakReference<BlueprintRendererMixin> dernier = INTERREGNE$DERNIERS.get(data.getBlueprint().hashCode());
        final BlueprintRendererMixin ancien = dernier == null ? null : dernier.get();
        if (ancien == null || ancien.vertexBuffers == null)
        {
            return;
        }
        final RotationMirror ecart = ancien.interregne$rotation.calcDifferenceTowards(data.getBlueprint().getRotationMirror());
        if (ecart.mirror() != Mirror.NONE)
        {
            return;
        }
        // Minecraft turns clockwise seen from above, the matrix the other way
        final float angle = -90 * ecart.rotation().ordinal();
        final Vec3 camera = ctx.getCamera().getPosition();
        final BlockPos a = ancien.interregne$ancre;
        final Matrix4f mv = new Matrix4f(ctx.getModelViewMatrix())
          .translate((float) (pos.getX() + 0.5 - camera.x), (float) (pos.getY() - camera.y), (float) (pos.getZ() + 0.5 - camera.z))
          .rotateY((float) Math.toRadians(angle))
          .translate(-a.getX() - 0.5f, -a.getY(), -a.getZ() - 0.5f);
        final Vector3f zero = new Vector3f();
        for (final RenderType type : RenderType.chunkBufferLayers())
        {
            ancien.renderBlockLayer(type, mv, ctx.getProjectionMatrix(), zero, data, Minecraft.getInstance());
        }
    }
}
