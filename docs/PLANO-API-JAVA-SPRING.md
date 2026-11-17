# API principal — Java, Spring e padrões de implementação

Data: 17/11/2026.
Estado: fundação Java/Spring e RBAC/login implementados em 17/11/2026; frontend e integração facial pendentes. Evidências e limites em [PROGRESSO.md](./PROGRESSO.md).

Revisão de RBAC: usuários, perfis e permissões serão relacionais, com cinco tabelas e somente o perfil ADMIN cadastrado inicialmente. Esta decisão substitui o enum de perfil diretamente no usuário. Modelo em [MODELO-RELACIONAL-RBAC.md](./MODELO-RELACIONAL-RBAC.md).

## 1. Objetivo e escopo

Criar uma API principal independente do frontend, com uma base reutilizável e apresentável em outros projetos. Priorizar entrega incremental, contratos explícitos, segurança e organização por domínio.

Projeto criado: `C:\Users\gfrancop\Dev\portifolio-dev-api`, em repositório próprio, com implementação e commits autorizados pelo usuário em 17/11/2026. Etapas futuras não são automaticamente autorizadas por este planejamento.

Escopo inicial: configuração da aplicação, persistência de usuários administradores, login por email/senha, JWT, RBAC com apenas ADMIN, tratamento central de exceções e integração do frontend com essa autenticação.

A API Python permanece sem alterações nesta etapa. Não implementar chamadas, endpoints faciais, download de modelos, migrations ou mudanças no Milvus. O planejamento de integração não prova que a verificação facial já exista.

## 2. Stack definida

| Área | Escolha | Convenção |
| --- | --- | --- |
| Linguagem | Java 21 LTS | Fixar toolchain, imagem de execução e CI na mesma versão. |
| Framework | Spring Boot 4.1.x estável | Fixar patch estável ao criar o projeto; usar gerenciamento de dependências do Boot. |
| Build | Maven com Maven Wrapper | Comandos reproduzíveis, inclusive `mvnw.cmd` no Windows. |
| HTTP | Spring MVC | Controllers REST; não adicionar WebFlux em paralelo sem necessidade concreta. |
| Segurança | Spring Security, OAuth2 Resource Server e JOSE | Validar JWT com suporte nativo; emissão local por JwtEncoder/NimbusJwtEncoder. |
| Persistência | PostgreSQL, Spring Data JPA e Hibernate | JpaRepository por entidade, transações nos services. |
| Schema | Flyway | Migrations versionadas; Hibernate em validate, sem ddl-auto=update. |
| Validação | Jakarta Bean Validation | Constraints nos requests e `@Valid` na fronteira HTTP. |
| Boilerplate | Lombok | Getter, Setter, NoArgsConstructor e Slf4j conforme responsabilidade. |
| Mapeamento | MapStruct | Mappers tipados gerados em compilação e registrados como beans Spring. |
| Documentação | springdoc-openapi 3.x compatível com Boot 4.1 | Swagger com contratos de sucesso, validação, 401 e 403. |
| Operação | Actuator, SLF4J/Logback e Docker Compose | Health mínimo, logs com identificador de requisição, banco local. |
| Testes | JUnit, Mockito, Spring Security Test e Testcontainers | Segurança real, persistência PostgreSQL e migrations reproduzíveis. |

Não fixar versões independentes para bibliotecas gerenciadas pelo BOM do Boot sem motivo documentado. Validar compatibilidade de springdoc, Lombok e MapStruct na criação; configurar annotation processors e lombok-mapstruct-binding quando requerido pela combinação escolhida.

## 3. Arquitetura e fronteiras

```text
Next.js -> API Java/Spring -> PostgreSQL
                    |
                    +--> API Python -> Milvus [integração futura]

Face Privacy -> SCRFD e canvas no navegador [fluxo local existente]
```

A API Java concentra identidade, autorização e regras da aplicação. O serviço Python mantém o domínio biométrico e seu armazenamento. A integração futura será por HTTP interno com contrato versionado; somente o Python acessará o Milvus e somente o Java acessará as tabelas da aplicação.

Cada serviço terá configuração e implantação independentes. Inicialmente, auth e users são módulos da API Java. Essa fronteira permite uma arquitetura de serviços sem separar cada controller em um deploy. Gateway dedicado, discovery, broker, Kubernetes e separação de auth em outro serviço ficam para necessidades futuras demonstradas.

Perfis, permissões e seus vínculos ficam em um módulo interno `access-control`, dentro da mesma API e do mesmo banco. Esse módulo não será outro microserviço.

Estrutura inicial, criada conforme cada incremento precisar:

```text
src/main/java/<pacote-base>/
  config/                       # configurações e beans compartilhados
  security/                     # filter chain, JWT e handlers 401/403
  common/exception/             # exceções e handler global
  common/response/              # erros e paginação compartilhados
  modules/auth/
    controller/ service/ dto/request/ dto/response/
  modules/users/
    controller/ service/ repository/ entity/
    dto/request/ dto/response/ mapper/
  modules/access-control/       # perfis, permissões e resolução de authorities
src/main/resources/
  application.yml
  db/migration/
```

Controller adapta HTTP e delega. Service aplica casos de uso, autorização de negócio e transações. Repository persiste. Mapper converte dados. Não criar interface de service, base controller ou repository genérico sem uma implementação alternativa ou necessidade real.

## 4. Requests, responses e Lombok

- Requests e responses sempre em arquivos e pacotes separados, por domínio e operação: `LoginRequest`, `LoginResponse`, `UserResponse`, por exemplo.
- Não usar entidade JPA como entrada ou saída HTTP; não reutilizar request como response.
- Classes DTO com Lombok `@Getter`, `@Setter` e construtores necessários à serialização. `@Builder` somente quando simplificar montagem real; não adotar todas as anotações automaticamente.
- Entidades com `@Getter`, setters controlados e construtor sem argumentos protegido para JPA. Evitar `@Data` em entidades, que também gera equals/hashCode/toString envolvendo campos e relações.
- Responses nunca declaram senha ou hash. Evitar logs automáticos de DTOs com credenciais.
- MapStruct com `componentModel = "spring"` e política explícita para campos não mapeados. Campos de autorização, hash, identificadores e auditoria não são preenchidos automaticamente a partir de requests.
- O service aplica BCrypt antes de persistir a senha; mapper não decide regras de negócio.

## 5. Injeção de dependências

Dependências obrigatórias em campos `private final`, recebidas em um único construtor explícito com um único `@Autowired`. Não usar injeção em campos ou setters. O Spring cria e fornece os beans; o construtor não instancia services ou repositories com `new`.

```java
@Service
public class UserService {
    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Autowired
    public UserService(UserRepository userRepository, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }
}
```

Com um único construtor, Spring permite omitir @Autowired. Mantemos a anotação explícita neste projeto para seguir a convenção solicitada. Não combinar esse construtor com @RequiredArgsConstructor na mesma classe. Lombok continua reduzindo boilerplate nos DTOs e entidades.

## 6. Wrapper de erros e exceções

`GlobalExceptionHandler` com `@RestControllerAdvice` e handlers específicos. `ApiErrorResponse` compartilhado com `timestamp`, `status`, `code`, `message`, `path`, `traceId` e `errors` por campo quando houver validação.

Exceções de negócio com código estável e mensagem segura; preservar causa para diagnóstico. Criar apenas as necessárias: recurso não encontrado, conflito e regra de negócio. Não espalhar try/catch genérico nos controllers e não transformar toda falha em HTTP 500.

| Caso | HTTP |
| --- | --- |
| Request inválido | 400 |
| Credenciais inválidas, JWT inválido/expirado ou usuário desativado | 401 |
| Identidade válida sem papel autorizado | 403 |
| Recurso inexistente | 404 |
| Email duplicado ou conflito de estado | 409 |
| Falha inesperada | 500, com mensagem genérica |

`AuthenticationEntryPoint` e `AccessDeniedHandler` produzem o mesmo wrapper para erros na filter chain: o advice sozinho não cobre todas as falhas do Spring Security. Login usa mensagem genérica para credenciais inválidas.

Sucesso retorna DTO específico e status HTTP correspondente. Paginação, quando introduzida, usa `PageResponse<T>` próprio; não serializar Page/entidades como contrato público e não retornar HTTP 200 para representar falhas.

## 7. Spring Security, JWT e RBAC inicial

- SecurityFilterChain stateless e regras deny-by-default. Público: login e health mínimo; Swagger liberado apenas em perfil local ou protegido.
- Único perfil inicial: registro `roles.code = ADMIN`, convertido para `ROLE_ADMIN`. Perfil é dado relacional, não enum fechado no usuário. Usar `hasRole("ADMIN")` para operações exclusivas desse perfil e `hasAuthority` para permissões funcionais.
- Modelo mínimo: `users`, `roles`, `permissions`, `user_roles` e `role_permissions`, conforme o modelo relacional anexo. Usuário com UUID, nome, email normalizado e único, passwordHash, active, createdAt e updatedAt. Perfis e permissões são associados por tabelas de vínculo.
- Criar o administrador inicial por bootstrap explícito e idempotente, com credenciais fornecidas externamente; sem senha padrão, cadastro público ou credenciais em migrations/Git.
- Autenticar email/senha com AuthenticationManager e PasswordEncoder BCrypt. Nunca comparar hashes manualmente.
- Emitir JWT de acesso com assinatura RSA, validade inicial de 15 minutos configurável e claims `sub`, `iss`, `aud`, `iat` e `exp`. Chaves externas ao Git; fixar algoritmo aceito e validar assinatura, validade, issuer e audience.
- Usar JwtDecoder e validação nativa do Resource Server; não escrever um filtro artesanal para interpretar JWT nem adicionar uma segunda biblioteca JWT por redundância.
- Na autenticação das chamadas, carregar o usuário por `sub`, confirmar active e construir authorities a partir dos perfis e permissões atuais no banco. Usar consulta/projeção dedicada, sem N+1 ou dependência de lazy loading fora da transação. Assim desativação e remoção de vínculos valem na próxima chamada, sem esperar o token expirar. Não confiar em perfis/permissões enviados pelo cliente ou em claims antigos.
- Sem refresh token, SSO, Authorization Server separado ou login facial nesta etapa. Expiração exige novo login. Logout do cliente descarta o token; revogação individual antes da expiração não está incluída.
- Frontend envia Authorization Bearer via Axios. Neste incremento, token apenas em memória, sem persistir em localStorage: recarregar exige login. Cookies/autenticação por BFF exigem decisão posterior sobre CSRF.
- CORS por origens configuradas. Desabilitar CSRF somente para a estratégia stateless com Bearer explícito, sem cookies de autenticação. Limitar tentativas de login antes de expor o serviço publicamente.

Contratos iniciais a implementar: `POST /api/v1/auth/login` e `GET /api/v1/users/me`. O primeiro autentica e retorna tokenType, accessToken e expiresIn; o segundo exige `account:read` e retorna apenas os dados públicos da conta autenticada. O bootstrap associa ADMIN ao usuário inicial e account:read ao ADMIN. CRUD de usuários, perfis e permissões entra quando houver tela/caso de uso autorizado; o schema sozinho não inclui essas telas ou endpoints.

## 8. Entrega incremental e pronto quando

1. Fundação: criar projeto independente, Maven Wrapper, perfis, PostgreSQL/Compose, Flyway, validação, handler global, logs e OpenAPI. Pronto quando iniciar em banco vazio com migrations e health funcional.
2. Usuários e controle de acesso: cinco tabelas RBAC com migrations e constraints, bootstrap ADMIN/account:read, BCrypt, JWT, handlers 401/403 e endpoints de login/me. Pronto quando os testes comprovarem login, rejeição de credenciais inválidas, ausência/expiração/assinatura inválida do JWT, bloqueio de usuário inativo e aplicação das permissões atuais no banco.
3. Frontend: Axios central, TanStack Query para perfil remoto, tela de login e navegação protegida. Pronto quando o fluxo real de login/me/expiração funcionar contra o Spring; proteger a UI não substitui autorização no backend.
4. Preparação de integração: documentar contratos e responsabilidades Java/Python somente após a fundação. Chamadas e alterações Python permanecem fora do escopo atual.

Incluir testes de permissão ausente e vínculo removido com JWT ainda válido, comprovando 403. Não criar outro perfil de produção apenas para testes. Testar validações, constraints dos vínculos e ausência de passwordHash nas respostas. Executar build e testes com Maven Wrapper; migrations e consultas em PostgreSQL real via Testcontainers. Testes não exigem que o Python esteja disponível.

Registrar execução e limites de cada incremento; não considerar este planejamento evidência de compilação ou integração. Commits e início de implementação dependem de solicitação específica.

## 9. Referências e relação com os projetos existentes

Referências locais inspecionadas: Delegação em Quarkus (dto/request, dto/response e ApplicationServiceExceptionMapper); Vision/Wi-Fi em Spring (GlobalExceptionHandler); EnterpriseService do Wi-Fi (dependências final em um construtor com @Autowired). Adaptar responsabilidades, sem copiar integrações, nomes institucionais, segredos ou regras de negócio.

O plano antigo `Downloads/PLANO-ACAO-BACKEND-CRM.md`, baseado em NestJS/Prisma, permanece como referência histórica. Para esta iniciativa, a stack e o escopo deste documento o substituem. O desenho relacional de RBAC foi retomado e detalhado no anexo; módulos de CRM continuam fora do escopo.

- [Spring Boot — requisitos e compatibilidade](https://docs.spring.io/spring-boot/system-requirements.html)
- [Spring Framework — injeção por construtor](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html)
- [Spring Security — JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)
- [Spring Framework — tratamento de exceções](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html)
- [Lombok — construtores](https://projectlombok.org/features/constructor)
- [MapStruct — guia oficial](https://mapstruct.org/documentation/stable/reference/html/)
- [springdoc — compatibilidade com Spring Boot](https://springdoc.org/)
