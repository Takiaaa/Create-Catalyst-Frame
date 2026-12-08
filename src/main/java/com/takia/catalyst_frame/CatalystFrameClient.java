package com.takia.catalyst_frame;

import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import com.takia.catalyst_frame.client.CatalystFrameItemRenderer;
import com.takia.catalyst_frame.client.CatalystFrameRenderer;

import net.createmod.catnip.lang.FontHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@OnlyIn(Dist.CLIENT)
public class CatalystFrameClient {
    private static final String TOOLTIP_SUMMARY = "tooltip.catalyst_frame.summary";
    private static final String TOOLTIP_CONDITION = "tooltip.catalyst_frame.condition1";
    private static final String TOOLTIP_BEHAVIOUR = "tooltip.catalyst_frame.behaviour1";
    private static String cachedLanguage;
    private static ItemDescription cachedDescription;

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(CatalystFrameClient::onClientSetup);
        modEventBus.addListener(CatalystFrameClient::registerRenderers);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(CatalystFrameClient::addDescriptionTooltip);
    }

    static void onClientSetup(FMLClientSetupEvent event) {
        CatalystFrame.LOGGER.info("HELLO FROM CLIENT SETUP");
        CatalystFrame.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }

    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CatalystFrame.CATALYST_FRAME_BLOCK_ENTITY.get(),
                CatalystFrameRenderer::new);
    }

    static void addDescriptionTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof CatalystFrameBlockItem)) {
            return;
        }
        int index = 1;
        Player player = event.getEntity();
        if (player != null && CatalystFrameBlockEntity.getContentName(stack) != null) {
            index++;
        }
        event.getToolTip().addAll(index, getDescription().getCurrentLines());
    }

    private static ItemDescription getDescription() {
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        if (!language.equals(cachedLanguage)) {
            cachedLanguage = language;
            ItemDescription.Builder builder = new ItemDescription.Builder(FontHelper.Palette.STANDARD_CREATE);
            builder.addSummary(I18n.get(TOOLTIP_SUMMARY));
            builder.addBehaviour(I18n.get(TOOLTIP_CONDITION), I18n.get(TOOLTIP_BEHAVIOUR));
            cachedDescription = builder.build();
        }
        return cachedDescription;
    }
}