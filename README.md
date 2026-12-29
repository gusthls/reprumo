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

Com o PostgreSQL ativo e `REPRUMO_JWT_SECRET` configurada no terminal, inicie os
dois servidores com um comando, a partir da raiz (`/workspace`):

```bash
npm --prefix frontend run start:all
```

O comando usa `concurrently` para identificar os logs como `backend` e `frontend`.
`Ctrl+C` encerra os dois processos; se um deles encerrar, o outro tambem e parado.
Ele nao inicia o PostgreSQL nem gera ou substitui a chave JWT. Aguarde o Angular
informar a porta 4200 e o Spring registrar `Started RepRumoApplication`.
Depois de atualizar as dependencias desta branch, execute `npm --prefix frontend ci`.
Esse comando foi configurado para o ambiente Linux do Dev Container.

### Iniciar o PostgreSQL separadamente

O Dev Container ja inicia o servico `db` e aguarda seu healthcheck antes de
abrir o ambiente. Para iniciar ou recuperar esse servico manualmente, execute
no **terminal do computador host**, na raiz do repositorio, com Docker ativo:

```bash
npm --prefix frontend run start:db
```

O comando executa `docker compose -f .devcontainer/docker-compose.yml up -d --wait db`,
reutilizando o volume existente e aguardando o banco ficar saudavel. Ele nao apaga
dados. Se o host nao tiver Node/npm, execute diretamente o comando Docker acima.
O Dev Container atual nao instala Docker nem compartilha o socket do host;
portanto, `start:db` nao deve ser executado no terminal interno do container.
O banco continua ativo quando `start:all` e encerrado.

No terminal do **Dev Container**, configure a chave JWT e inicie as aplicacoes:

```bash
# Somente se ainda nao houver uma chave configurada neste terminal.
if [ -z "$REPRUMO_JWT_SECRET" ]; then
  export REPRUMO_JWT_SECRET="$(openssl rand -base64 32)"
fi
npm --prefix frontend run start:all
```

Essa chave temporaria serve para desenvolvimento e nao e salva pelo comando.
Reutilize sua chave segura existente quando precisar manter tokens validos entre
reinicializacoes. Se o log mostrar uma conexao PostgreSQL e depois
`Could not resolve placeholder 'REPRUMO_JWT_SECRET'`, o banco esta acessivel:
o problema e a chave ausente no ambiente que iniciou o backend.

Como alternativa, use **Terminal > Run Task > RepRumo: iniciar tudo**.
Ou execute em dois terminais, a partir da raiz:

```bash
cd backend
./mvnw spring-boot:run
```

```bash
cd frontend
npm start
```

O frontend usa um proxy de desenvolvimento de `/api` para a porta 8080.
Assim, nao e necessario liberar CORS para desenvolver. A pagina inicial leva ao
login em `/login` quando nao ha sessao; o cadastro fica em `/cadastro` e o
diagnostico da API e do banco fica em `/status`.
Em producao, configure o servidor para encaminhar `/api` ao backend e as rotas
do frontend para `index.html`; o proxy do Angular so funciona com `npm start`.

Para parar os servidores, use `Ctrl+C` nos terminais ou termine as tarefas.

## PostgreSQL e Flyway

As migracoes SQL ficam em `backend/src/main/resources/db/migration/`.
A primeira, `V1__create_application_schema.sql`, cria o schema `reprumo`.
A segunda, `V2__create_exercise.sql`, cria o catalogo inicial de exercicios.
A terceira, `V3__create_app_user.sql`, cria os usuarios com e-mail unico e hash
de senha.
A quarta, `V4__create_workout_management.sql`, adiciona propriedade dos exercicios,
rotinas, sessoes e historico de progressao. Exercicios legados sem proprietario
sao preservados, mas nao ficam acessiveis pela API; nao sao atribuidos
automaticamente a nenhum usuario.
A quinta, `V5__add_routine_hierarchy.sql`, vincula treinos a perfis,
sempre do mesmo usuario. Os perfis existentes continuam na raiz,
com seus nomes, exercicios e metas preservados. Reinicie o backend para
o Flyway aplicar a migracao; nao e necessario apagar ou recriar o banco.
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
REPRUMO_POSTGRES_TEST=true ./mvnw -Dtest=ExercisePostgresTests,UserPostgresTests,WorkoutPostgresTests test
```

Esses testes aplicam as migracoes pendentes ao banco configurado pelas variaveis
`SPRING_DATASOURCE_*`. Os registros criados durante os testes sofrem rollback; as
migracoes permanecem aplicadas. Execute apenas em um banco de desenvolvimento.

```bash
cd frontend
npm test -- --watch=false
npm run build
```

## Frontend: cadastro de usuario

O frontend utiliza Angular Material/CDK 22, com temas claro e escuro e fontes locais
do sistema (sem depender de Google Fonts). O Vite esta declarado como dependencia
de desenvolvimento para atender ao peer dependency do Vitest. Depois de atualizar
a branch, execute `npm ci` em `frontend/` para sincronizar as dependencias.

O cadastro usa uma coluna, sem card ou elementos decorativos de landing page.
Campos e botoes sao ajustados pelas APIs publicas de tema do Material; os campos
possuem labels externos, erros associados ao input e foco no primeiro campo
invalido ao enviar. O controle de visibilidade alterna as duas senhas sem enviar
o formulario. A navegacao de diagnostico fica no rodape, em `/status`.

- Acesse http://localhost:4200/cadastro com o frontend e o backend iniciados.
- Preencha nome, e-mail, senha de 12 a 128 caracteres e confirmacao de senha.
- O formulario remove espacos nas extremidades de nome/e-mail, normaliza o
  e-mail para minusculas e preserva a senha exatamente como digitada.
- A confirmacao e validada somente no cliente; o POST `/api/users` envia apenas
  `name`, `email` e `password`. As validacoes do backend continuam obrigatorias.
- Durante o envio, os campos e o botao ficam desabilitados para evitar duplicacao.
- Sucesso limpa os campos, inclusive as senhas, e exibe uma confirmacao sem
  autenticar automaticamente. O link de entrada leva para `/login`.
- E-mail duplicado (409), validacao recusada (400), falha de rede e erro do servidor
  recebem mensagens explicitas. Detalhes internos da API nao sao exibidos.
- Nenhum dado de cadastro, senha ou token e salvo no localStorage/sessionStorage.
  Em producao, HTTPS e obrigatorio para proteger as credenciais em transito.

Para testar manualmente: envie campos invalidos, use senhas diferentes, conclua
um cadastro e repita o e-mail para conferir o 409. Pare o backend para testar
indisponibilidade. Uma resposta perdida nao garante que o servidor deixou de
criar a conta; tentar novamente pode retornar e-mail ja cadastrado.

## Frontend: login (0005, integrado na 0007)

Acesse http://localhost:4200/login. O layout e mobile-first: coluna unica,
inputs com texto de 16px, campos e botoes de 48px e espacamento compacto no
celular. Cadastro e login compartilham o tema e os validadores de identidade.
Nao ha elementos fixos sobre o formulario; a pagina pode rolar com o teclado aberto.

- Informe e-mail e senha. O teclado de e-mail e as dicas de preenchimento para
  gerenciadores de senha estao configurados. O e-mail e normalizado; a senha nao
  e alterada. O login nao exige o minimo de 12 caracteres de uma nova senha:
  segue o contrato existente de autenticacao (nao vazia, ate 128 caracteres).
- O formulario envia somente `{ email, password }` para `POST /api/auth/login`
  pelo proxy existente. O backend precisa estar iniciado para um teste real.
- Campos e botao ficam bloqueados durante o envio. Senha incorreta (401),
  requisicao invalida (400), excesso de tentativas (429), erro de conexao e
  indisponibilidade possuem feedback sem expor detalhes internos do servidor.
  O tratamento de 429 nao implementa limitacao de tentativas no backend.
- Ao receber 401, a senha e apagada e recebe foco para nova tentativa.
  Falhas de conexao preservam os campos para permitir tentar novamente.
- O login valida `accessToken`, `tokenType: "Bearer"` e `expiresIn`, depois
  consulta `GET /api/auth/me` com esse token. Somente uma resposta valida do
  usuario atual abre a sessao e leva para `/inicio`. As credenciais sao apagadas.
- O token fica apenas na memoria da aba, nunca no localStorage/sessionStorage,
  em URLs ou na interface. O aviso abaixo do formulario explica que recarregar
  ou fechar a pagina exige novo login.

Para testar manualmente: abra em uma largura de 320px ou 390px, navegue entre
cadastro e login, envie campos invalidos, alterne a visibilidade da senha,
teste credenciais incorretas e depois uma conta cadastrada. Pare o backend
para conferir a mensagem de indisponibilidade. Nao use dados reais nos testes.

## Frontend: sessao autenticada (0007)

- O percurso e cadastro -> confirmacao -> login -> usuario atual -> inicio.
  O cadastro continua publico e nao autentica automaticamente.
- `/` leva para `/inicio`. Visitantes de `/inicio` sao encaminhados para `/login`;
  usuarios autenticados que acessam `/login` ou `/cadastro` voltam para `/inicio`.
  `/status` permanece publico. Rotas desconhecidas passam pelo mesmo fluxo.
- O inicio mostra nome e e-mail retornados pelo backend e oferece acesso a
  Meus treinos (0008). Configuracoes, Preferencias, edicao de usuario e registro
  de sessoes ficam para as respectivas proximas etapas.
- O cabecalho alterna Entrar/Criar conta por Inicio/Sair. O seletor de tema e
  sua preferencia salva continuam disponiveis.
- O interceptor envia Bearer apenas a URLs relativas `/api/...` privadas.
  Cadastro, login, saude, arquivos estaticos e URLs externas nao recebem o token
  automaticamente. Um Authorization explicito nao e sobrescrito.
- A sessao usa `expiresIn` (atualmente tres horas), considerando o inicio da
  requisicao de login como limite conservador. Expiracao local ou resposta 401
  de uma requisicao autenticada limpa os dados e volta ao login com aviso.
  Um 401 atrasado de um token anterior nao encerra uma sessao mais recente.
  Respostas 403 e erros de servidor nao sao tratados como logout.
- Sair apaga token, usuario e temporizador desta aba e volta ao login. Nao ha
  endpoint de logout, refresh ou revogacao no servidor; copias de tokens
  existentes continuam validas ate sua expiracao.
- Recarregar, fechar a pagina ou abrir outra aba exige novo login. Nao ha
  "lembrar de mim". Persistencia autenticada entre recargas exigiria um fluxo
  proprio no backend, por exemplo cookies HttpOnly/Secure com protecao CSRF,
  nao simplesmente gravar o token junto com as preferencias de aparencia.
- Os guards controlam a navegacao, nao substituem a autorizacao do backend.
  A API continua validando o JWT e o proprietario dos dados em cada requisicao.

Para conferir com frontend e backend iniciados:

1. Abra `/inicio` sem login: a tela deve voltar para `/login`.
2. Crie uma conta de teste, use Entrar na minha conta e autentique.
3. Confira nome/e-mail no inicio e os botoes Inicio/Sair no cabecalho.
4. Visite `/login` ou `/cadastro` autenticado: deve voltar para `/inicio`.
5. Alterne o tema, visite `/status` e volte pelo inicio sem perder a sessao.
6. Saia e tente voltar para `/inicio`, inclusive pelo historico do navegador.
7. Entre novamente e recarregue: deve pedir login, sem recuperar credenciais.
8. Pare o backend para verificar o erro recuperavel de conexao. Expiracao ou
   401 autenticado devem remover a sessao; 403 e 500 nao devem fazer isso.

## Frontend: favicon e temas (0006)

O R do cabecalho e o favicon usam o mesmo `frontend/public/favicon.svg`.
O `favicon.ico` e o fallback para navegadores sem suporte a favicon SVG, com
versoes de 16, 32 e 48 pixels geradas do mesmo desenho.

O botao de icone **Tema**, disponivel antes do login, abre um menu compacto
com Sistema, Claro e Escuro e indica a opcao selecionada.
A primeira visita acompanha o sistema operacional. A escolha explicita e salva
em `localStorage`, na chave `reprumo.theme`, sem armazenar dados de cadastro ou
credenciais. Ela vale para aquele navegador/origem, nao para a conta do usuario.
No modo Sistema, mudancas de aparencia do aparelho sao acompanhadas pelo CSS,
sem precisar recarregar a pagina.

`frontend/public/theme-init.js` aplica a preferencia no cabecalho do documento,
antes do carregamento da aplicacao, para evitar uma troca tardia de tema. O
servico `Theme` reutiliza esse estado e ficara disponivel para Preferencias.
O Angular Material usa `color-scheme`; as cores da aplicacao ficam centralizadas
em `frontend/src/styles.scss`, incluindo campos, erros, sucesso e diagnostico.

Se o navegador bloquear o armazenamento, o tema ainda pode ser alterado na aba
atual e um aviso informa que a escolha nao foi salva. Valores salvos invalidos
tambem geram aviso e usam o tema do sistema ate uma nova escolha.

Para conferir:

- Abra `/cadastro`, `/login` e `/status` em uma largura de 320px ou 390px.
- Alterne Claro/Escuro, recarregue e confira se a escolha permanece.
- Escolha Sistema e altere a preferencia de cores do aparelho ou a emulacao
  `prefers-color-scheme` do navegador.
- Confira erros de formulario, senha visivel, carregamento e confirmacao.
- Se a aba ainda mostrar o icone antigo, recarregue ignorando o cache.

Sequencia planejada, uma branch por vez:

1. `reprumo-0006-FrontendEnhancements`: favicon e temas.
2. `reprumo-0007-AuthenticationIntegration`: sessao e fluxo com backend real.
3. `reprumo-0008-WorkoutManagementFrontend`: perfis de treino e seus exercicios.

O registro de sessoes de treino vem a seguir. Configuracoes, Preferencias
(tema e idiomas pt-BR, ingles e espanhol) e edicao de nome, e-mail e senha,
sem foto, foram adiados para priorizar o uso do treino. A numeracao das proximas
branches sera definida ao iniciar cada etapa.

## Frontend: perfis de treino e exercicios (0008)

Apos entrar, use **Meus treinos** no inicio. `/treinos` lista os perfis principais e
`/treinos/:id` mostra os treinos de um perfil ou os exercicios de um treino.
As duas rotas exigem autenticacao
e usam o interceptor existente; nao ha dados de treino em localStorage.

- Novo perfil permite nome de ate 120 caracteres. Em branco, o backend gera
  Perfil 1, Perfil 2 etc. O perfil pode ser renomeado depois.
- Dentro de Impactus, por exemplo, use Novo treino para criar Push, Pull,
  Legs, Upper e Lower, cada um com seus proprios exercicios. O nome interno
  tambem e opcional: em branco, usa Treino 1, Treino 2 etc., numerados dentro
  daquele perfil. O fluxo tem dois niveis: perfil (academia) e treino.
  No perfil aparece apenas Novo treino; dentro de Push aparece Adicionar
  exercicio, sem permitir criar outro treino dentro dele. O link de voltar
  leva ao perfil.
- Perfis existentes nao sao movidos automaticamente. Eles podem continuar
  com exercicios diretos, exibidos em Exercicios cadastrados anteriormente,
  com edicao e remocao preservadas, mas sem adicionar novos nessa tela.
  Treinos de terceiro nivel criados antes desta regra tambem continuam
  acessiveis como cadastros anteriores. Nada e apagado ou movido.
  Os exercicios de um perfil nao sao herdados pelos filhos.
  Mover ou excluir perfis nao faz parte desta etapa.
- Dentro do treino, Adicionar exercicio permite selecionar um exercicio do
  catalogo privado ou criar um novo. Exercicios ja associados nao aparecem nas
  opcoes daquele treino. O mesmo exercicio pode ser usado em outros treinos.
- Um novo exercicio recebe nome, unidade (kg, lbs ou placas) e convencao
  (por halter, total da barra ou valor indicado na maquina). Placas exigem
  contagem inteira e valor indicado na maquina. Unidade e convencao nao sao
  alteradas ao reutilizar um exercicio.
- O plano define de 1 a 10 series, reps minimas/maximas de 1 a 100, maximo
  maior ou igual ao minimo e carga de 0 a 999999,999, com ate 3 casas decimais.
  Zero e permitido. Em Reps de partida por serie, informe seus valores atuais,
  como 11, 10 e 9, para comecar de onde ja esta. Cada valor deve ser inteiro e
  estar dentro da faixa configurada. O minimo e apenas a sugestao para novas series.
- Editar permite alterar o plano, nao a identidade do exercicio. As reps de
  partida sao preservadas ao alterar carga ou faixa; valores fora da nova
  faixa precisam ser corrigidos antes de salvar, sem ajuste silencioso.
  Aumentar a quantidade acrescenta series sugeridas no minimo; reduzir remove
  apenas as ultimas. Essas metas nao criam historico nem marcam series como concluidas.
- As setas sobem ou descem um exercicio, enviando os IDs dos planos na nova
  ordem. A tela so aplica alteracoes apos a confirmacao do servidor.
- Remover pede confirmacao e tira o exercicio apenas do treino, sem excluir
  o catalogo ou o historico. O backend permite no maximo 100 exercicios por treino.
- Falhas de carregamento ou salvamento exibem mensagens e permitem atualizar.
  Se a criacao do exercicio funcionar mas a associacao falhar, ele permanece
  selecionado no catalogo para repetir apenas a associacao, sem criar outro.
  Uma resposta perdida exige atualizar para conferir o que foi salvo.
- Novos exercicios usam regra de progressao manual, sem sugerir nem aplicar
  carga automaticamente. Regras existentes de exercicios reutilizados sao
  preservadas. Configuracao de incrementos e registro de sessoes nao fazem
  parte desta etapa; ainda nao ha botao para iniciar ou concluir treino.

Para conferir com a API em execucao, entre, crie um perfil sem nome, abra e
renomeie o perfil para Impactus. Crie Push dentro dele e abra esse treino.
Adicione um exercicio novo e um do catalogo; confira os limites de series,
reps e placas. Salve reps de partida como 11, 10 e 9, reabra o editor e
confira que foram mantidas. Edite a carga, altere a ordem, cancele uma
remocao e depois confirme. Saia e entre novamente para verificar a persistencia
no backend. Use larguras de 320px e 390px e confira temas claro e escuro.

## Exercicios privados

Cada usuario autenticado possui seu catalogo privado. O mesmo exercicio pode
ser usado em rotinas diferentes, com cargas e metas independentes. A identidade
do proprietario vem exclusivamente do JWT, nunca do corpo da requisicao.
O cadastro possui:

- `id`: UUID gerado pelo backend.
- `name`: obrigatorio, ate 120 caracteres, sem espacos nas extremidades.
- `description`: opcional, ate 1000 caracteres.
- `load_convention`: `PER_DUMBBELL` (carga por halter), `TOTAL_BARBELL` (carga
  total da barra) ou `MACHINE_DISPLAY` (valor indicado na maquina).
- `load_unit`: `KG`, `LBS` ou `PLATES`. Placas representam a contagem inteira
  indicada pela maquina e exigem `MACHINE_DISPLAY`; nao ha conversao automatica.
- `increment_rule`: incremento `FIXED`, por faixas `TIERED` ou `MANUAL`.
- `created_at` e `updated_at`: instantes em UTC, iguais na criacao.

Exercicios com o mesmo nome sao permitidos. Unidade e convencao nao podem ser
alteradas: crie outro exercicio para uma medida diferente. Nome, descricao e
regra de incremento podem ser editados sem modificar os snapshots das sessoes.
Series, cargas e reps pertencem ao plano da rotina e aos registros de sessao,
nao ao catalogo.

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
listagem publica de usuarios.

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

## Workout management: contrato da API

Todas as rotas abaixo exigem `Authorization: Bearer <token>` e retornam
`Cache-Control: no-store`. Recursos de outro usuario recebem 404, sem revelar
se existem. Erros de validacao recebem 400; conflitos com o estado atual, 409.
Esta entrega e somente API; nao inclui telas no frontend.

| Metodo | Rota | Resultado |
| --- | --- | --- |
| POST | `/api/exercises` | Cria exercicio privado (201) |
| GET | `/api/exercises` | Lista catalogo privado |
| GET | `/api/exercises/{exerciseId}` | Consulta exercicio |
| PUT | `/api/exercises/{exerciseId}` | Edita nome, descricao e regra; exige mesma unidade/convencao |
| POST | `/api/routines` | Cria rotina (201); `{}` usa `Perfil N`; `{"name":"Push","parentId":"UUID"}` cria treino interno |
| GET | `/api/routines` | Lista perfis raiz e seus planos; `?parentId=UUID` lista apenas filhos diretos desse perfil |
| GET | `/api/routines/{routineId}` | Consulta plano atual e ordem dos exercicios |
| PUT | `/api/routines/{routineId}` | Renomeia: `{"name":"Push"}` |
| POST | `/api/routines/{routineId}/exercises` | Adiciona exercicio ao final da rotina (201) |
| PUT | `/api/routines/{routineId}/exercises/{planId}` | Substitui configuracao desse plano |
| DELETE | `/api/routines/{routineId}/exercises/{planId}` | Remove da rotina e retorna rotina atualizada; preserva historico |
| PUT | `/api/routines/{routineId}/order` | Recebe `{"exerciseIds":["planId2","planId1"]}` |
| POST | `/api/routines/{routineId}/sessions` | Inicia sessao com snapshot do plano (201), sem corpo |
| GET | `/api/routines/{routineId}/sessions` | Lista historico de sessoes |
| GET | `/api/sessions/{sessionId}` | Consulta snapshot, resultados e estado da sessao |
| PUT | `/api/sessions/{sessionId}/exercises/{sessionExerciseId}/sets/{number}` | Registra ou corrige uma serie |
| POST | `/api/sessions/{sessionId}/finish` | Finaliza e calcula proximo plano/recomendacoes, sem corpo |
| POST | `/api/sessions/{sessionId}/cancel` | Encerra sem progressao, sem corpo |
| GET | `/api/routines/{routineId}/progressions` | Lista recomendacoes pendentes, confirmadas e substituidas |
| POST | `/api/progressions/{progressionId}/confirm` | Confirma sugestao ou carga maior ajustada pelo usuario |

A ordem usa os IDs das associacoes (`planId`), nao os IDs do catalogo.
Todos os IDs precisam pertencer aos respectivos recursos e ao usuario.
Nao e permitido adicionar o mesmo exercicio duas vezes na mesma rotina.
O limite tecnico e de 100 exercicios por rotina.
As respostas de rotinas incluem `parentId` (`null` na raiz). O pai deve
existir, pertencer ao mesmo usuario e estar na raiz (`parentId:null`); ele e
definido apenas na criacao. Criar um treino dentro de outro retorna 400.
O nome padrao de filhos sem nome e `Treino N`, contado entre irmaos.
A API de planos diretos na raiz permanece compativel com clientes anteriores;
o novo fluxo do frontend adiciona exercicios somente dentro de treinos.

### Planos, sessoes e progressao

- De 1 a 10 series por exercicio; reps minimas de 1 a 100 e maximas entre
  as minimas e 100. As reps reais aceitam de 0 a 100.
- `plannedReps` e opcional: se omitido, todas as series comecam no minimo.
  Quando informado, deve conter uma meta por serie, dentro da faixa configurada.
  O frontend sempre envia as reps de partida informadas no formulario.
- Cargas entre 0 e 999999.999, com ate tres casas decimais em kg/lbs; placas
  exigem inteiros. A carga inicial e informada pelo usuario.
- Uma sessao em andamento por rotina. Adicao/remocao, reordenacao e alteracao
  dos planos ficam bloqueadas ate finalizar ou cancelar. Renomear e permitido.
- A sessao preserva nome da rotina, ordem, nomes dos exercicios, unidade,
  convencao, regra de incremento, carga e reps planejadas no momento do inicio.
- Series pendentes tem `completed:false`, `actualReps:null` e `actualLoad:null`.
  Marcar `completed:true` preenche valores omitidos com os planejados.
  Valores reais ja corrigidos sao preservados em repeticoes da mesma requisicao.
  Desmarcar com `{"completed":false}` limpa os valores reais.
- E permitido finalizar treino incompleto. Um exercicio so progride se todas
  as suas series estiverem concluidas, atingirem as metas e tiverem sido
  realizadas com a carga planejada. Carga real diferente permanece no historico,
  mas nao gera progressao automatica.
- Se alguma meta planejada ainda estiver abaixo do maximo, aumenta somente
  uma rep da serie com menor meta; empate favorece a serie de menor numero.
  A carga permanece igual. O resultado so altera o plano da proxima sessao.
- Quando todas as metas planejadas estao no maximo e foram atingidas,
  cria recomendacao `PENDING`, sem mudar carga ou reps do plano.
- A confirmacao aplica a carga sugerida ou uma carga ajustada maior que a
  anterior e redefine todas as metas para o minimo. Historico da sessao,
  carga anterior, sugestao, carga confirmada, ajuste e datas ficam preservados.
- Fechar ou cancelar o dialogo de confirmacao no cliente nao envia requisicao:
  a recomendacao fica pendente e o plano continua igual. Iniciar nova sessao
  ou editar a estrutura/plano da rotina marca recomendacoes pendentes como
  `SUPERSEDED`, impedindo confirmacao obsoleta. Renomear nao as invalida.
- Finalizacao, cancelamento e confirmacao repetidos nao aplicam progressao
  novamente. Confirmar uma recomendacao ja confirmada com outra carga recebe 409.
- Sessoes concluidas ou canceladas nao podem ser editadas. Cancelar uma sessao
  preserva seus registros, mas nao modifica o plano nem cria progressao.

Regras de incremento:

```json
{"type":"FIXED","increment":5}
```

```json
{
  "type": "TIERED",
  "bands": [
    {"from": 0, "increment": 1},
    {"from": 10, "increment": 2}
  ]
}
```

Os limites `from` sao inclusivos, crescentes, com a primeira faixa em zero.
Assim, 9 kg recebe +1 kg e 10 kg recebe +2 kg. Ate 20 faixas por regra.
Na modalidade `MANUAL`, use `{"type":"MANUAL"}`; a recomendacao nao possui
`suggestedLoad` e a confirmacao exige `load`. Uma sugestao calculada acima
do limite tecnico de carga impede finalizar a sessao com erro 409 explicito.

### Roteiro no Bruno

Inicie o backend com a chave JWT configurada, cadastre um usuario e faca login.
Configure `baseUrl=http://localhost:8080` e o Bearer Token da colecao.
Nos POST/PUT com corpo, use JSON e `Content-Type: application/json`.
Os UUIDs abaixo devem ser substituidos pelos retornados em cada etapa.

1. **POST `{{baseUrl}}/api/exercises`** (201):

   ```json
   {
     "name": "Puxada na polia",
     "description": "Valor indicado pela maquina",
     "loadConvention": "MACHINE_DISPLAY",
     "loadUnit": "KG",
     "incrementRule": {"type": "FIXED", "increment": 5}
   }
   ```

   Guarde `id` como `exerciseId`.

2. **POST `{{baseUrl}}/api/routines`**, com `{}` (201).
   Guarde `id` como `routineId`; o nome inicial sera `Perfil 1` se for o primeiro.

3. **POST `{{baseUrl}}/api/routines/{{routineId}}/exercises`** (201):

   ```json
   {
     "exerciseId": "{{exerciseId}}",
     "numberOfSets": 3,
     "minReps": 6,
     "maxReps": 10,
     "plannedLoad": 20,
     "plannedReps": [10, 10, 10]
   }
   ```

   Neste exemplo as metas sao preenchidas no maximo para testar logo a
   confirmacao de carga. Para iniciar normalmente no minimo, omita `plannedReps`.
   O retorno e a rotina completa; `exercises[0].id` e o `planId`.

4. **POST `{{baseUrl}}/api/routines/{{routineId}}/sessions`**, sem corpo (201).
   Guarde `id` como `sessionId` e `exercises[0].id` como `sessionExerciseId`.
   Este ultimo e um novo ID do snapshot, diferente do `exerciseId` e do `planId`.

5. **PUT `{{baseUrl}}/api/sessions/{{sessionId}}/exercises/{{sessionExerciseId}}/sets/1`**:

   ```json
   {"completed": true}
   ```

   Repita para `/sets/2` e `/sets/3`. As reps reais serao 10 e a carga real, 20.
   Para corrigir uma serie, envie por exemplo
   `{"completed":true,"actualReps":8,"actualLoad":20}` antes de finalizar.

6. **POST `{{baseUrl}}/api/sessions/{{sessionId}}/finish`**, sem corpo.
   **GET `{{baseUrl}}/api/routines/{{routineId}}/progressions`**:
   se as tres series atingiram 10 reps, havera recomendacao de 25 kg.
   Guarde o `id` dessa recomendacao como `progressionId`.

7. **POST `{{baseUrl}}/api/progressions/{{progressionId}}/confirm`**, com `{}`,
   aceita os 25 kg. Para ajustar, envie por exemplo `{"load":22.5}`.

8. **GET `{{baseUrl}}/api/routines/{{routineId}}`**:
   a carga sera a confirmada, com metas `[6,6,6]`.
   **GET `{{baseUrl}}/api/sessions/{{sessionId}}`** continua mostrando
   as metas/resultados antigos, de 10 reps a 20 kg.

Para testar progressao de reps, crie outro plano com `[8,7,7]`, faixa de 6 a 10,
conclua todas as series e finalize. O proximo plano sera `[8,8,7]`, sem mudar
a carga e sem criar recomendacao de aumento de peso.
