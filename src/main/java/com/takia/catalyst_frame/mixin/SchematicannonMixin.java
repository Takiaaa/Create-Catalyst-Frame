package com.takia.catalyst_frame.mixin;

import java.util.LinkedHashSet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.content.schematics.SchematicPrinter;
import com.simibubi.create.content.schematics.SchematicPrinter.PrintStage;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.schematics.requirement.ItemRequirement.StackRequirement;
import com.takia.catalyst_frame.CatalystFrameBlockItem;

import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * 蓝图大炮打印触媒框架时，内含物需要用桶装物品打印（水桶、熔岩桶、细雪桶等），
 * 消耗桶后把空桶还回大炮连接的容器，避免桶被凭空吞掉。
 */
@Mixin(SchematicannonBlockEntity.class)
public abstract class SchematicannonMixin {
    @Shadow(remap = false)
    public LinkedHashSet<IItemHandler> attachedInventories;

    @Shadow(remap = false)
    public boolean hasCreativeCrate;

    @Shadow(remap = false)
    public SchematicPrinter printer;

    @Inject(method = "grabItemsFromAttachedInventories", at = @At("RETURN"), remap = false)
    private void catalystFrame$returnEmptyBucket(StackRequirement required, boolean simulate,
            CallbackInfoReturnable<Boolean> cir) {
        if (simulate || this.hasCreativeCrate || !cir.getReturnValue()) {
            return;
        }
        if (!catalystFrame$isPrintingFrame()) {
            return;
        }
        ItemStack remainder = catalystFrame$containerRemainder(required.stack);
        if (remainder.isEmpty()) {
            return;
        }
        for (IItemHandler handler : this.attachedInventories) {
            if (handler == null) {
                continue;
            }
            remainder = ItemHandlerHelper.insertItemStacked(handler, remainder, false);
            if (remainder.isEmpty()) {
                return;
            }
        }
        SchematicannonBlockEntity cannon = (SchematicannonBlockEntity) (Object) this;
        if (cannon.getLevel() != null) {
            Block.popResource(cannon.getLevel(), cannon.getBlockPos().above(), remainder);
        }
    }

    /** 只有正在打印触媒框架时才返还，避免改变其它原理图的打印行为 */
    private boolean catalystFrame$isPrintingFrame() {
        if (!this.printer.isLoaded() || this.printer.isErrored()
                || this.printer.getPrintStage() == PrintStage.ENTITIES) {
            return false;
        }
        ItemRequirement requirement = this.printer.getCurrentRequirement();
        if (requirement == null || requirement.isInvalid()) {
            return false;
        }
        for (StackRequirement required : requirement.getRequiredItems()) {
            if (required.stack.getItem() instanceof CatalystFrameBlockItem) {
                return true;
            }
        }
        return false;
    }

    /** 被消耗的桶装物品对应的空桶；没有容器返还物时返回空栈 */
    private static ItemStack catalystFrame$containerRemainder(ItemStack consumed) {
        ItemStack remainder = consumed.getCraftingRemainingItem();
        if (!remainder.isEmpty()) {
            return remainder;
        }
        // 细雪桶这类方块桶没有合成剩余物，但同样应返还空桶
        Item item = consumed.getItem();
        if (item instanceof BucketItem || item instanceof SolidBucketItem) {
            return new ItemStack(Items.BUCKET, consumed.getCount());
        }
        return ItemStack.EMPTY;
    }
}