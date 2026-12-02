package fr.kodistan.interregne.cite.build;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Colours for the kit's blocks in the pictures: they have no map colour of their own, so without this they vanish
 * from every view (a roof of kit tiles would be invisible).
 */
final class CiteKitColors
{
    private CiteKitColors()
    {
    }

    /**
     * The picture colour of a kit block, or -1 for any other block.
     */
    static int of(final BlockState state)
    {
        final var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!key.getNamespace().equals("interregne"))
        {
            return -1;
        }
        final String n = key.getPath();
        if (n.startsWith("tuile_rouge"))
        {
            return 0xB0452F;
        }
        if (n.startsWith("tuile_ardoise"))
        {
            return 0x4A4F5A;
        }
        if (n.startsWith("tuile_violette"))
        {
            return 0x7A4AA8;
        }
        if (n.startsWith("tuile_brune"))
        {
            return 0x6B4A32;
        }
        if (n.startsWith("crepi") || n.startsWith("colombage"))
        {
            return 0xE6DBBD;
        }
        if (n.startsWith("soubassement"))
        {
            return 0x77806A;
        }
        if (n.startsWith("pave") || n.startsWith("dalle") || n.startsWith("borne") || n.startsWith("merlon"))
        {
            return 0x8D8A82;
        }
        if (n.startsWith("devanture_"))
        {
            // The big shop-front signs, each in the main colour of its model, so they stand out in the pictures
            return switch (n.substring("devanture_".length()))
            {
                case "apothicaire" -> 0x38C060;
                case "forgeron" -> 0x3C4048;
                case "armurier" -> 0xB02830;
                case "joaillier" -> 0x2C6AD8;
                case "enchanteur" -> 0x2C4C9C;
                case "mage" -> 0x4A2C8C;
                case "ecuries" -> 0x9C5A2C;
                case "taverne" -> 0xE8A028;
                case "bazar" -> 0xC8A468;
                case "banque", "hotel_des_ventes" -> 0xE8B83C;
                case "casino" -> 0xF4EFE0;
                default -> 0x7A4C28;
            };
        }
        if (n.startsWith("lanterne") || n.startsWith("girouette") || n.startsWith("enseigne"))
        {
            return 0xE0B040;
        }
        if (n.startsWith("jardiniere"))
        {
            return 0x4E9A3C;
        }
        if (n.startsWith("fontaine"))
        {
            return 0x8DB0D0;
        }
        if (n.endsWith("rouge") && n.startsWith("auvent") || n.startsWith("banniere"))
        {
            return 0xB83A3A;
        }
        if (n.startsWith("auvent_raye_bleu"))
        {
            return 0x3B5BAF;
        }
        if (n.startsWith("auvent_raye_vert"))
        {
            return 0x3E8A4E;
        }
        if (n.startsWith("gemme") || n.startsWith("livre"))
        {
            return 0x9A50D0;
        }
        return 0x9A7040;
    }
}
