package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.CiteGenerator;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.music.CityZone;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The palace's guards find the city from its saved zone alone (Duncan's world is locked), and stand where Duncan saw them.
 */
class GardesPalaisTest
{
    @Test
    void laFontaineSeRetrouveDepuisLaZoneEtLePalaisAvecElle()
    {
        final CitePlan plan = CitePlan.load();
        final CityZone neuve = CiteGenerator.musicZone(plan, "minecraft:overworld", 3000, 0);
        // A zone saved before the palace was part of it: same walls, no palace
        final CityZone ancienne = new CityZone(neuve.dimension(), neuve.walls(), neuve.towers(), neuve.boxes(), List.of());
        final double[] fontaine = GardesPalais.fontaine(plan, ancienne);
        assertNotNull(fontaine);
        assertArrayEquals(new double[] {3000, 0}, fontaine, 1e-9);
        assertFalse(CiteGenerator.musicZone(plan, ancienne.dimension(), 3000, 0).palace().isEmpty());
        // The top terrace (z -125) is the palace, landing B (z -76) and the foot (z -30) are not
        final CityZone avecPalais = CiteGenerator.musicZone(plan, ancienne.dimension(), 3000, 0);
        assertTrue(avecPalais.inPalace("minecraft:overworld", 2999.5, -125.5, false));
        assertFalse(avecPalais.inPalace("minecraft:overworld", 2999.5, -79.5, false));
        assertFalse(avecPalais.inPalace("minecraft:overworld", 2999.5, -30, false));
    }

    @Test
    void uneZoneQuiNeVientPasDuPlanNEstPasTouchee()
    {
        final CitePlan plan = CitePlan.load();
        final CityZone neuve = CiteGenerator.musicZone(plan, "minecraft:overworld", 0, 0);
        final List<CityZone.Point> tordus = new java.util.ArrayList<>(neuve.walls());
        tordus.set(2, new CityZone.Point(tordus.get(2).x() + 5, tordus.get(2).z()));
        assertNull(GardesPalais.fontaine(plan, new CityZone(neuve.dimension(), tordus, neuve.towers(), neuve.boxes(), List.of())));
    }

    @Test
    void vingtQuatreGardesChacunSaCle()
    {
        assertEquals(24, GardesPalais.POSTES.size());
        final Set<String> cles = new HashSet<>();
        final Set<String> cases = new HashSet<>();
        for (int i = 0; i < GardesPalais.POSTES.size(); i++)
        {
            cles.add(GardesPalais.cle(i));
            final GardesPalais.Poste p = GardesPalais.POSTES.get(i);
            cases.add(p.dx() + "," + p.dz());
            // On the stair, between its parapets (plan x -15..15, z -130..-24)
            assertTrue(p.dx() > -15 && p.dx() < 15 && p.dz() > -130 && p.dz() < -24, p.toString());
        }
        assertEquals(24, cles.size());
        assertEquals(24, cases.size());
    }

    @Test
    void laSalleDuTroneADeuxRangeesEtDeuxGardesAuTrone()
    {
        final Set<String> cases = new HashSet<>();
        for (int i = 0; i < GardesPalais.POSTES_SALLE.size(); i++)
        {
            final GardesPalais.Poste p = GardesPalais.POSTES_SALLE.get(i);
            cases.add(p.dx() + "," + p.dz());
            // Inside the hall, between its pillar rows (plan x -10 and 9) and from the dais (z -246) to the doors (z -216)
            assertTrue(p.dx() > -10 && p.dx() < 9 && p.dz() >= -246 && p.dz() <= -216, p.toString());
            // Off the runner (plan x -3..2)
            assertTrue(p.dx() < -3 || p.dx() > 2, p.toString());
            assertFalse(GardesPalais.cleSalle(i).equals(GardesPalais.cle(i)));
        }
        assertEquals(GardesPalais.POSTES_SALLE.size(), cases.size());
        final long ouest = GardesPalais.POSTES_SALLE.stream().filter(p -> p.dx() == -8).count();
        final long est = GardesPalais.POSTES_SALLE.stream().filter(p -> p.dx() == 7).count();
        assertEquals(5, ouest);
        assertEquals(5, est);
    }

    @Test
    void lesAnciensGardesDeLaSalleSeulsSontRenvoyes()
    {
        assertTrue(GardesPalais.ancienDeLaSalle("palais_imperial/palais_imperial/garde_imperial#trone-o"));
        assertTrue(GardesPalais.ancienDeLaSalle("palais_imperial/palais_imperial/garde_imperial#porte-salle-b"));
        assertFalse(GardesPalais.ancienDeLaSalle("palais_imperial/palais_imperial/garde_imperial#grille-o"), "the court's gate keeps its guards");
        assertFalse(GardesPalais.ancienDeLaSalle("palais_imperial/palais_imperial/courtisan#salle-1"));
        assertFalse(GardesPalais.ancienDeLaSalle("palais/salle-garde-0"));
    }
}
