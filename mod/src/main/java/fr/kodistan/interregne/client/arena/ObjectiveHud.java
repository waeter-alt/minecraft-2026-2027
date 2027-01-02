package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The objectives of the last state received, with their details (countdowns, carrier, circle), read by the match screen
 * ({@code client.arena.match}) and by the circles on the ground ({@link ZoneRenderer}).
 */
public final class ObjectiveHud
{
    static final double SCREEN_SIZE = 1.95;
    /** A hill's height when its details have none: the server checks from 1 under its centre to its height. */
    private static final double HILL_HEIGHT = 4;

    private ObjectiveHud()
    {
    }

    /** The size of the arena HUD: the one it has at GUI scale 2, kept on screen above it. */
    public static float scale()
    {
        final double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        return guiScale > 2 ? (float) (SCREEN_SIZE / guiScale) : 1F;
    }

    /**
     * One objective row as drawn: what the payload says, plus its details (countdowns, carrier).
     *
     * @param menace the event running, or about to, makes its place deadly
     */
    public record Row(ArenaGimmickPayload.Objective objective, int opensIn, int holdLeft, UUID carrier, double radius, double height, boolean menace)
    {
        public boolean waiting()
        {
            return opensIn > 0;
        }
    }

    public static List<Row> rows(final ArenaGimmickPayload state)
    {
        final Map<Integer, CompoundTag> details = new HashMap<>();
        if (state.extra().contains(ArenaObjectives.EXTRA_LIST, Tag.TAG_LIST))
        {
            final ListTag list = state.extra().getList(ArenaObjectives.EXTRA_LIST, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
            {
                final CompoundTag tag = list.getCompound(i);
                details.put(tag.getInt("i"), tag);
            }
        }
        final java.util.ArrayList<Row> rows = new java.util.ArrayList<>();
        for (int i = 0; i < state.objectives().size(); i++)
        {
            final CompoundTag detail = details.getOrDefault(i, new CompoundTag());
            rows.add(new Row(state.objectives().get(i), detail.contains("attente") ? GimmickHudLayer.ticksLeft(detail.getInt("attente")) : 0,
              detail.contains("reste") ? GimmickHudLayer.ticksLeft(detail.getInt("reste")) : 0,
              detail.hasUUID("porteur") ? detail.getUUID("porteur") : ArenaEventPayload.NOBODY, detail.contains("rayon") ? detail.getFloat("rayon") : -1,
              detail.contains("hauteur") ? detail.getFloat("hauteur") : HILL_HEIGHT, detail.getBoolean(ArenaObjectives.MENACE)));
        }
        return rows;
    }

    public static boolean mine(final Row row)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getUUID().equals(row.carrier());
    }

    /** One's own side holds it: oneself by name (no colony), or one's colony. */
    public static boolean ownSide(final ArenaGimmickPayload.Objective objective)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || objective.holderName().isEmpty())
        {
            return false;
        }
        if (objective.holderName().equals(mc.player.getGameProfile().getName()))
        {
            return true;
        }
        return objective.holderColony() >= 0 && Announcer.ownSide(ArenaEventPayload.NOBODY, objective.holderColony());
    }
}
