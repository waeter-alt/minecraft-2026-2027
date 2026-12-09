package fr.kodistan.interregne.arena.gimmick;

/**
 * The gimmick of Croissant de glace (type {@code glace}, mod/docs/arenes-gameplay.md, 4). Empty until the arena's task fills it:
 * an arena with this gimmick plays as it did before.
 */
public final class CroissantGimmick implements ArenaGimmick
{
    public static final CroissantGimmick INSTANCE = new CroissantGimmick();

    private CroissantGimmick()
    {
    }
}
