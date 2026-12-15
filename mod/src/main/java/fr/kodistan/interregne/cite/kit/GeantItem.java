package fr.kodistan.interregne.cite.kit;

import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;

/**
 * The item of a giant piece: placed, it lays the whole piece (all its tiles and filler), its anchor on the targeted cell and
 * its front toward the player, if every cell is free; otherwise it refuses with a short message.
 */
public class GeantItem extends BlockItem
{
    public static final String REFUS = "message.interregne.geant.pas_de_place";

    private final GeantBlock block;

    public GeantItem(final GeantBlock block, final Properties properties)
    {
        super(block, properties);
        this.block = block;
    }

    @Override
    public InteractionResult place(final BlockPlaceContext context)
    {
        final Level level = context.getLevel();
        final BlockPos at = context.getClickedPos();
        final Direction out = context.getHorizontalDirection().getOpposite();
        for (final BlockPos off : Geant.cells(block.piece(), out))
        {
            final BlockPos p = at.offset(off);
            if (level.isOutsideBuildHeight(p) || !level.getBlockState(p).canBeReplaced())
            {
                final Player player = context.getPlayer();
                if (player != null && !level.isClientSide)
                {
                    player.displayClientMessage(Component.translatable(REFUS), true);
                }
                return InteractionResult.FAIL;
            }
        }
        if (level instanceof ServerLevel server)
        {
            Geant.put(new WorldCanvas(server, 0, 0, 0), block.piece(), at.getX(), at.getY(), at.getZ(), out, true);
            final SoundType sound = block.defaultBlockState().getSoundType();
            level.playSound(null, at, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            final Player player = context.getPlayer();
            if (player == null || !player.getAbilities().instabuild)
            {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
