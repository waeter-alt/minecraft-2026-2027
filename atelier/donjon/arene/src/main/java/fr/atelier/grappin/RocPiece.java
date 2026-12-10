// [claude-build] Une piece de collision du Roc des Souffles : la tete, un segment d'aile ou la queue (indices de RocLogique). Elle suit le
// Roc (Roc.placerPieces), change de taille quand il replie ses ailes, et ne sert qu'a recevoir des coups, transmis au Roc en entier.
package fr.atelier.grappin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

public class RocPiece extends PartEntity<Roc> {
    private final int indice;
    private EntityDimensions taille;                  // null jusqu'au premier placement : la boite du Roc

    public RocPiece(Roc roc, int indice) {
        super(roc);
        this.indice = indice;
        this.noPhysics = true;
    }

    public int indice() {
        return indice;
    }

    void setTaille(float largeur, float hauteur) {
        if (taille == null || taille.width() != largeur || taille.height() != hauteur) {
            taille = EntityDimensions.scalable(largeur, hauteur);
            this.refreshDimensions();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float montant) {
        return !this.isInvulnerableTo(source) && getParent().hurt(source, montant);
    }

    @Override
    public boolean is(Entity autre) {
        return this == autre || getParent() == autre;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return taille == null ? super.getDimensions(pose) : taille;
    }
}
