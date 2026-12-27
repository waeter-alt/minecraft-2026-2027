package fr.kodistan.interregne.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.kodistan.interregne.arena.ArenaIncognito;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The steps, blows, doors and thrown items of an admin hidden in an arena are heard by him alone. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ArenaIncognitoPacketsMixin
{
    @Shadow
    public ServerPlayer player;

    @WrapMethod(method = "handleMovePlayer")
    private void interregne$quietMove(final ServerboundMovePlayerPacket packet, final Operation<Void> original)
    {
        ArenaIncognito.quietly(player, () -> original.call(packet));
    }

    @WrapMethod(method = "handlePlayerAction")
    private void interregne$quietAction(final ServerboundPlayerActionPacket packet, final Operation<Void> original)
    {
        ArenaIncognito.quietly(player, () -> original.call(packet));
    }

    @WrapMethod(method = "handleUseItemOn")
    private void interregne$quietUseOn(final ServerboundUseItemOnPacket packet, final Operation<Void> original)
    {
        ArenaIncognito.quietly(player, () -> original.call(packet));
    }

    @WrapMethod(method = "handleUseItem")
    private void interregne$quietUse(final ServerboundUseItemPacket packet, final Operation<Void> original)
    {
        ArenaIncognito.quietly(player, () -> original.call(packet));
    }

    @WrapMethod(method = "handleInteract")
    private void interregne$quietInteract(final ServerboundInteractPacket packet, final Operation<Void> original)
    {
        ArenaIncognito.quietly(player, () -> original.call(packet));
    }
}
