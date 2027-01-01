package fr.kodistan.interregne.client.cite.foule;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Draws the crowd right after the entities, without any entity and without the entity renderers: the passers-by are
 * grouped by skin (one texture bind per skin per frame) and each gets the level of detail {@link FouleNiveaux} picks.
 * Close by, a player model posed by hand with its walk, a child's (the model's young scales) for a child; farther, the
 * same model with still limbs and no hat layer; far away, one quad facing the camera with a picture of the skin
 * ({@link FouleSkins#atlas()}), all of them in one batch. A child's picture fills 18/32 of the quad from its feet, as the
 * young model does a player's height, so nobody changes size where the model gives way to the quad. No
 * shadow, no name, no layer (armour, held item), no hit box. Lit by the block and sky light where each one stands, through
 * the entities' own render type, so it takes the same light and fog as an entity (and a shaderpack's entity program).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FouleRenderer
{
    private static final float ECHELLE = 0.9375f;
    /** Size of an impostor's quad in the world (blocks): a player's height and its width with the arms, at the models' scale, whatever the atlas' resolution. */
    private static final float HAUT = 2f * ECHELLE;
    private static final float LARGE = 1f * ECHELLE;

    /** Settings of the moment (the bench lowers them step by step when a measure fails). */
    public static FouleNiveaux niveaux = FouleNiveaux.DEFAUT;

    private static PlayerModel<LivingEntity> large;
    private static PlayerModel<LivingEntity> fin;

    private static double[] distance2 = new double[0];
    private static boolean[] visible = new boolean[0];
    private static byte[] niveau = new byte[0];
    private static double[] px = new double[0];
    private static double[] py = new double[0];
    private static double[] pz = new double[0];
    private static final BlockPos.MutableBlockPos LUMIERE = new BlockPos.MutableBlockPos();

    /** Last frame: passers-by drawn with the model, and as impostors (read by the bench). */
    private static int dessinesModele;
    private static int dessinesImposteurs;

    private FouleRenderer()
    {
    }

    public static int dessinesModele()
    {
        return dessinesModele;
    }

    public static int dessinesImposteurs()
    {
        return dessinesImposteurs;
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            return;
        }
        dessinesModele = 0;
        dessinesImposteurs = 0;
        final Minecraft mc = Minecraft.getInstance();
        if (!FouleClient.actif() || mc.level == null)
        {
            return;
        }
        final int n = FouleClient.nombre();
        if (n == 0)
        {
            return;
        }
        if (distance2.length < n)
        {
            distance2 = new double[n];
            visible = new boolean[n];
            niveau = new byte[n];
            px = new double[n];
            py = new double[n];
            pz = new double[n];
        }
        final float t = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final Vec3 cam = event.getCamera().getPosition();
        final Frustum frustum = event.getFrustum();
        final FouleNiveaux reglage = niveaux;
        final double loin = Math.min(reglage.loin, mc.options.getEffectiveRenderDistance() * 16.0);
        final double loin2 = loin * loin;
        for (int i = 0; i < n; i++)
        {
            final double x = FouleClient.x(i, t);
            final double y = FouleClient.y(i, t);
            final double z = FouleClient.z(i, t);
            px[i] = x;
            py[i] = y;
            pz[i] = z;
            final double d2 = Mth.lengthSquared(x - cam.x, y + 0.9 - cam.y, z - cam.z);
            distance2[i] = d2;
            visible[i] = !FouleClient.dedans(i) && d2 <= loin2 && frustum.isVisible(new AABB(x - 0.5, y, z - 0.5, x + 0.5, y + 2.0, z + 0.5));
        }
        final int modeles = reglage.choisir(distance2, visible, n, niveau);

        final PoseStack pose = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (modeles > 0)
        {
            modeles(mc, pose, buffers, cam, t, n);
        }
        imposteurs(mc, pose, buffers, cam, n);
    }

    private static void modeles(final Minecraft mc, final PoseStack pose, final MultiBufferSource.BufferSource buffers, final Vec3 cam, final float t, final int n)
    {
        if (large == null)
        {
            large = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            fin = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        for (int s = 0; s < FouleSkins.nombre(); s++)
        {
            final FouleSkins.Skin skin = FouleSkins.skin(s);
            final PlayerModel<LivingEntity> model = skin.slim() ? fin : large;
            RenderType type = null;
            VertexConsumer out = null;
            for (int i = 0; i < n; i++)
            {
                final byte lod = niveau[i];
                if ((lod != FouleNiveaux.PROCHE && lod != FouleNiveaux.MOYEN) || FouleSkins.index(FouleClient.peau(i)) != s)
                {
                    continue;
                }
                if (out == null)
                {
                    type = RenderType.entityCutoutNoCull(skin.texture());
                    out = buffers.getBuffer(type);
                }
                // EntityModel.young is true until set: left alone, every adult was drawn as a child
                model.young = FouleClient.enfant(i);
                poser(model, lod == FouleNiveaux.PROCHE, FouleClient.pas(i, t), FouleClient.ampleur(i, t));
                pose.pushPose();
                pose.translate(px[i] - cam.x, py[i] - cam.y, pz[i] - cam.z);
                pose.mulPose(Axis.YP.rotationDegrees(180f - FouleClient.lacet(i, t)));
                final float e = ECHELLE * FouleClient.taille(i);
                pose.scale(-e, -e, e);
                pose.translate(0f, -1.501f, 0f);
                model.renderToBuffer(pose, out, lumiere(mc, i), OverlayTexture.NO_OVERLAY, FouleClient.teinte(i));
                pose.popPose();
                dessinesModele++;
            }
            if (type != null)
            {
                buffers.endBatch(type);
            }
        }
    }

    /**
     * The model as HumanoidModel would pose a walking mob, without an entity: arms and legs swing with the stride, head
     * straight; a still one (middle distance) keeps every limb at rest and leaves the hat layer out.
     */
    private static void poser(final PlayerModel<LivingEntity> m, final boolean anime, final float pas, final float ampleur)
    {
        final float a = anime ? Mth.cos(pas * 0.6662f) * ampleur : 0f;
        final float b = anime ? Mth.cos(pas * 0.6662f + Mth.PI) * ampleur : 0f;
        zero(m.head);
        zero(m.body);
        zero(m.rightArm);
        zero(m.leftArm);
        zero(m.rightLeg);
        zero(m.leftLeg);
        m.rightArm.xRot = b;
        m.leftArm.xRot = a;
        m.rightLeg.xRot = a * 1.4f;
        m.leftLeg.xRot = b * 1.4f;
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.hat.visible = anime;
    }

    private static void zero(final ModelPart part)
    {
        part.xRot = 0f;
        part.yRot = 0f;
        part.zRot = 0f;
    }

    private static int lumiere(final Minecraft mc, final int i)
    {
        LUMIERE.set(Mth.floor(px[i]), Mth.floor(py[i] + 1.6), Mth.floor(pz[i]));
        return LevelRenderer.getLightColor(mc.level, LUMIERE);
    }

    private static void imposteurs(final Minecraft mc, final PoseStack pose, final MultiBufferSource.BufferSource buffers, final Vec3 cam, final int n)
    {
        RenderType type = null;
        VertexConsumer out = null;
        final Matrix4f m = pose.last().pose();
        final float du = 1f / 2f;
        final float dv = 1f / FouleSkins.nombre();
        for (int i = 0; i < n; i++)
        {
            if (niveau[i] != FouleNiveaux.IMPOSTEUR)
            {
                continue;
            }
            if (out == null)
            {
                type = RenderType.entityCutoutNoCull(FouleSkins.atlas());
                out = buffers.getBuffer(type);
            }
            final float x = (float) (px[i] - cam.x);
            final float y = (float) (py[i] - cam.y);
            final float z = (float) (pz[i] - cam.z);
            final float len = Math.max(1e-3f, Mth.sqrt(x * x + z * z));
            // Looking along (x, z), the viewer's right hand is (-z, x)
            final float taille = FouleClient.taille(i);
            final float haut = HAUT * taille;
            final float rx = -z / len * LARGE * taille / 2f;
            final float rz = x / len * LARGE * taille / 2f;
            final float nx = -x / len;
            final float nz = -z / len;
            // Front picture when the passer-by faces the camera (Minecraft's yaw: 0 looks south, +z)
            final double yaw = Math.toRadians(FouleClient.lacet(i, 1f));
            final boolean face = -Math.sin(yaw) * nx + Math.cos(yaw) * nz > 0;
            final float u0 = face ? 0f : du;
            final float u1 = u0 + du;
            final float v0 = FouleSkins.index(FouleClient.peau(i)) * dv;
            final float v1 = v0 + dv;
            final int light = lumiere(mc, i);
            final int teinte = FouleClient.teinte(i);
            out.addVertex(m, x - rx, y, z - rz).setColor(teinte).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, 0f, nz);
            out.addVertex(m, x + rx, y, z + rz).setColor(teinte).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, 0f, nz);
            out.addVertex(m, x + rx, y + haut, z + rz).setColor(teinte).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, 0f, nz);
            out.addVertex(m, x - rx, y + haut, z - rz).setColor(teinte).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, 0f, nz);
            dessinesImposteurs++;
        }
        if (type != null)
        {
            buffers.endBatch(type);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Rechargement
    {
        private Rechargement()
        {
        }

        @SubscribeEvent
        public static void onReload(final RegisterClientReloadListenersEvent event)
        {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> {
                FouleSkins.oublier();
                large = null;
                fin = null;
            });
        }
    }
}
