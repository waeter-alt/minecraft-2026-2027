package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.HutteRetiree;
import fr.kodistan.interregne.colony.StarterKit;
import fr.kodistan.interregne.network.TutorialActionPayload;
import fr.kodistan.interregne.tutorial.Messager;
import fr.kodistan.interregne.tutorial.Tutorial;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The hotbar of a new player (R56): the starter kit slot by slot at the first login and nothing at the next, the kit given
 * again by /admin, what he picks up during the tutorial, the messenger's sword, the wand given back. And the University,
 * gone from the game (R52).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class StarterKitTests
{
    private static final Item[] BARRE = {Items.AIR, Items.STONE_SWORD, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.BREAD, Items.COOKED_BEEF,
      Items.TORCH};
    private static final int[] NOMBRES = {0, 1, 1, 1, 1, 24, 16, 48};

    private StarterKitTests()
    {
    }

    private static Item sceptre()
    {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold"));
    }

    /** A player who logs in for the first time, standing in the test, then leaves. */
    private static void avecJoueur(final GameTestHelper helper, final String nom, final Consumer<MembresTests.Joueur> test)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = new GameProfile(UUID.randomUUID(), nom);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        final MembresTests.Joueur player = new MembresTests.Joueur(server, helper.getLevel(), profile, cookie);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        try
        {
            player.setGameMode(GameType.SURVIVAL);
            // What another mod hands over at the first login
            for (int i = 9; i < 36; i++)
            {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
            final BlockPos ici = helper.absolutePos(new BlockPos(2, 2, 2));
            player.moveTo(ici.getX() + 0.5, ici.getY(), ici.getZ() + 0.5);
            test.accept(player);
        }
        finally
        {
            auSol(helper, player).forEach(ItemEntity::discard);
            server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static List<ItemEntity> auSol(final GameTestHelper helper, final MembresTests.Joueur player)
    {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(4));
    }

    private static void contient(final GameTestHelper helper, final Inventory inv, final int place, final Item item, final int n, final String quoi)
    {
        final ItemStack la = inv.getItem(place);
        helper.assertTrue(n == 0 ? la.isEmpty() : la.is(item) && la.getCount() == n, quoi + ", case " + (place + 1) + " : " + la + " au lieu de " + n + " " + item);
    }

    private static void remplir(final Inventory inv, final int de, final int a)
    {
        for (int i = de; i < a; i++)
        {
            inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
    }

    private static void ramasser(final GameTestHelper helper, final MembresTests.Joueur player, final ItemStack stack)
    {
        final ItemEntity objet = new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(), stack);
        objet.setNoPickUpDelay();
        helper.getLevel().addFreshEntity(objet);
        objet.playerTouch(player);
        helper.assertTrue(objet.isRemoved(), "objet refusé alors qu'il reste une case");
    }

    @GameTest(template = "empty", batch = "kit_depart")
    public static void kitAuPremierLoginSeulement(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_depart", player -> {
            final Inventory inv = player.getInventory();
            for (int i = 0; i < BARRE.length; i++)
            {
                contient(helper, inv, i, BARRE[i], NOMBRES[i], "premier login");
            }
            contient(helper, inv, 8, sceptre(), 1, "premier login");
            helper.assertTrue(inv.selected == 0, "case tenue : " + inv.selected);

            inv.clearContent();
            StarterKit.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
            helper.assertTrue(inv.isEmpty(), "second login : rien ne doit être redonné");
        });
    }

    /** /admin on a player already equipped: slot 1 stays free, the wand takes slot 9, nothing is lost. */
    @GameTest(template = "empty", batch = "kit_equipe")
    public static void kitRenduAUnJoueurEquipe(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_equipe", player -> {
            final Inventory inv = player.getInventory();
            inv.setItem(3, new ItemStack(Items.DIAMOND_AXE));
            inv.setItem(4, ItemStack.EMPTY);
            inv.setItem(8, new ItemStack(Items.DIRT, 5));
            helper.assertTrue(StarterKit.give(player), "pas de kit");
            contient(helper, inv, 0, Items.AIR, 0, "joueur équipé");
            contient(helper, inv, 3, Items.DIAMOND_AXE, 1, "joueur équipé");
            contient(helper, inv, 4, Items.STONE_SHOVEL, 1, "joueur équipé");
            contient(helper, inv, 5, Items.BREAD, 48, "joueur équipé");
            contient(helper, inv, 8, sceptre(), 1, "joueur équipé");
            helper.assertTrue(inv.countItem(Items.DIRT) == 5, "la terre de la case 9 est perdue");
            helper.assertTrue(inv.countItem(Items.STONE_SWORD) == 2 && inv.countItem(Items.STONE_AXE) == 1, "un outil du kit manque");
            helper.assertTrue(inv.countItem(Items.TORCH) == 96 && inv.countItem(Items.COOKED_BEEF) == 32, "torches ou viande perdues");
            helper.assertTrue(auSol(helper, player).isEmpty(), "de la place, et pourtant au sol : " + auSol(helper, player));
        });
    }

    /** A full player: what he has does not move, the whole kit falls at his feet. */
    @GameTest(template = "empty", batch = "kit_plein")
    public static void kitRenduAUnJoueurPlein(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_plein", player -> {
            final Inventory inv = player.getInventory();
            remplir(inv, 0, 36);
            helper.assertTrue(StarterKit.give(player), "pas de kit");
            helper.assertTrue(inv.countItem(Items.COBBLESTONE) == 36 * 64, "un objet du joueur a disparu");
            final List<ItemEntity> sol = auSol(helper, player);
            for (int i = 1; i < BARRE.length; i++)
            {
                final Item item = BARRE[i];
                final int n = sol.stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
                helper.assertTrue(n == NOMBRES[i], n + " " + item + " à ses pieds");
            }
            helper.assertTrue(sol.stream().anyMatch(e -> e.getItem().is(sceptre())), "le sceptre est perdu");
        });
    }

    /** During the tutorial: picked up, to the bag; the first slot only when nothing else is left; as usual once skipped. */
    @GameTest(template = "empty", batch = "kit_ramassage")
    public static void ramasserPendantLeTuto(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_ramassage", player -> {
            final Inventory inv = player.getInventory();
            inv.setItem(3, ItemStack.EMPTY);
            ramasser(helper, player, new ItemStack(Items.DIAMOND));
            contient(helper, inv, 9, Items.DIAMOND, 1, "ramassé");
            contient(helper, inv, 0, Items.AIR, 0, "ramassé");
            // Damaged: another way through Inventory.add
            final ItemStack usee = new ItemStack(Items.IRON_PICKAXE);
            usee.setDamageValue(10);
            ramasser(helper, player, usee);
            contient(helper, inv, 10, Items.IRON_PICKAXE, 1, "ramassé abîmé");
            // On the same objects, wherever they are
            ramasser(helper, player, new ItemStack(Items.BREAD, 2));
            contient(helper, inv, 5, Items.BREAD, 26, "empilé");
            // Handed over before the town: where he sees it, but not in the first slot
            inv.add(new ItemStack(Items.EMERALD));
            contient(helper, inv, 3, Items.EMERALD, 1, "donné");
            inv.add(new ItemStack(Items.EGG));
            contient(helper, inv, 11, Items.EGG, 1, "donné, barre pleine");

            remplir(inv, 9, 36);
            inv.setItem(3, ItemStack.EMPTY);
            ramasser(helper, player, new ItemStack(Items.DIAMOND));
            contient(helper, inv, 3, Items.DIAMOND, 1, "sac plein");
            ramasser(helper, player, new ItemStack(Items.EMERALD));
            contient(helper, inv, 0, Items.EMERALD, 1, "dernière case");
            helper.assertTrue(inv.getFreeSlot() == -1, "plein, et une case est annoncée libre");

            Tutorial.handle(player, null, TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
            inv.setItem(0, ItemStack.EMPTY);
            inv.setItem(20, ItemStack.EMPTY);
            ramasser(helper, player, new ItemStack(Items.GOLD_INGOT));
            contient(helper, inv, 0, Items.GOLD_INGOT, 1, "tuto passé");
        });
    }

    /** The messenger's sword takes the stone one's slot, which goes to the bag, never to the first slot. */
    @GameTest(template = "empty", batch = "kit_epee")
    public static void epeeDuMessagerEnCaseDeux(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_epee", player -> {
            // The tutorial skipped: the first slot is kept all the same
            Tutorial.handle(player, null, TutorialActionPayload.of(TutorialActionPayload.Kind.SKIP));
            final Inventory inv = player.getInventory();
            helper.assertTrue(Messager.equiper(player), "rien remis");
            contient(helper, inv, 0, Items.AIR, 0, "épée");
            contient(helper, inv, 1, Items.IRON_SWORD, 1, "épée");
            contient(helper, inv, 9, Items.STONE_SWORD, 1, "épée en pierre");
            contient(helper, inv, 8, sceptre(), 1, "épée");
        });
    }

    /** The wand given back: slot 9, what was there in the bag; without room, it stays and the wand takes the last free slot. */
    @GameTest(template = "empty", batch = "kit_sceptre")
    public static void sceptreRenduEnCaseNeuf(final GameTestHelper helper)
    {
        avecJoueur(helper, "kit_sceptre", player -> {
            final Inventory inv = player.getInventory();
            inv.setItem(8, ItemStack.EMPTY);
            rendre(helper, player);
            contient(helper, inv, 8, sceptre(), 1, "case 9 libre");
            contient(helper, inv, 0, Items.AIR, 0, "case 9 libre");

            inv.setItem(8, new ItemStack(Items.DIAMOND, 3));
            rendre(helper, player);
            contient(helper, inv, 8, sceptre(), 1, "case 9 occupée");
            contient(helper, inv, 9, Items.DIAMOND, 3, "case 9 occupée");

            inv.setItem(8, new ItemStack(Items.EMERALD, 2));
            remplir(inv, 9, 36);
            rendre(helper, player);
            contient(helper, inv, 8, Items.EMERALD, 2, "sac plein");
            contient(helper, inv, 0, sceptre(), 1, "sac plein");
        });
    }

    private static void rendre(final GameTestHelper helper, final MembresTests.Joueur player)
    {
        Tutorial.resetWand(player);
        helper.assertTrue(!Tutorial.checkWand(player, 7_000_000L) && Tutorial.checkWand(player, 7_000_200L), "sceptre non rendu");
        Tutorial.resetWand(player);
    }

    /** The University is refused to the wand, in creative too and with one message, and to the hand. */
    @GameTest(template = "empty", batch = "universite")
    public static void universiteRefusee(final GameTestHelper helper)
    {
        avecJoueur(helper, "universite", player -> {
            final ServerLevel level = helper.getLevel();
            helper.assertTrue(BuildingUnlocks.RETIRE_REFUSAL.equals(BuildingUnlocks.refusal(null, ModBlocks.blockHutUniversity, "education/university1", false)),
              "hors d'une ville, l'université passe");
            helper.assertTrue(BuildingUnlocks.refusal(null, ModBlocks.blockHutWareHouse, "fundamentals/warehouse1", false) == null, "l'entrepôt est refusé");

            final String pack = "Medieval Spruce";
            final String chemin = "education/university1.blueprint";
            final Blueprint plan = StructurePacks.getBlueprint(pack, chemin, true, level.registryAccess());
            helper.assertTrue(plan != null, "plan introuvable : " + chemin);
            player.setGameMode(GameType.CREATIVE);
            player.chat.clear();
            final BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
            new SurvivalHandler().handle(plan, pack, chemin, false, level, player, pos, RotationMirror.NONE);
            helper.assertTrue(!level.getBlockState(pos).is(ModBlocks.blockHutUniversity), "l'université est posée");
            helper.assertTrue(player.chat.size() == 1 && player.chat.get(0).getString().equals(BuildingUnlocks.RETIRE_REFUSAL), "messages : " + player.chat);

            final BlockSnapshot avant = BlockSnapshot.create(level.dimension(), level, pos);
            level.setBlock(pos, ModBlocks.blockHutUniversity.defaultBlockState(), 2);
            final BlockEvent.EntityPlaceEvent pose = new BlockEvent.EntityPlaceEvent(avant, Blocks.AIR.defaultBlockState(), player);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            HutteRetiree.onPose(pose);
            helper.assertTrue(pose.isCanceled(), "le bloc de l'université se pose à la main");
        });
    }
}
