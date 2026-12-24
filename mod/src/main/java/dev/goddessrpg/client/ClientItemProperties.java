package dev.goddessrpg.client;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.item.RpgItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Model predicates. Vanilla registers {@code blocking} for its own shield only. */
@EventBusSubscriber(modid = GoddessRpg.MODID, value = Dist.CLIENT)
public final class ClientItemProperties {
    private ClientItemProperties() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemProperties.register(RpgItems.TRAINING_SHIELD.get(),
                ResourceLocation.withDefaultNamespace("blocking"),
                (stack, level, user, seed) -> user != null && user.isUsingItem() && user.getUseItem() == stack ? 1F : 0F));
    }
}
