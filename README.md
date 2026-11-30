# Baozi Store API

API REST de uma loja de pão chinês, feita em Java, Spring Boot, Spring MVC e Spring Data JPA com banco relacional H2. O código fica em `br.com.baozistore`, nos pacotes `model` (entidades), `repository` (persistência) e `controller` (HTTP).

## Executar localmente

Requisitos: JDK 17 ou superior e Maven 3.6.3 ou superior. Na pasta que contém o `pom.xml`:

```sh
mvn clean verify
java -jar target/baozi-store-1.0.0.jar
```

A API escuta em `http://127.0.0.1:8080`, sem prefixo `/api`. O banco padrão é persistente: `data/baozi-store.mv.db`, relativo ao diretório de execução. Para uma demonstração com banco vazio (por exemplo, capturas no Postman), pare a outra instância e execute:

```sh
java -jar target/baozi-store-1.0.0.jar '--spring.datasource.url=jdbc:h2:mem:baozi-demo;DB_CLOSE_DELAY=-1'
```

Nesse modo os dados são descartados quando o processo termina. Os testes automatizados usam outro banco H2 em memória. Não publique arquivos de banco, ambientes do Postman, relatórios ou capturas que contenham nome e RU; mantenha esses materiais em `privado/`.

## Rotas

| Recurso | Criar (`201`) | Listar (`200`) | Consultar (`200`) | Excluir (`204`) |
| --- | --- | --- | --- | --- |
| Cliente | `POST /clientes` | `GET /clientes` | `GET /clientes/{id}` | `DELETE /clientes/{id}` |
| Produto | `POST /produtos` | `GET /produtos` | `GET /produtos/{id}` | `DELETE /produtos/{id}` |
| Pedido | `POST /pedidos` | `GET /pedidos` | `GET /pedidos/{id}` | `DELETE /pedidos/{id}` |

Envie `Content-Type: application/json` nas criações. Cada `POST` bem-sucedido devolve os campos do registro, o `id` numérico gerado e o cabeçalho `Location` com o caminho para consulta. Registros inexistentes retornam `404`; dados inválidos retornam `400`. Não há rota `PUT`.

### Corpos JSON de exemplo

```json
{"nome":"Cliente Exemplo","clienteDesde":"2026-05-01"}
```

```json
{"nome":"Baozi","preco":8.50,"estoque":true}
```

```json
{"clienteId":1,"produtoId":1,"quantidade":3}
```

Use no pedido os IDs retornados pelas criações, sem presumir o valor `1`. O nome é obrigatório e tem até 120 caracteres, `clienteDesde` usa `AAAA-MM-DD`, `preco` é positivo e aceita até duas casas decimais, `estoque` indica disponibilidade (`true` ou `false`), e `quantidade` é um inteiro positivo. O pedido exige cliente e produto existentes; ele não altera a disponibilidade do produto. Para excluir um cliente ou produto vinculado a um pedido, apague primeiro os pedidos correspondentes; caso contrário, a API retorna `409`.