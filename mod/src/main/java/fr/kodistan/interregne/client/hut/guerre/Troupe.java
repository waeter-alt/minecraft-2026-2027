package fr.kodistan.interregne.client.hut.guerre;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A legionnaire or an archer drawn in a war window: an entity of the client alone, never added to the world. */
final class Troupe
{
    /** Facing the player, turned to the right of the screen, walking to the right of it. */
    static final float FACE = 180;
    static final float TROIS_QUARTS = 155;
    static final float PROFIL = 105;

    private final LivingEntity entite;
    private final boolean marche;

    private Troupe(final LivingEntity entite, final boolean marche)
    {
        this.entite = entite;
        this.marche = marche;
    }

    @Nullable
    static Troupe de(final boolean archere, final int niveau, final boolean marche)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final AssaultTroop troupe = minecraft.level == null ? null : (archere ? WarEntities.ARCHER.get() : WarEntities.LEGIONNAIRE.get()).create(minecraft.level);
        if (troupe == null)
        {
            return null;
        }
        troupe.setTroopLevel(Math.max(1, niveau));
        return new Troupe(troupe, marche);
    }

    /** The level this town's soldiers of a kind leave at: their school's. */
    static int niveau(final IColonyView ville, final boolean archere)
    {
        final String ecole = archere ? "archery" : "combatacademy";
        int niveau = 1;
        for (final IBuildingView batiment : ville.getBuildings())
        {
            if (ecole.equals(batiment.getBuildingType().getRegistryName().getPath()))
            {
                niveau = Math.max(niveau, batiment.getBuildingLevel());
            }
        }
        return niveau;
    }

    void tick()
    {
        entite.tickCount++;
        entite.walkAnimation.update(marche ? 0.8F : 0F, 0.4F);
    }

    /** Standing at {@code pied}, about {@code hauteur} high. */
    void dessiner(final GuiGraphics graphics, final float cx, final float pied, final int hauteur, final float cap)
    {
        entite.yBodyRot = cap;
        entite.yBodyRotO = cap;
        entite.setYRot(cap);
        entite.yRotO = cap;
        entite.yHeadRot = cap;
        entite.yHeadRotO = cap;
        InventoryScreen.renderEntityInInventory(graphics, cx, pied, hauteur / Math.max(0.5F, entite.getBbHeight()), new Vector3f(), new Quaternionf().rotateZ((float) Math.PI),
          null, entite);
    }
}
