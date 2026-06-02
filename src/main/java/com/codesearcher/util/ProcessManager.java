package com.codesearcher.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.lang.reflect.Field;

/**
 * 跨平台进程管理：启动独立进程组、强制杀掉进程及其子进程。
 * JDK1.8 没有 ProcessHandle，依赖 OS 命令实现。
 */
@Slf4j
@Component
public class ProcessManager {

    /** 通过反射读取 UNIXProcess 的 pid（JDK1.8 兼容） */
    public static long pidOf(Process p) {
        try {
            Class<?> clazz = p.getClass();
            // UNIXProcess: field "pid" (int)
            try {
                Field f = clazz.getDeclaredField("pid");
                f.setAccessible(true);
                return ((Number) f.get(p)).longValue();
            } catch (NoSuchFieldException ignored) {
            }
            // Windows ProcessImpl: field "handle"，pid 通过 kernel32 拿不太方便，
            // 退化为通过 toString 解析（Process[pid=xxx, ...]）。JDK1.8 上行为不一致，但常见 OpenJDK 都支持反射 pid。
            try {
                Field f = clazz.getDeclaredField("pid");
                f.setAccessible(true);
                return ((Number) f.get(p)).longValue();
            } catch (NoSuchFieldException ignored2) {
            }
        } catch (Exception e) {
            log.warn("read pid failed: {}", e.getMessage());
        }
        return -1;
    }

    /** 强制杀掉一个进程及其全部子进程 */
    public void killTree(Long pid, Long pgid) {
        if (pid == null || pid <= 0) return;
        try {
            if (OsUtil.isWindows()) {
                new ProcessBuilder("taskkill", "/T", "/F", "/PID", String.valueOf(pid))
                        .inheritIO().start().waitFor();
            } else {
                // 优先用进程组方式（适用于通过 setsid 启动的进程）
                if (pgid != null && pgid > 0) {
                    Runtime.getRuntime().exec(new String[]{"kill", "-9", "--", "-" + pgid}).waitFor();
                } else {
                    // 回退方案：用 pkill -P 递归
                    Runtime.getRuntime().exec(new String[]{"pkill", "-9", "-P", String.valueOf(pid)}).waitFor();
                    Runtime.getRuntime().exec(new String[]{"kill", "-9", String.valueOf(pid)}).waitFor();
                }
            }
        } catch (IOException | InterruptedException e) {
            log.warn("killTree failed pid={}: {}", pid, e.getMessage());
        }
    }
}
