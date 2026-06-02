package com.codesearcher.entity;

import lombok.Data;

@Data
public class Task {
    private Long id;
    private Long repoId;
    private String repoName;
    /** 逗号分隔的分支名 */
    private String branches;
    /** 逗号分隔的指定模块名；为空表示自动检测全部 */
    private String modules;
    /** PENDING/RUNNING/SUCCESS/FAILED/PARTIAL */
    private String status;
    private String summary;
    private String createdBy;
    private String createdAt;
    private String startedAt;
    private String finishedAt;
}
