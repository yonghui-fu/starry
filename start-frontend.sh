#!/bin/bash

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
FRONTEND_DIR="$BASE_DIR/starry-web"
PID_DIR="$BASE_DIR/.pids"
FRONTEND_PID_FILE="$PID_DIR/frontend.pid"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log_info()  { echo -e "${GREEN}[INFO]${NC} $1"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC} $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }

start_frontend() {
    if [ -f "$FRONTEND_PID_FILE" ]; then
        local pid=$(cat "$FRONTEND_PID_FILE")
        if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then
            log_warn "前端已在运行，PID: $pid"
            return 1
        fi
        rm -f "$FRONTEND_PID_FILE"
    fi

    log_info "启动前端开发服务器..."
    mkdir -p "$PID_DIR"
    cd "$FRONTEND_DIR"
    nohup npm run dev &> "$BASE_DIR/frontend.log" &
    echo $! > "$FRONTEND_PID_FILE"
    log_info "前端已启动，PID: $(cat $FRONTEND_PID_FILE)"
    return 0
}

main() {
    log_info "========== 启动前端 =========="
    start_frontend || exit 1
    log_info "========== 前端启动完成 =========="
    log_info "访问地址: http://localhost:3000"
    log_info "日志: $BASE_DIR/frontend.log"
}

main "$@"
