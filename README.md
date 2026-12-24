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
A primeira, `V1__create_application_schema.sql`, cria o schema `reprumo`, sem
inventar tabelas de negocio. Nas proximas migracoes, use nomes como
`V2__create_nome_da_tabela.sql` e qualifique as tabelas com `reprumo.nome_da_tabela`.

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

Os testes do backend usam H2 em memoria no perfil `test`, sem alterar seu
PostgreSQL. A compatibilidade com PostgreSQL tambem deve ser conferida iniciando
o backend no container e verificando a migracao nos logs.

```bash
cd frontend
npm test -- --watch=false
npm run build
```
