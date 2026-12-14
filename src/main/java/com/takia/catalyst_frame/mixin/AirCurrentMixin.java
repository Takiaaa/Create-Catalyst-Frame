package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessing;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.takia.catalyst_frame.MultiCatalystType;

import net.minecraft.world.entity.item.ItemEntity;

/**
 * 悬浮物品的加工进度按处理类型在注册表里的 id 记录，而合成类型不是注册表实体，
 * 原版取不到 id 会直接抛异常。这里只针对这一处调用替换为合成类型中真正能加工该物品的子类型。
 *
 * <p>框架类型的解析本身已由 {@link FanProcessingTypeMixin} 统一接管，
 * 因此不再需要逐个拦截 {@code rebuild} / {@code findAffectedHandlers} 里的查询调用点。
 */
@Mixin(AirCurrent.class)
public abstract class AirCurrentMixin {
    @Redirect(method = "tickAffectedEntities", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessing;applyProcessing(Lnet/minecraft/world/entity/item/ItemEntity;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Z"))
    private static boolean catalystFrame$applyProcessing(ItemEntity entity, FanProcessingType type) {
        if (type instanceof MultiCatalystType multi) {
            FanProcessingType selected = multi.select(entity.getItem(), entity.level());
            return selected != null && FanProcessing.applyProcessing(entity, selected);
        }
        return FanProcessing.applyProcessing(entity, type);
    }
}
