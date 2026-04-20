# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

> **项目名称**: onlinedoc
> **项目类型**: 在线文档编辑服务
> **技术栈**: Spring Boot + Vue 3 + OnlyOffice + MinIO

## Build & Development Commands

```bash
# 后端开发
cd backend
mvn spring-boot:run

# 前端开发
cd frontend
pnpm install
pnpm dev

# Docker 部署
docker-compose up -d

# 构建后端
cd backend && mvn package -DskipTests

# 构建前端
cd frontend && pnpm build
```

## Architecture Overview

基于 OnlyOffice 的在线文档编辑服务：
- **后端**: Spring Boot 3.2 + Spring Security + JWT 认证
- **前端**: Vue 3 + Vite + Element Plus + Pinia
- **存储**: MinIO 对象存储
- **编辑器**: OnlyOffice Document Server

## Code Conventions

- 后端使用 Lombok 减少样板代码
- 统一使用 ApiResponse 包装返回结果
- 前端使用 Composition API + `<script setup>`
- API 调用统一放在 `frontend/src/api/` 目录

## Development Workflow

详细的项目知识库文档: `.claude/PROJECT_KNOWLEDGE_BASE.md`

### Custom Commands
- `/dev [需求描述]` - 完整开发流程 (分析→计划→执行→更新知识库)
- `/plan [需求描述]` - 仅生成开发计划
- `/update-kb` - 更新项目知识库
- `/init` - 初始化会话

### Workflow Steps
1. 读取 `.claude/PROJECT_KNOWLEDGE_BASE.md` 了解项目
2. 分析需求涉及的模块
3. 创建计划文档 `.claude/plans/[feature-name].md`
4. 逐步执行，每步更新状态
5. 完成后更新知识库的更新记录

## Key File Locations

| 用途 | 路径 |
|------|------|
| 后端入口 | backend/src/main/java/com/example/onlinedoc/OnlinedocApplication.java |
| 后端配置 | backend/src/main/resources/application.yml |
| 前端入口 | frontend/src/main.js |
| 路由配置 | frontend/src/router/index.js |
| API 接口 | frontend/src/api/ |
| Docker 配置 | docker-compose.yml |
| 项目知识库 | .claude/PROJECT_KNOWLEDGE_BASE.md |
