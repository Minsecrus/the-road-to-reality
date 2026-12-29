package com.trtr;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 方块状态文件与方块类对得上：客户端不在测试里跑，属性名写错、少写一个朝向只会在客户端显示成紫黑块。
 * 这里只读 JSON：每个状态恰好落在一个 variants 里；multipart 的条件只提到方块真有的属性和取值。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class BlockStateFileGameTests {
    @GameTest(template = "empty")
    public static void everyBlockStateHasExactlyOneModel(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals(TRTR.MODID)) {
                check(id.getPath(), block.getStateDefinition(), problems);
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems, first: " + String.join("; ", problems.subList(0, Math.min(5, problems.size()))));
        helper.succeed();
    }

    private static void check(String name, StateDefinition<Block, BlockState> states, List<String> problems) {
        JsonObject file;
        try (InputStream in = TRTR.class.getResourceAsStream("/assets/trtr/blockstates/" + name + ".json")) {
            if (in == null) {
                problems.add(name + " has no block state file");
                return;
            }
            file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException error) {
            problems.add(name + ": " + error);
            return;
        }
        if (file.has("multipart")) {
            for (JsonElement part : file.getAsJsonArray("multipart")) {
                if (part.getAsJsonObject().has("when")) {
                    condition(name, part.getAsJsonObject().getAsJsonObject("when"), states, problems);
                }
            }
            return;
        }
        List<Map<Property<?>, Comparable<?>>> variants = new ArrayList<>();
        for (String key : file.getAsJsonObject("variants").keySet()) {
            Map<Property<?>, Comparable<?>> wanted = new HashMap<>();
            for (String pair : key.split(",")) {
                if (!pair.isEmpty()) {
                    String[] parts = pair.split("=", 2);
                    Property<?> property = known(name, parts[0], parts[1], states, problems);
                    if (property != null) wanted.put(property, property.getValue(parts[1]).orElseThrow());
                }
            }
            variants.add(wanted);
        }
        for (BlockState state : states.getPossibleStates()) {
            long matching = variants.stream().filter(wanted -> wanted.entrySet().stream()
                    .allMatch(entry -> state.getValue(entry.getKey()).equals(entry.getValue()))).count();
            if (matching != 1) problems.add(state + " has " + matching + " models");
        }
    }

    private static void condition(String name, JsonObject when, StateDefinition<Block, BlockState> states, List<String> problems) {
        for (String key : when.keySet()) {
            if (key.equals("OR") || key.equals("AND")) {
                when.getAsJsonArray(key).forEach(term -> condition(name, term.getAsJsonObject(), states, problems));
            } else {
                for (String value : when.get(key).getAsString().split("\\|")) {
                    known(name, key, value, states, problems);
                }
            }
        }
    }

    private static Property<?> known(String name, String key, String value, StateDefinition<Block, BlockState> states, List<String> problems) {
        Property<?> property = states.getProperty(key);
        if (property == null || property.getValue(value).isEmpty()) {
            problems.add(name + " has no " + key + "=" + value);
            return null;
        }
        return property;
    }
}
