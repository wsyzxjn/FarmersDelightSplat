package io.ib67.fdsplat;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import io.ib67.fdsplat.resource.TomatoSplatModels;
import net.fabricmc.api.ModInitializer;

/**
 * Farmer's Delight 纯服务端增强。自定义内容经 Polymer 伪装,原版客户端即可游玩。
 */
public class FarmersDelightSplat implements ModInitializer {
    public static final String MOD_ID = "farmersdelightsplat";
    public static final String ASSET_NAMESPACE = "fdsplat";

    @Override
    public void onInitialize() {
        PolymerResourcePackUtils.addModAssets(MOD_ID);
        PolymerResourcePackUtils.RESOURCE_PACK_CREATION_EVENT.register(TomatoSplatModels::addGeneratedModels);
    }
}
