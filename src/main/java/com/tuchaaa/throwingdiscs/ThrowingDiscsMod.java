package com.tuchaaa.throwingdiscs;

import com.tuchaaa.throwingdiscs.client.ThrowingDiscRenderer;
import com.tuchaaa.throwingdiscs.entity.ThrowingDiscEntity;
import com.tuchaaa.throwingdiscs.item.ThrowingDiscItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

@Mod(ThrowingDiscsMod.MODID)
public class ThrowingDiscsMod {
    public static final String MODID = "throwingdiscs";

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    public static final Map<DiscTier, RegistryObject<Item>> DISC_ITEMS = new EnumMap<>(DiscTier.class);

    static {
        for (DiscTier tier : DiscTier.values()) {
            DISC_ITEMS.put(tier, ITEMS.register(tier.getId(), () -> new ThrowingDiscItem(tier)));
        }
    }

    public static final RegistryObject<EntityType<ThrowingDiscEntity>> THROWING_DISC_ENTITY =
            ENTITIES.register("throwing_disc", () -> EntityType.Builder.<ThrowingDiscEntity>of(
                            ThrowingDiscEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.25f)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("throwing_disc"));

    public ThrowingDiscsMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(this::addCreative);

        MinecraftForge.EVENT_BUS.register(this);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            DISC_ITEMS.values().forEach(item -> event.accept(item.get()));
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;

        Entity attacker = event.getSource().getEntity();
        ServerPlayer killer = null;

        if (attacker instanceof ServerPlayer sp) {
            killer = sp;
        } else if (event.getSource().getDirectEntity() instanceof ThrowingDiscEntity disc
                && disc.getOwner() instanceof ServerPlayer sp) {
            killer = sp;
        }

        if (killer == null) return;

        // Можно ограничить только игроками: if (!(event.getEntity() instanceof Player)) return;
        processDiscKillUpgrade(killer);
    }

    private void processDiscKillUpgrade(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!(stack.getItem() instanceof ThrowingDiscItem discItem)) continue;

            DiscTier currentTier = discItem.getTier();
            int newKills = ThrowingDiscItem.getKills(stack) + 1;
            ThrowingDiscItem.setKills(stack, newKills);

            DiscTier nextTier = currentTier.getNextTier();
            if (nextTier != null && newKills >= currentTier.getKillsToNext()) {
                ItemStack upgraded = new ItemStack(DISC_ITEMS.get(nextTier).get());
                // В видео счётчик убийств продолжает расти дальше (напр., Железный: 3, Кварцевый: 6)
                // Поэтому сохраняем общий счётчик, либо сбрасываем по желанию.
                // Чтобы работало как в DiscTier.killsToNext (относительный или накопительный),
                // здесь переносим остаток (0) для следующего порога:
                ThrowingDiscItem.setKills(upgraded, 0);
                player.getInventory().setItem(i, upgraded);

                // Отображение заголовка как в видео
                player.connection.send(new ClientboundSetTitleTextPacket(
                        Component.literal("Диск улучшен!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
                player.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.literal(nextTier.getDisplayName()).withStyle(nextTier.getColor())));

                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
            break; // Улучшаем первый найденный диск
        }
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientEvents {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(THROWING_DISC_ENTITY.get(), ThrowingDiscRenderer::new);
        }
    }
}
