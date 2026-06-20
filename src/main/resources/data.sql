-- 插入部门数据
INSERT INTO department (name, created_at, updated_at) VALUES ('技术部', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
INSERT INTO department (name, created_at, updated_at) VALUES ('销售部', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
INSERT INTO department (name, created_at, updated_at) VALUES ('人事部', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 将所有非个人文件夹的上传审批开关默认开启
UPDATE folder SET requires_upload_approval = true WHERE is_personal = false;

-- 插入用户数据
-- 密码均为123456（BCrypt加密格式）
INSERT INTO "user" (username, password, real_name, role, department_id, login_fail_count, is_locked, created_at)
VALUES ('zhangsan', '$2a$10$H4NdpmfjHkTtyIXADlJCQefk5WIpKJiUPS7MGj64POz3KgrxsuOdS', '张三', 'dept_admin', 1, 0, false, CURRENT_TIMESTAMP);

INSERT INTO "user" (username, password, real_name, role, department_id, login_fail_count, is_locked, created_at)
VALUES ('lisi', '$2a$10$H4NdpmfjHkTtyIXADlJCQefk5WIpKJiUPS7MGj64POz3KgrxsuOdS', '李四', 'employee', 1, 0, false, CURRENT_TIMESTAMP);

INSERT INTO "user" (username, password, real_name, role, department_id, login_fail_count, is_locked, created_at)
VALUES ('wangwu', '$2a$10$H4NdpmfjHkTtyIXADlJCQefk5WIpKJiUPS7MGj64POz3KgrxsuOdS', '王五', 'employee', 2, 0, false, CURRENT_TIMESTAMP);

INSERT INTO "user" (username, password, real_name, role, department_id, login_fail_count, is_locked, created_at)
VALUES ('zhaoliu', '$2a$10$H4NdpmfjHkTtyIXADlJCQefk5WIpKJiUPS7MGj64POz3KgrxsuOdS', '赵六', 'employee', 3, 0, false, CURRENT_TIMESTAMP);

INSERT INTO "user" (username, password, real_name, role, department_id, login_fail_count, is_locked, created_at)
VALUES ('admin', '$2a$10$H4NdpmfjHkTtyIXADlJCQefk5WIpKJiUPS7MGj64POz3KgrxsuOdS', 'admin', 'super_admin', NULL, 0, false, CURRENT_TIMESTAMP);
