package com.syncrodrone.app

/** Plugins: recursos extras que a SYNCRONAG libera só para quem pedir. */
enum class StatusPlugin(val rotulo: String) {
    Disponivel("Disponível"),
    Pendente("Aguardando aprovação da SYNCRONAG"),
    Ativo("Ativo"),
    Recusado("Não liberado"),
}

data class Plugin(val id: String, val nome: String, val descricao: String, val pronto: Boolean)

val PLUGINS = listOf(
    Plugin(
        "estoque", "Estoque de peças",
        "Controle das peças de cada unidade: entradas, ajustes e baixa automática quando a peça entra numa OS. " +
            "Com o plugin ativo, as peças da OS só podem ser escolhidas do estoque, que precisa ser abastecido.",
        pronto = true,
    ),
    Plugin(
        "financeiro", "Financeiro",
        "Valores de cada OS (mão de obra e peças), pagamentos e faturamento por mês, unidade e técnico.",
        pronto = false,
    ),
    Plugin(
        "clientes", "Clientes e frota",
        "Cadastro de clientes e aeronaves: ao digitar o nº de série, a OS se preenche sozinha.",
        pronto = false,
    ),
    Plugin(
        "garantia", "Garantia",
        "Prazo de garantia por serviço e aviso quando a aeronave volta dentro da garantia.",
        pronto = false,
    ),
)

/** Pedido de uma empresa para liberar um plugin (o suporte SYNCRONAG aprova). */
data class PedidoPlugin(
    val empresa: String,
    val empresaNome: String,
    val plugin: String,
    val status: StatusPlugin,
    val pedidoPor: String,
    val em: Long,
    val respondidoPor: String,
    val respondidoEm: Long,
)

/** Peça no estoque de uma unidade. */
data class ItemEstoque(val id: String, val unidadeId: String, val nome: String, val quantidade: Int, val minimo: Int)

/** Toda mudança de estoque fica registrada (nada é apagado). */
data class Movimento(
    val id: String,
    val itemId: String,
    val itemNome: String,
    val unidadeId: String,
    val tipo: String, // Entrada, Saída, Devolução, Ajuste
    val quantidade: Int, // + entra, - sai
    val saldo: Int,
    val obs: String,
    val porNome: String,
    val em: Long,
    val numeroOs: Int = 0,
)
