# API de coleta facial por foto

Fluxo: frontend -> API Java autenticada -> Python POST /api/save -> Milvus.
O Java aplica o escopo da conta e normaliza os erros; o processamento e
armazenamento vetorial continuam no Python.

## Contrato do frontend

POST /api/v1/users/me/face

- Authorization: Bearer <accessToken>.
- Content-Type: multipart/form-data, com boundary gerado pelo navegador.
- Campo obrigatorio: selfie, arquivo JPEG ou PNG, nao vazio, ate 5 MB.
- Permissao: faces:register, concedida explicitamente ao ADMIN pela migration V3.
- Sucesso: HTTP 201, corpo {"identifier":"identificador-retornado-pelo-python"}.

```typescript
const form = new FormData();
form.append("selfie", photoBlob, "selfie.jpg");
const response = await fetch(`${apiBaseUrl}/api/v1/users/me/face`, {
  method: "POST",
  headers: { Authorization: `Bearer ${accessToken}` },
  body: form,
});
```

Nao definir manualmente o Content-Type no fetch: o navegador inclui o boundary.
O exemplo e o contrato para integracao; o frontend nao foi alterado nesta entrega.
O frontend atual ja possui sendFacePhoto com multipart selfie, JPEG e Bearer,
compativel com esta rota. Para habilitar o envio, a secao do perfil precisa usar
<FaceEnrollment endpoint="/api/v1/users/me/face" /> em vez de omitir endpoint.
O Java valida tamanho e MIME declarado; decodificacao, deteccao e validade facial
continuam a cargo do processamento Python.

## Chamada ao Python

O Java envia multipart para POST /api/save com:

| Campo | Origem |
| --- | --- |
| selfie | Bytes recebidos, com nome tecnico selfie.jpg ou selfie.png |
| external_user_id | UUID da conta autenticada, carregada do banco |
| name | Nome atual da conta autenticada |
| id_enterprise | FACE_ENTERPRISE_ID configurado no servidor |

Campos de identidade enviados pelo frontend nao sao usados. O portfolio ainda
nao possui dominio de empresas; portfolio e o contexto padrao configuravel,
sem criar tabela/tenant ficticio. Para reencontrar cadastros anteriores, alinhar
esse contexto e os identificadores com os dados ja existentes no Milvus.

O Java nao salva a imagem, embeddings ou um novo registro de face no PostgreSQL.
O identificador retornado e o gerado pelo Python para o cadastro no Milvus.
O Python atual cria um cadastro em cada chamada; nao ha substituicao automatica
nem garantia de idempotencia. Nao reenviar automaticamente apos falha ou timeout:
o salvamento pode ter acontecido antes da falha na resposta.

## Configuracao

Na IDE/Maven, o Java usa FACE_SERVICE_URL, padrao http://localhost:8000.
FACE_ENTERPRISE_ID tem padrao portfolio. Os exemplos estao em .env.example.
O servico Python deve ser iniciado separadamente com seus modelos e Milvus.
Confirmar a porta em que o Uvicorn foi iniciado e ajustar FACE_SERVICE_URL se preciso.

Com Java no Docker Desktop, compose.yaml usa FACE_SERVICE_DOCKER_URL, padrao
http://host.docker.internal:8000, para alcancar o Python executado no Windows.
Se o Python estiver em outra rede/host, configurar o endereco correspondente.
Timeout de conexao: 5 segundos; resposta: 60 segundos, em app.faces.

O token JWT do usuario nao e repassado ao Python. O POST /api/save atual nao
aplica o helper de Basic Auth existente: esta entrega preserva essa API e nao
afirma que o Python ficou protegido pelo JWT do Java. Manter esse servico restrito
ao ambiente interno/local; autenticacao entre servicos fica para uma entrega propria.

## Erros

Todos usam ApiErrorResponse, incluindo code, message, path e traceId.

| HTTP | Situacao / code |
| --- | --- |
| 400 | Parte ausente (INVALID_REQUEST) ou foto vazia/ilegivel no upload (INVALID_FACE_PHOTO) |
| 401 | Token ausente/invalido ou conta inativa |
| 403 | Sem faces:register; ADMIN nao possui bypass |
| 413 | Foto acima de 5 MB ou requisicao multipart acima de 6 MB (UPLOAD_TOO_LARGE) |
| 415 | MIME da foto diferente de JPEG/PNG ou requisicao com tipo incorreto |
| 422 | Python rejeitou o processamento com 400/422 (FACE_REJECTED) |
| 502 | Falha HTTP ou resposta inesperada do Python (FACE_SERVICE_ERROR) |
| 503 | Falha de conexao com Python (FACE_SERVICE_UNAVAILABLE) |
| 504 | Timeout no Python (FACE_SERVICE_TIMEOUT) |

Mensagens internas, caminhos e corpos de erro do Python nao sao expostos.
Nao ha retry automatico do POST nem log de imagem ou credenciais.

## Organizacao para estudo

1. FaceController.save adapta o multipart HTTP e delega ao service.
2. FaceEnrollmentService.save aplica permissao, valida o upload e usa a conta autenticada.
3. FaceProcessingClient.send coordena a chamada. createMultipart monta os campos;
   createPhotoPart prepara arquivo e headers; sendSaveRequest executa o HTTP;
   validateResponse verifica o retorno; httpFailure e connectionFailure traduzem erros.
4. FaceMapper converte o retorno Python para FaceEnrollmentResponse usando MapStruct.
5. GlobalExceptionHandler usa o mesmo ApiErrorResponse das demais rotas.
6. V3 adiciona a permissao relacional e a associa explicitamente ao ADMIN.

AccountPrincipal nao e um campo enviado pelo frontend. O frontend envia o Bearer
token e a selfie. O Spring valida o JWT, extrai seu subject e, por meio de
CurrentAccountJwtConverter/AccountDetailsService, carrega a conta e as permissoes
atuais no banco. @AuthenticationPrincipal injeta esse objeto no controller.

Nao implementa comparacao, sessao de prova de vida, substituicao de cadastro ou
mudancas no login. A verificacao Java usa PostgreSQL Testcontainers e um servidor
HTTP de teste para o Python; isso nao comprova inferencia nem persistencia no
Milvus real. Esses testes operacionais exigem o Python e seus modelos rodando.
