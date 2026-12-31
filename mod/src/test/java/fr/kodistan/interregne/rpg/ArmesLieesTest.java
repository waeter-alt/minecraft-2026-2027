package fr.kodistan.interregne.rpg;

import fr.kodistan.interregne.rpg.liaison.ArmesLiees;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees.Arme;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees.Qualite;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slots per weapon quality (brief: novice wand 1, school wand 2, staff 3, netherite or crystal 4) and the static table
 * of bindable weapons, read without Spell Engine.
 */
class ArmesLieesTest
{
    @Test
    void slotsFollowQuality()
    {
        assertEquals(1, ArmesLiees.emplacements(false, 0), "baguette novice");
        assertEquals(2, ArmesLiees.emplacements(false, 1), "baguette d'école rang 1");
        assertEquals(2, ArmesLiees.emplacements(false, 2), "baguette d'école rang 2");
        assertEquals(3, ArmesLiees.emplacements(true, 1), "bâton rang 1");
        assertEquals(3, ArmesLiees.emplacements(true, 2), "bâton rang 2");
        for (int rang = 3; rang <= 5; rang++)
        {
            assertEquals(4, ArmesLiees.emplacements(false, rang), "baguette rang " + rang);
            assertEquals(4, ArmesLiees.emplacements(true, rang), "bâton rang " + rang);
        }
    }

    @Test
    void nativeSpellsCountTheChoiceStillToMake()
    {
        assertEquals(1, ArmesLiees.natifs(0, true), "bâton à choix pas encore choisi");
        assertEquals(1, ArmesLiees.natifs(1, false), "arme à sort natif");
        assertEquals(0, ArmesLiees.natifs(0, false));
        assertEquals(2, ArmesLiees.natifs(1, true));
    }

    @Test
    void fourSlotsNeedASecondSpellOfOneTier()
    {
        // The pools only have tiers 2, 3 and 4: one spell per tier fills 3 slots at most
        assertEquals(0, ArmesLiees.extraTierBinding(1));
        assertEquals(0, ArmesLiees.extraTierBinding(3));
        assertEquals(1, ArmesLiees.extraTierBinding(4));
    }

    @Test
    void everyRowMatchesItsQuality()
    {
        final Map<String, Arme> armes = ArmesLiees.armes();
        assertTrue(armes.size() >= 50, "table incomplète : " + armes.size());
        for (final Arme arme : armes.values())
        {
            assertEquals(arme.qualite().emplacements, arme.emplacements(), arme.id() + " : qualité " + arme.qualite());
            assertEquals(arme.qualite(), qualiteAttendue(arme), arme.id());
            assertTrue(arme.id().contains(":"), arme.id());
            assertEquals(arme.id(), arme.id().toLowerCase(), arme.id());
            if (arme.natif() != null)
            {
                assertTrue(arme.natif().contains(":"), arme.id() + " : sort natif " + arme.natif());
            }
        }
    }

    @Test
    void briefExamples()
    {
        assertEquals(1, slots("wizards:wand_novice"));
        assertEquals(2, slots("wizards:wand_fire"));
        assertEquals(3, slots("wizards:staff_arcane"));
        assertEquals(4, slots("wizards:staff_netherite_frost"));
        assertEquals(4, slots("wizards:staff_crystal_arcane"));
        // Spell chosen in hand: no native spell in the table, a place kept for it
        final Arme sorcier = ArmesLiees.armes().get("wizards:staff_wizard");
        assertTrue(sorcier.choix());
        assertEquals(ArmesLiees.ARCANE_FIRE_FROST, sorcier.vivier());
        assertFalse(ArmesLiees.armes().get("wizards:wand_novice").choix());
    }

    @Test
    void meleeWeaponsTakeTheirClassSpells()
    {
        assertEquals(ArmesLiees.ROGUE, ArmesLiees.armes().get("rogues:iron_dagger").vivier());
        assertEquals(ArmesLiees.ROGUE, ArmesLiees.armes().get("arsenal:unique_sickle_sw").vivier());
        assertEquals(ArmesLiees.WARRIOR, ArmesLiees.armes().get("rogues:diamond_glaive").vivier());
        assertEquals(ArmesLiees.WARRIOR, ArmesLiees.armes().get("arsenal:unique_double_axe_1").vivier());
        assertEquals(ArmesLiees.PALADIN, ArmesLiees.armes().get("paladins:iron_claymore").vivier());
        assertEquals(ArmesLiees.PALADIN, ArmesLiees.armes().get("arsenal:unique_hammer_2").vivier());
        // Same 1/2/3/4 ladder as the wands and staves, by material
        assertEquals(1, slots("rogues:flint_dagger"));
        assertEquals(1, slots("paladins:wooden_great_hammer"));
        assertEquals(2, slots("rogues:iron_dagger"));
        assertEquals(2, slots("rogues:golden_double_axe"));
        assertEquals(3, slots("paladins:diamond_mace"));
        assertEquals(4, slots("rogues:netherite_glaive"));
        assertEquals(4, slots("paladins:ruby_claymore"));
        assertEquals(4, slots("arsenal:unique_dagger_1"));
        // The fixed weapon skill is not a spell to choose
        assertFalse(ArmesLiees.armes().get("rogues:iron_dagger").choix());
        // Every sword goes to the paladin, on the same ladder; its fixed skill comes back if the item has no container
        for (final Map.Entry<String, Integer> epee : Map.of("minecraft:wooden_sword", 1, "minecraft:stone_sword", 1, "minecraft:iron_sword", 2, "minecraft:golden_sword", 2,
          "minecraft:diamond_sword", 3, "minecraft:netherite_sword", 4, "arsenal:unique_longsword_sw", 4,
          "minecolonies:iron_scimitar", 2, "minecolonies:chiefsword", 3, "create:cardboard_sword", 1).entrySet())
        {
            assertEquals(epee.getValue(), slots(epee.getKey()), epee.getKey());
            assertEquals(ArmesLiees.PALADIN, ArmesLiees.armes().get(epee.getKey()).vivier(), epee.getKey());
            assertEquals(epee.getKey().startsWith("arsenal:") ? null : "rpg_series:swift_strikes", ArmesLiees.armes().get(epee.getKey()).natif(), epee.getKey());
            assertFalse(ArmesLiees.armes().get(epee.getKey()).choix(), epee.getKey());
        }
        // No class pool for spears, axes, bows or shields
        for (final String id : Set.of("arsenal:unique_spear_sw", "minecraft:iron_axe", "minecraft:bow", "paladins:iron_kite_shield", "arsenal:unique_longbow_1"))
        {
            assertFalse(ArmesLiees.armes().containsKey(id), id);
        }
    }

    @Test
    void everyPoolTagExists() throws IOException
    {
        for (final String vivier : ArmesLiees.viviers())
        {
            final String chemin = "/data/interregne/tags/spell/liaison/" + vivier + ".json";
            try (InputStream in = ArmesLieesTest.class.getResourceAsStream(chemin))
            {
                assertNotNull(in, "tag manquant : " + chemin);
                final String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(json.contains("spell_book/"), chemin);
                // A missing mod must never break the tag
                assertFalse(json.contains("\"required\": true"), chemin);
                for (final String ecole : vivier.split("_"))
                {
                    assertTrue(json.contains("spell_book/" + ecole + "\""), chemin + " sans l'école " + ecole);
                }
            }
        }
    }

    private static int slots(final String id)
    {
        return ArmesLiees.armes().get(id).emplacements();
    }

    private static Qualite qualiteAttendue(final Arme arme)
    {
        if (arme.rang() >= 3)
        {
            return Qualite.SUPERIEURE;
        }
        if (arme.melee())
        {
            return switch (arme.rang())
            {
                case 0 -> Qualite.MELEE_COMMUNE;
                case 1 -> Qualite.MELEE_FER;
                default -> Qualite.MELEE_DIAMANT;
            };
        }
        if (arme.baton())
        {
            return Qualite.BATON;
        }
        return arme.rang() == 0 ? Qualite.BAGUETTE_NOVICE : Qualite.BAGUETTE_ECOLE;
    }
}
