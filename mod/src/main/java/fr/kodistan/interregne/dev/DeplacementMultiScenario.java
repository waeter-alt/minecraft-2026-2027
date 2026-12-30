package fr.kodistan.interregne.dev;

import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.deplacement.Deplacement;
import fr.kodistan.interregne.deplacement.DeplacementDemandePayload;
import fr.kodistan.interregne.deplacement.DeplacementNetwork;
import fr.kodistan.interregne.dev.gametest.DeplacementDerouleTests;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.tutorial.Tutorial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Deux vrais clients sur un serveur dédié ({@code scenario=deplacement-multi}, lancé par {@code tools/deplacement_multi.sh}) : Luca se
 * bat sans arrêt pendant que Duncan déplace une maison, une ferme et un entrepôt niveau 5. D'abord Luca est dans sa ville, à 400 blocs,
 * puis au pied du bâtiment. La durée de chaque tick est comparée à celle du même combat sans déplacement.
 */
public class DeplacementMultiScenario implements ScenarioRunner.WithoutColony
{
    private static final String PACK = "Medieval Spruce";
    private static final int R = 72;
    private static final int LOIN = 400;
    private static final int TEMOIN = 600;
    private static final int REPOS = 100;
    private static final int ETUDE = 60;
    private static final int PATIENCE = 2400;
    /** Un tick entier, et ce qu'un déplacement y ajoute d'ordinaire. */
    private static final double TICK_MS = 50;
    private static final double AJOUT_MS = 10;

    private record Lot(String nom, Block bloc, String chemin, int niveau, int x, int z)
    {
    }

    private static final List<Lot> LOTS = List.of(
      new Lot("maison", ModBlocks.blockHutHome, "fundamentals/residence1.blueprint", 1, -45, -25),
      new Lot("ferme", ModBlocks.blockHutFarmer, "agriculture/horticulture/farmer1.blueprint", 1, -45, 45),
      new Lot("entrepôt niveau 5", ModBlocks.blockHutWareHouse, "craftsmanship/storage/warehouse5.blueprint", 5, -40, 10));

    private final List<IBuilding> batiments = new ArrayList<>();
    private final List<String> bilan = new ArrayList<>();
    private BlockPos o;
    private BlockPos chezLuca;
    private IColony ville;
    private ServerPlayer duncan;
    private ServerPlayer luca;
    private int rang = -1;
    private long depuis = -1;
    private boolean enRoute;
    private BlockPos vers;
    private double temoinPire;
    private double temoinMoyen;
    private boolean faux;
    private int coups;

    @Override
    public List<String> setup(final IColony aucune, final ServerLevel level)
    {
        StructurePacks.waitUntilFinishedLoading();
        return List.of("en attente de Duncan et de Luca");
    }

    @Override
    public void tick(final IColony aucune, final ServerLevel level, final long tick)
    {
        if (level.getServer().tickRateManager().isSprinting())
        {
            level.getServer().tickRateManager().stopSprinting();
        }
        if (rang >= 2 * LOTS.size())
        {
            return;
        }
        if (ville == null)
        {
            duncan = level.getServer().getPlayerList().getPlayerByName("Duncan");
            luca = level.getServer().getPlayerList().getPlayerByName("Luca");
            if (duncan != null && luca != null)
            {
                batir(level);
                depuis = tick;
            }
            return;
        }
        combattre(level, tick);
        if (enRoute)
        {
            if (!Deplacement.enAttente() || tick - depuis > PATIENCE)
            {
                conclure();
                enRoute = false;
                rang++;
                depuis = tick;
                placer(level);
            }
            return;
        }
        if (rang < 0)
        {
            // La génération et l'envoi du monde se calment d'abord
            if (tick - depuis == TEMOIN)
            {
                ReleveTicks.commencer();
            }
            else if (tick - depuis == 2 * TEMOIN)
            {
                final List<ReleveTicks.Tick> t = ReleveTicks.finir();
                temoinPire = t.stream().mapToDouble(ReleveTicks.Tick::total).max().orElse(0);
                temoinMoyen = t.stream().mapToDouble(ReleveTicks.Tick::total).average().orElse(0);
                bilan.add(String.format(Locale.ROOT, "combat sans déplacement : %d ticks, %.1f ms en moyenne, %.1f au plus", t.size(), temoinMoyen, temoinPire));
                rang = 0;
                depuis = tick;
                placer(level);
            }
            return;
        }
        final IBuilding b = batiments.get(rang % LOTS.size());
        vers = b.getPosition().offset(rang < LOTS.size() ? 70 : -70, 0, 0);
        if (tick - depuis >= REPOS && tick - depuis < REPOS + ETUDE)
        {
            // Le joueur promène le fantôme avant de valider : le jeu étudie chaque place
            if (tick - depuis == REPOS)
            {
                ReleveTicks.commencer();
            }
            if (tick % 5 == 0)
            {
                final int pas = (int) (tick - depuis - REPOS) / 5;
                DeplacementNetwork.recevoir(duncan, new DeplacementDemandePayload(ville.getID(), b.getPosition(), vers.offset(pas % 4, 0, pas / 4), Rotation.CLOCKWISE_90, true, true));
            }
        }
        else if (tick - depuis >= REPOS + ETUDE)
        {
            enRoute = true;
            depuis = tick;
            DeplacementNetwork.recevoir(duncan, new DeplacementDemandePayload(ville.getID(), b.getPosition(), vers, Rotation.CLOCKWISE_90, true, false));
        }
    }

    private void batir(final ServerLevel level)
    {
        final BlockPos centre = level.getSharedSpawnPos();
        o = plaine(level, new BlockPos(centre.getX(), Math.max(70, level.getHeight(Heightmap.Types.WORLD_SURFACE, centre.getX(), centre.getZ())), centre.getZ()), R + 24);
        chezLuca = plaine(level, o.offset(LOIN, 0, 0), 48);
        ville(level, luca, chezLuca, "Luca");
        ville = ville(level, duncan, o.offset(0, 0, -R + 8), "Duncan");
        DeplacementDerouleTests.terres(level, ville, 8);
        for (final Lot l : LOTS)
        {
            final BlockPos p = o.offset(l.x(), AncreSol.decalage(StructurePacks.getBlueprint(PACK, l.chemin(), true, level.registryAccess())), l.z());
            batiments.add(DeplacementDerouleTests.construire(level, ville, p, l.bloc(), PACK, l.chemin(), l.niveau(), new AABB(o).inflate(R + 16)));
        }
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        duncan.setGameMode(GameType.CREATIVE);
        duncan.teleportTo(level, o.getX(), o.getY() + 1, o.getZ() - 40, 0, 0);
        luca.setGameMode(GameType.SURVIVAL);
        luca.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        luca.teleportTo(level, chezLuca.getX() + 20.5, chezLuca.getY() + 1, chezLuca.getZ() + 20.5, 0, 0);
    }

    private static BlockPos plaine(final ServerLevel level, final BlockPos o, final int r)
    {
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -r; x <= r; x++)
        {
            for (int z = -r; z <= r; z++)
            {
                // Bosselé du côté de l'arrivée : le terrassement compte aussi
                final int sol = x < 4 ? 0 : (int) Math.round(2 * Math.sin(x / 7.0) * Math.cos(z / 9.0));
                for (int y = -8; y <= 40; y++)
                {
                    level.setBlock(p.set(o.getX() + x, o.getY() + y, o.getZ() + z),
                      (y > sol ? Blocks.AIR : y == sol ? Blocks.GRASS_BLOCK : y > sol - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        return o;
    }

    private static IColony ville(final ServerLevel level, final ServerPlayer maire, final BlockPos sol, final String nom)
    {
        final BlockPos hall = sol.above();
        DeplacementDerouleTests.poserHutte(level, hall, ModBlocks.blockHutTownHall, PACK, "fundamentals/townhall1.blueprint");
        final IColony neuve = IColonyManager.getInstance().createColony(level, hall, maire, nom, PACK);
        neuve.getBuildingManager().addNewBuilding((AbstractTileEntityColonyBuilding) level.getBlockEntity(hall), level);
        Tutorial.exempt(neuve);
        return neuve;
    }

    /** Au second tour, Luca se bat à côté du bâtiment qui part. */
    private void placer(final ServerLevel level)
    {
        if (rang >= LOTS.size() && rang < 2 * LOTS.size())
        {
            final BlockPos p = batiments.get(rang % LOTS.size()).getPosition();
            luca.teleportTo(level, p.getX() + 0.5, o.getY() + 1, p.getZ() - 28.5, 0, 0);
        }
    }

    /** Quatre zombies autour de lui en permanence ; il frappe le plus proche deux fois par seconde. */
    private void combattre(final ServerLevel level, final long tick)
    {
        if (luca.hasDisconnected() || duncan.hasDisconnected())
        {
            faux = true;
            bilan.add("un client s'est déconnecté");
            rang = 2 * LOTS.size();
            return;
        }
        luca.setHealth(luca.getMaxHealth());
        luca.getFoodData().setFoodLevel(20);
        if (tick % 10 != 0)
        {
            return;
        }
        final List<Zombie> zombies = level.getEntitiesOfClass(Zombie.class, luca.getBoundingBox().inflate(16));
        for (int i = zombies.size(); i < 4; i++)
        {
            final Zombie z = EntityType.ZOMBIE.create(level);
            final double a = Math.toRadians(90 * i + tick % 360);
            z.moveTo(luca.getX() + 4 * Math.cos(a), luca.getY(), luca.getZ() + 4 * Math.sin(a));
            z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            z.setTarget(luca);
            level.addFreshEntity(z);
        }
        zombies.stream().filter(z -> z.distanceTo(luca) < 4).min(Comparator.comparingDouble(z -> z.distanceTo(luca))).ifPresent(z -> {
            coups++;
            luca.attack(z);
        });
    }

    private void conclure()
    {
        final List<ReleveTicks.Tick> t = ReleveTicks.finir();
        final Lot l = LOTS.get(rang % LOTS.size());
        final boolean arrive = batiments.get(rang % LOTS.size()).getPosition().equals(vers);
        final double pire = t.stream().mapToDouble(ReleveTicks.Tick::total).max().orElse(0);
        final double ajout = t.stream().mapToDouble(ReleveTicks.Tick::deplacement).max().orElse(0);
        final long lourds = t.stream().filter(x -> x.deplacement() > AJOUT_MS).count();
        // Un tick déjà trop long sans le déplacement n'est pas de son fait
        final long gels = t.stream().filter(x -> x.total() > TICK_MS && x.total() - x.deplacement() <= TICK_MS).count();
        final boolean bon = arrive && gels == 0;
        faux |= !bon;
        bilan.add((bon ? "PASS " : "FAIL ") + l.nom() + (rang < LOTS.size() ? ", Luca à " + LOIN + " blocs" : ", Luca à côté") + (arrive ? "" : ", PAS DÉPLACÉ")
                    + String.format(Locale.ROOT, " : %d ticks, %.1f ms en moyenne, %.1f au plus ; ajouté %.1f au plus, %d ticks au-dessus de 10 ms, %d au-dessus de 50 ms par sa faute (%s)",
          t.size(), t.stream().mapToDouble(ReleveTicks.Tick::total).average().orElse(0), pire, ajout, lourds, gels, ReleveTicks.parEtape(t)));
    }

    @Override
    public boolean finished(final ServerLevel level, final long tick)
    {
        return rang >= 2 * LOTS.size();
    }

    @Override
    public String snapshot(final IColony aucune, final ServerLevel level)
    {
        return bilan.size() + " lignes";
    }

    @Override
    public List<String> verdict(final IColony aucune, final ServerLevel level)
    {
        final List<String> out = new ArrayList<>(bilan);
        out.add("coups portés par Luca : " + coups);
        out.add(!faux && coups > 100 && rang >= 2 * LOTS.size() ? "PASS personne n'a senti les déplacements" : "FAIL");
        return out;
    }
}
