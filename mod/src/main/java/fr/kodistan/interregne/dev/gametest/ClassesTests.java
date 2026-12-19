package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.network.ClasseEtatPayload;
import fr.kodistan.interregne.network.ClasseGuideVuPayload;
import fr.kodistan.interregne.network.ClasseReponsePayload;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;
import fr.kodistan.interregne.rpg.classes.ClassesData;
import fr.kodistan.interregne.rpg.classes.ClassesServeur;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The class screen's free outfit (contrat-lot1): given once whatever the client sends or does (two packets, two
 * classes, reconnection, death, unknown id), refused in an arena with nothing used up, owed and never dropped when the
 * inventory is full, and each class's exact kit. The choice is called the way the packet handler does, on the server
 * thread.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ClassesTests
{
    private static final String BATCH = "classes";

    private ClassesTests()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Helpers

    private static Item item(final String id)
    {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR);
    }

    private static int count(final Player player, final String id)
    {
        final Item item = item(id);
        final Inventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++)
        {
            final ItemStack stack = inv.getItem(i);
            if (stack.is(item))
            {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** Every kit item the player carries, all classes together. */
    private static int kitCarried(final Player player)
    {
        final List<String> ids = new ArrayList<>();
        for (final ClasseRpg c : ClasseRpg.values())
        {
            for (final String id : c.kitIds())
            {
                if (!ids.contains(id) && !id.equals("minecraft:arrow"))
                {
                    ids.add(id);
                }
            }
        }
        int n = 0;
        for (final String id : ids)
        {
            n += count(player, id);
        }
        return n;
    }

    private static ClassesData.Entree entree(final ServerPlayer player)
    {
        return ClassesData.get(player.server).de(player.getUUID());
    }

    private static int du(final ServerPlayer player)
    {
        return entree(player).du().size();
    }

    /** Kit items lying on the ground anywhere near the player. */
    private static int auSol(final ServerPlayer player)
    {
        return player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(48),
          e -> BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getNamespace().equals("wizards")).size();
    }

    private static void setArena(final ServerPlayer player, final boolean in)
    {
        final CompoundTag data = player.getPersistentData();
        final CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (in)
        {
            persisted.putUUID(ArenaSessions.GAME, UUID.randomUUID());
        }
        else
        {
            persisted.remove(ArenaSessions.GAME);
        }
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void fillInventory(final ServerPlayer player)
    {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        for (int i = 0; i < player.getInventory().items.size(); i++)
        {
            player.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Once

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesDeuxPaquetsDonnentUneFois(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final ClasseReponsePayload premier = ClassesServeur.choisir(player, "guerrier");
        final ClasseReponsePayload second = ClassesServeur.choisir(player, "guerrier");
        helper.assertTrue(premier.ok() && premier.refus().isEmpty(), "premier choix refusé : " + premier);
        helper.assertTrue(!second.ok() && ClassesServeur.REFUS_DEJA.equals(second.refus()), "second paquet accepté : " + second);
        helper.assertTrue(count(player, "rogues:iron_double_axe") == 1, "haches : " + count(player, "rogues:iron_double_axe"));
        helper.assertTrue(kitCarried(player) == 5, "objets du kit portés : " + kitCarried(player));
        helper.assertTrue("guerrier".equals(entree(player).classe()), "classe non enregistrée");
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesDeuxClassesDifferentes(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        helper.assertTrue(ClassesServeur.choisir(player, "arcane").ok(), "arcane refusé");
        final ClasseReponsePayload feu = ClassesServeur.choisir(player, "feu");
        helper.assertTrue(!feu.ok() && ClassesServeur.REFUS_DEJA.equals(feu.refus()), "deuxième classe accordée : " + feu);
        helper.assertTrue(count(player, "wizards:wand_fire") == 0, "baguette de feu donnée");
        helper.assertTrue(count(player, "wizards:wand_arcane") == 1, "baguette arcanique : " + count(player, "wizards:wand_arcane"));
        helper.assertTrue(kitCarried(player) == 5, "objets du kit portés : " + kitCarried(player));
        helper.assertTrue("arcane".equals(entree(player).classe()), "classe écrasée : " + entree(player).classe());
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesReconnexionNeRedonneRien(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer first = ArenaSessionTests.join(helper, profile);
        helper.assertTrue(ClassesServeur.choisir(first, "paladin").ok(), "paladin refusé");
        helper.assertTrue(kitCarried(first) == 5, "kit incomplet : " + kitCarried(first));
        ArenaSessionTests.leave(first);
        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        helper.assertTrue(kitCarried(back) == 5, "après reconnexion, objets du kit : " + kitCarried(back));
        helper.assertTrue(du(back) == 0, "un dû est apparu");
        helper.assertTrue(!ClassesServeur.choisir(back, "paladin").ok(), "le don a recommencé après reconnexion");
        helper.assertTrue(kitCarried(back) == 5, "objets du kit après second choix : " + kitCarried(back));
        helper.assertTrue("paladin".equals(ClassesServeur.etat(back).recue()), "état perdu à la reconnexion");
        ArenaSessionTests.leave(back);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesMortNeRedonneRien(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        helper.assertTrue(ClassesServeur.choisir(player, "pretre").ok(), "prêtre refusé");
        final int avant = kitCarried(player);
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        helper.assertTrue(player.isDeadOrDying(), "la mort n'a pas eu lieu");
        final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        respawned.connection.player = respawned;
        helper.assertTrue(ClassesServeur.livrer(respawned) == 0 && du(respawned) == 0, "un dû est apparu après la mort");
        helper.assertTrue(!ClassesServeur.choisir(respawned, "pretre").ok(), "le don a recommencé après la mort");
        helper.assertTrue(kitCarried(respawned) <= avant, "objets du kit en plus après la mort : " + kitCarried(respawned));
        ArenaSessionTests.leave(respawned);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesIdInconnu(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        for (final String id : new String[] {"nimporte", "", "ARCANE", "arcane "})
        {
            final ClasseReponsePayload r = ClassesServeur.choisir(player, id);
            helper.assertTrue(!r.ok() && ClassesServeur.REFUS_INCONNUE.equals(r.refus()), "id « " + id + " » : " + r);
        }
        helper.assertTrue(entree(player).classe() == null && du(player) == 0 && kitCarried(player) == 0, "un id inconnu a consommé le don");
        helper.assertTrue(ClassesServeur.choisir(player, "givre").ok(), "le vrai choix est refusé après des ids inconnus");
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Refusals

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesRefusEnAreneSansRienConsommer(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        setArena(player, true);
        final ClasseReponsePayload r = ClassesServeur.choisir(player, "voleur");
        setArena(player, false);
        helper.assertTrue(!r.ok() && ClassesServeur.REFUS_ARENE.equals(r.refus()), "pas de refus en arène : " + r);
        helper.assertTrue(entree(player).classe() == null && du(player) == 0 && kitCarried(player) == 0, "le refus a consommé le don");
        helper.assertTrue(ClassesServeur.choisir(player, "voleur").ok(), "don impossible une fois sorti de l'arène");
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesRefusMortEtSpectateur(final GameTestHelper helper)
    {
        final ServerPlayer player = ArenaSessionTests.player(helper);
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        final ClasseReponsePayload spectateur = ClassesServeur.choisir(player, "archer");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        helper.assertTrue(!spectateur.ok() && ClassesServeur.REFUS_SPECTATEUR.equals(spectateur.refus()), "spectateur : " + spectateur);
        player.hurt(player.damageSources().fellOutOfWorld(), 1000);
        final ClasseReponsePayload mort = ClassesServeur.choisir(player, "archer");
        helper.assertTrue(!mort.ok() && ClassesServeur.REFUS_MORT.equals(mort.refus()), "mort : " + mort);
        helper.assertTrue(entree(player).classe() == null, "un refus a consommé le don");
        final ServerPlayer respawned = player.server.getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        respawned.connection.player = respawned;
        helper.assertTrue(ClassesServeur.choisir(respawned, "archer").ok(), "don impossible après réapparition");
        ArenaSessionTests.leave(respawned);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Full inventory

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 300)
    public static void classesInventairePleinRienAuSol(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        fillInventory(player);
        final ClasseReponsePayload r = ClassesServeur.choisir(player, "arcane");
        helper.assertTrue(r.ok(), "choix refusé avec un inventaire plein : " + r);
        helper.assertTrue(du(player) == 5, "dû : " + du(player));
        helper.assertTrue(kitCarried(player) == 0, "objets donnés sans place : " + kitCarried(player));
        helper.assertTrue(auSol(player) == 0, "objets au sol : " + auSol(player));

        // Room comes back: delivered at once by an explicit call
        player.getInventory().items.set(0, ItemStack.EMPTY);
        helper.assertTrue(ClassesServeur.livrer(player) == 4, "dû après une place libre : " + du(player));
        helper.assertTrue(kitCarried(player) == 1, "objets du kit après une place libre : " + kitCarried(player));

        // Room freed, then gone before any tick: the login delivers
        player.getInventory().items.set(1, ItemStack.EMPTY);
        ArenaSessionTests.leave(player);
        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        helper.assertTrue(du(back) == 3, "dû après reconnexion : " + du(back));
        helper.assertTrue(kitCarried(back) == 2, "objets du kit après reconnexion : " + kitCarried(back));

        // Room again: the slow tick delivers the rest
        for (int i = 2; i < 5; i++)
        {
            back.getInventory().items.set(i, ItemStack.EMPTY);
        }
        helper.succeedWhen(() -> {
            helper.assertTrue(du(back) == 0, "dû non livré par le tick : " + du(back));
            helper.assertTrue(kitCarried(back) == 5, "objets du kit à la fin : " + kitCarried(back));
            helper.assertTrue(auSol(back) == 0, "objets au sol à la fin : " + auSol(back));
            helper.assertTrue(back.getItemBySlot(EquipmentSlot.HEAD).is(Items.LEATHER_HELMET), "armure portée remplacée");
            ArenaSessionTests.leave(back);
        });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Kits and state

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesKitExactDeChaqueClasse(final GameTestHelper helper)
    {
        final EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (final ClasseRpg classe : ClasseRpg.values())
        {
            final List<ItemStack> kit = classe.kit();
            final int attendu = classe == ClasseRpg.VOLEUR || classe == ClasseRpg.ARCHER ? 6 : 5;
            helper.assertTrue(kit.size() == attendu, classe.id + " : " + kit.size() + " piles");
            for (final ItemStack stack : kit)
            {
                helper.assertTrue(!stack.isEmpty(), classe.id + " : objet absent du jeu dans " + classe.kitIds());
            }
            final ServerPlayer player = ArenaSessionTests.player(helper);
            helper.assertTrue(ClassesServeur.choisir(player, classe.id).ok(), classe.id + " refusé");
            for (int i = 0; i < 4; i++)
            {
                final String id = classe.armure + "_" + ClasseRpg.PIECES.get(i);
                helper.assertTrue(player.getItemBySlot(slots[i]).is(item(id)), classe.id + " : " + id + " pas porté, trouvé " + player.getItemBySlot(slots[i]));
            }
            helper.assertTrue(count(player, classe.arme) == classe.nbArmes, classe.id + " : " + count(player, classe.arme) + " × " + classe.arme);
            helper.assertTrue(count(player, "minecraft:arrow") == classe.fleches, classe.id + " : " + count(player, "minecraft:arrow") + " flèches");
            helper.assertTrue(du(player) == 0, classe.id + " : dû " + du(player));
            ArenaSessionTests.leave(player);
        }
        helper.assertTrue(ClasseRpg.VOLEUR.nbArmes == 2 && ClasseRpg.ARCHER.fleches == 64, "voleur 2 dagues, archer 64 flèches");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesPlusTardEtSynchro(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final List<CustomPacketPayload> recus = new ArrayList<>();
        ClassesServeur.envoiPourTest = (p, payload) -> {
            if (p.getUUID().equals(profile.getId()))
            {
                recus.add(payload);
                return true;
            }
            return false;
        };
        try
        {
            final ServerPlayer player = ArenaSessionTests.join(helper, profile);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("", false, false, false)), "pas d'état à la connexion : " + recus);
            ClassesServeur.plusTard(player);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("", true, false, false)), "« Plus tard » non renvoyé : " + recus);
            ArenaSessionTests.leave(player);
            recus.clear();
            final ServerPlayer back = ArenaSessionTests.join(helper, profile);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("", true, false, false)), "« Plus tard » perdu à la reconnexion : " + recus);
            ClassesServeur.choisir(back, "feu");
            helper.assertTrue(recus.contains(new ClasseReponsePayload(true, "feu", "")), "pas de réponse : " + recus);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("feu", false, false, false)), "état après le don : " + recus);
            ClassesServeur.plusTard(back);
            helper.assertTrue(ClassesServeur.etat(back).equals(new ClasseEtatPayload("feu", false, false, false)), "« Plus tard » après le don : " + ClassesServeur.etat(back));
            ArenaSessionTests.leave(back);
        }
        finally
        {
            ClassesServeur.envoiPourTest = null;
        }
        helper.succeed();
    }

    /**
     * The skill tree's bubbles dismissed for good (« Compris », « Ta voie est ouverte ») come back with the state after a
     * reconnection, and survive a restart (the SavedData written then read back).
     */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void classesGuideVuPersiste(final GameTestHelper helper)
    {
        final GameProfile profile = ArenaSessionTests.profile();
        final List<CustomPacketPayload> recus = new ArrayList<>();
        ClassesServeur.envoiPourTest = (p, payload) -> {
            if (p.getUUID().equals(profile.getId()))
            {
                recus.add(payload);
                return true;
            }
            return false;
        };
        try
        {
            final ServerPlayer player = ArenaSessionTests.join(helper, profile);
            ClassesServeur.plusTard(player);
            ClassesServeur.guideVu(player, ClasseGuideVuPayload.TARD_COMPRIS);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("", true, true, false)), "« Compris » non renvoyé : " + recus);
            ArenaSessionTests.leave(player);
            recus.clear();
            final ServerPlayer back = ArenaSessionTests.join(helper, profile);
            helper.assertTrue(recus.contains(new ClasseEtatPayload("", true, true, false)), "« Compris » perdu à la reconnexion : " + recus);
            ClassesServeur.choisir(back, "feu");
            ClassesServeur.guideVu(back, ClasseGuideVuPayload.OUVERTE_VUE);
            helper.assertTrue(ClassesServeur.etat(back).equals(new ClasseEtatPayload("feu", false, true, true)), "voie ouverte vue : " + ClassesServeur.etat(back));

            final ClassesData data = ClassesData.get(back.server);
            final CompoundTag disque = data.save(new CompoundTag(), back.server.registryAccess());
            final ClassesData.Entree relue = ClassesData.load(disque, back.server.registryAccess()).si(back.getUUID());
            helper.assertTrue(relue != null && relue.tardCompris() && relue.ouverteVue(), "drapeaux perdus au redémarrage : " + disque);
            data.oublier(back.getUUID());
            ArenaSessionTests.leave(back);
        }
        finally
        {
            ClassesServeur.envoiPourTest = null;
        }
        helper.succeed();
    }
}
