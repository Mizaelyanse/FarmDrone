package com.syncrodrone.app

import android.content.Context
import java.util.UUID
import org.json.JSONObject

/* Dados de exemplo do modo de teste: empresas, unidades, equipe e um ano de OS. */

/** Contas de demonstração do modo de teste (no lugar do painel do suporte). */
internal fun Servidor.semear(ctx: Context?) {
    val empresas = JSONObject()
    fun empresa(nome: String, unidades: List<String>, vararg pessoas: Triple<String, String, Papel>, senhas: List<String>, unidadeDe: List<Int>) {
        val cod = normalizar(nome)
        empresas.put(cod, JSONObject().put("nome", nome).put("ativa", true))
        val us = unidades.mapIndexed { i, n -> Unidade("u${i + 1}", n) }
        gravarUnidades(cod, us)
        salvarUsuarios(
            cod,
            pessoas.mapIndexed { i, (login, nomeCompleto, papel) ->
                val (sal, hash) = gerarHash(senhas[i])
                Usuario(
                    UUID.randomUUID().toString(), cod, login, nomeCompleto, papel, true, sal, hash,
                    if (unidadeDe[i] >= 0) us[unidadeDe[i]].id else "",
                )
            },
        )
    }
    empresa(
        "Oficina Demo", listOf("Ribeirão Preto", "Uberaba"),
        Triple("admin", "Administrador Demo", Papel.ADM),
        Triple("carlos", "Carlos Souza", Papel.TECNICO),
        Triple("marcos", "Marcos Lima", Papel.TECNICO),
        senhas = listOf("admin123", "carlos123", "marcos123"),
        unidadeDe = listOf(-1, 0, 1),
    )
    empresa(
        "Outra Oficina", listOf("Matriz"),
        Triple("admin", "Administrador Outra", Papel.ADM),
        senhas = listOf("outra123"),
        unidadeDe = listOf(-1),
    )
    // Nós (suporte SYNCRONAG): aprova os plugins. Depois isso vai para o painel web.
    empresa(
        "SYNCRONAG", emptyList(),
        Triple("suporte", "Suporte SYNCRONAG", Papel.SUPORTE),
        senhas = listOf("syncro123"),
        unidadeDe = listOf(-1),
    )
    dados.gravar(K_EMPRESAS to empresas.toString())
    semearOrdens(empresas.getJSONObject("oficinademo").getString("nome"), ctx)
    logoExemplo("oficinademo", ctx)
}

/**
 * 30 OS de exemplo ao longo de um ano, nas duas unidades, para ver as pastas,
 * os gráficos e os alertas funcionando. Sempre as mesmas (sorteio com semente fixa).
 */
internal fun Servidor.semearOrdens(nomeEmpresa: String, ctx: Context?) {
    val emp = "oficinademo"
    val pessoas = usuarios(emp)
    val carlos = pessoas.first { it.login == "carlos" }
    val marcos = pessoas.first { it.login == "marcos" }
    val uns = unidades(emp)
    val rp = uns.first { it.id == "u1" }
    val ub = uns.first { it.id == "u2" }
    val s = Sessao(emp, nomeEmpresa, carlos.id, carlos.login, carlos.nome, Papel.TECNICO, rp.id)
    val h = 3_600_000L
    val d = 24 * h
    val agora = System.currentTimeMillis()
    fun meiaNoite(t: Long) = t - Math.floorMod(t, d)
    val rnd = java.util.Random(7)

    data class Aero(val cliente: String, val fone: String, val modelo: String, val serie: String)
    val frota = listOf(
        Aero("Sítio Santa Luzia", "(16) 99812-3344", "DJI Agras T30", "0TX88A21"),
        Aero("Agropecuária Rio Verde", "(34) 99701-2020", "XAG P100", "7781XP"),
        Aero("Fazenda Boa Vista", "(16) 99123-4567", "DJI Agras T40", "1581F45"),
        Aero("Cooperativa Vale", "(17) 98888-1212", "DJI Mavic 3M", "M3M-5521"),
        Aero("Fazenda São Jorge", "(34) 99230-1188", "XAG P100", "7790XP"),
        Aero("Grupo Cana Forte", "(16) 98120-4433", "XAG P100", "7802XP"),
        Aero("Fazenda Santa Rita", "(34) 99877-6655", "DJI Agras T40", "1592A07"),
        Aero("Sítio Bela Vista", "(16) 99654-2210", "DJI Agras T50", "T50-0311"),
        Aero("Agro Horizonte", "(17) 99701-5544", "DJI Agras T30", "0TX91B02"),
        Aero("Fazenda Água Limpa", "(34) 99112-0099", "DJI Agras T50", "T50-0420"),
    )
    val pecaDe = mapOf(
        "Motor" to ("Motor" to 1), "ESC" to ("ESC" to 1), "Hélice" to ("Hélice 54 pol" to 2),
        "Bateria" to ("Bateria inteligente" to 1), "Bomba / pulverização" to ("Bomba de pulverização" to 1),
        "Bicos / filtros" to ("Bico de pulverização" to 4), "GPS / RTK" to ("Antena GPS" to 1),
        "Radar / sensores" to ("Radar frontal" to 1), "Estrutura / queda" to ("Braço dianteiro" to 1),
        "Gimbal / câmera" to ("Gimbal" to 1),
    )
    val problemaDe = mapOf(
        "Motor" to "Motor com ruído e perda de potência", "ESC" to "Motor não arma, erro de ESC",
        "Hélice" to "Vibração em voo", "Bateria" to "Bateria não carrega / estufada",
        "Bomba / pulverização" to "Vazão baixa na pulverização", "Bicos / filtros" to "Faixa de aplicação falhando",
        "GPS / RTK" to "Perde sinal RTK em voo", "Radar / sensores" to "Radar acusando obstáculo falso",
        "Estrutura / queda" to "Queda durante a aplicação", "Gimbal / câmera" to "Gimbal travado",
    )
    val sorteio = listOf("Motor", "Motor", "Motor", "Hélice", "Hélice", "Bomba / pulverização", "Bomba / pulverização",
        "Bicos / filtros", "Bateria", "ESC", "ESC", "Estrutura / queda", "GPS / RTK", "Radar / sensores", "Gimbal / câmera")

    data class Plano(
        val dias: Int, val a: Aero, val cat: String?, val uni: Unidade, val tec: Usuario,
        val esperaPeca: Int, val final: StatusOs?, val pecaFixa: String? = null,
    )
    val planos = mutableListOf<Plano>()
    // 26 OS sorteadas, do mais antigo (330 dias) até ~25 dias atrás
    for (i in 0 until 26) {
        val a = frota[rnd.nextInt(frota.size)]
        val prev = rnd.nextInt(10) < 3
        val uni = if (rnd.nextBoolean()) rp else ub
        planos += Plano(
            330 - i * 12 - rnd.nextInt(5), a, if (prev) null else sorteio[rnd.nextInt(sorteio.size)],
            uni, if (uni == rp) carlos else marcos,
            if (!prev && rnd.nextInt(10) < 4) 2 + rnd.nextInt(9) else 0, StatusOs.Entregue,
        )
    }
    // As 4 de sempre (usadas nos testes e no PDF de exemplo)
    planos += Plano(60, frota[0], null, rp, carlos, 0, StatusOs.Entregue)                          // Santa Luzia: preventiva entregue
    planos += Plano(14, frota[2], "Motor", rp, carlos, 0, StatusOs.Entregue, pecaFixa = "Motor M2")  // Boa Vista: saiu há ~10 dias
    planos += Plano(16, frota[1], "ESC", ub, marcos, 12, StatusOs.AguardandoPeca)                    // Rio Verde: atrasada por peça
    planos += Plano(6, frota[3], "Gimbal / câmera", rp, carlos, 0, StatusOs.EmManutencao)            // Cooperativa Vale
    // Padrão da frota: ESC em outros dois XAG P100 no último mês
    planos += Plano(40, frota[4], "ESC", ub, marcos, 3, StatusOs.Entregue)
    planos += Plano(28, frota[5], "ESC", ub, marcos, 0, StatusOs.Entregue)

    val fotos = (1..3).mapNotNull { fotoExemplo(ctx, it) }
    val assinatura = assinaturaExemplo(ctx)
    val feitas = mutableListOf<OrdemServico>()
    planos.sortedByDescending { it.dias }.forEachIndexed { i, p ->
        val numero = i + 1
        val entrada = meiaNoite(agora - p.dias * d)
        val inicio = entrada + 9 * h
        val prev = p.cat == null
        val cat = p.cat ?: Inteligencia.CATEGORIA_PREVENTIVA
        val peca = p.pecaFixa?.let { Peca(it, 1) }
            ?: if (prev) Peca("Filtro da bomba", 2) else pecaDe[cat]!!.let { (n, q) -> Peca(n, q) }
        val alertas = Inteligencia.analisar(p.a.serie, p.a.modelo, cat, listOf(peca), feitas, agora = inicio)
        // Andamento: diagnóstico no dia seguinte, espera de peça, manutenção, pronto, entrega
        val ev = mutableListOf(EventoStatus(StatusOs.Recebido, "Drone recebido na unidade ${p.uni.nome}", p.tec.nome, inicio))
        var t = inicio + d
        ev += EventoStatus(StatusOs.EmDiagnostico, if (prev) "Revisão programada" else "Diagnóstico: ${problemaDe[cat]}", p.tec.nome, t)
        if (p.esperaPeca > 0) {
            t += d
            ev += EventoStatus(StatusOs.AguardandoPeca, "${peca.nome} encomendada", p.tec.nome, t)
            t += p.esperaPeca * d
        }
        val terminou = p.final == StatusOs.Entregue || p.final == StatusOs.Pronto
        if (p.final != StatusOs.AguardandoPeca) {
            t += d / 2
            ev += EventoStatus(StatusOs.EmManutencao, "Em manutenção", p.tec.nome, t)
        }
        var fin: Finalizacao? = null
        var ent: Entrega? = null
        if (terminou) {
            t += d
            val min = 60 + rnd.nextInt(9) * 30
            fin = Finalizacao(
                if (prev) "Revisão preventiva completa e limpeza do sistema de pulverização."
                else "Troca de ${peca.nome.lowercase()} e testes.",
                min, true, "Voo de teste de 5 min sem anomalias",
                if (prev) CHECKLIST_PREVENTIVA.map { ItemChecklist(it, true) } else emptyList(),
                emptyList(), "Sem observações.", p.tec.id, p.tec.nome, t,
            )
            ev += EventoStatus(StatusOs.Pronto, "Serviço finalizado", p.tec.nome, t)
            if (p.final == StatusOs.Entregue && assinatura != null) {
                t += d / 2
                ent = Entrega(
                    p.a.cliente.substringBefore(" ") + " (responsável)", assinatura, t, p.tec.nome, p.uni.nome,
                    "52998224725", false, p.a.cliente.substringBefore(" ") + " (responsável)", "52998224725",
                )
                ev += EventoStatus(StatusOs.Entregue, "Retirado pelo cliente", p.tec.nome, t)
            }
        }
        val os = OrdemServico(
            numero = numero, data = entrada, aeronave = p.a.modelo, cliente = p.a.cliente,
            tipo = if (prev) TipoManutencao.Preventiva else TipoManutencao.Corretiva,
            problema = if (prev) "" else problemaDe[cat]!!,
            pecas = listOf(peca), tecnicoId = p.tec.id, tecnicoNome = p.tec.nome, registradaPorNome = p.tec.nome,
            assinadaEm = inicio, serie = p.a.serie, telefone = p.a.fone,
            fotos = when (p.a.cliente) {
                "Sítio Santa Luzia" -> if (p.dias == 60) fotos.take(2) else emptyList()
                "Agropecuária Rio Verde" -> if (p.dias == 16) fotos.drop(2) else emptyList()
                else -> emptyList()
            },
            status = ev.last().status, historico = ev, finalizacao = fin, entrega = ent,
            unidadeId = p.uni.id, unidadeNome = p.uni.nome, categoria = cat,
            retorno = alertas.any { it.titulo == "Retorno" }, alertas = alertas.map { it.resumo() },
        )
        feitas += os
    }
    gravarOrdens(s, feitas)
    dados.gravar(K_ULTIMO + emp to feitas.size)
}

/** Logo de exemplo da Oficina Demo (no lugar da que o suporte cadastraria). */
private fun logoExemplo(empresa: String, ctx: Context?) = runCatching {
    val bmp = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.color = android.graphics.Color.rgb(232, 93, 4)
    c.drawCircle(256f, 256f, 250f, p)
    p.color = android.graphics.Color.WHITE
    p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 18f
    c.drawCircle(256f, 256f, 205f, p)
    p.style = android.graphics.Paint.Style.FILL
    p.textAlign = android.graphics.Paint.Align.CENTER; p.textSize = 190f
    p.typeface = android.graphics.Typeface.DEFAULT_BOLD
    c.drawText("OD", 256f, 322f, p)
    Fotos.arquivoLogo(ctx!!, empresa).outputStream().use {
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
}

/** Rabisco de assinatura para a OS de exemplo entregue. */
private fun assinaturaExemplo(ctx: Context?): String? = runCatching {
    val bmp = android.graphics.Bitmap.createBitmap(600, 200, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.drawColor(android.graphics.Color.WHITE)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(20, 30, 80); strokeWidth = 5f
        style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND
    }
    val path = android.graphics.Path().apply {
        moveTo(40f, 140f); cubicTo(80f, 20f, 120f, 180f, 160f, 90f); cubicTo(190f, 30f, 220f, 160f, 260f, 110f)
        cubicTo(300f, 60f, 330f, 150f, 380f, 100f); cubicTo(420f, 60f, 470f, 140f, 560f, 90f)
    }
    c.drawPath(path, p)
    val nome = "assinatura_exemplo.png"
    Fotos.arquivo(ctx!!, nome).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    nome
}.getOrNull()

/** Imagem simples desenhada pelo app, só para as OS de exemplo terem fotos. */
private fun fotoExemplo(ctx: Context?, n: Int): String? = runCatching {
    val bmp = android.graphics.Bitmap.createBitmap(800, 600, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val cores = intArrayOf(0xFF1877F2.toInt(), 0xFF2E7D32.toInt(), 0xFF6A1B9A.toInt())
    c.drawColor(cores[(n - 1) % cores.size])
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textSize = 64f
        textAlign = android.graphics.Paint.Align.CENTER
    }
    c.drawText("Foto de exemplo $n", 400f, 320f, p)
    val nome = "exemplo$n.jpg"
    Fotos.arquivo(ctx!!, nome).outputStream().use {
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, it)
    }
    nome
}.getOrNull()
