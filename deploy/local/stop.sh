#!/bin/bash
# Starry 生产停止脚本（优雅停止）
#
# 行为：
#   1. 读取 PID 文件，向进程发送 SIGTERM
#   2. 等待进程退出（默认 30s）
#   3. 超时后发送 SIGKILL 强杀
#   4. 清理 PID 文件

set -u

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
PID_DIR="$BASE_DIR/.pids"
PID_FILE="$PID_DIR/backend.pid"
STOP_TIMEOUT=${STOP_TIMEOUT:-30}

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log_info() { echo -e "${GREEN}[INFO]${NC} $*"; }
log_warn() { echo -e "${YELLOW}[WARN]${NC} $*"; }
log_error(){ echo -e "${RED}[ERROR]${NC} $*" >&2; }

if [ ! -f "$PID_FILE" ]; then
    log_info "未找到 PID 文件（$PID_FILE），进程可能未启动"
    exit 0
fi

PID=$(cat "$PID_FILE")
if [ -z "$PID" ]; then
    log_warn "PID 文件为空，清理"
    rm -f "$PID_FILE"
    exit 0
fi

if ! kill -0 "$PID" 2>/dev/null; then
    log_info "进程 $PID 已不存在，清理 PID 文件"
    rm -f "$PID_FILE"
    exit 0
fi

log_info "停止 Starry（PID: $PID），发送 SIGTERM..."
kill -TERM "$PID"

count=0
while kill -0 "$PID" 2>/dev/null; do
    sleep 1
    count=$((count + 1))
    if [ "$count" -ge "$STOP_TIMEOUT" ]; then
        log_warn "等待 ${STOP_TIMEOUT}s 未退出，发送 SIGKILL 强杀"
        kill -KILL "$PID" 2>/dev/null
        # 再等 1s 确认
        sleep 1
        break
    fi
done

if kill -0 "$PID" 2>/dev/null; then
    log_error "无法终止进程 $PID，请人工处理"
    exit 1
fi

rm -f "$PID_FILE"
log_info "Starry 已停止 ✓"