package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Abysses (type {@code abysses}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class AbyssesGimmick implements ArenaGimmick
{
    public static final AbyssesGimmick INSTANCE = new AbyssesGimmick();

    private AbyssesGimmick()
    {
    }
}
