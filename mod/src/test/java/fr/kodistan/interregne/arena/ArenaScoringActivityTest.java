package fr.kodistan.interregne.arena;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the server counts as activity for the idle-victim guard, and which IP addresses can tell two accounts apart. */
class ArenaScoringActivityTest
{
    @Test
    @DisplayName("rotation serveur seule ne compte pas")
    void theServerSeenLookAloneIsNotActivity()
    {
        // Shoulder Surfing turns the camera, not the player: the look the server sees is no longer a source of activity.
        // Without a slot change, a jump, an item used, a blow given or the client packet, nothing makes a player active.
        assertFalse(ArenaScoring.slotChanged(4, 4), "a player who only turns, same slot held");
    }

    @Test
    void aHotbarSlotChangeIsActivity()
    {
        assertTrue(ArenaScoring.slotChanged(4, 5));
        assertTrue(ArenaScoring.slotChanged(null, 0), "the first slot seen in a session starts the idle clock");
    }

    @Test
    @DisplayName("saut après un coup ignoré")
    void aJumpRightAfterABlowIsIgnored()
    {
        // The knockback lifts the victim off the ground: the server sees a jump that the player did not do
        assertFalse(ArenaScoring.jumpCounts(100, 100));
        assertFalse(ArenaScoring.jumpCounts(100, 100 + ArenaScoring.KNOCKBACK_TICKS));
        assertTrue(ArenaScoring.jumpCounts(100, 101 + ArenaScoring.KNOCKBACK_TICKS));
        assertTrue(ArenaScoring.jumpCounts(null, 5), "never hurt: every jump is the player's");
    }

    @Test
    @DisplayName("rotation imposée à la réapparition ignorée")
    void anActivityPacketRightAfterARespawnIsIgnored()
    {
        // The death camera stops and the teleport turns the player to the spawn's angle: the client sees the camera turn
        // and sends a packet the player did not ask for
        assertFalse(ArenaScoring.clientPacketCounts(100, 100));
        assertFalse(ArenaScoring.clientPacketCounts(100, 100 + ArenaScoring.RESPAWN_GRACE_TICKS));
        assertTrue(ArenaScoring.clientPacketCounts(100, 101 + ArenaScoring.RESPAWN_GRACE_TICKS));
        assertTrue(ArenaScoring.clientPacketCounts(null, 5), "never respawned: every packet is the player's");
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
