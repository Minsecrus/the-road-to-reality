package com.trtr.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 进度树全覆盖（docs/022 五、docs/030 接线）：生成脚本写下的每个节点，要么判据是原版触发器（背包里有某物、
 * 对方块用物品，达成由原版结算），要么是 trtr:milestone 且它的 id 出现在主代码里（设备或背包扫描调用
 * {@code Milestones.award}），要么在 {@code ProgressLinks.UNREACHABLE} 里挂了名。页根节点由
 * {@code Milestones.onEarned} 点亮，不单独数。单元测试的类路径上没有 Minecraft，所以 UNREACHABLE
 * 从 ProgressLinks 的源码里读出来，而不是加载那个类。
 */
class ProgressionCoverageTest {
    private static final Path NODES = Path.of("src/main/resources/data/trtr/advancement/trtr");
    private static final Path MAIN = Path.of("src/main/java");
    private static final Pattern MILESTONE_ID = Pattern.compile("\"trtr:milestone\"[^}]*\"id\":\\s*\"([^\"]+)\"", Pattern.DOTALL);
    private static final Path LINKS = MAIN.resolve("com/trtr/integration/ProgressLinks.java");
    private static final Pattern UNREACHABLE_SET = Pattern.compile("UNREACHABLE\\s*=\\s*java\\.util\\.Set\\.of\\(([^)]*)\\)", Pattern.DOTALL);

    /** ProgressLinks.UNREACHABLE 的内容，从源码里读（类路径上没有 Minecraft，加载不了那个类）。 */
    private static Set<String> unreachable() throws IOException {
        Matcher matcher = UNREACHABLE_SET.matcher(Files.readString(LINKS));
        assertTrue(matcher.find(), "ProgressLinks.UNREACHABLE must exist");
        Matcher ids = Pattern.compile("\"([^\"]+)\"").matcher(matcher.group(1));
        Set<String> found = new java.util.HashSet<>();
        while (ids.find()) {
            found.add(ids.group(1));
        }
        return found;
    }

    @Test
    void everyMilestoneNodeIsAwardedInTheCodeOrDeclaredUnreachable() throws IOException {
        String code;
        try (Stream<Path> sources = Files.walk(MAIN)) {
            StringBuilder all = new StringBuilder();
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                all.append(Files.readString(source));
            }
            code = all.toString();
        }
        Set<String> unreachable = unreachable();
        List<String> milestones = new ArrayList<>();
        List<String> unawarded = new ArrayList<>();
        try (Stream<Path> nodes = Files.walk(NODES)) {
            for (Path node : nodes.filter(path -> path.toString().endsWith(".json")).toList()) {
                Matcher matcher = MILESTONE_ID.matcher(Files.readString(node));
                while (matcher.find()) {
                    String id = matcher.group(1);
                    milestones.add(id);
                    if (id.endsWith("/root") || unreachable.contains(id)) {
                        continue;
                    }
                    if (!code.contains('"' + id + '"')) {
                        unawarded.add(id);
                    }
                }
            }
        }
        assertTrue(milestones.size() > 60, "Most nodes use the milestone trigger, found " + milestones.size());
        assertTrue(unawarded.isEmpty(),
                unawarded.size() + " node(s) that nothing awards and that are not declared unreachable: " + unawarded);
    }

    /** UNREACHABLE 只许列真实存在的节点 id，防止拼错后白挂名。 */
    @Test
    void theUnreachableListNamesRealNodes() throws IOException {
        for (String id : unreachable()) {
            assertTrue(Files.exists(NODES.resolve(id + ".json")), "Unknown node in UNREACHABLE: " + id);
        }
    }
}
