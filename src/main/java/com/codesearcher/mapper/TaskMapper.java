package com.codesearcher.mapper;

import com.codesearcher.entity.Task;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TaskMapper {
    int insert(Task task);
    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("summary") String summary,
                     @Param("startedAt") String startedAt,
                     @Param("finishedAt") String finishedAt);
    int deleteById(@Param("id") Long id);
    Task selectById(@Param("id") Long id);
    List<Task> selectAll();
    List<Task> selectRecent(@Param("limit") int limit);
}
