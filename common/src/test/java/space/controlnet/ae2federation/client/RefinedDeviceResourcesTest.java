package space.controlnet.ae2federation.client;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Guards the shipped Beam Converter and Quantum Cube models that the client picks by position. */
final class RefinedDeviceResourcesTest {
    /** RefinedDeviceBakedModel asks for a slice of every member of each size, and the renderer for each core layer. */
    @Test void quantumCubeHasASliceForEveryMemberAndEachCoreLayer() throws Exception {
        var names = new java.util.ArrayList<String>(java.util.List.of("quantum_cube_core_centre", "quantum_cube_core_outer",
                "quantum_cube_core_inner"));
        for (int edge = 3; edge <= 5; edge++) for (int x = 0; x < edge; x++) for (int y = 0; y < edge; y++)
            for (int z = 0; z < edge; z++) names.add("quantum_cube_" + edge + "_" + x + y + z);
        int drawn = 0;
        for (var name : names) {
            try (var input = getClass().getResourceAsStream("/assets/ae2federation/models/block/" + name + ".json")) {
                assertNotNull(input, name);
                var model = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals("ae2federation:block/quantum_cube/quantum_cube", model.getAsJsonObject("textures").get("0").getAsString());
                for (var element : model.getAsJsonArray("elements")) {
                    for (var corner : new String[]{"from", "to"}) for (var c : element.getAsJsonObject().getAsJsonArray(corner)) {
                        assertTrue(c.getAsDouble() >= -16 && c.getAsDouble() <= 32, name);
                    }
                    drawn++;
                }
            }
        }
        assertTrue(drawn > 0);
    }
    @Test void standaloneBlocksHaveNativeCubeFacesAndOpaqueDedicatedTextures() throws Exception {
        for (var name : new String[]{"quantum_cube"}) {
            try (var input = getClass().getResourceAsStream("/assets/ae2federation/models/block/"+name+".json")) {
                assertNotNull(input);
                var model = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals("minecraft:block/cube", model.get("parent").getAsString(), name+" must render without a custom item wrapper");
                var textures = model.getAsJsonObject("textures");
                for (var face : new String[]{"north", "south", "east", "west", "up", "down", "particle"}) {
                    var id = textures.get(face).getAsString();
                    assertTrue(id.startsWith("ae2federation:block/"+name+"/"), name+" / "+face);
                    try (var png = getClass().getResourceAsStream("/assets/ae2federation/textures/"+id.split(":")[1]+".png")) {
                        assertNotNull(png, id);
                        var image = javax.imageio.ImageIO.read(png);
                        assertEquals(16, image.getWidth());
                        assertEquals(16, image.getHeight());
                        for (int y=0;y<16;y++) for (int x=0;x<16;x++) assertEquals(255,image.getRGB(x,y)>>>24);
                    }
                }
            }
        }
    }

    /**
     * The converter's blockstate picks exactly one model for every state: the artist's converter when unformed and as a
     * 1x1x2 rear member, the artist's head as the front member, a slice of the artist's 2x2 model for a member with one
     * connection on each axis across its facing and at least one along it, and the converter (only its particle) for
     * any other member, which draws its slice of the 3x3x4 model chosen by position.
     */
    @Test void converterStatesPickTheArtistsModels() throws Exception {
        com.google.gson.JsonArray parts;
        try (var input = getClass().getResourceAsStream("/assets/ae2federation/blockstates/beam_converter.json")) {
            assertNotNull(input);
            parts = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonArray("multipart");
        }
        var sides = new String[]{"down", "up", "north", "south", "west", "east"};
        var opposite = java.util.Map.of("down", "up", "up", "down", "north", "south", "south", "north", "west", "east",
                "east", "west");
        int heads = 0;
        var slices = new java.util.TreeMap<String, Integer>();
        for (var facing : sides) for (var formed : new String[]{"false", "true"}) for (int bits = 0; bits < 64; bits++) {
            var state = new java.util.HashMap<String, String>();
            state.put("facing", facing);
            state.put("formed", formed);
            for (int i = 0; i < 6; i++) state.put(sides[i], (bits >> i & 1) == 1 ? "true" : "false");
            var selected = new java.util.ArrayList<String>();
            for (var part : parts) {
                if (matches(part.getAsJsonObject().get("when"), state)) {
                    selected.add(part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
                }
            }
            assertEquals(1, selected.size(), state.toString());
            boolean head = formed.equals("true") && bits == 1 << java.util.List.of(sides).indexOf(opposite.get(facing));
            if (head) heads++;
            var model = selected.get(0);
            if (model.startsWith("ae2federation:block/beam_converter_large_")) {
                slices.merge(model.substring(model.lastIndexOf('_') + 1), 1, Integer::sum);
                continue;
            }
            assertEquals(head ? "ae2federation:block/beam_converter_head" : "ae2federation:block/beam_converter",
                    model, state.toString());
        }
        assertEquals(6, heads);
        // Twelve slices (two by two across, three layers), each once per facing.
        assertEquals(12, slices.size(), slices.toString());
        slices.values().forEach(count -> assertEquals(6, count, slices.toString()));
        // Facing south, the model's +x is east, +y up and its front south: the rear lower-west member is slice 000, the
        // front upper-east one 112.
        assertEquals(java.util.List.of("ae2federation:block/beam_converter_large_000"), models(parts, "south",
                "east", "up", "south"));
        assertEquals(java.util.List.of("ae2federation:block/beam_converter_large_112"), models(parts, "south",
                "west", "down", "north"));
        assertEquals(java.util.List.of("ae2federation:block/beam_converter_large_011"), models(parts, "south",
                "east", "down", "north", "south"));
    }

    /** The models a formed converter facing {@code facing} gets with exactly the {@code connected} sides joined. */
    private static java.util.List<String> models(com.google.gson.JsonArray parts, String facing, String... connected) {
        var state = new java.util.HashMap<String, String>();
        state.put("facing", facing);
        state.put("formed", "true");
        for (var side : new String[]{"down", "up", "north", "south", "west", "east"}) state.put(side, "false");
        for (var side : connected) state.put(side, "true");
        var selected = new java.util.ArrayList<String>();
        for (var part : parts) {
            if (matches(part.getAsJsonObject().get("when"), state)) {
                selected.add(part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
            }
        }
        return selected;
    }

    private static boolean matches(com.google.gson.JsonElement condition, java.util.Map<String, String> state) {
        var object = condition.getAsJsonObject();
        if (object.has("AND")) {
            for (var child : object.getAsJsonArray("AND")) if (!matches(child, state)) return false;
            return true;
        }
        if (object.has("OR")) {
            for (var child : object.getAsJsonArray("OR")) if (matches(child, state)) return true;
            return false;
        }
        for (var entry : object.entrySet()) {
            if (!state.get(entry.getKey()).equals(entry.getValue().getAsString())) return false;
        }
        return true;
    }
}
