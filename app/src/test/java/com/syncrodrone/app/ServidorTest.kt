package com.syncrodrone.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regras que não podem quebrar: login, empresas separadas, permissões, OS e auditoria. */
class ServidorTest {

    @Test fun `login aceita o nome da empresa de qualquer jeito e recusa senha errada`() {
        val c = Cenario()
        assertEquals(Papel.ADM, c.servidor.entrar("  OFICINA a ", "ADMIN", "admin123").papel)
        assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "admin", "errada") }
        assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina Z", "admin", "admin123") }
    }

    @Test fun `cada empresa ve so as proprias OS`() {
        val c = Cenario()
        c.servidor.salvarOrdem(c.tec, c.novaOs())
        assertEquals(1, c.servidor.ordens(c.adm).size)
        assertEquals(0, c.servidor.ordens(c.admB).size)
    }

    @Test fun `so o ADM cadastra tecnico e ele precisa de unidade`() {
        val c = Cenario()
        assertThrows(ErroServidor::class.java) { c.servidor.criarTecnico(c.tec, "Novo Tecnico", "novo", "123456", "u1") }
        assertThrows(ErroServidor::class.java) { c.servidor.criarTecnico(c.adm, "Novo Tecnico", "novo", "123456", "") }
        c.servidor.criarTecnico(c.adm, "Novo Tecnico", "novo", "123456", "u2")
        assertEquals("u2", c.servidor.entrar("Oficina A", "novo", "123456").unidadeId)
    }

    @Test fun `OS sem plugin nasce Recebido, numerada e na unidade escolhida`() {
        val c = Cenario()
        val n1 = c.servidor.salvarOrdem(c.tec, c.novaOs())
        val n2 = c.servidor.salvarOrdem(c.tec, c.novaOs(unidadeId = "u2"))
        assertEquals(listOf(1, 2), listOf(n1, n2))
        val os = c.servidor.ordens(c.adm).first { it.numero == 2 }
        assertEquals(StatusOs.Recebido, os.status)
        assertEquals("Norte", os.unidadeNome)
        assertTrue(os.autorizada)
        assertThrows(ErroServidor::class.java) { c.servidor.salvarOrdem(c.tec, c.novaOs(unidadeId = "inexistente")) }
    }

    @Test fun `edicao do tecnico fica pendente e o ADM confirma guardando a versao anterior`() {
        val c = Cenario()
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs())
        val original = c.servidor.ordens(c.tec).first()
        assertTrue(c.servidor.editarOrdem(c.tec, n, original.copy(problema = "Outro problema")))
        var os = c.servidor.ordens(c.adm).first()
        assertTrue(os.pendente)
        assertEquals("Motor falhando", os.problema) // ainda vale o original
        c.servidor.confirmarEdicao(c.adm, n)
        os = c.servidor.ordens(c.adm).first()
        assertFalse(os.pendente)
        assertEquals("Outro problema", os.problema)
        assertEquals(1, os.versoes.size)
        assertEquals("Motor falhando", os.versoes.first().problema)
    }

    @Test fun `status exige observacao e entregar exige servico finalizado`() {
        val c = Cenario()
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs())
        assertThrows(ErroServidor::class.java) { c.servidor.mudarStatus(c.tec, n, StatusOs.EmManutencao, "") }
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "Cliente", "assinatura.png") }
        c.servidor.finalizar(c.tec, n, c.finalizacao())
        c.servidor.entregar(c.tec, n, "Cliente", "assinatura.png")
        assertEquals(StatusOs.Entregue, c.servidor.ordens(c.adm).first().status)
    }

    @Test fun `o que o tecnico faz vira aviso para o ADM, o que o ADM faz nao`() {
        val c = Cenario()
        c.servidor.salvarOrdem(c.tec, c.novaOs())
        val avisos = c.servidor.avisos("oficinaa").size
        assertTrue(avisos > 0)
        c.servidor.salvarOrdem(c.adm, c.novaOs(c.adm, serie = "SN-9"))
        assertEquals(avisos, c.servidor.avisos("oficinaa").size)
    }

    @Test fun `plugin so o ADM pede e so o suporte libera`() {
        val c = Cenario()
        assertThrows(ErroServidor::class.java) { c.servidor.pedirPlugin(c.tec, PLUGIN_ESTOQUE_FINANCEIRO) }
        c.servidor.pedirPlugin(c.adm, PLUGIN_ESTOQUE_FINANCEIRO)
        assertEquals(StatusPlugin.Pendente, c.servidor.statusPlugin("oficinaa", PLUGIN_ESTOQUE_FINANCEIRO))
        assertThrows(ErroServidor::class.java) {
            c.servidor.responderPedido(c.adm, "oficinaa", PLUGIN_ESTOQUE_FINANCEIRO, true)
        }
        c.servidor.responderPedido(c.suporte, "oficinaa", PLUGIN_ESTOQUE_FINANCEIRO, true)
        assertTrue(c.servidor.financeiroAtivo("oficinaa"))
        assertFalse(c.servidor.financeiroAtivo("oficinab"))
    }

    @Test fun `estoque da baixa pela OS e nao deixa usar peca inexistente ou sem saldo`() {
        val c = Cenario()
        c.ligarEstoqueFinanceiro()
        c.servidor.criarItemEstoque(c.adm, "u1", "Motor", 3, 1, 300.0, 500.0)
        assertThrows(ErroServidor::class.java) { c.servidor.salvarOrdem(c.tec, c.novaOs(pecas = listOf(Peca("Helice", 1)))) }
        assertThrows(ErroServidor::class.java) { c.servidor.salvarOrdem(c.tec, c.novaOs(pecas = listOf(Peca("Motor", 4)))) }
        // A unidade Norte não tem o motor
        assertThrows(ErroServidor::class.java) { c.servidor.salvarOrdem(c.tec, c.novaOs(unidadeId = "u2")) }
        c.servidor.salvarOrdem(c.tec, c.novaOs(pecas = listOf(Peca("Motor", 2))))
        assertEquals(1, c.servidor.estoque("oficinaa").first().quantidade)
        assertEquals(-2, c.servidor.movimentos("oficinaa").first { it.tipo == "Saída" }.quantidade)
        // Chegou ao mínimo: aviso de estoque baixo
        assertTrue(c.servidor.avisos("oficinaa").any { it.titulo.startsWith("Estoque baixo") })
    }

    @Test fun `com financeiro a OS espera o orcamento aprovado e a cobranca fecha a conta`() {
        val c = Cenario()
        c.ligarEstoqueFinanceiro()
        c.servidor.criarItemEstoque(c.adm, "u1", "Motor", 5, 1, 300.0, 500.0)
        c.servidor.definirValorHora(c.adm, "u1", 120.0)
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs(pecas = listOf(Peca("Motor", 2))))
        var os = c.servidor.ordens(c.adm).first()
        assertEquals(StatusOs.AguardandoAutorizacao, os.status)
        assertFalse(os.autorizada)
        // Sem aprovação: não vai para manutenção nem finaliza
        assertThrows(ErroServidor::class.java) { c.servidor.mudarStatus(c.tec, n, StatusOs.EmManutencao, "começando") }
        assertThrows(ErroServidor::class.java) { c.servidor.finalizar(c.tec, n, c.finalizacao()) }
        // Técnico não mexe em valores
        assertThrows(ErroServidor::class.java) { c.servidor.definirOrcamento(c.tec, n, 120, 0.0) }

        c.servidor.definirOrcamento(c.adm, n, 120, 40.0)
        c.servidor.aprovarOrcamento(c.adm, n, "João", "WhatsApp")
        os = c.servidor.ordens(c.adm).first()
        assertTrue(os.autorizada)
        assertEquals(StatusOs.EmManutencao, os.status)
        assertEquals(2 * 500.0 + 2 * 120.0 - 40.0, os.orcamento!!.totalAprovado, 0.001)

        // Preço mudou depois da aprovação: a cobrança respeita o aprovado
        val motor = c.servidor.estoque("oficinaa").first()
        c.servidor.definirPrecos(c.adm, motor.id, 300.0, 900.0)
        c.servidor.finalizar(c.tec, n, c.finalizacao(minutos = 90))
        val cob = c.servidor.ordens(c.adm).first().cobranca!!
        assertEquals(1000.0, cob.pecas, 0.001)
        assertEquals(180.0, cob.maoDeObra, 0.001)
        assertEquals(1140.0, cob.total, 0.001)
        assertEquals("Pendente", cob.situacao)

        assertThrows(ErroServidor::class.java) { c.servidor.registrarPagamento(c.adm, n, 5000.0, FormaPagamento.Pix, "") }
        c.servidor.registrarPagamento(c.adm, n, 140.0, FormaPagamento.Pix, "")
        assertEquals("Parcial", c.servidor.ordens(c.adm).first().cobranca!!.situacao)
        c.servidor.registrarPagamento(c.adm, n, 1000.0, FormaPagamento.Dinheiro, "")
        assertEquals("Pago", c.servidor.ordens(c.adm).first().cobranca!!.situacao)
    }

    @Test fun `transferencia de unidade fica no historico e exige motivo`() {
        val c = Cenario()
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs())
        assertThrows(ErroServidor::class.java) { c.servidor.transferirUnidade(c.tec, n, "u2", "") }
        c.servidor.transferirUnidade(c.tec, n, "u2", "Bancada lá")
        val os = c.servidor.ordens(c.adm).first()
        assertEquals("Norte", os.unidadeNome)
        assertNotNull(os.historico.firstOrNull { it.obs.contains("Transferida de Centro para Norte") })
    }

    @Test fun `bloqueado nao entra e sessao some ao sair`() {
        val c = Cenario()
        val t = c.servidor.usuarios("oficinaa").first { it.login == "tec" }
        c.servidor.editarTecnico(c.adm, t.id, t.nome, t.login, "", false, "u1")
        assertThrows(ErroServidor::class.java) { c.tec }
        c.adm
        assertNotNull(c.servidor.sessaoAtual())
        c.servidor.sair()
        assertNull(c.servidor.sessaoAtual())
    }
}
