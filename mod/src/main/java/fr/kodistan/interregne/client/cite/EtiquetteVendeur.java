package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;

/**
 * The vanilla name tag of a vendor, same place and same size, made readable: gold letters with a dark outline on a darker
 * plate, never dimmed by the night. Same steps as {@code EntityRenderer.renderNameTag}, whose colours are not adjustable.
 */
public final class EtiquetteVendeur
{
    private static final int TEXTE = 0xFFFFD75E;
    private static final int CONTOUR = 0xFF1E1208;
    private static final int FOND = 0xB01E1208;
    /** Through a wall, as faint as vanilla's. */
    private static final int TEXTE_CACHE = 0x20FFD75E;

    private EtiquetteVendeur()
    {
    }

    public static void dessiner(final Entity entity, final Component nom, final PoseStack pose, final MultiBufferSource buffers, final float partiel)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Vec3 at = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getViewYRot(partiel));
        if (at == null || !ClientHooks.isNameplateInRenderDistance(entity, mc.getEntityRenderDispatcher().distanceToSqr(entity)))
        {
            return;
        }
        pose.pushPose();
        pose.translate(at.x, at.y + 0.5, at.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.025F, -0.025F, 0.025F);
        final float x = -mc.font.width(nom) / 2;
        mc.font.drawInBatch(nom, x, 0, TEXTE_CACHE, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, FOND, LightTexture.FULL_BRIGHT);
        mc.font.drawInBatch8xOutline(nom.getVisualOrderText(), x, 0, TEXTE, CONTOUR, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
