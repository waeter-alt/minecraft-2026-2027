package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Les Portes (type {@code portes}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class PortesGimmick implements ArenaGimmick
{
    public static final PortesGimmick INSTANCE = new PortesGimmick();

    private PortesGimmick()
    {
    }
}
