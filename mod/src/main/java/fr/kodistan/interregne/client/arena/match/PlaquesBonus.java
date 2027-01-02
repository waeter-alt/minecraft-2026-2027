package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.client.arena.parts.ItemClientParts;
import fr.kodistan.interregne.client.rpg.barre.BoiteSorts;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The bonuses under way, right of the spell bar (without one, over the roll's key right of the hotbar): each with its
 * seconds under it, red for the last three. Another row goes above the first when the screen ends.
 */
public final class PlaquesBonus implements HudPart
{
    private static final int COTE = 40;
    private static final int PAS = 50;
    /** Plate, a gap, the seconds. */
    private static final int RANGEE = 66;
    private static final int FIN = 0xFFFF5555;
    /** The hotbar's half width, with the attack indicator drawn at its right. */
    private static final int BARRE = 91 + 26;
    /** The top of the roll's icon and key over the screen's bottom (config/combat_roll/hud_config.json), and a gap. */
    private static final int ROULADE = 43 + 4;

    @Override
    public Anchor anchor()
    {
        return Anchor.FREE;
    }

    @Override
    public int order()
    {
        return -40;
    }

    @Override
    public int render(final GuiGraphics graphics, final DeltaTracker delta, final int ignored)
    {
        final List<ArenaStatePayload.Bonus> bonus = new ArrayList<>();
        for (final ArenaStatePayload.Bonus un : ClientArena.state().bonuses())
        {
            if (ClientArena.ticksLeft(un.ticks()) > 0)
            {
                bonus.add(un);
            }
        }
        if (bonus.isEmpty())
        {
            return 0;
        }
        final Minecraft mc = Minecraft.getInstance();
        final Font font = mc.font;
        final float u = Toile.unite();
        final int[] sorts = BoiteSorts.lire();
        final float gauche = sorts == null ? graphics.guiWidth() / 2F + BARRE : sorts[2] + 12 * u;
        final float bas = sorts == null ? graphics.guiHeight() - ROULADE : sorts[3] + 12 * u;
        final float bord = graphics.guiWidth() - 12 * u;
        // « 150 s » is wider than a plate: the plates then stand further apart
        float pas = PAS;
        for (final ArenaStatePayload.Bonus un : bonus)
        {
            pas = Math.max(pas, Toile.largeur(font, temps(un), 2) + 8);
        }
        final int parRangee = Math.max(1, (int) ((bord - gauche + (pas - COTE) * u) / (pas * u)));
        for (int i = 0; i < bonus.size(); i++)
        {
            final int ticks = ClientArena.ticksLeft(bonus.get(i).ticks());
            final float x = gauche + i % parRangee * pas * u;
            final float y = bas - (i / parRangee + 1) * RANGEE * u;
            Toile.ouvrir(graphics, x, y, u);
            Toile.plaque(graphics, 0, 0, COTE, COTE, SuiviMatch.ORANGE);
            graphics.blit(4, 4, 0, 32, 32, mc.getMobEffectTextures().get(ItemClientParts.bonusEffect(bonus.get(i).type())));
            Toile.centre(graphics, font, temps(bonus.get(i)), COTE / 2F, COTE + 5, 2,
              ticks <= 60 ? FIN : Toile.BLANC);
            Toile.fermer(graphics);
            GimmickHudLayer.cover(x, y, x + pas * u, y + RANGEE * u);
        }
        return 0;
    }

    private static Component temps(final ArenaStatePayload.Bonus bonus)
    {
        return EtatObjectif.texte("clock.seconds", Objectifs.secondes(ClientArena.ticksLeft(bonus.ticks())));
    }
}
