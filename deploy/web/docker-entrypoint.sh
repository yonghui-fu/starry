#!/bin/sh
set -eu

# 把 ${BACKEND_UPSTREAM} 替换成实际值，渲染出最终配置
envsubst '${BACKEND_UPSTREAM}' \
    < /etc/nginx/conf.d/default.conf.template \
    > /etc/nginx/conf.d/default.conf

exec "$@"