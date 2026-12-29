# RepRumo

Monorepo com duas aplicacoes independentes:

- `frontend/`: Angular, servido em http://localhost:4200.
- `backend/`: Spring Boot com Java 21, Maven, PostgreSQL e Flyway, em http://localhost:8080.

## Executar no Dev Container

Abra o projeto usando **Dev Containers: Reopen in Container**. O Compose inicia o
PostgreSQL 17 e fornece as variaveis de conexao ao backend. As portas 4200 e 8080
ja estao configuradas para encaminhamento pelo VS Code.

Na primeira execucao, instale as dependencias do frontend:

```bash
cd frontend
npm ci
```

Em containers novos, essa instalacao tambem e feita pelo `postCreateCommand`.

O backend exige uma chave secreta para assinar tokens JWT. Gere uma chave aleatoria
e mantenha-a em local seguro, fora do repositorio:

```bash
export REPRUMO_JWT_SECRET="$(openssl rand -base64 32)"
```

Configure essa variavel no ambiente que inicia o backend. Para manter os tokens
validos entre reinicializacoes, reutilize a mesma chave armazenada com seguranca.
Rotacionar a chave invalida todos os tokens existentes. Para usar as tarefas do
VS Code, a variavel precisa estar presente no ambiente do processo que as inicia;
caso contrario, inicie o backend manualmente no terminal configurado.

Para iniciar os dois servidores, use **Terminal > Run Task > RepRumo: iniciar tudo**.
Ou execute em dois terminais, a partir da raiz:

```bash
cd backend
./mvnw spring-boot:run
```

```bash
cd frontend
npm start
```

O frontend consulta `/api/health` usando um proxy de desenvolvimento para a porta
8080. Assim, nao e necessario liberar CORS para desenvolver. A pagina inicial
mostra se a API e o banco estao acessiveis. Em producao, configure o servidor para
encaminhar `/api` ao backend; o proxy do Angular so funciona com `npm start`.

Para parar os servidores, use `Ctrl+C` nos terminais ou termine as tarefas.

## PostgreSQL e Flyway

As migracoes SQL ficam em `backend/src/main/resources/db/migration/`.
A primeira, `V1__create_application_schema.sql`, cria o schema `reprumo`.
A segunda, `V2__create_exercise.sql`, cria o catalogo inicial de exercicios.
A terceira, `V3__create_app_user.sql`, cria os usuarios com e-mail unico e hash
de senha.
Nas proximas migracoes, incremente a versao e qualifique as tabelas com
`reprumo.nome_da_tabela`.

O Flyway executa automaticamente ao iniciar o Spring. O historico fica na tabela
`flyway_schema_history` do schema padrao da conexao (neste ambiente, `reprumo`).
Nao edite uma migracao ja aplicada: adicione uma nova versao. O comando de limpeza
do Flyway esta desabilitado.

Fora do Dev Container, configure `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` para um PostgreSQL
acessivel. A URL padrao e `jdbc:postgresql://localhost:5432/reprumo`; a senha nao
possui valor padrao no backend. As credenciais do Compose sao apenas para
desenvolvimento.

Verifique a API e a conexao com o banco:

```bash
curl --fail http://localhost:8080/api/health
curl --fail http://localhost:4200/api/health
```

Ambos devem retornar HTTP 200 e JSON com `"status":"UP"` com os dois servidores
em execucao. O Spring tambem pode incluir os grupos de saude na resposta.

## Validacao

```bash
cd backend
./mvnw verify
```

Os testes padrao do backend usam H2 em memoria no perfil `test`, sem alterar seu
PostgreSQL. Para validar tambem a migracao e a persistencia no PostgreSQL do
Dev Container:

```bash
cd backend
REPRUMO_POSTGRES_TEST=true ./mvnw -Dtest=ExercisePostgresTests,UserPostgresTests test
```

Esses testes aplicam as migracoes pendentes ao banco configurado pelas variaveis
`SPRING_DATASOURCE_*`. Os registros criados durante os testes sofrem rollback; as
migracoes permanecem aplicadas. Execute apenas em um banco de desenvolvimento.

```bash
cd frontend
npm test -- --watch=false
npm run build
```

## Exercicios: estrutura inicial

Nesta etapa, o backend oferece um modelo imutavel, validacao com Jakarta
Validation, servico de criacao transacional e repositorio JDBC. Ainda nao existem
endpoints de exercicios.

A tabela `reprumo.exercise` ainda nao possui vinculo com usuarios. Cada usuario
tera seus proprios exercicios; esse vinculo sera adicionado em outra migracao,
antes de disponibilizar endpoints de exercicios. Atualmente, a tabela possui:

- `id`: UUID gerado pelo backend.
- `name`: obrigatorio, ate 120 caracteres, sem espacos nas extremidades.
- `description`: opcional, ate 1000 caracteres.
- `load_convention`: `PER_DUMBBELL` (carga por halter), `TOTAL_BARBELL` (carga
  total da barra) ou `MACHINE_DISPLAY` (valor indicado na maquina).
- `load_unit`: `KG`, definida pelo backend para manter a unidade consistente.
- `created_at` e `updated_at`: instantes em UTC, iguais na criacao.

Exercicios com o mesmo nome sao permitidos: equipamentos e convencoes de carga
podem ser diferentes. Nao existem dados de repeticoes, series, cargas realizadas
ou progressao nessa tabela. Esses dados pertencerao aos planos e sessoes de
treino, sem misturar o cadastro com o historico.

## Cadastro de usuarios

O unico endpoint de usuarios nesta etapa e `POST /api/users`. O cadastro recebe
`name` (1 a 100 caracteres), `email` (ate 254 caracteres) e `password` (12 a 128
caracteres). Nome e e-mail perdem espacos nas extremidades; o e-mail e convertido
para minusculas e protegido por uma restricao unica no banco. A senha nao e
normalizada nem truncada.

O backend gera um UUID e retorna HTTP 201 com `id`, `name`, `email` e `createdAt`.
Senhas e hashes nunca aparecem na resposta. A senha e armazenada usando Spring
Security Crypto, com PBKDF2-HMAC-SHA256, 600.000 iteracoes e salt aleatorio de 16
bytes. O identificador do algoritmo e persistido junto do hash para permitir
evolucao futura.

Para iniciar manualmente com Swagger habilitado:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs

A documentacao fica desabilitada sem o perfil `dev`. O servidor anunciado no
OpenAPI pode ser configurado por `OPENAPI_SERVER_URL`. O HTTP local e apenas
para desenvolvimento; ambientes publicados devem usar HTTPS.

Exemplo de cadastro, com senha ficticia (troque-a para uso real):

```bash
curl -i http://localhost:8080/api/users \
  -H 'Content-Type: application/json' \
  -d '{"name":"Alex","email":"alex@example.com","password":"example-only-long-password"}'
```

Requisicoes invalidas retornam 400, e-mail duplicado retorna 409, e tipos de
midia nao suportados retornam 415 ou 406. Os erros usam `application/problem+json`
com `type`, `title`, `status`, `detail`, `instance` e `errors`, sem ecoar senhas
ou detalhes internos de SQL. Campos desconhecidos sao rejeitados.

O cadastro e publico e nao autentica automaticamente o usuario. Nao existe
listagem publica de usuarios nem vinculo de exercicios nesta entrega.

## Autenticacao

Envie as credenciais cadastradas para obter um JWT:

```bash
curl -i http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"alex@example.com","password":"example-only-long-password"}'
```

A resposta contem `accessToken`, `tokenType` (`Bearer`) e `expiresIn` (10800
segundos). Use o token para consultar o usuario autenticado:

```bash
curl -i http://localhost:8080/api/auth/me \
  -H "Authorization: Bearer SEU_TOKEN"
```

E-mail ou senha incorretos retornam a mesma resposta 401. Tokens invalidos,
expirados ou de usuarios inexistentes tambem recebem 401. Cadastro, login e
saude continuam publicos; novas rotas exigem autenticacao por padrao.

O token dura tres horas e nao possui refresh nem revogacao individual ou logout
no servidor. Remover o token do cliente nao invalida copias existentes; elas
continuam validas ate a expiracao ou a rotacao da chave. Use HTTPS em ambientes
publicados, proteja a chave e os tokens, e configure limites de tentativas no
gateway antes de disponibilizar o login publicamente.

Annotations OpenAPI nao garantem aprovacao em uma auditoria 42Crunch: o documento
e o ambiente publicado precisam ser auditados com o perfil de regras desejado.
