# Modelo relacional mínimo — usuários, perfis e permissões

Data: 17/11/2026.
Estado: schema e mapeamentos implementados em 17/11/2026; migrations e integridade validadas em PostgreSQL via Testcontainers. Gestão administrativa por telas/CRUD permanece futura. Evidências em [PROGRESSO.md](./PROGRESSO.md).
Complementa [PLANO-API-JAVA-SPRING.md](./PLANO-API-JAVA-SPRING.md).

## 1. Decisão

Adotar RBAC persistido em PostgreSQL, com cinco tabelas. Perfil representa um conjunto de permissões; usuário recebe um ou mais perfis. Inicialmente, existe apenas ADMIN. O modelo permite cadastrar outros perfis depois sem adicionar colunas ou recompilar um enum de papéis.

As permissões são capacidades que o backend conhece e aplica. Alterar vínculos entre um perfil e permissões existentes não exige deploy. Criar uma funcionalidade ou um novo código de permissão continua exigindo implementação e política de autorização no backend; uma linha no banco não protege automaticamente uma rota.

## 2. Tabelas e campos

Nomes físicos em inglês, snake_case. IDs UUID gerados pela aplicação; datas timestamptz. Campos obrigatórios salvo os explicitamente opcionais.

| Tabela | Campos |
| --- | --- |
| `users` | `id` UUID PK; `name` varchar(150); `email` varchar(254) único; `password_hash` varchar(255); `active` boolean default true; `created_at`, `updated_at`. |
| `roles` | `id` UUID PK; `code` varchar(80) único e estável; `name` varchar(120); `description` text opcional; `created_at`, `updated_at`. |
| `permissions` | `id` UUID PK; `code` varchar(120) único e estável; `name` varchar(150); `description` text opcional; `created_at`, `updated_at`. |
| `user_roles` | `user_id` FK para users; `role_id` FK para roles; PK composta `(user_id, role_id)`. |
| `role_permissions` | `role_id` FK para roles; `permission_id` FK para permissions; PK composta `(role_id, permission_id)`. |

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : recebe
    ROLES ||--o{ USER_ROLES : atribuido
    ROLES ||--o{ ROLE_PERMISSIONS : concede
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : compoe
```

Não existe coluna `users.role` nem permissão diretamente no usuário. As associações são muitos-para-muitos; a permissão efetiva é a união das permissões dos perfis vinculados. Não há precedência, deny explícito ou herança entre perfis nesta versão.

### Integridade

- Normalizar email com trim/lowercase e persistir nesse formato; CHECK para exigir formato normalizado e UNIQUE para impedir duplicidade, inclusive em acessos fora do service. Demais validações de email ficam no request.
- Codes de perfis em maiúsculas (`ADMIN`) e permissões em minúsculas (`account:read`), sem espaços. Validar formato e comprimento; códigos não são rótulos traduzidos e não devem ser renomeados casualmente.
- PKs compostas impedem vínculos duplicados e FKs impedem referências inexistentes. Criar índices em `user_roles(role_id)` e `role_permissions(permission_id)` para o lado inverso não coberto pelo prefixo das PKs.
- Exclusão de perfil ou permissão referenciado: RESTRICT. Usuários são desativados nesta versão; excluir fisicamente não faz parte do fluxo inicial. Não usar cascade de remoção JPA de usuário para perfil, nem de perfil para permissão.
- Vínculos são criados/removidos explicitamente em transação. Banco sem regra cross-row para garantir administrador restante: quando a gestão for implementada, impedir retirar o último administrador ativo com transação e controle de concorrência apropriado.
- Datas são mantidas pela aplicação/JPA de forma consistente. Não adicionar soft delete em todas as tabelas ou auditoria histórica completa antecipadamente.

## 3. Permissões por módulo e funcionalidade

Padrão: `<recurso>:<ação>`. O recurso identifica a funcionalidade protegida, não obrigatoriamente uma tabela ou a tela de menu.

| Código | Significado | Momento |
| --- | --- | --- |
| `account:read` | Consultar a própria conta autenticada em `/users/me`. | Inicial. |
| `users:read` | Listar/consultar usuários administrativamente. | Quando esse caso de uso for implementado. |
| `users:create` | Criar usuário e tratar suas credenciais iniciais. | Futuro. |
| `users:update` | Atualizar dados permitidos de usuário. | Futuro. |
| `users:deactivate` | Desativar usuário. | Futuro. |
| `roles:read` / `roles:manage` | Consultar/administrar perfis e seus vínculos. | Futuro. |
| `users:assign-roles` | Alterar perfis de usuários; separada de edição dos dados básicos. | Futuro. |
| `faces:register` | Cadastrar a própria face via `/api/v1/users/me/face`. | Migration V3; atribuída explicitamente ao ADMIN. |
| `faces:verify` | Verificar a identidade facial. | Futuro; não cadastrada no seed. |

Não criar tabela de módulos, funcionalidades ou menus agora. O code permite agrupar permissões por recurso na interface quando essa tela existir. Se surgir necessidade real de hierarquia e metadados de módulos, adicionar por migration posteriormente.

Não cadastrar permissões futuras como se suas funcionalidades estivessem prontas. A cada entrega, migration adiciona o código necessário e o vínculo explícito com ADMIN. Catálogo de permissões inicialmente é mantido pelo código/migrations, não por edição livre de strings em uma tela.

## 4. Bootstrap e política do ADMIN

Migration inicial cria schema e as constraints. Seed versionado cadastra ADMIN (`name = Administrador`), account:read e o vínculo entre eles. Bootstrap de usuário recebe credenciais externamente, aplica BCrypt e associa o perfil ADMIN.

Não usar UUID fixo de usuário como credencial nem senha em migration. Execução repetida não duplica vínculos, não redefine senha e não promove uma conta preexistente silenciosamente; colisão inesperada deve falhar com diagnóstico sem credenciais.

ADMIN tem todas as permissões explicitamente associadas. Não implementar bypass universal `ADMIN || permissão` e não tratar `*` como autorização automática. Uma permissão nova será concedida ao ADMIN pela entrega correspondente, de forma revisável.

No futuro, somente operação com permissão específica de gestão poderá alterar perfis e vínculos. Requests comuns de atualização de usuário não poderão mudar role, permissões, active ou hash por mapeamento automático; operações sensíveis terão contratos próprios.

## 5. Spring Security e JWT

1. Login valida email/senha e active; emite JWT com sub, iss, aud, iat e exp, conforme o plano da API.
2. Cada chamada valida o JWT e carrega usuário, perfis e permissões atuais do banco. JWT não é a fonte de verdade dos vínculos.
3. Authorities incluem `ROLE_ADMIN` e `account:read`, sem duplicação. Projetar os dados em consulta dedicada ou número fixo de consultas, sem N+1 e sem serializar entidades lazy.
4. Operações funcionais usam `@PreAuthorize("hasAuthority('account:read')")`, por exemplo no caso de uso de consulta da própria conta. Ativar `@EnableMethodSecurity`.
5. Operação exclusiva de perfil pode usar `hasRole('ADMIN')`; checagem de papel não substitui a permissão funcional onde ela foi definida.
6. Identidade inválida/inativa retorna 401; identidade válida sem permissão retorna 403, no wrapper já definido.

Remover um vínculo deve surtir efeito na próxima requisição autenticada, inclusive usando o mesmo token. Não haverá cache de autorização inicialmente. Isso adiciona consultas ao banco em troca de atualização imediata das permissões; otimizar posteriormente com medição e política explícita de invalidação.

`/users/me` devolve dados públicos do próprio usuário, códigos dos perfis e lista de permissões efetivas. O frontend poderá ajustar menus e ações com esses códigos; autorização continua obrigatória na API. Não devolver hashes, entidades JPA ou credenciais.

Permissão de consultar a própria conta não permite consultar qualquer outro usuário. Nas funcionalidades futuras, a checagem da capacidade deve ser acompanhada pelo escopo de acesso ao registro quando existir essa regra.

## 6. Escopo para a primeira implementação

Implementar as cinco tabelas, mapeamentos JPA, repositories, resolução de authorities, bootstrap ADMIN/account:read e login/me. No JPA, coleções de perfis/permissões usam Set e carregamento LAZY; a consulta de autenticação busca explicitamente os dados necessários. Sem CascadeType.ALL ou REMOVE nas relações compartilhadas.

As tabelas de vínculo não precisam de UUID adicional nem de entidade Java própria enquanto não tiverem atributos: podem ser mapeadas com JoinTable. Se receberem dados como quem concedeu e validade, evoluir para entidades de associação. Não serializar relacionamentos bidirecionais.

Telas e CRUD de usuários, perfis e permissões são uma entrega posterior. Não criar um serviço distribuído só para RBAC, nem alterar a API Python.

### Pronto quando

- Flyway aplica o schema em PostgreSQL vazio e Hibernate valida o mapeamento.
- Duplicidade de email/codes/vínculos e FKs inválidas são rejeitadas pelo banco.
- Bootstrap repetido não altera senha nem cria duplicidade.
- Login do administrador e `/users/me` funcionam sem retornar dados sensíveis.
- Remover account:read do ADMIN causa 403 na chamada seguinte com o mesmo JWT: comprova que não existe bypass por nome de perfil.
- Usuário inativo retorna 401 mesmo com JWT ainda válido.
- Remover a associação do usuário ao ADMIN elimina as authorities na próxima chamada.
- Tests isolados comprovam a união de permissões de dois perfis, sem introduzir um segundo perfil no seed de produção.
- Os testes usam PostgreSQL via Testcontainers e não dependem do serviço Python.

## 7. Fontes

- [Spring Security — method security e authorities](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html)
- [PostgreSQL — unicidade, chaves compostas e referências](https://www.postgresql.org/docs/current/ddl-constraints.html)
