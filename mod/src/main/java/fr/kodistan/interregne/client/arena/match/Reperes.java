package fr.kodistan.interregne.client.arena.match;

import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Where the objectives and the crates are: a diamond with the icon, in the objective's colour, and how far it is (or
 * when the crate lands). Out of view it stays at the edge of the screen with an arrow, and still says how far.
 * <p>
 * Placed with the very matrices the world was drawn with ({@link #onRender}): sprinting and the spyglass change the
 * field of view, the option alone put the marker beside its objective.
 */
public final class Reperes implements HudPart
{
    /** The diamond with its arrow or its pointer, from its centre, in mock-up pixels. */
    private static final int RAYON = 34;
    private static final int FLECHE = 58;
    /** Above the hotbar, the health and the food. */
    private static final int BAS = 64;
    /** A closed door shows only this close to opening. */
    private static final int PORTE_BIENTOT = 200;

    /** A place nobody should go to now: still there for who looks for it, calling nobody. */
    private static final float ESTOMPE = 0.4F;

    private static final Matrix4f VUE = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    private static boolean pret;

    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            VUE.set(event.getModelViewMatrix());
            PROJECTION.set(event.getProjectionMatrix());
            camera = event.getCamera().getPosition();
            pret = true;
        }
    }

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int ignored)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        final Minecraft mc = Minecraft.getInstance();
        if (state == null || mc.player == null || !pret)
        {
            return 0;
        }
        final float partiel = delta.getGameTimeDeltaPartialTick(false);
        for (final Objectifs.Vu vu : Objectifs.lire(state))
        {
            final ArenaGimmickPayload.Objective objectif = vu.objectif();
            final boolean porte = ArenaObjectives.DOOR.equals(objectif.type());
            // In the circle, the circle is enough; carried, it is in one's hands
            if (vu.dedans() || vu.etat() == EtatObjectif.PORTEUR_MOI || porte && vu.etat().gris() && vu.ticks() > PORTE_BIENTOT)
            {
                continue;
            }
            final Vec3 ou = porteur(state, vu, partiel);
            repere(graphics, mc.font, objectif.id(), vu.etat().couleur(), ou, null, false, vu.rang().menace() ? ESTOMPE : 1F);
        }
        for (final Objectifs.Coffre coffre : Objectifs.coffres(state))
        {
            repere(graphics, mc.font, IconesMatch.COFFRE, SuiviMatch.BLEU, new Vec3(coffre.x(), coffre.y() + 1.5, coffre.z()),
              coffre.ticks() > 0 ? EtatObjectif.texte("clock.seconds", Objectifs.secondes(coffre.ticks())) : null, true, 1F);
        }
        return 0;
    }

    /** Above the objective; a carrier in sight is followed from frame to frame, the packets come once a second. */
    private static Vec3 porteur(final ArenaGimmickPayload state, final Objectifs.Vu vu, final float partiel)
    {
        final ArenaGimmickPayload.Objective objectif = vu.objectif();
        if (vu.etat() == EtatObjectif.PORTEUR_ALLIE || vu.etat() == EtatObjectif.PORTEUR_ENNEMI)
        {
            final Minecraft mc = Minecraft.getInstance();
            for (final Player player : mc.level == null ? java.util.List.<Player>of() : mc.level.players())
            {
                if (player.getGameProfile().getName().equals(objectif.holderName()))
                {
                    return player.getPosition(partiel).add(0, 2.7, 0);
                }
            }
        }
        return objectif.pos().add(0, ArenaObjectives.ZONE.equals(objectif.type()) ? 1.5 : 0.5, 0);
    }

    /** Where a point shows, or the way to it: {x, y} on screen with {@code bord} false, else the direction from the middle. */
    private record Vise(float x, float y, boolean bord)
    {
    }

    private static Vise viser(final Vec3 point, final int width, final int height)
    {
        final Vector3f vu = VUE.transformPosition(new Vector3f((float) (point.x - camera.x), (float) (point.y - camera.y), (float) (point.z - camera.z)));
        final Vector4f ecran = PROJECTION.transform(new Vector4f(vu, 1F));
        if (ecran.w() > 0.1F)
        {
            final float x = (ecran.x() / ecran.w() + 1) / 2 * width;
            final float y = (1 - ecran.y() / ecran.w()) / 2 * height;
            final float marge = (RAYON + 6) * Toile.unite();
            if (x >= marge && x <= width - marge && y >= marge && y <= height - BAS)
            {
                return new Vise(x, y, false);
            }
        }
        // Left, right, up and down hold behind the camera too
        final boolean droitDerriere = Math.abs(vu.x()) + Math.abs(vu.y()) < 1.0E-3F;
        return new Vise(droitDerriere ? 0 : vu.x(), droitDerriere ? 1 : -vu.y(), true);
    }

    private static void repere(final GuiGraphics graphics, final Font font, final String icone, final int teinte, final Vec3 point,
      @Nullable final Component dit, final boolean aDroite, final float force)
    {
        final int couleur = Toile.alpha(teinte, force);
        final int blanc = Toile.alpha(Toile.BLANC, force);
        final int width = graphics.guiWidth();
        final int height = graphics.guiHeight();
        final float u = Toile.unite();
        final Component texte = dit != null ? dit : Component.literal(Math.round(point.distanceTo(camera)) + " m");
        final float large = Toile.largeur(font, texte, 2);
        final Vise vise = viser(point, width, height);
        if (!vise.bord())
        {
            final float gauche = aDroite ? RAYON : Math.max(RAYON, large / 2);
            final float droite = aDroite ? 42 + large : gauche;
            final float[] at = placer(vise.x(), vise.y(), gauche * u, RAYON * u, droite * u, (aDroite ? 46 : 68) * u, height);
            final float danse = Mth.sin(System.currentTimeMillis() % 100_000 / 250F) * 3;
            Toile.ouvrir(graphics, at[0], at[1] + danse * u, u);
            losange(graphics, icone, couleur);
            graphics.drawManaged(() -> {
                for (int i = 0; i < 8; i++)
                {
                    // The pointer under the diamond, down to the objective
                    final int demi = 7 - i;
                    graphics.fill(-demi, 37 + i, demi, 38 + i, couleur);
                }
            });
            if (aDroite)
            {
                Toile.texte(graphics, font, texte, 42, -7, 2, blanc);
            }
            else
            {
                Toile.centre(graphics, font, texte, 0, 50, 2, blanc);
            }
            Toile.fermer(graphics);
            return;
        }
        final float angle = (float) Math.atan2(vise.y(), vise.x());
        final float cos = Mth.cos(angle);
        final float sin = Mth.sin(angle);
        final float marge = (FLECHE + 4) * u;
        final float hx = width / 2F - marge;
        final float hy = sin < 0 ? height / 2F - marge : height / 2F - BAS;
        final float t = Math.min(Math.abs(cos) < 1.0E-5F ? Float.MAX_VALUE : hx / Math.abs(cos), Math.abs(sin) < 1.0E-5F ? Float.MAX_VALUE : hy / Math.abs(sin));
        // The distance on the side of the screen's middle
        final boolean texteAGauche = cos > 0;
        final float cote = 42 + large;
        final float[] at = placer(width / 2F + cos * t, height / 2F + sin * t, (texteAGauche ? cote : FLECHE) * u, FLECHE * u,
          (texteAGauche ? FLECHE : cote) * u, FLECHE * u, height);
        Toile.ouvrir(graphics, at[0], at[1], u);
        losange(graphics, icone, couleur);
        graphics.pose().pushPose();
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        graphics.drawManaged(() -> {
            for (int i = 0; i < 16; i++)
            {
                final int demi = Math.round(13 * (1 - i / 16F));
                graphics.fill(40 + i, -demi, 41 + i, demi, couleur);
            }
        });
        graphics.pose().popPose();
        Toile.texte(graphics, font, texte, texteAGauche ? -cote : 42, -7, 2, blanc);
        Toile.fermer(graphics);
    }

    private static void losange(final GuiGraphics graphics, final String icone, final int couleur)
    {
        graphics.pose().pushPose();
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(45));
        graphics.fill(-26, -26, 26, 26, couleur);
        graphics.fill(-22, -22, 22, 22, Toile.alpha(0xFF0C0907, (couleur >>> 24) / 255F));
        graphics.pose().popPose();
        IconesMatch.dessiner(graphics, icone, -18, -17, 3, couleur);
    }

    /** Where a marker reaching this far around (x, y) goes: there, or beside what the HUD already shows there. */
    private static float[] placer(final float x, final float y, final float gauche, final float haut, final float droite, final float bas, final int height)
    {
        final float voulu = Math.min(y, height - BAS);
        final int[] at = GimmickHudLayer.place(x - gauche, voulu - haut, gauche + droite, haut + bas, 0, height - BAS + bas);
        return at == null ? new float[] {x, voulu} : new float[] {at[0] + gauche, at[1] + haut};
    }
}
