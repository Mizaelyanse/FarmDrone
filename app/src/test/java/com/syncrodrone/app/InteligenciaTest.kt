package com.syncrodrone.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Alertas automáticos, dias úteis e dinheiro. */
class InteligenciaTest {
    private val dia = 86_400_000L

    private fun data(ano: Int, mes: Int, d: Int) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(ano, mes - 1, d)
    }.timeInMillis

    private fun os(numero: Int, data: Long, serie: String, categoria: String, pecas: List<Peca>, saiu: Long? = null, modelo: String = "T40") =
        OrdemServico(
            numero = numero, data = data, aeronave = modelo, cliente = "C", tipo = TipoManutencao.Corretiva, problema = "p",
            pecas = pecas, tecnicoId = "t", tecnicoNome = "T", registradaPorNome = "T", assinadaEm = data,
            serie = serie, categoria = categoria,
            entrega = saiu?.let { Entrega("C", "a.png", it, "T") },
        )

    @Test fun `dias uteis pulam sabado e domingo`() {
        // Segunda 07/12/2026 até a segunda seguinte: 5 dias úteis
        assertEquals(5, Inteligencia.diasUteis(data(2026, 12, 7), data(2026, 12, 14)))
        // Sexta até segunda: 1 dia útil
        assertEquals(1, Inteligencia.diasUteis(data(2026, 12, 11), data(2026, 12, 14)))
    }

    @Test fun `atraso acima de 7 dias uteis`() {
        val entrada = data(2026, 12, 1)
        val o = os(1, entrada, "A", "Motor", emptyList())
        assertTrue(!Inteligencia.atrasada(o, entrada + 9 * dia)) // 7 dias úteis
        assertTrue(Inteligencia.atrasada(o, entrada + 13 * dia))
    }

    @Test fun `retorno, mesmo problema e mesma peca`() {
        val agora = data(2026, 12, 20)
        val anterior = os(1, agora - 20 * dia, "SN1", "Motor", listOf(Peca("Motor M2", 1)), saiu = agora - 10 * dia)
        val alertas = Inteligencia.analisar("SN1", "T40", "Motor", listOf(Peca("motor m2", 1)), listOf(anterior), agora)
        val titulos = alertas.map { it.titulo }
        assertTrue("Retorno" in titulos)
        assertTrue("Mesmo problema" in titulos)
        assertTrue("Mesma peça" in titulos)
        assertTrue(alertas.first { it.titulo == "Mesmo problema" }.verificar.isNotEmpty())
        // Outra aeronave: nada
        assertTrue(Inteligencia.analisar("SN2", "T40", "Hélice", emptyList(), listOf(anterior), agora).isEmpty())
    }

    @Test fun `padrao da frota com tres aeronaves do mesmo modelo`() {
        val agora = data(2026, 12, 20)
        val hist = listOf(
            os(1, agora - 30 * dia, "X1", "ESC", emptyList(), modelo = "P100"),
            os(2, agora - 20 * dia, "X2", "ESC", emptyList(), modelo = "P100"),
        )
        val alertas = Inteligencia.analisar("X3", "P100", "ESC", emptyList(), hist, agora)
        assertTrue(alertas.any { it.titulo == "Padrão da frota" })
        assertTrue(Inteligencia.analisar("X3", "P100", "Motor", emptyList(), hist, agora).none { it.titulo == "Padrão da frota" })
    }

    @Test fun `ler valores em reais`() {
        assertEquals(1234.5, lerReais("1.234,50")!!, 0.0001)
        assertEquals(12.3, lerReais("12,3")!!, 0.0001)
        assertEquals(99.9, lerReais("R$ 99.9")!!, 0.0001)
        assertNull(lerReais(""))
        assertNull(lerReais("abc"))
    }

    @Test fun `cobranca calcula total, saldo e situacao`() {
        val c = Cobranca(listOf(ItemValor("Motor", 2, 500.0, 300.0)), 120.0, 90, 40.0)
        assertEquals(1140.0, c.total, 0.001)
        assertEquals(400.0, c.pecas - c.custoPecas, 0.001)
        assertEquals("Pendente", c.situacao)
        val paga = c.copy(pagamentos = listOf(Pagamento(1140.0, FormaPagamento.Pix, 0, "A", "")))
        assertEquals("Pago", paga.situacao)
        assertEquals(0.0, paga.saldo, 0.001)
    }

    @Test fun `normalizar ignora acento, espaco e maiuscula`() {
        assertEquals("oficinasaojoao", normalizar("  Oficina São João "))
    }
}

class AvaliacaoTest {
    private val dia = 86_400_000L
    private val agora = 1_800_000_000_000L

    @org.junit.Test fun `pede depois de 5 OS entregues`() {
        org.junit.Assert.assertTrue(Avaliacao.devePedir(agora, agora, 0, 5))
        org.junit.Assert.assertFalse(Avaliacao.devePedir(agora, agora, 0, 4))
    }

    @org.junit.Test fun `pede depois de 7 dias de uso com uma OS entregue`() {
        org.junit.Assert.assertTrue(Avaliacao.devePedir(agora, agora - 7 * dia, 0, 1))
        org.junit.Assert.assertFalse(Avaliacao.devePedir(agora, agora - 7 * dia, 0, 0))
        org.junit.Assert.assertFalse(Avaliacao.devePedir(agora, agora - 6 * dia, 0, 1))
    }

    @org.junit.Test fun `nao pede de novo antes de 120 dias`() {
        org.junit.Assert.assertFalse(Avaliacao.devePedir(agora, agora - 300 * dia, agora - 30 * dia, 50))
        org.junit.Assert.assertTrue(Avaliacao.devePedir(agora, agora - 300 * dia, agora - 121 * dia, 50))
    }
}

class PlanilhaTest {
    @org.junit.Test fun `planilha abre no Excel com acentos, ponto e virgula e virgula decimal`() {
        val os = OrdemServico(
            7, 0, "DJI T40", "Fazenda; Boa \"Vista\"", TipoManutencao.Corretiva, "Motor\nquente", listOf(Peca("Motor", 2)),
            "t", "Técnico", "Técnico", 0, serie = "S1",
            cobranca = Cobranca(listOf(ItemValor("Motor", 2, 500.5, 300.0)), 120.0, 90, 0.0),
        )
        val csv = Planilha.ordens(listOf(os))
        org.junit.Assert.assertTrue(csv.startsWith("\uFEFFNº;Entrada;"))
        org.junit.Assert.assertTrue(csv.contains("0007;"))
        org.junit.Assert.assertTrue(csv.contains("\"Fazenda; Boa \"\"Vista\"\"\""))
        org.junit.Assert.assertTrue(csv.contains("Motor | quente"))
        val fin = Planilha.financeiro(listOf(os))
        org.junit.Assert.assertTrue(fin.contains(";1001,00;")) // peças 2 x 500,50
        org.junit.Assert.assertTrue(fin.contains(";180,00;"))  // 1,5 h x 120
        org.junit.Assert.assertEquals(2, fin.trim().lines().size)
    }
}
