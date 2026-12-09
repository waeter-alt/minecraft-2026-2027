package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Jungle suspendue (type {@code jungle}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class JungleGimmick implements ArenaGimmick
{
    public static final JungleGimmick INSTANCE = new JungleGimmick();

    private JungleGimmick()
    {
    }
}
