package fr.kodistan.interregne.politics;

import fr.kodistan.interregne.music.CityZone;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The city's music zone is saved with the Empire: without it, a server restart silenced the city's theme until an
 * Intendant set the zone again.
 */
class EmpireCityZoneTest
{
    @Test
    void zoneSurvivesARestart()
    {
        final Empire empire = new Empire();
        final CityZone zone = CityZone.square("minecraft:overworld", 1200, -340, 118);
        empire.setCityZone(zone);
        final Empire reloaded = Empire.load(empire.save(new CompoundTag(), null), null);
        assertEquals(zone, reloaded.cityZone());
    }

    @Test
    void noZoneStaysNone()
    {
        final Empire empire = new Empire();
        assertNull(Empire.load(empire.save(new CompoundTag(), null), null).cityZone());
        empire.setCityZone(CityZone.square("minecraft:overworld", 0, 0, 50));
        empire.setCityZone(null);
        assertNull(Empire.load(empire.save(new CompoundTag(), null), null).cityZone(), "a removed zone does not come back");
        assertNull(Empire.load(new CompoundTag(), null).cityZone(), "a world saved before the zone was kept");
    }
}
