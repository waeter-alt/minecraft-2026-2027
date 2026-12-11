package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The best shooters' board, written on the parchment of the {@code tableau_scores} blocks: the city's "pnj" layer puts a
 * text display in the board (marker named "tableau"), and this class lays it flat on the board's face and writes the
 * ranking in it, when the display loads and again after every game.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArcheryBoard
{
    /** The marker's name in the stand (see StandDeTir). */
    public static final String MARKER = "tableau";

    private static final int INK = 0x4A2A10;
    private static final int GOLD = 0x8A5A00;

    private static final String BOARD_BLOCK = "interregne:tableau_scores";
    /** The parchment's face, from the back of a tableau_scores block (its model's front plate stops at 2.6/16). */
    private static final double FACE = 2.8 / 16;
    /** The parchment's height in the board: from 0.1 over its lowest block to 0.78 into its highest (under the plaque). */
    private static final double PARCHMENT_LOW = 0.1;
    private static final double PARCHMENT_HIGH = 0.78;
    /** A line of text is 10 pixels high, at 1/40 of a block; a line of the board is about 140 pixels wide. */
    private static final double LINE = 10 * 0.025;
    private static final double TEXT_WIDTH = 140 * 0.025;

    private static final List<WeakReference<Display.TextDisplay>> BOARDS = new ArrayList<>();

    private ArcheryBoard()
    {
    }

    /**
     * The text of the board for this ranking.
     */
    public static Component text(final List<ArcheryScores.Entry> top)
    {
        final MutableComponent text = Component.literal("Meilleurs tireurs\n").withStyle(Style.EMPTY.withColor(GOLD).withBold(true));
        for (int i = 0; i < ArcheryScores.BOARD; i++)
        {
            final String name = i < top.size() ? top.get(i).name() : "-";
            final String score = i < top.size() ? Integer.toString(top.get(i).score()) : "";
            final String shown = name.length() > 14 ? name.substring(0, 14) : name;
            text.append(Component.literal(String.format("%2d. %-14s %4s\n", i + 1, shown, score)).withStyle(Style.EMPTY.withColor(INK)));
        }
        return text;
    }

    @SubscribeEvent
    public static void onJoin(final EntityJoinLevelEvent event)
    {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Display.TextDisplay display) || !isBoard(display))
        {
            return;
        }
        final MinecraftServer server = event.getLevel().getServer();
        if (server == null)
        {
            return;
        }
        BOARDS.add(new WeakReference<>(display));
        write(display, server);
    }

    private static boolean isBoard(final Entity entity)
    {
        return entity.getPersistentData().getString(CiteSpawns.TAG).endsWith("/" + MARKER);
    }

    /**
     * Rewrites every loaded board.
     */
    public static void refresh(final MinecraftServer server)
    {
        BOARDS.removeIf(ref -> {
            final Display.TextDisplay display = ref.get();
            if (display == null || display.isRemoved())
            {
                return true;
            }
            write(display, server);
            return false;
        });
    }

    private static void write(final Display.TextDisplay display, final MinecraftServer server)
    {
        final CompoundTag tag = new CompoundTag();
        display.saveWithoutId(tag);
        tag.putString("text", Component.Serializer.toJson(text(ArcheryScores.get(server).top(ArcheryScores.BOARD)), server.registryAccess()));
        tag.putInt("background", 0);
        tag.putBoolean("shadow", false);
        tag.putInt("line_width", 400);
        tag.putString("alignment", "left");
        tag.putFloat("width", 4);
        tag.putFloat("height", 4);
        tag.putString("billboard", "fixed");
        final Placement at = place(display);
        if (at != null)
        {
            final CompoundTag transformation = new CompoundTag();
            transformation.put("left_rotation", floats(0, 0, 0, 1));
            transformation.put("right_rotation", floats(0, 0, 0, 1));
            transformation.put("translation", floats(0, 0, 0));
            transformation.put("scale", floats(at.scale(), at.scale(), at.scale()));
            tag.put("transformation", transformation);
        }
        display.load(tag);
        if (at != null)
        {
            display.moveTo(at.x(), at.y(), at.z(), at.facing().toYRot(), 0);
        }
    }

    /** Where the text goes on the board: bottom centre of the text, the way it faces, its scale. */
    record Placement(double x, double y, double z, Direction facing, float scale)
    {
    }

    /**
     * Lays the text flat on the parchment of the tableau_scores blocks the display stands in or next to: facing the way
     * the board faces, against its front plate, centred across the board and in the parchment's height, scaled to fit.
     * The display's own rotation is ignored (the "pnj" layer puts animals facing south), so the stand may turn any way.
     * Null without a board around (the display is left where it is).
     */
    static Placement place(final Display.TextDisplay display)
    {
        final Level level = display.level();
        final BlockPos near = display.blockPosition();
        BlockPos found = null;
        for (final BlockPos p : BlockPos.betweenClosed(near.offset(-1, -1, -1), near.offset(1, 1, 1)))
        {
            if (isBoardBlock(stateAt(level, p)) && (found == null || p.distSqr(near) < found.distSqr(near)))
            {
                found = p.immutable();
            }
        }
        if (found == null)
        {
            return null;
        }
        final Direction facing = level.getBlockState(found).getValue(BlockStateProperties.HORIZONTAL_FACING);
        final Direction side = facing.getClockWise();
        int left = 0;
        int right = 0;
        while (left < 8 && sameBoard(level, found.relative(side, -(left + 1)), facing))
        {
            left++;
        }
        while (right < 8 && sameBoard(level, found.relative(side, right + 1), facing))
        {
            right++;
        }
        int low = 0;
        int high = 0;
        while (low < 8 && sameBoard(level, found.below(low + 1), facing))
        {
            low++;
        }
        while (high < 8 && sameBoard(level, found.above(high + 1), facing))
        {
            high++;
        }
        final int width = left + right + 1;
        final double bottom = found.getY() - low + PARCHMENT_LOW;
        final double top = found.getY() + high + PARCHMENT_HIGH;
        final double lines = 1 + ArcheryScores.BOARD;
        final float scale = (float) Math.min((top - bottom) * 0.92 / (lines * LINE), width * 0.92 / TEXT_WIDTH);
        final double height = lines * LINE * scale;
        final double across = (right - left) / 2.0;
        final double back = 0.5 - FACE;
        final double x = found.getX() + 0.5 + side.getStepX() * across - facing.getStepX() * back;
        final double z = found.getZ() + 0.5 + side.getStepZ() * across - facing.getStepZ() * back;
        return new Placement(x, (bottom + top - height) / 2, z, facing, scale);
    }

    private static boolean sameBoard(final Level level, final BlockPos pos, final Direction facing)
    {
        final BlockState state = stateAt(level, pos);
        return isBoardBlock(state) && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing;
    }

    /** Air in a chunk that is not loaded: a display joins while its chunk loads, never force a neighbour's load then. */
    private static BlockState stateAt(final Level level, final BlockPos pos)
    {
        return level.hasChunkAt(pos) ? level.getBlockState(pos) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    private static boolean isBoardBlock(final BlockState state)
    {
        return BOARD_BLOCK.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())
            && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING);
    }

    private static ListTag floats(final float... values)
    {
        final ListTag list = new ListTag();
        for (final float v : values)
        {
            list.add(FloatTag.valueOf(v));
        }
        return list;
    }

    /**
     * The loaded boards, for the tests.
     */
    public static List<Display.TextDisplay> loaded(final ServerLevel level)
    {
        final List<Display.TextDisplay> out = new ArrayList<>();
        for (final WeakReference<Display.TextDisplay> ref : BOARDS)
        {
            final Display.TextDisplay d = ref.get();
            if (d != null && !d.isRemoved() && d.level() == level)
            {
                out.add(d);
            }
        }
        return out;
    }
}
