package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.colony.ClientFondation;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.CarteHud;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.PremierChevalClient;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.colony.FondationPayload;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * UiShot, la barre de raccourcis (kit, flèche du sceptre) : lot A. {@code barre-arrivee} (dans la cité), {@code barre-fleche}
 * (le moment de fonder), {@code barre-fleche-case-4} (le sceptre déplacé), {@code barre-en-main}, {@code barre-sac} (le sceptre
 * dans le sac : pas de flèche). Monde plat.
 */
final class BarreShots
{
    /** The 3 s before the moment to found, then the card's entry. */
    private static final int ATTENTE = 260;

    private BarreShots()
    {
    }

    static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        cible(targets, "barre-arrivee", true, 8, 0);
        cible(targets, "barre-fleche", false, 8, 0);
        cible(targets, "barre-fleche-case-4", false, 3, 0);
        cible(targets, "barre-en-main", false, 8, 8);
        cible(targets, "barre-sac", false, 20, 0);
    }

    private static void cible(final List<UiScenarios.Target> targets, final String nom, final boolean cite, final int sceptre, final int tenue)
    {
        targets.add(new UiScenarios.Target(nom, ATTENTE, () -> {
            final Minecraft mc = Minecraft.getInstance();
            final Inventory inv = mc.player.getInventory();
            final TutorialSyncPayload etat = ClientTutorial.state();
            final boolean suspendu = ClientTutorial.suspended();
            final int tenueAvant = inv.selected;
            final List<ItemStack> avant = new ArrayList<>();
            for (int i = 0; i < inv.items.size(); i++)
            {
                avant.add(inv.getItem(i));
                inv.setItem(i, ItemStack.EMPTY);
            }
            UiScenarios.apresCapture(() -> {
                for (int i = 0; i < avant.size(); i++)
                {
                    inv.setItem(i, avant.get(i));
                }
                inv.selected = tenueAvant;
                ClientTutorial.apply(etat);
                ClientTutorial.setSuspended(suspendu);
                CarteHud.forcerBarres(null);
                CarteHud.forcerRelance(null);
            });

            final List<ItemStack> kit = List.of(new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE),
              new ItemStack(Items.STONE_SHOVEL), new ItemStack(Items.BREAD, 24), new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.TORCH, 48));
            inv.setItem(sceptre, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold"))));
            int place = 1;
            for (final ItemStack stack : kit)
            {
                place += place == sceptre ? 1 : 0;
                inv.setItem(place++, stack);
            }
            inv.selected = tenue;

            PremierChevalClient.receive(null);
            ClientMusic.setCityZone(cite ? CityZone.square(mc.level.dimension().location().toString(), mc.player.getX(), mc.player.getZ() - 10, 20) : null);
            ClientFondation.set(new FondationPayload(cite ? new FondationLimites.Limites(300, 900, 3000) : FondationLimites.Limites.AUCUNE, List.of()));
            CarteHud.poser();
            CarteHud.forcerBarres(0);
            CarteHud.forcerRelance(false);
            Bandeaux.vider();
            ClientTutorial.setSuspended(false);
            ClientTutorial.apply(new TutorialSyncPayload("", "", true, false, false, Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), Parcours.FONDER, 0));
            if (!cite)
            {
                ClientTutorial.forcerTerrainAtteint();
            }
            mc.setScreen(null);
        }, Objects::isNull));
    }
}
