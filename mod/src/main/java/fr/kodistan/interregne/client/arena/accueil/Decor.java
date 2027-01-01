package fr.kodistan.interregne.client.arena.accueil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * What the film lights up in the arena: the objective's circle and the heart over a pedestal. Drawn for the film only and
 * lower than in play, where the circle's wall must be seen from afar: here it would hide the character and the card.
 */
final class Decor
{
    /** How high the circle's beam goes: it must die out under the objective's card. */
    static final double FAISCEAU = 3.4;
    static final double FAISCEAU_RAYON = 0.38;
    static final int SECTEURS = 96;
    /** Rings of the floor's tint, the last one being the bright edge. */
    static final int BANDES = 5;

    /** The game's own ground texture, plain white: this type is the one that shader packs draw well. */
    private static final ResourceLocation BLANC = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/misc/zone_white.png");
    private static final double BORD = 0.24;
    private static final double VOILE = 1.1;
    private static final double LEVEE = 0.035;
    private static final int COTES = 12;
    private static final double COLONNE_RAYON = 0.42;
    private static final double COLONNE = 14;
    private static final double COEUR_HAUT = 1.55;
    private static final float COEUR_TAILLE = 0.9F;

    private static final int OR = 0xFFCC40;
    private static final int VERT = 0x59F266;
    private static final int LUEUR = 0xFFE88A;
    private static final int ROUGE = 0xFF4545;

    private Decor()
    {
    }

    static RenderType type()
    {
        return RenderType.beaconBeam(BLANC, true);
    }

    /** The middle radius of a band of the circle: where the ground under it is read. */
    static double rayon(final int bande, final double rayon)
    {
        return bande == BANDES - 1 ? rayon - BORD / 2 : (bande + 0.5) * (rayon - BORD) / (BANDES - 1);
    }

    /**
     * @param sols   the ground's height over the centre, by band then by sector: each piece lies flat on its own ground
     * @param prise  0 nobody in it, 1 being taken
     */
    static void cercle(final PoseStack.Pose pose, final VertexConsumer out, final Vec3 centre, final double rayon, final float[] sols, final double prise)
    {
        final int couleur = melange(OR, VERT, prise);
        for (int s = 0; s < SECTEURS; s++)
        {
            final double a0 = Math.PI * 2 * s / SECTEURS;
            final double a1 = Math.PI * 2 * (s + 1) / SECTEURS;
            final double c0 = Math.cos(a0);
            final double s0 = Math.sin(a0);
            final double c1 = Math.cos(a1);
            final double s1 = Math.sin(a1);
            for (int bande = 0; bande < BANDES; bande++)
            {
                final boolean bord = bande == BANDES - 1;
                final double dedans = bord ? rayon - BORD : bande * (rayon - BORD) / (BANDES - 1);
                final double dehors = bord ? rayon : (bande + 1) * (rayon - BORD) / (BANDES - 1);
                final double y = centre.y + sols[bande * SECTEURS + s] + LEVEE;
                final int teinte = argb(couleur, bord ? 0.95 : 0.2);
                quad(out, pose, centre.x + c0 * dedans, y, centre.z + s0 * dedans, teinte, centre.x + c0 * dehors, y, centre.z + s0 * dehors, teinte,
                  centre.x + c1 * dehors, y, centre.z + s1 * dehors, teinte, centre.x + c1 * dedans, y, centre.z + s1 * dedans, teinte);
            }
            final double pied = centre.y + sols[(BANDES - 1) * SECTEURS + s] + LEVEE;
            mur(out, pose, centre.x + c0 * rayon, centre.z + s0 * rayon, centre.x + c1 * rayon, centre.z + s1 * rayon, pied, pied + VOILE,
              argb(couleur, 0.24), argb(couleur, 0));
        }
        final double y = centre.y + sols[0] + LEVEE;
        colonne(out, pose, centre.x, y, centre.z, FAISCEAU_RAYON, FAISCEAU, argb(OR, 0.26), argb(OR, 0));
        colonne(out, pose, centre.x, y, centre.z, FAISCEAU_RAYON * 0.42, FAISCEAU, argb(LUEUR, 0.6), argb(LUEUR, 0));
    }

    /** The red column over a pedestal. {@code force} 1 before the pick-up, 0 after. */
    static void colonneRouge(final PoseStack.Pose pose, final VertexConsumer out, final Vec3 socle, final double force)
    {
        final double y = socle.y + 0.38;
        colonne(out, pose, socle.x, y, socle.z, COLONNE_RAYON, COLONNE, argb(ROUGE, 0.34 * force), argb(ROUGE, 0.12 * force));
        colonne(out, pose, socle.x, y, socle.z, COLONNE_RAYON * 0.5, COLONNE, argb(ROUGE, 0.2 * force), argb(ROUGE, 0.06 * force));
    }

    /** The big heart over a pedestal, always seen from the front. */
    static void coeur(final PoseStack pose, final MultiBufferSource buffers, final Vec3 socle, final Vec3 camera, final double t, final double force)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final float taille = COEUR_TAILLE * (float) force;
        pose.pushPose();
        pose.translate(socle.x - camera.x, socle.y - camera.y + COEUR_HAUT + 0.08 * Math.sin(t * 2.5), socle.z - camera.z);
        pose.mulPose(Axis.YP.rotation((float) (Math.atan2(camera.x - socle.x, camera.z - socle.z) + 0.35 * Math.sin(t * 1.6))));
        pose.scale(taille, taille, taille);
        minecraft.getItemRenderer().renderStatic(new ItemStack(ArenaCommonParts.HEART_ITEM.get()), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
          OverlayTexture.NO_OVERLAY, pose, buffers, minecraft.level, 0);
        pose.popPose();
    }

    private static void colonne(final VertexConsumer out, final PoseStack.Pose pose, final double x, final double y, final double z, final double rayon,
      final double hauteur, final int bas, final int haut)
    {
        for (int i = 0; i < COTES; i++)
        {
            final double a0 = Math.PI * 2 * i / COTES;
            final double a1 = Math.PI * 2 * (i + 1) / COTES;
            mur(out, pose, x + Math.cos(a0) * rayon, z + Math.sin(a0) * rayon, x + Math.cos(a1) * rayon, z + Math.sin(a1) * rayon, y, y + hauteur, bas, haut);
        }
    }

    private static void mur(final VertexConsumer out, final PoseStack.Pose pose, final double x0, final double z0, final double x1, final double z1,
      final double bas, final double haut, final int enBas, final int enHaut)
    {
        quad(out, pose, x0, bas, z0, enBas, x1, bas, z1, enBas, x1, haut, z1, enHaut, x0, haut, z0, enHaut);
    }

    /** Both sides: the type hides the back of a face. */
    private static void quad(final VertexConsumer out, final PoseStack.Pose pose, final double ax, final double ay, final double az, final int a,
      final double bx, final double by, final double bz, final int b, final double cx, final double cy, final double cz, final int c,
      final double dx, final double dy, final double dz, final int d)
    {
        sommet(out, pose, ax, ay, az, a);
        sommet(out, pose, bx, by, bz, b);
        sommet(out, pose, cx, cy, cz, c);
        sommet(out, pose, dx, dy, dz, d);
        sommet(out, pose, dx, dy, dz, d);
        sommet(out, pose, cx, cy, cz, c);
        sommet(out, pose, bx, by, bz, b);
        sommet(out, pose, ax, ay, az, a);
    }

    private static void sommet(final VertexConsumer out, final PoseStack.Pose pose, final double x, final double y, final double z, final int argb)
    {
        out.addVertex(pose, (float) x, (float) y, (float) z).setColor(argb).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
          .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0F, 1F, 0F);
    }

    private static int argb(final int rgb, final double alpha)
    {
        return (int) Math.round(255 * Math.max(0, Math.min(1, alpha))) << 24 | rgb;
    }

    private static int melange(final int a, final int b, final double k)
    {
        int rgb = 0;
        for (int decalage = 0; decalage <= 16; decalage += 8)
        {
            final int de = a >> decalage & 0xFF;
            rgb |= (int) Math.round(de + ((b >> decalage & 0xFF) - de) * k) << decalage;
        }
        return rgb;
    }
}
