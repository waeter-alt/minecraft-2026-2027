package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickupParts;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaRewards;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the pedestals and bonuses (T8, T9).
 * <ul>
 *   <li>{@code arene-hud-bonus}: the PvP HUD with the four bonuses at once (Hâte, Bond, Rage, Bouclier), and the
 *   ammunition near its cap. The red of a bonus about to end is in {@code arene-hud}.</li>
 *   <li>{@code arene-socle}: four pedestals put in the test world in front of the player: a red heart, a Rage, a
 *   golden pedestal with its rare item, and a golden heart coming back (its ring half full).</li>
 *   <li>{@code arene-objets} (retours 1, point 10): the hotbar with the five arena items, and the bonus stack with the
 *   three new effects (Invisibilité, Vampirisme, Peau de fer); with it, {@code arene-objet-<id>}, the tooltip of each
 *   item alone ({@code grenade}, {@code fumigene}, {@code fiole_foudre}, {@code perle_saut}, {@code totem}).</li>
 * </ul>
 * The pedestals stay in the test world of the worktree after the capture.
 */
public final class PickupShots
{
    private PickupShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-hud-bonus" -> targets.add(new UiScenarios.Target("arene-hud-bonus", 0, PickupShots::bonuses));
            case "arene-socle" -> targets.add(new UiScenarios.Target("arene-socle", 60, PickupShots::pedestals));
            case "arene-objets" ->
            {
                targets.add(new UiScenarios.Target("arene-objets", 20, PickupShots::items));
                for (final String content : ArenaPickups.ITEMS)
                {
                    targets.add(new UiScenarios.Target("arene-objet-" + content.substring(ArenaPickups.ITEM_PREFIX.length()), 0, () -> tooltip(content)));
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void bonuses()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        mc.player.getActiveEffectsMap().clear();
        ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"), new ArenaStatePayload("minecraft:arrow", 30, 32, false, 2, 12,
          List.of(new ArenaStatePayload.Bonus("hate", 300, 360), new ArenaStatePayload.Bonus("bond", 200, 360),
            new ArenaStatePayload.Bonus("rage", 340, 400), new ArenaStatePayload.Bonus("bouclier", 240, 400)), 0, 0, "base"), 60_000);
        Announcer.demo(null, 0, List.of());
    }

    /** The five items in the hotbar (never in the grapple's slot 7), the three effects in the bonus stack. */
    private static void items()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        mc.player.getActiveEffectsMap().clear();
        itemsState();
        Announcer.demo(null, 0, List.of());
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null)
        {
            return;
        }
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            for (int slot = 0; slot < 9; slot++)
            {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
            for (int i = 0; i < ArenaPickups.ITEMS.size(); i++)
            {
                final Item item = ArenaItemParts.item(ArenaPickups.ITEMS.get(i));
                player.getInventory().setItem(i, item == null ? ItemStack.EMPTY : new ItemStack(item));
            }
            player.getInventory().selected = 0;
            player.inventoryMenu.broadcastChanges();
        });
    }

    /**
     * The three new effects in the bonus stack, sent again by every target: the countdowns run while the probe looks, and a
     * second that turns between two of its frames reads as two numbers on top of each other. Multiples of 20 ticks leave
     * half a second either side of the probe's frames, whatever the target's settle time (also a multiple of 20 plus 8).
     */
    private static void itemsState()
    {
        ClientArena.demo(new ArenaEnterPayload("piege", "Le Piège", "fermee"), new ArenaStatePayload("minecraft:arrow", 24, 32, false, 1, 6,
          List.of(new ArenaStatePayload.Bonus(ArenaBonuses.INVISIBILITY, 120, 160), new ArenaStatePayload.Bonus(ArenaBonuses.VAMPIRISM, 260, 300),
            new ArenaStatePayload.Bonus(ArenaBonuses.IRON_SKIN, 80, 240)), 0, 0, "base"), 60_000);
    }

    /** One item's tooltip, alone on the screen. */
    private static void tooltip(final String content)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        itemsState();
        final Item item = ArenaItemParts.item(content);
        mc.setScreen(new TooltipScreen(item == null ? ItemStack.EMPTY : new ItemStack(item)));
    }

    private static final class TooltipScreen extends Screen
    {
        private final ItemStack stack;

        TooltipScreen(final ItemStack stack)
        {
            super(Component.literal("arene-objet"));
            this.stack = stack;
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            graphics.renderTooltip(font, stack, width / 2 - 60, height / 3);
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }

    private static void pedestals()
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
        final String golden = ArenaRewards.ids().isEmpty() ? BuiltInRegistries.ITEM.getKey(ArenaCommonParts.GOLDEN_HEART_ITEM.get()).toString()
          : BuiltInRegistries.ITEM.getKey(ArenaRewards.get(ArenaRewards.ids().getFirst()).getItem()).toString();
        final String red = BuiltInRegistries.ITEM.getKey(ArenaCommonParts.HEART_ITEM.get()).toString();
        final String yellow = BuiltInRegistries.ITEM.getKey(ArenaCommonParts.GOLDEN_HEART_ITEM.get()).toString();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            final ServerLevel level = player.serverLevel();
            final Direction facing = player.getDirection();
            final Direction side = facing.getClockWise();
            final BlockPos front = player.blockPosition().relative(facing, 6);
            put(level, front.relative(side, -3), red, ArenaPedestalDraw.color(ArenaPedestalDraw.HEART), 0, 0, false);
            put(level, front.relative(side, -1), "bonus:rage", ArenaPickups.EPIC, 0, 0, false);
            put(level, front.relative(side, 1), golden, ArenaPickups.LEGENDARY, 0, 0, true);
            put(level, front.relative(side, 3), yellow, ArenaPedestalDraw.color(ArenaPedestalDraw.GOLDEN_HEART), 400, 900, false);
        });
    }

    private static void put(final ServerLevel level, final BlockPos pos, final String display, final int color, final int remaining, final int total,
      final boolean golden)
    {
        for (int up = 1; up <= 3; up++)
        {
            level.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(pos, ArenaPickupParts.PEDESTAL.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ArenaPedestalBlockEntity pedestal)
        {
            pedestal.show(display, color, remaining, total, golden);
        }
    }
}
