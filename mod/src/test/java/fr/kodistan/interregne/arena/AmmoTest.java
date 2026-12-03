package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The ammunition (mod/docs/mode-pvp.md, 5.2): crystals under the cap, the share a victim drops, what a change of kit
 * keeps, and the cooldowns a crystal shortens for a melee kit, small and large in proportion (+5 / +20 → 25 % / 100 %).
 */
class AmmoTest
{
    @Test
    void aCrystalGivesUpToTheCap()
    {
        assertEquals(15, ArenaAmmo.add(10, 32, 5));
        assertEquals(32, ArenaAmmo.add(30, 32, 20));
        assertEquals(2, ArenaAmmo.gained(30, 32, 20));
        assertEquals(0, ArenaAmmo.gained(32, 32, 5), "au plafond, le cristal reste où il est");
        assertEquals(40, ArenaAmmo.add(40, 32, 5), "au-dessus du plafond, rien n'est retiré");
        assertEquals(0, ArenaAmmo.gained(40, 32, 5));
        assertEquals(10, ArenaAmmo.add(10, 32, 0));
    }

    @Test
    void aVictimDropsHalfInCrystalsOfFive()
    {
        assertEquals(2, ArenaAmmo.droppedCrystals(23, 0.5, 5), "11,5 arrondi en cristaux de 5");
        assertEquals(2, ArenaAmmo.droppedCrystals(20, 0.5, 5));
        assertEquals(1, ArenaAmmo.droppedCrystals(10, 0.5, 5));
        assertEquals(0, ArenaAmmo.droppedCrystals(9, 0.5, 5));
        assertEquals(0, ArenaAmmo.droppedCrystals(0, 0.5, 5));
        assertEquals(6, ArenaAmmo.droppedCrystals(32, 1.0, 5));
        assertEquals(0, ArenaAmmo.droppedCrystals(32, 0, 5));
        assertEquals(6, ArenaAmmo.droppedCrystals(32, 3.0, 5), "jamais plus que tout");
    }

    @Test
    void aChangeOfKitKeepsTheCountUnderTheNewCap()
    {
        final ArenaKit.Ammo arrows = new ArenaKit.Ammo("minecraft:arrow", 16, 32);
        final ArenaKit.Ammo runes = new ArenaKit.Ammo("runes:fire_stone", 12, 20);
        assertEquals(20, ArenaAmmo.convert(arrows, 28, runes), "plafonné au nouveau kit");
        assertEquals(9, ArenaAmmo.convert(arrows, 9, runes), "le compte est gardé");
        assertEquals(0, ArenaAmmo.convert(arrows, 28, null), "vers un kit de mêlée : plus de munitions");
        assertEquals(12, ArenaAmmo.convert(null, 0, runes), "depuis un kit de mêlée : le départ du nouveau kit");
    }

    @Test
    void aCrystalShortensAMeleeKitsCooldownsInProportion()
    {
        final double small = 5.0 / 20.0;
        assertEquals(150, ArenaAmmo.reducedCooldown(200, small), "petit cristal : un quart en moins");
        assertEquals(0, ArenaAmmo.reducedCooldown(200, 1.0), "gros cristal : plus de recharge");
        assertEquals(200, ArenaAmmo.reducedCooldown(200, 0));
        assertEquals(0, ArenaAmmo.reducedCooldown(0, small));
        assertEquals(0, ArenaAmmo.reducedCooldown(200, 2.0), "jamais négatif");
        assertEquals(3, ArenaAmmo.reducedCooldown(4, small));
    }
}
