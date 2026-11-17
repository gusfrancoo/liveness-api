INSERT INTO roles (id, code, name, description, created_at, updated_at)
VALUES ('10000000-0000-0000-0000-000000000001', 'ADMIN', 'Administrador', 'Perfil administrativo inicial', now(), now());
INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES ('20000000-0000-0000-0000-000000000001', 'account:read', 'Consultar propria conta', 'Acesso ao perfil autenticado', now(), now());
INSERT INTO role_permissions (role_id, permission_id)
VALUES ('10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001');
