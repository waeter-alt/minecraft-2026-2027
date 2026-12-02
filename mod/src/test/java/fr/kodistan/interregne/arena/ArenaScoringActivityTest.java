package fr.kodistan.interregne.arena;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What counts as activity for the idle-victim guard, and which IP addresses can tell two accounts apart. */
class ArenaScoringActivityTest
{
    private static final ArenaScoring.Seen HERE = new ArenaScoring.Seen(new Vec3(0, 64, 0), 10, 0);

    @Test
    void aKnockbackIsNotActivity()
    {
        final ArenaScoring.Seen pushed = new ArenaScoring.Seen(new Vec3(1.2, 64, 0), 10, 0);
        assertFalse(ArenaScoring.activity(HERE, pushed, true), "a hit's recoil moved an AFK victim");
        assertTrue(ArenaScoring.activity(HERE, pushed, false), "walking on one's own");
    }

    @Test
    void lookingAroundCountsEvenRightAfterAHit()
    {
        assertTrue(ArenaScoring.activity(HERE, new ArenaScoring.Seen(new Vec3(0, 64, 0), 40, 0), true));
        assertFalse(ArenaScoring.activity(HERE, HERE, false));
    }

    @Test
    void aTunnelOrProxyAddressCannotTellPlayersApart() throws UnknownHostException
    {
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("127.0.0.1")));
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("192.168.1.20")));
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("::1")));
        assertEquals("93.184.216.34", ArenaScoring.networkAddress(InetAddress.getByName("93.184.216.34")));
    }
}
