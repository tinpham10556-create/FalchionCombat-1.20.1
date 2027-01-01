package com.falchioncombat;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(FalchionCombatMod.MOD_ID)
public class FalchionCombatMod {
    public static final String MOD_ID = "falchioncombat";

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    public static final RegistryObject<Item> FALCHION_SWORD = ITEMS.register("falchion_sword",
            () -> new FalchionWeaponItem(Tiers.IRON, 4, -2.2F, new Item.Properties().durability(650), 0));

    public static final RegistryObject<Item> IRON_HALBERD = ITEMS.register("iron_halberd",
            () -> new FalchionWeaponItem(Tiers.IRON, 6, -2.7F, new Item.Properties().durability(720), 1));

    public static final RegistryObject<Item> KNIGHT_CLAYMORE = ITEMS.register("knight_claymore",
            () -> new FalchionWeaponItem(Tiers.DIAMOND, 8, -3.0F, new Item.Properties().durability(980), 2));

    public static final RegistryObject<Item> DUEL_HORN = ITEMS.register("duel_horn",
            () -> new DuelHornItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<CreativeModeTab> FALCHION_TAB = TABS.register("falchion_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.falchioncombat"))
                    .icon(() -> new ItemStack(KNIGHT_CLAYMORE.get()))
                    .displayItems((params, output) -> {
                        output.accept(FALCHION_SWORD.get());
                        output.accept(IRON_HALBERD.get());
                        output.accept(KNIGHT_CLAYMORE.get());
                        output.accept(DUEL_HORN.get());
                    })
                    .build());

    public FalchionCombatMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modEventBus);
        TABS.register(modEventBus);
        MinecraftForge.EVENT_BUS.register(CombatEventHandler.class);
    }
}
