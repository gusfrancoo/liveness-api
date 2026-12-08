# Progresso da implementação

## Duração da sessão — 24/11/2026

A duração padrão do JWT passou de 15 minutos para 2 horas (`app.jwt.ttl: 2h`),
conforme solicitado. O teste de login verifica `expiresIn: 7200`. Maven `verify`
aprovado com 14 testes, sem falhas, erros ou testes pulados. Tokens já emitidos
mantêm a expiração original; é necessário novo login para receber o novo prazo.

## Entrega inicial — 17/11/2026

Repositório próprio `liveness-api`, Java 21 e Spring Boot 4.1.2, criado a partir do Spring Initializr oficial. Maven Wrapper, PostgreSQL local em Docker Compose, Flyway, Spring Security, Lombok, MapStruct, springdoc e Spotless configurados.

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

O projeto irmão `liveness-web` passou a consumir os contratos existentes de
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

## Execucao local pelo VS Code - 02/12/2026

Configurada a execucao local para reutilizar o banco portfolio_review no container
portfolio-postgres existente. O .env, as chaves JWT e a configuracao de execucao
ficam locais e ignorados pelo Git. O Play usa JDK 21 e carrega o .env.
O banco deve estar iniciado no Docker antes de executar a API.

Validacao: inicializacao real com JDK 21, conexao ao banco existente e
GET /actuator/health retornando HTTP 200 com status UP. A API de verificacao foi
encerrada para liberar a porta 8081 ao Play do usuario. O botao da extensao nao
foi acionado por automacao. Nenhum fonte Java ou dado de usuario foi alterado.

## Orquestracao Java do cadastro facial por foto - 02/12/2026

Implementado POST /api/v1/users/me/face, autenticado, multipart selfie JPEG/PNG
ate 5 MB. O Java usa UUID/nome da conta atual e FACE_ENTERPRISE_ID do servidor
para chamar POST /api/save no Python. O retorno publico contem identifier.
Migration V3 adiciona faces:register e concede a permissao explicitamente ao ADMIN.
Erros de upload/dependencia usam ApiErrorResponse; chamadas possuem timeout e
nao repetem automaticamente o salvamento. Nenhuma imagem e persistida no Java.
Contrato, configuracao, organizacao e limites em API-COLETA-FACIAL.md.

Validacao: mvnw.cmd -o -B -ntp spotless:apply verify, JDK 21.0.11 e Docker.
BUILD SUCCESS; 20 testes, zero falhas, erros ou pulados. PostgreSQL real via
Testcontainers e servidor HTTP de teste representando o Python. Cobertos multipart,
identidade derivada do principal, campos forjados, permissao atual com mesmo JWT,
upload invalido, rejeicao/erro/resposta invalida do Python, timeout sem retry e
indisponibilidade de conexao. A migration V3 foi aplicada no banco isolado de testes.

Limites: nao foram executadas inferencia nem gravacao no Milvus real. Python e
frontend nao foram alterados por esta entrega. A coleta criada em paralelo no
frontend ja envia selfie JPEG e Bearer; falta informar endpoint no FaceEnrollment.
Nao implementados comparacao, prova de vida, substituicao ou idempotencia do cadastro.
O endpoint Python atual nao aplica o helper Basic Auth; acesso direto deve ficar
restrito ao ambiente interno/local. Nenhum commit realizado.

## Legibilidade da orquestracao facial - 02/12/2026

Renomeados os metodos publicos enroll para save no controller e no service.
FaceProcessingClient.save agora coordena metodos privados para multipart,
parte da foto/headers, chamada HTTP, validacao da resposta e traducao dos erros.
O service separa validacao e leitura da foto, evitando chamadas aninhadas.
Preservadas as separacoes visuais dos blocos e o formatador existente.
Documentado que AccountPrincipal e resolvido pelo Spring a partir do JWT e
carregado do banco, sem envio desse objeto pelo frontend.

Validacao: mvnw.cmd -o -B -ntp spotless:apply verify com JDK 21 e Docker:
BUILD SUCCESS; 20 testes aprovados, zero falhas, erros ou pulados. Contrato HTTP,
permissoes e comportamento de integracao preservados. Nao executada inferencia
real no Python/Milvus nesta refatoracao. Sem commits.

## Nome do metodo de envio ao Python - 02/12/2026

Renomeado FaceProcessingClient.save para send, com atualizacao do service, teste
e contrato documentado. Controller e service mantem save. Sem mudanca de comportamento.
Validacao: mvnw.cmd -o -B -ntp verify com JDK 21 e Docker: BUILD SUCCESS;
20 testes, zero falhas, erros ou pulados. Sem commits.

## Operacao facial persistida e polling - 02/12/2026

Implementado recebimento assincrono: POST /api/v1/users/me/face retorna 202 com
operationId e Location apos persistir a operacao. Migration V4 cria
face_processing_operations com usuario, chave do envio, status, datas, resultado,
erro e foto temporaria bytea. Consultas de status usam projecao sem a foto e sao
restritas ao dono da operacao e a permissao faces:register.

FaceProcessingWorker executa uma operacao por vez em scheduler dedicado interno,
sem manter a requisicao do frontend aberta. Transacoes de admissao, claim e
conclusao sao curtas; o HTTP Python roda fora delas. A fila admite ate 20 pendentes.
A chave do envio deduplica repeticoes inclusive apos conclusao. Admissao e
idempotencia usam trava transacional; SKIP LOCKED impede claim duplicado.
Conta e permissao sao revalidadas antes de chamar o Python.

A foto e removida logicamente nos estados finais. Pendentes persistidas podem
ser executadas apos reinicio; PROCESSING interrompido nao e reenviado. Apos o
prazo, passa a UNKNOWN. Timeout/resposta invalida tambem vira UNKNOWN, pois o
Python pode ter gravado. UNKNOWN bloqueia novo cadastro ate conferir o resultado;
reconciliacao administrativa automatica nao foi implementada. O timeout do worker
e configuravel por FACE_PROCESSING_TIMEOUT, com padrao inicial de 10 minutos.

Frontend liveness-web atualizado: BFF aceita 202, expoe consulta de status e
mantem JWT Java no servidor. TanStack Query recupera latest ao abrir a secao,
aumenta intervalos-base de 5/10/15 segundos com jitter de 10%, pausa em aba oculta,
encerra em estado final/401/403 e limita acompanhamento automatico a 15 minutos.
Falha de consulta nao vira falha do cadastro. Nova tentativa do mesmo envio usa
a mesma Idempotency-Key. Nenhuma alteracao no Python.

Validacao: mvnw.cmd -o -B -ntp clean verify, JDK 21 e Docker: BUILD SUCCESS;
26 testes, zero falhas, erros ou pulados. PostgreSQL real via Testcontainers e
servidor HTTP de teste para Python. Os testes anteriores foram adaptados para
202/status e ampliados para consulta durante processamento, isolamento por conta,
limite de fila, payload removido, permissao revogada, timeout sem retry, operacao
interrompida e idempotencia, inclusive requisicoes concorrentes.
O rebuild limpo corrigiu bytecode inconsistente em target/classes observado na
validacao incremental; nao houve alteracao de regras de seguranca por esse motivo.
Frontend: 4 testes da politica de polling, TypeScript, lint e build aprovados.

Limites: nao executados inferencia real/Milvus, validacao visual ou teste de carga.
Historico das operacoes permanece no banco, sem expurgo automatico nesta entrega.
Uma thread por instancia Java; multiplas instancias podem processar operacoes
diferentes em paralelo. Nao ha garantia exactly-once no Python nem retentativa
cega de operacoes incertas. Contrato e explicacao em API-COLETA-FACIAL.md.
Java local precisa ser reiniciado para aplicar V4; a validacao usou banco isolado.
Alteracoes deixadas sem commit para revisao.

## Separacao dos controllers e nomes da busca de operacoes - 02/12/2026

FaceController mantem somente o POST de cadastro. FaceOperationController concentra
os GETs latest e por operationId, sem alterar URLs ou permissoes do contrato.
Renomeado FaceOperationService.claimNext para findAndStartNextPendingOperation,
e a consulta do repository para findNextPendingForUpdate. Atualizados worker,
teste e documentacao. A selecao com bloqueio e a transicao para PROCESSING foram
preservadas. O frontend ja integrado nao precisou de alteracoes nesta refatoracao.

Validacao: mvnw.cmd -o -B -ntp spotless:apply verify com JDK 21 e Docker:
BUILD SUCCESS; 26 testes, zero falhas, erros ou pulados. Sem commits.

## Flag de coleta facial no perfil - 02/12/2026

Adicionada users.face_collected pela migration V5, com padrao false e backfill
para usuarios com operacoes COMPLETED existentes. UserResponse expoe faceCollected;
o valor e carregado do banco no AccountPrincipal e mapeado por MapStruct, sem
confiar em dados enviados pelo frontend ou claims antigas.
FaceOperationService.complete marca a flag na mesma transacao que conclui a
operacao. PENDING/PROCESSING/FAILED/UNKNOWN nao confirmam coleta; uma falha em
novo cadastro nao apaga uma coleta anterior. O significado independe da origem
da imagem: foto simples hoje, captura com prova de vida futuramente.

Frontend atualizado com contrato e indicador em Dados do perfil/Coleta facial.
Ao observar COMPLETED, atualiza o perfil via Auth.js uma vez por operacao; ao
abrir Dados do perfil com false, atualiza uma vez para recuperar conclusao fora
da tela. Nenhum valor de flag e aceito do cliente, e nao ha nova regra de bloqueio
ou permissao baseada apenas nessa flag.

Validacao: mvnw.cmd -o -B -ntp spotless:apply clean verify com JDK 21 e Docker:
BUILD SUCCESS; 28 testes, zero falhas, erros ou pulados. Cobertos falso antes de
concluir, verdadeiro apos sucesso usando o mesmo token, campo forjado ignorado,
falso apos rejeicao/timeout, preservacao de coleta anterior e upgrade V4 -> V5
em schema isolado para recuperar somente operacoes confirmadas.
Frontend: TypeScript, lint e build aprovados; sem validacao visual nesta entrega.

Limite: coletas antigas somente no Milvus, sem operacao COMPLETED no Java,
nao sao inferidas pelo backfill. A API local precisa ser reiniciada para aplicar
V5; os testes usaram PostgreSQL isolado. Nenhuma alteracao no Python ou commit.

## Nome do projeto - 08/12/2026

Nome tecnico atualizado para liveness-api e titulo para Prova de Vida API.
Pacotes Java, issuer/audience JWT, enterprise-id, banco e recursos Docker
foram preservados para manter dados e compatibilidade.
