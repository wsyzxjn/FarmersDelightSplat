package io.ib67.fdsplat.resource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TomatoSplatModelsTest {
    @Test
    void generatedLowModelKeepsMatchingGeometryAndUvRange() {
        String json = TomatoSplatModels.clippedModelJson("tomato_splat_fade2", 0, 11);

        assertTrue(json.contains("\"from\": [0, 0, 8]"));
        assertTrue(json.contains("\"to\": [11, 16, 8]"));
        assertTrue(json.contains("\"uv\": [0, 0, 11, 16]"));
        assertTrue(json.contains("fdsplat:item/tomato_splat_fade2"));
    }

    @Test
    void generatedHighModelStartsAtTheSameCutLine() {
        String json = TomatoSplatModels.clippedModelJson("tomato_splat", 11, 16);

        assertTrue(json.contains("\"from\": [11, 0, 8]"));
        assertTrue(json.contains("\"to\": [16, 16, 8]"));
        assertTrue(json.contains("\"uv\": [11, 0, 16, 16]"));
    }

    @Test
    void fadeAndVariantNamingShareOneSource() {
        assertEquals(5, TomatoSplatModels.fadeModelCount());
        assertEquals("item/tomato_splat", TomatoSplatModels.fadeModel(0));
        assertEquals("item/tomato_splat_fade3", TomatoSplatModels.fadeModel(3));
        assertEquals("item/tomato_splat_high_11_fade3",
                TomatoSplatModels.modelPath(TomatoSplatModels.fadeModel(3), "high_11"));
    }
}
