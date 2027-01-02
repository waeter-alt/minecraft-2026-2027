package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildItems;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import fr.kodistan.interregne.rpg.liaison.PlacesArme;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The lent outfits with the real RPG mods: the spell bar reads every spell of the 32 weapons, and a loan gives and takes
 * back its own stacks only.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildItemsTests
{
    private ArenaBuildItemsTests()
    {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "arene_builds_objets")
    public static void everyLentWeaponShowsItsSpells(final GameTestHelper helper)
    {
        final List<String> faults = new ArrayList<>();
        helper.assertTrue(ArenaBuilds.all().size() == 16, ArenaBuilds.all().size() + " builds lus au lieu de 16");
        for (final ArenaBuild build : ArenaBuilds.all())
        {
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                final ArenaBuildItems.Tenue tenue = ArenaBuildItems.tenue(build, niveau);
                final String what = build.id() + " niveau " + niveau;
                final int expected = 5 + (build.classe().nbArmes > 1 ? 1 : 0) + (build.classe().fleches > 0 ? 1 : 0);
                if (tenue.piles().count() != expected)
                {
                    faults.add(what + " : " + tenue.piles().count() + " piles au lieu de " + expected);
                }
                tenue.piles().forEach(stack -> {
                    if (!ArenaBuildItems.marque(stack).equals(build.id()) || stack.isDamageableItem())
                    {
                        faults.add(what + " : " + stack + " sans marque, ou qui s'use");
                    }
                });
                weapon(faults, what, build, tenue.main());
                if (build.classe().nbArmes > 1)
                {
                    weapon(faults, what + " main gauche", build, tenue.gauche());
                }
            }
        }
        helper.assertTrue(faults.isEmpty(), String.join("\n", faults));
        helper.succeed();
    }

    private static void weapon(final List<String> faults, final String what, final ArenaBuild build, final ItemStack stack)
    {
        final PlacesArme places = PlacesArme.de(stack);
        final int natif = build.classe() == ClasseRpg.ARCHER ? 0 : 1;
        final Set<String> shown = new HashSet<>(places.natifs());
        shown.addAll(places.lies());
        if (places.natifs().size() != natif || !places.lies().equals(build.sorts().subList(natif, build.sorts().size()))
              || !shown.equals(new HashSet<>(build.sorts())) || places.places() < places.lies().size() || places.choix())
        {
            faults.add(what + " : " + places + " pour " + build.sorts());
        }
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "arene_builds_objets")
    public static void aLoanTakesBackItsOwnStacksOnly(final GameTestHelper helper)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
          new GameProfile(UUID.nameUUIDFromBytes("pret-de-build".getBytes()), "pret_de_build"));
        player.getInventory().clearContent();
        // Picked up in the arena: the same item as the archer's arrows, something in the weapon's place, a copy of one's own gear
        final ItemStack perso = new ItemStack(Items.SHIELD);
        ArenaBuildItems.marquer(perso, ArenaBuildItems.PERSO);
        player.getInventory().setItem(0, new ItemStack(Items.TRIDENT));
        player.getInventory().setItem(3, new ItemStack(Items.ARROW, 7));
        player.getInventory().setItem(4, perso);

        final ArenaBuild archer = ArenaBuilds.get("archer_precision");
        final ArenaBuild rogue = ArenaBuilds.get("voleur_assassin");
        helper.assertTrue(archer != null && rogue != null, "builds absents");
        ArenaBuildLoan.apply(player, archer, 1);
        ArenaBuildLoan.apply(player, archer, 1);
        helper.assertTrue(lent(player) == 6, lent(player) + " piles prêtées à l'archer au lieu de 6");
        helper.assertTrue(player.getMainHandItem().is(archerBow(archer)), "arc pas en main : " + player.getMainHandItem());

        ArenaBuildLoan.apply(player, rogue, 2);
        helper.assertTrue(lent(player) == 6, lent(player) + " piles prêtées au voleur au lieu de 6");
        helper.assertTrue(ArenaBuildItems.marque(player.getOffhandItem()).equals(rogue.id()), "deuxième dague absente");
        helper.assertTrue(ArenaBuildLoan.worn(player) != null && ArenaBuildLoan.worn(player).niveau() == 2, "build porté perdu");
        player.containerMenu.setCarried(player.getMainHandItem().copyAndClear());
        ArenaBuildLoan.reapply(player);
        helper.assertTrue(lent(player) == 6 && player.containerMenu.getCarried().isEmpty(), "la dague tenue à la souris est doublée");

        ArenaBuildLoan.clear(player);
        ArenaBuildLoan.clear(player);
        helper.assertTrue(lent(player) == 0 && ArenaBuildLoan.worn(player) == null, "il reste " + lent(player) + " pile(s) prêtée(s)");
        helper.assertTrue(player.getInventory().countItem(Items.ARROW) == 7, "flèches ramassées : " + player.getInventory().countItem(Items.ARROW));
        helper.assertTrue(player.getInventory().countItem(Items.TRIDENT) == 1, "trident perdu");
        helper.assertTrue(player.getInventory().countItem(Items.SHIELD) == 1, "copie personnelle retirée avec le build");
        player.getInventory().clearContent();
        helper.succeed();
    }

    private static Item archerBow(final ArenaBuild build)
    {
        return ArenaBuildItems.apparence(build.classe(), 1).main().getItem();
    }

    private static int lent(final ServerPlayer player)
    {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            final String marque = ArenaBuildItems.marque(player.getInventory().getItem(i));
            count += marque.isEmpty() || marque.equals(ArenaBuildItems.PERSO) ? 0 : 1;
        }
        return count;
    }
}
