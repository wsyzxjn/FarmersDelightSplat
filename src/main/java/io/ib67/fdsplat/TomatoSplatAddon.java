package io.ib67.fdsplat;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import io.ib67.fdsplat.resource.TomatoSplatModels;
import net.fabricmc.api.ModInitializer;

/**
 * 独立纯服务端 addon:Farmer's Delight 腐烂番茄命中方块时留下临时番茄汁印记。
 *
 * <p>客户端保持纯原版:印记通过 Polymer Virtual Entity 的 ItemDisplay 渲染,
 * 模型/贴图经服务器资源包分发({@link PolymerResourcePackUtils#addModAssets}),
 * 因此本 mod 只需要装在服务器上。
 */
public class TomatoSplatAddon implements ModInitializer {
    public static final String MOD_ID = "fd-splat";
    public static final String ASSET_NAMESPACE = "fdsplat";

    @Override
    public void onInitialize() {
        // 把 assets/fdsplat(模型 + 贴图)加入 Polymer 生成的服务器资源包
        PolymerResourcePackUtils.addModAssets(MOD_ID);
        // 折角占比以 1/16 为一档动态生成裁剪模型,避免在 resources 中维护大量重复 JSON。
        PolymerResourcePackUtils.RESOURCE_PACK_CREATION_EVENT.register(TomatoSplatModels::addGeneratedModels);
    }
}
