# CarManual API

API REST para gerenciamento de planos, clientes, mecânicos, manuais, diagnósticos e avaliações de serviços automotivos.

O projeto foi desenvolvido com Spring Boot e MySQL, com endpoints prontos para testes no Postman.

## Login do administrador

- **Usuário:** `admin@carmanual.com`
- **Senha:** defina localmente pela variável de ambiente `ADMIN_PASSWORD`; a conta é criada na primeira inicialização e o valor não é armazenado neste repositório.

## Tecnologias

- Java 25+
- Spring Boot 3.5.5
- Spring Web
- Spring Data JPA / Hibernate
- MySQL
- Maven
- Postman

## Funcionalidades

- Cadastro, consulta, atualização e exclusão de planos
- Cadastro de clientes e associação com planos
- Cadastro de mecânicos e cálculo da média das avaliações
- Cadastro de manuais técnicos
- Registro de diagnósticos vinculados a clientes e manuais
- Registro de avaliações vinculadas a clientes e mecânicos
- Modo seguro para testar exclusões sem apagar dados, usando `dryRun=true`

## Pré-requisitos

- Java 25 ou superior
- Maven 3.9+
- MySQL Server ou MariaDB
- Postman, opcionalmente, para testar a API

## Configuração do banco

Crie o banco no MySQL:

```sql
CREATE DATABASE IF NOT EXISTS carmanual
CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

O script também está disponível em [database/carmanual.sql](database/carmanual.sql).

Configure as credenciais por variáveis de ambiente:

```powershell
$env:MYSQL_USERNAME = "root"
$env:MYSQL_PASSWORD = "sua-senha"
$env:JWT_SECRET = "uma-chave-secreta-com-pelo-menos-32-caracteres"
$env:ADMIN_PASSWORD = "uma-senha-local-forte"
```

`JWT_SECRET` é obrigatória para iniciar a autenticação. Nunca publique senhas ou chaves reais no repositório.

## Executando localmente

Na raiz do projeto:

```bash
mvn clean package
mvn spring-boot:run
```

Ou execute o JAR gerado:

```bash
java -jar target/CarManual-0.0.1-SNAPSHOT.jar
```

A API ficará disponível em `http://localhost:8081`.

## Carga de dados de demonstração

Para criar dados de demonstração, defina as variáveis localmente antes de iniciar a API:

```powershell
$env:APP_SEED_DEMO_DATA = "true"
$env:ADMIN_PASSWORD = "escolha-uma-senha-local"
mvn spring-boot:run
```

A aplicação cria cinco clientes fictícios, dois mecânicos, o plano mensal de R$ 49,90, cinco avaliações para cada mecânico e a conta `admin@carmanual.local`. A senha definida por `ADMIN_PASSWORD` é armazenada usando BCrypt e redefine a senha da conta administrativa existente durante a carga demonstrativa. Os registros de demonstração são reutilizados nas próximas inicializações para evitar duplicação. A carga fica desativada por padrão e deve permanecer desativada fora de ambientes locais/de demonstração.

Os mecânicos dessa carga recebem um plano de demonstração ativo por 30 dias. Mecânicos cadastrados normalmente continuam sujeitos ao fluxo de pagamento existente.

## Endpoints principais

| Recurso | Rota base |
| --- | --- |
| Planos | `/plano` |
| Clientes | `/cliente` |
| Mecânicos | `/mecanico` |
| Manuais | `/manual` |
| Diagnósticos | `/diagnostico` |
| Avaliações | `/avaliacao` |

As rotas `/cliente` exigem JWT. Cada cliente deve incluir um CPF de 11 dígitos, armazenado como único. Usuários comuns só podem listar e acessar os próprios clientes; usuários com perfil `ADMIN` podem acessar todos.

Exemplo de criação de avaliação:

```http
POST http://localhost:8081/avaliacao
Content-Type: application/json
```

```json
{
	"nota": 5,
	"comentario": "Excelente atendimento!",
	"cliente": { "id": 1 },
	"mecanico": { "id": 1 }
}
```

Para criar um diagnóstico, os relacionamentos podem ser informados como parâmetros:

```http
POST http://localhost:8081/diagnostico?idCliente=1&idManual=1
```

```json
{
	"descricao": "Ruído no motor",
	"resultado": "Necessária revisão",
	"idVeic": 1
}
```

Para testar uma exclusão sem remover o registro, acrescente `dryRun=true`:

```http
DELETE http://localhost:8081/avaliacao/1?dryRun=true
```

Nesse modo, a API retorna o registro e preserva os dados do banco.

## Postman

Importe a coleção [postman/CarManual.postman_collection.json](postman/CarManual.postman_collection.json). A ordem sugerida é:

1. Criar plano
2. Criar cliente
3. Criar mecânico
4. Criar manual
5. Criar diagnóstico
6. Criar avaliação

## Tratamento de exceções

As respostas de erro usam o formato JSON abaixo:

```json
{
	"status": 404,
	"message": "Plano não encontrado com ID: 9999",
	"timestamp": "2026-05-03T14:20:45.321"
}
```

- `404 Not Found`: entidade não encontrada pelo ID solicitado.
- `400 Bad Request`: corpo válido em JSON que falha nas validações dos campos.
- `500 Internal Server Error`: erro inesperado. O detalhe interno não é exposto ao cliente.

Para exercitar esses casos sem persistir registros, importe a coleção do Postman e consulte as instruções em [postman/exception-tests.md](postman/exception-tests.md). O caso de JSON malformado envia um corpo inválido para `POST /diagnostico` e verifica o handler genérico.

## Estrutura

```text
CarManual/
├── database/       # Script de criação do banco
├── postman/        # Coleção de requisições
├── src/main/java/  # Controllers, services, models e repositories
├── src/main/resources/
│   ├── application.properties
│   └── data.sql
├── pom.xml
└── README.md
```

## Observação

`Diagnostico.idVeic` é mantido como `Long`, pois o modelo atual ainda não possui uma entidade `Veiculo`.
