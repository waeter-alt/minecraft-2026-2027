package fr.kodistan.interregne.war;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An assault respawn waiting when the server stops is forgotten with it: in single player, the next world sent the player,
 * at his next death, to the coordinates of the first world's town hall.
 */
class AssaultRespawnStopTest
{
    @Test
    @SuppressWarnings("unchecked")
    void aStoppedServerForgetsTheRespawnsWaiting() throws ReflectiveOperationException
    {
        final UUID player = UUID.randomUUID();
        final Class<?> pendingType = Class.forName("fr.kodistan.interregne.war.AssaultRespawn$Pending");
        final Constructor<?> make = pendingType.getDeclaredConstructors()[0];
        make.setAccessible(true);
        final Field field = AssaultRespawn.class.getDeclaredField("PENDING");
        field.setAccessible(true);
        ((Map<UUID, Object>) field.get(null)).put(player, make.newInstance(100L, Level.OVERWORLD, BlockPos.ZERO));
        assertTrue(AssaultRespawn.pending(player));

        final ServerStoppedEvent stopped = new ServerStoppedEvent(null);
        for (final Method method : AssaultRespawn.class.getDeclaredMethods())
        {
            if (Modifier.isStatic(method.getModifiers()) && method.getParameterCount() == 1 && method.getParameterTypes()[0] == ServerStoppedEvent.class)
            {
                method.setAccessible(true);
                method.invoke(null, stopped);
            }
        }
        assertFalse(AssaultRespawn.pending(player), "the respawn of the world that stopped must not wait for the next one");
    }
}
