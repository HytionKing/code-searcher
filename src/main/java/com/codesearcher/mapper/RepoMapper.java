package com.codesearcher.mapper;

import com.codesearcher.entity.Repo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface RepoMapper {
    int insert(Repo repo);
    int update(Repo repo);
    int deleteById(@Param("id") Long id);
    Repo selectById(@Param("id") Long id);
    Repo selectByName(@Param("name") String name);
    List<Repo> selectAll();
}
