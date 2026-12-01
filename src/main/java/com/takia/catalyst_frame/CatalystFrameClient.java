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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = CatalystFrame.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = CatalystFrame.MODID, value = Dist.CLIENT)
public class CatalystFrameClient {
    /** Shift 提示的语言键，遵循 Create 的 summary / conditionN / behaviourN 约定 */
    private static final String TOOLTIP_SUMMARY = "tooltip.catalyst_frame.summary";
    private static final String TOOLTIP_CONDITION = "tooltip.catalyst_frame.condition1";
    private static final String TOOLTIP_BEHAVIOUR = "tooltip.catalyst_frame.behaviour1";
    /** Shift 提示按当前语言构建一次后缓存，与 Create 的 ItemDescription.Modifier 行为一致 */
    private static String cachedLanguage;
    private static ItemDescription cachedDescription;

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
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.BODILESS_FAN_CATALYST_FRAME_ITEM.get(), renderer),
                CatalystFrame.BODILESS_FAN_CATALYST_FRAME_ITEM.get());
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.FAN_CATALYST_FRAME_PANEL_ITEM.get(), renderer),
                CatalystFrame.FAN_CATALYST_FRAME_PANEL_ITEM.get());
        event.registerItem(SimpleCustomRenderer.create(CatalystFrame.FAN_CATALYST_FRAME_DUCT_ITEM.get(), renderer),
                CatalystFrame.FAN_CATALYST_FRAME_DUCT_ITEM.get());
    }

    /**
     * 在内容物提示行之后插入 Shift 展开提示：按住 Shift 时显示概要、行为条件与行为说明，
     * 未按住时只显示「按住 Shift 查看概要」一行，结构与 Create 的物品提示一致。
     * 事件在原版提示构建完成后才触发，末尾追加会落在注册 ID 行之后，因此必须按下标插入。
     */
    @SubscribeEvent
    static void addDescriptionTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof CatalystFrameBlockItem)) {
            return;
        }
        // 第 0 行是物品名；内容物行由 appendHoverText 紧随其后，故提示块插入到内容物行的下一行
        int index = 1;
        Player player = event.getEntity();
        if (player != null && CatalystFrameBlockEntity.getContentName(stack, player.level().registryAccess()) != null) {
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