-- v_learner_profile 原来对 enrollment 求和 / 计数时没有排除已删课程，
-- 于是「课程被软删」后学员看板仍显示那门课的学时与「已完成 1 门」，与课程列表自相矛盾。
-- 这里把 learning_hours 与 completed_courses 都改成 JOIN course 且 deleted_at IS NULL。
-- certificate_count 口径不变（本来就是 status=2 且未删）。

CREATE OR REPLACE
  ALGORITHM=UNDEFINED
  DEFINER=`root`@`localhost`
  SQL SECURITY DEFINER
VIEW `v_learner_profile` AS
SELECT
  `u`.`id`            AS `user_id`,
  `u`.`employee_no`   AS `employee_no`,
  `u`.`name`          AS `name`,
  `d`.`name`          AS `department`,
  `u`.`job_title`     AS `job_title`,
  `u`.`avatar_url`    AS `avatar_url`,
  `u`.`role`          AS `role`,
  `u`.`account_status` AS `account_status`,
  `u`.`last_active_at` AS `last_active_at`,
  IFNULL((
    SELECT SUM(`e`.`study_hours`)
    FROM `enrollment` `e`
    JOIN `course` `c` ON `c`.`id` = `e`.`course_id` AND `c`.`deleted_at` IS NULL
    WHERE `e`.`user_id` = `u`.`id`
  ), 0)               AS `learning_hours`,
  (
    SELECT COUNT(0)
    FROM `enrollment` `e`
    JOIN `course` `c` ON `c`.`id` = `e`.`course_id` AND `c`.`deleted_at` IS NULL
    WHERE `e`.`user_id` = `u`.`id` AND `e`.`status` = 3
  )                   AS `completed_courses`,
  (
    SELECT COUNT(0)
    FROM `certificate_issue` `c`
    WHERE `c`.`user_id` = `u`.`id`
      AND `c`.`status` = 2
      AND `c`.`deleted_at` IS NULL
  )                   AS `certificate_count`
FROM `sys_user` `u`
LEFT JOIN `department` `d` ON `d`.`id` = `u`.`department_id`
WHERE `u`.`deleted_at` IS NULL;

SELECT user_id, employee_no, learning_hours, completed_courses
FROM v_learner_profile
ORDER BY user_id
LIMIT 5;