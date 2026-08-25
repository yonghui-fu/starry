#!/bin/bash

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
PID_DIR="$BASE_DIR/.pids"
BACKEND_PID_FILE="$PID_DIR/backend.pid"
FRONTEND_PID_FILE="$PID_DIR/frontend.pid"
STOP_TIMEOUT=10

RED='\033[0;31m'
GREEN='\033[0;32m'
NC='\033[0m'

log_info()  { echo -e "${GREEN}[INFO]${NC} $1"; }
log_error() { echo -e "${RED}[ERROR]${NC} $1"; }

stop_process() {
    local name="$1"
    local pid_file="$2"

    if [ ! -f "$pid_file" ]; then
        log_info "$name: PID 文件不存在，跳过"
        return 0
    fi

    local pid=$(cat "$pid_file")
    if [ -z "$pid" ] || ! kill -0 "$pid" 2>/dev/null; then
        log_info "$name: 进程不存在或已停止"
        rm -f "$pid_file"
        return 0
    fi

    log_info "停止 $name (PID: $pid)..."
    kill -TERM "$pid" 2>/dev/null

    local count=0
    while kill -0 "$pid" 2>/dev/null; do
        sleep 1
        count=$((count + 1))
        if [ $count -ge $STOP_TIMEOUT ]; then
            log_info "$name: SIGTERM 超时，强制 kill"
            kill -KILL "$pid" 2>/dev/null
            break
        fi
    done

    rm -f "$pid_file"
    log_info "$name 已停止"
}

main() {
    mkdir -p "$PID_DIR"
    stop_process "后端" "$BACKEND_PID_FILE"
    stop_process "前端" "$FRONTEND_PID_FILE"
    log_info "全部进程已停止"
}

main "$@"
