package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.takia.catalyst_frame.FanCatalystTags;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;

/**
 * 捕获触媒标签：方块状态的 {@code BlockState#is} 与流体的 {@code FluidState#is} 最终都会调用
 * {@code Holder.Reference#is(TagKey)}，因此在这里记录判定逻辑查询过的每一个标签。
 */
@Mixin(Holder.Reference.class)
public abstract class HolderReferenceMixin {
    @Inject(method = "is(Lnet/minecraft/tags/TagKey;)Z", at = @At("HEAD"))
    private void catalystFrame$recordQueriedTag(TagKey<?> tag, CallbackInfoReturnable<Boolean> cir) {
        FanCatalystTags.record(tag);
    }
}