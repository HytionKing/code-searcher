package com.codesearcher.controller;

import com.codesearcher.entity.Repo;
import com.codesearcher.service.GitLabService;
import com.codesearcher.service.RepoService;
import org.gitlab4j.api.GitLabApiException;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/repos")
public class RepoController {

    private final RepoService repoService;
    private final GitLabService gitLabService;

    public RepoController(RepoService repoService, GitLabService gitLabService) {
        this.repoService = repoService;
        this.gitLabService = gitLabService;
    }

    @GetMapping
    public List<Repo> list() {
        List<Repo> all = repoService.list();
        // 输出时清空敏感字段，前端编辑时留空表示"保持不变"
        for (Repo r : all) {
            r.setAccessToken(r.getAccessToken() == null ? null : "***");
            r.setPassword(r.getPassword() == null ? null : "***");
        }
        return all;
    }

    @GetMapping("/{id}")
    public Repo get(@PathVariable Long id) {
        Repo r = repoService.get(id);
        if (r != null) {
            r.setAccessToken(r.getAccessToken() == null ? null : "***");
            r.setPassword(r.getPassword() == null ? null : "***");
        }
        return r;
    }

    @PostMapping
    public Map<String, Object> save(@RequestBody Repo repo) {
        if (repo.getAccessToken() != null && "***".equals(repo.getAccessToken())) repo.setAccessToken(null);
        if (repo.getPassword() != null && "***".equals(repo.getPassword())) repo.setPassword(null);
        repoService.save(repo);
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("id", repo.getId());
        return r;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        repoService.delete(id);
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        return r;
    }

    @GetMapping("/{id}/branches")
    public Map<String, Object> branches(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        Repo repo = repoService.get(id);
        if (repo == null) {
            r.put("success", false);
            r.put("message", "仓库不存在");
            return r;
        }
        try {
            List<String> bs = gitLabService.listBranches(repo);
            r.put("success", true);
            r.put("branches", bs);
        } catch (GitLabApiException e) {
            r.put("success", false);
            r.put("message", e.getMessage());
        }
        return r;
    }

    @PostMapping("/{id}/test")
    public Map<String, Object> testConnection(@PathVariable Long id) {
        Map<String, Object> r = new HashMap<>();
        Repo repo = repoService.get(id);
        if (repo == null) {
            r.put("success", false);
            r.put("message", "仓库不存在");
            return r;
        }
        boolean ok = gitLabService.testConnection(repo);
        r.put("success", ok);
        r.put("message", ok ? "连接成功" : "连接失败");
        return r;
    }
}
