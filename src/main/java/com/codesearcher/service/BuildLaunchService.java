package com.codesearcher.service;

import com.codesearcher.config.AppProperties;
import com.codesearcher.entity.Repo;
import com.codesearcher.entity.TaskModule;
import com.codesearcher.mapper.TaskModuleMapper;
import com.codesearcher.util.ModuleScanner;
import com.codesearcher.util.OsUtil;
import com.codesearcher.util.PortPool;
import com.codesearcher.util.ProcessManager;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class BuildLaunchService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern PORT_PATTERN = Pattern.compile("Tomcat started on port[s]?[\\(\\)0-9 ]*[: ]\\s*(\\d+)");
    private static final Pattern STARTED_PATTERN = Pattern.compile("Started\\s+\\w+\\s+in\\s+[\\d\\.]+\\s+seconds");

    private final AppProperties props;
    private final PortPool portPool;
    private final ProcessManager processManager;
    private final TaskModuleMapper moduleMapper;

    public BuildLaunchService(AppProperties props,
                              PortPool portPool,
                              ProcessManager processManager,
                              TaskModuleMapper moduleMapper) {
        this.props = props;
        this.portPool = portPool;
        this.processManager = processManager;
        this.moduleMapper = moduleMapper;
    }

    /**
     * 拉取代码：存在则 fetch+reset，不存在则 clone。
     */
    public void cloneOrPull(Repo repo, String branch, File workDir, String authedUrl, File logFile) throws Exception {
        appendLog(logFile, "==================== CLONE/PULL ====================");
        appendLog(logFile, "branch: " + branch);
        appendLog(logFile, "workDir: " + workDir.getAbsolutePath());

        File gitDir = new File(workDir, ".git");
        if (gitDir.exists()) {
            runCommand(workDir, logFile, props.getTask().getBuildTimeoutSeconds(),
                    "git", "fetch", "--all", "--prune");
            runCommand(workDir, logFile, props.getTask().getBuildTimeoutSeconds(),
                    "git", "reset", "--hard", "origin/" + branch);
        } else {
            workDir.getParentFile().mkdirs();
            runCommand(workDir.getParentFile(), logFile, props.getTask().getBuildTimeoutSeconds(),
                    "git", "clone", "--branch", branch, "--single-branch", authedUrl, workDir.getName());
        }
    }

    /**
     * 执行 Maven 编译。
     * @param modulePaths 模块相对路径列表；为 null/空 表示编译整个工程
     */
    public void mavenBuild(File workDir, List<String> modulePaths, File logFile) throws Exception {
        appendLog(logFile, "==================== MAVEN BUILD ====================");
        List<String> cmd = new ArrayList<>();
        cmd.add(OsUtil.mvnExecutable(props.getMaven().getHome()));
        if (StringUtils.isNotBlank(props.getMaven().getSettingsXml())) {
            cmd.add("-s");
            cmd.add(props.getMaven().getSettingsXml());
        }
        if (modulePaths != null && !modulePaths.isEmpty()) {
            cmd.add("-pl");
            cmd.add(String.join(",", modulePaths));
            cmd.add("-am");
        }
        cmd.addAll(Arrays.asList(props.getMaven().getBuildArgs().split("\\s+")));
        runCommand(workDir, logFile, props.getTask().getBuildTimeoutSeconds(), cmd.toArray(new String[0]));
    }

    /**
     * 启动 java -jar 并探测启动结果。
     * 返回值：探测成功时返回检测到的端口；失败抛异常。
     */
    public LaunchResult launchAndProbe(Repo repo, TaskModule module, File moduleDir, File logFile) throws Exception {
        appendLog(logFile, "==================== LAUNCH ====================");
        String jarPath = ModuleScanner.detectJarPath(moduleDir);
        if (jarPath == null) {
            throw new IllegalStateException("未找到可执行 jar (target/*.jar)");
        }
        module.setJarPath(jarPath);

        int port = portPool.acquire();
        if (port < 0) throw new IllegalStateException("端口池已满，无可用端口");

        // 构造启动命令
        List<String> cmd = new ArrayList<>();
        if (OsUtil.isLinux()) {
            cmd.add("setsid");
        }
        cmd.add("java");
        if (StringUtils.isNotBlank(repo.getJvmArgs())) {
            cmd.addAll(Arrays.asList(repo.getJvmArgs().trim().split("\\s+")));
        }
        cmd.add("-jar");
        cmd.add(jarPath);
        // 覆盖端口（Nacos 中也可能指定端口，但这里以 --server.port 覆盖优先）
        cmd.add("--server.port=" + port);
        if (StringUtils.isNotBlank(repo.getSpringProfile())) {
            cmd.add("--spring.profiles.active=" + repo.getSpringProfile());
        }

        appendLog(logFile, "CMD: " + String.join(" ", cmd));

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(moduleDir);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        long pid = ProcessManager.pidOf(process);
        long pgid = OsUtil.isLinux() ? pid : -1; // setsid 后 pgid == pid
        module.setPid(pid);
        module.setPgid(pgid > 0 ? pgid : null);
        module.setPort(port);

        // 起一个线程把进程输出追加到 logFile，同时检测启动完成
        StartupWatcher watcher = new StartupWatcher(process, logFile);
        Thread t = new Thread(watcher, "launch-watch-" + module.getId());
        t.setDaemon(true);
        t.start();

        int timeoutSec = props.getTask().getStartupTimeoutSeconds();
        long deadline = System.currentTimeMillis() + timeoutSec * 1000L;
        Integer detectedPort = null;
        while (System.currentTimeMillis() < deadline) {
            if (!process.isAlive()) {
                throw new IllegalStateException("进程意外退出，退出码=" + process.exitValue());
            }
            if (watcher.isStarted()) {
                detectedPort = watcher.getDetectedPort() != null ? watcher.getDetectedPort() : port;
                break;
            }
            Thread.sleep(props.getHealthCheck().getProbeIntervalMs());
        }
        if (detectedPort == null) {
            // 启动超时
            processManager.killTree(pid, pgid > 0 ? pgid : null);
            portPool.release(port);
            throw new IllegalStateException("启动超时(" + timeoutSec + "s)未检测到 Started 日志");
        }

        appendLog(logFile, "==================== HEALTH PROBE ====================");
        // actuator 检测
        String actPath = StringUtils.isNotBlank(repo.getActuatorPath())
                ? repo.getActuatorPath() : props.getHealthCheck().getActuatorPath();
        boolean actuatorOk = probeHttp("http://127.0.0.1:" + detectedPort + actPath, logFile);
        if (!actuatorOk) {
            appendLog(logFile, "WARN: actuator 探测失败 " + actPath);
        }

        // swagger 探测
        List<String> swaggerCandidates = resolveSwaggerPaths(repo);
        String hitSwagger = null;
        for (String path : swaggerCandidates) {
            String url = "http://127.0.0.1:" + detectedPort + path;
            if (probeHttp(url, logFile)) {
                hitSwagger = path;
                break;
            }
        }
        if (hitSwagger == null) {
            processManager.killTree(pid, pgid > 0 ? pgid : null);
            portPool.release(port);
            throw new IllegalStateException("swagger 探测失败，所有候选路径均未命中: " + swaggerCandidates);
        }
        appendLog(logFile, "swagger OK: " + hitSwagger);

        LaunchResult r = new LaunchResult();
        r.port = detectedPort;
        r.pid = pid;
        r.pgid = pgid > 0 ? pgid : null;
        r.swaggerHit = hitSwagger;
        r.actuatorOk = actuatorOk;
        return r;
    }

    private List<String> resolveSwaggerPaths(Repo repo) {
        if (StringUtils.isNotBlank(repo.getSwaggerPaths())) {
            List<String> list = new ArrayList<>();
            for (String s : repo.getSwaggerPaths().split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) list.add(t);
            }
            return list;
        }
        return props.getHealthCheck().getSwaggerPaths();
    }

    private boolean probeHttp(String url, File logFile) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setInstanceFollowRedirects(true);
            int code = conn.getResponseCode();
            appendLog(logFile, "GET " + url + " -> " + code);
            return code >= 200 && code < 400;
        } catch (Exception e) {
            appendLog(logFile, "GET " + url + " -> ERROR: " + e.getMessage());
            return false;
        }
    }

    private void runCommand(File workDir, File logFile, int timeoutSec, String... cmd) throws Exception {
        appendLog(logFile, "$ " + String.join(" ", cmd));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(workDir);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        StringBuilder tail = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                appendLog(logFile, line);
                if (tail.length() < 2000) tail.append(line).append("\n");
            }
        }
        boolean ok = p.waitFor(timeoutSec, java.util.concurrent.TimeUnit.SECONDS);
        if (!ok) {
            p.destroyForcibly();
            throw new IllegalStateException("命令超时: " + String.join(" ", cmd));
        }
        if (p.exitValue() != 0) {
            throw new IllegalStateException("命令失败 exitCode=" + p.exitValue() + ": " + String.join(" ", cmd));
        }
    }

    public static synchronized void appendLog(File logFile, String line) {
        try {
            logFile.getParentFile().mkdirs();
            try (PrintWriter pw = new PrintWriter(new FileWriter(logFile, true))) {
                pw.println("[" + LocalDateTime.now().format(FMT) + "] " + line);
            }
        } catch (IOException e) {
            log.warn("appendLog failed: {}", e.getMessage());
        }
    }

    public static class LaunchResult {
        public int port;
        public long pid;
        public Long pgid;
        public String swaggerHit;
        public boolean actuatorOk;
    }

    /** 实时读取子进程输出 + 检测 Started 日志和端口 */
    private static class StartupWatcher implements Runnable {
        private final Process process;
        private final File logFile;
        private volatile boolean started = false;
        private volatile Integer detectedPort = null;

        StartupWatcher(Process process, File logFile) {
            this.process = process;
            this.logFile = logFile;
        }

        public boolean isStarted() { return started; }
        public Integer getDetectedPort() { return detectedPort; }

        @Override
        public void run() {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    appendLog(logFile, line);
                    if (detectedPort == null) {
                        Matcher m = PORT_PATTERN.matcher(line);
                        if (m.find()) {
                            try { detectedPort = Integer.parseInt(m.group(1)); } catch (Exception ignored) {}
                        }
                    }
                    if (!started && STARTED_PATTERN.matcher(line).find()) {
                        started = true;
                    }
                }
            } catch (IOException e) {
                appendLog(logFile, "log read error: " + e.getMessage());
            }
        }
    }
}
