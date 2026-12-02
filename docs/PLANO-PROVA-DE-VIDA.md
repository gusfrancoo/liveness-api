# Plano incremental de reconhecimento facial e prova de vida

Data: 02/12/2026.
Estado: planejamento; nenhuma etapa de implementacao autorizada por este documento.

Atualizacao de escopo em 02/12/2026: o usuario solicitou primeiro a API Java de
orquestracao do cadastro por foto. Essa entrega antecipa somente a parte backend
da etapa 3, sem declarar concluidas as etapas 1 e 2, o frontend ou a prova de vida.
Contrato e limites em [API-COLETA-FACIAL.md](./API-COLETA-FACIAL.md).

Incremento posterior: o cadastro simples usa operacao persistida, worker Java e
polling no frontend. Isso resolve o acompanhamento da espera; nao implementa
comparacao, deteccao de fraude ou prova de vida.

## Objetivo

Permitir cadastrar o rosto pelo perfil com foto simples ou com prova de vida,
comparar uma captura com o cadastro da propria conta e, posteriormente, oferecer
verificacao com prova de vida no login. Desenvolver uma etapa por vez, explicando
o fluxo e os arquivos, demonstrando o resultado e aguardando a revisao do usuario.
Nao fazer commits sem autorizacao.

## Ponto de partida confirmado por leitura dos fontes

- Python: POST /api/save recebe foto e metadados, processa a face, gera variacoes
  e embeddings MagFace normalizados e salva no Milvus.
- O repositorio Milvus implementa insercao; nao ha rota operacional de comparacao.
  DTOs de busca e face_match_threshold=0.35 nao constituem essa implementacao.
- A metrica configurada e IP. Para vetores normalizados, o produto interno
  corresponde a similaridade de cosseno: maior score indica maior similaridade.
- Java: login, JWT e usuario autenticado existentes; sem integracao facial.
- Frontend portifolio-dev: secao Coleta facial no perfil ainda indisponivel.
- Esta leitura nao validou pesos, inferencia, conteudo do Milvus ou captura real.

## Fluxos pretendidos

Cadastro simples: perfil autenticado -> foto -> processamento existente -> vetores.

Cadastro com prova de vida: perfil autenticado -> sessao e desafio -> captura ->
validacao no servidor -> frame frontal aprovado da mesma sequencia ->
processamento existente -> vetores.

Verificacao simples: foto -> embedding -> comparacao apenas com os vetores da
conta informada pelo Java -> resultado. Nao cadastra ou atualiza a referencia.

Verificacao com prova de vida: sessao -> captura -> prova de vida aprovada ->
frame da mesma sequencia -> comparacao com a conta -> resultado combinado.

## Responsabilidades

- Frontend: camera, instrucoes, captura e exibicao dos resultados. Nao decide
  aprovacao nem fornece uma identidade confiavel apenas por campos do formulario.
- Java: usuario, autorizacao, sessao, expiracao, uso unico e orquestracao do Python.
- Python: deteccao, qualidade, embeddings, comparacao e analise de prova de vida.
- PostgreSQL: estado de sessao e vinculo com a conta, se necessario ao contrato.
- Milvus: vetores e metadados existentes; sem trocar modelo ou colecao por principio.

## Etapa 1 - Reproduzir e entender o cadastro atual

Construir: roteiro reproduzivel para subir Python/Milvus, enviar uma foto e
conferir os registros salvos. Inspecionar configuracao e dependencias existentes.
Explicar: foto -> deteccao -> alinhamento -> variacoes -> embeddings -> Milvus.
Validar: resposta de cadastro, dimensao/normalizacao dos vetores e identificadores.
Nao apagar dados ou recriar colecoes. Confirmar como representar a conta Java
em external_user_id e qual valor de id_enterprise cabe ao portfolio.

## Etapa 2 - Implementar comparacao simples no Python

Construir: operacao de verificacao 1:1, filtrada por conta e contexto de empresa;
extrair o embedding da tentativa sem cadastrar as variacoes como novas referencias.
Definir como agregar scores dos multiplos vetores existentes de uma pessoa.
Explicar: similaridade, limiar, falso aceite, falsa rejeicao e diferenca para busca 1:N.
Validar: mesma pessoa em fotos diferentes, outra pessoa, ausencia de cadastro,
nenhuma face e multiplas faces. Usar amostras separadas para ajuste e avaliacao.
Nao assumir que o limiar 0.35 existente esta calibrado. Retornar score, decisao
e motivo de forma consistente; definir nomes e contrato antes de implementar.

## Etapa 3 - Integrar foto simples ao perfil via Java

Construir: cadastro e verificacao facial simples na conta autenticada, com Java
chamando Python. Usar a secao Coleta facial e componentes existentes no frontend.
Explicar: multipart, contratos HTTP e responsabilidade de cada servico.
Validar: cadastro e comparacao pelo perfil; bloquear operacao sobre outra conta.
Configurar autenticacao entre servicos e limitar acesso direto ao Python.
Definir sem ambiguidades primeiro cadastro, tentativa repetida e substituicao:
nao acumular novos cadastros silenciosamente nem apagar referencias antigas
antes de confirmar sucesso. Tratar timeout/repeticao entre Java e Python.
O login atual permanece funcionando sem requisito facial.

## Etapa 4 - Validar a abordagem de prova de vida no Python

Construir: experimento isolado com sequencias capturadas para escolher o mecanismo.
Comparar desafios ativos e eventual modelo PAD; verificar licenca, pesos,
dependencias, custo em CPU e funcionamento com cameras de uso comum.
Explicar: reconhecer identidade e detectar apresentacao de foto/tela sao problemas
diferentes. Movimentos de cabeca, sozinhos, nao garantem resistencia a fraude.
Validar: pessoa real, foto impressa, tela com foto, video reproduzido, pouca luz,
oclusao e multiplos rostos. Registrar resultados e ataques nao cobertos.
Saida: decisao tecnica documentada antes da integracao; nao anunciar robustez
que o experimento nao demonstrou. Se insuficiente, revisar abordagem nesta etapa.

## Etapa 5 - Criar sessao e captura de prova de vida

Construir: Java emite sessao vinculada a conta e finalidade (cadastro/verificacao),
com desafio imprevisivel quando a abordagem exigir, prazo e consumo unico.
Frontend grava a captura; Python valida a sequencia no servidor, continuidade da
mesma face, qualidade e desafios, e seleciona um frame frontal aprovado.
Explicar: estado de sessao e por que nao confiar em um aprovado=true do navegador.
Validar: sessao expirada, reutilizada, de outra conta, video cortado e troca de rosto.
O frame para cadastrar/comparar deve vir da sequencia analisada; nao aceitar uma
foto independente para substituir o rosto depois da aprovacao da prova.
Definir limites de tamanho/duracao, formatos, cancelamento e descarte das capturas.

## Etapa 6 - Oferecer cadastro com prova de vida no perfil

Construir: opcoes Foto simples e Com prova de vida na secao Coleta facial.
A captura do frame e automatica e informada ao usuario. Somente apos aprovar a
sessao, reutilizar o processamento de cadastro para salvar o frame selecionado.
Explicar: reaproveitamos o salvamento, acrescentando a validacao antes dele.
Validar: sessao reprovada nao salva vetores; aprovada salva para a conta correta;
reenvio nao duplica cadastro. Substituicao exige acao explicita e autenticacao recente.
Registrar origem/data do cadastro quando necessario, sem marcar cadastros antigos
como aprovados por prova de vida. Presenca real nao comprova identidade civil.

## Etapa 7 - Verificar identidade com prova de vida pelo perfil

Construir: acao para testar presenca e comparar o frame aprovado com o cadastro,
reutilizando a comparacao da etapa 2. Nunca atualizar o cadastro durante verificacao.
Explicar: resultado de presenca e resultado de identidade separados.
Validar: pessoa real correta, pessoa real diferente, fraude com face correspondente
e usuario sem cadastro. So aprovar o resultado combinado quando ambos passarem.
Essa entrega permite experimentar o fluxo completo sem alterar ainda o login.

## Etapa 8 - Integrar ao login, apos decisao especifica

Construir: opcao de login com verificacao facial. Credenciais validas criam apenas
uma tentativa restrita; acesso completo/JWT final so apos presenca e identidade
aprovadas. Nao reutilizar o token completo atual como se a segunda etapa fosse
obrigatoria. Definir fluxo para conta sem face, recuperacao e tentativas limitadas.
Explicar: estados de autenticacao e diferenca entre tela intermediaria e bloqueio
real imposto pelo backend.
Validar: nenhuma rota protegida acessivel antes da conclusao; expiracao e repeticao
da tentativa; falha biometrica nao libera token completo. Manter login comum como
fluxo separado enquanto a prova de vida for opcional; nao prometer obrigatoriedade
se houver caminho alternativo com os mesmos privilegios.

## Como acompanhar cada entrega

1. Antes de codificar: explicar o objetivo, entrada, saida e arquivos envolvidos.
2. Implementar somente a etapa atual, seguindo os padroes do repositorio afetado.
3. Executar um exemplo real e as verificacoes adequadas, incluindo casos negativos.
4. Mudancas Java: mvnw.cmd verify com JDK 21 e Docker/Testcontainers.
5. Mostrar resultado, limites e atualizar PROGRESSO.md; nao tratar leitura como teste.
6. Parar para revisao e duvidas; iniciar a proxima etapa apenas quando solicitado.

Nao incluir nesta sequencia reconhecimento 1:N, troca de modelo de embedding,
treinamento proprio, integracao de documentos ou login facial sem senha.
