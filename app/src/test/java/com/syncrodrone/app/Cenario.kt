package com.syncrodrone.app

import org.json.JSONObject

/**
 * Cenário de teste: duas oficinas, o suporte SYNCRONAG e um servidor só em memória.
 *
 * Oficina A: unidades "Centro" (u1) e "Norte" (u2); admin/admin123, tec/tec123 (Centro).
 * Oficina B: unidade "Matriz"; admin/b12345.
 */
class Cenario {
    val servidor = Servidor(ArmazenamentoMemoria())

    init {
        with(servidor) {
            val empresas = JSONObject()
                .put("oficinaa", JSONObject().put("nome", "Oficina A").put("ativa", true))
                .put("oficinab", JSONObject().put("nome", "Oficina B").put("ativa", true))
                .put("syncronag", JSONObject().put("nome", "SYNCRONAG").put("ativa", true))
            dados.gravar(K_EMPRESAS to empresas.toString())
            gravarUnidades("oficinaa", listOf(Unidade("u1", "Centro"), Unidade("u2", "Norte")))
            gravarUnidades("oficinab", listOf(Unidade("m1", "Matriz")))
            fun pessoa(emp: String, login: String, nome: String, papel: Papel, senha: String, unidade: String = ""): Usuario {
                val (sal, hash) = gerarHash(senha)
                return Usuario("$emp-$login", emp, login, nome, papel, true, sal, hash, unidade)
            }
            salvarUsuarios(
                "oficinaa",
                listOf(
                    pessoa("oficinaa", "admin", "Ana Admin", Papel.ADM, "admin123"),
                    pessoa("oficinaa", "tec", "Tiago Tecnico", Papel.TECNICO, "tec123", "u1"),
                ),
            )
            salvarUsuarios("oficinab", listOf(pessoa("oficinab", "admin", "Bia Admin", Papel.ADM, "b12345")))
            salvarUsuarios("syncronag", listOf(pessoa("syncronag", "suporte", "Suporte", Papel.SUPORTE, "sup123")))
        }
    }

    val adm get() = servidor.entrar("Oficina A", "admin", "admin123")
    val tec get() = servidor.entrar("oficina a", "tec", "tec123")
    val admB get() = servidor.entrar("Oficina B", "admin", "b12345")
    val suporte get() = servidor.entrar("SYNCRONAG", "suporte", "sup123")

    /** OS completa pronta para salvar (assinada pelo técnico). */
    fun novaOs(
        s: Sessao = tec,
        serie: String = "SN-1",
        pecas: List<Peca> = listOf(Peca("Motor", 1)),
        unidadeId: String = "u1",
        categoria: String = "Motor",
    ): OrdemServico {
        val t = servidor.usuarios(s.empresa).first { it.id == s.usuarioId } // quem está logado assina
        return OrdemServico(
            numero = 0, data = System.currentTimeMillis(), aeronave = "DJI Agras T40", cliente = "Fazenda X",
            tipo = TipoManutencao.Corretiva, problema = "Motor falhando", pecas = pecas,
            tecnicoId = t.id, tecnicoNome = t.nome, registradaPorNome = s.nome, assinadaEm = System.currentTimeMillis(),
            fotos = listOf("foto.jpg"), serie = serie, telefone = "16999990000", unidadeId = unidadeId, categoria = categoria,
        )
    }

    fun finalizacao(minutos: Int = 90, extras: List<Peca> = emptyList()) = Finalizacao(
        "Troca do motor", minutos, true, "Voo ok", emptyList(), extras, "Sem observações",
        "oficinaa-tec", "Tiago Tecnico", System.currentTimeMillis(),
    )

    /** Liga o plugin Estoque e Financeiro na Oficina A (pedido do ADM + aprovação do suporte). */
    fun ligarEstoqueFinanceiro() {
        servidor.pedirPlugin(adm, PLUGIN_ESTOQUE_FINANCEIRO)
        servidor.responderPedido(suporte, "oficinaa", PLUGIN_ESTOQUE_FINANCEIRO, aprovar = true)
    }
}
