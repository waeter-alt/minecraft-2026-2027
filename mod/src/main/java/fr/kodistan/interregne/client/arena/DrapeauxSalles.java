package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.gimmick.AbyssesGimmick;
import fr.kodistan.interregne.arena.gimmick.CroissantGimmick;
import fr.kodistan.interregne.client.arena.reapparition.FilmReapparition;
import fr.kodistan.interregne.client.arena.reapparition.Icone;
import fr.kodistan.interregne.client.arena.reapparition.PlanArene;
import fr.kodistan.interregne.client.arena.reapparition.Toits;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * What tells the four starting rooms apart from anywhere in the arena: a big flag on their roof, or a banner of light
 * under them where the roof cannot be seen (Ténèbres, Abysses). Only drawn, never in the world. On the respawn screen the
 * chosen room's flag shrinks and a circle lights up on its roof.
 * <p>
 * Drawn with the vanilla beacon beam and a white texture of ours, like {@link ZoneRenderer}: plain colours by day and by
 * night, and a player's shader pack (Iris) knows what to do with it. The opaque one, before the water and the glass: the
 * banners of the Abysses are seen through them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class DrapeauxSalles
{
    private static final ResourceLocation BLANC = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/misc/zone_white.png");
    private static final int BOIS = 0xFF3D291A;
    private static final int OR = 0xFFFFCC40;
    private static final int CREME = 0xFFF2BF;

    private static final float SANS_BROUILLARD = 10_000;
    /** Through the water of the Abysses: tinted by it, not drowned in it. */
    private static final float EAU_DEBUT = 45;
    private static final float EAU_FIN = 260;
    /**
     * Ours, to be drawn at once: Iris, even without a shader, replaces the game's buffers during the level by its own, whose
     * {@code endBatch(type)} does nothing. They are drawn later, under the water's fog again.
     */
    private static final MultiBufferSource.BufferSource SOUS_L_EAU = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
    private static final float MAT = 11;
    /** Higher in play, to clear the towers seen from the ground; the respawn screen looks from above and keeps its framing. */
    private static final float MAT_EN_JEU = 14;
    private static final int PLIS = 14;
    private static final int LES = 12;
    private static final int COTES = 48;

    private DrapeauxSalles()
    {
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        final boolean opaque = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (!opaque && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        final PlanArene plan = PlanArene.courant();
        if (level == null || plan == null)
        {
            return;
        }
        final FilmReapparition film = ArenaDeathCamera.film();
        final int choisie = film != null && film.montreChoix() ? film.choisie() : -1;
        if (!opaque && choisie < 0)
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        // Kept short: the waves are sines of it, and a float loses its decimals as it grows
        final float temps = Util.getMillis() % 628_318L / 1000F;
        final PoseStack pose = event.getPoseStack();
        final FogType fluide = event.getCamera().getFluidInCamera();
        final MultiBufferSource.BufferSource tampons = fluide == FogType.WATER ? SOUS_L_EAU : minecraft.renderBuffers().bufferSource();
        final RenderType type = RenderType.beaconBeam(BLANC, !opaque);
        final Trait trait = new Trait(tampons.getBuffer(type));

        for (int i = 0; i < plan.salles().size(); i++)
        {
            final PlanArene.Salle salle = plan.salles().get(i);
            final Vec3 pied = new Vec3(salle.mat().x, Toits.mat(level, plan, i), salle.mat().z);
            if (salle.drapeau() && event.getFrustum().isVisible(AABB.ofSize(pied.add(0, 8, 0), 20, 16, 20)))
            {
                pose.pushPose();
                pose.translate(pied.x - camera.x, pied.y - camera.y, pied.z - camera.z);
                trait.pose = pose.last();
                if (opaque)
                {
                    drapeau(trait, salle.couleur().rgb(), (float) Math.atan2(camera.x - pied.x, camera.z - pied.z), film == null ? MAT_EN_JEU : MAT,
                      i == choisie ? 0.72F : 1, temps);
                }
                if (i == choisie)
                {
                    cercle(trait, salle.couleur().rgb(), (float) (Toits.cercle(level, plan, i) - pied.y), opaque, temps);
                }
                pose.popPose();
            }
            final PlanArene.Banniere banniere = salle.banniere();
            if (opaque && banniere != null && event.getFrustum().isVisible(AABB.ofSize(banniere.haut().add(0, -banniere.hauteur() / 2, 0), 8, banniere.hauteur() + 2, 8)))
            {
                pose.pushPose();
                pose.translate(banniere.haut().x - camera.x, banniere.haut().y - camera.y, banniere.haut().z - camera.z);
                trait.pose = pose.last();
                banniere(trait, salle.couleur().rgb(), banniere, temps);
                pose.popPose();
            }
        }
        // Fog hides what is far, which is all these are for: a mod's haze or a short render distance made them vanish while the
        // rooms still showed. The fogs that are part of the game stay: blindness, the Blizzard, the Maelstrom.
        final float debut = RenderSystem.getShaderFogStart();
        final float fin = RenderSystem.getShaderFogEnd();
        if (film != null || !aveugle(minecraft.player) && !tempete())
        {
            if (fluide == FogType.NONE)
            {
                RenderSystem.setShaderFogStart(SANS_BROUILLARD);
                RenderSystem.setShaderFogEnd(SANS_BROUILLARD * 2);
            }
            else if (fluide == FogType.WATER)
            {
                RenderSystem.setShaderFogStart(Math.max(debut, EAU_DEBUT));
                RenderSystem.setShaderFogEnd(Math.max(fin, EAU_FIN));
            }
        }
        tampons.endBatch(type);
        RenderSystem.setShaderFogStart(debut);
        RenderSystem.setShaderFogEnd(fin);
    }

    private static boolean aveugle(@Nullable final LocalPlayer joueur)
    {
        return joueur != null && (joueur.hasEffect(MobEffects.BLINDNESS) || joueur.hasEffect(MobEffects.DARKNESS));
    }

    private static boolean tempete()
    {
        final ArenaGimmickPayload etat = GimmickHudLayer.state();
        return etat != null && (CroissantGimmick.BLIZZARD.equals(etat.event()) || AbyssesGimmick.MAELSTROM.equals(etat.event())) && etat.phase() != ArenaGimmickPayload.REST;
    }

    /** Turned to the camera, so that its colour shows from everywhere. */
    private static void drapeau(final Trait trait, final int rgb, final float lacet, final float hautMat, final float z,
      final float temps)
    {
        final float mat = hautMat * z;
        final float longueur = 9 * z;
        final float hauteur = 5.6F * z;
        trait.tourner(1, 0);
        trait.boite(-0.2F, 0, -0.2F, 0.2F, mat + 1, 0.2F, BOIS);
        trait.boite(-0.4F, mat + 1, -0.4F, 0.4F, mat + 1.8F, 0.4F, OR);
        trait.tourner((float) Math.cos(lacet), (float) Math.sin(lacet));
        final float bas = mat - hauteur;
        for (int i = 0; i < PLIS; i++)
        {
            final float x0 = i * longueur / PLIS;
            final float x1 = (i + 1) * longueur / PLIS;
            final float z0 = onde(i, temps);
            final float z1 = onde(i + 1, temps);
            final float lumiere = 0.82F + 0.5F * (z1 - z0) / (float) Math.hypot(z1 - z0, x1 - x0);
            final int tissu = eclairer(rgb, lumiere);
            final int creme = eclairer(CREME, lumiere);
            // The free end narrows, on both sides
            final float r0 = Math.max(0, i - 10) * 0.275F * z;
            final float r1 = Math.max(0, i - 9) * 0.275F * z;
            final float b0 = bas + r0;
            final float b1 = bas + r1;
            final float h0 = mat - r0;
            final float h1 = mat - r1;
            trait.bande(x0, z0, x1, z1, b0, b0 + 0.4F, b1, b1 + 0.4F, tissu);
            trait.bande(x0, z0, x1, z1, b0 + 0.4F, b0 + 0.75F, b1 + 0.4F, b1 + 0.75F, creme);
            trait.bande(x0, z0, x1, z1, b0 + 0.75F, h0 - 0.75F, b1 + 0.75F, h1 - 0.75F, tissu);
            trait.bande(x0, z0, x1, z1, h0 - 0.75F, h0 - 0.4F, h1 - 0.75F, h1 - 0.4F, creme);
            trait.bande(x0, z0, x1, z1, h0 - 0.4F, h0, h1 - 0.4F, h1, tissu);
        }
    }

    private static float onde(final float u, final float temps)
    {
        return (float) Math.sin(u * 0.75F - temps * 4) * 0.12F * u;
    }

    private static void cercle(final Trait trait, final int rgb, final float y, final boolean opaque, final float temps)
    {
        trait.tourner(1, 0);
        final float dehors = 4.6F + 0.25F * (float) Math.sin(temps * 5);
        final float r0 = opaque ? dehors * 0.93F : 0;
        final float r1 = opaque ? dehors : 4.2F;
        final int argb = opaque ? 0xFFFFFFFF : 0x33000000 | rgb;
        for (int i = 0; i < COTES; i++)
        {
            final double u = 2 * Math.PI * i / COTES;
            final double v = 2 * Math.PI * (i + 1) / COTES;
            final float cu = (float) Math.cos(u);
            final float su = (float) Math.sin(u);
            final float cv = (float) Math.cos(v);
            final float sv = (float) Math.sin(v);
            trait.pan(cu * r0, y + 0.15F, su * r0, cv * r0, y + 0.15F, sv * r0, cv * r1, y + 0.15F, sv * r1, cu * r1, y + 0.15F, su * r1, argb);
        }
    }

    /** Hung from a bar, its foot cut in a V, a crown on it. */
    private static void banniere(final Trait trait, final int rgb, final PlanArene.Banniere b, final float temps)
    {
        final float large = (float) b.largeur();
        final float haut = (float) b.hauteur();
        // Local z towards the centre of the arena
        trait.tourner(b.versZ(), b.versX());
        trait.boite(-large / 2 - 0.4F, -0.15F, -0.15F, large / 2 + 0.4F, 0.15F, 0.15F, BOIS);
        trait.boite(-large / 2 - 0.65F, -0.25F, -0.25F, -large / 2 - 0.4F, 0.25F, 0.25F, OR);
        trait.boite(large / 2 + 0.4F, -0.25F, -0.25F, large / 2 + 0.65F, 0.25F, 0.25F, OR);
        final float bord = large / 2;
        final float filet0 = bord - large * 0.055F;
        final float filet1 = bord - large * 0.12F;
        for (int i = 0; i < LES; i++)
        {
            final float y0 = -i * haut / LES;
            final float y1 = -(i + 1) * haut / LES;
            final float z0 = pli(-y0, temps);
            final float z1 = pli(-y1, temps);
            final float lumiere = 0.86F + 0.16F * (float) Math.cos(0.9F * i - temps * 2);
            final int tissu = eclairer(rgb, lumiere);
            final int creme = eclairer(CREME, lumiere);
            final float v0 = Math.max(0, i - (LES - 2)) * large * 0.157F;
            final float v1 = Math.max(0, i - (LES - 3)) * large * 0.157F;
            for (final int cote : new int[] {-1, 1})
            {
                trait.les(cote * bord, cote * filet0, cote * bord, cote * filet0, y0, z0, y1, z1, tissu);
                trait.les(cote * filet0, cote * filet1, cote * filet0, cote * filet1, y0, z0, y1, z1, creme);
                trait.les(cote * filet1, cote * v0, cote * filet1, cote * v1, y0, z0, y1, z1, tissu);
            }
        }
        final float point = large / 5.4F * 0.24F;
        final float sommet = -haut * 0.28F;
        final int creme = 0xFF000000 | CREME;
        for (final Icone.Trait t : Icone.COURONNE.traits())
        {
            final float x0 = (t.x() - Icone.COTE / 2F) * point;
            final float x1 = x0 + t.longueur() * point;
            final float y0 = sommet - t.y() * point;
            trait.les(x0, x1, x0, x1, y0, pli(-y0, temps) + 0.12F, y0 - point, pli(-y0 + point, temps) + 0.12F, creme);
        }
    }

    private static float pli(final float u, final float temps)
    {
        return (float) Math.sin(u * 0.9F - temps * 2) * 0.025F * u;
    }

    private static int eclairer(final int rgb, final float lumiere)
    {
        final int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * lumiere));
        final int v = Math.min(255, Math.round((rgb >> 8 & 0xFF) * lumiere));
        final int b = Math.min(255, Math.round((rgb & 0xFF) * lumiere));
        return 0xFF000000 | r << 16 | v << 8 | b;
    }

    /** Faces seen from both sides, turned round the vertical. */
    private static final class Trait
    {
        private final VertexConsumer out;
        private PoseStack.Pose pose;
        private float cos = 1;
        private float sin;

        Trait(final VertexConsumer out)
        {
            this.out = out;
        }

        void tourner(final float cosinus, final float sinus)
        {
            cos = cosinus;
            sin = sinus;
        }

        /** A vertical strip from (x0, z0) to (x1, z1). */
        void bande(final float x0, final float z0, final float x1, final float z1, final float bas0, final float haut0, final float bas1, final float haut1,
          final int argb)
        {
            pan(x0, bas0, z0, x1, bas1, z1, x1, haut1, z1, x0, haut0, z0, argb);
        }

        /** A strip across, from its top edge to its bottom one. */
        void les(final float gauche0, final float droite0, final float gauche1, final float droite1, final float y0, final float z0, final float y1,
          final float z1, final int argb)
        {
            pan(gauche0, y0, z0, gauche1, y1, z1, droite1, y1, z1, droite0, y0, z0, argb);
        }

        void boite(final float x0, final float y0, final float z0, final float x1, final float y1, final float z1, final int argb)
        {
            pan(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, argb);
            pan(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, argb);
            pan(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, argb);
            pan(x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, argb);
            pan(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, argb);
            pan(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, argb);
        }

        void pan(final float ax, final float ay, final float az, final float bx, final float by, final float bz, final float cx, final float cy, final float cz,
          final float dx, final float dy, final float dz, final int argb)
        {
            point(ax, ay, az, argb);
            point(bx, by, bz, argb);
            point(cx, cy, cz, argb);
            point(dx, dy, dz, argb);
            point(dx, dy, dz, argb);
            point(cx, cy, cz, argb);
            point(bx, by, bz, argb);
            point(ax, ay, az, argb);
        }

        private void point(final float x, final float y, final float z, final int argb)
        {
            out.addVertex(pose, x * cos + z * sin, y, z * cos - x * sin).setColor(argb).setUv(0.5F, 0.5F)
              .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        }
    }
}
