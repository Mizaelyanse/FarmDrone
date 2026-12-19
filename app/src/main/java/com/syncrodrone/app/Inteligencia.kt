package com.syncrodrone.app

import java.util.Calendar
import java.util.TimeZone

/**
 * "Mini inteligência" programada: regras fixas que olham o histórico da
 * empresa e avisam o técnico e o ADM. Sem IA de verdade: previsível e auditável.
 */
object Inteligencia {
    /** Acima disso (dias úteis da entrada até ficar pronto) a OS está atrasada. */
    const val ATRASO_DIAS_UTEIS = 7
    /** Voltar até X dias depois de sair conta como retorno. */
    const val RETORNO_DIAS = 30
    const val MESMO_PROBLEMA_DIAS = 180
    const val MESMA_PECA_DIAS = 90
    /** Mesmo problema em N aeronaves diferentes do mesmo modelo em X dias = padrão da frota. */
    const val FROTA_DIAS = 60
    const val FROTA_MIN_AERONAVES = 3

    private const val DIA = 86_400_000L

    /** Categorias do problema e o que conferir quando ele se repete. */
    val CATEGORIAS: Map<String, List<String>> = linkedMapOf(
        "Motor" to listOf("ESC do mesmo braço", "Cabos e conector do motor", "Rolamento do motor", "Hélice desbalanceada", "Superaquecimento / obstrução"),
        "ESC" to listOf("Motor do mesmo braço (curto)", "Umidade ou oxidação", "Conectores de força", "Firmware do ESC", "Tensão da bateria"),
        "Hélice" to listOf("Fixação e torque", "Desgaste do adaptador", "Balanceamento", "Colisões na operação"),
        "Bateria" to listOf("Ciclos e estufamento", "Conectores de carga", "Carregador", "Temperatura de uso", "Células desbalanceadas"),
        "Bomba / pulverização" to listOf("Filtros", "Mangueiras e conexões", "Sensor de vazão", "Calibração da bomba", "Resíduo de calda"),
        "Bicos / filtros" to listOf("Entupimento por calda", "Pressão de trabalho", "Tipo de bico", "Filtro do tanque"),
        "GPS / RTK" to listOf("Antena e cabo", "Interferência no local", "Calibração da bússola", "Base RTK", "Firmware"),
        "Radar / sensores" to listOf("Sujeira na lente / radar", "Fixação", "Calibração", "Firmware", "Dano por impacto"),
        "Gimbal / câmera" to listOf("Cabo flat", "Motores do gimbal", "Calibração", "Impacto", "Umidade"),
        "Estrutura / queda" to listOf("Trincas nos braços e travas", "Parafusos", "Alinhamento dos motores", "Causa da queda nos logs de voo"),
        "Rádio / controle" to listOf("Antenas", "Interferência", "Link e pareamento", "Firmware", "Bateria do controle"),
        "Software / firmware" to listOf("Versão do firmware", "Calibrações após atualizar", "Logs de voo", "Parâmetros"),
        "Outro" to listOf("Histórico completo da aeronave"),
    )

    /** Categoria usada automaticamente na manutenção preventiva. */
    const val CATEGORIA_PREVENTIVA = "Revisão preventiva"

    /** Regras padrão (cada empresa pode mudar em Configurações → Regras da oficina). */
    val REGRAS_PADRAO get() = RegrasOficina()

    data class Alerta(val titulo: String, val texto: String, val verificar: List<String> = emptyList(), val avisarAdm: Boolean = false) {
        fun resumo() = "$titulo: $texto" + if (verificar.isNotEmpty()) " Verificar: ${verificar.joinToString(", ")}." else ""
    }

    /** Analisa uma OS nova (ainda não salva) contra o histórico da empresa. */
    fun analisar(
        serie: String,
        aeronave: String,
        categoria: String,
        pecas: List<Peca>,
        historico: List<OrdemServico>,
        agora: Long = System.currentTimeMillis(),
        ignorarNumero: Int = -1,
        regras: RegrasOficina = RegrasOficina(),
    ): List<Alerta> {
        if (serie.isBlank()) return emptyList()
        val alertas = mutableListOf<Alerta>()
        val outras = historico.filter { it.numero != ignorarNumero }
        val mesmaAeronave = outras.filter { normalizar(it.serie) == normalizar(serie) }.sortedByDescending { it.data }

        // 1. Retorno: saiu há pouco tempo e voltou
        mesmaAeronave.firstOrNull { saida(it) != null }?.let { ant ->
            val dias = ((agora - saida(ant)!!) / DIA).toInt()
            if (dias in 0..regras.retornoDias) {
                alertas += Alerta(
                    "Retorno",
                    "esta aeronave saiu há $dias dia(s) (OS nº %04d, ${ant.categoria.ifBlank { ant.tipo.rotulo }}). Possível garantia ou retrabalho."
                        .format(ant.numero),
                    avisarAdm = true,
                )
            }
        }

        // 2. Mesmo problema na mesma aeronave
        if (categoria.isNotBlank() && categoria != CATEGORIA_PREVENTIVA) {
            val repetidas = mesmaAeronave.filter { it.categoria == categoria && agora - it.data <= MESMO_PROBLEMA_DIAS * DIA }
            if (repetidas.isNotEmpty()) {
                alertas += Alerta(
                    "Mesmo problema",
                    "\"$categoria\" já apareceu ${repetidas.size} vez(es) nesta aeronave (OS nº " +
                        repetidas.joinToString(", ") { "%04d".format(it.numero) } + "). Pode ser outra a causa.",
                    regras.categorias[categoria] ?: CATEGORIAS[categoria] ?: emptyList(),
                    avisarAdm = true,
                )
            }
        }

        // 3. Mesma peça trocada de novo
        pecas.filter { it.nome.isNotBlank() }.forEach { p ->
            val antes = mesmaAeronave.filter { o ->
                agora - o.data <= MESMA_PECA_DIAS * DIA &&
                    (o.pecas + (o.finalizacao?.pecasExtras ?: emptyList())).any { normalizar(it.nome) == normalizar(p.nome) }
            }
            if (antes.isNotEmpty()) {
                alertas += Alerta(
                    "Mesma peça",
                    "\"${p.nome}\" já foi trocada nesta aeronave nos últimos $MESMA_PECA_DIAS dias (OS nº " +
                        antes.joinToString(", ") { "%04d".format(it.numero) } + "). Verifique o que está danificando a peça.",
                    avisarAdm = true,
                )
            }
        }

        // 4. Padrão da frota: mesmo problema em vários drones do mesmo modelo
        if (categoria.isNotBlank() && categoria != CATEGORIA_PREVENTIVA && aeronave.isNotBlank()) {
            val doModelo = outras.filter {
                normalizar(it.aeronave) == normalizar(aeronave) && it.categoria == categoria && agora - it.data <= FROTA_DIAS * DIA
            }
            val series = (doModelo.map { normalizar(it.serie) } + normalizar(serie)).distinct()
            if (series.size >= FROTA_MIN_AERONAVES) {
                alertas += Alerta(
                    "Padrão da frota",
                    "\"$categoria\" em ${series.size} aeronaves $aeronave nos últimos $FROTA_DIAS dias. Pode ser defeito do modelo ou de lote.",
                    avisarAdm = true,
                )
            }
        }
        return alertas
    }

    /** Quando a aeronave saiu da oficina (entrega; se não houver, quando ficou pronta). */
    private fun saida(o: OrdemServico) = o.entrega?.em ?: o.finalizacao?.assinadaEm

    /** Dias úteis (seg–sex) entre duas datas. */
    fun diasUteis(de: Long, ate: Long): Int {
        if (ate <= de) return 0
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = de }
        var n = 0
        while (c.timeInMillis + DIA <= ate + 1) {
            c.add(Calendar.DAY_OF_MONTH, 1)
            val d = c.get(Calendar.DAY_OF_WEEK)
            if (d != Calendar.SATURDAY && d != Calendar.SUNDAY) n++
        }
        return n
    }

    /** Dias úteis da entrada até ficar pronta (ou até agora, se ainda não ficou). */
    fun diasNaOficina(o: OrdemServico, agora: Long = System.currentTimeMillis()) =
        diasUteis(o.data, o.finalizacao?.assinadaEm ?: agora)

    fun atrasada(o: OrdemServico, agora: Long = System.currentTimeMillis(), prazo: Int = ATRASO_DIAS_UTEIS) =
        diasNaOficina(o, agora) > prazo

    /** Tempo (em dias) que a OS passou em cada status, a partir do histórico. */
    fun diasPorStatus(o: OrdemServico, agora: Long = System.currentTimeMillis()): Map<StatusOs, Double> {
        val ev = o.historico.sortedBy { it.em }
        if (ev.isEmpty()) return emptyMap()
        val fim = o.entrega?.em ?: agora
        val r = mutableMapOf<StatusOs, Double>()
        ev.forEachIndexed { i, e ->
            if (e.status == StatusOs.Entregue) return@forEachIndexed
            val ate = if (i + 1 < ev.size) ev[i + 1].em else fim
            r[e.status] = (r[e.status] ?: 0.0) + (ate - e.em).coerceAtLeast(0) / DIA.toDouble()
        }
        return r
    }

    /** Por que uma OS atrasou: falta de peça ou demora operacional (status onde mais ficou parada). */
    fun causaAtraso(o: OrdemServico, agora: Long = System.currentTimeMillis()): String {
        val t = diasPorStatus(o, agora).filterKeys { it != StatusOs.Pronto && it != StatusOs.Entregue }
        val maior = t.maxByOrNull { it.value }?.key ?: return "Demora operacional"
        return if (maior == StatusOs.AguardandoPeca) "Falta de peça" else "Demora operacional"
    }
}

/** Regras que cada oficina ajusta (o ADM edita em Configurações → Regras da oficina). */
data class RegrasOficina(
    val prazoAtraso: Int = Inteligencia.ATRASO_DIAS_UTEIS,
    val retornoDias: Int = Inteligencia.RETORNO_DIAS,
    val categorias: Map<String, List<String>> = Inteligencia.CATEGORIAS,
    val checklist: List<String> = CHECKLIST_PREVENTIVA,
)

/** Regras da empresa logada, disponíveis para todas as telas. */
val LocalRegras = androidx.compose.runtime.staticCompositionLocalOf { RegrasOficina() }
