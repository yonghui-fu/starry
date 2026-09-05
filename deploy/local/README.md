# Starry 本地部署

## 包结构

解压后目录：

```
starry-{timestamp}/
├── starry-app-{version}.jar   # 后端 fat jar
├── dist/                       # 前端静态文件
├── application.yml             # Spring Boot 配置（含 ${ENV_VAR:default} 占位符）
├── config.env.example          # 环境变量示例（拷贝为 config.env 后修改）
├── start.sh                    # 启动脚本
├── stop.sh                     # 停止脚本
└── logs/                       # 启动后自动创建，日志写入 logs/starry-app.log
```

`.pids/` 目录也会在首次启动时创建，存放 `backend.pid`。

## 环境要求

- **JDK 17+**：`java -version` 应能正常输出版本；建议同时设置 `JAVA_HOME`
- 不需要打包 / 安装 MySQL、Redis、pgvector，它们是外部服务
- Linux / macOS 均可，依赖 bash 4+（使用 `/dev/tcp` 做 TCP 连通性预检，无需 `nc`）

## 启动

### 1. 准备配置（两种方式二选一）

**方式 A：使用 config.env（推荐）**

```bash
cp config.env.example config.env
vi config.env
```

填写 MySQL、Redis、pgvector 的实际连接信息。

**方式 B：直接通过环境变量**

```bash
export MYSQL_HOST=10.0.0.1
export MYSQL_PASSWORD=xxx
export REDIS_HOST=10.0.0.2
export REDIS_PORT=6380
./start.sh
```

### 2. 启动

```bash
./start.sh
```

脚本行为：
1. 加载 `config.env`（如存在）
2. TCP 预检 MySQL / pgvector / Redis 连通性
3. 启动 Spring Boot，PID 写入 `.pids/backend.pid`，日志写入 `logs/starry-app.log`
4. 轮询健康检查 `http://localhost:${SERVER_PORT}/api/v1/health`，通过后退出

跳过健康检查：`./start.sh --skip-health`

### 3. 停止

```bash
./stop.sh
```

向进程发送 SIGTERM，等待最多 30s 优雅退出；超时后 SIGKILL 强杀。等待时长可通过 `STOP_TIMEOUT` 环境变量调整。

## 环境变量清单

| 变量 | 默认值 | 说明 |
|------|--------|------|
| `MYSQL_HOST` | `127.0.0.1` | MySQL 主机 |
| `MYSQL_PORT` | `3306` | MySQL 端口 |
| `MYSQL_DB` | `hify` | 数据库名 |
| `MYSQL_USER` | `root` | 用户名 |
| `MYSQL_PASSWORD` | （空） | 密码 |
| `MYSQL_URL` | — | 整体覆盖 JDBC URL，优先级高于上面四项 |
| `PG_HOST` | `127.0.0.1` | pgvector 主机 |
| `PG_PORT` | `5432` | pgvector 端口 |
| `PG_DB` | `starry` | 数据库名 |
| `PG_USER` | `root` | 用户名 |
| `PG_PASSWORD` | （空） | 密码 |
| `PG_URL` | — | 整体覆盖 |
| `REDIS_HOST` | `127.0.0.1` | Redis 主机 |
| `REDIS_PORT` | `6379` | Redis 端口 |
| `REDIS_PASSWORD` | （空） | 密码 |
| `REDIS_DB` | `0` | 数据库编号 |
| `SERVER_PORT` | `8080` | HTTP 监听端口 |
| `SPRING_PROFILES_ACTIVE` | `prod` | Spring Profile（决定日志输出到文件 vs 控制台） |
| `JAVA_OPTS` | — | JVM 参数，如 `-Xms512m -Xmx1g -XX:+UseG1GC` |
| `STOP_TIMEOUT` | `30` | `stop.sh` 等待进程退出的秒数 |

## 端口

| 端口 | 用途 |
|------|------|
| 8080（可配） | Starry HTTP API + 静态资源服务 |

> 前端 `dist/` 是打包好的静态文件，后端 Spring Boot 直接对外提供；不需要再单独跑 nginx 或前端 dev server。

## 日志

- 运行日志：`logs/starry-app.log`
- `prod` profile 下按天滚动，保留 30 天，单目录总大小上限 10GB（见 jar 内 `logback-spring.xml`）

## 常见问题

**Q: 启动报 "MySQL 不可用"？**
A: 检查 `config.env` 中 `MYSQL_HOST/PORT/USER/PASSWORD` 是否正确，防火墙是否放行，目标 MySQL 是否允许远程连接。

**Q: 健康检查超时？**
A: 查看 `logs/starry-app.log` 末尾 50 行；通常是数据库连不上或某个 Bean 初始化失败。也可以先用 `./start.sh --skip-health` 跳过健康检查，看进程是否能稳定运行。

**Q: 修改了 application.yml 还要重新打包吗？**
A: 不需要。`application.yml` 在包根目录，Spring Boot 会优先加载当前目录的 `application.yml`，修改后 `./stop.sh && ./start.sh` 即可生效。