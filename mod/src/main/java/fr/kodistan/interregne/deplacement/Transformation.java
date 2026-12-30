package fr.kodistan.interregne.deplacement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * Où va chaque position quand un bâtiment est déplacé : tournée autour de l'ancre, puis translatée.
 *
 * <p>{@code appliquer} ne touche que ce qui est dans l'emprise de départ (l'étang du pêcheur, un point de patrouille ou un champ
 * restent où ils sont) ; {@code deplacer} calcule sans regarder l'emprise, pour qui a déjà décidé que la chose part.
 *
 * @param ancienneAncre position de la hutte avant
 * @param nouvelleAncre position de la hutte après
 * @param rotation      quart de tour ajouté au sens actuel du bâtiment
 * @param emprise       emprise de départ, bornes comprises
 */
public record Transformation(BlockPos ancienneAncre, BlockPos nouvelleAncre, Rotation rotation, BoundingBox emprise)
{
    private static final String ANCIENNE = "ancienne";
    private static final String NOUVELLE = "nouvelle";
    private static final String ROTATION = "rotation";
    private static final String EMPRISE = "emprise";

    public Transformation
    {
        ancienneAncre = ancienneAncre.immutable();
        nouvelleAncre = nouvelleAncre.immutable();
    }

    public boolean contient(final BlockPos pos)
    {
        return emprise.isInside(pos);
    }

    /**
     * Les quatre faces verticales sont comprises : un quart de tour échange la face « min » et la face « max » d'un bloc, une
     * borne ouverte ferait perdre l'aller-retour à ce qui est posé pile dessus.
     */
    public boolean contient(final Vec3 pos)
    {
        final int y = Mth.floor(pos.y);
        return pos.x >= emprise.minX() && pos.x <= emprise.maxX() + 1.0
          && pos.z >= emprise.minZ() && pos.z <= emprise.maxZ() + 1.0
          && y >= emprise.minY() && y <= emprise.maxY();
    }

    /** La position d'arrivée, ou la même si elle est hors de l'emprise. */
    public BlockPos appliquer(final BlockPos pos)
    {
        return contient(pos) ? deplacer(pos) : pos.immutable();
    }

    /** La position d'arrivée, ou la même si elle est hors de l'emprise. */
    public Vec3 appliquer(final Vec3 pos)
    {
        return contient(pos) ? deplacer(pos) : pos;
    }

    /** La position d'arrivée, dans l'emprise ou non. */
    public BlockPos deplacer(final BlockPos pos)
    {
        return pos.subtract(ancienneAncre).rotate(rotation).offset(nouvelleAncre);
    }

    /** La position d'arrivée, dans l'emprise ou non : on tourne autour du centre du bloc de l'ancre, comme les blocs. */
    public Vec3 deplacer(final Vec3 pos)
    {
        final double x = pos.x - (ancienneAncre.getX() + 0.5);
        final double z = pos.z - (ancienneAncre.getZ() + 0.5);
        final double tourneX = switch (rotation)
        {
            case NONE -> x;
            case CLOCKWISE_90 -> -z;
            case CLOCKWISE_180 -> -x;
            case COUNTERCLOCKWISE_90 -> z;
        };
        final double tourneZ = switch (rotation)
        {
            case NONE -> z;
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> -z;
            case COUNTERCLOCKWISE_90 -> -x;
        };
        return new Vec3(
          tourneX + (nouvelleAncre.getX() + 0.5),
          pos.y - ancienneAncre.getY() + nouvelleAncre.getY(),
          tourneZ + (nouvelleAncre.getZ() + 0.5));
    }

    /** La boîte d'arrivée, dans l'emprise ou non, coins remis dans l'ordre. */
    public BoundingBox deplacer(final BoundingBox boite)
    {
        return BoundingBox.fromCorners(
          deplacer(new BlockPos(boite.minX(), boite.minY(), boite.minZ())),
          deplacer(new BlockPos(boite.maxX(), boite.maxY(), boite.maxZ())));
    }

    public Direction tourner(final Direction direction)
    {
        return rotation.rotate(direction);
    }

    /** L'angle horizontal d'une entité ou d'un lit, en degrés, entre -180 et 180. */
    public float tourner(final float angle)
    {
        return Mth.wrapDegrees(angle + switch (rotation)
        {
            case NONE -> 0.0F;
            case CLOCKWISE_90 -> 90.0F;
            case CLOCKWISE_180 -> 180.0F;
            case COUNTERCLOCKWISE_90 -> -90.0F;
        });
    }

    public BoundingBox empriseArrivee()
    {
        return deplacer(emprise);
    }

    /**
     * Le chemin du retour : son emprise est celle d'arrivée. Il ramène tout ce que {@code appliquer} a déplacé. Une position
     * restée hors de l'emprise de départ, mais dans celle d'arrivée, serait déplacée à tort : l'appelant l'écarte.
     */
    public Transformation inverse()
    {
        final Rotation retour = switch (rotation)
        {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        };
        return new Transformation(nouvelleAncre, ancienneAncre, retour, empriseArrivee());
    }

    public CompoundTag ecrire()
    {
        final CompoundTag tag = new CompoundTag();
        tag.put(ANCIENNE, NbtUtils.writeBlockPos(ancienneAncre));
        tag.put(NOUVELLE, NbtUtils.writeBlockPos(nouvelleAncre));
        tag.putString(ROTATION, rotation.getSerializedName());
        tag.putIntArray(EMPRISE, new int[] {emprise.minX(), emprise.minY(), emprise.minZ(), emprise.maxX(), emprise.maxY(), emprise.maxZ()});
        return tag;
    }

    /**
     * @throws IllegalArgumentException si la donnée est incomplète : une transformation devinée enverrait un joueur ou un lit au
     *                                  mauvais endroit
     */
    public static Transformation lire(final CompoundTag tag)
    {
        final int[] e = tag.getIntArray(EMPRISE);
        if (e.length != 6 || !tag.contains(ROTATION, Tag.TAG_STRING))
        {
            throw new IllegalArgumentException("Transformation illisible : " + tag);
        }
        return new Transformation(lirePosition(tag, ANCIENNE), lirePosition(tag, NOUVELLE), lireRotation(tag),
          new BoundingBox(e[0], e[1], e[2], e[3], e[4], e[5]));
    }

    private static BlockPos lirePosition(final CompoundTag tag, final String cle)
    {
        return NbtUtils.readBlockPos(tag, cle).orElseThrow(() -> new IllegalArgumentException("Transformation illisible : " + tag));
    }

    private static Rotation lireRotation(final CompoundTag tag)
    {
        final String nom = tag.getString(ROTATION);
        for (final Rotation r : Rotation.values())
        {
            if (r.getSerializedName().equals(nom))
            {
                return r;
            }
        }
        throw new IllegalArgumentException("Transformation illisible : " + tag);
    }
}
