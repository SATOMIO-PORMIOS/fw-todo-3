-- Add ten English-only titles so the list spans multiple pages.
-- Safe to run more than once: titles already present are skipped.
INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-06', 'Pagination sample 06', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-01', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-06');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-07', 'Pagination sample 07', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-02', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-07');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-08', 'Pagination sample 08', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-03', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-08');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-09', 'Pagination sample 09', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-04', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-09');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-10', 'Pagination sample 10', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-05', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-10');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-11', 'Pagination sample 11', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-06', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-11');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-12', 'Pagination sample 12', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-07', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-12');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-13', 'Pagination sample 13', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-08', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-13');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-14', 'Pagination sample 14', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-09', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-14');

INSERT INTO todos (title, detail, category, priority, due_date, completed)
SELECT 'todo-15', 'Pagination sample 15', CONVERT(0xE5ADA6E7BF92 USING utf8mb4), 2, '2026-12-10', FALSE
WHERE NOT EXISTS (SELECT 1 FROM todos WHERE title = 'todo-15');

