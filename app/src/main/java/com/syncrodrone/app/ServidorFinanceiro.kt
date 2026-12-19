package com.syncrodrone.app

import org.json.JSONObject

/* Plugin Financeiro (vem com o Estoque): valor da hora, orçamento, aprovação e cobrança. */

fun Servidor.financeiroAtivo(empresa: String) = pluginAtivo(empresa, PLUGIN_ESTOQUE_FINANCEIRO)

/** Valor da hora de mão de obra da unidade. */
fun Servidor.valorHora(empresa: String, unidadeId: String): Double =
    JSONObject((dados.texto(K_VALOR_HORA + empresa) ?: "{}")).optDouble(unidadeId, 0.0)

fun Servidor.definirValorHora(s: Sessao, unidadeId: String, valor: Double) {
    exigeAdm(s)
    exigeEstoque(s)
    if (valor <= 0) throw ErroServidor("Informe o valor da hora.")
    val o = JSONObject((dados.texto(K_VALOR_HORA + s.empresa) ?: "{}")).put(unidadeId, valor)
    dados.gravar(K_VALOR_HORA + s.empresa to o.toString())
    auditar(s, "Alterou o valor da hora de ${unidade(s.empresa, unidadeId)?.nome} para ${reais(valor)}")
}

/** Peças da OS com o preço atual do estoque da unidade (o orçamento se monta sozinho). */
fun Servidor.precificar(empresa: String, unidadeId: String, pecas: List<Peca>): List<ItemValor> {
    val itens = estoqueDaUnidade(empresa, unidadeId)
    return pecas.map { p ->
        val i = itens.firstOrNull { normalizar(it.nome) == normalizar(p.nome) }
        ItemValor(p.nome, p.quantidade, i?.preco ?: 0.0, i?.custo ?: 0.0)
    }
}

fun Servidor.definirOrcamento(s: Sessao, numero: Int, minutos: Int, desconto: Double) {
    exigeAdm(s)
    if (minutos <= 0) throw ErroServidor("Informe as horas estimadas de mão de obra.")
    if (desconto < 0) throw ErroServidor("Desconto inválido.")
    atualizar(s, numero) {
        if (it.orcamento?.aprovado == true) throw ErroServidor("O orçamento já foi aprovado.")
        it.copy(orcamento = (it.orcamento ?: Orcamento()).copy(minutosEstimados = minutos, desconto = desconto, recusadoEm = 0, recusadoMotivo = ""))
    }
    auditar(s, "Montou o orçamento (${formatarHoras(minutos)} de mão de obra)", numero)
}

fun Servidor.marcarOrcamentoEnviado(s: Sessao, numero: Int) {
    exigeAdm(s)
    atualizar(s, numero) {
        it.copy(
            orcamento = (it.orcamento ?: Orcamento()).copy(enviadoEm = agora()),
            historico = it.historico + EventoStatus(it.status, "Orçamento enviado ao cliente", s.nome, agora()),
        )
    }
    auditar(s, "Marcou o orçamento como enviado ao cliente", numero)
}

/** Cliente aprovou: valores congelados e a OS fica autorizada para manutenção. */
fun Servidor.aprovarOrcamento(s: Sessao, numero: Int, nome: String, via: String) {
    exigeAdm(s)
    if (nome.isBlank()) throw ErroServidor("Informe quem aprovou.")
    if (via.isBlank()) throw ErroServidor("Informe por onde o cliente aprovou.")
    atualizar(s, numero) {
        val orc = it.orcamento ?: throw ErroServidor("Monte o orçamento antes.")
        if (orc.minutosEstimados <= 0) throw ErroServidor("Informe as horas estimadas antes de aprovar.")
        it.copy(
            autorizada = true,
            status = StatusOs.EmManutencao,
            orcamento = orc.copy(
                aprovadoPor = nome.trim(), aprovadoVia = via, aprovadoEm = agora(), registradoPor = s.nome,
                itensAprovados = precificar(s.empresa, it.unidadeId, it.pecas),
                valorHoraAprovado = valorHora(s.empresa, it.unidadeId),
                recusadoEm = 0, recusadoMotivo = "",
            ),
            historico = it.historico + EventoStatus(
                StatusOs.EmManutencao, "Orçamento aprovado por ${nome.trim()} ($via). Manutenção autorizada.", s.nome, agora(),
            ),
        )
    }
    auditar(s, "Registrou a aprovação do orçamento por ${nome.trim()} ($via)", numero)
}

fun Servidor.recusarOrcamento(s: Sessao, numero: Int, motivo: String) {
    exigeAdm(s)
    if (motivo.isBlank()) throw ErroServidor("Informe o motivo da recusa.")
    atualizar(s, numero) {
        it.copy(
            orcamento = (it.orcamento ?: Orcamento()).copy(recusadoMotivo = motivo.trim(), recusadoEm = agora()),
            historico = it.historico + EventoStatus(it.status, "Orçamento recusado: ${motivo.trim()}", s.nome, agora()),
        )
    }
    auditar(s, "Registrou a recusa do orçamento: ${motivo.trim()}", numero)
}

/** ADM lança um pagamento (pode ser parcial). */
fun Servidor.registrarPagamento(s: Sessao, numero: Int, valor: Double, forma: FormaPagamento, obs: String) {
    exigeAdm(s)
    if (valor <= 0) throw ErroServidor("Informe o valor recebido.")
    atualizar(s, numero) {
        val c = it.cobranca ?: throw ErroServidor("A cobrança aparece quando o serviço é finalizado.")
        if (valor > c.saldo + 0.005) throw ErroServidor("Valor maior que o saldo (${reais(c.saldo)}).")
        it.copy(cobranca = c.copy(pagamentos = c.pagamentos + Pagamento(valor, forma, agora(), s.nome, obs.trim())))
    }
    auditar(s, "Registrou pagamento de ${reais(valor)} (${forma.rotulo})", numero)
}

/** Congela os valores reais ao finalizar (preço do orçamento aprovado quando houver). */
internal fun Servidor.montarCobranca(s: Sessao, os: OrdemServico, f: Finalizacao): Cobranca {
    val aprovados = os.orcamento?.itensAprovados ?: emptyList()
    val atuais = precificar(s.empresa, os.unidadeId, os.pecas + f.pecasExtras)
    val itens = atuais.map { a ->
        aprovados.firstOrNull { normalizar(it.nome) == normalizar(a.nome) }?.let { a.copy(preco = it.preco, custo = it.custo) } ?: a
    }
    val hora = os.orcamento?.valorHoraAprovado?.takeIf { it > 0 } ?: valorHora(s.empresa, os.unidadeId)
    return Cobranca(itens, hora, f.minutosMaoDeObra, os.orcamento?.desconto ?: 0.0)
}
