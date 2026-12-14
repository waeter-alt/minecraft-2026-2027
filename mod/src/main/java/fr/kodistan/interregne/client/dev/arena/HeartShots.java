package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.arena.ArenaLifeShards;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the healing hearts (retours 3, critère 7), target {@code arene-coeur}: {@code arene-coeur} (a red
 * and a golden heart on their pedestals, a dead player's heart between them) and {@code arene-coeur-modeles} (the two
 * models drawn big, face on).
 */
public final class HeartShots
{
    private HeartShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!"arene-coeur".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-coeur", 40, HeartShots::world));
        targets.add(new UiScenarios.Target("arene-coeur-modeles", 10, () -> Minecraft.getInstance().setScreen(new Models())));
        return true;
    }

    private static void world()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null)
        {
            return;
        }
        mc.player.setXRot(22);
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            final ServerLevel level = player.serverLevel();
            final Direction facing = player.getDirection();
            final Direction side = facing.getClockWise();
            final BlockPos front = player.blockPosition().relative(facing, 4);
            put(level, front.relative(side, -2), ArenaPedestalDraw.HEART);
            put(level, front.relative(side, 2), ArenaPedestalDraw.GOLDEN_HEART);
            ArenaLifeShards.drop(level, Vec3.atBottomCenterOf(front));
        });
    }

    private static void put(final ServerLevel level, final BlockPos pos, final String content)
    {
        level.setBlock(pos, ArenaPickupParts.PEDESTAL.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ArenaPedestalBlockEntity pedestal)
        {
            final var item = ArenaPedestalDraw.HEART.equals(content) ? ArenaCommonParts.HEART_ITEM.get() : ArenaCommonParts.GOLDEN_HEART_ITEM.get();
            pedestal.show(BuiltInRegistries.ITEM.getKey(item).toString(), ArenaPedestalDraw.color(content), 0, 0, false);
        }
    }

    /** The two models, big and face on. */
    private static final class Models extends Screen
    {
        Models()
        {
            super(Component.literal("arene-coeur-modeles"));
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            graphics.fill(0, 0, width, height, 0xFF505560);
            big(graphics, new ItemStack(ArenaCommonParts.HEART_ITEM.get()), width / 2 - 72, height / 2 - 32);
            big(graphics, new ItemStack(ArenaCommonParts.GOLDEN_HEART_ITEM.get()), width / 2 + 8, height / 2 - 32);
        }

        private static void big(final GuiGraphics graphics, final ItemStack stack, final int x, final int y)
        {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(4, 4, 4);
            graphics.renderItem(stack, 0, 0);
            graphics.pose().popPose();
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }
}
