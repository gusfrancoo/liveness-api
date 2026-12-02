INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES ('20000000-0000-0000-0000-000000000002', 'faces:register', 'Cadastrar propria face', 'Cadastro facial vinculado a conta autenticada', now(), now());

INSERT INTO role_permissions (role_id, permission_id)
SELECT id, '20000000-0000-0000-0000-000000000002'::uuid FROM roles WHERE code = 'ADMIN';
