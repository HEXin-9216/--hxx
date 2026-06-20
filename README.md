# 企业文档存储与共享平台

Enterprise Document Storage and Sharing Platform - 基于 Spring Boot 的企业级文档管理系统

## 功能特性

### 用户与权限系统
- **三种角色**: 超级管理员 (super_admin)、部门管理员 (dept_admin)、普通员工 (employee)
- **账号安全**: 密码加密 (BCrypt)、登录失败锁定 (5次/30分钟)、图形验证码
- **Session认证**: 基于Spring Security的会话管理

### 文件管理
- **上传下载**: 支持最大100MB文件，Multipart表单上传
- **文件预览**: 图片(PNG/JPG/GIF)、PDF、Word、Excel在线预览
- **水印保护**: 图片和PDF自动添加水印 (用户名+时间戳)
- **版本管理**: 文件版本历史记录，支持回滚到任意版本
- **回收站**: 软删除机制，支持恢复和彻底删除
- **全文搜索**: 按文件名搜索文件

### 文件夹管理
- **层级结构**: 支持多级文件夹嵌套
- **权限控制**: 逐文件夹设置 查看/下载/上传/编辑/删除 权限
- **上传审批**: 可设置文件夹需要部门管理员审批后上传
- **水印设置**: 可设置文件夹内文件自动加水印

### 共享与协作
- **分享链接**: 生成带Token的安全分享链接
- **密码保护**: 可选设置访问密码
- **过期时间**: 可选设置分享有效期
- **分享范围**:
  - 所有人可见
  - 指定部门可见
  - 指定用户可见
- **审批流程**: 员工发起的分享需部门管理员审批

### 审批工作流
- **上传审批**: 员工上传文件 -> 部门管理员审批 -> 通过/拒绝
- **分享审批**: 员工申请分享 -> 部门管理员审批 -> 创建分享链接

### 部门管理
- **CRUD操作**: 创建、编辑、删除部门
- **管理员分配**: 为每个部门指定管理员
- **统计信息**: 部门用户数量统计

### 审计日志
- **操作记录**: 登录、文件操作、权限变更等全程记录
- **筛选查询**: 按分类/用户/时间/关键词筛选
- **导出功能**: 支持导出CSV格式日志
- **统计报表**: 操作数据统计分析

## 技术栈

| 组件 | 技术 |
|------|------|
| 框架 | Spring Boot 4.0.6 |
| 数据库 | H2 (文件型数据库) |
| ORM | Spring Data JPA + Hibernate |
| 安全 | Spring Security (Session认证) |
| 模板引擎 | Thymeleaf |
| 前端 | HTML5 + JavaScript (原生) |
| PDF处理 | Apache PDFBox 3.0.3 |
| Office处理 | Apache POI 5.2.5 |
| 密码加密 | BCrypt |
| Java版本 | JDK 17+ |

## 项目结构

```
src/main/java/com/example/enterprisedocumentstorageandsharingplatform/
├── config/          # 配置类 (Security, Jackson)
├── controller/       # 控制器 (Login, Admin, DeptAdmin, Employee, File, Folder, Share...)
├── dto/             # 数据传输对象
├── entity/          # 实体类 (User, File, Folder, Share, Department...)
├── repository/       # 数据访问层
├── service/         # 业务逻辑层
├── task/            # 定时任务
└── util/            # 工具类
```

## 数据库表

| 表名 | 说明 |
|------|------|
| `user` | 用户表 |
| `department` | 部门表 |
| `file` | 文件表 |
| `folder` | 文件夹表 |
| `share` | 分享表 |
| `share_approval` | 分享审批表 |
| `upload_approval` | 上传审批表 |
| `folder_permission` | 文件夹权限表 |
| `file_version` | 文件版本表 |
| `recycle_bin` | 回收站表 |
| `operation_log` | 操作日志表 |

## 快速开始

### 环境要求
- JDK 17 或更高版本
- Maven 3.6+

### 运行项目

```bash
# 1. 克隆项目后，进入目录
cd EnterpriseDocumentStorageAndSharingPlatform

# 2. 使用 Maven Wrapper 运行
./mvnw spring-boot:run

# 或直接使用 mvn 命令
mvn spring-boot:run
```

### 访问地址

| 地址 | 说明 |
|------|------|
| http://localhost:8080/ | 应用首页 |
| http://localhost:8080/login | 登录页 |
| http://localhost:8080/h2-console | H2数据库控制台 |

### 默认账号

| 角色 | 用户名 | 密码 |
|------|--------|------|
| 超级管理员 | admin | admin123 |
| 部门管理员 | deptadmin | admin123 |
| 普通员工 | employee | admin123 |

> H2控制台用户名: `sa`，密码为空

## 角色权限说明

### 超级管理员 (super_admin)
- 全系统管理权限
- 管理所有部门和用户
- 查看所有文件和分享记录
- 访问系统操作日志
- 无需审批可直接分享

### 部门管理员 (dept_admin)
- 本部门文件管理权限
- 审批员工的上传和分享申请
- 管理本部门用户
- 查看本部门分享记录
- 无需审批可直接分享

### 普通员工 (employee)
- 个人文件夹完整权限
- 部门文件夹的查看和下载权限
- 发起分享需要部门管理员审批
- 上传到特定文件夹需要审批

## API 接口

### 认证相关
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/login` | 登录页面 |
| POST | `/login` | 提交登录 |
| GET | `/logout` | 登出 |
| GET | `/captcha` | 获取验证码 |
| GET | `/api/me` | 获取当前用户信息 |
| POST | `/api/password/change` | 修改密码 |
| POST | `/api/profile/update` | 更新个人资料 |

### 文件操作
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/files` | 上传文件 |
| GET | `/api/files/{id}/download` | 下载文件 |
| GET | `/api/files/{id}/preview` | 预览文件 |
| PUT | `/api/files/{id}/rename` | 重命名文件 |
| DELETE | `/api/files/{id}` | 删除文件 |
| GET | `/api/files/{id}/versions` | 获取版本历史 |
| POST | `/api/files/{fileId}/versions/{versionId}/rollback` | 回滚版本 |
| GET | `/api/files/search` | 搜索文件 |

### 文件夹操作
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/folders` | 创建文件夹 |
| GET | `/api/folders/{id}` | 获取文件夹信息 |
| PUT | `/api/folders/{id}` | 更新文件夹 |
| DELETE | `/api/folders/{id}` | 删除文件夹 |
| PATCH | `/api/folders/{id}/upload-approval` | 设置上传审批 |
| PATCH | `/api/folders/{id}/watermark` | 设置水印 |

### 分享操作
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/shares` | 创建分享 |
| GET | `/api/shares/{shareToken}` | 获取分享信息 |
| POST | `/api/shares/access` | 验证访问分享 |
| GET | `/api/shares/{shareToken}/download` | 下载分享文件 |
| DELETE | `/api/shares/{shareId}` | 取消分享 |
| GET | `/api/shares/my` | 获取我的分享 |
| GET | `/api/shares/received` | 获取收到的分享 |

### 回收站
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/recycle-bin` | 列表回收站 |
| POST | `/api/recycle-bin/{id}/restore` | 恢复文件 |
| DELETE | `/api/recycle-bin/{id}` | 彻底删除 |

### 审批管理
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/dept-admin/approvals/upload/pending` | 待审批上传 |
| POST | `/api/dept-admin/approvals/upload/{id}/approve` | 批准上传 |
| POST | `/api/dept-admin/approvals/upload/{id}/reject` | 拒绝上传 |

### 日志查询
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/logs` | 查询日志 |
| GET | `/api/logs/statistics` | 日志统计 |
| GET | `/api/logs/export` | 导出日志 |

## 配置说明

### application.properties 关键配置

```properties
# H2数据库配置
spring.datasource.url=jdbc:h2:./data/enterprise_doc_db
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=

# 文件上传配置
spring.servlet.multipart.max-file-size=100MB
spring.servlet.multipart.max-request-size=100MB

# 文件存储路径
app.storage.path=./storage
```

## 定时任务

系统自动执行以下定时任务：

| 任务 | 执行频率 | 说明 |
|------|----------|------|
| 清理过期分享 | 每小时 | 自动将过期分享标记为失效 |
| 每日清理 | 每天凌晨3点 | 完整系统清理 |

## 安全性说明

1. **密码安全**: 所有密码使用BCrypt加密存储
2. **会话管理**: 基于Spring Security的Session认证
3. **权限控制**: 基于角色的访问控制 (RBAC)
4. **操作审计**: 所有关键操作都有日志记录
5. **水印保护**: 文件预览时自动添加水印防截图

## 浏览器兼容性

- Chrome 80+
- Firefox 75+
- Edge 80+
- Safari 13+

## 许可

本项目仅供学习和研究使用。

## 联系方式

如有问题，请通过项目仓库提交Issue。
