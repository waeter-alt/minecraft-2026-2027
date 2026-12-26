package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.network.StyleChoisiPayload;
import fr.kodistan.interregne.network.StyleEtatPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The style the player chose, as the world keeps it ({@code colony.StylesJoueurs} saves it, {@link StyleChoix} holds the
 * rules). Without a choice of his own, a member of a town gets his town's style; a player without either sees the gallery
 * first ({@link #doitChoisir}).
 * <p>
 * Structurize draws its selection at random at each start and may load its packs again later: {@link #appliquer} puts the
 * right one back, from {@link StylePacks#ensureOfferedSelection}, which runs before the catalogue, the gallery and the
 * build mode read the selection.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ChoixStyle
{
    /** What the server said at login, or what he picked since. */
    @Nullable
    private static String choisi;

    private ChoixStyle()
    {
    }

    /**
     * The pack the player chose in this world, or null.
     */
    @Nullable
    public static String choisi()
    {
        return choisi;
    }

    /**
     * The player picks this style: kept by the world, and selected at once.
     */
    public static void choisir(final StructurePackMeta pack)
    {
        choisi = pack.getName();
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new StyleChoisiPayload(pack.getName()));
        }
        StructurePacks.switchSelectedPack(pack);
    }

    public static void recevoir(final StyleEtatPayload payload)
    {
        choisi = payload.pack().isEmpty() ? null : payload.pack();
    }

    /** For the FPS bench: this style without the gallery, the world being told nothing. */
    public static void forcer(final String pack)
    {
        choisi = pack;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        choisi = null;
    }

    /**
     * Whether the gallery must come before the catalogue: no choice here, no town.
     */
    public static boolean doitChoisir()
    {
        return StyleChoix.doitChoisir(choisi(), VilleJoueur.aUneVille());
    }

    /**
     * Selects the style the player must see (his choice, else his town's), when the packs know it.
     */
    public static void appliquer()
    {
        final StructurePackMeta selectionne = StructurePacks.getSelectedPack();
        final List<String> offerts = StructurePacks.getPackMetas().stream().filter(StylePacks::isOffered).map(StructurePackMeta::getName).toList();
        final String pack = StyleChoix.aAppliquer(choisi(), VilleJoueur.style(), selectionne == null ? null : selectionne.getName(), offerts);
        if (pack != null)
        {
            StructurePacks.switchSelectedPack(pack);
        }
    }

    /**
     * The pack the founding window sends: the one chosen, else the selected one.
     */
    @Nullable
    public static String packDeFondation()
    {
        appliquer();
        final String choisi = choisi();
        if (choisi != null && StructurePacks.hasPack(choisi))
        {
            return choisi;
        }
        final StructurePackMeta selectionne = StructurePacks.getSelectedPack();
        return selectionne == null ? null : selectionne.getName();
    }
}
