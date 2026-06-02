package com.codesearcher.service;

import com.codesearcher.config.AppProperties;
import com.codesearcher.entity.Repo;
import com.codesearcher.entity.Task;
import com.codesearcher.entity.TaskModule;
import com.codesearcher.mapper.RepoMapper;
import com.codesearcher.mapper.TaskMapper;
import com.codesearcher.mapper.TaskModuleMapper;
import com.codesearcher.util.ModuleScanner;
import com.codesearcher.util.PortPool;
import com.codesearcher.util.ProcessManager;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class TaskService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TaskMapper taskMapper;
    private final TaskModuleMapper moduleMapper;
    private final RepoMapper repoMapper;
    private final AppProperties props;
    private final GitLabService gitLabService;
    private final BuildLaunchService buildLaunchService;
    private final ProcessManager processManager;
    private final PortPool portPool;

    public TaskService(TaskMapper taskMapper, TaskModuleMapper moduleMapper, RepoMapper repoMapper,
                       AppProperties props, GitLabService gitLabService,
                       BuildLaunchService buildLaunchService, ProcessManager processManager,
                       PortPool portPool) {
        this.taskMapper = taskMapper;
        this.moduleMapper = moduleMapper;
        this.repoMapper = repoMapper;
        this.props = props;
        this.gitLabService = gitLabService;
        this.buildLaunchService = buildLaunchService;
        this.processManager = processManager;
        this.portPool = portPool;
    }

    public Task createTask(Long repoId, List<String> branches, List<String> selectedModules, String createdBy) {
        Repo repo = repoMapper.selectById(repoId);
        if (repo == null) throw new IllegalArgumentException("仓库不存在: " + repoId);
        Task task = new Task();
        task.setRepoId(repoId);
        task.setRepoName(repo.getName());
        task.setBranches(String.join(",", branches));
        task.setModules(selectedModules == null ? "" : String.join(",", selectedModules));
        task.setStatus("PENDING");
        task.setCreatedBy(createdBy);
        task.setCreatedAt(LocalDateTime.now().format(FMT));
        taskMapper.insert(task);

        // 预生成 task_module 占位（按分支，模块在 clone 后再确定）
        for (String b : branches) {
            TaskModule m = new TaskModule();
            m.setTaskId(task.getId());
            m.setBranch(b);
            m.setModuleName("(pending)");
            m.setStatus("PENDING");
            moduleMapper.insert(m);
        }
        return task;
    }

    @Async("taskExecutor")
    public void runTaskAsync(Long taskId) {
        Task task = taskMapper.selectById(taskId);
        if (task == null) return;
        taskMapper.updateStatus(taskId, "RUNNING", null, LocalDateTime.now().format(FMT), null);

        Repo repo = repoMapper.selectById(task.getRepoId());
        List<String> branches = Arrays.asList(task.getBranches().split(","));
        Set<String> selected = new HashSet<>();
        if (StringUtils.isNotBlank(task.getModules())) {
            for (String s : task.getModules().split(",")) {
                if (!s.trim().isEmpty()) selected.add(s.trim());
            }
        }

        // 清理 PENDING 的占位 module（按分支后续重建）
        List<TaskModule> placeholders = moduleMapper.selectByTaskId(taskId);
        for (TaskModule p : placeholders) {
            if ("(pending)".equals(p.getModuleName())) {
                // 后续真实模块用 update 会更复杂，干脆先删除占位
                p.setStatus("STOPPED");
                p.setErrorMessage("placeholder removed");
                moduleMapper.update(p);
            }
        }

        int successCount = 0;
        int failCount = 0;

        for (String branch : branches) {
            try {
                Path workPath = ModuleScanner.workspacePath(props.getWorkspace().getRoot(), repo.getName(), branch);
                File workDir = workPath.toFile();
                Files.createDirectories(workDir.getParentFile().toPath());

                File branchLogFile = new File("./build-logs", "task-" + taskId + "/" + safe(branch) + "-clone.log");
                String authedUrl = gitLabService.buildAuthedGitUrl(repo);
                buildLaunchService.cloneOrPull(repo, branch, workDir, authedUrl, branchLogFile);

                List<ModuleScanner.Module> detected = ModuleScanner.scan(workDir);
                if (detected.isEmpty()) {
                    BuildLaunchService.appendLog(branchLogFile, "ERROR: 未检测到任何 SpringBoot 启动模块");
                    recordBranchFailure(taskId, branch, "未检测到 SpringBoot 启动模块", branchLogFile);
                    failCount++;
                    continue;
                }

                // 用户指定了模块名则按名字过滤
                List<ModuleScanner.Module> targets = detected;
                if (!selected.isEmpty()) {
                    targets = detected.stream()
                            .filter(m -> selected.contains(m.getName()))
                            .collect(Collectors.toList());
                    if (targets.isEmpty()) {
                        BuildLaunchService.appendLog(branchLogFile, "ERROR: 用户指定的模块在该分支不存在: " + selected);
                        recordBranchFailure(taskId, branch, "指定模块不存在: " + selected, branchLogFile);
                        failCount++;
                        continue;
                    }
                }

                List<String> modulePaths = targets.stream()
                        .map(ModuleScanner.Module::getRelativePath)
                        .filter(p -> !".".equals(p))
                        .collect(Collectors.toList());

                File buildLogFile = new File("./build-logs", "task-" + taskId + "/" + safe(branch) + "-build.log");
                try {
                    buildLaunchService.mavenBuild(workDir, modulePaths, buildLogFile);
                } catch (Exception ex) {
                    for (ModuleScanner.Module m : targets) {
                        TaskModule rec = newModuleRecord(taskId, branch, m, "FAILED",
                                "编译失败: " + ex.getMessage(), buildLogFile);
                        moduleMapper.insert(rec);
                    }
                    failCount++;
                    continue;
                }

                // 对每个模块串行启动 + 探测（防止资源争抢）
                for (ModuleScanner.Module m : targets) {
                    File moduleDir = ".".equals(m.getRelativePath()) ? workDir : new File(workDir, m.getRelativePath());
                    File launchLog = new File("./build-logs", "task-" + taskId + "/" + safe(branch) + "-" + m.getName() + "-launch.log");
                    TaskModule rec = newModuleRecord(taskId, branch, m, "STARTING", null, launchLog);
                    moduleMapper.insert(rec);

                    try {
                        BuildLaunchService.LaunchResult r = buildLaunchService.launchAndProbe(repo, rec, moduleDir, launchLog);
                        rec.setStatus("SUCCESS");
                        rec.setPort(r.port);
                        rec.setPid(r.pid);
                        rec.setPgid(r.pgid);
                        rec.setStartedAt(LocalDateTime.now().format(FMT));
                        rec.setKeepAliveUntil(LocalDateTime.now()
                                .plusMinutes(props.getWorkspace().getKeepAliveMinutes())
                                .format(FMT));
                        moduleMapper.update(rec);
                        successCount++;
                    } catch (Exception ex) {
                        log.warn("module launch failed: {}", ex.getMessage());
                        rec.setStatus("FAILED");
                        rec.setErrorMessage(truncate(ex.getMessage(), 500));
                        rec.setFinishedAt(LocalDateTime.now().format(FMT));
                        if (rec.getPort() != null) portPool.release(rec.getPort());
                        moduleMapper.update(rec);
                        failCount++;
                    }
                }
            } catch (Exception ex) {
                log.error("branch failed: {} {}", branch, ex.getMessage(), ex);
                recordBranchFailure(taskId, branch, ex.getMessage(), null);
                failCount++;
            }
        }

        String status;
        if (failCount == 0) status = "SUCCESS";
        else if (successCount == 0) status = "FAILED";
        else status = "PARTIAL";
        String summary = String.format("成功: %d, 失败: %d", successCount, failCount);
        taskMapper.updateStatus(taskId, status, summary, null, LocalDateTime.now().format(FMT));
    }

    private void recordBranchFailure(Long taskId, String branch, String msg, File logFile) {
        TaskModule rec = new TaskModule();
        rec.setTaskId(taskId);
        rec.setBranch(branch);
        rec.setModuleName("(branch)");
        rec.setStatus("FAILED");
        rec.setErrorMessage(truncate(msg, 500));
        rec.setLogFile(logFile == null ? null : logFile.getAbsolutePath());
        rec.setFinishedAt(LocalDateTime.now().format(FMT));
        moduleMapper.insert(rec);
    }

    private TaskModule newModuleRecord(Long taskId, String branch, ModuleScanner.Module m,
                                       String status, String err, File logFile) {
        TaskModule rec = new TaskModule();
        rec.setTaskId(taskId);
        rec.setBranch(branch);
        rec.setModuleName(m.getName());
        rec.setModulePath(m.getRelativePath());
        rec.setStatus(status);
        rec.setErrorMessage(err);
        rec.setLogFile(logFile == null ? null : logFile.getAbsolutePath());
        return rec;
    }

    private String safe(String s) {
        return s.replaceAll("[/\\\\:?*\"<>|]", "_");
    }

    private String truncate(String s, int n) {
        if (s == null) return null;
        return s.length() > n ? s.substring(0, n) : s;
    }

    public List<Task> listAll() { return taskMapper.selectAll(); }
    public Task get(Long id) { return taskMapper.selectById(id); }
    public List<TaskModule> getModules(Long taskId) { return moduleMapper.selectByTaskId(taskId); }

    public String readLog(Long moduleId, int maxBytes) throws IOException {
        TaskModule m = moduleMapper.selectById(moduleId);
        if (m == null || m.getLogFile() == null) return "";
        File f = new File(m.getLogFile());
        if (!f.exists()) return "(日志文件不存在: " + f.getAbsolutePath() + ")";
        long size = f.length();
        long start = Math.max(0, size - maxBytes);
        byte[] buf = new byte[(int) Math.min(maxBytes, size)];
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r")) {
            raf.seek(start);
            raf.readFully(buf);
        }
        return new String(buf, StandardCharsets.UTF_8);
    }

    public void stopModule(Long moduleId) {
        TaskModule m = moduleMapper.selectById(moduleId);
        if (m == null || m.getPid() == null) return;
        processManager.killTree(m.getPid(), m.getPgid());
        if (m.getPort() != null) portPool.release(m.getPort());
        m.setStatus("STOPPED");
        m.setFinishedAt(LocalDateTime.now().format(FMT));
        moduleMapper.update(m);
    }

    public void deleteTask(Long taskId) {
        List<TaskModule> mods = moduleMapper.selectByTaskId(taskId);
        for (TaskModule m : mods) {
            if (m.getPid() != null && ("SUCCESS".equals(m.getStatus()) || "STARTING".equals(m.getStatus()))) {
                processManager.killTree(m.getPid(), m.getPgid());
                if (m.getPort() != null) portPool.release(m.getPort());
            }
        }
        moduleMapper.deleteByTaskId(taskId);
        taskMapper.deleteById(taskId);
    }
}
