-- 一次性口令 / 首次登录强制改密：给 sys_user 增加「下次登录必须改密」标记。
-- 幂等：列已存在时不做任何事，可重复执行。

SET @has_column := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_user'
    AND COLUMN_NAME = 'must_change_password'
);

SET @ddl := IF(
  @has_column = 0,
  'ALTER TABLE sys_user ADD COLUMN must_change_password TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''1=下次登录必须改密（初始/重置口令）'' AFTER account_status',
  'DO 0'
);

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT COUNT(*) AS users_need_change FROM sys_user WHERE must_change_password = 1;