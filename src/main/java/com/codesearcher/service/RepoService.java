package com.codesearcher.service;

import com.codesearcher.config.AppProperties;
import com.codesearcher.entity.Repo;
import com.codesearcher.mapper.RepoMapper;
import com.codesearcher.util.AesUtil;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class RepoService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RepoMapper mapper;
    private final AppProperties props;

    public RepoService(RepoMapper mapper, AppProperties props) {
        this.mapper = mapper;
        this.props = props;
    }

    public List<Repo> list() {
        return mapper.selectAll();
    }

    public Repo get(Long id) {
        return mapper.selectById(id);
    }

    public void save(Repo repo) {
        String now = LocalDateTime.now().format(FMT);
        String secret = props.getAuth().getSecretKey();
        if (repo.getAccessToken() != null && !repo.getAccessToken().isEmpty()) {
            repo.setAccessToken(AesUtil.encrypt(repo.getAccessToken(), secret));
        }
        if (repo.getPassword() != null && !repo.getPassword().isEmpty()) {
            repo.setPassword(AesUtil.encrypt(repo.getPassword(), secret));
        }
        if (repo.getId() == null) {
            repo.setCreatedAt(now);
            repo.setUpdatedAt(now);
            mapper.insert(repo);
        } else {
            // 如果编辑时密钥字段留空，保留原值
            Repo old = mapper.selectById(repo.getId());
            if (old != null) {
                if (repo.getAccessToken() == null || repo.getAccessToken().isEmpty()) {
                    repo.setAccessToken(old.getAccessToken());
                }
                if (repo.getPassword() == null || repo.getPassword().isEmpty()) {
                    repo.setPassword(old.getPassword());
                }
                repo.setCreatedAt(old.getCreatedAt());
            }
            repo.setUpdatedAt(now);
            mapper.update(repo);
        }
    }

    public void delete(Long id) {
        mapper.deleteById(id);
    }
}
