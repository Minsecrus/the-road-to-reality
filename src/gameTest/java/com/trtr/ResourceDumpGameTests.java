package com.trtr;

import java.io.IOException;

import com.trtr.check.RegistryDump;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 把登记表写到 {@code run/m0-gametest/trtr-registry-dump.json}，给 {@code scripts/check_resources.py} 用
 * （docs/032）。不检验任何玩法。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ResourceDumpGameTests {
    @GameTest(template = "empty")
    public static void registryDumpIsWritten(GameTestHelper helper) {
        try {
            RegistryDump.write(helper.getLevel().getServer(), FMLPaths.GAMEDIR.get());
            com.trtr.check.WikiDump.write(helper.getLevel().getServer(), FMLPaths.GAMEDIR.get()); // scripts/export_wiki.py
        } catch (IOException error) {
            helper.fail("could not write the registry dump: " + error);
        }
        helper.succeed();
    }
}
