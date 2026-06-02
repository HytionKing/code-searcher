package com.codesearcher.service;

import com.codesearcher.entity.TaskModule;
import com.codesearcher.mapper.TaskModuleMapper;
import com.codesearcher.util.PortPool;
import com.codesearcher.util.ProcessManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Component
public class KeepAliveSweeper {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TaskModuleMapper moduleMapper;
    private final ProcessManager processManager;
    private final PortPool portPool;

    public KeepAliveSweeper(TaskModuleMapper moduleMapper, ProcessManager processManager, PortPool portPool) {
        this.moduleMapper = moduleMapper;
        this.processManager = processManager;
        this.portPool = portPool;
    }

    @Scheduled(fixedDelay = 30000)
    public void sweep() {
        List<TaskModule> list = moduleMapper.selectAliveModules();
        LocalDateTime now = LocalDateTime.now();
        for (TaskModule m : list) {
            if (m.getKeepAliveUntil() == null) continue;
            try {
                LocalDateTime deadline = LocalDateTime.parse(m.getKeepAliveUntil(), FMT);
                if (now.isAfter(deadline)) {
                    log.info("auto-stop module {} (taskId={})", m.getModuleName(), m.getTaskId());
                    if (m.getPid() != null) processManager.killTree(m.getPid(), m.getPgid());
                    if (m.getPort() != null) portPool.release(m.getPort());
                    m.setStatus("STOPPED");
                    m.setFinishedAt(now.format(FMT));
                    moduleMapper.update(m);
                }
            } catch (Exception e) {
                log.warn("sweep error: {}", e.getMessage());
            }
        }
    }
}
