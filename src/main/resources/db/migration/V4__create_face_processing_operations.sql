CREATE TABLE face_processing_operations (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    request_key uuid NOT NULL,
    user_name varchar(150) NOT NULL,
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'UNKNOWN')),
    content_type varchar(30) NOT NULL,
    photo bytea,
    identifier varchar(250),
    error_code varchar(80),
    started_at timestamptz,
    finished_at timestamptz,
    processing_deadline timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT face_processing_photo_size CHECK (photo IS NULL OR octet_length(photo) <= 5242880),
    CONSTRAINT face_processing_payload CHECK (
        (status IN ('PENDING', 'PROCESSING') AND photo IS NOT NULL)
        OR (status IN ('COMPLETED', 'FAILED', 'UNKNOWN') AND photo IS NULL)
    )
);

CREATE INDEX face_processing_pending_idx ON face_processing_operations(created_at, id) WHERE status = 'PENDING';
CREATE INDEX face_processing_user_idx ON face_processing_operations(user_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX face_processing_active_user_idx ON face_processing_operations(user_id)
    WHERE status IN ('PENDING', 'PROCESSING', 'UNKNOWN');
CREATE UNIQUE INDEX face_processing_request_idx ON face_processing_operations(user_id, request_key);
