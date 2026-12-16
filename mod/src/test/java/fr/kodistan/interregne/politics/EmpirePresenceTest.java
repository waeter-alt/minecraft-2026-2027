package fr.kodistan.interregne.politics;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The day's presence points are saved with the Empire: a restart used to hand every player a fresh daily cap of
 * presence Influence, as many times a day as the server restarted.
 */
class EmpirePresenceTest
{
    private static final long DAY = 20_438;

    @Test
    void todaysPresenceSurvivesARestart()
    {
        final Empire empire = new Empire();
        final UUID player = UUID.randomUUID();
        empire.presenceToday(player, DAY);
        empire.addPresence(player);
        empire.addPresence(player);
        final Empire reloaded = Empire.load(empire.save(new CompoundTag(), null), null);
        assertEquals(2, reloaded.presenceToday(player, DAY), "the points earned today count after the restart");
        assertEquals(0, reloaded.presenceToday(player, DAY + 1), "a new day starts from zero");
    }

    @Test
    void anOldSaveStartsFromZero()
    {
        assertEquals(0, Empire.load(new CompoundTag(), null).presenceToday(UUID.randomUUID(), DAY));
    }
}
