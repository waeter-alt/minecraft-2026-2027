package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Le Feu (type {@code feu}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class FeuGimmick implements ArenaGimmick
{
    public static final FeuGimmick INSTANCE = new FeuGimmick();

    private FeuGimmick()
    {
    }
}
