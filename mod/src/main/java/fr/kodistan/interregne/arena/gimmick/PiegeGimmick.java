package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Piège (type {@code piege}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class PiegeGimmick implements ArenaGimmick
{
    public static final PiegeGimmick INSTANCE = new PiegeGimmick();

    private PiegeGimmick()
    {
    }
}
