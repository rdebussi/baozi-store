package br.com.baozistore;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:baozi-tests",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
@Transactional
class ApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static final String CLIENTE = "{\"nome\":\"Cliente Exemplo\",\"clienteDesde\":\"2026-05-01\"}";
    private static final String PRODUTO = "{\"nome\":\"Baozi\",\"preco\":8.50,\"estoque\":false}";

    @Test
    void clienteCompletaCicloRest() throws Exception {
        ciclo("/clientes", CLIENTE);
    }

    @Test
    void clienteRejeitaNomeVazioEDataAusente() throws Exception {
        enviar("/clientes", "{\"nome\":\" \"}").andExpect(status().isBadRequest());
    }

    @Test
    void produtoCompletaCicloRestComEstoqueFalso() throws Exception {
        ciclo("/produtos", PRODUTO);
    }

    @Test
    void produtoRejeitaPrecoNegativoOuEstoqueAusente() throws Exception {
        enviar("/produtos", "{\"nome\":\"Baozi\",\"preco\":-1,\"estoque\":true}")
                .andExpect(status().isBadRequest());
        enviar("/produtos", "{\"nome\":\"Baozi\",\"preco\":8.50}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void pedidoCompletaCicloRestComClienteEProdutoExistentes() throws Exception {
        long clienteId = criar("/clientes", CLIENTE).get("id").asLong();
        long produtoId = criar("/produtos", PRODUTO).get("id").asLong();
        ciclo("/pedidos", pedido(clienteId, produtoId, 3));
    }

    @Test
    void pedidoRejeitaQuantidadeNaoPositivaOuFracionaria() throws Exception {
        long clienteId = criar("/clientes", CLIENTE).get("id").asLong();
        long produtoId = criar("/produtos", PRODUTO).get("id").asLong();
        enviar("/pedidos", pedido(clienteId, produtoId, 0)).andExpect(status().isBadRequest());
        enviar("/pedidos", pedido(clienteId, produtoId, 2.5)).andExpect(status().isBadRequest());
    }

    @Test
    void pedidoRejeitaClienteOuProdutoInexistente() throws Exception {
        long clienteId = criar("/clientes", CLIENTE).get("id").asLong();
        long produtoId = criar("/produtos", PRODUTO).get("id").asLong();
        enviar("/pedidos", pedido(Long.MAX_VALUE, produtoId, 1)).andExpect(status().isNotFound());
        enviar("/pedidos", pedido(clienteId, Long.MAX_VALUE, 1)).andExpect(status().isNotFound());
        mvc.perform(get("/pedidos")).andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void pedidoPersistidoPodeSerConsultadoSemSessaoAberta() throws Exception {
        long clienteId = criar("/clientes", CLIENTE).get("id").asLong();
        long produtoId = criar("/produtos", PRODUTO).get("id").asLong();
        long pedidoId = criar("/pedidos", pedido(clienteId, produtoId, 3)).get("id").asLong();
        try {
            mvc.perform(get("/pedidos/" + pedidoId)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.clienteId").value(clienteId))
                    .andExpect(jsonPath("$.produtoId").value(produtoId));
        } finally {
            excluirRegistros(clienteId, produtoId, pedidoId);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void pedidoImpedeExcluirClienteOuProdutoVinculado() throws Exception {
        long clienteId = criar("/clientes", CLIENTE).get("id").asLong();
        long produtoId = criar("/produtos", PRODUTO).get("id").asLong();
        long pedidoId = criar("/pedidos", pedido(clienteId, produtoId, 3)).get("id").asLong();
        try {
            mvc.perform(delete("/clientes/" + clienteId)).andExpect(status().isConflict());
            mvc.perform(delete("/produtos/" + produtoId)).andExpect(status().isConflict());
        } finally {
            excluirRegistros(clienteId, produtoId, pedidoId);
        }
    }

    private void excluirRegistros(long clienteId, long produtoId, long pedidoId) throws Exception {
        mvc.perform(delete("/pedidos/" + pedidoId)).andExpect(status().isNoContent());
        mvc.perform(delete("/produtos/" + produtoId)).andExpect(status().isNoContent());
        mvc.perform(delete("/clientes/" + clienteId)).andExpect(status().isNoContent());
    }

    private String pedido(long clienteId, long produtoId, Number quantidade) {
        return "{\"clienteId\":%d,\"produtoId\":%d,\"quantidade\":%s}"
                .formatted(clienteId, produtoId, quantidade);
    }

    private ResultActions enviar(String rota, String corpo) throws Exception {
        return mvc.perform(post(rota).contentType("application/json").content(corpo));
    }

    private JsonNode criar(String rota, String corpo) throws Exception {
        var resposta = enviar(rota, corpo).andExpect(status().isCreated()).andReturn().getResponse();
        var criado = json.readTree(resposta.getContentAsByteArray());
        assertThat(criado.path("id").asLong()).isPositive();
        assertThat(resposta.getHeader("Location")).isEqualTo(rota + "/" + criado.get("id").asLong());
        return criado;
    }

    private void ciclo(String rota, String corpo) throws Exception {
        var criado = criar(rota, corpo);
        var campos = json.readTree(corpo).fields();
        while (campos.hasNext()) {
            var campo = campos.next();
            assertThat(criado.get(campo.getKey())).isEqualTo(campo.getValue());
        }
        String item = rota + "/" + criado.get("id").asLong();
        mvc.perform(get(rota)).andExpect(status().isOk()).andExpect(content().json("[" + criado + "]"));
        mvc.perform(get(item)).andExpect(status().isOk()).andExpect(content().json(criado.toString()));
        mvc.perform(delete(item)).andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(item)).andExpect(status().isNotFound());
        mvc.perform(delete(item)).andExpect(status().isNotFound());
        mvc.perform(get(rota)).andExpect(status().isOk()).andExpect(content().json("[]"));
    }
}