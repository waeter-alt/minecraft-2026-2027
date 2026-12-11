package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BlueprintOverrides;
import fr.kodistan.interregne.garrison.Caserne;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Structurize cannot replace one file of a style: a pack of the same name replaces the whole style. The barracks of the
 * converted styles (towers merged in, {@link Caserne#STYLES}) and the farms with their field ({@code FarmPlans}) are read
 * from our jar instead of MineColonies' ({@link BlueprintOverrides}) at the three
 * places Structurize reads a blueprint file: one blueprint (preview, build, hut data), its raw bytes (sent to clients) and a
 * whole folder (catalogue). Both sides read the same file, so their blueprints match.
 */
@Mixin(value = StructurePacks.class, remap = false)
public abstract class StructurePacksMixin
{
    @Redirect(method = {"getBlueprint(Ljava/lang/String;Ljava/nio/file/Path;ZLnet/minecraft/core/HolderLookup$Provider;)Lcom/ldtteam/structurize/blueprints/v1/Blueprint;",
      "getBlueprintData(Ljava/lang/String;Ljava/lang/String;)[B", "lambda$getBlueprints$11"},
      at = @At(value = "INVOKE", target = "Ljava/nio/file/Files;readAllBytes(Ljava/nio/file/Path;)[B"))
    private static byte[] interregne$servedFromJar(final Path path) throws IOException
    {
        final String served = BlueprintOverrides.override(path);
        if (served != null)
        {
            try (InputStream in = BlueprintOverrides.class.getResourceAsStream(served))
            {
                if (in != null)
                {
                    return in.readAllBytes();
                }
            }
            InterregneMod.LOGGER.warn("L'Interregne: plan de remplacement absent ({}), plan d'origine lu à la place", served);
        }
        return Files.readAllBytes(path);
    }
}
