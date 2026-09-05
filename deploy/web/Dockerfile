# ============ 构建阶段 ============
FROM node:20-alpine AS builder

WORKDIR /app

# 优先复制 lock 文件，最大化命中 Docker 层缓存
COPY starry-web/package.json starry-web/package-lock.json ./

# ci 模式严格按 lock 安装，比 install 快且稳定
RUN npm ci --no-audit --no-fund

# 复制源码
COPY starry-web/ ./

# 构建（vue-tsc 类型检查 + vite build）
RUN npm run build


# ============ 运行阶段 ============
FROM nginx:1.27-alpine

# 删除默认配置，用我们的
RUN rm /etc/nginx/conf.d/default.conf

# 静态资源
COPY --from=builder /app/dist /usr/share/nginx/html

# nginx 配置模板 + 启动脚本
COPY deploy/web/nginx.conf.template /etc/nginx/conf.d/default.conf.template
COPY deploy/web/docker-entrypoint.sh /docker-entrypoint.sh
RUN chmod +x /docker-entrypoint.sh

EXPOSE 80

ENTRYPOINT ["/docker-entrypoint.sh"]
CMD ["nginx", "-g", "daemon off;"]