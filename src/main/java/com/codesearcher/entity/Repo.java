package com.codesearcher.entity;

import lombok.Data;

@Data
public class Repo {
    private Long id;
    private String name;
    private String gitUrl;
    private String gitlabHost;
    private String projectPath;
    /** TOKEN 或 PASSWORD */
    private String authType;
    /** AES加密后存储 */
    private String accessToken;
    private String username;
    /** AES加密后存储 */
    private String password;
    private String branchPrefix;
    /** 逗号分隔多个 */
    private String swaggerPaths;
    private String actuatorPath;
    private String jvmArgs;
    private String springProfile;
    private String createdAt;
    private String updatedAt;
}
