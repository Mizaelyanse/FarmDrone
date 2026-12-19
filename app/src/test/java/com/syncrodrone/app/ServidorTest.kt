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
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "João Cliente", "assinatura.png", "529.982.247-25") }
        c.servidor.finalizar(c.tec, n, c.finalizacao())
        c.servidor.entregar(c.tec, n, "João Cliente", "assinatura.png", "529.982.247-25")
        assertEquals(StatusOs.Entregue, c.servidor.ordens(c.adm).first().status)
        // Entregue vira só registro: não se edita mais
        val os = c.servidor.ordens(c.adm).first()
        assertThrows(ErroServidor::class.java) { c.servidor.editarOrdem(c.adm, n, os.copy(cliente = "Outro")) }
    }

    @Test fun `retirada exige CPF valido e, por terceiro, o nome e CPF do proprietario`() {
        val c = Cenario()
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs())
        c.servidor.finalizar(c.tec, n, c.finalizacao())
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "João Cliente", "a.png", "111.111.111-11") }
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "João Cliente", "a.png", "529.982.247-24") }
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "João", "a.png", "529.982.247-25") }
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "João Cliente", "", "529.982.247-25") }
        // Terceiro: falta o proprietário / CPF igual
        assertThrows(ErroServidor::class.java) { c.servidor.entregar(c.tec, n, "Pedro Motorista", "a.png", "529.982.247-25", true, "", "") }
        assertThrows(ErroServidor::class.java) {
            c.servidor.entregar(c.tec, n, "Pedro Motorista", "a.png", "529.982.247-25", true, "Maria Dona", "52998224725")
        }
        c.servidor.entregar(c.tec, n, "Pedro Motorista", "a.png", "529.982.247-25", true, "Maria Dona", "111.444.777-35")
        val e = c.servidor.ordens(c.adm).first().entrega!!
        assertTrue(e.terceiro)
        assertEquals("52998224725", e.cpf)
        assertEquals("Maria Dona", e.proprietarioNome)
        assertEquals("11144477735", e.cpfProprietario)
        assertEquals("111.444.777-35", formatarCpf(e.cpfProprietario))
        assertEquals("111.***.***-35", mascararCpf(e.cpfProprietario)) // como sai no PDF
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

    @Test fun `ADM troca o nome da empresa e o proprio nome, tecnico nao`() {
        val c = Cenario()
        val s = c.servidor.renomearEmpresa(c.adm, "Agro Drones Centro")
        assertEquals("Agro Drones Centro", s.empresaNome)
        assertEquals("Agro Drones Centro", c.servidor.entrar("agro drones centro", "admin", "admin123").empresaNome)
        c.servidor.entrar("Oficina A", "admin", "admin123") // o código antigo continua valendo
        assertThrows(ErroServidor::class.java) { c.servidor.renomearEmpresa(c.adm, "Oficina B") }
        assertThrows(ErroServidor::class.java) { c.servidor.renomearEmpresa(c.tec, "Qualquer Nome") }
        assertEquals("Ana Souza", c.servidor.mudarMeuNome(c.adm, "Ana Souza").nome)
        assertEquals("Ana Souza", c.adm.nome)
        assertThrows(ErroServidor::class.java) { c.servidor.mudarMeuNome(c.adm, "Ana") }
        assertThrows(ErroServidor::class.java) { c.servidor.mudarMeuNome(c.tec, "Tiago Novo") }
    }
}

/** Limite de tentativas de senha e troca de senha. */
class SenhaTest {
    @Test fun `4 erros esperam 1 minuto, mais 2 travam, e so o ADM destrava`() {
        val c = Cenario()
        repeat(3) { assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "errada") } }
        val quarta = assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "errada") }
        assertTrue(quarta.message!!.contains("aguarde 1 minuto"))
        // Durante a espera, nem a senha certa entra
        assertTrue(assertThrows(ErroServidor::class.java) { c.tec }.message!!.contains("Aguarde"))
        // Passou o minuto (simulado): mais 2 erros travam
        val t = c.servidor.usuarios("oficinaa").first { it.login == "tec" }
        c.servidor.salvarUsuarios("oficinaa", c.servidor.usuarios("oficinaa").map { if (it.id == t.id) it.copy(esperaAte = 0) else it })
        assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "errada") }
        val ultima = assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "errada") }
        assertTrue(ultima.message!!.contains("travado"))
        assertTrue(assertThrows(ErroServidor::class.java) { c.tec }.message!!.contains("travado"))
        assertTrue(c.servidor.avisos("oficinaa").any { it.titulo.startsWith("Usuário travado") })
        // Técnico não destrava; ADM destrava
        assertThrows(ErroServidor::class.java) { c.servidor.destravar(c.admB, t.id) }
        c.servidor.destravar(c.adm, t.id)
        assertEquals(Papel.TECNICO, c.tec.papel)
    }

    @Test fun `assinatura conta as mesmas tentativas`() {
        val c = Cenario()
        val adm = c.adm
        val t = c.servidor.usuarios("oficinaa").first { it.login == "tec" }
        repeat(3) { assertEquals("Senha incorreta.", c.servidor.assinar(adm, t.id, "x")) }
        assertTrue(c.servidor.assinar(adm, t.id, "x")!!.contains("aguarde"))
        assertNotNull(c.servidor.assinar(adm, t.id, "tec123")) // ainda na espera
    }

    @Test fun `ADM travado so o suporte destrava`() {
        val c = Cenario()
        val a = c.servidor.usuarios("oficinaa").first { it.login == "admin" }
        c.servidor.salvarUsuarios("oficinaa", c.servidor.usuarios("oficinaa").map { if (it.id == a.id) it.copy(travado = true) else it })
        assertThrows(ErroServidor::class.java) { c.adm }
        assertEquals(listOf(a.id), c.servidor.admsTravados().map { it.id })
        c.servidor.destravarAdm(c.suporte, "oficinaa", a.id)
        assertEquals(Papel.ADM, c.adm.papel)
    }

    @Test fun `trocar a propria senha exige a atual`() {
        val c = Cenario()
        val s = c.tec
        assertThrows(ErroServidor::class.java) { c.servidor.trocarMinhaSenha(s, "errada", "nova123", "nova123") }
        assertThrows(ErroServidor::class.java) { c.servidor.trocarMinhaSenha(s, "tec123", "nova123", "outra12") }
        c.servidor.trocarMinhaSenha(s, "tec123", "nova123", "nova123")
        assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "tec123") }
        assertEquals(Papel.TECNICO, c.servidor.entrar("Oficina A", "tec", "nova123").papel)
    }
}

/** Pedido de exclusão de conta (LGPD) e política de privacidade. */
class PrivacidadeTest {
    @Test fun `pedido de exclusao vai ao suporte, que conclui sem apagar as OS`() {
        val c = Cenario()
        val n = c.servidor.salvarOrdem(c.tec, c.novaOs())
        val tec = c.tec
        assertThrows(ErroServidor::class.java) { c.servidor.pedirExclusaoConta(tec, "", "") }
        c.servidor.pedirExclusaoConta(tec, "tiago@email.com", "Saí da empresa")
        assertThrows(ErroServidor::class.java) { c.servidor.pedirExclusaoConta(tec, "tiago@email.com", "") } // duplicado
        assertTrue(c.servidor.avisos(EMPRESA_SUPORTE).any { it.titulo == "Pedido de exclusão de conta" })
        val p = c.servidor.pedidosExclusao().single()
        assertThrows(ErroServidor::class.java) { c.servidor.concluirExclusao(c.adm, p.id) } // só o suporte
        c.servidor.concluirExclusao(c.suporte, p.id)
        assertThrows(ErroServidor::class.java) { c.tec } // não entra mais
        val u = c.servidor.usuarios("oficinaa").first { it.id == tec.usuarioId }
        assertTrue(u.excluido)
        assertFalse(u.login == "tec")
        assertEquals("", c.servidor.pedidosExclusao().single().contato) // contato apagado
        assertEquals("Tiago Tecnico", c.servidor.ordens(c.adm).first { it.numero == n }.tecnicoNome) // OS continua
        assertTrue(c.servidor.assinantes(c.adm).none { it.id == tec.usuarioId })
    }

    @Test fun `politica do app e a mesma do repositorio`() {
        val raiz = java.io.File("..").canonicalFile
        val doRepo = java.io.File(raiz, "PRIVACIDADE.md").readText()
        val doApp = java.io.File(raiz, "app/src/main/res/raw/privacidade.md").readText()
        assertEquals("Copie PRIVACIDADE.md para app/src/main/res/raw/privacidade.md", doRepo, doApp)
    }
}

/** Ajudas de preenchimento. */
class PreenchimentoTest {
    @Test fun `serie conhecida traz a ultima OS e pecas usadas vem padronizadas`() {
        val c = Cenario()
        c.servidor.salvarOrdem(c.tec, c.novaOs(serie = "ABC-1", pecas = listOf(Peca("Hélice 54 pol", 2))))
        c.servidor.salvarOrdem(c.tec, c.novaOs(serie = "XYZ-9", pecas = listOf(Peca("helice 54 pol", 1), Peca("Motor", 1))))
        c.servidor.salvarOrdem(c.tec, c.novaOs(serie = "XYZ-10", pecas = listOf(Peca("Hélice 54 pol", 1))))
        assertEquals("ABC-1", c.servidor.ultimaDaSerie(c.tec, " abc-1 ")!!.serie)
        assertNull(c.servidor.ultimaDaSerie(c.tec, "NAO-EXISTE"))
        val pecas = c.servidor.pecasUsadas(c.tec)
        assertEquals(listOf("Hélice 54 pol", "Motor"), pecas) // mesma peça escrita de jeitos diferentes conta uma vez
    }
}

/** Regras da oficina ajustadas pelo ADM. */
class RegrasTest {
    @Test fun `ADM ajusta prazos, categorias e checklist e os alertas seguem as regras`() {
        val c = Cenario()
        assertEquals(Inteligencia.ATRASO_DIAS_UTEIS, c.servidor.regras("oficinaa").prazoAtraso)
        assertThrows(ErroServidor::class.java) { c.servidor.salvarRegras(c.tec, RegrasOficina(prazoAtraso = 3)) }
        assertThrows(ErroServidor::class.java) { c.servidor.salvarRegras(c.adm, RegrasOficina(prazoAtraso = 0)) }
        assertThrows(ErroServidor::class.java) { c.servidor.salvarRegras(c.adm, RegrasOficina(checklist = listOf(" "))) }
        c.servidor.salvarRegras(
            c.adm,
            RegrasOficina(prazoAtraso = 3, retornoDias = 5, categorias = linkedMapOf("Bico" to listOf("Filtro")), checklist = listOf("Asas")),
        )
        val r = c.servidor.regras("oficinaa")
        assertEquals(3, r.prazoAtraso)
        assertEquals(listOf("Bico"), r.categorias.keys.toList())
        assertEquals(listOf("Asas"), r.checklist)
        assertEquals(RegrasOficina(), c.servidor.regras("oficinab")) // outra empresa não muda

        // Retorno de 5 dias: aeronave que saiu há 10 dias não é retorno
        val agora = System.currentTimeMillis()
        val saiu = OrdemServico(
            1, agora - 15 * 86_400_000L, "T40", "C", TipoManutencao.Corretiva, "p", emptyList(), "t", "T", "T", 0,
            serie = "S1", categoria = "Bico", entrega = Entrega("C", "a.png", agora - 10 * 86_400_000L, "T"),
        )
        val alertas = Inteligencia.analisar("S1", "T40", "Bico", emptyList(), listOf(saiu), agora, regras = r)
        assertTrue(alertas.none { it.titulo == "Retorno" })
        assertEquals(listOf("Filtro"), alertas.first { it.titulo == "Mesmo problema" }.verificar)
    }
}

/** Auditoria: tudo vira registro, só o ADM consulta e a busca acha por pessoa e OS. */
class AuditoriaTest {
    @Test fun `acoes ficam registradas com quem fez e so o ADM consulta`() {
        val c = Cenario()
        val tec = c.tec
        val n = c.servidor.salvarOrdem(tec, c.novaOs(tec))
        c.servidor.mudarStatus(tec, n, StatusOs.EmDiagnostico, "Abrindo o drone")
        assertThrows(ErroServidor::class.java) { c.servidor.entrar("Oficina A", "tec", "errada") }
        val adm = c.adm
        val lista = c.servidor.auditoria(adm)
        assertTrue(lista.any { it.porNome == "Tiago Tecnico" && it.os == n && it.acao.startsWith("Registrou a OS") })
        assertTrue(lista.any { it.porNome == "Tiago Tecnico" && it.acao.contains("Em diagnóstico") })
        assertTrue(lista.any { it.acao.startsWith("Tentativa de entrar com senha errada") })
        assertEquals("Entrou no app", lista.first().acao) // mais novo primeiro
        assertTrue(filtrarAuditoria(lista, "tiago diagnostico").isNotEmpty())
        assertEquals(lista.count { it.os == n }, filtrarAuditoria(lista, "%04d".format(n)).size)
        assertThrows(ErroServidor::class.java) { c.servidor.auditoria(tec) }
        // Outra empresa não vê nada disso
        assertTrue(c.servidor.auditoria(c.servidor.entrar("Oficina B", "admin", "b12345")).none { it.porNome == "Tiago Tecnico" })
    }
}
