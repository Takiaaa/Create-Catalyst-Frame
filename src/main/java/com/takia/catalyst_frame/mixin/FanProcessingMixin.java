package com.takia.catalyst_frame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessing;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.takia.catalyst_frame.MultiCatalystType;

import net.minecraft.world.level.Level;

/**
 * 传送带上的物品会把处理类型记进 {@code TransportedItemStack#processedBy}，并在存档时要求该类型
 * 能在注册表中取到 id，否则直接抛异常。合成类型不在注册表中，因此这里先挑出真正能加工该物品的
 * 子类型再交给原版逻辑，避免多触媒生效时传送带上的物品导致存档崩溃。
 */
@Mixin(FanProcessing.class)
public abstract class FanProcessingMixin {
    @ModifyVariable(method = "applyProcessing(Lcom/simibubi/create/content/kinetics/belt/transport/TransportedItemStack;Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/kinetics/fan/processing/FanProcessingType;)Lcom/simibubi/create/content/kinetics/belt/behaviour/TransportedItemStackHandlerBehaviour$TransportedResult;",
            at = @At("HEAD"), argsOnly = true, remap = false)
    private static FanProcessingType catalystFrame$selectTransportedType(FanProcessingType type,
            TransportedItemStack transported, Level world, FanProcessingType originalType) {
        if (type instanceof MultiCatalystType multi) {
            FanProcessingType selected = multi.select(transported.stack, world);
            return selected != null ? selected : multi.primary();
        }
        return type;
    }
}