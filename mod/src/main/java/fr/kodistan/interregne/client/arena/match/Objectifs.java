package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.arena.match.MatchKeys;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.client.arena.ObjectiveHud;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The objectives, the next event and the crates, as this player sees them in the last state received. */
public final class Objectifs
{
    /**
     * One objective.
     *
     * @param rang   what the server said of it, its circle included
     * @param dedans this player stands in its circle
     * @param ticks  before it opens, closes, or its carrier has held it long enough; 0 without any of these
     */
    public record Vu(ObjectiveHud.Row rang, EtatObjectif etat, boolean dedans, int ticks)
    {
        public ArenaGimmickPayload.Objective objectif()
        {
            return rang.objective();
        }
    }

    /** What the clock shows: the next event, its notice, or the one running. */
    record Evenement(String id, int phase, int ticks)
    {
    }

    /** @param ticks before it lands, 0 once it is there */
    record Coffre(double x, double y, double z, int ticks)
    {
    }

    private Objectifs()
    {
    }

    static int secondes(final int ticks)
    {
        return Mth.positiveCeilDiv(Math.max(0, ticks), 20);
    }

    public static List<Vu> lire(final ArenaGimmickPayload state)
    {
        final Minecraft mc = Minecraft.getInstance();
        final List<Vu> vus = new ArrayList<>();
        final CompoundTag dedans = state.extra().getCompound(MatchKeys.DEDANS);
        for (final ObjectiveHud.Row row : ObjectiveHud.rows(state))
        {
            final ArenaGimmickPayload.Objective objectif = row.objective();
            final boolean dans = mc.player != null && !ClientArena.isDead() && !mc.player.isSpectator() && row.radius() > 0 && !row.waiting()
              && ArenaObjectives.ZONE.equals(objectif.type())
              && InfluenceGauge.inHill(objectif.pos(), row.radius(), row.height(), mc.player.position());
            final boolean su = dedans.contains(objectif.id(), Tag.TAG_COMPOUND) && compte(state, objectif, mc);
            final CompoundTag compte = dedans.getCompound(objectif.id());
            final EtatObjectif etat = EtatObjectif.de(new EtatObjectif.Situation(objectif.type(), row.waiting(), objectif.contested(),
              !objectif.holderName().isEmpty(), ObjectiveHud.ownSide(objectif), dans, su ? compte.getInt(MatchKeys.CAMPS) : -1,
              compte.getBoolean(MatchKeys.MOI), ObjectiveHud.mine(row), row.menace()));
            vus.add(new Vu(row, etat, dans, row.waiting() ? row.opensIn() : row.holdLeft()));
        }
        return vus;
    }

    /** Two places share one id, and one count: it is of the place this player stands in, else of the nearest. */
    private static boolean compte(final ArenaGimmickPayload state, final ArenaGimmickPayload.Objective objectif, final Minecraft mc)
    {
        for (final ArenaGimmickPayload.Objective autre : state.objectives())
        {
            if (autre != objectif && autre.id().equals(objectif.id()) && mc.player != null
              && mc.player.distanceToSqr(autre.pos()) < mc.player.distanceToSqr(objectif.pos()))
            {
                return false;
            }
        }
        return true;
    }

    /** What is left before a game time the server gave. */
    private static int avant(final long heure)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Mth.clamp(heure - mc.level.getGameTime(), 0, Integer.MAX_VALUE);
    }

    @Nullable
    static Evenement evenement(final ArenaGimmickPayload state)
    {
        if (state.eventRunning())
        {
            return new Evenement(state.event(), state.phase(), GimmickHudLayer.ticksLeft(state.ticksLeft()));
        }
        final CompoundTag prochain = state.extra().getCompound(MatchKeys.PROCHAIN);
        return prochain.isEmpty() ? null
          : new Evenement(prochain.getString(MatchKeys.ID), ArenaGimmickPayload.REST, avant(prochain.getLong(MatchKeys.A)));
    }

    /** What is left before the blackout that brings the Flame, 0 when the server has not said. */
    static int avantPanne(@Nullable final Evenement evenement)
    {
        return evenement != null && "panne".equals(evenement.id()) && evenement.phase() != ArenaGimmickPayload.ACTIVE ? evenement.ticks() : 0;
    }

    static List<Coffre> coffres(final ArenaGimmickPayload state)
    {
        final List<Coffre> coffres = new ArrayList<>();
        final ListTag liste = state.extra().getList(MatchKeys.COFFRES, Tag.TAG_COMPOUND);
        for (int i = 0; i < liste.size(); i++)
        {
            final CompoundTag tag = liste.getCompound(i);
            if (!MatchKeys.OUVERT.equals(tag.getString(MatchKeys.ETAT)))
            {
                coffres.add(new Coffre(tag.getInt(MatchKeys.X) + 0.5, tag.getInt(MatchKeys.Y), tag.getInt(MatchKeys.Z) + 0.5,
                  MatchKeys.ANNONCE.equals(tag.getString(MatchKeys.ETAT)) ? avant(tag.getLong(MatchKeys.A)) : 0));
            }
        }
        return coffres;
    }
}
