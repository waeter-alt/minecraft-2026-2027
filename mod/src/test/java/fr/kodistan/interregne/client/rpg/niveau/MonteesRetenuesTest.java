package fr.kodistan.interregne.client.rpg.niveau;

import fr.kodistan.interregne.network.MonteeNiveauPayload;
import fr.kodistan.interregne.network.MonteeNiveauPayload.Montee;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tour 1, E5: the level-ups held during the tutorial show once, merged, nothing lost.
 */
class MonteesRetenuesTest
{
    private static final ResourceLocation COMBAT = ResourceLocation.fromNamespaceAndPath("interregne", "combat");
    private static final ResourceLocation METIER = ResourceLocation.fromNamespaceAndPath("interregne", "metier");

    @Test
    void oneAnnouncementIsKeptAsItIs()
    {
        final MonteeNiveauPayload seule = new MonteeNiveauPayload(List.of(new Montee(COMBAT, 1, 2)), 1, 1);
        assertSame(seule, MonteesRetenues.fusionner(List.of(seule)));
    }

    @Test
    void severalAreMergedSkillBySkill()
    {
        final MonteeNiveauPayload fusion = MonteesRetenues.fusionner(List.of(
          new MonteeNiveauPayload(List.of(new Montee(COMBAT, 1, 2)), 1, 1),
          new MonteeNiveauPayload(List.of(new Montee(METIER, 3, 4), new Montee(COMBAT, 2, 3)), 2, 3),
          new MonteeNiveauPayload(List.of(new Montee(COMBAT, 3, 4)), 1, 4)));
        assertEquals(List.of(new Montee(COMBAT, 1, 4), new Montee(METIER, 3, 4)), fusion.montees());
        assertEquals(4, fusion.pointsGagnes());
        assertEquals(4, fusion.pointsNonDepenses());
    }
}
