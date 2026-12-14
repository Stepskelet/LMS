-- Run in a fresh test database. All fixture rows are rolled back.
BEGIN;
SET LOCAL search_path = lms, pg_catalog;
INSERT INTO roles VALUES (1,'teacher'),(2,'student');
INSERT INTO users VALUES (1,1,'author@example.org','fixture','active'),
                         (2,2,'learner@example.org','fixture','active');
INSERT INTO course VALUES (10,1,'SQL','published',100,20,75),(11,1,'Java','draft',0,NULL,70);
INSERT INTO module VALUES (101,10,'Intro',1,true),(102,10,'Keys',2,true),(103,11,'Types',1,true);
INSERT INTO module_prerequisite VALUES (10,102,101);
INSERT INTO lesson VALUES (201,10,101,'Keys','Example'),(202,11,103,'Types','Example');
INSERT INTO assignment VALUES (301,10,101,'test',2,1,2),(302,10,102,'manual',10,7,1);
INSERT INTO question VALUES (401,301,'Select a key',2);
INSERT INTO answer_option VALUES (501,301,401,'PK',true);
INSERT INTO payment VALUES (1,2,10,100,'paid');
INSERT INTO enrollment VALUES (1,2,10,'in_progress',NULL);
INSERT INTO lesson_progress VALUES (10,1,201);
INSERT INTO attempt VALUES (1,10,1,301,'test',2,'graded',2,NULL),
                           (2,10,1,302,'manual',10,'pending',NULL,NULL);
INSERT INTO attempt_answer VALUES (301,1,501);
UPDATE attempt SET status='graded', score=8, reviewer_id=1 WHERE attempt_id=2;

CREATE FUNCTION pg_temp.reject(stmt text, expected text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE stmt;
    EXCEPTION WHEN OTHERS THEN
        IF SQLSTATE <> expected THEN RAISE; END IF;
        RAISE NOTICE 'OK % %', SQLSTATE, stmt;
        RETURN;
    END;
    RAISE EXCEPTION 'Unexpected success: %', stmt;
END $$;
SELECT pg_temp.reject('INSERT INTO enrollment VALUES (2,2,10,''active'',NULL)','23505');
SELECT pg_temp.reject('INSERT INTO enrollment VALUES (3,99,10,''active'',NULL)','23503');
SELECT pg_temp.reject('INSERT INTO module_prerequisite VALUES (10,101,101)','23514');
SELECT pg_temp.reject('INSERT INTO module_prerequisite VALUES (10,101,103)','23503');
SELECT pg_temp.reject('UPDATE assignment SET max_attempts=0 WHERE assignment_id=301','23514');
SELECT pg_temp.reject('UPDATE assignment SET pass_score=3 WHERE assignment_id=301','23514');
SELECT pg_temp.reject('UPDATE attempt SET reviewer_id=1 WHERE attempt_id=1','23514');
SELECT pg_temp.reject('UPDATE attempt SET score=11 WHERE attempt_id=2','23514');
SELECT pg_temp.reject('INSERT INTO lesson_progress VALUES (10,1,202)','23503');
SELECT pg_temp.reject('INSERT INTO certificate VALUES (1,1,DEFAULT,''early'')','23503');
UPDATE enrollment SET status='completed', final_score=86.67 WHERE enrollment_id=1;
INSERT INTO certificate VALUES (1,1,DEFAULT,'LMS-2026-0010-000001');
SELECT pg_temp.reject('INSERT INTO certificate VALUES (2,1,DEFAULT,''duplicate'')','23505');
DO $$
BEGIN
    IF (SELECT count(*) FROM certificate WHERE enrollment_id=1) <> 1
       OR (SELECT count(*) FROM attempt WHERE enrollment_id=1 AND status='graded') <> 2
    THEN RAISE EXCEPTION 'Unexpected course outcome'; END IF;
    RAISE NOTICE 'OK course completed';
END $$;
ROLLBACK;
