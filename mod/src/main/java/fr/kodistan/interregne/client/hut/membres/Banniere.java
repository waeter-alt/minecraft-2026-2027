package fr.kodistan.interregne.client.hut.membres;

import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/**
 * A town's banner as an item to draw (letter, celebration, notices), from what the invitation carries: the pattern
 * list MineColonies keeps (JSON or SNBT of {@link BannerPatternLayers}) on a white banner, else a plain banner in the
 * town's team colour, else a white one.
 */
final class Banniere
{
    private Banniere()
    {
    }

    static ItemStack de(final String motifs)
    {
        return de(motifs, 0);
    }

    static ItemStack de(final String motifs, final int couleur)
    {
        final ItemStack banner = new ItemStack(couleur == 0 ? Items.WHITE_BANNER : BannerBlock.byColor(teinte(couleur)).asItem());
        final BannerPatternLayers layers = lire(motifs);
        if (layers != null && !layers.layers().isEmpty())
        {
            final ItemStack blanche = new ItemStack(Items.WHITE_BANNER);
            blanche.set(DataComponents.BANNER_PATTERNS, layers);
            return blanche;
        }
        return banner;
    }

    private static BannerPatternLayers lire(final String motifs)
    {
        if (motifs == null || motifs.isBlank() || Minecraft.getInstance().level == null)
        {
            return null;
        }
        final String s = motifs.strip();
        try
        {
            final DynamicOps<com.google.gson.JsonElement> json = Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            return BannerPatternLayers.CODEC.parse(json, JsonParser.parseString(s)).result().orElse(null);
        }
        catch (final RuntimeException notJson)
        {
            try
            {
                final Tag tag = TagParser.parseTag("{v:" + s + "}").get("v");
                final DynamicOps<Tag> nbt = Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
                return BannerPatternLayers.CODEC.parse(nbt, tag).result().orElse(null);
            }
            catch (final Exception notNbt)
            {
                return null;
            }
        }
    }

    /** The dye closest to a team colour (ARGB). */
    static DyeColor teinte(final int argb)
    {
        DyeColor best = DyeColor.WHITE;
        long bestD = Long.MAX_VALUE;
        for (final DyeColor dye : DyeColor.values())
        {
            final int c = dye.getTextureDiffuseColor();
            final long dr = (c >> 16 & 255) - (argb >> 16 & 255);
            final long dg = (c >> 8 & 255) - (argb >> 8 & 255);
            final long db = (c & 255) - (argb & 255);
            final long d = dr * dr + dg * dg + db * db;
            if (d < bestD)
            {
                bestD = d;
                best = dye;
            }
        }
        return best;
    }
}
