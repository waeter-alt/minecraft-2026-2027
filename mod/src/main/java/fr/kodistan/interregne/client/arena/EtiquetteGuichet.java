package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.tutorial.WorldArrows;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * « Changer de kit » over the clerk of the player's own room. On the HUD, not in the world: there the counter's blocks
 * greyed the letters and the side of the screen cut them. It stays whole at the edge, with an arrow once the clerk is
 * out of view. No ray is cast: the counter stands all around him, he would always be behind a wall.
 */
public final class EtiquetteGuichet implements HudPart
{
    /** The room is smaller than this, the other rooms are farther. */
    private static final double PORTEE = 12;
    /** Over the feather of his hat. */
    private static final double AU_DESSUS = 2.45;
    private static final int TEXTE = 0xFFFFD75E;
    private static final int FOND = 0xB01E1208;
    private static final int MARGE = 4;
    private static final int BORD = 6;
    private static final int HAUTEUR = 13;
    private static final int FLECHE = 5;

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int ignored)
    {
        final Minecraft mc = Minecraft.getInstance();
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || !state.inSafeZone() || mc.player == null || mc.level == null || mc.screen != null || CameraArene.active())
        {
            return 0;
        }
        final ArenaVendor guichetier = mc.level.getEntitiesOfClass(ArenaVendor.class, mc.player.getBoundingBox().inflate(PORTEE),
          vendor -> vendor.distanceToSqr(mc.player) < PORTEE * PORTEE).stream().min(Comparator.comparingDouble(mc.player::distanceToSqr)).orElse(null);
        if (guichetier == null)
        {
            return 0;
        }
        final Font font = mc.font;
        final Component nom = guichetier.getDisplayName();
        final int largeur = font.width(nom) + 2 * MARGE;
        final int w = graphics.guiWidth();
        final Vec3 tete = guichetier.getPosition(delta.getGameTimeDeltaPartialTick(false)).add(0, AU_DESSUS, 0);
        final double[] ecran = WorldArrows.ecran(tete);
        // Behind the camera only the side is known
        final double ou = ecran != null ? ecran[0] : aGauche(mc.gameRenderer.getMainCamera(), tete) ? -1 : 2;
        final double haut = ecran != null ? ecran[1] * graphics.guiHeight() : graphics.guiHeight() / 2.0;
        final int cote = ou < 0 ? -1 : ou > 1 ? 1 : 0;
        final int bas = graphics.guiHeight() - GimmickHudLayer.ABOVE_HOTBAR;
        final float x = (float) Mth.clamp(ou * w - largeur / 2.0, BORD + (cote < 0 ? FLECHE + 3 : 0), w - BORD - largeur - (cote > 0 ? FLECHE + 3 : 0));
        final float y = (float) Mth.clamp(haut - HAUTEUR, BORD, bas - HAUTEUR);
        final int[] libre = GimmickHudLayer.place(x, y, largeur, HAUTEUR, BORD, bas);
        final int px = libre == null ? Math.round(x) : libre[0];
        final int py = libre == null ? Math.round(y) : libre[1];
        graphics.fill(px, py, px + largeur, py + HAUTEUR, FOND);
        graphics.drawString(font, nom, px + MARGE, py + 3, TEXTE, true);
        for (int i = 0; cote != 0 && i < FLECHE; i++)
        {
            final int fx = cote > 0 ? px + largeur + 2 + i : px - 3 - i;
            final int demi = FLECHE - i;
            graphics.fill(fx, py + 7 - demi, fx + 1, py + 6 + demi, TEXTE);
        }
        return 0;
    }

    /** Which way to turn to face a point. The bubble asks too: with the clerk right behind, both must take the same side. */
    public static boolean aGauche(final Camera camera, final Vec3 point)
    {
        final Vec3 vers = point.subtract(camera.getPosition());
        return vers.x * camera.getLeftVector().x() + vers.y * camera.getLeftVector().y() + vers.z * camera.getLeftVector().z() > 0;
    }
}
