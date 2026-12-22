// [claude-build] GameTests du butin des coffres vides : un objet par joueur et par tour du donjon, le coffre se regarnit quand le tour avance,
// un coffre de quete garde sa trouvaille, et les tirages changent d'une fois a l'autre (pas de graine).
package fr.atelier.grappin;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import fr.atelier.grappin.ButinLogique.Rarete;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class ButinGameTests {
    private static final BlockPos COFFRE = new BlockPos(1, 2, 1);

    private ButinGameTests() {
    }

    /** Les mods Wizard RPG ne tournent pas dans les GameTests : des objets de Minecraft tiennent leur place, un par rarete. */
    private static Map<Rarete, List<Item>> objets() {
        Map<Rarete, List<Item>> m = new EnumMap<>(Rarete.class);
        m.put(Rarete.COMMUN, List.of(Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_HELMET, Items.BOW));
        m.put(Rarete.RARE, List.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE));
        m.put(Rarete.EPIQUE, List.of(Items.NETHERITE_SWORD));
        m.put(Rarete.LEGENDAIRE, List.of(Items.TOTEM_OF_UNDYING));
        return m;
    }

    private static ServerPlayer joueur(GameTestHelper aide, String nom) {
        return FakePlayerFactory.get(aide.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(nom.getBytes()), nom));
    }

    private static CoffreRacinesEntite coffre(GameTestHelper aide, String groupe) {
        aide.setBlock(COFFRE, DonjonBlocs.COFFRE_RACINES.get());
        CoffreRacinesEntite c = (CoffreRacinesEntite) aide.getBlockEntity(COFFRE);
        c.getPersistentData().putString("butin", groupe);
        return c;
    }

    @GameTest(template = "vide")
    public static void unObjetParJoueur(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_joueurs");
        ServerPlayer a = joueur(aide, "Butin_A"), b = joueur(aide, "Butin_B");
        a.getInventory().clearContent();
        b.getInventory().clearContent();
        aide.assertTrue(!Butin.dejaServi(a, c), "A est servi avant d'ouvrir");
        List<ItemStack> recus = Butin.ouvrir(a, c, a.getRandom(), objets());
        aide.assertTrue(recus.size() == Butin.OBJETS, "A recoit " + recus.size() + " objets au lieu de " + Butin.OBJETS);
        Butin.livrerTout(a);
        aide.assertTrue(Butin.dejaServi(a, c), "A pourrait rouvrir le coffre");
        aide.assertTrue(!Butin.dejaServi(b, c), "B est servi par l'ouverture de A");
        Butin.ouvrir(b, c, b.getRandom(), objets());
        aide.assertTrue(Butin.dejaServi(b, c), "B pourrait rouvrir le coffre");
        Butin.livrerTout(b);
        aide.assertTrue(!a.getInventory().isEmpty() && !b.getInventory().isEmpty(), "un des deux n'a rien recu");
        aide.assertTrue(c.isEmpty(), "le butin est reste dans le coffre (les autres joueurs le prendraient)");
        aide.assertTrue(Butin.protege(a), "A peut etre blesse pendant la roue");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void seRegarnitAuNouveauTour(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_tour");
        ServerPlayer a = joueur(aide, "Butin_C");
        Butin.dejaServi(a, c);
        Butin.ouvrir(a, c, a.getRandom(), objets());
        aide.assertTrue(Butin.dejaServi(a, c), "A pourrait rouvrir le coffre");
        var tableau = aide.getLevel().getServer().getScoreboard();
        var objectif = tableau.getObjective(Butin.OBJECTIF);
        if (objectif == null) {
            objectif = tableau.addObjective(Butin.OBJECTIF, ObjectiveCriteria.DUMMY, net.minecraft.network.chat.Component.literal("butin"),
                    ObjectiveCriteria.RenderType.INTEGER, false, null);
        }
        tableau.getOrCreatePlayerScore(ScoreHolder.forNameOnly("essai_tour"), objectif).add(1);      // la remise a zero du donjon
        aide.assertTrue(!Butin.dejaServi(a, c), "le coffre ne se regarnit pas a la remise a zero");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void leCoffreDeQueteGardeSaTrouvaille(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_quete");
        c.setItem(13, new ItemStack(DonjonBlocs.CLE_BLEUE.get()));
        ServerPlayer a = joueur(aide, "Butin_D");
        aide.assertTrue(Trouvaille.estUneTrouvaille(c), "le coffre de la cle ne joue plus sa trouvaille");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void chaqueTirageEstNeuf(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_hasard");
        Set<Item> vus = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            ServerPlayer j = joueur(aide, "Butin_H" + i);
            ItemStack o = Butin.ouvrir(j, c, j.getRandom(), objets()).get(0);
            vus.add(o.getItem());
        }
        aide.assertTrue(vus.size() >= 3, "40 tirages ne donnent que " + vus.size() + " objets differents : le hasard est fige");
        aide.succeed();
    }

    /** Rien dans le sac pendant que la roue tourne ; chaque objet arrive quand sa ligne s'arrete ; les 5, une seule fois. */
    @GameTest(template = "vide", timeoutTicks = 260)
    public static void objetsALArretDesLignes(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_livraison");
        ServerPlayer a = joueur(aide, "Butin_L");
        Butin.dejaServi(a, c);
        Butin.ouvrir(a, c, a.getRandom(), objets());
        aide.assertTrue(a.getInventory().isEmpty(), "des objets sont dans le sac avant que la roue tourne");
        aide.assertTrue(Butin.enAttente(a) == Butin.OBJETS, "objets en attente : " + Butin.enAttente(a));
        aide.runAfterDelay(ButinLogique.tickLivraison(0) - 5, () ->
                aide.assertTrue(a.getInventory().isEmpty(), "un objet est arrive avant l'arret de la premiere ligne"));
        aide.runAfterDelay(ButinLogique.tickLivraison(0) + 3, () ->
                aide.assertTrue(Butin.enAttente(a) == Butin.OBJETS - 1 && !a.getInventory().isEmpty(), "la premiere ligne arretee n'a rien donne"));
        aide.runAfterDelay(ButinLogique.tickLivraison(Butin.OBJETS - 1) + 5, () -> {
            aide.assertTrue(Butin.enAttente(a) == 0, "il reste des objets a livrer apres la derniere ligne");
            int recus = compte(a);
            Butin.livrerTout(a);                    // une deconnexion maintenant ne redonne rien
            aide.assertTrue(compte(a) == recus, "un objet a ete donne deux fois");
            aide.succeed();
        });
    }

    /** Fermer la roue ou se deconnecter en cours : les objets restants arrivent tout de suite, une seule fois. */
    @GameTest(template = "vide", timeoutTicks = 260)
    public static void deconnexionEnCoursLivreTout(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_deconnexion");
        ServerPlayer a = joueur(aide, "Butin_M");
        Butin.dejaServi(a, c);
        Butin.ouvrir(a, c, a.getRandom(), objets());
        Butin.livrerTout(a);
        aide.assertTrue(Butin.enAttente(a) == 0 && !a.getInventory().isEmpty(), "la deconnexion n'a pas livre les objets");
        int recus = compte(a);
        aide.runAfterDelay(ButinLogique.tickLivraison(Butin.OBJETS - 1) + 5, () -> {
            aide.assertTrue(compte(a) == recus, "des objets sont arrives une deuxieme fois apres la deconnexion");
            aide.succeed();
        });
    }

    private static int compte(ServerPlayer j) {
        int n = 0;
        for (int k = 0; k < j.getInventory().getContainerSize(); k++) {
            n += j.getInventory().getItem(k).getCount();
        }
        return n;
    }

    /** Minerais par lots dans leurs bornes ; equipement vanilla toujours enchante, plus fort aux raretes hautes ; la marque de rarete se relit. */
    @GameTest(template = "vide")
    public static void butinVanilla(GameTestHelper aide) {
        var hasard = net.minecraft.util.RandomSource.create();
        var registres = aide.getLevel().registryAccess();
        for (ButinLogique.Rarete r : ButinLogique.RARETES) {
            int enchantements = 0;
            for (int k = 0; k < 30; k++) {
                ItemStack m = ButinVanilla.minerai(r, hasard);
                var lot = ButinVanilla.MINERAIS.get(r).stream().filter(l -> m.is(l.objet())).findFirst().orElseThrow();
                aide.assertTrue(m.getCount() >= lot.min() && m.getCount() <= lot.max(), "lot hors bornes : " + m);
                ItemStack e = ButinVanilla.equipement(r, hasard, registres);
                aide.assertTrue(ButinVanilla.nombre(e) >= 1, "equipement " + r.nom + " sans enchantement : " + e);
                enchantements += ButinVanilla.nombre(e);
                aide.assertTrue(Butin.rarete(ButinVanilla.marquer(e, r)) == r, "la marque de rarete ne se relit pas");
                aide.assertTrue(ButinVanilla.marque(e) == null, "l'objet donne porte la marque (il ne s'empilerait plus)");
            }
            if (r == ButinLogique.Rarete.EPIQUE || r == ButinLogique.Rarete.LEGENDAIRE) {
                aide.assertTrue(enchantements >= 30 * 2, r.nom + " : moins de 2 enchantements en moyenne (" + enchantements + "/30)");
            }
        }
        aide.succeed();
    }

    /** Apres son objet, le coffre disparait pour ce joueur (pas pour les autres) ; un coffre qui garde des vivres attend d'etre vide. */
    @GameTest(template = "vide")
    public static void disparaitPourLuiSeul(GameTestHelper aide) {
        CoffreRacinesEntite c = coffre(aide, "essai_disparait");
        ServerPlayer a = joueur(aide, "Butin_E"), b = joueur(aide, "Butin_F");
        Butin.dejaServi(a, c);
        Butin.ouvrir(a, c, a.getRandom(), objets());
        aide.assertTrue(ButinDisparition.servi(a, c) && !ButinDisparition.servi(b, c), "le compte des joueurs servis est faux");
        aide.assertTrue(ButinDisparition.vide(c), "le coffre de butin n'est pas vide apres le tirage");
        ButinDisparition.disparaitre(a, c);
        aide.assertTrue(ButinDisparition.cache(a, c.getBlockPos()), "le coffre est encore la pour A");
        aide.assertTrue(!ButinDisparition.cache(b, c.getBlockPos()), "le coffre a disparu pour B, qui n'a pas ouvert");
        aide.assertBlockPresent(DonjonBlocs.COFFRE_RACINES.get(), COFFRE);                  // le vrai coffre reste dans le monde
        c.setItem(0, new ItemStack(Items.COOKED_BEEF, 4));
        aide.assertTrue(!ButinDisparition.vide(c), "un coffre de vivres passe pour vide");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void sansMarqueCoffreOrdinaire(GameTestHelper aide) {
        aide.setBlock(COFFRE, DonjonBlocs.COFFRE_RACINES.get());
        CoffreRacinesEntite c = (CoffreRacinesEntite) aide.getBlockEntity(COFFRE);
        aide.assertTrue(!Butin.estUnButin(c), "un coffre sans marque donne du butin");
        aide.succeed();
    }
}
