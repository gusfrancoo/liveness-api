# Progresso da implementação

## Entrega inicial — 17/11/2026

Repositório próprio `portifolio-dev-api`, Java 21 e Spring Boot 4.1.2, criado a partir do Spring Initializr oficial. Maven Wrapper, PostgreSQL local em Docker Compose, Flyway, Spring Security, Lombok, MapStruct, springdoc e Spotless configurados.

Implementado:

- Schema com users, roles, permissions, user_roles e role_permissions, constraints e índices.
- Seed de ADMIN e account:read, sem credenciais em migrations.
- Bootstrap opcional do administrador com BCrypt, validação e proteção contra promoção silenciosa de conta existente.
- Login JWT RS256 com assinatura, expiração, issuer e audience validados.
- Resolução de authorities atuais no PostgreSQL em número fixo de consultas, sem cache de autorização e sem bypass universal para ADMIN.
- Endpoints POST /api/v1/auth/login, GET /api/v1/users/me e health público mínimo.
- Requests/responses separados, MapStruct, handler global de erros e handlers de segurança com o mesmo wrapper.
- Correlação de requisições por traceId/X-Request-Id, CORS e acesso restrito por padrão.
- Documentação OpenAPI protegida e desabilitada por padrão; gerador local de chaves que recusa sobrescrita.

Validação executada com JDK 21.0.11:

```powershell
.\mvnw.cmd -B -ntp spotless:apply verify
```

Resultado: BUILD SUCCESS; 13 testes, zero falhas, zero erros e zero testes pulados. PostgreSQL 17.12 real iniciado e descartado pelo Testcontainers; Flyway aplicou as migrations e Hibernate validou o schema. Testes HTTP usam MockMvc com a filter chain real e JWTs assinados, sem servidor HTTP em porta externa.

Cobertura: login/perfil, senha inválida/conta inexistente com erro genérico, validação e JSON inválido, token ausente/inválido/expirado, issuer/audience/subject/assinatura, remoção e restauração de permissão com o mesmo JWT, remoção do perfil, conta inativa, união de permissões de dois perfis, bootstrap repetido/conflitante/inválido, integridade relacional, CORS e health.

O script de geração de chaves foi executado em diretório temporário, sem gravar chaves no repositório. Dependências de produção não foram copiadas dos projetos empresariais.

Limites e próximos incrementos:

- Banco de desenvolvimento e administrador real ainda devem ser configurados pelo desenvolvedor conforme README; os testes usam dados fictícios e banco isolado.
- Não houve implantação nem validação por navegador/servidor HTTP externo.
- Integração de autenticação no frontend e CRUD administrativo ainda pendentes.
- API Python, modelos e Milvus permanecem sem alterações; nenhuma chamada facial foi adicionada.
- Limitação de tentativas de login, HTTPS e provisionamento de chaves devem anteceder exposição pública. A aplicação está configurada para localhost.
- Não foi criado repositório remoto nem executado push.
