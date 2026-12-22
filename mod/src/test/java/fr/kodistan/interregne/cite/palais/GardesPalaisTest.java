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
        // Halfway up the stair (landing B, z -76) is the palace, its foot (z -30) is not
        final CityZone avecPalais = CiteGenerator.musicZone(plan, ancienne.dimension(), 3000, 0);
        assertTrue(avecPalais.inPalace("minecraft:overworld", 2999.5, -79.5, false));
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
}
