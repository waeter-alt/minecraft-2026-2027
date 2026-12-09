package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;

/**
 * The imperial palace (n° 1), on its platform at Y100: a keep with four turrets in the middle, two long wings ending in
 * round towers, a gate wall closing the court on the stair side, then the throne hall, the treasury, the Intendants'
 * map room and the rest inside. Drawn facing south, 100 × 60; the work is in {@link PalaisBuild}.
 */
final class PalaisImperial implements CiteStructure
{
    @Override
    public void build(final Site site)
    {
        new PalaisBuild(site).run();
    }

    @Override
    public int clearHeight()
    {
        return 64;
    }
}
