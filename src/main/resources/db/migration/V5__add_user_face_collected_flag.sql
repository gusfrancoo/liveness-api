ALTER TABLE users ADD COLUMN face_collected boolean NOT NULL DEFAULT false;

UPDATE users u
SET face_collected = true, updated_at = now()
WHERE EXISTS (
    SELECT 1 FROM face_processing_operations operation
    WHERE operation.user_id = u.id AND operation.status = 'COMPLETED'
);
