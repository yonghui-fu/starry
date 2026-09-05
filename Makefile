.PHONY: start stop restart build clean package

# 目录定义
BACKEND_DIR := $(shell pwd)
FRONTEND_DIR := $(BACKEND_DIR)/starry-web
PID_DIR := $(BACKEND_DIR)/.pids
BACKEND_PID_FILE := $(PID_DIR)/backend.pid
FRONTEND_PID_FILE := $(PID_DIR)/frontend.pid
BACKEND_JAR := $(BACKEND_DIR)/starry-app/target/starry-app-*.jar

# 本地部署模板（start.sh / stop.sh / application.yml 等）
DEPLOY_DIR := $(BACKEND_DIR)/deploy/local

# 后端配置
MYSQL_HOST ?= 192.168.1.102
MYSQL_PORT ?= 3306
REDIS_HOST ?= 192.168.1.102
REDIS_PORT ?= 6380
HEALTH_URL := http://localhost:8080/api/v1/health
MAX_WAIT := 60

# 包名
PACKAGE_NAME := starry-$(shell date +%Y%m%d%H%M%S)
DIST_DIR := dist/$(PACKAGE_NAME)

# 颜色输出
RED := \033[0;31m
GREEN := \033[0;32m
YELLOW := \033[1;33m
NC := \033[0m

log_info = @echo "$(GREEN)[INFO]$(NC) $(1)"
log_warn = @echo "$(YELLOW)[WARN]$(NC) $(1)"
log_error = @echo "$(RED)[ERROR]$(NC) $(1)"

# 检查 MySQL
check_mysql:
	@$(call log_info,检查 MySQL ($(MYSQL_HOST):$(MYSQL_PORT))...)
	@if nc -z $(MYSQL_HOST) $(MYSQL_PORT) 2>/dev/null; then \
		$(call log_info,MySQL 端口可达); \
	else \
		$(call log_error,MySQL 不可用，请确保 MySQL 已启动); \
		exit 1; \
	fi

# 检查 Redis
check_redis:
	@$(call log_info,检查 Redis ($(REDIS_HOST):$(REDIS_PORT))...)
	@if nc -z $(REDIS_HOST) $(REDIS_PORT) 2>/dev/null; then \
		$(call log_info,Redis 端口可达); \
	else \
		$(call log_error,Redis 不可用，请确保 Redis 已启动); \
		exit 1; \
	fi

# 启动
start: start-backend start-frontend

start-backend: check-mysql check-redis
	@$(call log_info,启动后端...)
	@mkdir -p $(PID_DIR)
	@JAR=$(shell ls $(BACKEND_JAR) 2>/dev/null | head -1); \
	if [ -z "$$JAR" ]; then \
		$(call log_error,未找到 JAR 文件，请先执行 make build); \
		exit 1; \
	fi
	@nohup java -jar $$JAR > $(BACKEND_DIR)/starry-app.log 2>&1 &
	@echo $$! > $(BACKEND_PID_FILE)
	@$(call log_info,后端已启动，PID: $$(cat $(BACKEND_PID_FILE)))

	@$(call log_info,等待后端健康检查...)
	@count=0; \
	while [ $$count -lt $(MAX_WAIT) ]; do \
		if curl -sf $(HEALTH_URL) > /dev/null 2>&1; then \
			$(call log_info,后端健康检查通过); \
			exit 0; \
		fi; \
		sleep 2; \
		count=$$((count + 2)); \
		echo -n "."; \
	done; \
	echo; \
	$(call log_error,后端健康检查超时（$(MAX_WAIT)s）); \
	exit 1

start-frontend:
	@$(call log_info,启动前端开发服务器...)
	@cd $(FRONTEND_DIR) && npm run dev &
	@echo $$! > $(FRONTEND_PID_FILE)
	@$(call log_info,前端已启动，PID: $$(cat $(FRONTEND_PID_FILE)))

# 停止
stop:
	@$(call log_info,停止所有进程...)
	@-if [ -f $(BACKEND_PID_FILE) ]; then \
		pid=$$(cat $(BACKEND_PID_FILE)); \
		if [ -n "$$pid" ] && kill -0 $$pid 2>/dev/null; then \
			$(call log_info,停止后端 (PID: $$pid)...); \
			kill -TERM $$pid 2>/dev/null; \
			count=0; \
			while kill -0 $$pid 2>/dev/null; do \
				sleep 1; \
				count=$$((count + 1)); \
				if [ $$count -ge 10 ]; then \
					$(call log_warn,SIGTERM 超时，强制 kill); \
					kill -KILL $$pid 2>/dev/null; \
					break; \
				fi; \
			done; \
		fi; \
		rm -f $(BACKEND_PID_FILE); \
	fi
	@-if [ -f $(FRONTEND_PID_FILE) ]; then \
		pid=$$(cat $(FRONTEND_PID_FILE)); \
		if [ -n "$$pid" ] && kill -0 $$pid 2>/dev/null; then \
			$(call log_info,停止前端 (PID: $$pid)...); \
			kill -TERM $$pid 2>/dev/null; \
			sleep 1; \
			kill -0 $$pid 2>/dev/null && kill -KILL $$pid 2>/dev/null; \
		fi; \
		rm -f $(FRONTEND_PID_FILE); \
	fi
	@$(call log_info,全部进程已停止)

# 重启
restart: stop start

# 构建（后端 + 前端）
build: build-backend build-frontend

build-backend:
	@$(call log_info,构建后端...)
	@cd $(BACKEND_DIR) && mvn clean package -DskipTests -q
	@$(call log_info,后端构建成功)

build-frontend:
	@$(call log_info,构建前端...)
	@cd $(FRONTEND_DIR) && npm install && npm run build
	@$(call log_info,前端构建成功)

# 清理构建产物
clean:
	@$(call log_info,清理构建产物...)
	@cd $(BACKEND_DIR) && mvn clean -q
	@cd $(FRONTEND_DIR) && rm -rf dist
	@rm -rf $(BACKEND_DIR)/starry-app.log
	@$(call log_info,清理完成)

# 打包成可分发的 tar.gz（含后端 jar、前端 dist、启动/停止脚本、配置模板）
package: build
	@$(call log_info,打包分发文件...)
	@mkdir -p $(DIST_DIR)
	@JAR=$$(ls $(BACKEND_JAR) 2>/dev/null | head -1); \
	if [ -z "$$JAR" ]; then \
		$(call log_error,未找到 JAR 文件，构建可能失败); \
		exit 1; \
	fi
	@cp $$JAR $(DIST_DIR)/
	@if [ ! -d "$(FRONTEND_DIR)/dist" ]; then \
		$(call log_error,未找到前端 dist，请确认 build-frontend 成功); \
		exit 1; \
	fi
	@cp -r $(FRONTEND_DIR)/dist $(DIST_DIR)/
	@if [ -d $(DEPLOY_DIR) ]; then \
		cp $(DEPLOY_DIR)/start.sh $(DIST_DIR)/; \
		cp $(DEPLOY_DIR)/stop.sh $(DIST_DIR)/; \
		cp $(DEPLOY_DIR)/application.yml $(DIST_DIR)/; \
		cp $(DEPLOY_DIR)/config.env.example $(DIST_DIR)/; \
		cp $(DEPLOY_DIR)/README.md $(DIST_DIR)/; \
		chmod +x $(DIST_DIR)/start.sh $(DIST_DIR)/stop.sh; \
	else \
		$(call log_warn,$(DEPLOY_DIR) 不存在，跳过部署脚本和配置模板); \
	fi
	@cd $(BACKEND_DIR) && tar -czvf $(DIST_DIR).tar.gz -C dist $(PACKAGE_NAME)
	@rm -rf $(DIST_DIR)
	@$(call log_info,打包完成: $(DIST_DIR).tar.gz)
