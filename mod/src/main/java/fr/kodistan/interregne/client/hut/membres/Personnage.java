package fr.kodistan.interregne.client.hut.membres;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * A player's figure in the letter and the celebration, any skin (the one who invites, or yourself), one arm raised.
 * The class screen's {@code Mannequin} only wears the local player's skin and has no left-arm pose, so this one draws
 * the bare player model itself: no armour, no item, which neither scene needs. Same framing as {@code Mannequin}:
 * feet at ({@code cx}, {@code pied}), {@code haut} GUI units for two blocks, {@code yaw} positive faces the screen's
 * right.
 */
final class Personnage
{
    enum Pose
    {
        /** Right arm up (the mock-up's {@code leve}). */
        LEVE,
        /** Left arm up ({@code leveG}). */
        LEVE_G
    }

    @Nullable
    private static PlayerModel<LivingEntity> large;
    @Nullable
    private static PlayerModel<LivingEntity> fin;

    private Personnage()
    {
    }

    private static PlayerModel<LivingEntity> modele(final boolean slim)
    {
        if (slim)
        {
            if (fin == null)
            {
                fin = new PlayerModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
            }
            return fin;
        }
        if (large == null)
        {
            large = new PlayerModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        }
        return large;
    }

    static void dessiner(final GuiGraphics g, final PlayerSkin skin, final double cx, final double pied, final double haut, final double yaw, final double pitch,
      final Pose pose, final double temps)
    {
        final PlayerModel<LivingEntity> m = modele(skin.model() == PlayerSkin.Model.SLIM);
        poser(m, pose, (float) temps);
        final float echelle = (float) (haut / 2);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, pied - echelle, 150);
        g.pose().scale(echelle, echelle, -echelle);
        g.pose().mulPose(new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf().rotateX((float) -pitch)));
        // Turned around the middle of the body, then back down to the feet
        g.pose().translate(0, -1, 0);
        g.pose().mulPose(Axis.YP.rotation((float) yaw));
        // As LivingEntityRenderer lays a model out
        g.pose().scale(-1, -1, 1);
        g.pose().translate(0, -1.501F, 0);
        Lighting.setupForEntityInInventory();
        m.renderToBuffer(g.pose(), g.bufferSource().getBuffer(RenderType.entityTranslucent(skin.texture())), 0xF000F0, OverlayTexture.NO_OVERLAY, -1);
        g.flush();
        g.pose().popPose();
        Lighting.setupFor3DItems();
        // Its depth would hide what is drawn over it afterwards (the parchment's text, a toast)
        RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    /** The mock-up's {@code pose3} in vanilla rotations, arms breathing with {@code t} seconds. */
    private static void poser(final PlayerModel<LivingEntity> m, final Pose pose, final float t)
    {
        m.young = false;
        m.riding = false;
        m.crouching = false;
        final float e = Mth.sin(t * 1.35F) * 0.05F;
        rot(m.head, -0.18F, 0, 0);
        rot(m.body, 0, 0, 0);
        rot(m.rightLeg, 0, 0.04F, 0.04F);
        rot(m.leftLeg, 0, -0.04F, -0.04F);
        if (pose == Pose.LEVE)
        {
            rot(m.rightArm, -2.75F + e * 2, 0, -0.3F);
            rot(m.leftArm, -0.3F, 0, -0.35F);
        }
        else
        {
            rot(m.leftArm, -2.75F - e * 2, 0, 0.3F);
            rot(m.rightArm, -0.3F, 0, 0.35F);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.hat.visible = true;
    }

    private static void rot(final ModelPart p, final float x, final float y, final float z)
    {
        p.xRot = x;
        p.yRot = y;
        p.zRot = z;
    }
}
