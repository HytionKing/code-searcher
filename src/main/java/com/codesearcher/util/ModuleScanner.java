package com.codesearcher.util;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 扫描 SpringBoot 子模块：识别含有 @SpringBootApplication 的模块。
 * 兼容单模块工程（仓库根就是模块）和多模块工程。
 */
public class ModuleScanner {

    @Data
    @AllArgsConstructor
    public static class Module {
        /** 模块名（pom artifactId 或目录名） */
        private String name;
        /** 相对仓库根的路径，单模块时为 "." */
        private String relativePath;
    }

    public static List<Module> scan(File repoRoot) throws IOException {
        List<Module> result = new ArrayList<>();
        // 先看根 pom 是否本身就是 SpringBoot 启动模块
        if (hasSpringBootApp(repoRoot)) {
            result.add(new Module(repoRoot.getName(), "."));
            // 单模块情况下不再深入扫描子目录
            return result;
        }
        scanRecursive(repoRoot, repoRoot, result, 0);
        return result;
    }

    private static void scanRecursive(File root, File current, List<Module> result, int depth) throws IOException {
        if (depth > 4) return;
        File[] children = current.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (!f.isDirectory()) continue;
            String name = f.getName();
            if (name.startsWith(".") || "target".equals(name) || "node_modules".equals(name)) continue;
            File pom = new File(f, "pom.xml");
            if (pom.exists() && hasSpringBootApp(f)) {
                Path rel = root.toPath().relativize(f.toPath());
                String relStr = rel.toString().replace('\\', '/');
                result.add(new Module(f.getName(), relStr));
            } else if (pom.exists()) {
                // 是模块但不是启动模块，继续向下找
                scanRecursive(root, f, result, depth + 1);
            }
        }
    }

    private static boolean hasSpringBootApp(File moduleDir) throws IOException {
        File src = new File(moduleDir, "src/main/java");
        if (!src.exists()) return false;
        try (Stream<Path> stream = Files.walk(src.toPath())) {
            return stream.filter(p -> p.toString().endsWith(".java"))
                    .anyMatch(ModuleScanner::containsAnnotation);
        }
    }

    private static boolean containsAnnotation(Path javaFile) {
        try {
            String content = new String(Files.readAllBytes(javaFile), StandardCharsets.UTF_8);
            return content.contains("@SpringBootApplication");
        } catch (IOException e) {
            return false;
        }
    }

    public static String detectJarPath(File moduleDir) {
        File targetDir = new File(moduleDir, "target");
        if (!targetDir.exists()) return null;
        File[] jars = targetDir.listFiles((d, n) ->
                n.endsWith(".jar") && !n.endsWith("sources.jar") && !n.endsWith("javadoc.jar") && !n.endsWith(".original"));
        if (jars == null || jars.length == 0) return null;
        File pick = null;
        long maxSize = -1;
        for (File j : jars) {
            if (j.length() > maxSize) {
                maxSize = j.length();
                pick = j;
            }
        }
        return pick == null ? null : pick.getAbsolutePath();
    }

    public static Path workspacePath(String workspaceRoot, String repoName, String branch) {
        String safeBranch = branch.replaceAll("[/\\\\]", "_");
        return Paths.get(workspaceRoot, repoName, safeBranch);
    }
}
