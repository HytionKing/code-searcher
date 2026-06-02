package com.codesearcher.entity;

import lombok.Data;

@Data
public class TaskModule {
    private Long id;
    private Long taskId;
    private String branch;
    private String moduleName;
    private String modulePath;
    /** PENDING/CLONING/BUILDING/STARTING/SUCCESS/FAILED/STOPPED */
    private String status;
    private Integer port;
    private Long pid;
    /** Linux 进程组ID */
    private Long pgid;
    private String jarPath;
    private String logFile;
    private String errorMessage;
    private String startedAt;
    private String finishedAt;
    private String keepAliveUntil;
}
