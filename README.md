# Code Searcher

代码合并自助验证系统 —— 团队同事在本地一键拉取 / 编译 / 启动各仓库各分支的 SpringBoot 服务，自动校验 actuator + swagger 通过性，避免每次大版本上线时人工逐个站点本地启动验证。

## 技术栈
- SpringBoot 2.7.18 (JDK 1.8)
- MyBatis + sqlite-jdbc
- GitLab4J-API
- Thymeleaf + 原生 JS

## 启动
```bash
mvn clean package -DskipTests
java -jar target/code-searcher.jar
```
访问 http://localhost:8080，默认账号 `admin / admin123`（在 `application.yml` 修改）。

## 配置
所有可调项都在 `application.yml` 的 `app:` 段：
- `app.workspace.root`：克隆代码 / 编译产物目录
- `app.workspace.keep-alive-minutes`：启动成功后保留多少分钟（默认 5），到期自动 kill
- `app.maven.home` / `app.maven.settings-xml`：Maven 私服配置
- `app.port-pool.start/end`：服务启动端口池
- `app.task.max-concurrent`：并发任务数
- `app.task.startup-timeout-seconds`：单个服务启动超时
- `app.health-check.swagger-paths`：默认 swagger 探测路径列表
- `app.auth.users`：内置登录账号

## 校验流程
1. 克隆 / fetch 分支
2. 扫描带 `@SpringBootApplication` 的子模块（用户指定则按名字过滤）
3. `mvn -pl <modules> -am clean package`
4. 对每个模块 `java -jar`，从启动日志匹配端口
5. 探测 `/actuator/health`
6. 按配置顺序探测 swagger 路径，任一成功即视为通过
7. 标记 SUCCESS，N 分钟后自动 kill

## 跨平台
- Linux: 用 `setsid` 启动建立进程组，kill 时 `kill -- -<pgid>`
- Windows: `taskkill /T /F /PID <pid>` 递归杀子进程

## 数据
- SQLite 文件：`./data/app.db`
- 应用日志：`./logs/app.log`
- 构建/启动日志：`./build-logs/task-<id>/`
- 克隆工作区：`./workspace/<repo>/<branch>/`
