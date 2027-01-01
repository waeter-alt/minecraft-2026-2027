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
import fr.kodistan.interregne.client.arena.ArenaKitScreen;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.rpg.barre.BarreSorts;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * After the welcome: the tutorial's arrow over the clerk of the player's own room and one bubble that says how he works,
 * until his counter is opened or the room left. Asks nothing of the tutorial: a player who skipped it sees this too.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
final class GuichetGuide
{
    static final String GESTE = " sur le guichetier pour changer de kit.";
    static final String PRIX = "Celui de base est gratuit, les autres coûtent de l'Influence à ta ville.";

    private static final float TAILLE = 0.3F;
    private static final double AU_DESSUS = 2.65;
    private static final int LARGEUR = 158;
    /** The bubble keeps to this much of the screen's side: the middle is for the way out, the crosshair and the bars. */
    private static final double COLONNE = 0.33;
    /** Under the wallet's line at the top left, over the hearts. */
    private static final int HAUT = 40;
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
              || minecraft.screen instanceof ArenaKitScreen || !salle.salle.contains(minecraft.player.position()))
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

    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (salle == null || minecraft.screen != null || minecraft.options.hideGui || minecraft.player == null || CameraArene.active())
        {
            return;
        }
        final GuiGraphics g = event.getGuiGraphics();
        final int w = g.guiWidth();
        final int h = g.guiHeight();
        final double[] ecran = WorldArrows.ecran(pointe().add(0, -1, 0));
        final boolean visible = ecran != null && ecran[0] > 0.03 && ecran[0] < 0.97 && ecran[1] > 0 && ecran[1] < 1;
        final double ou = visible ? ecran[0] : versLaDroite(minecraft) ? 1 : 0;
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
        final String geste = (souris ? "Clic droit" : minecraft.options.keyUse.getTranslatedKeyMessage().getString()) + GESTE;
        final int largeur = Math.min(LARGEUR, (int) (w * COLONNE) - BORD);
        final int retrait = Dessin.SOURIS_W + 5;
        final List<FormattedCharSequence> haut = font.split(Component.literal(Dessin.insecables(geste)), largeur - 2 * MARGE - (souris ? retrait : 0));
        final List<FormattedCharSequence> bas = font.split(Component.literal(Dessin.insecables(PRIX)), largeur - 2 * MARGE);
        final int hautH = Math.max(haut.size() * LIGNE, souris ? Dessin.SOURIS_H : 0);
        final int hauteur = MARGE + hautH + 4 + bas.size() * LIGNE + MARGE - 2;
        final int x = aDroite ? w - largeur - BORD : BORD;
        final int y = hauteur(x, largeur, hauteur, h);
        final float entree = Dessin.doux(Math.min(1, (Util.getMillis() - depuis) / 180F));

        g.pose().pushPose();
        g.pose().translate((aDroite ? 1 : -1) * (1 - entree) * 20, 0, 0);
        Dessin.parchemin(g, x, y, x + largeur, y + hauteur, false);
        final long now = Util.getMillis();
        if (souris)
        {
            Dessin.souris(g, x + MARGE, y + MARGE - 1, Dessin.Bouton.DROIT, 0.5F + 0.5F * (float) Math.sin(now / 200.0));
        }
        int ligne = y + MARGE + (hautH - haut.size() * LIGNE) / 2;
        for (final FormattedCharSequence texte : haut)
        {
            g.drawString(font, texte, x + MARGE + (souris ? retrait : 0), ligne, Palette.INK, false);
            ligne += LIGNE;
        }
        ligne = y + MARGE + hautH + 4;
        for (final FormattedCharSequence texte : bas)
        {
            g.drawString(font, texte, x + MARGE, ligne, Palette.MUTED, false);
            ligne += LIGNE;
        }
        g.pose().popPose();
        if (!visible)
        {
            final float rebond = 3 * (float) Math.sin(now / 160.0);
            Dessin.fleche(g, ou > 0.5 ? w - 18 + rebond : 18 - rebond, h / 2F, 16, ou > 0.5 ? 0 : (float) Math.PI, Dessin.GOLD, Dessin.GOLD_EDGE);
        }
    }

    /** Half way up, or over the spell bar when the player has moved it to that side. */
    private static int hauteur(final int x, final int largeur, final int hauteur, final int h)
    {
        final int y = Mth.clamp((h - hauteur) / 2, HAUT, Math.max(HAUT, h - hauteur - BAS));
        final int[] barre = BarreSorts.boite();
        final boolean dessus = barre != null && barre[0] < x + largeur + 4 && barre[2] > x - 4 && barre[1] < y + hauteur + 4 && barre[3] > y - 4;
        return dessus ? Math.max(4, barre[1] - hauteur - 4) : y;
    }

    /** Which way to turn to find the clerk. */
    private static boolean versLaDroite(final Minecraft minecraft)
    {
        final Vec3 vers = pointe().subtract(minecraft.player.getEyePosition());
        final double yaw = Math.toDegrees(Math.atan2(vers.z, vers.x)) - 90;
        return Mth.wrapDegrees(yaw - minecraft.player.getYRot()) > 0;
    }
}
