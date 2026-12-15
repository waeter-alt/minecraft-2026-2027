package fr.kodistan.interregne.rarete;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

/**
 * Les cinq raretés, dans l'ordre croissant (l'ordinal sert à comparer). Couleurs de la spécification des boutiques §4 :
 * cadre de la case (aucun pour le commun), nom sur parchemin (écrans des boutiques), nom dans l'infobulle (fond sombre).
 */
public enum Rarete implements StringRepresentable {
    COMMUN("commun", "Commun", -1, 0x4A2A10, 0xFFFFFF),
    PEU_COMMUN("peu_commun", "Peu commun", 0x3FBF3F, 0x1F7A12, 0x55FF55),
    RARE("rare", "Rare", 0x3D8BFF, 0x1356B8, 0x5AA2FF),
    EPIQUE("epique", "Épique", 0xB35CFF, 0x7A2AB8, 0xC77DFF),
    LEGENDAIRE("legendaire", "Légendaire", 0xFFB31A, 0xA86F00, 0xFFAA00);

    public static final Codec<Rarete> CODEC = StringRepresentable.fromEnum(Rarete::values);

    private final String id;
    private final String libelle;
    private final int cadre;
    private final int nomParchemin;
    private final int nomInfobulle;

    Rarete(String id, String libelle, int cadre, int nomParchemin, int nomInfobulle) {
        this.id = id;
        this.libelle = libelle;
        this.cadre = cadre;
        this.nomParchemin = nomParchemin;
        this.nomInfobulle = nomInfobulle;
    }

    public String id() {
        return id;
    }

    public String libelle() {
        return libelle;
    }

    /** Couleur RGB du cadre de la case, ou -1 : pas de cadre (commun). */
    public int cadre() {
        return cadre;
    }

    public boolean aCadre() {
        return cadre >= 0;
    }

    /** Le légendaire scintille (cadre animé). */
    public boolean scintille() {
        return this == LEGENDAIRE;
    }

    public int nomParchemin() {
        return nomParchemin;
    }

    public int nomInfobulle() {
        return nomInfobulle;
    }

    public static Rarete max(Rarete a, Rarete b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    @Nullable
    public static Rarete parId(String id) {
        for (final Rarete r : values()) {
            if (r.id.equals(id)) return r;
        }
        return null;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
