package fr.kodistan.interregne.client.cite;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;

/**
 * The vanilla name tag of a vendor, same place and same size, made readable: gold letters on a darker plate, never dimmed by
 * the night. Vanilla lays its plate over the letters, which greys them: here it stands behind.
 */
public final class EtiquetteVendeur
{
    private static final int TEXTE = 0xFFFFD75E;
    private static final int FOND = 0xB01E1208;
    /** Through a wall, as faint as vanilla's. */
    private static final int TEXTE_CACHE = 0x20FFD75E;
    /** Away from the eye, in font pixels: enough for the depth test at the far end of a tag's range. */
    private static final float DERRIERE = -0.4F;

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
        if (surUnTexte(mc, entity.getPosition(partiel).add(at.x, at.y + 0.5, at.z), mc.font.width(nom)))
        {
            return;
        }
        pose.pushPose();
        pose.translate(at.x, at.y + 0.5, at.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.025F, -0.025F, 0.025F);
        final Matrix4f matrix = pose.last().pose();
        final int largeur = mc.font.width(nom);
        final float x = -largeur / 2;
        final VertexConsumer fond = buffers.getBuffer(RenderType.textBackground());
        fond.addVertex(matrix, x - 1, -1, DERRIERE).setColor(FOND).setLight(LightTexture.FULL_BRIGHT);
        fond.addVertex(matrix, x - 1, 9, DERRIERE).setColor(FOND).setLight(LightTexture.FULL_BRIGHT);
        fond.addVertex(matrix, x + largeur + 1, 9, DERRIERE).setColor(FOND).setLight(LightTexture.FULL_BRIGHT);
        fond.addVertex(matrix, x + largeur + 1, -1, DERRIERE).setColor(FOND).setLight(LightTexture.FULL_BRIGHT);
        mc.font.drawInBatch(nom, x, 0, TEXTE_CACHE, false, matrix, buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        mc.font.drawInBatch(nom, x, 0, TEXTE, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** « Messager » was written across the hearts and the food (G9): over a text of the HUD, neither can be read. */
    private static boolean surUnTexte(final Minecraft mc, final Vec3 at, final int largeur)
    {
        final double[] ecran = mc.screen != null || mc.options.hideGui ? null : WorldArrows.ecran(at);
        if (ecran == null)
        {
            return false;
        }
        final int w = mc.getWindow().getGuiScaledWidth();
        final int h = mc.getWindow().getGuiScaledHeight();
        final double pixel = WorldArrows.parBloc(at) * h * 0.025;
        final double x = ecran[0] * w;
        final double y = ecran[1] * h;
        final int[] boite = {(int) (x - largeur * pixel / 2), (int) (y - pixel), (int) (x + largeur * pixel / 2), (int) (y + 9 * pixel)};
        return !ZonesReservees.libre(boite, ZonesReservees.occupees(mc, w, h));
    }
}
