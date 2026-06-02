package com.codesearcher.service;

import com.codesearcher.config.AppProperties;
import com.codesearcher.entity.Repo;
import com.codesearcher.util.AesUtil;
import lombok.extern.slf4j.Slf4j;
import org.gitlab4j.api.GitLabApi;
import org.gitlab4j.api.GitLabApiException;
import org.gitlab4j.api.models.Branch;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class GitLabService {

    private final AppProperties props;

    public GitLabService(AppProperties props) {
        this.props = props;
    }

    public List<String> listBranches(Repo repo) throws GitLabApiException {
        String host = repo.getGitlabHost();
        String projectPath = repo.getProjectPath();
        if (host == null || host.isEmpty() || projectPath == null || projectPath.isEmpty()) {
            throw new GitLabApiException("仓库未配置 gitlabHost / projectPath");
        }
        GitLabApi api = buildApi(repo);
        try {
            List<Branch> branches = api.getRepositoryApi().getBranches(projectPath);
            String prefix = repo.getBranchPrefix();
            if (prefix == null || prefix.isEmpty()) {
                prefix = props.getGitlab().getDefaultBranchPrefix();
            }
            String finalPrefix = prefix == null ? "" : prefix;
            return branches.stream()
                    .map(Branch::getName)
                    .filter(n -> finalPrefix.isEmpty() || n.startsWith(finalPrefix))
                    .sorted()
                    .collect(Collectors.toList());
        } finally {
            api.close();
        }
    }

    public boolean testConnection(Repo repo) {
        try {
            GitLabApi api = buildApi(repo);
            api.getProjectApi().getProject(repo.getProjectPath());
            api.close();
            return true;
        } catch (Exception e) {
            log.warn("GitLab connection failed: {}", e.getMessage());
            return false;
        }
    }

    private GitLabApi buildApi(Repo repo) throws GitLabApiException {
        String secret = props.getAuth().getSecretKey();
        if ("PASSWORD".equalsIgnoreCase(repo.getAuthType())) {
            String pwd = AesUtil.decrypt(repo.getPassword(), secret);
            return GitLabApi.oauth2Login(repo.getGitlabHost(), repo.getUsername(), pwd);
        }
        String token = AesUtil.decrypt(repo.getAccessToken(), secret);
        return new GitLabApi(repo.getGitlabHost(), token);
    }

    /**
     * 生成带认证的克隆 URL
     */
    public String buildAuthedGitUrl(Repo repo) {
        String url = repo.getGitUrl();
        if (url == null || url.isEmpty()) return url;
        String secret = props.getAuth().getSecretKey();
        if ("PASSWORD".equalsIgnoreCase(repo.getAuthType())) {
            String pwd = AesUtil.decrypt(repo.getPassword(), secret);
            return injectCredential(url, repo.getUsername(), pwd);
        }
        // TOKEN 方式：用 oauth2:<token>
        String token = AesUtil.decrypt(repo.getAccessToken(), secret);
        if (token == null || token.isEmpty()) return url;
        return injectCredential(url, "oauth2", token);
    }

    private String injectCredential(String url, String user, String pwd) {
        if (url.startsWith("http://")) {
            return "http://" + urlEncode(user) + ":" + urlEncode(pwd) + "@" + url.substring("http://".length());
        }
        if (url.startsWith("https://")) {
            return "https://" + urlEncode(user) + ":" + urlEncode(pwd) + "@" + url.substring("https://".length());
        }
        return url;
    }

    private String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s;
        }
    }
}
