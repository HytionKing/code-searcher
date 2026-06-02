package com.codesearcher.mapper;

import com.codesearcher.entity.TaskModule;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TaskModuleMapper {
    int insert(TaskModule module);
    int update(TaskModule module);
    int deleteByTaskId(@Param("taskId") Long taskId);
    TaskModule selectById(@Param("id") Long id);
    List<TaskModule> selectByTaskId(@Param("taskId") Long taskId);
    /** 查所有处于 SUCCESS 但未到 keep_alive_until 截止的 */
    List<TaskModule> selectAliveModules();
    /** 查所有非终态(用于启动时清理僵尸数据) */
    List<TaskModule> selectActiveModules();
}
