#!/bin/bash
# Starry 生产启动脚本
#
# 用法:
#   ./start.sh                  # 默认启动 + 等待健康检查
#   ./start.sh --skip-health    # 启动后跳过健康检查
#   ./start.sh -h               # 帮助
#
# 配置来源（优先级从高到低）：
#   1. 导出的环境变量（export FOO=bar ./start.sh）
#   2. 同目录下的 config.env（自动 source）
#   3. application.yml 中内置的默认值

set -u

# ---------- 路径 ----------
BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
PID_DIR="$BASE_DIR/.pids"
PID_FILE="$PID_DIR/backend.pid"
LOG_DIR="$BASE_DIR/logs"
LOG_FILE="$LOG_DIR/starry-app.log"
JAR="$(ls "$BASE_DIR"/starry-app-*.jar 2>/dev/null | head -1)"
MAX_WAIT=60

# ---------- 颜色 ----------
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log_info()  { echo -e "${GREEN}[INFO]${NC} $*"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC} $*"; }
log_error() { echo -e "${RED}[ERROR]${NC} $*" >&2; }

# ---------- 加载 config.env ----------
if [ -f "$BASE_DIR/config.env" ]; then
    log_info "加载 config.env"
    set -a
    # shellcheck disable=SC1091
    . "$BASE_DIR/config.env"
    set +a
fi

# ---------- 参数解析 ----------
SKIP_HEALTH=0
while [ $# -gt 0 ]; do
    case "$1" in
        --skip-health) SKIP_HEALTH=1; shift ;;
        -h|--help)
            cat <<EOF
用法: $0 [选项]

选项:
  --skip-health    启动后跳过健康检查（默认等待 ${MAX_WAIT}s）
  -h, --help       显示帮助
EOF
            exit 0
            ;;
        *) log_warn "未知参数: $1"; shift ;;
    esac
done

# ---------- 前置检查 ----------
if [ -z "$JAR" ]; then
    log_error "未找到后端 JAR（starry-app-*.jar），请确认部署包完整"
    exit 1
fi

if ! command -v java >/dev/null 2>&1; then
    log_error "未检测到 java 命令，请安装 JDK 17+ 并配置 PATH / JAVA_HOME"
    exit 1
fi

if [ -f "$PID_FILE" ]; then
    old_pid=$(cat "$PID_FILE")
    if [ -n "$old_pid" ] && kill -0 "$old_pid" 2>/dev/null; then
        log_error "Starry 已在运行（PID: $old_pid），如需重启请先执行 ./stop.sh"
        exit 1
    fi
    rm -f "$PID_FILE"
fi

# ---------- 默认值（config.env / 环境变量可覆盖） ----------
export MYSQL_HOST=${MYSQL_HOST:-127.0.0.1}
export MYSQL_PORT=${MYSQL_PORT:-3306}
export MYSQL_DB=${MYSQL_DB:-hify}
export MYSQL_USER=${MYSQL_USER:-root}
export MYSQL_PASSWORD=${MYSQL_PASSWORD:-}

export PG_HOST=${PG_HOST:-127.0.0.1}
export PG_PORT=${PG_PORT:-5432}
export PG_DB=${PG_DB:-starry}
export PG_USER=${PG_USER:-root}
export PG_PASSWORD=${PG_PASSWORD:-}

export REDIS_HOST=${REDIS_HOST:-127.0.0.1}
export REDIS_PORT=${REDIS_PORT:-6379}
export REDIS_PASSWORD=${REDIS_PASSWORD:-}
export REDIS_DB=${REDIS_DB:-0}

export SERVER_PORT=${SERVER_PORT:-8080}
export SPRING_PROFILES_ACTIVE=${SPRING_PROFILES_ACTIVE:-prod}

HEALTH_URL="http://localhost:${SERVER_PORT}/api/v1/health"

# ---------- TCP 连通性预检 ----------
check_tcp() {
    local host="$1" port="$2" name="$3"
    if timeout 3 bash -c "</dev/tcp/${host}/${port}" 2>/dev/null; then
        log_info "$name (${host}:${port}) 可达"
        return 0
    fi
    log_warn "$name (${host}:${port}) 不可达，启动后应用可能连不上"
    return 1
}

# ---------- 启动 ----------
log_info "========== Starry 启动 =========="
log_info "MySQL    ${MYSQL_HOST}:${MYSQL_PORT}/${MYSQL_DB}（user=${MYSQL_USER}）"
log_info "pgvector ${PG_HOST}:${PG_PORT}/${PG_DB}（user=${PG_USER}）"
log_info "Redis    ${REDIS_HOST}:${REDIS_PORT}/${REDIS_DB}"
log_info "HTTP     :${SERVER_PORT}（profile=${SPRING_PROFILES_ACTIVE}）"

check_tcp "$MYSQL_HOST" "$MYSQL_PORT" "MySQL   "
check_tcp "$PG_HOST"    "$PG_PORT"    "pgvector"
check_tcp "$REDIS_HOST" "$REDIS_PORT" "Redis   "

mkdir -p "$PID_DIR" "$LOG_DIR"

log_info "启动后端（PID 文件: $PID_FILE，日志: $LOG_FILE）"
# shellcheck disable=SC2086
nohup java ${JAVA_OPTS:-} -jar "$JAR" >> "$LOG_FILE" 2>&1 &
PID=$!
echo "$PID" > "$PID_FILE"
log_info "后端进程已启动，PID: $PID"

if [ "$SKIP_HEALTH" -eq 1 ]; then
    log_info "已跳过健康检查，请通过 ${HEALTH_URL} 自行验证"
    exit 0
fi

# ---------- 健康检查 ----------
log_info "等待健康检查（最多 ${MAX_WAIT}s）..."
count=0
while [ "$count" -lt "$MAX_WAIT" ]; do
    if curl -sf "$HEALTH_URL" >/dev/null 2>&1; then
        echo
        log_info "后端健康检查通过 ✓"
        log_info "访问地址: http://localhost:${SERVER_PORT}"
        exit 0
    fi
    if ! kill -0 "$PID" 2>/dev/null; then
        echo
        log_error "进程已退出，请查看日志: $LOG_FILE"
        tail -n 50 "$LOG_FILE" >&2
        exit 1
    fi
    sleep 2
    count=$((count + 2))
    echo -n "."
done
echo
log_error "健康检查超时（${MAX_WAIT}s）"
log_error "查看日志: $LOG_FILE"
tail -n 50 "$LOG_FILE" >&2
exit 1