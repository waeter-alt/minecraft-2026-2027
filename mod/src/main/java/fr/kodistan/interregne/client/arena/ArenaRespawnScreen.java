package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaSpawnChoicePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Dead in the arena (mod/docs/mode-pvp.md, 3.6): who did it, the countdown, and the four spawn points on a map of the
 * arena drawn from the blocks the client has, the one farthest from the enemies preselected by the server. A click picks
 * another one. The server ends the countdown: its word that the player is back closes the screen.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaRespawnScreen extends Screen
{
    private static final ResourceLocation MAP = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_respawn_map");
    /** The map texture's largest side, in pixels: a wider arena is sampled every few blocks. */
    private static final int MAP_TEXELS = 192;
    private static final int MARKER = 11;
    private static final int GAP = 4;
    private static final int BAR_H = 3;

    private final ArenaDeathPayload state;
    private final boolean demo;
    private final long readyAt;
    private final int totalMs;
    private int chosen;
    @Nullable
    private DynamicTexture map;

    ArenaRespawnScreen(final ArenaDeathPayload state, final boolean demo)
    {
        this(state, demo, state.ticks() * 50, state.chosen());
    }

    /** Opened again with the countdown where it is, and the spawn point the player last clicked (the server keeps that one). */
    ArenaRespawnScreen(final ArenaDeathPayload state, final int leftMs, final int chosen)
    {
        this(state, false, leftMs, chosen);
    }

    private ArenaRespawnScreen(final ArenaDeathPayload state, final boolean demo, final int leftMs, final int chosen)
    {
        super(Component.literal("Éliminé"));
        this.state = state;
        this.demo = demo;
        this.totalMs = Math.max(1, state.ticks() * 50);
        this.readyAt = Util.getMillis() + leftMs;
        this.chosen = chosen >= 0 && chosen < state.spawns().size() ? chosen : state.chosen();
    }

    /**
     * UiShot: the screen over the arena around the player, {@code leftMs} of a 4 s countdown still to go, nothing sent
     * to the server.
     */
    public static void openDemo(final String killer, final int chosen, final int leftMs)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final BlockPos at = minecraft.player.blockPosition();
        final List<BlockPos> spawns = List.of(at.offset(40, 0, 0), at.offset(-14, 0, 43), at.offset(-40, 0, 0), at.offset(-14, 0, -43));
        final ArenaDeathPayload state = new ArenaDeathPayload(true, 80, minecraft.player.position().add(8, 0, -6), spawns, chosen,
          at.offset(-56, -20, -56), at.offset(55, 30, 55), killer);
        ArenaDeathCamera.start(state.death());
        minecraft.setScreen(new ArenaRespawnScreen(state, true, leftMs, chosen));
    }

    /** The player's HUD stays off behind this screen. */
    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Pre event)
    {
        if (Minecraft.getInstance().screen instanceof ArenaRespawnScreen)
        {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Layout, recomputed per frame so it follows the window

    private record Layout(int titleScale, int titleY, int killerY, int numberY, int mapX, int mapY, int mapSize, int buttonY, int barY)
    {
    }

    private Layout layout()
    {
        final int titleScale = width >= 200 && height >= 180 ? 2 : 1;
        int y = 6;
        final int titleY = y;
        y += 8 * titleScale + 3;
        final int killerY = y;
        if (!state.killer().isEmpty())
        {
            y += 9 + 2;
        }
        final int numberY = y;
        y += 24 + GAP;
        // Below the map: the button, the countdown bar, a margin
        final int below = GAP + Ui.BUTTON_H + GAP + BAR_H + 6;
        final int size = Mth.clamp(Math.min(width - 32, height - y - below), 48, 168);
        final int mapX = (width - size) / 2;
        final int buttonY = y + size + GAP;
        return new Layout(titleScale, titleY, killerY, numberY, mapX, y, size, buttonY, buttonY + Ui.BUTTON_H + GAP);
    }

    private int buttonWidth()
    {
        return Math.max(110, font.width(kitLabel()) + 16);
    }

    private static String kitLabel()
    {
        return Component.translatable("interregne.arena.kits.change").getString();
    }

    private long leftMs()
    {
        return Math.max(0, readyAt - Util.getMillis());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The map

    @Override
    protected void init()
    {
        super.init();
        if (map == null)
        {
            map = drawMap();
            if (map != null)
            {
                minecraft.getTextureManager().register(MAP, map);
            }
        }
    }

    private int boxWidth()
    {
        return state.boxMax().getX() - state.boxMin().getX() + 1;
    }

    private int boxDepth()
    {
        return state.boxMax().getZ() - state.boxMin().getZ() + 1;
    }

    /** Seen from above, with the shading of a vanilla map; columns not loaded stay clear. */
    @Nullable
    private DynamicTexture drawMap()
    {
        final ClientLevel level = minecraft.level;
        if (level == null)
        {
            return null;
        }
        final int step = Math.max(1, (int) Math.ceil(Math.max(boxWidth(), boxDepth()) / (double) MAP_TEXELS));
        final int w = Math.max(1, boxWidth() / step);
        final int d = Math.max(1, boxDepth() / step);
        final NativeImage image = new NativeImage(w, d, true);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int tx = 0; tx < w; tx++)
        {
            int previous = Integer.MIN_VALUE;
            for (int tz = 0; tz < d; tz++)
            {
                final int x = state.boxMin().getX() + tx * step;
                final int z = state.boxMin().getZ() + tz * step;
                if (!level.hasChunk(x >> 4, z >> 4))
                {
                    image.setPixelRGBA(tx, tz, 0);
                    continue;
                }
                int y = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, state.boxMax().getY());
                MapColor color = MapColor.NONE;
                while (y >= state.boxMin().getY())
                {
                    pos.set(x, y, z);
                    final BlockState block = level.getBlockState(pos);
                    color = block.getMapColor(level, pos);
                    if (color != MapColor.NONE)
                    {
                        break;
                    }
                    y--;
                }
                if (color == MapColor.NONE)
                {
                    image.setPixelRGBA(tx, tz, 0);
                    previous = Integer.MIN_VALUE;
                    continue;
                }
                final MapColor.Brightness light = previous == Integer.MIN_VALUE || y == previous ? MapColor.Brightness.NORMAL
                  : y > previous ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                image.setPixelRGBA(tx, tz, color.calculateRGBColor(light));
                previous = y;
            }
        }
        return new DynamicTexture(image);
    }

    /** Where a block position falls on the map, in screen coordinates. */
    private int mapX(final Layout at, final double x)
    {
        return at.mapX() + (int) Math.round((x - state.boxMin().getX()) / boxWidth() * at.mapSize());
    }

    private int mapY(final Layout at, final double z)
    {
        return at.mapY() + (int) Math.round((z - state.boxMin().getZ()) / boxDepth() * at.mapSize());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Drawing

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // Light enough to see the place of death from above, dark enough for the text
        graphics.fillGradient(0, 0, width, height, 0x40100808, 0xA0100404);
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);
        final Layout at = layout();
        final int cx = width / 2;
        drawScaled(graphics, "Éliminé", cx, at.titleY(), at.titleScale(), 0xFFFF6B5B);
        if (!state.killer().isEmpty())
        {
            final String by = Ui.fit(font, "par " + state.killer(), width - 16);
            graphics.drawString(font, by, cx - font.width(by) / 2, at.killerY(), Palette.GOLD_TEXT, true);
        }
        final long left = leftMs();
        if (left > 0)
        {
            drawScaled(graphics, String.valueOf((int) Math.ceil(left / 1000.0)), cx, at.numberY(), 3, Palette.WHITE);
        }

        renderMap(graphics, at, mouseX, mouseY);

        final int buttonX = (width - buttonWidth()) / 2;
        final boolean overKit = Ui.inside(mouseX, mouseY, buttonX, at.buttonY(), buttonWidth(), Ui.BUTTON_H);
        Ui.button(graphics, font, buttonX, at.buttonY(), buttonWidth(), Ui.BUTTON_H, kitLabel(), Ui.ButtonStyle.SECONDARY, left > 0, overKit);

        final int barW = Math.min(at.mapSize(), width - 32);
        final float progress = 1f - (float) left / totalMs;
        Ui.progressBar(graphics, cx - barW / 2, at.barY(), barW, BAR_H, progress, 0xFFE0B040, 0xFF2A0E0E);

        final int hovered = markerAt(at, mouseX, mouseY);
        if (hovered >= 0)
        {
            graphics.renderTooltip(font, Component.literal(hovered == chosen ? "Tu réapparais ici" : "Réapparaître ici"), mouseX, mouseY);
        }
        else if (overKit && left > 0)
        {
            graphics.renderTooltip(font, Component.translatable("interregne.arena.kits.session"), mouseX, mouseY);
        }
    }

    private void renderMap(final GuiGraphics graphics, final Layout at, final int mouseX, final int mouseY)
    {
        final int x = at.mapX();
        final int y = at.mapY();
        final int size = at.mapSize();
        graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF2A1A0E);
        graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFFB08A3A);
        graphics.fill(x, y, x + size, y + size, 0xFF120C08);
        if (map != null && map.getPixels() != null)
        {
            graphics.blit(MAP, x, y, size, size, 0, 0, map.getPixels().getWidth(), map.getPixels().getHeight(), map.getPixels().getWidth(),
              map.getPixels().getHeight());
        }

        // The place of death: a red cross
        final int dx = Mth.clamp(mapX(at, state.death().x), x + 2, x + size - 3);
        final int dy = Mth.clamp(mapY(at, state.death().z), y + 2, y + size - 3);
        for (int i = -2; i <= 2; i++)
        {
            graphics.fill(dx + i, dy + i, dx + i + 1, dy + i + 1, 0xFFFF3030);
            graphics.fill(dx + i, dy - i, dx + i + 1, dy - i + 1, 0xFFFF3030);
        }

        final float pulse = 0.5f + 0.5f * Mth.sin(Util.getMillis() / 160f);
        for (int i = 0; i < state.spawns().size(); i++)
        {
            final int[] box = marker(at, i);
            final boolean hover = Ui.inside(mouseX, mouseY, box[0], box[1], MARKER, MARKER);
            if (i == chosen)
            {
                final int glow = (int) (0x60 + 0x60 * pulse) << 24 | 0xFFE08A;
                graphics.fill(box[0] - 2, box[1] - 2, box[0] + MARKER + 2, box[1] + MARKER + 2, glow);
                Ui.plate(graphics, box[0], box[1], box[0] + MARKER, box[1] + MARKER, 0xFFE8B83A, Palette.WHITE, 0xFFFFE3A3);
            }
            else
            {
                Ui.plate(graphics, box[0], box[1], box[0] + MARKER, box[1] + MARKER, hover ? 0xFF6A4628 : 0xFF3A2414, 0xFFE8B83A,
                  hover ? 0xFF8A6238 : 0xFF5C3A21);
            }
            // A small downward arrow: "you land here"
            final int ax = box[0] + MARKER / 2;
            final int ay = box[1] + 3;
            final int ink = i == chosen ? 0xFF4A2A10 : 0xFFFFE3A3;
            graphics.fill(ax - 2, ay, ax + 3, ay + 1, ink);
            graphics.fill(ax - 1, ay + 1, ax + 2, ay + 2, ink);
            graphics.fill(ax, ay + 2, ax + 1, ay + 3, ink);
            graphics.fill(ax - 2, ay + 4, ax + 3, ay + 5, ink);
        }
    }

    /** Top-left corner of a spawn's marker, kept inside the map. */
    private int[] marker(final Layout at, final int spawn)
    {
        final BlockPos pos = state.spawns().get(spawn);
        final int x = Mth.clamp(mapX(at, pos.getX() + 0.5) - MARKER / 2, at.mapX(), at.mapX() + at.mapSize() - MARKER);
        final int y = Mth.clamp(mapY(at, pos.getZ() + 0.5) - MARKER / 2, at.mapY(), at.mapY() + at.mapSize() - MARKER);
        return new int[] {x, y};
    }

    private int markerAt(final Layout at, final double mouseX, final double mouseY)
    {
        for (int i = 0; i < state.spawns().size(); i++)
        {
            final int[] box = marker(at, i);
            if (Ui.inside(mouseX, mouseY, box[0] - 1, box[1] - 1, MARKER + 2, MARKER + 2))
            {
                return i;
            }
        }
        return -1;
    }

    private void drawScaled(final GuiGraphics graphics, final String text, final int cx, final int y, final int scale, final int color)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(font, text, -font.width(text) / 2, 0, color, true);
        graphics.pose().popPose();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Input

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            final Layout at = layout();
            if (leftMs() > 0 && Ui.inside(mouseX, mouseY, (width - buttonWidth()) / 2, at.buttonY(), buttonWidth(), Ui.BUTTON_H))
            {
                openKits();
                return true;
            }
            final int spawn = markerAt(at, mouseX, mouseY);
            if (spawn >= 0)
            {
                if (spawn != chosen)
                {
                    chosen = spawn;
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f));
                    if (!demo)
                    {
                        ClientArena.chose(spawn);
                        PacketDistributor.sendToServer(new ArenaSpawnChoicePayload(spawn));
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * The kit menu, with the content the server sent at this death; the countdown goes on there and the respawn closes
     * it. Escape comes back here.
     */
    private void openKits()
    {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        if (demo)
        {
            ArenaKitScreen.openDemo(fr.kodistan.interregne.network.ArenaKitsPayload.Context.RESPAWN, false, this);
        }
        else
        {
            fr.kodistan.interregne.client.arena.parts.KitClientParts.openFromRespawn(this);
        }
    }

    @Override
    public void removed()
    {
        if (map != null)
        {
            minecraft.getTextureManager().release(MAP);
            map = null;
        }
        if (demo)
        {
            ArenaDeathCamera.stop();
        }
        super.removed();
    }

    /** Never left open on a living player, whatever brought it back (a menu that returned to it, a late packet). */
    @Override
    public void tick()
    {
        super.tick();
        if (!demo && !ClientArena.isDead())
        {
            minecraft.setScreen(null);
        }
    }

    /** Escape: the pause menu, so that nobody is ever locked in. The countdown goes on, the screen comes back after it. */
    @Override
    public void onClose()
    {
        if (demo || !ClientArena.isDead())
        {
            super.onClose();
            return;
        }
        minecraft.setScreen(new PauseScreen(true));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
