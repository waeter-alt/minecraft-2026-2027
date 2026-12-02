package fr.kodistan.interregne.arena;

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
    private static final ArenaScoring.Seen HERE = new ArenaScoring.Seen(10, 0);

    @Test
    void aMoveWithoutALookIsNotActivity()
    {
        // Knockback or another player's body moves a position; only the player's own input is activity (reported by the client)
        assertFalse(ArenaScoring.activity(HERE, new ArenaScoring.Seen(10, 0)), "a still victim moved by a push");
    }

    @Test
    void lookingAroundCountsEvenRightAfterAHit()
    {
        assertTrue(ArenaScoring.activity(HERE, new ArenaScoring.Seen(40, 0)));
        assertTrue(ArenaScoring.activity(HERE, new ArenaScoring.Seen(10, 20)));
        assertTrue(ArenaScoring.activity(null, HERE), "the first look of a player is activity");
    }

    @Test
    void aTunnelOrProxyAddressCannotTellPlayersApart() throws UnknownHostException
    {
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("127.0.0.1")));
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("192.168.1.20")));
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("::1")));
        assertEquals("93.184.216.34", ArenaScoring.networkAddress(InetAddress.getByName("93.184.216.34")));
    }

    @Test
    void anIpv6UniqueLocalAddressIsAPrivateNetworkToo() throws UnknownHostException
    {
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("fd12:3456:789a::1")));
        assertNull(ArenaScoring.networkAddress(InetAddress.getByName("fc00::1")));
        assertTrue(ArenaScoring.isUniqueLocal(InetAddress.getByName("fdff::1")));
        assertFalse(ArenaScoring.isUniqueLocal(InetAddress.getByName("fe80::1")), "fe80 is link-local, handled apart");
        assertEquals("2001:db8:0:0:0:0:0:1", ArenaScoring.networkAddress(InetAddress.getByName("2001:db8::1")));
    }
}
