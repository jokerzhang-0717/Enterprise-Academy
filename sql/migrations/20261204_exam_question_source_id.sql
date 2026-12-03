-- 20261204_exam_question_source_id.sql
-- 目的：给 exam_question 增加 source_id —— 卷面题指回它复制自哪道题库题。
--       有了它，「改题库题 → 同步到未发布卷面」「删卷退题时按来源去重」才做得准。
-- 幂等：列 / 索引已存在则跳过；回填只补 source_id 仍为空的历史卷面题。
-- 执行：mysql -uroot -p enterprise_academy < sql/migrations/20261204_exam_question_source_id.sql
--       执行末尾会打印 library_questions / paper_questions / paper_questions_with_source 供核对。

SET NAMES utf8mb4;

-- 1) 加列
SET @has_col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_question' AND COLUMN_NAME = 'source_id'
);
SET @sql := IF(@has_col = 0,
  'ALTER TABLE exam_question ADD COLUMN source_id BIGINT UNSIGNED NULL COMMENT ''复制来源：题库题 id；NULL = 本身是题库题或历史未回填数据'' AFTER exam_id',
  'SELECT ''exam_question.source_id 已存在，跳过'' AS skip_note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 加索引（同步/删卷都按 source_id 反查）
SET @has_idx := (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'exam_question' AND INDEX_NAME = 'idx_question_source'
);
SET @sql := IF(@has_idx = 0,
  'ALTER TABLE exam_question ADD KEY idx_question_source (source_id)',
  'SELECT ''索引 idx_question_source 已存在，跳过'' AS skip_note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3) 回填历史卷面题：按「题型 + 分值 + 题干 + 答案」指纹一对一挂到题库题（exam_id IS NULL 的那批）
--    用派生表包一层，避免 MySQL 1093（不能在 UPDATE 里直接子查询同一张表）。
UPDATE exam_question q
JOIN (
  SELECT MIN(l.id) AS source_id,
         MD5(CONCAT_WS('|', l.type, l.score, l.title, IFNULL(l.correct_answer, ''))) AS fp
  FROM exam_question l
  WHERE l.deleted_at IS NULL AND l.exam_id IS NULL
  GROUP BY fp
) m
  ON m.fp = MD5(CONCAT_WS('|', q.type, q.score, q.title, IFNULL(q.correct_answer, '')))
SET q.source_id = m.source_id
WHERE q.deleted_at IS NULL AND q.exam_id IS NOT NULL AND q.source_id IS NULL;

-- 4) 核对：题库题数 / 卷面题数 / 已回填来源的卷面题数（后两者应尽量相等）
SELECT
  (SELECT COUNT(*) FROM exam_question WHERE deleted_at IS NULL AND exam_id IS NULL) AS library_questions,
  (SELECT COUNT(*) FROM exam_question WHERE deleted_at IS NULL AND exam_id IS NOT NULL) AS paper_questions,
  (SELECT COUNT(*) FROM exam_question
    WHERE deleted_at IS NULL AND exam_id IS NOT NULL AND source_id IS NOT NULL) AS paper_questions_with_source;