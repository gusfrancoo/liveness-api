# Prova de Vida API

API Java independente para autenticação JWT e controle de acesso relacional. Java 21, Spring Boot 4.1.2, Spring Security, PostgreSQL, Flyway, Lombok e MapStruct.

## Preparar a configuração local

Requisitos: Docker com Compose e JDK 21 para gerar as chaves ou executar pela IDE. A imagem da API faz o próprio build com JDK 21 e Maven Wrapper. Se o Java padrão for outra versão, configure `JAVA_HOME` e o PATH apenas no terminal usado para executar o projeto.

```powershell
Copy-Item .env.example .env
# Edite DB_PASSWORD no .env e escolha uma senha local.
java scripts/GenerateJwtKeys.java
```

Para criar a primeira conta, configure no `.env`:

```dotenv
BOOTSTRAP_ADMIN_ENABLED=true
BOOTSTRAP_ADMIN_NAME=Administrador
BOOTSTRAP_ADMIN_EMAIL=seu-email
BOOTSTRAP_ADMIN_PASSWORD=sua-senha-local
```

A senha precisa ter pelo menos 12 caracteres e no máximo 72 bytes UTF-8. Não use os textos acima literalmente. O arquivo `.env` e as chaves em `.secrets` são locais e ignorados pelo Git.

Após criar o administrador, desative o bootstrap e remova sua senha em texto do `.env`. O bootstrap é idempotente: uma conta ADMIN ativa existente mantém a senha; uma conta conflitante não é promovida. O gerador de chaves recusa sobrescrever arquivos existentes.

## Executar Java e PostgreSQL no Docker

```powershell
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:8081/actuator/health
```

São dois containers independentes na mesma rede. A API aguarda o health check do PostgreSQL, executa as migrations e fica disponível em `127.0.0.1:8081`. O banco é publicado em `127.0.0.1:5433`. `API_PORT` e `POSTGRES_PORT` alteram somente as portas do host; internamente a API usa `postgres:5432` e escuta em `0.0.0.0:8081` para receber o encaminhamento do Docker.

A imagem final roda como usuário sem privilégios, contém o JAR e o JRE, e não inclui Maven, fontes, `.env` ou chaves. A whitelist do `.dockerignore` limita o contexto de build. As chaves são montadas como secrets somente no container Java, em `/run/secrets`, a partir de `JWT_PRIVATE_KEY_FILE` e `JWT_PUBLIC_KEY_FILE`. Em hosts Linux, os arquivos precisam permitir leitura pelo usuário do container (UID 10001); a montagem local de secrets preserva as permissões do arquivo de origem.

```powershell
docker compose logs -f api-java
docker compose down
```

`down` remove os containers e a rede, preservando o volume `portfolio-data`. Evite `down -v` se quiser manter os usuários e demais dados. Para aplicar mudanças de configuração, execute novamente `docker compose up -d`; para alterações de código, inclua `--build`.

O Dockerfile empacota sem executar os testes que precisam de Docker. A validação completa continua sendo `mvnw.cmd verify`, executada separadamente com Testcontainers.

## Executar Java pela IDE ou Maven

```powershell
docker compose stop api-java
docker compose up -d --wait postgres
.\mvnw.cmd spring-boot:run
```

No primeiro uso, pode omitir `stop api-java`. Nesse modo, somente o PostgreSQL roda em container; o Java usa `DB_URL` e os caminhos `JWT_PRIVATE_KEY`/`JWT_PUBLIC_KEY` do `.env`. Se mudar `POSTGRES_PORT`, ajuste também a porta de `DB_URL` para a execução pela IDE. Pare a API da IDE antes de voltar a subir `api-java` na mesma porta.

O `.env` é lido pelo Compose e pelo Spring; variáveis de ambiente do processo têm precedência sobre a configuração Spring. No Compose, a URL interna do banco e o endereço de escuta do Java são definidos explicitamente, para não herdar os endereços de localhost usados na IDE.

## Contratos implementados

| Método | Caminho | Acesso |
| --- | --- | --- |
| GET | `/actuator/health` | Público, sem detalhes internos. |
| POST | `/api/v1/auth/login` | Email e senha; retorna `tokenType`, `accessToken`, `expiresIn`. |
| GET | `/api/v1/users/me` | Bearer JWT e permissão `account:read`. |
| POST | `/api/v1/users/me/face` | Bearer JWT e `faces:register`; multipart `selfie` até 5 MB; retorna 202 com operação. |
| GET | `/api/v1/users/me/face/operations/{operationId}` | Consulta de status restrita ao dono da operação. |
| GET | `/api/v1/users/me/face/operations/latest` | Última operação da conta, para recuperar o acompanhamento. |

O perfil inclui `faceCollected`, que indica coleta facial confirmada pelo Python.
A migration V5 adiciona a flag e recupera operações concluídas existentes.

Login recebe `{"email":"...","password":"..."}`. JWT RSA/RS256 com duração padrão de 2 horas. Não há refresh token nem endpoint de revogação individual. Desativação da conta e remoção das permissões são verificadas no banco a cada chamada.

`/users/me` retorna id, nome, email, perfis e permissões efetivas. A API nunca devolve hash de senha. ADMIN é um registro do banco e recebe permissões explícitas; não existe bypass universal por nome de perfil.

Erros de validação e segurança usam `ApiErrorResponse`: timestamp, status, code, message, path, traceId e errors por campo. `X-Request-Id` permite relacionar uma resposta aos logs. Códigos HTTP: 400 para validação, 401 para autenticação e 403 para autorização.

OpenAPI e Swagger estão desabilitados por padrão. `API_DOCS_ENABLED=true` habilita as rotas `/v3/api-docs` e `/swagger-ui/index.html`, protegidas por ADMIN. O JSON pode ser consultado enviando o mesmo Bearer JWT; habilitar a documentação não libera o acesso anonimamente.

## Organização

Contrato da coleta e configuração do Python: [API de coleta facial](docs/API-COLETA-FACIAL.md).

- `modules/auth`: requests/responses, login e emissão do JWT.
- `modules/users`: entidade, repository, serviço, controller e mapper.
- `modules/accesscontrol`: perfis, permissões e consultas dos vínculos.
- `security`: configuração, carregamento da conta atual e handlers de segurança.
- `common`: persistência compartilhada, wrapper de erro e handler global.
- `db/migration`: schema com cinco tabelas e seed ADMIN/account:read.

Os services recebem dependências `final` em um único construtor com `@Autowired`. Não há injeção por campos no código de produção. Requests e responses são separados, e entidades JPA não constituem o contrato HTTP.

## Validar

```powershell
.\mvnw.cmd spotless:apply
.\mvnw.cmd verify
```

`verify` confere a formatação, executa testes com PostgreSQL 17.12 via Testcontainers e empacota a aplicação. Os testes geram chaves temporárias e credenciais fictícias próprias; não precisam de `.env`, banco de desenvolvimento nem API Python. Docker precisa estar disponível: os testes não são pulados silenciosamente.

Os testes cobrem login, JWT inválido/expirado, issuer/audience, autorização com o mesmo token após remoção de vínculos, usuário inativo, união de perfis, constraints, bootstrap, validação HTTP e CORS.

## Escopo e próximos incrementos

O cadastro facial por foto pode ser encaminhado ao Python pela API Java. Comparação facial, prova de vida e CRUD administrativo continuam pendentes. O frontend já possui login/perfil, mas a coleta ainda precisa consumir a nova rota. Frontend e Python não foram alterados nesta entrega. Antes de exposição pública, implementar limitação de tentativas de login e revisar HTTPS, provisionamento de chaves e operação; o padrão atual é uso local.

Planejamento e acompanhamento em [docs/PLANO-API-JAVA-SPRING.md](docs/PLANO-API-JAVA-SPRING.md), [modelo RBAC](docs/MODELO-RELACIONAL-RBAC.md) e [progresso](docs/PROGRESSO.md).
