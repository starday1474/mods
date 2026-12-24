package dev.goddessrpg.spell.client;

import dev.goddessrpg.GoddessRpg;
import dev.goddessrpg.spell.entity.SpellEntities;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Spells are only particles for now; replace these to give them a model. */
@EventBusSubscriber(modid = GoddessRpg.MODID, value = Dist.CLIENT)
public final class SpellRenderers {
    private SpellRenderers() {}

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(SpellEntities.PROJECTILE.get(), NoopRenderer::new);
        e.registerEntityRenderer(SpellEntities.FIELD.get(), NoopRenderer::new);
    }
}
