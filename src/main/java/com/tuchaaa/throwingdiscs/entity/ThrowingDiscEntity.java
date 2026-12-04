package com.tuchaaa.throwingdiscs.entity;

import com.tuchaaa.throwingdiscs.DiscTier;
import com.tuchaaa.throwingdiscs.ThrowingDiscsMod;
import com.tuchaaa.throwingdiscs.item.ThrowingDiscItem;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ThrowingDiscEntity extends Projectile implements ItemSupplier {
    private static final EntityDataAccessor<ItemStack> DATA_ITEM_STACK =
            SynchedEntityData.defineId(ThrowingDiscEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_TIER =
            SynchedEntityData.defineId(ThrowingDiscEntity.class, EntityDataSerializers.INT);

    private final Set<UUID> hitEntities = new HashSet<>();
    private Vec3 startPos = Vec3.ZERO;
    private int bouncesLeft;
    private int chainsLeft;
    private boolean returning = false;
    private LivingEntity chainTarget = null;

    public ThrowingDiscEntity(EntityType<? extends Projectile> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ThrowingDiscEntity(Level level, LivingEntity owner, DiscTier tier, ItemStack renderStack) {
        this(ThrowingDiscsMod.THROWING_DISC_ENTITY.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() - 0.15, owner.getZ());
        this.startPos = this.position();
        this.bouncesLeft = tier.getMaxBounces();
        this.chainsLeft = tier.getMaxChains();
        this.entityData.set(DATA_TIER, tier.ordinal());
        this.entityData.set(DATA_ITEM_STACK, renderStack);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_ITEM_STACK, ItemStack.EMPTY);
        this.entityData.define(DATA_TIER, 0);
    }

    public DiscTier getTier() {
        int idx = Math.max(0, Math.min(DiscTier.values().length - 1, this.entityData.get(DATA_TIER)));
        return DiscTier.values()[idx];
    }

    public void setReturning(boolean returning) {
        this.returning = returning;
        this.chainTarget = null;
    }

    @Override
    public ItemStack getItem() {
        ItemStack stack = this.entityData.get(DATA_ITEM_STACK);
        return stack.isEmpty()
                ? new ItemStack(ThrowingDiscsMod.DISC_ITEMS.get(getTier()).get())
                : stack;
    }

    @Override
    public void tick() {
        super.tick();
        DiscTier tier = getTier();
        Entity owner = this.getOwner();

        if (this.tickCount > 240) {
            finishAndDiscard();
            return;
        }

        if (!this.level().isClientSide) {
            if (owner == null || !owner.isAlive()) {
                finishAndDiscard();
                return;
            }

            if (returning) {
                Vec3 toOwner = owner.getEyePosition().subtract(this.position());
                double dist = toOwner.length();
                if (dist < 1.5) {
                    finishAndDiscard();
                    return;
                }
                this.setDeltaMovement(toOwner.normalize().scale(1.9));
            } else if (chainTarget != null) {
                if (!chainTarget.isAlive() || hitEntities.contains(chainTarget.getUUID())) {
                    findNextChainTargetOrReturn(tier);
                } else {
                    Vec3 toTarget = chainTarget.getEyePosition().subtract(this.position());
                    this.setDeltaMovement(toTarget.normalize().scale(1.85));
                }
            } else {
                if (this.position().distanceTo(startPos) >= tier.getThrowRange()) {
                    findNextChainTargetOrReturn(tier);
                }
            }

            Vec3 currentPos = this.position();
            Vec3 velocity = this.getDeltaMovement();
            Vec3 nextPos = currentPos.add(velocity);

            // Проверка попадания по сущности
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                    this.level(), this, currentPos, nextPos,
                    this.getBoundingBox().expandTowards(velocity).inflate(0.8),
                    e -> e instanceof LivingEntity
                            && e.isAlive()
                            && e != owner
                            && !hitEntities.contains(e.getUUID())
            );

            if (entityHit != null) {
                onHitLiving((LivingEntity) entityHit.getEntity(), tier, owner);
            } else if (!returning && chainTarget == null) {
                // Проверка столкновения с блоком (отскок)
                BlockHitResult blockHit = this.level().clip(new ClipContext(
                        currentPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));

                if (blockHit.getType() == HitResult.Type.BLOCK) {
                    if (bouncesLeft > 0) {
                        bouncesLeft--;
                        Direction dir = blockHit.getDirection();
                        Vec3 reflected = velocity;
                        if (dir.getAxis() == Direction.Axis.X) reflected = new Vec3(-velocity.x, velocity.y, velocity.z);
                        if (dir.getAxis() == Direction.Axis.Y) reflected = new Vec3(velocity.x, -velocity.y, velocity.z);
                        if (dir.getAxis() == Direction.Axis.Z) reflected = new Vec3(velocity.x, velocity.y, -velocity.z);
                        this.setDeltaMovement(reflected);
                        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                                SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.35f, 1.8f);
                    } else {
                        findNextChainTargetOrReturn(tier);
                    }
                }
            }
        }

        // Движение сущности
        Vec3 move = this.getDeltaMovement();
        this.setPos(this.getX() + move.x, this.getY() + move.y, this.getZ() + move.z);

        // Частицы в полёте
        if (this.level().isClientSide) {
            spawnFlightParticles(tier);
        }
    }

    private void onHitLiving(LivingEntity target, DiscTier tier, Entity owner) {
        hitEntities.add(target.getUUID());
        target.hurt(this.damageSources().thrown(this, owner), tier.getDamage());

        this.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.2f);

        // Способность Божественного диска — подбрасывание врага в воздух
        if (tier.launchesEnemies()) {
            Vec3 current = target.getDeltaMovement();
            target.setDeltaMovement(current.x * 0.5, 1.45, current.z * 0.5);
            target.hurtMarked = true;
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 1.0, target.getZ(),
                        20, 0.3, 0.4, 0.3, 0.1);
            }
        }

        if (chainsLeft > 0) {
            chainsLeft--;
            findNextChainTargetOrReturn(tier);
        } else {
            setReturning(true);
        }
    }

    private void findNextChainTargetOrReturn(DiscTier tier) {
        if (chainsLeft <= 0) {
            setReturning(true);
            return;
        }
        double searchRadius = tier == DiscTier.GOD ? 16.0 : 10.0;
        Entity owner = this.getOwner();

        List<LivingEntity> nearby = this.level().getEntitiesOfClass(
                LivingEntity.class,
                this.getBoundingBox().inflate(searchRadius),
                e -> e.isAlive() && e != owner && !hitEntities.contains(e.getUUID())
        );

        if (nearby.isEmpty()) {
            setReturning(true);
            return;
        }

        nearby.sort((a, b) -> Double.compare(a.distanceToSqr(this), b.distanceToSqr(this)));
        this.chainTarget = nearby.get(0);
    }

    private void spawnFlightParticles(DiscTier tier) {
        if (tier == DiscTier.GOD) {
            float hue = (this.tickCount * 15 % 360) / 360.0f;
            int rgb = Color.HSBtoRGB(hue, 1.0f, 1.0f);
            float r = ((rgb >> 16) & 0xFF) / 255.0f;
            float g = ((rgb >> 8) & 0xFF) / 255.0f;
            float b = (rgb & 0xFF) / 255.0f;
            this.level().addParticle(new DustParticleOptions(new Vector3f(r, g, b), 1.4f),
                    this.getX(), this.getY(), this.getZ(), 0, 0, 0);
        } else {
            this.level().addParticle(ParticleTypes.CRIT,
                    this.getX(), this.getY(), this.getZ(), 0, 0, 0);
        }
    }

    private void finishAndDiscard() {
        if (!this.level().isClientSide && this.getOwner() instanceof Player player) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack invStack = player.getInventory().getItem(i);
                if (invStack.getItem() instanceof ThrowingDiscItem) {
                    ThrowingDiscItem.clearActiveDisc(invStack, this.getUUID());
                }
            }
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Tier", this.entityData.get(DATA_TIER));
        tag.putBoolean("Returning", returning);
        tag.putInt("BouncesLeft", bouncesLeft);
        tag.putInt("ChainsLeft", chainsLeft);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(DATA_TIER, tag.getInt("Tier"));
        this.returning = tag.getBoolean("Returning");
        this.bouncesLeft = tag.getInt("BouncesLeft");
        this.chainsLeft = tag.getInt("ChainsLeft");
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
