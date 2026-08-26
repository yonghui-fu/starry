#!/bin/bash

BACKEND_DIR="$(cd "$(dirname "$0")" && pwd)"
FRONTEND_DIR="$BACKEND_DIR/starry-web"
BACKEND_JAR="$BACKEND_DIR/starry-app/target/starry-app-*.jar"
PID_DIR="$BACKEND_DIR/.pids"
BACKEND_PID_FILE="$PID_DIR/backend.pid"
FRONTEND_PID_FILE="$PID_DIR/frontend.pid"
MYSQL_HOST="192.168.1.102"
MYSQL_PORT="3306"
REDIS_HOST="192.168.1.102"
REDIS_PORT="6380"
HEALTH_URL="http://localhost:8080/api/v1/health"
MAX_WAIT=60

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log_info()  { echo -e "${GREEN}[INFO]${NC} $1"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC} $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }

check_mysql() {
    log_info "检查 MySQL ($MYSQL_HOST:$MYSQL_PORT)..."
    if nc -z "$MYSQL_HOST" "$MYSQL_PORT" 2>/dev/null; then
        log_info "MySQL 端口可达"
        return 0
    fi
    log_error "MySQL 不可用，请确保 MySQL 已启动"
    return 1
}

check_redis() {
    log_info "检查 Redis ($REDIS_HOST:$REDIS_PORT)..."
    if nc -z "$REDIS_HOST" "$REDIS_PORT" 2>/dev/null; then
        log_info "Redis 端口可达"
        return 0
    fi
    log_error "Redis 不可用，请确保 Redis 已启动"
    return 1
}

build_backend() {
    log_info "构建后端..."
    cd "$BACKEND_DIR"
    if ! mvn clean package -DskipTests -q; then
        log_error "后端构建失败"
        return 1
    fi
    log_info "后端构建成功"
    return 0
}

start_backend() {
    log_info "启动后端..."
    mkdir -p "$PID_DIR"
    JAR=$(ls $BACKEND_JAR 2>/dev/null | head -1)
    if [ -z "$JAR" ]; then
        log_error "未找到 JAR 文件，请先构建后端"
        return 1
    fi
    nohup java -jar "$JAR" &> "$BACKEND_DIR/starry-app.log" &
    echo $! > "$BACKEND_PID_FILE"
    log_info "后端已启动，PID: $(cat $BACKEND_PID_FILE)"
    return 0
}

wait_health() {
    log_info "等待后端健康检查..."
    local count=0
    while [ $count -lt $MAX_WAIT ]; do
        if curl -sf "$HEALTH_URL" &> /dev/null; then
            log_info "后端健康检查通过"
            return 0
        fi
        sleep 2
        count=$((count + 2))
        echo -n "."
    done
    echo
    log_error "后端健康检查超时（${MAX_WAIT}s）"
    return 1
}

start_frontend() {
    log_info "启动前端开发服务器..."
    cd "$FRONTEND_DIR"
    npm run dev &
    echo $! > "$FRONTEND_PID_FILE"
    log_info "前端已启动，PID: $(cat $FRONTEND_PID_FILE)"
    return 0
}

main() {
    log_info "========== Starry 启动脚本 =========="

    check_mysql  || exit 1
    check_redis  || exit 1
    build_backend || exit 1
    start_backend || exit 1
    wait_health   || exit 1
    start_frontend || exit 1

    log_info "========== 全部启动完成 =========="
    log_info "前端: http://localhost:3000"
    log_info "后端: http://localhost:8080"
}

main "$@"
