package fr.kodistan.interregne.client.hut.recolte;

import fr.kodistan.interregne.region.Crate;

import java.util.EnumMap;
import java.util.Map;

/**
 * The crate's look and what falls into it, per type of crate: the mock-up's {@code SKINS}, colours as they are.
 */
public final class RecolteSkins
{
    /**
     * The resource that falls, and heaps up, for a type of crate.
     */
    public enum Kind
    {
        LOG, BRICK, WHEAT, STONE, ORE
    }

    /**
     * A crate skin: its planks (face, frame, grooves), band, stamp, the resource, the heap's two tones and the sparks.
     * {@code rope}: two ropes instead of a band (wheat); {@code corners}: iron corners instead of a band (ore).
     */
    public record Skin(String name, int[] wood, int band, int stamp, Kind item, int[] heap, int spark, boolean rope, boolean corners)
    {
    }

    private static final Map<Crate, Skin> SKINS = new EnumMap<>(Crate.class);

    static
    {
        SKINS.put(Crate.BOIS, new Skin(Crate.BOIS.displayName(), new int[] {0xFFB8945A, 0xFF9C7A45, 0xFF6E5530}, 0xFF4F7A34, 0xFF4F7A34, Kind.LOG,
          new int[] {0xFF4A321C, 0xFF6B4A2B}, 0xFFE8C890, false, false));
        SKINS.put(Crate.BRIQUE, new Skin(Crate.BRIQUE.displayName(), new int[] {0xFFC0703A, 0xFFA35B2C, 0xFF6E3A1C}, 0xFF7A3B2A, 0xFFC9442E, Kind.BRICK,
          new int[] {0xFF5E2418, 0xFF8A3424}, 0xFFFF9A70, false, false));
        SKINS.put(Crate.BLE, new Skin(Crate.BLE.displayName(), new int[] {0xFFD8C99A, 0xFFC1B07C, 0xFF8A7A50}, 0xFFB08A3A, 0xFFD9A520, Kind.WHEAT,
          new int[] {0xFFA07A22, 0xFFC99A30}, 0xFFFFF0A0, true, false));
        SKINS.put(Crate.PIERRE, new Skin(Crate.PIERRE.displayName(), new int[] {0xFF6E5638, 0xFF5A4630, 0xFF3A2C1E}, 0xFF8A8A8A, 0xFF8A96A0, Kind.STONE,
          new int[] {0xFF4A4A4A, 0xFF6A6A6A}, 0xFFE8E8FF, false, false));
        SKINS.put(Crate.MINERAI, new Skin(Crate.MINERAI.displayName(), new int[] {0xFF4A3826, 0xFF3C2D1F, 0xFF261B12}, 0xFFB0B4BA, 0xFF3FA7C9, Kind.ORE,
          new int[] {0xFF3A3A3A, 0xFF555555}, 0xFF7FE0FF, false, true));
    }

    private RecolteSkins()
    {
    }

    /**
     * The skin of a type of crate; wood when the type is unknown (a colony outside any region).
     */
    public static Skin of(final Crate crate)
    {
        return SKINS.getOrDefault(crate, SKINS.get(Crate.BOIS));
    }

    /**
     * Every skin, so the HUD can lay out the crate's name the same way whatever the crate.
     */
    public static Iterable<Skin> all()
    {
        return SKINS.values();
    }
}
