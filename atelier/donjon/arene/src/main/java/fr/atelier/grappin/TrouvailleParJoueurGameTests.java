// [claude-build] GameTests du coffre a trouvaille par joueur (marque NeoForgeData{par_joueur:"<groupe>"}, demande de Luca, 2026-12-23) : chaque joueur
// a sa scene et son objet, une fois par partie, un par un ou tous ensemble ; le contenu, qui reste dans le coffre, ne sort que par la scene.
// Les clics passent par le vrai evenement du jeu (CommonHooks.onRightClickBlock) et le coffre est pose par commande, comme dans le datapack.
package fr.atelier.grappin;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class TrouvailleParJoueurGameTests {
    private static final BlockPos COFFRE = new BlockPos(1, 1, 1);
    private static final int SCENE = TrouvailleLogique.FIN + 5;          // la scene finie, quelques ticks de marge

    private TrouvailleParJoueurGameTests() {
    }

    // ------------------------------------------------------------------ outils

    /** Un joueur propre a chaque test (les scenes en cours sont rangees par identite), sac vide, a cote du coffre. */
    private static ServerPlayer joueur(GameTestHelper aide, String nom) {
        ServerPlayer j = FakePlayerFactory.get(aide.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(nom.getBytes()), nom));
        j.getInventory().clearContent();
        j.setHealth(j.getMaxHealth());
        BlockPos p = aide.absolutePos(new BlockPos(1, 1, 3));
        j.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
        return j;
    }

    private static void commande(GameTestHelper aide, String texte) {
        var serveur = aide.getLevel().getServer();
        serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput().withPermission(4), texte);
    }

    private static BaseContainerBlockEntity poser(GameTestHelper aide, String bloc, String donnees) {
        BlockPos p = aide.absolutePos(COFFRE);
        commande(aide, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + bloc + "{" + donnees + "Items:[{Slot:13b,id:\"donjon:grappin\",count:1}]}");
        return (BaseContainerBlockEntity) aide.getBlockEntity(COFFRE);
    }

    private static BaseContainerBlockEntity marque(GameTestHelper aide, String groupe) {
        return poser(aide, "donjon:coffre_racines", "NeoForgeData:{par_joueur:\"" + groupe + "\"},");
    }

    /** Le clic droit, tel que le jeu l'envoie au mod. true : le mod s'en charge (le coffre ne s'ouvre pas comme un coffre ordinaire). */
    private static boolean clic(GameTestHelper aide, ServerPlayer j, BlockPos ou) {
        BlockPos p = aide.absolutePos(ou);
        return CommonHooks.onRightClickBlock(j, InteractionHand.MAIN_HAND, p, new BlockHitResult(Vec3.atCenterOf(p), Direction.SOUTH, p, false)).isCanceled();
    }

    private static boolean clic(GameTestHelper aide, ServerPlayer j) {
        return clic(aide, j, COFFRE);
    }

    private static int grappins(ServerPlayer j) {
        return j.getInventory().countItem(Grappin.GRAPPIN.get());
    }

    private static void verifier(GameTestHelper aide, ServerPlayer j, int attendus) {
        aide.assertTrue(grappins(j) == attendus, j.getGameProfile().getName() + " a " + grappins(j) + " grappin(s) au lieu de " + attendus);
    }

    private static boolean enScene(ServerPlayer j) {
        return j.getTags().contains("donjon_trouvaille");
    }

    // ------------------------------------------------------------------ un grappin par joueur

    @GameTest(template = "vide", timeoutTicks = 400)
    public static void parJoueurUnParUn(GameTestHelper aide) {
        marque(aide, "essai_un_par_un");
        ServerPlayer a = joueur(aide, "Un_A"), b = joueur(aide, "Un_B"), c = joueur(aide, "Un_C");
        aide.startSequence()
                .thenExecute(() -> clic(aide, a)).thenIdle(SCENE).thenExecute(() -> verifier(aide, a, 1))
                .thenExecute(() -> clic(aide, b)).thenIdle(SCENE).thenExecute(() -> verifier(aide, b, 1))
                .thenExecute(() -> clic(aide, c)).thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 1);
                    verifier(aide, c, 1);
                }).thenSucceed();
    }

    /** Les trois cliquent presque ensemble : trois scenes en meme temps ; le couvercle ne retombe qu'apres la derniere. */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void parJoueurTousEnsemble(GameTestHelper aide) {
        marque(aide, "essai_ensemble");
        ServerPlayer a = joueur(aide, "Trio_A"), b = joueur(aide, "Trio_B"), c = joueur(aide, "Trio_C");
        aide.startSequence()
                .thenExecute(() -> {
                    clic(aide, a);
                    clic(aide, b);
                })
                .thenIdle(20).thenExecute(() -> {
                    clic(aide, c);
                    aide.assertTrue(Trouvaille.enCours(a) && Trouvaille.enCours(b) && Trouvaille.enCours(c), "les trois scenes ne jouent pas en meme temps");
                })
                .thenIdle(SCENE - 20).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 1);
                    verifier(aide, c, 0);
                    aide.assertBlockProperty(COFFRE, BlockStateProperties.OPEN, true);
                })
                .thenIdle(20).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 1);
                    verifier(aide, c, 1);
                    aide.assertBlockProperty(COFFRE, BlockStateProperties.OPEN, false);
                }).thenSucceed();
    }

    /** Deuxieme clic : ni scene, ni objet, et le coffre ordinaire ne s'ouvre pas (le grappin des autres est dedans). */
    @GameTest(template = "vide", timeoutTicks = 400)
    public static void parJoueurDeuxiemeClic(GameTestHelper aide) {
        marque(aide, "essai_deuxieme");
        ServerPlayer a = joueur(aide, "Deux_A"), b = joueur(aide, "Deux_B");
        aide.startSequence()
                .thenExecute(() -> clic(aide, a)).thenIdle(SCENE)
                .thenExecute(() -> {
                    aide.assertTrue(clic(aide, a), "le coffre s'ouvre pour un joueur deja servi : il peut prendre le grappin des autres");
                    aide.assertTrue(!Trouvaille.enCours(a), "la scene se rejoue pour un joueur deja servi");
                })
                .thenIdle(SCENE).thenExecute(() -> verifier(aide, a, 1))
                .thenExecute(() -> clic(aide, b)).thenIdle(SCENE).thenExecute(() -> verifier(aide, b, 1)).thenSucceed();
    }

    /** Accroupi, on n'ouvre pas le coffre a la main : on a sa scene comme les autres, et rien de plus ensuite. */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void parJoueurAccroupi(GameTestHelper aide) {
        marque(aide, "essai_accroupi");
        ServerPlayer a = joueur(aide, "Accroupi_A");
        a.setShiftKeyDown(true);
        aide.startSequence()
                .thenExecute(() -> aide.assertTrue(clic(aide, a), "accroupi, le joueur ouvre le coffre et peut se servir"))
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    aide.assertTrue(clic(aide, a), "accroupi et deja servi, le joueur ouvre le coffre et peut se resservir");
                    a.setShiftKeyDown(false);
                }).thenSucceed();
    }

    /** Un joueur qui meurt pendant sa scene ne recoit rien et n'est pas compte comme servi : il recommence. */
    @GameTest(template = "vide", timeoutTicks = 300)
    public static void parJoueurMortPendantLaScene(GameTestHelper aide) {
        marque(aide, "essai_mort");
        ServerPlayer a = joueur(aide, "Mort_A"), b = joueur(aide, "Mort_B");
        aide.startSequence()
                .thenExecute(() -> {
                    clic(aide, a);
                    clic(aide, b);
                })
                .thenIdle(30).thenExecute(() -> a.setHealth(0))
                .thenIdle(3).thenExecute(() -> {
                    aide.assertTrue(!Trouvaille.enCours(a), "la scene continue apres la mort");
                    aide.assertBlockProperty(COFFRE, BlockStateProperties.OPEN, true);
                    a.setHealth(a.getMaxHealth());
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 0);
                    verifier(aide, b, 1);
                    clic(aide, a);
                })
                .thenIdle(SCENE).thenExecute(() -> verifier(aide, a, 1)).thenSucceed();
    }

    /** Un joueur qui quitte pendant sa scene part avec son objet, une seule fois. */
    @GameTest(template = "vide", timeoutTicks = 300)
    public static void parJoueurDepartPendantLaScene(GameTestHelper aide) {
        marque(aide, "essai_depart");
        ServerPlayer a = joueur(aide, "Depart_A"), b = joueur(aide, "Depart_B");
        aide.startSequence()
                .thenExecute(() -> clic(aide, a))
                .thenIdle(30).thenExecute(() -> {
                    Trouvaille.depart(new PlayerEvent.PlayerLoggedOutEvent(a));
                    verifier(aide, a, 1);
                    clic(aide, a);                              // il revient et reclique
                    clic(aide, b);
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 1);
                }).thenSucceed();
    }

    /** La remise a zero du donjon (un tour de plus dans l'objectif « butin ») redonne le coffre a tous. */
    @GameTest(template = "vide", timeoutTicks = 300)
    public static void parJoueurRemiseAZero(GameTestHelper aide) {
        marque(aide, "essai_remise");
        ServerPlayer a = joueur(aide, "Remise_A");
        aide.startSequence()
                .thenExecute(() -> clic(aide, a)).thenIdle(SCENE)
                .thenExecute(() -> {
                    verifier(aide, a, 1);
                    commande(aide, "scoreboard objectives add butin dummy");
                    commande(aide, "scoreboard players add essai_remise butin 1");
                    clic(aide, a);
                })
                .thenIdle(SCENE).thenExecute(() -> verifier(aide, a, 2)).thenSucceed();
    }

    /** La liste des joueurs servis est gardee dans le coffre : elle survit a un redemarrage (coffre sauve puis relu). */
    @GameTest(template = "vide", timeoutTicks = 400)
    public static void parJoueurApresRedemarrage(GameTestHelper aide) {
        BaseContainerBlockEntity avant = marque(aide, "essai_redemarrage");
        ServerPlayer a = joueur(aide, "Relance_A"), b = joueur(aide, "Relance_B");
        aide.startSequence()
                .thenExecute(() -> clic(aide, a)).thenIdle(SCENE)
                .thenExecute(() -> {
                    CompoundTag sauve = avant.saveWithFullMetadata(aide.getLevel().registryAccess());
                    aide.setBlock(COFFRE, Blocks.STONE);
                    aide.setBlock(COFFRE, DonjonBlocs.COFFRE_RACINES.get());
                    aide.getBlockEntity(COFFRE).loadWithComponents(sauve, aide.getLevel().registryAccess());
                    clic(aide, a);
                    clic(aide, b);
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 1);
                }).thenSucceed();
    }

    /** Une fonction du datapack est lue une fois et rejouee a chaque partie : le coffre qu'elle repose est un coffre neuf, qui ne connait pas les
     *  joueurs servis par le precedent. */
    @GameTest(template = "vide", timeoutTicks = 300)
    public static void parJoueurCoffreRepose(GameTestHelper aide) {
        var serveur = aide.getLevel().getServer();
        String texte = "setblock ~ ~ ~ donjon:coffre_racines{NeoForgeData:{par_joueur:\"essai_repose\"},Items:[{Slot:13b,id:\"donjon:grappin\",count:1}]}";
        var source = serveur.createCommandSourceStack().withSuppressedOutput().withPermission(4).withPosition(Vec3.atLowerCornerOf(aide.absolutePos(COFFRE)));
        var lue = serveur.getCommands().getDispatcher().parse(texte, source);
        ServerPlayer a = joueur(aide, "Repose_A");
        aide.startSequence()
                .thenExecute(() -> {
                    serveur.getCommands().performCommand(lue, texte);
                    clic(aide, a);
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    aide.setBlock(COFFRE, Blocks.AIR);
                    serveur.getCommands().performCommand(lue, texte);
                    clic(aide, a);
                })
                .thenIdle(SCENE).thenExecute(() -> verifier(aide, a, 2)).thenSucceed();
    }

    /** La marque sert sur nos quatre coffres ; le casier fait deux blocs et se clique aussi par le haut. */
    @GameTest(template = "vide", timeoutTicks = 1200)
    public static void parJoueurNosQuatreCoffres(GameTestHelper aide) {
        var suite = aide.startSequence();
        int n = 0;
        for (String bloc : List.of("coffre_racines", "coffre_station", "coffre_souffles", "casier")) {
            String id = "Quatre_" + n++;
            ServerPlayer a = joueur(aide, id + "A"), b = joueur(aide, id + "B");
            suite.thenExecute(() -> {
                        aide.setBlock(COFFRE, Blocks.AIR);
                        poser(aide, "donjon:" + bloc, "NeoForgeData:{par_joueur:\"" + id + "\"},");
                        aide.assertTrue(clic(aide, a), bloc + " : la marque n'est pas prise en compte");
                    })
                    .thenIdle(SCENE).thenExecute(() -> {
                        verifier(aide, a, 1);
                        clic(aide, b, bloc.equals("casier") ? COFFRE.above() : COFFRE);
                    })
                    .thenIdle(SCENE).thenExecute(() -> verifier(aide, b, 1));
        }
        suite.thenSucceed();
    }

    /** Le casier de la cape (donjon 2), tel que son datapack s'en sert : la marque est mise apres coup sur un casier deja plein ; la liste des servis,
     *  qui y fait venir le levier du Sas, s'ecrit a la fin de la scene ; l'etiquette du joueur, qui le garde des cinematiques, dure autant qu'elle. */
    @GameTest(template = "vide", timeoutTicks = 400)
    public static void parJoueurCasierDeLaCape(GameTestHelper aide) {
        BlockPos p = aide.absolutePos(COFFRE);
        String ici = p.getX() + " " + p.getY() + " " + p.getZ();
        commande(aide, "setblock " + ici + " donjon:casier[facing=north,couleur=orange]{Items:[{Slot:13b,id:\"donjon:cape_lestee\",count:1}]}");
        commande(aide, "data merge block " + ici + " {NeoForgeData:{par_joueur:\"essai_casier\"}}");
        var casier = (BaseContainerBlockEntity) aide.getBlockEntity(COFFRE);
        ServerPlayer a = joueur(aide, "Cape_A"), b = joueur(aide, "Cape_B");
        Consumer<int[]> bilan = v -> {
            int servis = casier.getPersistentData().getList("par_joueur_pris", Tag.TAG_STRING).size();
            int ca = a.getInventory().countItem(casier.getItem(13).getItem()), cb = b.getInventory().countItem(casier.getItem(13).getItem());
            aide.assertTrue(ca == v[0] && cb == v[1] && servis == v[2], "capes " + ca + " et " + cb + ", " + servis + " servi(s), au lieu de " + v[0] + ", " + v[1] + " et " + v[2]);
        };
        aide.startSequence()
                .thenExecute(() -> clic(aide, a))
                .thenIdle(30).thenExecute(() -> {
                    clic(aide, b, COFFRE.above());
                    bilan.accept(new int[] {0, 0, 0});
                    aide.assertTrue(enScene(a) && enScene(b), "pas d'etiquette pendant la scene : une cinematique du datapack la couperait");
                })
                .thenIdle(SCENE - 30).thenExecute(() -> {
                    bilan.accept(new int[] {1, 0, 1});
                    aide.assertTrue(!enScene(a) && enScene(b), "l'etiquette ne suit pas la scene de chacun");
                })
                .thenIdle(30).thenExecute(() -> {
                    bilan.accept(new int[] {1, 1, 2});
                    clic(aide, a);
                    aide.assertTrue(!Trouvaille.enCours(a) && !enScene(a) && !enScene(b), "un joueur deja servi rejoue la scene ou garde l'etiquette");
                    a.closeContainer();
                }).thenSucceed();
    }

    /** L'etiquette part avec la scene, quelle que soit sa fin (mort, deconnexion) ; restee apres un arret brutal du serveur ou recopiee
     *  par une reapparition, elle part au retour du joueur. */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void etiquetteDeLaScene(GameTestHelper aide) {
        poser(aide, "donjon:coffre_racines", "");
        ServerPlayer a = joueur(aide, "Etiquette_A");
        aide.startSequence()
                .thenExecute(() -> {
                    clic(aide, a);
                    aide.assertTrue(enScene(a), "pas d'etiquette pendant la scene d'un coffre sans marque");
                    a.setHealth(0);
                })
                .thenIdle(3).thenExecute(() -> {
                    aide.assertTrue(!enScene(a), "l'etiquette reste apres la mort");
                    a.setHealth(a.getMaxHealth());
                    clic(aide, a);
                })
                .thenIdle(10).thenExecute(() -> {
                    Trouvaille.depart(new PlayerEvent.PlayerLoggedOutEvent(a));
                    aide.assertTrue(!enScene(a), "l'etiquette reste apres une deconnexion");
                    a.addTag("donjon_trouvaille");
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(a));
                    aide.assertTrue(!enScene(a), "l'etiquette sauvee par un arret brutal reste au retour du joueur");
                    a.addTag("donjon_trouvaille");
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(a, false));
                    aide.assertTrue(!enScene(a), "l'etiquette recopiee du mort reste apres la reapparition");
                }).thenSucceed();
    }

    /** Sac plein : l'objet tombe aux pieds du joueur, reserve a lui (sinon un autre le ramasse et le joueur, compte comme servi, reste sans grappin). */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void parJoueurSacPlein(GameTestHelper aide) {
        marque(aide, "essai_plein");
        ServerPlayer a = joueur(aide, "Plein_A");
        for (int i = 0; i < a.getInventory().items.size(); i++) {
            a.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        }
        aide.startSequence()
                .thenExecute(() -> clic(aide, a)).thenIdle(SCENE)
                .thenExecute(() -> {
                    List<ItemEntity> tombes = aide.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a.blockPosition()).inflate(4),
                            e -> e.getItem().is(Grappin.GRAPPIN.get()));
                    aide.assertTrue(tombes.size() == 1, tombes.size() + " grappin(s) au sol au lieu de 1");
                    aide.assertTrue(a.getUUID().equals(tombes.get(0).getTarget()), "le grappin au sol peut etre ramasse par un autre joueur");
                    tombes.get(0).discard();
                }).thenSucceed();
    }

    /** Casser le coffre priverait les autres de leur grappin : seul un joueur en creatif le peut (pour construire). */
    @GameTest(template = "vide")
    public static void parJoueurNeSeCassePas(GameTestHelper aide) {
        marque(aide, "essai_casse");
        ServerPlayer a = joueur(aide, "Casse_A");
        BlockPos p = aide.absolutePos(COFFRE);
        var etat = aide.getLevel().getBlockState(p);
        a.setGameMode(GameType.SURVIVAL);
        aide.assertTrue(CommonHooks.fireBlockBreak(aide.getLevel(), GameType.SURVIVAL, a, p, etat).isCanceled(), "un joueur peut casser le coffre et prendre le grappin des autres");
        a.setGameMode(GameType.CREATIVE);
        aide.assertTrue(!CommonHooks.fireBlockBreak(aide.getLevel(), GameType.CREATIVE, a, p, etat).isCanceled(), "le coffre ne se casse plus en creatif");
        a.setGameMode(GameType.SURVIVAL);
        poser(aide, "donjon:casier", "");
        aide.assertTrue(!CommonHooks.fireBlockBreak(aide.getLevel(), GameType.SURVIVAL, a, p, aide.getLevel().getBlockState(p)).isCanceled(), "un casier sans marque ne se casse plus");
        aide.succeed();
    }

    /** Deja servi, on voit un coffre vide ; ce qu'on y pose revient dans le sac quand on le ferme. */
    @GameTest(template = "vide")
    public static void parJoueurCoffreVideRendTout(GameTestHelper aide) {
        ServerPlayer a = joueur(aide, "Vide_A");
        ChestMenu menu = Trouvaille.menuVide(7, a.getInventory());
        aide.assertTrue(menu.getContainer().isEmpty(), "le coffre montre au joueur deja servi n'est pas vide");
        menu.getContainer().setItem(4, new ItemStack(Items.DIAMOND, 3));
        menu.removed(a);
        aide.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 3, "ce que le joueur a pose dans le coffre vide est perdu");
        aide.succeed();
    }

    /** Des scenes qui se recouvrent : chacun n'entend que sa fanfare ; sans la marque, tous ceux qui sont autour l'entendent, comme avant. */
    @GameTest(template = "vide", timeoutTicks = 300)
    public static void parJoueurSaFanfare(GameTestHelper aide) {
        Vec3 ici = Vec3.atCenterOf(aide.absolutePos(COFFRE));
        AtomicInteger pourTous = new AtomicInteger();
        Consumer<PlayLevelSoundEvent.AtPosition> oreille = e -> {
            if (e.getSound() != null && e.getSound().value() == BruitagesRacines.TROUVAILLE_FANFARE.get() && e.getPosition().closerThan(ici, 3)) {
                pourTous.incrementAndGet();
            }
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, oreille);
        ServerPlayer a = joueur(aide, "Son_A"), b = joueur(aide, "Son_B");
        marque(aide, "essai_son");
        aide.startSequence()
                .thenExecute(() -> {
                    clic(aide, a);
                    clic(aide, b);
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    aide.assertTrue(pourTous.get() == 0, pourTous.get() + " fanfare(s) pour tout le monde sur un coffre par joueur");
                    aide.setBlock(COFFRE, Blocks.AIR);
                    poser(aide, "donjon:coffre_racines", "");
                    clic(aide, a);
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    aide.assertTrue(pourTous.get() == 1, pourTous.get() + " fanfare(s) pour tout le monde sur un coffre sans marque, au lieu de 1");
                    NeoForge.EVENT_BUS.unregister(oreille);
                }).thenSucceed();
    }

    // ------------------------------------------------------------------ sans la marque, rien ne change

    /** Cles, cape, paravoile : le premier joueur vide le coffre, le deuxieme est refuse pendant la scene et n'a rien apres ; accroupi, on ouvre normalement. */
    @GameTest(template = "vide", timeoutTicks = 200)
    public static void sansMarqueCommeAvant(GameTestHelper aide) {
        BaseContainerBlockEntity coffre = poser(aide, "donjon:coffre_racines", "");
        ServerPlayer a = joueur(aide, "Sans_A"), b = joueur(aide, "Sans_B");
        b.setShiftKeyDown(true);
        aide.assertTrue(!clic(aide, b), "accroupi, un coffre sans marque ne s'ouvre plus normalement");
        b.setShiftKeyDown(false);
        aide.startSequence()
                .thenExecute(() -> {
                    aide.assertTrue(clic(aide, a) && Trouvaille.enCours(a), "la scene ne joue plus sans la marque");
                    aide.assertTrue(clic(aide, b) && !Trouvaille.enCours(b), "deux scenes jouent sur un coffre sans marque");
                })
                .thenIdle(SCENE).thenExecute(() -> {
                    verifier(aide, a, 1);
                    verifier(aide, b, 0);
                    aide.assertTrue(coffre.isEmpty(), "le coffre sans marque garde son contenu (le donjon 2 attend que la cape quitte le casier)");
                    aide.assertTrue(coffre.getPersistentData().getBoolean("trouvee"), "le coffre sans marque n'est plus note trouve");
                    aide.assertTrue(!clic(aide, b), "un coffre deja trouve ne s'ouvre plus normalement");
                }).thenSucceed();
    }
}
