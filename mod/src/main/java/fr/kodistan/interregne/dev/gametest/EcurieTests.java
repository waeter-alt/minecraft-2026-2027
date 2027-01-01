package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopCatalog;
import fr.kodistan.interregne.cite.shop.ShopCatalogs;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.ecurie.EcurieData;
import fr.kodistan.interregne.ecurie.EcurieStatePayload;
import fr.kodistan.interregne.ecurie.EcurieService;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.MontureEntites;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.PremierCheval;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import icy.betterhorses.net.IHorseData;
import icy.betterhorses.net.IcysBetterHorses;
import icy.betterhorses.net.inventory.GearSlot;
import icy.betterhorses.net.registry.BhContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

import java.util.List;
import java.util.UUID;

/**
 * The players' horses on a real server with Icy's Better Horses: what a purchase costs and refuses, the whistle that never
 * leaves two bodies, the fall that ends in a rest, the care, the looks and the resale.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcurieTests
{
    private static final String BATCH = "ecurie";

    private EcurieTests()
    {
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new net.minecraft.gametest.framework.GameTestAssertException(what);
        }
    }

    private static void refuse(final String refus, final String contient)
    {
        check(refus != null && refus.contains(contient), "refus attendu « " + contient + " », obtenu " + refus);
    }

    /** A real player (a FakePlayer rides nothing) on a stone floor, with this much money. */
    private static ServerPlayer joueur(final GameTestHelper helper, final long argent)
    {
        for (int x = 0; x < 16; x++)
        {
            for (int z = 0; z < 16; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y < 5; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        final ServerPlayer player = ArenaSessionTests.player(helper);
        final Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 1, 8)));
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
        player.getInventory().clearContent();
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), argent, stack -> helper.fail("the starting purse overflowed"));
        return player;
    }

    private static long bourse(final ServerPlayer player)
    {
        return Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
    }

    private static Monture achete(final ServerPlayer player, final Race race, final Style style)
    {
        final Montures.Achat achat = Montures.acheter(player, race, style, Ecuries.total(race, style, ecurie(player).cadeau()));
        check(achat.refus() == null, "achat refusé : " + achat.refus());
        return achat.monture();
    }

    private static EcurieData.Ecurie ecurie(final ServerPlayer player)
    {
        return EcurieData.get(player.server).de(player.getUUID());
    }

    private static AbstractHorse corps(final ServerPlayer player, final Monture monture)
    {
        final AbstractHorse horse = Montures.trouver(player.server, monture);
        check(horse != null, monture.nom() + " n'est pas dans le monde");
        return horse;
    }

    private static void finir(final GameTestHelper helper, final ServerPlayer player)
    {
        for (final Monture monture : ecurie(player).montures())
        {
            final AbstractHorse horse = Montures.trouver(player.server, monture);
            if (horse != null)
            {
                horse.discard();
            }
        }
        ArenaSessionTests.leave(player);
        helper.succeed();
    }

    @GameTest(template = "empty_large", batch = BATCH)
    public static void unAchatPrendSonPrixEtRemplitUnBox(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 6_000);
        final Style style = Style.neuf(Race.ANDALOU).robe("azabache").armure("gold").tapis("purple").banniere(true).nom("Tempête");
        refuse(Montures.acheter(player, Race.ANDALOU, style, 1).refus(), "prix");
        check(bourse(player) == 6_000, "un achat refusé ne coûte rien");
        final Monture tempete = achete(player, Race.ANDALOU, style);
        check(bourse(player) == 6_000 - 2_800 - 300, "bourse après l'achat : " + bourse(player));
        check(tempete.nom().equals("Tempête") && tempete.style().armure().equals("gold") && tempete.style().tapis().equals("purple"), "style gardé : " + tempete.style());
        check(!tempete.style().banniere(), "pas de bannière sans ville");
        check(ecurie(player).active() == tempete, "le premier cheval devient la monture");
        check(Montures.trouver(player.server, tempete) == null, "il attend au box");
        refuse(Montures.acheter(player, Race.FRISON, Style.neuf(Race.FRISON), 5_000).refus(), "Couronnes");
        achete(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS));
        achete(player, Race.APPALOOSA, Style.neuf(Race.APPALOOSA));
        refuse(Montures.acheter(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS), 500).refus(), "pleins");
        check(bourse(player) == 1_300, "bourse à la fin : " + bourse(player));
        finir(helper, player);
    }

    @GameTest(template = "empty_large", batch = BATCH)
    public static void lePremierChevalEstOffertUneFois(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 0);
        check(Montures.offrirPremier(player) && ecurie(player).cadeau(), "cadeau donné");
        final Monture caramel = achete(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS).nom("Caramel"));
        check(caramel.offert && !ecurie(player).cadeau(), "cadeau pris");
        check(!Montures.offrirPremier(player), "jamais deux cadeaux");
        refuse(Montures.revendre(player, caramel.id), "ne se revend pas");
        finir(helper, player);
    }

    /** The tutorial's stop: the gift comes by itself, and nobody who had it, or rode already, is asked again. */
    @GameTest(template = "empty_large", batch = BATCH)
    public static void letapeDuTutoSuitLeCadeau(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 0);
        check(PremierCheval.etape(player) == PremierCheval.PARLER && ecurie(player).cadeau(), "le cadeau attend chez le marchand");
        final Monture caramel = achete(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS).nom("Caramel"));
        check(PremierCheval.etape(player) == PremierCheval.MONTER, "il reste à monter");
        check(Montures.appeler(player) == null, "appelé");
        check(player.startRiding(corps(player, caramel), true), "en selle");
        check(PremierCheval.etape(player) == PremierCheval.RIEN, "étape finie");
        player.stopRiding();
        check(PremierCheval.etape(player) == PremierCheval.RIEN, "et elle ne revient pas");
        finir(helper, player);
    }

    /** The wheel opens in the saddle: what is chosen there holds after the dismount; without a choice, the horse mod's own order. */
    @GameTest(template = "empty_large", batch = BATCH)
    public static void unOrdreDonneEnSelleTientALaDescente(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 0);
        check(Montures.offrirPremier(player), "cadeau donné");
        final Monture caramel = achete(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS).nom("Caramel"));
        check(Montures.appeler(player) == null, "appelé");
        final AbstractHorse corps = corps(player, caramel);
        check(player.startRiding(corps, true), "en selle");
        IcysBetterHorses.handleRadialCommand(player, corps.getId(), BhContent.COMMAND_STAY.getKey());
        player.stopRiding();
        check(IHorseData.of(corps).bh_getCommand().equals(BhContent.COMMAND_STAY.getKey()), "il reste : " + IHorseData.of(corps).bh_getCommand());
        check(player.startRiding(corps, true), "de nouveau en selle");
        player.stopRiding();
        check(IHorseData.of(corps).bh_getCommand().equals(BhContent.COMMAND_WANDER.getKey()), "sans choix : " + IHorseData.of(corps).bh_getCommand());
        finir(helper, player);
    }

    /**
     * The far body must stay in the world: teleported into a chunk whose entities are not shown, the level no longer finds
     * it by its UUID but still knows that UUID, so the whistle builds a new body that the level refuses (2026-12-22, « le
     * sifflet répond de loin » now and then, depending on whether a neighbouring test had loaded that chunk). Its chunk is
     * forced and awaited first, in real time as {@code ArenaPickupTests.whenLoaded} does.
     */
    @GameTest(template = "empty_large", batch = BATCH, timeoutTicks = 400)
    public static void leSiffletNeLaisseQuUnCorps(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 10_000);
        final BlockPos loin = player.blockPosition().offset(60, 0, 0);
        final net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(loin);
        // Let go after only if forced here: that chunk may hold another test's structure, forced by the framework, and a
        // test whose chunks stop ticking before it starts never times out (2026-12-22, the whole run hung on it)
        final boolean dejaForce = helper.getLevel().getForcedChunks().contains(chunk.toLong());
        ArenaPickupTests.whenLoaded(helper, helper.getLevel(), loin, 200, () -> {
            try
            {
                siffletDeLoin(helper, player, loin);
            }
            finally
            {
                if (!dejaForce)
                {
                    helper.getLevel().setChunkForced(chunk.x, chunk.z, false);
                }
            }
        });
    }

    private static void siffletDeLoin(final GameTestHelper helper, final ServerPlayer player, final BlockPos loin)
    {
        refuse(Montures.appeler(player), "pas encore de monture");
        final Monture comete = achete(player, Race.PURSANG, Style.neuf(Race.PURSANG).robe("red").nom("Comète"));
        check(Montures.appeler(player) == null, "le sifflet répond");
        final AbstractHorse premier = corps(player, comete);
        check(premier.distanceTo(player) < 16, "à côté de son cavalier");
        check(premier.isSaddled() && premier.isTamed() && player.getUUID().equals(premier.getOwnerUUID()), "sellé, dressé, à lui");
        check(Math.abs(premier.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 14.2 / 43.2) < 1e-6 && premier.getMaxHealth() == 18, "ses nombres");
        MontureEntites.lien(premier, 57);

        // Far away: the one that comes is another body, and the first is gone
        final CompoundTag copie = new CompoundTag();
        check(premier.save(copie), "copie du corps");
        premier.teleportTo(loin.getX() + 0.5, premier.getY(), loin.getZ() + 0.5);
        check(Montures.trouver(player.server, comete) == premier && premier.distanceTo(player) > 32, "le premier corps, au loin, est toujours dans le monde");
        final String deLoin = Montures.appeler(player);
        check(deLoin == null, "le sifflet répond de loin : " + deLoin);
        final AbstractHorse second = corps(player, comete);
        check(second != premier && premier.isRemoved() && second.distanceTo(player) < 16, "un seul corps, près du joueur");
        check(MontureEntites.lien(second) == 57, "le lien suit : " + MontureEntites.lien(second));

        // The old body comes back with its chunk
        second.discard();
        final net.minecraft.world.entity.Entity vieux = net.minecraft.world.entity.EntityType.loadEntityRecursive(copie, helper.getLevel(), e -> e);
        check(vieux != null && !helper.getLevel().addFreshEntity(vieux), "une vieille copie n'entre pas");

        // Riding it out, then taking another: the first goes back to its box
        check(Montures.partir(player, comete.id, h -> null, 0) == null && player.getVehicle() == corps(player, comete), "départ en selle");
        final Monture autre = achete(player, Race.ISLANDAIS, Style.neuf(Race.ISLANDAIS));
        check(Montures.choisir(player, autre.id) == null && Montures.trouver(player.server, comete) == null && !player.isPassenger(), "une seule monture dehors");
        finir(helper, player);
    }

    /** The town hall founded from the saddle is built around the horse. */
    @GameTest(template = "empty_large", batch = BATCH)
    public static void unChevalMureEstSortiSansMal(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 2_000);
        final Monture noisette = achete(player, Race.APPALOOSA, Style.neuf(Race.APPALOOSA));
        check(Montures.appeler(player) == null, "appelé");
        final AbstractHorse horse = corps(player, noisette);
        final BlockPos lieu = horse.blockPosition();
        final java.util.List<BlockPos> murs = new java.util.ArrayList<>();
        for (final BlockPos pos : BlockPos.betweenClosed(lieu.offset(-1, 0, -1), lieu.offset(1, 2, 1)))
        {
            if (helper.getLevel().getBlockState(pos).isAir())
            {
                murs.add(pos.immutable());
                helper.getLevel().setBlock(pos, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
            }
        }
        final float vie = horse.getHealth();
        horse.hurt(helper.getLevel().damageSources().inWall(), 5);
        check(horse.getHealth() == vie, "le mur l'a blessé");
        check(!horse.isRemoved() && helper.getLevel().noCollision(horse), "encore dans le mur en " + horse.blockPosition().toShortString());
        murs.forEach(pos -> helper.getLevel().setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2));
        finir(helper, player);
    }

    @GameTest(template = "empty_large", batch = BATCH)
    public static void unChevalNeMeurtPasIlSeRepose(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 2_000);
        final Monture noisette = achete(player, Race.APPALOOSA, Style.neuf(Race.APPALOOSA).armure("iron"));
        check(Montures.appeler(player) == null, "appelé");
        final AbstractHorse horse = corps(player, noisette);
        IHorseData.of(horse).bh_getChestContainer().setItem(0, new ItemStack(Items.DIAMOND, 5));
        horse.hurt(helper.getLevel().damageSources().genericKill(), 1_000);
        check(horse.isRemoved() && Montures.trouver(player.server, noisette) == null, "retiré du monde");
        check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(12)).isEmpty(), "rien ne tombe");
        final EcurieStatePayload.Vue vue = EcurieService.etat(player, EcurieStatePayload.Ecran.BOX, -1, null, null).vue(noisette.id);
        check(vue.repos().reste() > 590 && vue.repos().duree() == 600, "repos de dix minutes : " + vue.repos());
        refuse(Montures.appeler(player), "se repose");
        refuse(Montures.choisir(player, noisette.id), "se repose");
        final long avant = bourse(player);
        check(Montures.soigner(player, noisette.id) == null && bourse(player) == avant - Ecuries.SOIN, "soigné contre son prix");
        check(Montures.soigner(player, noisette.id) == null && bourse(player) == avant - Ecuries.SOIN, "soigner un cheval en forme ne coûte rien");
        check(Montures.appeler(player) == null, "il revient");
        final AbstractHorse gueri = corps(player, noisette);
        check(gueri.getHealth() == gueri.getMaxHealth() && gueri.getBodyArmorItem().is(Items.IRON_HORSE_ARMOR), "en pleine forme, avec son armure");
        check(IHorseData.of(gueri).bh_getChestContainer().getItem(0).getCount() == 5, "ses sacoches sont pleines");
        finir(helper, player);
    }

    @GameTest(template = "empty_large", batch = BATCH)
    public static void apparenceEtRevente(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 3_000);
        final Monture tonnerre = achete(player, Race.BELGE, Style.neuf(Race.BELGE));
        final Style fer = tonnerre.style().armure("iron").nom("Tonnerre");
        refuse(Montures.changerStyle(player, tonnerre.id, fer, 0), "prix");
        check(Montures.changerStyle(player, tonnerre.id, fer, 200) == null && bourse(player) == 1_300, "l'armure se paie : " + bourse(player));
        check(Montures.changerStyle(player, tonnerre.id, tonnerre.style().robe("sabino"), 0) == null && bourse(player) == 1_300, "la robe est gratuite, l'armure est à lui");
        check(tonnerre.nom().equals("Tonnerre") && tonnerre.style().robe().equals("sabino"), "style : " + tonnerre.style());

        check(Montures.appeler(player) == null, "appelé");
        IHorseData.of(corps(player, tonnerre)).bh_getChestContainer().setItem(3, new ItemStack(Items.EMERALD, 7));
        refuse(Montures.changerStyle(player, tonnerre.id, tonnerre.style().sacoches(false), 0), "sacoches");
        check(Montures.revendre(player, tonnerre.id) == null, "revendu");
        check(bourse(player) == 1_300 + 750, "moitié du prix du cheval : " + bourse(player));
        check(player.getInventory().countItem(Items.EMERALD) == 7, "le contenu des sacoches est rendu");
        check(ecurie(player).montures().isEmpty() && ecurie(player).active() == null, "box vide");
        refuse(Montures.revendre(player, tonnerre.id), "plus à toi");
        finir(helper, player);
    }

    @GameTest(template = "empty_large", batch = BATCH)
    public static void leLienPlafonneAQuinzePourCent(final GameTestHelper helper)
    {
        final AbstractHorse horse = MontureEntites.creer(helper.getLevel(), Race.ARABE);
        check(horse != null, "cheval créé");
        MontureEntites.seller(horse, UUID.randomUUID());
        final double base = horse.getAttributeValue(Attributes.MOVEMENT_SPEED);
        MontureEntites.lien(horse, 100);
        final double gain = horse.getAttributeValue(Attributes.MOVEMENT_SPEED) / base;
        check(Math.abs(gain - 1.15) < 1e-6, "gain au lien 100 : " + gain);
        MontureEntites.oublier(horse);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void chaqueRobeExisteDansLeMod(final GameTestHelper helper)
    {
        for (final Race race : Race.values())
        {
            final AbstractHorse horse = MontureEntites.creer(helper.getLevel(), race);
            check(horse instanceof icy.betterhorses.net.entity.BhBreedHorse, race + " n'existe pas dans le mod");
            final List<String> robes = ((icy.betterhorses.net.entity.BhBreedHorse) horse).bhCoatSet().coatIds();
            for (final Race.Robe robe : race.robes)
            {
                check(robes.contains(robe.id()), race + " : robe inconnue " + robe.id() + " parmi " + robes);
            }
        }
        helper.succeed();
    }

    /** Every article of the saddler, on a horse bought from us. */
    @GameTest(template = "empty_large", batch = BATCH)
    public static void chaqueArticleDuSellierSertAUnChevalAchete(final GameTestHelper helper)
    {
        final ShopCatalog catalogue = ShopCatalogs.get(SudShops.STABLE);
        check(catalogue != null && catalogue.displayName().equals("Sellier") && catalogue.offers().size() == 11, "le catalogue du sellier est entier");
        for (final ShopCatalog.Offer offre : catalogue.offers())
        {
            check(offre.category().equals("Divers") || !ShopBehaviour.of(SudShops.STABLE).detail(null, null, offre).isEmpty(), "sans description : " + offre.item());
        }
        final ItemStack fer = catalogue.offers().get(0).item();
        final ItemStack givre = catalogue.offers().get(1).item();
        final ItemStack trousse = catalogue.offers().get(2).item();
        final ItemStack harnais = catalogue.offers().get(3).item();
        final ItemStack cartouche = catalogue.offers().get(4).item();
        final ServerPlayer player = joueur(helper, 3_000);
        final Monture monture = achete(player, Race.ANDALOU, Style.neuf(Race.ANDALOU));
        check(Montures.appeler(player) == null, "appelé");
        final AbstractHorse horse = corps(player, monture);
        final net.minecraft.world.SimpleContainer gear = IHorseData.of(horse).bh_getGearContainer();
        check(GearSlot.HOOVES.accepts(fer) && GearSlot.HOOVES.accepts(givre) && GearSlot.MEDKIT.accepts(trousse), "emplacements ouverts");

        // Horseshoe: a twelve-block fall hurts less
        horse.causeFallDamage(12, 1, horse.damageSources().fall());
        final float nu = horse.getMaxHealth() - horse.getHealth();
        horse.setHealth(horse.getMaxHealth());
        horse.invulnerableTime = 0;
        gear.setItem(GearSlot.HOOVES.ordinal(), fer.copy());
        horse.causeFallDamage(12, 1, horse.damageSources().fall());
        final float ferre = horse.getMaxHealth() - horse.getHealth();
        check(nu > 0 && ferre < nu, "chute : " + nu + " sans fer, " + ferre + " avec");

        // Food
        for (int i = 5; i <= 7; i++)
        {
            horse.setHealth(2);
            player.setItemInHand(InteractionHand.MAIN_HAND, catalogue.offers().get(i).item().copy());
            horse.mobInteract(player, InteractionHand.MAIN_HAND);
            check(horse.getHealth() - 2 == (i == 5 ? Math.min(20, horse.getMaxHealth() - 2) : 3) && !horse.isInLove(), "nourri de " + catalogue.offers().get(i).item() + " : " + horse.getHealth());
            player.stopRiding();
        }

        // Medkit: spent under half health
        horse.setHealth(horse.getMaxHealth());
        horse.invulnerableTime = 0;
        gear.setItem(GearSlot.MEDKIT.ordinal(), trousse.copy());
        horse.hurt(horse.damageSources().generic(), horse.getMaxHealth() * 0.6F);
        check(gear.getItem(GearSlot.MEDKIT.ordinal()).isEmpty() && horse.hasEffect(MobEffects.REGENERATION), "trousse utilisée");

        // Harness: fitted by hand, kept through the box; refuelled on an anvil
        player.setItemInHand(InteractionHand.MAIN_HAND, harnais.copy());
        horse.mobInteract(player, InteractionHand.MAIN_HAND);
        check(gear.getItem(GearSlot.STABILIZER.ordinal()).is(harnais.getItem()) && player.getMainHandItem().isEmpty(), "harnais posé d'un clic");
        check(!horse.causeFallDamage(30, 1, horse.damageSources().fall()) || IHorseData.of(horse).bh_hasStabilizerItem(), "harnais reconnu");
        final net.minecraft.world.inventory.AnvilMenu enclume = new net.minecraft.world.inventory.AnvilMenu(0, player.getInventory());
        final ItemStack use = harnais.copy();
        use.setDamageValue(use.getMaxDamage() - 1);
        enclume.getSlot(0).set(use);
        enclume.getSlot(1).set(cartouche.copy());
        check(enclume.getSlot(2).getItem().getDamageValue() == use.getMaxDamage() - 1 - use.getMaxDamage() * 4 / 5, "cartouche : " + enclume.getSlot(2).getItem());

        // Frost horseshoe: water freezes under the hooves
        gear.setItem(GearSlot.HOOVES.ordinal(), givre.copy());
        horse.setHealth(horse.getMaxHealth());
        final BlockPos eau = horse.blockPosition().below().east();
        helper.getLevel().setBlockAndUpdate(eau, Blocks.WATER.defaultBlockState());
        helper.succeedWhen(() -> {
            check(helper.getLevel().getBlockState(eau).is(Blocks.FROSTED_ICE), "l'eau gèle");
            helper.getLevel().setBlockAndUpdate(eau, Blocks.STONE.defaultBlockState());
            check(Montures.revendre(player, monture.id) == null && player.getInventory().countItem(harnais.getItem()) == 1 && player.getInventory().countItem(fer.getItem()) == 1,
              "l'équipement est rendu à la revente");
            finir(helper, player);
        });
    }

    /** A city built before them: one dealer and one stable-master, each with his window, however often the stables load. */
    @GameTest(template = "empty_large", batch = BATCH)
    public static void unSeulDeChaquePnjAuxEcuries(final GameTestHelper helper)
    {
        final ServerPlayer player = joueur(helper, 0);
        final net.minecraft.server.level.ServerLevel level = helper.getLevel();
        final String base = "essai/ecuries-" + UUID.randomUUID() + "/";
        final BlockPos coin = helper.absolutePos(new BlockPos(3, 1, 3));
        final ShopkeeperEntity sellier = (ShopkeeperEntity) CiteSpawns.get(level.getServer()).apply(level,
          new Marker(Marker.Kind.PNJ, coin.getX(), coin.getY(), coin.getZ(), Direction.EAST, SudShops.STABLE, base + SudShops.STABLE), coin);
        for (int i = 0; i < 2; i++)
        {
            EcurieService.poserMarchand(level, sellier);
            EcurieService.poserPalefrenier(level, sellier);
        }
        final List<ShopkeeperEntity> tous = level.getEntitiesOfClass(ShopkeeperEntity.class, new AABB(coin).inflate(20), e -> e.citeKey().startsWith(base));
        final ShopkeeperEntity palefrenier = seul(tous, Ecuries.PALEFRENIER);
        check(tous.size() == 3 && seul(tous, SudShops.STABLE) == sellier && seul(tous, Ecuries.MARCHAND) != null, "trois PNJ : " + tous.size());
        check(palefrenier.blockPosition().equals(coin.offset(5, 0, 4)) && palefrenier.citeBaseYaw() == Direction.SOUTH.toYRot(), "palefrenier dehors, vers la rue : " + palefrenier.blockPosition());
        check(sellier.getCustomName().getString().equals("Sellier") && palefrenier.getCustomName().getString().equals("Palefrenier"), "noms");
        check(ShopBehaviour.of(Ecuries.PALEFRENIER).interact(player, palefrenier), "le palefrenier ouvre les box");
        check(!ShopBehaviour.of(SudShops.STABLE).interact(player, sellier), "le sellier ouvre sa boutique");

        // Saved under yesterday's name, read back under today's
        final CompoundTag tag = sellier.saveWithoutId(new CompoundTag());
        tag.putString("CustomName", "\"Palefrenier\"");
        sellier.load(tag);
        check(sellier.getCustomName().getString().equals("Sellier") && sellier.isCustomNameVisible(), "un ancien monde prend le nouveau nom");
        tag.putString("Vendeur", "passant");
        tag.putBoolean("CustomNameVisible", true);
        sellier.load(tag);
        check(sellier.anonyme() && !sellier.isCustomNameVisible(), "un passant n'affiche pas de nom");
        tous.forEach(net.minecraft.world.entity.Entity::discard);
        finir(helper, player);
    }

    private static ShopkeeperEntity seul(final List<ShopkeeperEntity> tous, final String id)
    {
        final List<ShopkeeperEntity> la = tous.stream().filter(e -> e.vendor().equals(id)).toList();
        check(la.size() == 1, la.size() + " × " + id);
        return la.getFirst();
    }
}
