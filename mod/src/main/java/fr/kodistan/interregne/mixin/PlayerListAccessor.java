package fr.kodistan.interregne.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * GameTests only: a FakePlayer joins the list of connected players for the length of one check, so that what the server
 * broadcasts to operators reaches it (getPlayers is a read-only view; makeMockServerPlayerInLevel crashes on our
 * login sync packets).
 */
@Mixin(PlayerList.class)
public interface PlayerListAccessor
{
    @Accessor("players")
    List<ServerPlayer> interregne$players();
}
