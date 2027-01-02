package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.match.EtatObjectif;
import fr.kodistan.interregne.client.arena.match.Objectifs;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The circle on the ground has the colour of the panel and the marker, whoever the bar still belongs to. */
class ZoneRendererTest
{
    @Test
    void aloneInTheCircleIEmptyTheEnemysBar()
    {
        couleur(ZoneStyle.State.MINE, EtatObjectif.REPRENDS, false, false, true, 1, true);
    }

    @Test
    void anAllyEmptiesTheEnemysBar()
    {
        couleur(ZoneStyle.State.MINE, EtatObjectif.AIDE, false, false, false, 1, true);
    }

    @Test
    void theEnemyEmptiesOurBar()
    {
        couleur(ZoneStyle.State.ENEMY, EtatObjectif.ENNEMI, false, true, false, 1, false);
    }

    @Test
    void leftByEveryoneItIsFreeWhoeverHadTheBar()
    {
        couleur(ZoneStyle.State.FREE, EtatObjectif.LIBRE, false, true, false, 0, false);
        couleur(ZoneStyle.State.FREE, EtatObjectif.LIBRE, false, false, false, 0, false);
    }

    @Test
    void twoSidesInItAreContested()
    {
        couleur(ZoneStyle.State.CONTESTED, EtatObjectif.CONTESTE_DEDANS, true, true, true, 2, true);
    }

    @Test
    void notOpenYetItIsFaintAndEmpty()
    {
        final ZoneRenderer.Zone zone = zone(100, false, true, false, 0, false);
        assertEquals(ZoneStyle.State.WAITING, zone.state());
        assertEquals(0F, zone.progress());
    }

    private static void couleur(final ZoneStyle.State voulue, final EtatObjectif etat, final boolean conteste, final boolean aMoi, final boolean dedans,
      final int camps, final boolean campDedans)
    {
        final ZoneRenderer.Zone zone = zone(0, conteste, aMoi, dedans, camps, campDedans);
        assertEquals(voulue, zone.state());
        assertEquals(etat.couleur(), 0xFF000000 | zone.state().rgb(), "the panel's colour");
        assertEquals(0.5F, zone.progress());
    }

    private static ZoneRenderer.Zone zone(final int attente, final boolean conteste, final boolean aMoi, final boolean dedans, final int camps,
      final boolean campDedans)
    {
        final ObjectiveHud.Row rang = new ObjectiveHud.Row(new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE, Vec3.ZERO, 0.5F, -1, "x",
          conteste, false), attente, 0, ArenaEventPayload.NOBODY, 4, 4, false);
        final EtatObjectif etat = EtatObjectif.de(new EtatObjectif.Situation(ArenaObjectives.ZONE, attente > 0, conteste, true, aMoi, dedans, camps,
          campDedans, false, false));
        return ZoneRenderer.zone(new Objectifs.Vu(rang, etat, dedans, attente));
    }
}
