# 在线文档编辑服务 (OnlineDoc)

基于 OnlyOffice 的在线文档协作编辑平台，支持多人实时编辑、版本管理和文档共享。

## 项目简介

OnlineDoc 是一个功能完整的在线文档编辑服务，提供类似 Google Docs 的协作编辑体验。系统采用前后端分离架构，支持多种文档格式的在线编辑和实时协作。

### 主要功能

- 📝 **多格式支持**：支持 Word、Excel、PPT 等多种文档格式
- 👥 **实时协作**：多人同时编辑文档，实时同步更改
- 🔒 **权限管理**：细粒度的文档访问权限控制
- 📊 **版本控制**：文档历史版本管理和回溯
- 💾 **云端存储**：基于 MinIO 的对象存储服务
- 🔐 **安全认证**：JWT + Spring Security 安全认证机制

## 技术栈

### 后端技术
- **框架**: Spring Boot 3.2
- **安全**: Spring Security + JWT
- **数据库**: MySQL / PostgreSQL
- **存储**: MinIO 对象存储
- **文档服务**: OnlyOffice Document Server

### 前端技术
- **框架**: Vue 3 + Vite
- **UI 组件**: Element Plus
- **状态管理**: Pinia
- **路由**: Vue Router 4
- **构建工具**: Vite

### 部署技术
- **容器**: Docker + Docker Compose
- **反向代理**: Nginx

## 快速开始

### 环境要求

- JDK 17+
- Node.js 18+
- Maven 3.8+
- Docker & Docker Compose
- MySQL 8.0+ / PostgreSQL 14+

### 使用 Docker Compose 启动

最简单的启动方式是使用 Docker Compose：

```bash
# 克隆项目
git clone http://192.168.100.89/gitlab/gongxy/onlinedoc.git
cd onlinedoc

# 启动所有服务
docker-compose up -d

# 查看日志
docker-compose logs -f
```

服务启动后访问：
- 前端界面: http://localhost:8080
- 后端 API: http://localhost:8081
- OnlyOffice: http://localhost:8082
- MinIO 控制台: http://localhost:9000

### 手动部署

#### 1. 后端部署

```bash
cd backend

# 配置数据库连接（编辑 application.yml）
# 启动后端服务
mvn spring-boot:run

# 或打包后运行
mvn package -DskipTests
java -jar target/onlinedoc-backend.jar
```

#### 2. 前端部署

```bash
cd frontend

# 安装依赖
pnpm install

# 开发模式启动
pnpm dev

# 生产构建
pnpm build

# 预览构建结果
pnpm preview
```

## 项目结构

```
onlinedoc/
├── backend/                 # 后端项目
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/example/onlinedoc/
│   │   │   │       ├── config/        # 配置类
│   │   │   │       ├── controller/    # 控制器
│   │   │   │       ├── service/       # 业务逻辑
│   │   │   │       ├── repository/    # 数据访问层
│   │   │   │       ├── entity/        # 实体类
│   │   │   │       ├── dto/           # 数据传输对象
│   │   │   │       └── security/      # 安全配置
│   │   │   └── resources/
│   │   │       ├── application.yml    # 应用配置
│   │   │       └── application-dev.yml # 开发环境配置
│   │   └── test/
│   └── pom.xml
├── frontend/                # 前端项目
│   ├── src/
│   │   ├── api/            # API 接口
│   │   ├── assets/         # 静态资源
│   │   ├── components/     # 组件
│   │   ├── router/         # 路由配置
│   │   ├── stores/         # Pinia 状态管理
│   │   ├── utils/          # 工具函数
│   │   ├── views/          # 页面视图
│   │   ├── App.vue
│   │   └── main.js
│   ├── package.json
│   └── vite.config.js
├── docker-compose.yml      # Docker 编排配置
├── .claude/                # Claude Code 配置
│   └── PROJECT_KNOWLEDGE_BASE.md
├── CLAUDE.md              # Claude Code 项目指南
└── README.md              # 项目说明文档
```

## 配置说明

### 后端配置 (application.yml)

主要配置项：

```yaml
server:
  port: 8081

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/onlinedoc
    username: root
    password: your_password

onlyoffice:
  url: http://localhost:8082
  secret: your_onlyoffice_secret

minio:
  endpoint: http://localhost:9000
  access-key: your_access_key
  secret-key: your_secret_key
  bucket-name: documents
```

### 前端配置 (.env)

```bash
VITE_API_BASE_URL=http://localhost:8081/api
VITE_ONLYOFFICE_URL=http://localhost:8082
```

## 开发指南

### 代码规范

**后端规范：**
- 使用 Lombok 减少样板代码
- 统一使用 `ApiResponse` 包装返回结果
- Controller 层负责参数校验和路由
- Service 层实现业务逻辑
- Repository 层处理数据访问

**前端规范：**
- 使用 Composition API + `<script setup>`
- 组件命名采用 PascalCase
- API 调用统一放在 `src/api/` 目录
- 使用 Pinia 进行状态管理
- 遵循 Vue 3 最佳实践

### 自定义命令

项目提供了 Claude Code 自定义命令来简化开发流程：

- `/dev [需求描述]` - 完整开发流程（分析→计划→执行→更新知识库）
- `/plan [需求描述]` - 仅生成开发计划
- `/update-kb` - 更新项目知识库
- `/init` - 初始化会话

### 提交规范

```bash
# 功能开发
git commit -m "feat: 添加文档导出功能"

# Bug 修复
git commit -m "fix: 修复文档保存失败的问题"

# 性能优化
git commit -m "perf: 优化文档加载速度"

# 文档更新
git commit -m "docs: 更新 README 部署说明"
```

## 常见问题

### 1. OnlyOffice 连接失败
检查 OnlyOffice 服务是否正常启动，并确认 `application.yml` 中的配置地址正确。

### 2. 文档保存失败
检查 MinIO 服务状态和存储配置，确保有足够的存储空间。

### 3. 前端跨域问题
开发环境配置代理：在 `vite.config.js` 中配置 `server.proxy`。

## 部署到生产环境

### 构建生产版本

```bash
# 后端打包
cd backend
mvn clean package -DskipTests

# 前端打包
cd frontend
pnpm build
```

### 使用 Docker 部署

```bash
# 构建镜像
docker-compose build

# 启动生产环境
docker-compose -f docker-compose.prod.yml up -d
```

## 贡献指南

欢迎贡献代码、报告 Bug 或提出新功能建议！

1. Fork 本仓库
2. 创建特性分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'feat: 添加某个功能'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 提交 Pull Request

## 许可证

本项目采用 MIT 许可证 - 查看 [LICENSE](LICENSE) 文件了解详情

## 联系方式

- 项目仓库: http://192.168.100.89/gitlab/gongxy/onlinedoc
- 问题反馈: http://192.168.100.89/gitlab/gongxy/onlinedoc/-/issues

## 更新记录

详细的项目知识库和更新记录请查看 [.claude/PROJECT_KNOWLEDGE_BASE.md](.claude/PROJECT_KNOWLEDGE_BASE.md)
