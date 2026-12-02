# API de coleta facial com operacao persistida

O fluxo agora separa o recebimento da foto de seu processamento:

```text
POST foto -> PostgreSQL/PENDING -> HTTP 202
Worker Java -> PROCESSING -> Python /api/save -> Milvus
GET status -> COMPLETED, FAILED ou UNKNOWN
```

## Contrato HTTP

Todas as rotas Java exigem Bearer JWT, conta ativa e permissao faces:register.
A identidade vem do principal, nunca de campos enviados pelo cliente.

| Metodo | Rota | Resultado |
| --- | --- | --- |
| POST | /api/v1/users/me/face | 202 com a operacao persistida |
| GET | /api/v1/users/me/face/operations/{operationId} | 200 com o estado; 404 para ID inexistente ou de outra conta |
| GET | /api/v1/users/me/face/operations/latest | 200 com a ultima operacao da conta; 404 quando ainda nao existe |

O POST recebe multipart/form-data, campo selfie, JPEG/PNG nao vazio de ate 5 MB.
A requisicao inteira tem limite de 6 MB. O Java valida tamanho e MIME declarado;
decodificacao e validade facial continuam no Python.

O header opcional Idempotency-Key recebe um UUID. O frontend cria uma chave por
foto e a reutiliza ao repetir o envio dessa mesma foto. Para a mesma conta/chave,
o servidor devolve a operacao existente, inclusive se ela ja terminou, sem chamar
o Python novamente. Nao reutilizar a chave para outra foto. Sem esse header, cada
envio recebe uma nova chave. Uma operacao ativa ou UNKNOWN bloqueia outra chave
para a mesma conta com 409. Nao ha retry automatico do cadastro no Python.

A resposta do POST inclui Location da consulta e Retry-After: 5. Exemplo:

```json
{
  "operationId": "ea072d66-d954-4cf1-907e-d2ce449f6986",
  "status": "PENDING",
  "identifier": null,
  "errorCode": null,
  "createdAt": "2026-12-02T18:00:00Z",
  "updatedAt": "2026-12-02T18:00:00Z",
  "startedAt": null,
  "finishedAt": null
}
```

Uma repeticao com a mesma chave pode devolver estado final no proprio 202.
GET retorna esse mesmo contrato. Falha no processamento aparece no corpo da
operacao consultada, com HTTP 200; falha de autenticacao, autorizacao, admissao
ou consulta usa ApiErrorResponse. A foto nao aparece na resposta.

## Estados

O perfil GET /api/v1/users/me inclui faceCollected, persistido em users.face_collected.
O valor representa uma coleta facial confirmada, independentemente de a imagem
vir da foto simples atual ou de uma futura captura com prova de vida.
Receber a foto, criar PENDING ou iniciar PROCESSING nao muda a flag. O service
marca true na mesma transacao que grava COMPLETED, apos sucesso confirmado do
Python. FAILED/UNKNOWN nao marcam coleta e nao apagam uma coleta anterior.
A flag e informativa: nao altera permissoes ou bloqueia, sozinha, uma nova coleta.

A migration V5 inicializa false e recupera true de operacoes COMPLETED existentes.
Cadastros antigos presentes somente no Milvus, sem historico de operacao no Java,
nao podem ser inferidos por essa migration e precisam de conciliacao especifica.
O frontend exibe o estado em Dados do perfil e na secao Coleta facial. Ao observar
COMPLETED no polling, atualiza a sessao/perfil via Auth.js. Ao abrir Dados do perfil
com flag false, atualiza o perfil uma vez, pois a coleta pode ter terminado fora
daquela tela. O navegador nao informa nem decide o valor da flag.

| Status | Significado |
| --- | --- |
| PENDING | Foto persistida, aguardando o worker |
| PROCESSING | Worker chamou o Python e esta esperando a resposta |
| COMPLETED | Python confirmou sucesso; identifier foi salvo |
| FAILED | Foto rejeitada pelo Python ou permissao removida antes da execucao |
| UNKNOWN | Comunicacao interrompida, resposta invalida ou trabalho interrompido; o Python pode ter salvado |

UNKNOWN interrompe o polling e bloqueia novos cadastros para a conta ate conferir
o resultado. A reconciliacao administrativa com o Milvus nao esta implementada.
Nao transformar UNKNOWN em FAILED apenas para reenviar: isso pode duplicar dados.

## Execucao e persistencia

FaceController recebe apenas o cadastro (POST). FaceOperationController expoe
as consultas de status (GET), mantendo as mesmas URLs do contrato acima.
O worker chama FaceOperationService.findAndStartNextPendingOperation(): esse
metodo busca a proxima pendente por FaceOperationRepository.findNextPendingForUpdate(),
revalida a conta e marca PROCESSING antes de devolver o trabalho ao worker.

A migration V4 cria face_processing_operations. O registro contem usuario,
chave do envio, status, datas, resultado/erro, MIME e foto temporaria em bytea.
O payload e removido logicamente quando a operacao chega a um estado final.
As consultas de status usam projecao que nao seleciona a foto.
Registros de acompanhamento permanecem no banco; nao foi adicionada politica de
expurgo do historico nem garantia de remocao fisica de backups.

FaceProcessingWorker roda em um ThreadPoolTaskScheduler dedicado, com uma thread
por instancia Java. Ele verifica a fila a cada segundo quando esta livre e
processa uma operacao por vez. A fila tem limite padrao de 20 pendentes; exceder
esse limite retorna 503 FACE_QUEUE_FULL antes de aceitar o cadastro.

FaceOperationService usa transacoes curtas. Uma trava transacional PostgreSQL
serializa admissao/deduplicacao, e FOR UPDATE SKIP LOCKED impede dois workers de
assumirem a mesma operacao. A chamada HTTP ao Python ocorre fora da transacao.
Conta ativa e permissao atual sao revalidadas ao retirar o trabalho da fila.

Pendentes podem continuar apos reinicio porque a foto esta no banco. Uma operacao
ja PROCESSING nao e reenviada automaticamente: apos seu prazo de processamento
(timeout de conexao + resposta + 30 segundos), passa a UNKNOWN na proxima rodada
do worker. Uma resposta de sucesso tardia do worker original ainda pode confirmar
COMPLETED. Isso nao e uma garantia de execucao exatamente uma vez no Python.

## Configuracao

- FACE_SERVICE_URL: endereco do Python na IDE; padrao http://localhost:8000.
- FACE_SERVICE_DOCKER_URL: endereco usado pelo Compose; padrao http://host.docker.internal:8000.
- FACE_ENTERPRISE_ID: contexto enviado ao Python; padrao portfolio.
- FACE_PROCESSING_TIMEOUT: espera Java/Python; padrao 10m, ajustavel conforme medicao.
- FACE_PENDING_LIMIT: quantidade maxima de pendentes; padrao 20.

O worker envia selfie, external_user_id (UUID da conta como texto), name e
id_enterprise ao POST /api/save. O Python e seus modelos/Milvus continuam sendo
iniciados separadamente. Seu endpoint atual nao valida o JWT Java e deve ficar
restrito ao ambiente interno/local. O Python nao foi alterado nesta entrega.

## Frontend e polling

O navegador usa o BFF Next.js com cookie Auth.js; o JWT Java continua somente no
servidor. O BFF agora aceita 202 e expoe a consulta de operacoes. Ao abrir a secao,
o frontend consulta latest; isso recupera o andamento apos F5 sem salvar imagens
ou tokens no storage.

TanStack Query acompanha apenas PENDING/PROCESSING: intervalos-base de 5, 10 e
15 segundos conforme a idade da operacao, com variacao aleatoria de 10%. Consultas
sao deduplicadas pela query da conta; nao ha consultas sobrepostas do timer. O
polling pausa com a aba oculta, para nos estados finais e em 401/403, e limita o
acompanhamento automatico a 15 minutos. A consulta manual continua disponivel.
Falha de rede ao consultar nao significa falha da operacao. Recarregar a tela pode
consultar novamente, mas nao reinicia automaticamente uma janela ja expirada.
O limite de acompanhamento nao cancela o processamento no servidor.

## Validacao e limites

Os testes Java usam PostgreSQL real/Testcontainers e servidor HTTP de teste no
lugar do Python. Incluem fila limitada, isolamento por conta, consultas durante
processamento, limpeza da foto, expiracao de trabalho interrompido, falhas,
permissao atual, idempotencia e admissao concorrente.
O frontend possui testes da politica de polling, alem de TypeScript/lint/build.
Isso nao comprova inferencia real, persistencia no Milvus nem validacao visual.
Comparacao facial e prova de vida permanecem fora desta entrega.
