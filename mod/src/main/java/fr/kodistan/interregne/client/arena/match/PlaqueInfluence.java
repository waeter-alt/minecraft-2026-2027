package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.client.arena.ArenaHudLayer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The Influence, top left, always there and always at the same place: it lights up in violet when some is paid. Under
 * it, « Prime » as long as this player's head has a price.
 */
public final class PlaqueInfluence implements HudPart
{
    private static final int HAUTEUR = 40;
    private static final int GAUCHE = 12;
    /** The right of the plate as last drawn, in GUI pixels: the panel keeps clear of it. */
    private static float droite;

    static float droite()
    {
        return droite;
    }

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    @Override
    public int order()
    {
        return -50;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int ignored)
    {
        final Font font = Minecraft.getInstance().font;
        final float u = Toile.unite();
        final float haut = ArenaHudLayer.haut(GAUCHE * u);
        final Component chiffre = Component.literal(Long.toString(InfluenceGauge.montre(ClientArena.state().influence())));
        final boolean eclat = InfluenceGauge.eclat();
        int w = Math.round(Math.max(104, 46 + Toile.largeur(font, chiffre, 3) + 12));
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        final Minecraft mc = Minecraft.getInstance();
        final boolean prime = state != null && mc.player != null && state.bounty().present() && state.bounty().player().equals(mc.player.getUUID());
        final Component mot = EtatObjectif.texte("bounty");
        if (prime)
        {
            w = Math.round(Math.max(w, 38 + Toile.largeur(font, mot, 2) + 12));
        }
        Toile.ouvrir(graphics, GAUCHE * u, haut, u);
        Toile.plaque(graphics, 0, 0, w, HAUTEUR, eclat ? Toile.VIOLET : Toile.NEUTRE);
        Toile.etoile(graphics, 8, 4, 32, 1F);
        Toile.texte(graphics, font, chiffre, 46, 9, 3, eclat ? Toile.VIOLET : Toile.BLANC);
        if (prime)
        {
            Toile.plaque(graphics, 0, HAUTEUR + 8, w, HAUTEUR, SuiviMatch.OR);
            IconesMatch.dessiner(graphics, IconesMatch.COURONNE, 8, HAUTEUR + 16, 2, SuiviMatch.OR);
            Toile.texte(graphics, font, mot, 38, HAUTEUR + 21, 2, SuiviMatch.OR);
        }
        Toile.fermer(graphics);
        droite = (GAUCHE + w) * u;
        GimmickHudLayer.cover(GAUCHE * u, haut, droite, haut + (prime ? 2 * HAUTEUR + 8 : HAUTEUR) * u);
        return 0;
    }
}
