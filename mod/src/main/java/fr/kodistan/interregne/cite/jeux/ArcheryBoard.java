package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The best shooters' board, written in the air in front of the {@code tableau_scores} blocks: the city's "pnj" layer puts a
 * text display there (marker named "tableau"), and this class writes the ranking in it, when the display loads and again
 * after every game.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArcheryBoard
{
    /** The marker's name in the stand (see StandDeTir). */
    public static final String MARKER = "tableau";

    private static final int INK = 0x4A2A10;
    private static final int GOLD = 0x8A5A00;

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
        display.load(tag);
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
