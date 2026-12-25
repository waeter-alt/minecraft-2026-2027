package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.cite.editeur.PnjEcarts;
import fr.kodistan.interregne.cite.editeur.PnjEditeur;
import fr.kodistan.interregne.cite.editeur.PnjPositions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A vendor of the imperial city: stands where the city's "pnj" layer put it, cannot be hurt, pushed or led away, stays
 * when nobody is around, turns its head toward whoever comes near, and opens its shop on a right-click. Not a
 * MineColonies citizen: nothing equips it, nothing feeds it.
 */
public class ShopkeeperEntity extends PathfinderMob
{
    private static final EntityDataAccessor<String> VENDOR = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.STRING);
    /**
     * For the NPC editor, known to the client too: the city's marker key, the spot and yaw the marker gives (NaN yaw = not
     * known, an NPC made before the editor), and the yaw the editor locked the body to (NaN = never edited).
     * The spot is its block plus the fraction inside that block: a float alone loses the half block past |x| = 4 million
     * (it already rounds by more than a millimetre past 16 000), and the undo would put the NPC back off its marker.
     */
    private static final EntityDataAccessor<String> CLE = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<BlockPos> BASE_BLOC = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Vector3f> BASE = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> BASE_LACET = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LACET = SynchedEntityData.defineId(ShopkeeperEntity.class, EntityDataSerializers.FLOAT);
    public static final String TAG_BASE = "interregne_cite_base";
    public static final String TAG_LACET = "interregne_cite_lacet";

    public ShopkeeperEntity(final EntityType<? extends ShopkeeperEntity> type, final Level level)
    {
        super(type, level);
        setPersistenceRequired();
        setInvulnerable(true);
    }

    public static AttributeSupplier.Builder attributes()
    {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        builder.define(VENDOR, "");
        builder.define(CLE, "");
        builder.define(BASE_BLOC, BlockPos.ZERO);
        builder.define(BASE, new Vector3f());
        builder.define(BASE_LACET, Float.NaN);
        builder.define(LACET, Float.NaN);
    }

    public String citeKey()
    {
        return entityData.get(CLE);
    }

    /**
     * Where the city's marker puts this NPC, before any edit; null for an NPC made before the editor existed.
     */
    @Nullable
    public Vec3 citeBase()
    {
        if (Float.isNaN(entityData.get(BASE_LACET)))
        {
            return null;
        }
        final BlockPos bloc = entityData.get(BASE_BLOC);
        final Vector3f f = entityData.get(BASE);
        return new Vec3(bloc.getX() + (double) f.x(), bloc.getY() + (double) f.y(), bloc.getZ() + (double) f.z());
    }

    public float citeBaseYaw()
    {
        return entityData.get(BASE_LACET);
    }

    public void setCite(final String key, final double x, final double y, final double z, final float yaw)
    {
        entityData.set(CLE, key);
        final BlockPos bloc = BlockPos.containing(x, y, z);
        entityData.set(BASE_BLOC, bloc);
        entityData.set(BASE, new Vector3f((float) (x - bloc.getX()), (float) (y - bloc.getY()), (float) (z - bloc.getZ())));
        entityData.set(BASE_LACET, yaw);
    }

    /**
     * True once the editor placed this NPC: its body then keeps {@link #lacet()}, its head stays free.
     */
    public boolean edited()
    {
        return !Float.isNaN(entityData.get(LACET));
    }

    public float lacet()
    {
        return entityData.get(LACET);
    }

    /**
     * Puts the NPC where the editor (or a regenerated city) says; {@code locked} keeps its body turned that way from now on.
     */
    public void place(final double x, final double y, final double z, final float yaw, final boolean locked)
    {
        moveTo(x, y, z, yaw, 0);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        yBodyRotO = yaw;
        yHeadRotO = yaw;
        getNavigation().stop();
        entityData.set(LACET, locked ? yaw : Float.NaN);
        if (hasRestriction())
        {
            restrictTo(blockPosition(), STROLL_RADIUS);
        }
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F, 1.0F));
        goalSelector.addGoal(2, new Stroll(this));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    public String vendor()
    {
        return entityData.get(VENDOR);
    }

    public void setVendor(final String vendor)
    {
        entityData.set(VENDOR, vendor);
        becomeWalker();
        nommer();
    }

    /** The name is kept on the figurants too, for the NPC editor; {@link #anonyme()} keeps it from being drawn. */
    private void nommer()
    {
        final ShopCatalog catalog = ShopCatalogs.get(vendor());
        setCustomName(Component.literal(catalog != null ? catalog.displayName() : Vendors.name(vendor())));
        setCustomNameVisible(!anonyme());
    }

    /** One of the crowd: nothing is ever written above its head. */
    public boolean anonyme()
    {
        return Figurants.has(vendor()) || Vendors.MUETS.contains(vendor());
    }

    /**
     * A passer-by strolls within a few blocks of the spot where the city put it; the shop vendors and posted guards keep a speed of 0.
     */
    private void becomeWalker()
    {
        if (Vendors.walks(vendor()))
        {
            final var speed = getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null && speed.getBaseValue() == 0)
            {
                speed.setBaseValue(0.2);
            }
        }
    }

    private static final int STROLL_RADIUS = 7;

    @Override
    public void tick()
    {
        super.tick();
        // The vendor is named before the city puts it on its spot: the radius is taken from where it first stands
        if (!level().isClientSide && tickCount == 1 && !hasRestriction() && Vendors.walks(vendor()))
        {
            restrictTo(blockPosition(), STROLL_RADIUS);
        }
        if (!level().isClientSide && citeKey().isEmpty() && getPersistentData().contains(fr.kodistan.interregne.cite.CiteSpawns.TAG))
        {
            // An NPC saved before the editor: the client learns its key all the same
            entityData.set(CLE, getPersistentData().getString(fr.kodistan.interregne.cite.CiteSpawns.TAG));
        }
        if (!level().isClientSide && tickCount == 1)
        {
            prendrePlaceLivree();
        }
        final float lacet = entityData.get(LACET);
        // An edited NPC keeps the way it was turned: LookAtPlayerGoal turns the head only, and the body no longer follows
        // it (a walking passer-by turns while it walks, and faces its yaw again once it stops)
        if (!Float.isNaN(lacet) && getNavigation().isDone())
        {
            setYRot(lacet);
            yRotO = lacet;
            yBodyRot = lacet;
            yBodyRotO = lacet;
            yHeadRot = Mth.rotateIfNecessary(yHeadRot, lacet, getMaxHeadYRot());
        }
    }

    /**
     * A city that already stands is locked against generation, the only other reader of the shipped places: an NPC nobody
     * moved in this world takes there the place shipped since, once (it then counts as edited).
     */
    private void prendrePlaceLivree()
    {
        final Vec3 base = citeBase();
        if (base == null || edited())
        {
            return;
        }
        final PnjEcarts.Ecart ecart = PnjPositions.lookup(level().getServer(), citeKey());
        if (ecart != null)
        {
            place(base.x + ecart.dx(), base.y + ecart.dy(), base.z + ecart.dz(), ecart.lacet(), true);
            NeoForge.EVENT_BUS.post(new PnjPositions.Changed((ServerLevel) level(), citeKey()));
        }
    }

    private static final class Stroll extends WaterAvoidingRandomStrollGoal
    {
        private final ShopkeeperEntity keeper;

        private Stroll(final ShopkeeperEntity keeper)
        {
            super(keeper, 0.6);
            this.keeper = keeper;
        }

        @Override
        public boolean canUse()
        {
            return Vendors.walks(keeper.vendor()) && super.canUse();
        }
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand)
    {
        if (hand != InteractionHand.MAIN_HAND)
        {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && !ShopBehaviour.of(vendor()).interact(serverPlayer, this))
        {
            ShopService.open(serverPlayer, this, null, true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(final DamageSource source, final float amount)
    {
        if (source.getEntity() instanceof Player player && PnjEditeur.enEdition(player))
        {
            // The editor's left click selects: a click that still reached the server must not hit
            return false;
        }
        // Only /kill and the void get rid of a vendor (and a creative player, through the invulnerable flag)
        return (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.isCreativePlayer()) && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable()
    {
        return false;
    }

    @Override
    protected void doPush(final Entity entity)
    {
    }

    @Override
    public void push(final double x, final double y, final double z)
    {
    }

    @Override
    public boolean isPushedByFluid()
    {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(final double distance)
    {
        return false;
    }

    @Override
    public boolean canBeLeashed()
    {
        return false;
    }

    @Override
    public void addAdditionalSaveData(final CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        tag.putString("Vendeur", vendor());
        if (hasRestriction())
        {
            final net.minecraft.core.BlockPos home = getRestrictCenter();
            tag.putIntArray("Home", new int[] {home.getX(), home.getY(), home.getZ()});
        }
        tag.putString("Cle", citeKey());
        final Vec3 base = citeBase();
        if (base != null)
        {
            final CompoundTag b = new CompoundTag();
            b.putDouble("x", base.x);
            b.putDouble("y", base.y);
            b.putDouble("z", base.z);
            b.putFloat("lacet", citeBaseYaw());
            tag.put(TAG_BASE, b);
        }
        if (edited())
        {
            tag.putFloat(TAG_LACET, lacet());
        }
    }

    @Override
    public void readAdditionalSaveData(final CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        entityData.set(VENDOR, tag.getString("Vendeur"));
        if (tag.contains("Home"))
        {
            final int[] home = tag.getIntArray("Home");
            if (home.length == 3)
            {
                restrictTo(new net.minecraft.core.BlockPos(home[0], home[1], home[2]), STROLL_RADIUS);
            }
        }
        if (tag.contains(TAG_BASE))
        {
            final CompoundTag b = tag.getCompound(TAG_BASE);
            setCite(tag.getString("Cle"), b.getDouble("x"), b.getDouble("y"), b.getDouble("z"), b.getFloat("lacet"));
        }
        else
        {
            entityData.set(CLE, tag.getString("Cle"));
        }
        entityData.set(LACET, tag.contains(TAG_LACET) ? tag.getFloat(TAG_LACET) : Float.NaN);
        becomeWalker();
        if (!vendor().isEmpty())
        {
            // An NPC of an older world takes the name its trade bears today
            nommer();
        }
    }
}
