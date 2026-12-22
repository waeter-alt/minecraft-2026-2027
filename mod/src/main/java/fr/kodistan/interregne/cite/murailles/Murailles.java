package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.murailles.Rempart.Kind;
import fr.kodistan.interregne.cite.murailles.Rempart.Round;

/**
 * Ramparts, towers, south gate and tolls (plan items 3, 31, 32, 33). The curtain walls and towers are passes over the
 * whole plan in their own layer, built before the streets so the streets pave through the passages. The gate towers of the
 * inner walls come after the curtains, and the thresholds that dress the streets through them in the decoration layer.
 */
public final class Murailles
{
    /** The plan has six sides to the enclosure and four inner walls; a missing one draws nothing. */
    public static final int STRETCHES = 10;

    private Murailles()
    {
    }

    public static void register(final CiteRegistry r)
    {
        for (int i = 0; i < STRETCHES; i++)
        {
            final int index = i;
            r.structure("courtine_" + i, CiteRegistry.REMPARTS, new Pass()
            {
                @Override
                public void build(final Site site)
                {
                    final Rempart rempart = Rempart.of(site);
                    if (index < rempart.cotes.size())
                    {
                        Courtines.draw(site.planCanvas(), rempart, rempart.cotes.get(index), (x, z) -> !Rempart.inGate(x, z, 0));
                    }
                }
            });
            r.pass("courtine_" + i);
        }
        r.structure(PortesDeVille.ID, CiteRegistry.REMPARTS, new PortesDeVille());
        r.pass(PortesDeVille.ID);
        r.structure(fr.kodistan.interregne.cite.rues.Seuils.ID, CiteRegistry.DECOR, new fr.kodistan.interregne.cite.rues.Seuils());
        r.pass(fr.kodistan.interregne.cite.rues.Seuils.ID);
        r.structure("tours", CiteRegistry.REMPARTS, new Pass()
        {
            @Override
            public void build(final Site site)
            {
                final Rempart rempart = Rempart.of(site);
                for (final Round t : rempart.rounds)
                {
                    if (t.kind() != Kind.PORTE)
                    {
                        Tour.draw(site.planCanvas(), rempart, t);
                    }
                }
                // Once every tower stands (a junction tower rises on the rim of a corner tower's terrace)
                for (final Round t : rempart.rounds)
                {
                    if (t.kind() != Kind.PORTE && Tour.terrace(t))
                    {
                        Terrasses.amenager(site.planCanvas(), t, Tour.deck(t, rempart));
                    }
                }
            }
        });
        r.pass("tours");

        // Main gate with its barbican, the bridge, and the tolls
        r.structure("porte_sud", CiteRegistry.BATIMENTS, new PorteSud());
        r.element("porte_principale_et_barbacane_pont", "porte_sud");
        r.structure("pont_levis", CiteRegistry.BATIMENTS, new PontLevis());
        r.element("pont_de_la_porte", "pont_levis");
        r.structure("peage", CiteRegistry.BATIMENTS, new Peage());
        r.element("peage_so", "peage");
        r.element("peage_se", "peage");
    }

    /** A structure that works across the plan: no door, nothing to clear. */
    abstract static class Pass implements CiteStructure
    {
        @Override
        public boolean needsDoor()
        {
            return false;
        }

        @Override
        public int clearHeight()
        {
            return 0;
        }
    }
}
