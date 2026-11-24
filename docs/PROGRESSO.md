# Progresso da implementação

## Duração da sessão — 24/11/2026

A duração padrão do JWT passou de 15 minutos para 2 horas (`app.jwt.ttl: 2h`),
conforme solicitado. O teste de login verifica `expiresIn: 7200`. Maven `verify`
aprovado com 14 testes, sem falhas, erros ou testes pulados. Tokens já emitidos
mantêm a expiração original; é necessário novo login para receber o novo prazo.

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

## Execução Java + PostgreSQL no Compose — 17/11/2026

Adicionados Dockerfile com build em estágios e runtime JRE 21 sem privilégios, `.dockerignore` com whitelist e serviço `api-java` no Compose. PostgreSQL e Java são containers separados na mesma rede. A API aguarda o banco saudável; ambos possuem health checks e as portas publicadas continuam limitadas ao localhost.

As chaves JWT são montadas como secrets em tempo de execução. Fontes, Maven, `.env` e chaves não integram a imagem final. O volume `portfolio-data` mantém os dados entre recriações. Portas do host são configuráveis, e a execução somente do PostgreSQL para uso da IDE foi preservada.

Validações concluídas:

- `docker compose config --quiet`: configuração válida.
- Build real da imagem a partir dos fontes concluído.
- `mvnw.cmd verify`: 13 testes aprovados, zero falhas/erros/pulados; formatação e empacotamento aprovados.
- Modo somente PostgreSQL iniciado com sucesso mesmo com caminhos de secrets inexistentes.
- Java e PostgreSQL ficaram healthy com `docker compose up -d --wait`.
- HTTP real pela porta publicada: health UP, login, perfil ADMIN/account:read, 401 sem token e contratos OpenAPI autenticados.
- Confirmados UID 10001 no runtime e ausência de fontes, Maven e secrets na imagem sem os mounts de execução.
- Após `down` sem remoção do volume e novo `up`, login retornou a mesma conta; banco permaneceu com um único usuário, sem duplicação pelo bootstrap.

A validação usou projeto Compose, portas, credenciais e chaves temporários. Ao final, somente os containers, a rede e o volume desse projeto isolado foram removidos. Nenhum `.env` ou banco de desenvolvimento foi criado ou substituído. A imagem local permanece disponível.

O README descreve execução completa e pela IDE. Python/Milvus e integração frontend continuam fora desta entrega; não houve mudança nos fontes Java nem nos repositórios Python/frontend.

## Integração de login no frontend — 23/11/2026

O projeto irmão `portifolio-dev` passou a consumir os contratos existentes de
`POST /api/v1/auth/login` e `GET /api/v1/users/me`. Não foi necessário criar outros
endpoints nem alterar o schema, as regras de autenticação ou o RBAC. A consulta
`users/me` identifica a conta durante o login; a tela de perfil fica para uma etapa
posterior, usando a opção já existente no popup da sidebar. JWT permanece somente
em memória no frontend, sem cookies, refresh token ou persistência entre recarregamentos.

No backend, ampliada a cobertura de integração do contrato consumido pela tela:
presença de token, identificador e nome da conta, headers sem cache, preflight de
login e fluxo com Origin/Bearer, sem Set-Cookie ou credenciais CORS. Login com
email em maiúsculas confirma a normalização já existente.

Validação com JDK 21.0.11 e Docker:

```powershell
.\mvnw.cmd -B -ntp spotless:apply verify
```

Resultado: BUILD SUCCESS; 14 testes, zero falhas, erros ou testes pulados.
Spotless aplicou a formatação do teste alterado.

Também foram observados no Chrome login real, erro de credenciais, consulta do
conta autenticada e logout local, com API Java e PostgreSQL isolados para revisão. Banco,
chaves e credenciais de desenvolvimento não foram criados nem substituídos.
O temporizador de expiração do frontend não foi observado até o fim porque a
automação do navegador foi interrompida com Escape; os testes da API continuam
cobrindo rejeição de JWT expirado.

Tela de perfil, CRUD administrativo e integração Python/Milvus permanecem pendentes.
O trabalho foi limitado ao login para revisão antes de iniciar o próximo item.
As alterações desta entrega foram deixadas sem commit para revisão do usuário.
