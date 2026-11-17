# Convencoes da API Java

- Java 21, Spring Boot 4.1, Maven Wrapper, PostgreSQL, Flyway e Spring Security.
- Modulos por dominio. Controller delega; service aplica regras/transacoes; repository persiste; mapper converte.
- Requests e responses em arquivos/pacotes separados. Nunca expor entidades JPA ou hashes no HTTP.
- Dependencias private final, um unico construtor explicito com um @Autowired. Nao usar field injection.
- Lombok para boilerplate; evitar @Data/toString em entidades e credenciais. MapStruct para conversoes, sem mapear campos de seguranca de forma irrestrita.
- Erros centralizados no GlobalExceptionHandler e handlers da filter chain, com o mesmo ApiErrorResponse e status HTTP correto.
- RBAC relacional com users, roles, permissions, user_roles e role_permissions. ADMIN recebe permissoes explicitas, sem bypass universal.
- Carregar authorities atuais do banco a cada chamada; nao confiar em roles recebidas do cliente ou claims antigas.
- Preservar API Python e frontend. Integracao facial e CRUD administrativo sao etapas posteriores.
- Validar com .\mvnw.cmd verify usando JDK 21 e Docker para Testcontainers. Nao apresentar testes pulados como validacao de integracao.
- Nao versionar .env, chaves, credenciais, target ou configuracoes de IDE.
- Commits somente quando autorizados, por responsabilidade, Conventional Commits em ingles. Inspecionar staged e git diff --cached --check. Sem push automatico.
- Planejamento em docs/. Atualizar o progresso e seus limites ao concluir uma entrega.
