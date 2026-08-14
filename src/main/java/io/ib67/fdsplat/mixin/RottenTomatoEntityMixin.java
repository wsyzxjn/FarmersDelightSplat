package io.ib67.fdsplat.mixin;

import io.ib67.fdsplat.tomato.TomatoSplatHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vectorwing.farmersdelight.common.entity.RottenTomatoEntity;

/**
 * 只负责一件事:腐烂番茄命中方块时,把碰撞信息(SERVER level + 精确位置 + 碰撞面)
 * 交给 {@link TomatoSplatHandler} 创建印记。生命周期逻辑全部在印记 holder 里。
 */
@Mixin(RottenTomatoEntity.class)
public abstract class RottenTomatoEntityMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void fdsplat$spawnSplatOnBlockHit(HitResult hitResult, CallbackInfo ci) {
        if (hitResult instanceof BlockHitResult blockHit
                && ((Entity) (Object) this).level() instanceof ServerLevel level) {
            TomatoSplatHandler.spawn(level, blockHit);
        }
    }
}
