package com.tuchaaa.throwingdiscs.item;

import com.tuchaaa.throwingdiscs.DiscTier;
import com.tuchaaa.throwingdiscs.entity.ThrowingDiscEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ThrowingDiscItem extends Item {
    public static final String TAG_KILLS = "DiscKills";
    public static final String TAG_ACTIVE_DISC = "ActiveDiscUUID";

    private final DiscTier tier;

    public ThrowingDiscItem(DiscTier tier) {
        super(new Properties().stacksTo(1).fireResistant());
        this.tier = tier;
    }

    public DiscTier getTier() {
        return tier;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(tier.getDisplayName()).withStyle(tier.getColor());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return tier.ordinal() >= DiscTier.DIAMOND.ordinal();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            CompoundTag tag = stack.getOrCreateTag();
            ThrowingDiscEntity activeDisc = null;

            if (tag.hasUUID(TAG_ACTIVE_DISC)) {
                Entity found = serverLevel.getEntity(tag.getUUID(TAG_ACTIVE_DISC));
                if (found instanceof ThrowingDiscEntity disc && disc.isAlive()) {
                    activeDisc = disc;
                } else {
                    tag.remove(TAG_ACTIVE_DISC);
                }
            }

            // Shift + клик, пока диск летит -> притягивает игрока к диску
            if (activeDisc != null) {
                if (player.isShiftKeyDown()) {
                    double dist = player.distanceTo(activeDisc);
                    if (dist <= tier.getGrappleRange()) {
                        Vec3 pullVec = activeDisc.position().subtract(player.getEyePosition()).normalize();
                        double pullStrength = Math.min(2.4, 1.1 + dist * 0.05);
                        player.setDeltaMovement(pullVec.scale(pullStrength));
                        player.hurtMarked = true; // Обязательно для синхронизации скорости игрока с клиентом
                        player.fallDistance = 0.0f;

                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0f, 1.3f);
                        activeDisc.setReturning(true);
                        player.getCooldowns().addCooldown(this, 8);
                        return InteractionResultHolder.success(stack);
                    }
                }
                return InteractionResultHolder.pass(stack);
            }

            // Обычный ПКМ -> бросок диска
            ThrowingDiscEntity disc = new ThrowingDiscEntity(level, player, tier, stack.copy());
            Vec3 look = player.getLookAngle();
            disc.shoot(look.x, look.y, look.z, 1.85f, 0.0f);
            level.addFreshEntity(disc);

            tag.putUUID(TAG_ACTIVE_DISC, disc.getUUID());

            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.0f, 1.25f);
            player.getCooldowns().addCooldown(this, 5);
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    public static int getKills(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt(TAG_KILLS) : 0;
    }

    public static void setKills(ItemStack stack, int kills) {
        stack.getOrCreateTag().putInt(TAG_KILLS, kills);
    }

    public static void clearActiveDisc(ItemStack stack, UUID discId) {
        if (stack.hasTag() && stack.getTag().hasUUID(TAG_ACTIVE_DISC)) {
            if (stack.getTag().getUUID(TAG_ACTIVE_DISC).equals(discId)) {
                stack.getTag().remove(TAG_ACTIVE_DISC);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(tier.getSharpnessLabel()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal(tier.getBindingLabel()).withStyle(ChatFormatting.GRAY));

        String dmgText = (tier.getDamage() % 1.0f == 0)
                ? String.valueOf((int) tier.getDamage())
                : String.valueOf(tier.getDamage());

        if (tier.getMaxChains() > 0) {
            tooltip.add(Component.literal("ПКМ - бросить диск. Он отскакивает от стен, бьёт по цепочке "
                            + tier.getMaxChains() + " врагов и возвращается к вам.")
                    .withStyle(ChatFormatting.DARK_GREEN));
        } else {
            tooltip.add(Component.literal("ПКМ - бросить диск. Он отскакивает от стен и возвращается к вам.")
                    .withStyle(ChatFormatting.DARK_GREEN));
        }

        tooltip.add(Component.literal(dmgText + " урона, " + (int) tier.getThrowRange() + " блоков")
                .withStyle(ChatFormatting.YELLOW));

        tooltip.add(Component.literal("Shift + клик, пока диск летит, притягивает вас к нему.")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal((int) tier.getGrappleRange() + " блоков")
                .withStyle(ChatFormatting.YELLOW));

        if (tier.launchesEnemies()) {
            tooltip.add(Component.literal("Подбрасывает поражённых врагов высоко в воздух!")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }

        int kills = getKills(stack);
        tooltip.add(Component.literal("Убийств: " + kills).withStyle(ChatFormatting.GRAY));

        if (tier.getNextTier() != null) {
            int remaining = Math.max(0, tier.getKillsToNext() - kills);
            tooltip.add(Component.literal("До улучшения: " + remaining).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.literal("Максимальный уровень").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }
}
