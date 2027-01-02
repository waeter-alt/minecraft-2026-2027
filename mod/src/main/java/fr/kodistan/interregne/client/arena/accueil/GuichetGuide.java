package fr.kodistan.interregne.client.arena.accueil;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EtiquetteGuichet;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.client.arena.builds.EcranBuilds;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * After the welcome: the tutorial's arrow over the clerk of the player's own room and one bubble that says how the other
 * kits are had, until his counter is opened or the room left. « Changer de kit » over him ({@code EtiquetteGuichet}) says
 * the rest. Asks nothing of the tutorial: a player who skipped it sees this too.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
final class GuichetGuide
{
    static final String TEXTE = "L'Influence de ta ville débloque les autres kits.";

    private static final float TAILLE = 0.3F;
    /** Over his label. */
    private static final double AU_DESSUS = 3.05;
    private static final int LARGEUR = 158;
    /** The bubble keeps to this much of the screen's side: the middle is for the way out, the crosshair and the bars. */
    private static final double COLONNE = 0.33;
    /** Over the hearts. */
    private static final int BAS = 56;
    private static final int BORD = 12;
    private static final int MARGE = 7;
    private static final int LIGNE = 10;

    @Nullable
    private static Plans salle;
    @Nullable
    private static ClientLevel monde;
    private static long depuis;
    private static boolean aDroite = true;

    private GuichetGuide()
    {
    }

    static void montrer(final Plans plans)
    {
        salle = plans;
        monde = Minecraft.getInstance().level;
        depuis = Util.getMillis();
        aDroite = true;
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        if (salle == null)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level != monde || !ClientArena.inArena() || ClientArena.isDead()
              || minecraft.screen instanceof EcranBuilds || !salle.salle.contains(minecraft.player.position()))
        {
            InterregneMod.LOGGER.info("Accueil : flèche du guichetier retirée (arène {}, mort {}, écran {}, position {}, salle {})", ClientArena.inArena(),
              ClientArena.isDead(), minecraft.screen, minecraft.player == null ? null : minecraft.player.position(), salle.salle.box());
            salle = null;
            monde = null;
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        salle = null;
        monde = null;
    }

    private static Vec3 pointe()
    {
        return Vec3.atBottomCenterOf(salle.guichet.pos()).add(0, AU_DESSUS, 0);
    }

    @SubscribeEvent
    public static void onRenderLevel(final RenderLevelStageEvent event)
    {
        if (salle == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || CameraArene.active())
        {
            return;
        }
        final Vec3 pointe = pointe();
        final Vec3 camera = event.getCamera().getPosition();
        final float temps = (Util.getMillis() % 100_000L) / 1000F;
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(pointe.x - camera.x, pointe.y - camera.y + 0.06 * Math.sin(temps * 3), pointe.z - camera.z);
        pose.scale(TAILLE, TAILLE, TAILLE);
        pose.mulPose(Axis.YP.rotationDegrees(temps * 45F % 360F));
        // As WorldArrows draws its own: a faint copy through what stands in the way, then the arrow
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        final BufferBuilder fantome = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        WorldArrows.arrow(fantome, pose.last().pose(), WorldArrows.GHOST_ALPHA);
        BufferUploader.drawWithShader(fantome.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        WorldArrows.arrow(buffers.getBuffer(RenderType.debugQuads()), pose.last().pose(), 1F);
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    /**
     * The bubble, a part of the match's HUD: it takes its place before the objective's marker and « Changer de kit », which
     * keep out of it, and after the plates, which it keeps out of.
     */
    static final class Bulle implements HudPart
    {
        @Override
        public Anchor anchor()
        {
            return Anchor.FREE;
        }

        @Override
        public int order()
        {
            return -10;
        }

        @Override
        public int render(final GuiGraphics g, final DeltaTracker delta, final int ignored)
        {
            final Minecraft minecraft = Minecraft.getInstance();
            if (salle == null || minecraft.screen != null || CameraArene.active())
            {
                return 0;
            }
            final int w = g.guiWidth();
            final int h = g.guiHeight();
            final double[] ecran = WorldArrows.ecran(pointe().add(0, -1, 0));
            final boolean visible = ecran != null && ecran[0] > 0.03 && ecran[0] < 0.97 && ecran[1] > 0 && ecran[1] < 1;
            final double ou = visible ? ecran[0] : EtiquetteGuichet.aGauche(minecraft.gameRenderer.getMainCamera(), pointe()) ? 0 : 1;
            // On the other side of the screen than the clerk; it only crosses when he does for good
            if (ou > 0.62)
            {
                aDroite = false;
            }
            else if (ou < 0.38)
            {
                aDroite = true;
            }

            final Font font = minecraft.font;
            final boolean souris = minecraft.options.keyUse.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT));
            final int largeur = Math.min(LARGEUR, (int) (w * COLONNE) - BORD);
            final int retrait = souris ? Dessin.SOURIS_W + 5 : 0;
            final List<FormattedCharSequence> lignes = font.split(Component.literal(Dessin.insecables(TEXTE)), largeur - 2 * MARGE - retrait);
            final int dedans = Math.max(lignes.size() * LIGNE, souris ? Dessin.SOURIS_H : 0);
            final int hauteur = MARGE + dedans + MARGE - 2;
            final int[] libre = GimmickHudLayer.place(aDroite ? w - largeur - BORD : BORD, (h - hauteur) / 2F, largeur, hauteur, BORD, h - BAS);
            if (libre == null)
            {
                return 0;
            }
            final int x = libre[0];
            final int y = libre[1];
            final float entree = Dessin.doux(Math.min(1, (Util.getMillis() - depuis) / 180F));
            g.pose().pushPose();
            g.pose().translate((aDroite ? 1 : -1) * (1 - entree) * 20, 0, 0);
            Dessin.parchemin(g, x, y, x + largeur, y + hauteur, false);
            if (souris)
            {
                // The gesture, without a word
                Dessin.souris(g, x + MARGE, y + MARGE - 1 + (dedans - Dessin.SOURIS_H) / 2, Dessin.Bouton.DROIT,
                  0.5F + 0.5F * (float) Math.sin(Util.getMillis() / 200.0));
            }
            int ligne = y + MARGE + (dedans - lignes.size() * LIGNE) / 2;
            for (final FormattedCharSequence texte : lignes)
            {
                g.drawString(font, texte, x + MARGE + retrait, ligne, Palette.INK, false);
                ligne += LIGNE;
            }
            g.pose().popPose();
            return 0;
        }
    }
}
