package fr.kodistan.interregne.client.rpg.niveau;

import fr.kodistan.interregne.network.MonteeNiveauPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The character's level-ups that came during the tutorial: held back until it is over or skipped, then shown once (tour 1,
 * E5: the banner « NIVEAU SUPÉRIEUR » made the player think his town had grown, and the half-English skill tree took him
 * off his goal). Nothing is lost: the points were given by the server at once, only the announcement waits.
 */
final class MonteesRetenues
{
    private MonteesRetenues()
    {
    }

    /**
     * Several announcements as one: each skill from its first level before to its last level after, the points won added
     * up, the unspent points as the last one said.
     */
    static MonteeNiveauPayload fusionner(final List<MonteeNiveauPayload> annonces)
    {
        if (annonces.size() == 1)
        {
            return annonces.get(0);
        }
        final Map<ResourceLocation, int[]> parCategorie = new LinkedHashMap<>();
        int gagnes = 0;
        int nonDepenses = 0;
        for (final MonteeNiveauPayload annonce : annonces)
        {
            for (final MonteeNiveauPayload.Montee montee : annonce.montees())
            {
                parCategorie.merge(montee.categorie(), new int[] {montee.avant(), montee.apres()},
                  (deja, nouveau) -> new int[] {Math.min(deja[0], nouveau[0]), Math.max(deja[1], nouveau[1])});
            }
            gagnes += annonce.pointsGagnes();
            nonDepenses = annonce.pointsNonDepenses();
        }
        final List<MonteeNiveauPayload.Montee> montees = new ArrayList<>();
        parCategorie.forEach((categorie, niveaux) -> montees.add(new MonteeNiveauPayload.Montee(categorie, niveaux[0], niveaux[1])));
        return new MonteeNiveauPayload(montees, gagnes, nonDepenses);
    }
}
