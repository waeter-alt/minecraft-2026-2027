// [claude-build] Le jeune rodeur : la meute du Rodeur des Racines, qui arrive par vagues dans la salle du mini-boss (sous-sol 1 du Donjon
// Suspendu) avant que le chef n'apparaisse (demande de Luca, 2026-12-11). Meme bete et meme combat (morsure, grattage puis charge, sonne
// contre un mur), en deux fois plus petit, plus faible, et presque muet : ils arrivent par dizaines. Reglages : jeuneRodeur*.
package fr.atelier.grappin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

public class JeuneRodeur extends Rodeur {
    static final float ECHELLE = 0.5F;

    public JeuneRodeur(EntityType<? extends JeuneRodeur> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Reglages.JEUNE_RODEUR_VIE.get());       // apres le chef, qui pose les siens
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Reglages.JEUNE_RODEUR_MORSURE.get());
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(Reglages.JEUNE_RODEUR_VITESSE.get());
        this.setHealth(this.getMaxHealth());
    }

    public static AttributeSupplier.Builder attributs() {
        return Rodeur.attributs()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    float volumeCri() {
        return 0.5F;
    }

    @Override
    float hauteurCri() {
        return 1.9F;
    }

    @Override
    float degatsCharge() {
        return Reglages.JEUNE_RODEUR_MORSURE.get().floatValue();
    }
}
