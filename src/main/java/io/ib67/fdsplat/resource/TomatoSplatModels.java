package io.ib67.fdsplat.resource;

import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import io.ib67.fdsplat.FarmersDelightSplat;

/** 番茄污渍运行时模型命名与资源包生成的唯一来源。 */
public final class TomatoSplatModels {
    private static final String BASE_MODEL = "item/tomato_splat";
    private static final String[] FADE_SUFFIXES = {"", "_fade1", "_fade2", "_fade3", "_fade4"};

    private TomatoSplatModels() {
    }

    public static int fadeModelCount() {
        return FADE_SUFFIXES.length;
    }

    public static String fadeModel(int index) {
        return BASE_MODEL + FADE_SUFFIXES[index];
    }

    public static String modelPath(String fadeModel, String modelVariant) {
        if (modelVariant == null) {
            return fadeModel;
        }
        if (!fadeModel.startsWith(BASE_MODEL)) {
            throw new IllegalArgumentException("Unexpected tomato splat model: " + fadeModel);
        }
        return BASE_MODEL + "_" + modelVariant + fadeModel.substring(BASE_MODEL.length());
    }

    public static void addGeneratedModels(ResourcePackBuilder builder) {
        // 命中点仍在原面上,所以原面至少占一半:切线位置只需要 8/16 ~ 15/16。
        for (int cut = 8; cut <= 15; cut++) {
            addFoldSide(builder, "low_" + String.format("%02d", cut), 0, cut);
            addFoldSide(builder, "high_" + String.format("%02d", cut), cut, 16);
        }
    }

    private static void addFoldSide(ResourcePackBuilder builder, String variant, int fromX, int toX) {
        for (String fadeSuffix : FADE_SUFFIXES) {
            String name = "tomato_splat_" + variant + fadeSuffix;
            String texture = "tomato_splat" + fadeSuffix;
            builder.addStringData(resourcePath("models", name), clippedModelJson(texture, fromX, toX));
            builder.addStringData(resourcePath("items", name), itemModelJson(name));
        }
    }

    private static String resourcePath(String type, String name) {
        return "assets/" + FarmersDelightSplat.ASSET_NAMESPACE + "/" + type + "/item/" + name + ".json";
    }

    static String clippedModelJson(String texture, int fromX, int toX) {
        return """
                {
                  "textures": {"particle": "fdsplat:item/%s"},
                  "elements": [{
                    "from": [%d, 0, 8],
                    "to": [%d, 16, 8],
                    "faces": {
                      "south": {"uv": [%d, 0, %d, 16], "texture": "#particle"},
                      "north": {"uv": [%d, 0, %d, 16], "texture": "#particle"}
                    }
                  }]
                }
                """.formatted(texture, fromX, toX, fromX, toX, fromX, toX);
    }

    static String itemModelJson(String modelName) {
        return """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "fdsplat:item/%s"
                  }
                }
                """.formatted(modelName);
    }
}
