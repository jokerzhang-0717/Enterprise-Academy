-- 软删行仍占着唯一索引（工号 / 部门名 / 证书编号 / 考试编号），
-- 导致「删掉再建同名」直接报 400 数据约束校验失败。
-- 办法：删除时在应用层把唯一列改成「原值#d{id}」，并把历史软删行批量补一遍。
-- 幂等：已经带 #d 后缀的行不再改动。
-- 应用层同步实现见 CertificateService#remove / UserService#remove /
-- DepartmentService#remove / ExamService#remove。

UPDATE sys_user
   SET employee_no = CONCAT(LEFT(employee_no, 32 - CHAR_LENGTH(CONCAT('#d', id))), '#d', id)
 WHERE deleted_at IS NOT NULL
   AND employee_no NOT LIKE '%#d%';

UPDATE department
   SET name = CONCAT(LEFT(name, 64 - CHAR_LENGTH(CONCAT('#d', id))), '#d', id)
 WHERE deleted_at IS NOT NULL
   AND name NOT LIKE '%#d%';

UPDATE certificate_issue
   SET serial_number = CONCAT(LEFT(serial_number, 64 - CHAR_LENGTH(CONCAT('#d', id))), '#d', id)
 WHERE deleted_at IS NOT NULL
   AND serial_number NOT LIKE '%#d%';

UPDATE exam
   SET code = CONCAT(LEFT(code, 64 - CHAR_LENGTH(CONCAT('#d', id))), '#d', id)
 WHERE deleted_at IS NOT NULL
   AND code IS NOT NULL
   AND code NOT LIKE '%#d%';

-- 复核计数：这四个数字非 0 说明历史上确实有唯一值被困住
SELECT 'deleted_users' AS target, COUNT(*) AS rows_with_suffix FROM sys_user WHERE employee_no LIKE '%#d%'
UNION ALL SELECT 'deleted_departments', COUNT(*) FROM department WHERE name LIKE '%#d%'
UNION ALL SELECT 'deleted_certificates', COUNT(*) FROM certificate_issue WHERE serial_number LIKE '%#d%'
UNION ALL SELECT 'deleted_exams', COUNT(*) FROM exam WHERE code LIKE '%#d%';