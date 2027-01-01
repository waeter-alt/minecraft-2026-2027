package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.entity.mobs.RaiderMobUtils;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.tutorial.Rivale;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** How strong a soldier is: the only place that arms a troop of an assault. */
public final class Force
{
    /**
     * Health of the tutorial rival's guards, who wear no armour: at 24, against troops as sturdy as a garrison's, they fell
     * in fifteen seconds.
     */
    public static final double VIE_DEFENSEUR_RIVALE = 40;
    public static final double ARMURE_DEFENSEUR_RIVALE = 0;

    private Force()
    {
    }

    /**
     * Arms a troop sent against {@code defenseure}: MineColonies' raider stats and, storming the tutorial's rival, the health
     * and the armour of a garrison soldier of its level. MineColonies gives its raiders 10 of health in normal and 5 in easy,
     * where every blow of a guard killed: nine troops dead for no guard (2026-12-29).
     */
    public static void equiper(final AssaultTroop troupe, final IColony defenseure)
    {
        RaiderMobUtils.setMobAttributes(troupe, defenseure);
        if (troupe.level().getServer() == null || !Rivale.estRivale(troupe.level().getServer(), defenseure.getID()))
        {
            return;
        }
        final int arme = troupe instanceof EntArcher ? Garrison.ARCHERE : Garrison.LEGIONNAIRE;
        troupe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Garrison.health(arme, troupe.getTroopLevel()));
        troupe.getAttribute(Attributes.ARMOR).setBaseValue(Garrison.armor(arme, troupe.getTroopLevel()));
        troupe.setHealth(troupe.getMaxHealth());
    }
}
