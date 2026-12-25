package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.network.messages.client.OpenCantFoundColonyWarningMessage;
import com.minecolonies.core.network.messages.server.CreateColonyMessage;
import com.minecolonies.core.network.messages.server.GetColonyInfoMessage;
import com.minecolonies.core.placementhandlers.main.SurvivalHandler;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.colony.Fondation;
import fr.kodistan.interregne.colony.FondationLimites;
import fr.kodistan.interregne.mixin.CreateColonyMessageInvoker;
import fr.kodistan.interregne.mixin.GetColonyInfoMessageInvoker;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The imperial city's lands (cite.CiteGarde) and the founding rules around it (colony.Fondation), pretest-complet A and B.
 * Each test sets a small city far from everything (a 16 × 16 square at {@link #B}, so its lands reach {@code cite.marge} blocks beyond),
 * checks within the same tick, and puts the world's own zone back: the other tests of the batch never see it. Every refusal
 * is matched by a control outside the lands, or by the same act from an Intendant, which proves the check itself sees the
 * difference.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CiteGardeTests
{
    private static final String OW = "minecraft:overworld";
    /** Within MineColonies' 30 000 blocks of the world spawn (or it would refuse the founding itself), far from the other tests. */
    private static final BlockPos B = new BlockPos(12_000, 200, -12_000);
    private static final int HALF = 8;
    /** Outside the lands. */
    private static final BlockPos DEHORS = B.offset(400, 0, 0);
    private static final String PACK = "Medieval Spruce";
    private static final String TOWNHALL = "fundamentals/townhall1.blueprint";

    private CiteGardeTests()
    {
    }

    private interface Check
    {
        void run(ServerLevel level);
    }

    private static void avecCite(final GameTestHelper helper, final Check check)
    {
        final Empire empire = Empire.get(helper.getLevel().getServer());
        final CityZone avant = empire.cityZone();
        empire.setCityZone(CityZone.square(OW, B.getX(), B.getZ(), HALF));
        try
        {
            check.run(helper.getLevel());
        }
        finally
        {
            empire.setCityZone(avant);
        }
        helper.succeed();
    }

    /** A real server player on a connection that keeps what it is sent (payloads, chat lines), in no player list. */
    private static ServerPlayer joueur(final ServerLevel level, final String name, final List<Object> recus)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        final ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                if (packet instanceof final ClientboundCustomPayloadPacket custom)
                {
                    recus.add(custom.payload());
                }
                else if (packet instanceof final ClientboundSystemChatPacket chat)
                {
                    recus.add(chat.content().getString());
                }
            }
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static ServerPlayer joueur(final ServerLevel level, final String name)
    {
        return joueur(level, name, new ArrayList<>());
    }

    private static void sol(final ServerLevel level, final BlockPos centre)
    {
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                level.setBlock(centre.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 3);
                for (int dy = 0; dy < 4; dy++)
                {
                    level.setBlock(centre.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static void intendant(final ServerPlayer player, final boolean oui)
    {
        final Empire empire = Empire.get(player.getServer());
        if (oui)
        {
            empire.intendants().add(player.getUUID());
        }
        else
        {
            empire.intendants().remove(player.getUUID());
        }
    }

    private static BlockHitResult dessus(final BlockPos pos)
    {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
    }

    private static void check(final boolean ok, final String message)
    {
        if (!ok)
        {
            throw new GameTestAssertException(message);
        }
    }

    // --- The lands ---

    @GameTest(template = "empty")
    public static void breakAndPlaceAreForIntendantsOnly(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            for (final BlockPos centre : new BlockPos[] {B, DEHORS})
            {
                sol(level, centre);
            }
            final ServerPlayer joueur = joueur(level, "passant");
            joueur.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            final BlockPos pierre = B.offset(1, 0, 0);
            level.setBlock(pierre, Blocks.STONE.defaultBlockState(), 3);
            check(!joueur.gameMode.destroyBlock(pierre) && level.getBlockState(pierre).is(Blocks.STONE), "un passant a cassé un bloc de la cité");

            joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS));
            joueur.gameMode.useItemOn(joueur, level, joueur.getMainHandItem(), InteractionHand.MAIN_HAND, dessus(pierre));
            check(level.getBlockState(pierre.above()).isAir(), "un passant a posé un bloc dans la cité");

            // At the edge of the lands (cite.marge blocks out) and beyond
            final int marge = Config.CITE_MARGE.get();
            final BlockPos bord = B.offset(HALF + marge - 1, 0, 0);
            level.setBlock(bord, Blocks.STONE.defaultBlockState(), 3);
            check(!joueur.gameMode.destroyBlock(bord), "juste avant la marge de " + marge + " blocs, la protection tient encore");
            final BlockPos audela = B.offset(HALF + marge + 1, 0, 0);
            level.setBlock(audela, Blocks.STONE.defaultBlockState(), 3);
            check(joueur.gameMode.destroyBlock(audela), "juste après la marge, la casse est libre");

            final BlockPos dehors = DEHORS.offset(1, 0, 0);
            level.setBlock(dehors, Blocks.STONE.defaultBlockState(), 3);
            check(joueur.gameMode.destroyBlock(dehors), "témoin : hors de la cité la casse doit marcher");

            intendant(joueur, true);
            try
            {
                check(joueur.gameMode.destroyBlock(pierre), "un Intendant doit pouvoir casser dans la cité");
            }
            finally
            {
                intendant(joueur, false);
            }
            final ServerPlayer op = joueur(level, "createur");
            op.setGameMode(GameType.CREATIVE);
            check(!CiteGarde.libre(op), "un créatif non opérateur n'est pas libre dans la cité");
        });
    }

    @GameTest(template = "empty")
    public static void bucketsToolsAndTramplingAreRefused(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            sol(level, B);
            sol(level, DEHORS);
            final ServerPlayer joueur = joueur(level, "seau");
            joueur.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5, 0, 90);
            joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            check(joueur.gameMode.useItem(joueur, level, joueur.getMainHandItem(), InteractionHand.MAIN_HAND) == InteractionResult.FAIL,
              "le seau d'eau a servi dans la cité");
            check(joueur.getMainHandItem().is(Items.WATER_BUCKET), "le seau a été vidé dans la cité");

            final BlockPos terre = B.offset(2, -1, 0);
            level.setBlock(terre, Blocks.DIRT.defaultBlockState(), 3);
            joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_HOE));
            joueur.gameMode.useItemOn(joueur, level, joueur.getMainHandItem(), InteractionHand.MAIN_HAND, dessus(terre));
            check(level.getBlockState(terre).is(Blocks.DIRT), "la houe a labouré la cité");
            final BlockPos buche = B.offset(-2, 0, 0);
            level.setBlock(buche, Blocks.OAK_LOG.defaultBlockState(), 3);
            joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            joueur.gameMode.useItemOn(joueur, level, joueur.getMainHandItem(), InteractionHand.MAIN_HAND, dessus(buche));
            check(level.getBlockState(buche).is(Blocks.OAK_LOG), "la hache a écorcé une bûche de la cité");

            final BlockPos champ = B.offset(0, -1, 2);
            level.setBlock(champ, Blocks.FARMLAND.defaultBlockState(), 3);
            Blocks.FARMLAND.fallOn(level, level.getBlockState(champ), champ, joueur, 10f);
            check(level.getBlockState(champ).is(Blocks.FARMLAND), "un champ de la cité a été piétiné");
            final BlockPos temoin = DEHORS.offset(0, -1, 2);
            level.setBlock(temoin, Blocks.FARMLAND.defaultBlockState(), 3);
            joueur.moveTo(DEHORS.getX() + 0.5, DEHORS.getY(), DEHORS.getZ() + 2.5);
            Blocks.FARMLAND.fallOn(level, level.getBlockState(temoin), temoin, joueur, 10f);
            check(level.getBlockState(temoin).is(Blocks.DIRT), "témoin : hors de la cité le champ se piétine");

            final BlockPos lave = B.offset(0, 0, -2);
            level.setBlock(lave, Blocks.LAVA.defaultBlockState(), 3);
            final BlockState pierre = net.neoforged.neoforge.event.EventHooks.fireFluidPlaceBlockEvent(level, lave, lave, Blocks.COBBLESTONE.defaultBlockState());
            check(!pierre.is(Blocks.COBBLESTONE), "la lave et l'eau changent les blocs de la cité");
            level.setBlock(lave, Blocks.AIR.defaultBlockState(), 3);
        });
    }

    @GameTest(template = "empty")
    public static void decorContainersAreShutButDoorsAndModBlocksWork(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            sol(level, B);
            final ServerPlayer joueur = joueur(level, "curieux");
            joueur.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            final BlockPos tonneau = B.offset(1, 0, 0);
            level.setBlock(tonneau, Blocks.BARREL.defaultBlockState(), 3);
            check(joueur.gameMode.useItemOn(joueur, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(tonneau)) == InteractionResult.FAIL
                  && joueur.containerMenu == joueur.inventoryMenu, "un tonneau du décor s'est ouvert");

            final BlockPos pot = B.offset(-1, 0, 0);
            level.setBlock(pot, Blocks.POTTED_POPPY.defaultBlockState(), 3);
            joueur.gameMode.useItemOn(joueur, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(pot));
            check(level.getBlockState(pot).is(Blocks.POTTED_POPPY), "un pot de fleurs du décor a été vidé");

            final BlockPos porte = B.offset(0, 0, 2);
            level.setBlock(porte, Blocks.OAK_DOOR.defaultBlockState(), 3);
            level.setBlock(porte.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
            joueur.gameMode.useItemOn(joueur, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(porte));
            check(level.getBlockState(porte).getValue(DoorBlock.OPEN), "une porte de la cité ne s'ouvre plus");

            final BlockPos levier = B.offset(0, 0, -2);
            level.setBlock(levier, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR), 3);
            joueur.gameMode.useItemOn(joueur, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, dessus(levier));
            check(level.getBlockState(levier).getValue(BlockStateProperties.POWERED), "un levier de la cité ne bascule plus");

            // The city's own blocks (counters, boards, portals, seats, throne) and any mod's are its gameplay
            for (final String id : List.of("interregne:comptoir_entrepots", "interregne:throne", "interregne:marche_imperial"))
            {
                final var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.parse(id));
                block.ifPresent(b -> check(!CiteGarde.decorFige(b.defaultBlockState(), null), id + " est refusé comme décor"));
            }
            check(!CiteGarde.decorFige(Blocks.CRAFTING_TABLE.defaultBlockState(), null) && !CiteGarde.decorFige(Blocks.OAK_DOOR.defaultBlockState(), null)
                  && CiteGarde.decorFige(Blocks.LECTERN.defaultBlockState(), null) && CiteGarde.decorFige(Blocks.FLOWER_POT.defaultBlockState(), null),
              "la liste du décor figé a changé");
            check(Blocks.POTTED_POPPY instanceof FlowerPotBlock, "pot");
        });
    }

    @GameTest(template = "empty")
    public static void framesStandsAndAnimalsAreSafeButYourHorseIsYours(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            sol(level, B);
            final ServerPlayer joueur = joueur(level, "chasseur");
            joueur.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            final BlockPos mur = B.offset(2, 0, 0);
            level.setBlock(mur, Blocks.STONE.defaultBlockState(), 3);
            final ItemFrame cadre = new ItemFrame(level, mur.west(), Direction.WEST);
            cadre.setItem(new ItemStack(Items.DIAMOND));
            level.addFreshEntity(cadre);
            joueur.attack(cadre);
            check(cadre.isAlive() && cadre.getItem().is(Items.DIAMOND), "un cadre de la cité a été vidé ou cassé");
            final int rotation = cadre.getRotation();
            joueur.interactOn(cadre, InteractionHand.MAIN_HAND);
            check(cadre.getRotation() == rotation, "un cadre de la cité a tourné");

            final ArmorStand mannequin = EntityType.ARMOR_STAND.create(level);
            mannequin.moveTo(B.getX() - 1.5, B.getY(), B.getZ() + 0.5);
            level.addFreshEntity(mannequin);
            joueur.attack(mannequin);
            check(mannequin.isAlive(), "un porte-armure de la cité a été cassé");
            final PlayerInteractEvent.EntityInteractSpecific prendre = new PlayerInteractEvent.EntityInteractSpecific(joueur, InteractionHand.MAIN_HAND, mannequin, Vec3.ZERO);
            NeoForge.EVENT_BUS.post(prendre);
            check(prendre.isCanceled(), "un porte-armure de la cité a été dépouillé");

            final Cow vache = EntityType.COW.create(level);
            vache.moveTo(B.getX() + 0.5, B.getY(), B.getZ() - 1.5);
            level.addFreshEntity(vache);
            joueur.attack(vache);
            check(vache.getHealth() == vache.getMaxHealth(), "une vache de la cité a été frappée");
            joueur.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
            joueur.interactOn(vache, InteractionHand.MAIN_HAND);
            check(!vache.isLeashed(), "une vache de la cité a été attachée");

            final Horse cheval = EntityType.HORSE.create(level);
            cheval.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 2.5);
            cheval.setTamed(true);
            cheval.setOwnerUUID(joueur.getUUID());
            level.addFreshEntity(cheval);
            final PlayerInteractEvent.EntityInteract monter = new PlayerInteractEvent.EntityInteract(joueur, InteractionHand.MAIN_HAND, cheval);
            NeoForge.EVENT_BUS.post(monter);
            check(!monter.isCanceled(), "son propre cheval doit rester à lui dans la cité");
            final ServerPlayer autre = joueur(level, "voleur");
            autre.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            final PlayerInteractEvent.EntityInteract voler = new PlayerInteractEvent.EntityInteract(autre, InteractionHand.MAIN_HAND, cheval);
            NeoForge.EVENT_BUS.post(voler);
            check(voler.isCanceled(), "le cheval d'un autre se prend dans la cité");
            for (final Entity e : List.of(cadre, mannequin, vache, cheval))
            {
                e.discard();
            }
        });
    }

    @GameTest(template = "empty")
    public static void explosionsAndFireLeaveTheBlocks(final GameTestHelper helper)
    {
        final GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        final boolean before = rule.get();
        rule.set(true, helper.getLevel().getServer());
        // Under the rain, vanilla fire goes out at random on each tick (20 % and more): the witness outside the city then
        // died now and then (2026-12-22), depending on the test world's weather. No rain for the time of the test.
        final float rain = helper.getLevel().getRainLevel(1f);
        final float thunder = helper.getLevel().getThunderLevel(1f);
        helper.getLevel().setRainLevel(0f);
        helper.getLevel().setThunderLevel(0f);
        try
        {
            avecCite(helper, level -> {
                for (final BlockPos centre : new BlockPos[] {B, DEHORS})
                {
                    sol(level, centre);
                    for (final Direction d : Direction.values())
                    {
                        level.setBlock(centre.above().relative(d), Blocks.OAK_PLANKS.defaultBlockState(), 3);
                    }
                    level.explode(null, centre.getX() + 0.5, centre.getY() + 1.5, centre.getZ() + 0.5, 3f, Level.ExplosionInteraction.TNT);
                }
                for (final Direction d : Direction.values())
                {
                    check(level.getBlockState(B.above().relative(d)).is(Blocks.OAK_PLANKS), "une explosion a cassé un bloc de la cité (" + d + ")");
                }
                check(!level.getBlockState(DEHORS.above().relative(Direction.EAST)).is(Blocks.OAK_PLANKS), "témoin : hors de la cité l'explosion casse");

                final BlockPos feu = B.offset(2, 0, 2);
                level.setBlock(feu.below(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
                level.setBlock(feu.east(), Blocks.WHITE_WOOL.defaultBlockState(), 3);
                level.setBlock(feu, Blocks.FIRE.defaultBlockState(), 3);
                level.getBlockState(feu).tick(level, feu, level.getRandom());
                check(level.getBlockState(feu).isAir(), "un feu dans la cité ne s'éteint pas");
                check(level.getBlockState(feu.below()).is(Blocks.OAK_PLANKS) && level.getBlockState(feu.east()).is(Blocks.WHITE_WOOL), "le feu a brûlé la cité");

                final BlockPos brasero = B.offset(-2, 0, 2);
                level.setBlock(brasero.below(), Blocks.NETHERRACK.defaultBlockState(), 3);
                level.setBlock(brasero, Blocks.FIRE.defaultBlockState(), 3);
                for (int i = 0; i < 50; i++)
                {
                    if (level.getBlockState(brasero).is(Blocks.FIRE))
                    {
                        level.getBlockState(brasero).tick(level, brasero, level.getRandom());
                    }
                }
                check(level.getBlockState(brasero).is(Blocks.FIRE) && level.getBlockState(brasero).getValue(FireBlock.AGE) == 0, "un brasero sur netherrack s'est éteint");

                // On stone, nothing to burn around: a vanilla fire of age 0 then always lives through its tick. On planks,
                // the tick could burn the planks away (8 % of the time) and the fire, with nothing left under it, went out
                // with them (2026-12-22)
                final BlockPos temoin = DEHORS.offset(2, 0, 2);
                level.setBlock(temoin.below(), Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(temoin, Blocks.FIRE.defaultBlockState(), 3);
                level.getBlockState(temoin).tick(level, temoin, level.getRandom());
                check(level.getBlockState(temoin).is(Blocks.FIRE), "témoin : hors de la cité le feu vit après un tic");
                level.setBlock(temoin, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(brasero, Blocks.AIR.defaultBlockState(), 3);
            });
        }
        finally
        {
            rule.set(before, helper.getLevel().getServer());
            helper.getLevel().setRainLevel(rain);
            helper.getLevel().setThunderLevel(thunder);
        }
    }

    @GameTest(template = "empty")
    public static void noMonsterAppearsOrGrieves(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            sol(level, B);
            sol(level, DEHORS);
            for (final MobSpawnType type : new MobSpawnType[] {MobSpawnType.NATURAL, MobSpawnType.SPAWNER, MobSpawnType.REINFORCEMENT})
            {
                check(EntityType.ZOMBIE.spawn(level, B, type) == null, "un zombie est apparu dans la cité (" + type + ")");
            }
            check(!SpawnPlacements.checkSpawnRules(EntityType.ZOMBIE, level, MobSpawnType.NATURAL, B, level.getRandom()),
              "l'apparition naturelle d'un zombie est permise dans la cité");
            final Entity vache = EntityType.COW.spawn(level, B, MobSpawnType.NATURAL);
            check(vache != null, "seuls les monstres sont refusés");
            vache.discard();
            final Zombie commande = EntityType.ZOMBIE.spawn(level, B, MobSpawnType.COMMAND);
            check(commande != null, "un opérateur peut encore invoquer un monstre");
            check(!EventHooks.canEntityGrief(level, commande), "un monstre peut abîmer la cité");
            commande.discard();
            final Zombie temoin = EntityType.ZOMBIE.spawn(level, DEHORS, MobSpawnType.NATURAL);
            check(temoin != null, "témoin : hors de la cité un zombie apparaît");
            temoin.discard();
        });
    }

    @GameTest(template = "empty")
    public static void noPistonPushesInFromOutside(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            // Just outside the lands, pushing a block just inside
            final BlockPos piston = B.offset(HALF + Config.CITE_MARGE.get(), 0, 0);
            final BlockPos devant = piston.west();
            sol(level, piston);
            level.setBlock(devant, Blocks.OAK_PLANKS.defaultBlockState(), 3);
            level.setBlock(piston.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            level.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST), 2);
            level.getBlockState(piston).triggerEvent(level, piston, 0, Direction.WEST.get3DDataValue());
            check(level.getBlockState(devant).is(Blocks.OAK_PLANKS), "un piston du dehors a poussé un bloc dans la cité");

            final BlockPos temoin = DEHORS.offset(10, 0, 0);
            sol(level, temoin);
            level.setBlock(temoin.west(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            level.setBlock(temoin.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            level.setBlock(temoin, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST), 2);
            level.getBlockState(temoin).triggerEvent(level, temoin, 0, Direction.WEST.get3DDataValue());
            check(!level.getBlockState(temoin.west()).is(Blocks.OAK_PLANKS), "témoin : hors de la cité le piston pousse");
        });
    }

    @GameTest(template = "empty")
    public static void noFightBetweenPlayersInTheCity(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            final ServerPlayer a = joueur(level, "duelliste_a");
            final ServerPlayer b = joueur(level, "duelliste_b");
            a.moveTo(B.getX() + 0.5, B.getY(), B.getZ() + 0.5);
            b.moveTo(B.getX() + 1.5, B.getY(), B.getZ() + 0.5);
            check(coup(level, a, b).isCanceled(), "un joueur en a blessé un autre dans la cité");
            a.moveTo(DEHORS.getX() + 0.5, DEHORS.getY(), DEHORS.getZ() + 0.5);
            check(coup(level, a, b).isCanceled(), "tirer depuis le dehors sur un joueur de la cité passe");
            b.moveTo(DEHORS.getX() + 1.5, DEHORS.getY(), DEHORS.getZ() + 0.5);
            check(!coup(level, a, b).isCanceled(), "témoin : hors de la cité le combat est permis");
            Config.CITE_PVP.set(true);
            try
            {
                b.moveTo(B.getX() + 1.5, B.getY(), B.getZ() + 0.5);
                check(!coup(level, a, b).isCanceled(), "citePvp = true doit rendre le combat");
            }
            finally
            {
                Config.CITE_PVP.set(false);
            }
        });
    }

    private static LivingIncomingDamageEvent coup(final ServerLevel level, final ServerPlayer attaquant, final ServerPlayer victime)
    {
        final LivingIncomingDamageEvent event = new LivingIncomingDamageEvent(victime, new DamageContainer(level.damageSources().playerAttack(attaquant), 4f));
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    @GameTest(template = "empty")
    public static void townsKeepTheirDistanceAndNeverClaimTheCity(final GameTestHelper helper)
    {
        avecCite(helper, level -> {
            // A town 44 blocks beyond the lands: its 4-chunk founding claim reaches into them
            final int marge = Config.CITE_MARGE.get();
            final BlockPos centre = B.offset(HALF + marge + 44, 0, 0);
            final IColony colony = IColonyManager.getInstance().createColony(level, centre, net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
              new GameProfile(UUID.randomUUID(), "fondateur_test")), "Ville d'essai", PACK);
            try
            {
                check(IColonyManager.getInstance().getColonyByPosFromWorld(level, centre) == colony, "la ville d'essai ne tient pas son propre centre");
                check(IColonyManager.getInstance().getColonyByPosFromWorld(level, B.offset(HALF + marge - 16, 0, 0)) == null, "une ville a revendiqué un tronçon de la cité");
                check(IColonyManager.getInstance().getColonyByPosFromWorld(level, B.offset(HALF + marge + 24, 0, 0)) == colony,
                  "le tronçon libre au-delà des terres aurait dû revenir à la ville");

                // 900 blocks between towns, centre to centre (far enough from the city: 991 from its edge)
                final FondationLimites.Refus pres = Fondation.refus(level, centre.offset(899, 0, 0));
                check(pres != null && pres.regle() == FondationLimites.Regle.VILLE && pres.manque() == 1, "à 899 blocs d'une ville : " + pres);
                check(Fondation.refus(level, centre.offset(900, 0, 0)) == null, "à 900 blocs d'une ville la fondation doit passer");
            }
            finally
            {
                IColonyManager.getInstance().deleteColonyByDimension(colony.getID(), false, level.dimension());
            }
        });
    }

    /**
     * In another town the build wand is not refused as an interaction, the client says itself why it stays closed: in the air
     * it passes, on a chest the click is refused without a word nor the levitation of repeated refusals. A potion, or the
     * chest without the wand, still get MineColonies' message.
     */
    @GameTest(template = "empty")
    public static void theWandIsNotAnInteractionInAnotherTown(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos centre = helper.absolutePos(BlockPos.ZERO);
        final IColony colony = IColonyManager.getInstance().createColony(level, centre, net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
          new GameProfile(UUID.randomUUID(), "maire_test")), "Ville d'essai", PACK);
        try
        {
            check(IColonyManager.getInstance().getColonyByPosFromWorld(level, centre) == colony, "la ville d'essai ne tient pas son propre centre");
            final List<Object> recus = new ArrayList<>();
            final ServerPlayer etranger = joueur(level, "etranger_baguette", recus);
            etranger.moveTo(centre.getX() + 0.5, centre.getY() + 2, centre.getZ() + 0.5);
            check(refuse(etranger, new ItemStack(net.minecraft.world.item.Items.SPLASH_POTION)), "témoin : une potion doit être refusée chez une autre ville");
            final ItemStack baguette = new ItemStack(com.ldtteam.structurize.items.ModItems.buildTool.get());
            check(!refuse(etranger, baguette), "la baguette est encore refusée par MineColonies");
            final BlockPos coffre = centre.above(3);
            level.setBlock(coffre, Blocks.CHEST.defaultBlockState(), 3);
            try
            {
                final ServerPlayer patient = joueur(level, "patient_baguette", recus);
                patient.moveTo(centre.getX() + 0.5, centre.getY() + 2, centre.getZ() + 0.5);
                recus.clear();
                for (int i = 0; i < 30; i++)
                {
                    check(refuseBloc(patient, baguette, coffre), "la baguette en main ouvre le coffre d'une autre ville");
                }
                check(recus.isEmpty(), "MineColonies parle encore à la place de la baguette : " + recus);
                check(!patient.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION), "la baguette répétée fait léviter");
                check(refuseBloc(patient, ItemStack.EMPTY, coffre) && !recus.isEmpty(), "témoin : le coffre sans la baguette doit être refusé avec un message");
            }
            finally
            {
                level.setBlock(coffre, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        finally
        {
            IColonyManager.getInstance().deleteColonyByDimension(colony.getID(), false, level.dimension());
        }
        helper.succeed();
    }

    private static boolean refuseBloc(final ServerPlayer player, final ItemStack enMain, final BlockPos pos)
    {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, enMain);
        final var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, net.minecraft.world.InteractionHand.MAIN_HAND, pos,
          new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    private static boolean refuse(final ServerPlayer player, final ItemStack enMain)
    {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, enMain);
        final var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    // --- Founding (B) ---

    @GameTest(template = "empty")
    public static void foundingLimitsAreExactAndOnlyWhereThereIsACity(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos a299 = B.offset(HALF + 299, 0, 0);
        final BlockPos a300 = B.offset(HALF + 300, 0, 0);
        avecCite(helper, l -> {
            final FondationLimites.Refus refus = Fondation.refus(l, a299);
            check(refus != null && refus.regle() == FondationLimites.Regle.CITE && refus.manque() == 1, "à 299 blocs du bord : " + refus);
            check(Fondation.refus(l, a300) == null, "à 300 blocs du bord la fondation doit passer");
            final FondationLimites.Refus loin = Fondation.refus(l, B.offset(3001, 0, 0));
            check(loin != null && loin.regle() == FondationLimites.Regle.ROYAUME && loin.manque() == 1, "à 3001 blocs du centre : " + loin);
            check(Fondation.refus(l, B.offset(3000, 0, 0)) == null, "à 3000 blocs du centre la fondation doit passer");
            final Empire empire = Empire.get(l.getServer());
            final CityZone cite = empire.cityZone();
            empire.setCityZone(null);
            try
            {
                check(Fondation.refus(l, a299) == null, "un monde sans cité n'a aucune limite de fondation");
            }
            finally
            {
                empire.setCityZone(cite);
            }
        });
        level.setBlock(a299, Blocks.AIR.defaultBlockState(), 3);
    }

    /**
     * The three server paths of a founding, at 299 blocks from the city's edge, survival and creative alike: the build tool's
     * placement places nothing, the town hall's click and the founding itself answer with our refusal and found nothing.
     */
    @GameTest(template = "empty")
    public static void everyFoundingPathRefusesTooCloseToTheCity(final GameTestHelper helper)
    {
        final BlockPos a299 = B.offset(HALF + 299, 0, 0);
        avecCite(helper, level -> {
            sol(level, a299);
            for (final GameType mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE})
            {
                final List<Object> recus = new ArrayList<>();
                final ServerPlayer joueur = joueur(level, "fondateur_" + mode.getName(), recus);
                joueur.setGameMode(mode);
                joueur.moveTo(a299.getX() + 0.5, a299.getY(), a299.getZ() + 3.5);
                intendant(joueur, true);
                try
                {
                    final Blueprint plan = StructurePacks.getBlueprint(PACK, TOWNHALL, level.registryAccess());
                    check(plan != null, "plan d'hôtel de ville introuvable : " + PACK + " / " + TOWNHALL);
                    new SurvivalHandler().handle(plan, PACK, TOWNHALL, false, level, joueur, a299, RotationMirror.NONE);
                    check(!(level.getBlockState(a299).getBlock() instanceof com.minecolonies.core.blocks.huts.BlockHutTownHall),
                      "la baguette a posé un hôtel de ville à 299 blocs de la cité (" + mode.getName() + ")");
                    check(recus.contains(FondationLimites.Refus.phrase(FondationLimites.Regle.CITE, 1)), "pas de phrase de refus : " + recus);

                    // A town hall set down some other way (a camp, a ship, by hand)
                    final BlockState hutte = ModBlocks.blockHutTownHall.defaultBlockState();
                    level.setBlock(a299, hutte, 3);
                    ModBlocks.blockHutTownHall.setPlacedBy(level, a299, hutte, null, ItemStack.EMPTY);
                    if (level.getBlockEntity(a299) instanceof final AbstractTileEntityColonyBuilding hut)
                    {
                        hut.setStructurePack(StructurePacks.getStructurePack(PACK));
                        hut.setBlueprintPath(TOWNHALL);
                    }
                    recus.clear();
                    ((GetColonyInfoMessageInvoker) new GetColonyInfoMessage(a299)).interregne$execute(null, joueur);
                    check(refusCite(recus), "le clic sur l'hôtel de ville n'a pas reçu notre refus (" + mode.getName() + ") : " + recus);
                    recus.clear();
                    ((CreateColonyMessageInvoker) new CreateColonyMessage(a299, false, "Trop près", PACK, TOWNHALL)).interregne$execute(null, joueur);
                    check(IColonyManager.getInstance().getColonyByPosFromWorld(level, a299) == null, "une ville a été fondée à 299 blocs de la cité");
                    check(refusCite(recus), "la fondation n'a pas reçu notre refus (" + mode.getName() + ") : " + recus);
                }
                finally
                {
                    intendant(joueur, false);
                    level.setBlock(a299, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        });
    }

    private static boolean refusCite(final List<Object> recus)
    {
        for (final Object o : recus)
        {
            if (o instanceof final OpenCantFoundColonyWarningMessage message)
            {
                try
                {
                    final var field = OpenCantFoundColonyWarningMessage.class.getDeclaredField("warningMessageTranslationKey");
                    field.setAccessible(true);
                    final Component key = (Component) field.get(message);
                    return key.getContents() instanceof final TranslatableContents t && FondationLimites.CLE_CITE.equals(t.getKey())
                           && t.getArgs().length == 1 && ((Number) t.getArgs()[0]).intValue() == 1;
                }
                catch (final ReflectiveOperationException e)
                {
                    throw new GameTestAssertException("champ du message de refus illisible : " + e);
                }
            }
        }
        return false;
    }
}
