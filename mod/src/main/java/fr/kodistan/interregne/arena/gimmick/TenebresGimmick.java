package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Ténèbres (type {@code tenebres}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class TenebresGimmick implements ArenaGimmick
{
    public static final TenebresGimmick INSTANCE = new TenebresGimmick();

    private TenebresGimmick()
    {
    }
}
