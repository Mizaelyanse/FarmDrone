package com.syncrodrone.app

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Planilhas (CSV) que o Excel abre direto: separador ";" e vírgula decimal,
 * em UTF-8 com marca de início (para os acentos aparecerem certos).
 */
object Planilha {
    private val dia = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private val diaHora = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

    private fun celula(v: String): String {
        val t = v.replace("\r", " ").replace("\n", " | ")
        return if (t.any { it == ';' || it == '"' }) "\"" + t.replace("\"", "\"\"") + "\"" else t
    }

    private fun numero(v: Double) = "%.2f".format(Locale("pt", "BR"), v)

    private fun montar(cabecalho: List<String>, linhas: List<List<String>>) =
        "\uFEFF" + (listOf(cabecalho) + linhas).joinToString("\r\n") { l -> l.joinToString(";") { celula(it) } } + "\r\n"

    /** Todas as informações das OS (uma linha por OS). */
    fun ordens(lista: List<OrdemServico>): String = montar(
        listOf(
            "Nº", "Entrada", "Unidade", "Cliente", "Telefone", "Aeronave", "Série", "Tipo", "Categoria", "Problema",
            "Peças", "Status", "Registrada por", "Mecânico (entrada)", "Finalizada por", "Mão de obra (h)",
            "Serviço executado", "Teste de voo", "Peças adicionais", "Entregue em", "Retirado por", "Retorno", "Alertas",
        ),
        lista.sortedBy { it.numero }.map { o ->
            val f = o.finalizacao
            listOf(
                "%04d".format(o.numero), dia.format(o.data), o.unidadeNome, o.cliente, o.telefone, o.aeronave, o.serie,
                o.tipo.rotulo, o.categoria, o.problema,
                o.pecas.joinToString(", ") { "${it.quantidade}x ${it.nome}" }, o.status.rotulo,
                o.registradaPorNome, o.tecnicoNome, f?.tecnicoNome ?: "",
                f?.let { numero(it.minutosMaoDeObra / 60.0) } ?: "",
                f?.servicoExecutado ?: "", f?.let { (if (it.testeVoo) "Sim" else "Não") + if (it.testeVooObs.isNotBlank()) " - ${it.testeVooObs}" else "" } ?: "",
                f?.pecasExtras?.joinToString(", ") { "${it.quantidade}x ${it.nome}" } ?: "",
                o.entrega?.let { diaHora.format(it.em) } ?: "", o.entrega?.retiradoPor ?: "",
                if (o.retorno) "Sim" else "", o.alertas.joinToString(" | "),
            )
        },
    )

    /** Financeiro: uma linha por OS com cobrança (valores em reais). */
    fun financeiro(lista: List<OrdemServico>): String = montar(
        listOf(
            "Nº", "Cliente", "Unidade", "Finalizada em", "Mecânico", "Peças (R$)", "Custo das peças (R$)", "Mão de obra (R$)",
            "Desconto (R$)", "Total (R$)", "Recebido (R$)", "Saldo (R$)", "Situação", "Pagamentos",
        ),
        lista.filter { it.cobranca != null }.sortedBy { it.numero }.map { o ->
            val c = o.cobranca!!
            listOf(
                "%04d".format(o.numero), o.cliente, o.unidadeNome, o.finalizacao?.let { diaHora.format(it.assinadaEm) } ?: "",
                o.finalizacao?.tecnicoNome ?: "", numero(c.pecas), numero(c.custoPecas), numero(c.maoDeObra),
                numero(c.desconto), numero(c.total), numero(c.pago), numero(c.saldo), c.situacao,
                c.pagamentos.joinToString(" | ") { "${diaHora.format(it.em)} ${it.forma.rotulo} ${numero(it.valor)}" },
            )
        },
    )
}
