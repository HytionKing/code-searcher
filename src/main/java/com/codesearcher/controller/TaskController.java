package com.codesearcher.controller;

import com.codesearcher.entity.Task;
import com.codesearcher.entity.TaskModule;
import com.codesearcher.service.TaskService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public List<Task> list() { return taskService.listAll(); }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        Task t = taskService.get(id);
        List<TaskModule> ms = taskService.getModules(id);
        r.put("task", t);
        r.put("modules", ms);
        return r;
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody CreateReq req,
                                      @AuthenticationPrincipal UserDetails user) {
        Task task = taskService.createTask(req.repoId, req.branches, req.modules,
                user == null ? "anonymous" : user.getUsername());
        taskService.runTaskAsync(task.getId());
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("taskId", task.getId());
        return r;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        taskService.deleteTask(id);
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        return r;
    }

    @PostMapping("/modules/{moduleId}/stop")
    public Map<String, Object> stop(@PathVariable Long moduleId) {
        taskService.stopModule(moduleId);
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        return r;
    }

    @GetMapping("/modules/{moduleId}/log")
    public Map<String, Object> log(@PathVariable Long moduleId,
                                   @RequestParam(defaultValue = "200000") int maxBytes) throws IOException {
        Map<String, Object> r = new HashMap<>();
        r.put("content", taskService.readLog(moduleId, maxBytes));
        return r;
    }

    public static class CreateReq {
        public Long repoId;
        public List<String> branches;
        public List<String> modules;
    }
}
