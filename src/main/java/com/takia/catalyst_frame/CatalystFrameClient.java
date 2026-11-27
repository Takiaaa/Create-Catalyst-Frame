package com.takia.catalyst_frame;

import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import com.takia.catalyst_frame.client.CatalystFrameItemRenderer;
import com.takia.catalyst_frame.client.CatalystFrameRenderer;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = CatalystFrame.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = CatalystFrame.MODID, value = Dist.CLIENT)
public class CatalystFrameClient {
    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Some client setup code
        CatalystFrame.LOGGER.info("HELLO FROM CLIENT SETUP");
        CatalystFrame.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CatalystFrame.CATALYST_FRAME_BLOCK_ENTITY.get(),
                CatalystFrameRenderer::new);
    }

    /**
     * 物品形式的内容物渲染：四种触媒框架物品共用同一个自定义渲染器。
     * {@link SimpleCustomRenderer#create} 同时会把物品登记到 Create 的自定义物品模型体系中，
     * 使物品模型被替换为可供自定义渲染的包装模型。
     */
    @SubscribeEvent
    static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        CatalystFrameItemRenderer renderer = new CatalystFrameItemRenderer();
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.FAN_CATALYST_FRAME_ITEM.get(), renderer),
                CatalystFrame.FAN_CATALYST_FRAME_ITEM.get());
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.SMALL_FAN_CATALYST_FRAME_ITEM.get(), renderer),
                CatalystFrame.SMALL_FAN_CATALYST_FRAME_ITEM.get());
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.FAN_CATALYST_FRAME_PANEL_ITEM.get(), renderer),
                CatalystFrame.FAN_CATALYST_FRAME_PANEL_ITEM.get());
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.FAN_CATALYST_FRAME_DUCT_ITEM.get(), renderer),
                CatalystFrame.FAN_CATALYST_FRAME_DUCT_ITEM.get());
    }
}