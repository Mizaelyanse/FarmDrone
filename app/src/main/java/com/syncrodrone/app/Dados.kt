package com.syncrodrone.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.Normalizer
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// ======================= Modelos =======================

enum class Papel(val rotulo: String) { ADM("Administrador"), TECNICO("Técnico"), SUPORTE("Suporte SYNCRONAG") }

data class Empresa(val codigo: String, val nome: String, val ativa: Boolean)

/** Oficina da empresa (cidade, "Oficina 1"... o nome que o ADM quiser). */
data class Unidade(val id: String, val nome: String)

data class Usuario(
    val id: String,
    val empresa: String,
    val login: String,
    val nome: String, // nome completo: é o que aparece na OS
    val papel: Papel,
    val ativo: Boolean,
    val sal: String,
    val hash: String,
    val unidadeId: String = "", // técnico: a unidade onde trabalha; ADM: vazio (vê todas)
)

/** Quem está usando o app agora. */
data class Sessao(
    val empresa: String,
    val empresaNome: String,
    val usuarioId: String,
    val login: String,
    val nome: String,
    val papel: Papel,
    val unidadeId: String = "",
) {
    val adm get() = papel == Papel.ADM
    val suporte get() = papel == Papel.SUPORTE
}

data class Peca(val nome: String, val quantidade: Int)

enum class TipoManutencao(val rotulo: String) { Preventiva("Preventiva"), Corretiva("Corretiva") }

/** Andamento da OS na oficina. */
enum class StatusOs(val rotulo: String) {
    Recebido("Recebido"),
    AguardandoAutorizacao("Aguardando autorização"),
    EmDiagnostico("Em diagnóstico"),
    AguardandoPeca("Aguardando peça"),
    EmManutencao("Em manutenção"),
    Pronto("Pronto"),
    Entregue("Entregue");

    val aberta get() = this != Entregue

    companion object {
        /** Status que se escolhe à mão (Pronto vem do "Finalizar"; Entregue, da entrega). */
        val manuais = listOf(Recebido, EmDiagnostico, AguardandoPeca, EmManutencao)
        /** Antes do orçamento aprovado (plugin Estoque e Financeiro): só triagem. */
        val antesDaAutorizacao = listOf(AguardandoAutorizacao, EmDiagnostico)
    }
}

/** Cada mudança de status fica registrada. */
data class EventoStatus(val status: StatusOs, val obs: String, val porNome: String, val em: Long)

data class ItemChecklist(val nome: String, val ok: Boolean)

val CHECKLIST_PREVENTIVA = listOf(
    "Hélices", "Motores", "Braços e travas", "Baterias (ciclos e estufamento)",
    "Bomba de pulverização", "Bicos e filtros", "Radar e sensores de obstáculo",
    "GPS / RTK", "Calibração da IMU e bússola", "Cabos e conectores",
)

/** Fechamento do serviço, assinado pelo mecânico. */
data class Finalizacao(
    val servicoExecutado: String,
    val minutosMaoDeObra: Int,
    val testeVoo: Boolean,
    val testeVooObs: String,
    val checklist: List<ItemChecklist>,
    val pecasExtras: List<Peca>,
    val observacao: String,
    val tecnicoId: String,
    val tecnicoNome: String,
    val assinadaEm: Long,
)

/** Retirada do drone pelo cliente, com assinatura na tela. */
data class Entrega(
    val retiradoPor: String,
    val assinatura: String,
    val em: Long,
    val registradaPorNome: String,
    val unidadeNome: String = "", // unidade que entregou
)

fun formatarHoras(minutos: Int) = if (minutos % 60 == 0) "${minutos / 60} h" else "${minutos / 60} h ${minutos % 60} min"

data class OrdemServico(
    val numero: Int,
    val data: Long, // dia do serviço (meia-noite UTC, como o seletor de data devolve)
    val aeronave: String,
    val cliente: String,
    val tipo: TipoManutencao,
    val problema: String,
    val pecas: List<Peca>,
    val tecnicoId: String, // quem assinou (com a senha dele)
    val tecnicoNome: String,
    val registradaPorNome: String, // quem estava logado no celular
    val assinadaEm: Long,
    val fotos: List<String> = emptyList(), // só no registro; a edição não muda as fotos
    val serie: String = "",
    val telefone: String = "",
    // Ciclo de vida
    val status: StatusOs = StatusOs.Recebido,
    val historico: List<EventoStatus> = emptyList(),
    val finalizacao: Finalizacao? = null,
    val entrega: Entrega? = null,
    // Última edição aplicada
    val editadaPorNome: String = "",
    val editadaEm: Long = 0,
    val confirmadaPorNome: String = "", // ADM que aprovou a edição do técnico
    // Edição feita por técnico, esperando o administrador confirmar
    val proposta: OrdemServico? = null,
    val propostaPorNome: String = "",
    val propostaEm: Long = 0,
    // Unidade onde o drone está; categoria do problema; alertas automáticos
    val unidadeId: String = "",
    val unidadeNome: String = "",
    val categoria: String = "",
    val retorno: Boolean = false,
    val alertas: List<String> = emptyList(),
    // Auditoria: como a entrada estava antes de cada edição aplicada (nada é apagado)
    val versoes: List<OrdemServico> = emptyList(),
    // Financeiro (plugin): sem o plugin, a OS já nasce autorizada
    val autorizada: Boolean = true,
    val orcamento: Orcamento? = null,
    val cobranca: Cobranca? = null,
) {
    val pendente get() = proposta != null

    /** Aplica os dados de entrada de [e] mantendo fotos, andamento, finalização e entrega desta OS. */
    fun comEntradaDe(e: OrdemServico) = copy(
        data = e.data, aeronave = e.aeronave, serie = e.serie, cliente = e.cliente, telefone = e.telefone,
        tipo = e.tipo, problema = e.problema, pecas = e.pecas, categoria = e.categoria,
        tecnicoId = e.tecnicoId, tecnicoNome = e.tecnicoNome, assinadaEm = e.assinadaEm,
    )

    /** Retrato da entrada atual, para guardar no histórico de versões. */
    fun retrato() = copy(
        proposta = null, versoes = emptyList(), historico = emptyList(), finalizacao = null, entrega = null,
        orcamento = null, cobranca = null,
    )
}

/** Aviso para o administrador (vira notificação no celular dele). */
data class Aviso(
    val id: String,
    val numero: Int,
    val titulo: String,
    val texto: String,
    val em: Long,
    val notificado: Boolean,
    val lido: Boolean,
)

/** Erro com mensagem pronta para mostrar na tela. */
class ErroServidor(mensagem: String) : Exception(mensagem)

/** "Oficina São João" -> "oficinasaojoao": o mesmo jeito de digitar sempre acha a empresa. */
fun normalizar(texto: String): String =
    Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9._-]"), "")

// ======================= Servidor =======================

/**
 * "Servidor" do app. Por enquanto roda dentro do celular (modo de teste),
 * com a mesma organização do banco na nuvem:
 *
 *   empresas/{codigo}                 nome, ativa
 *   empresas/{codigo}/usuarios/{id}   login, nome, papel, ativo, senha (hash)
 *   empresas/{codigo}/ordens/{numero} dados da OS
 *
 * Cada empresa só enxerga a própria pasta. Na troca para o Firebase, só
 * esta classe muda; as telas continuam iguais.
 */
class Servidor(context: Context) {
    private val contexto = context.applicationContext
    private val prefs = context.getSharedPreferences("servidor_teste", Context.MODE_PRIVATE)

    init {
        // Modo de teste: quando a estrutura dos dados muda, os dados de exemplo são recriados
        if (prefs.getInt("versao_dados", 0) < VERSAO_DADOS) {
            prefs.edit().clear().apply()
            semear()
            prefs.edit().putInt("versao_dados", VERSAO_DADOS).apply()
        }
    }

    // ---------- Login ----------

    fun sessaoAtual(): Sessao? {
        val emp = prefs.getString(S_EMPRESA, null) ?: return null
        val id = prefs.getString(S_USUARIO, null) ?: return null
        val empresa = empresa(emp) ?: return null
        val u = usuarios(emp).firstOrNull { it.id == id } ?: return null
        if (!empresa.ativa || !u.ativo) return null
        return sessaoDe(empresa, u)
    }

    fun entrar(empresaDigitada: String, loginDigitado: String, senha: String): Sessao {
        if (empresaDigitada.isBlank() || loginDigitado.isBlank() || senha.isEmpty())
            throw ErroServidor("Preencha empresa, usuário e senha.")
        val empresa = empresa(normalizar(empresaDigitada))
            ?: throw ErroServidor("Empresa não encontrada.")
        val u = usuarios(empresa.codigo).firstOrNull { it.login == normalizar(loginDigitado) }
        if (u == null || !confere(u, senha)) throw ErroServidor("Usuário ou senha incorretos.")
        if (!empresa.ativa) throw ErroServidor("Acesso da empresa suspenso. Fale com o suporte SYNCRONAG.")
        if (!u.ativo) throw ErroServidor("Usuário bloqueado. Fale com o administrador da empresa.")
        prefs.edit().putString(S_EMPRESA, empresa.codigo).putString(S_USUARIO, u.id).apply()
        return sessaoDe(empresa, u)
    }

    fun sair() = prefs.edit().remove(S_EMPRESA).remove(S_USUARIO).apply()

    private fun sessaoDe(e: Empresa, u: Usuario) =
        Sessao(e.codigo, e.nome, u.id, u.login, u.nome, u.papel, u.unidadeId)

    // ---------- Usuários da empresa ----------

    fun usuarios(empresa: String): List<Usuario> {
        val arr = JSONArray(prefs.getString(K_USUARIOS + empresa, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Usuario(
                o.getString("id"), empresa, o.getString("login"), o.getString("nome"),
                Papel.valueOf(o.getString("papel")), o.getBoolean("ativo"),
                o.getString("sal"), o.getString("hash"), o.optString("unidade"),
            )
        }.sortedBy { it.nome.lowercase() }
    }

    /** Pessoas que podem assinar OS (ativas). */
    fun assinantes(s: Sessao) = usuarios(s.empresa).filter { it.ativo }

    fun criarTecnico(s: Sessao, nome: String, login: String, senha: String, unidadeId: String) {
        exigeAdm(s)
        val lista = usuarios(s.empresa)
        val l = normalizar(login)
        validaUsuario(lista, null, nome, l)
        validaSenha(senha)
        if (unidades(s.empresa).none { it.id == unidadeId }) throw ErroServidor("Escolha a unidade do técnico.")
        val (sal, hash) = gerarHash(senha)
        salvarUsuarios(
            s.empresa,
            lista + Usuario(UUID.randomUUID().toString(), s.empresa, l, nome.trim(), Papel.TECNICO, true, sal, hash, unidadeId),
        )
    }

    /** ADM muda nome, usuário, senha (se informada) e bloqueio de um técnico. */
    fun editarTecnico(s: Sessao, id: String, nome: String, login: String, novaSenha: String, ativo: Boolean, unidadeId: String) {
        exigeAdm(s)
        val lista = usuarios(s.empresa)
        val atual = lista.firstOrNull { it.id == id } ?: throw ErroServidor("Técnico não encontrado.")
        if (atual.papel == Papel.ADM) throw ErroServidor("Administradores só são alterados pelo suporte SYNCRONAG.")
        val l = normalizar(login)
        validaUsuario(lista, id, nome, l)
        if (unidades(s.empresa).none { it.id == unidadeId }) throw ErroServidor("Escolha a unidade do técnico.")
        var novo = atual.copy(nome = nome.trim(), login = l, ativo = ativo, unidadeId = unidadeId)
        if (novaSenha.isNotEmpty()) {
            validaSenha(novaSenha)
            val (sal, hash) = gerarHash(novaSenha)
            novo = novo.copy(sal = sal, hash = hash)
        }
        salvarUsuarios(s.empresa, lista.map { if (it.id == id) novo else it })
    }

    // ---------- Plugins ----------

    fun statusPlugin(empresa: String, plugin: String): StatusPlugin {
        val o = JSONObject(prefs.getString(K_PLUGINS + empresa, "{}"))
        return runCatching { StatusPlugin.valueOf(o.optString(plugin)) }.getOrDefault(StatusPlugin.Disponivel)
    }

    fun pluginAtivo(empresa: String, plugin: String) = statusPlugin(empresa, plugin) == StatusPlugin.Ativo

    private fun definirStatusPlugin(empresa: String, plugin: String, st: StatusPlugin) {
        val o = JSONObject(prefs.getString(K_PLUGINS + empresa, "{}")).put(plugin, st.name)
        prefs.edit().putString(K_PLUGINS + empresa, o.toString()).apply()
    }

    /** ADM: "tenho interesse" — o pedido vai para a SYNCRONAG. */
    fun pedirPlugin(s: Sessao, plugin: String) {
        exigeAdm(s)
        if (PLUGINS.none { it.id == plugin && it.pronto }) throw ErroServidor("Esse plugin ainda não está disponível.")
        if (statusPlugin(s.empresa, plugin) == StatusPlugin.Ativo) return
        definirStatusPlugin(s.empresa, plugin, StatusPlugin.Pendente)
        val lista = pedidos().filterNot { it.empresa == s.empresa && it.plugin == plugin } +
            PedidoPlugin(s.empresa, s.empresaNome, plugin, StatusPlugin.Pendente, s.nome, agora(), "", 0)
        gravarPedidos(lista)
    }

    fun pedidos(): List<PedidoPlugin> {
        val arr = JSONArray(prefs.getString(K_PEDIDOS, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            PedidoPlugin(
                o.getString("empresa"), o.getString("empresaNome"), o.getString("plugin"),
                StatusPlugin.valueOf(o.getString("status")), o.getString("pedidoPor"), o.getLong("em"),
                o.optString("respondidoPor"), o.optLong("respondidoEm"),
            )
        }.sortedByDescending { it.em }
    }

    /** Suporte SYNCRONAG aprova ou recusa; aprovado, o menu do plugin aparece para a empresa. */
    fun responderPedido(s: Sessao, empresa: String, plugin: String, aprovar: Boolean) {
        if (!s.suporte) throw ErroServidor("Só o suporte SYNCRONAG libera plugins.")
        val st = if (aprovar) StatusPlugin.Ativo else StatusPlugin.Recusado
        definirStatusPlugin(empresa, plugin, st)
        gravarPedidos(pedidos().map {
            if (it.empresa == empresa && it.plugin == plugin && it.status == StatusPlugin.Pendente)
                it.copy(status = st, respondidoPor = s.nome, respondidoEm = agora()) else it
        })
        val nome = PLUGINS.first { it.id == plugin }.nome
        novoAviso(
            empresa, 0,
            if (aprovar) "Plugin liberado: $nome" else "Plugin não liberado: $nome",
            if (aprovar) "A SYNCRONAG liberou o plugin. O menu já está disponível."
            else "Fale com a SYNCRONAG para saber mais.",
        )
    }

    private fun gravarPedidos(lista: List<PedidoPlugin>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("empresa", it.empresa).put("empresaNome", it.empresaNome).put("plugin", it.plugin)
                    .put("status", it.status.name).put("pedidoPor", it.pedidoPor).put("em", it.em)
                    .put("respondidoPor", it.respondidoPor).put("respondidoEm", it.respondidoEm),
            )
        }
        prefs.edit().putString(K_PEDIDOS, arr.toString()).apply()
    }

    // ---------- Plugin Estoque ----------

    fun estoque(empresa: String): List<ItemEstoque> {
        val arr = JSONArray(prefs.getString(K_ESTOQUE + empresa, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ItemEstoque(
                o.getString("id"), o.getString("unidade"), o.getString("nome"), o.getInt("qtd"), o.getInt("min"),
                o.optDouble("custo", 0.0), o.optDouble("preco", 0.0),
            )
        }.sortedBy { it.nome.lowercase() }
    }

    fun estoqueDaUnidade(empresa: String, unidadeId: String) = estoque(empresa).filter { it.unidadeId == unidadeId }

    fun movimentos(empresa: String): List<Movimento> {
        val arr = JSONArray(prefs.getString(K_MOVIMENTOS + empresa, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Movimento(
                o.getString("id"), o.getString("item"), o.getString("nome"), o.getString("unidade"), o.getString("tipo"),
                o.getInt("qtd"), o.getInt("saldo"), o.optString("obs"), o.getString("por"), o.getLong("em"), o.optInt("os"),
            )
        }.sortedByDescending { it.em }
    }

    /** Peça nova no estoque da unidade, já com a primeira entrada. */
    fun criarItemEstoque(s: Sessao, unidadeId: String, nome: String, quantidade: Int, minimo: Int, custo: Double, preco: Double) {
        exigeEstoque(s)
        exigeAdm(s)
        if (custo < 0 || preco <= 0) throw ErroServidor("Informe o custo e o preço de venda da peça.")
        val n = nome.trim()
        if (n.length < 2) throw ErroServidor("Digite o nome da peça.")
        if (unidade(s.empresa, unidadeId) == null) throw ErroServidor("Escolha a unidade.")
        if (quantidade <= 0) throw ErroServidor("Informe a quantidade que está entrando.")
        if (minimo < 0) throw ErroServidor("Estoque mínimo inválido.")
        val itens = estoque(s.empresa)
        if (itens.any { it.unidadeId == unidadeId && normalizar(it.nome) == normalizar(n) })
            throw ErroServidor("Essa peça já existe no estoque da unidade. Use \"Entrada\" nela.")
        val item = ItemEstoque(UUID.randomUUID().toString(), unidadeId, n, quantidade, minimo, custo, preco)
        gravarEstoque(s.empresa, itens + item)
        registrarMovimento(s, item, "Entrada", quantidade, quantidade, "Cadastro da peça", 0)
    }

    /** Entrada de peças (compra, chegada de encomenda...). */
    fun entradaEstoque(s: Sessao, itemId: String, quantidade: Int, obs: String) {
        exigeEstoque(s)
        if (quantidade <= 0) throw ErroServidor("Informe a quantidade que está entrando.")
        if (obs.isBlank()) throw ErroServidor("Informe a origem (nota, fornecedor...).")
        mexerEstoque(s, itemId, quantidade, "Entrada", obs.trim(), 0)
    }

    /** ADM corrige o saldo (contagem física), com motivo. */
    fun ajustarEstoque(s: Sessao, itemId: String, novoSaldo: Int, motivo: String) {
        exigeEstoque(s)
        exigeAdm(s)
        if (novoSaldo < 0) throw ErroServidor("Saldo inválido.")
        if (motivo.isBlank()) throw ErroServidor("Informe o motivo do ajuste.")
        val item = estoque(s.empresa).firstOrNull { it.id == itemId } ?: throw ErroServidor("Peça não encontrada.")
        mexerEstoque(s, itemId, novoSaldo - item.quantidade, "Ajuste", motivo.trim(), 0)
    }

    fun definirPrecos(s: Sessao, itemId: String, custo: Double, preco: Double) {
        exigeEstoque(s)
        exigeAdm(s)
        if (custo < 0 || preco <= 0) throw ErroServidor("Informe o custo e o preço de venda.")
        gravarEstoque(s.empresa, estoque(s.empresa).map { if (it.id == itemId) it.copy(custo = custo, preco = preco) else it })
    }

    fun definirMinimo(s: Sessao, itemId: String, minimo: Int) {
        exigeEstoque(s)
        exigeAdm(s)
        if (minimo < 0) throw ErroServidor("Estoque mínimo inválido.")
        gravarEstoque(s.empresa, estoque(s.empresa).map { if (it.id == itemId) it.copy(minimo = minimo) else it })
    }

    /** Confere se as peças existem e há saldo na unidade (antes de assinar). */
    fun conferirPecas(s: Sessao, unidadeId: String, pecas: List<Peca>, devolvidas: List<Peca> = emptyList()) {
        if (!pluginAtivo(s.empresa, "estoque")) return
        val itens = estoqueDaUnidade(s.empresa, unidadeId)
        val voltam = devolvidas.groupBy { normalizar(it.nome) }.mapValues { (_, l) -> l.sumOf { it.quantidade } }
        pecas.groupBy { normalizar(it.nome) }.forEach { (chave, l) ->
            val item = itens.firstOrNull { normalizar(it.nome) == chave }
                ?: throw ErroServidor("\"${l.first().nome}\" não está no estoque desta unidade.")
            val precisa = l.sumOf { it.quantidade }
            if (precisa > item.quantidade + (voltam[chave] ?: 0))
                throw ErroServidor("Só há ${item.quantidade} de \"${item.nome}\" no estoque desta unidade.")
        }
    }

    /** Baixa (ou devolução) das peças de uma OS, quando o plugin está ativo. */
    private fun movimentarPecasOs(s: Sessao, numero: Int, unidadeId: String, sai: List<Peca>, volta: List<Peca>) {
        if (!pluginAtivo(s.empresa, "estoque")) return
        val itens = estoqueDaUnidade(s.empresa, unidadeId)
        fun total(l: List<Peca>) = l.groupBy { normalizar(it.nome) }.mapValues { (_, x) -> x.sumOf { it.quantidade } }
        val saiT = total(sai)
        val voltaT = total(volta)
        (saiT.keys + voltaT.keys).forEach { chave ->
            val delta = (voltaT[chave] ?: 0) - (saiT[chave] ?: 0)
            if (delta == 0) return@forEach
            val item = itens.firstOrNull { normalizar(it.nome) == chave } ?: return@forEach
            mexerEstoque(
                s, item.id, delta, if (delta < 0) "Saída" else "Devolução",
                "OS nº %04d".format(numero), numero,
            )
        }
    }

    private fun mexerEstoque(s: Sessao, itemId: String, delta: Int, tipo: String, obs: String, numeroOs: Int) {
        val itens = estoque(s.empresa)
        val item = itens.firstOrNull { it.id == itemId } ?: throw ErroServidor("Peça não encontrada.")
        val saldo = item.quantidade + delta
        if (saldo < 0) throw ErroServidor("Saldo insuficiente de \"${item.nome}\".")
        gravarEstoque(s.empresa, itens.map { if (it.id == itemId) it.copy(quantidade = saldo) else it })
        registrarMovimento(s, item, tipo, delta, saldo, obs, numeroOs)
        if (delta < 0 && saldo <= item.minimo) {
            novoAviso(
                s.empresa, numeroOs, "Estoque baixo: ${item.nome}",
                "Restam $saldo na unidade ${unidade(s.empresa, item.unidadeId)?.nome} (mínimo ${item.minimo}).",
            )
        }
    }

    private fun registrarMovimento(s: Sessao, item: ItemEstoque, tipo: String, qtd: Int, saldo: Int, obs: String, os: Int) {
        val arr = JSONArray(prefs.getString(K_MOVIMENTOS + s.empresa, "[]"))
        arr.put(
            JSONObject().put("id", UUID.randomUUID().toString()).put("item", item.id).put("nome", item.nome)
                .put("unidade", item.unidadeId).put("tipo", tipo).put("qtd", qtd).put("saldo", saldo)
                .put("obs", obs).put("por", s.nome).put("em", agora()).put("os", os),
        )
        prefs.edit().putString(K_MOVIMENTOS + s.empresa, arr.toString()).apply()
    }

    private fun gravarEstoque(empresa: String, lista: List<ItemEstoque>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("unidade", it.unidadeId).put("nome", it.nome).put("qtd", it.quantidade)
                    .put("min", it.minimo).put("custo", it.custo).put("preco", it.preco),
            )
        }
        prefs.edit().putString(K_ESTOQUE + empresa, arr.toString()).apply()
    }

    private fun exigeEstoque(s: Sessao) {
        if (!pluginAtivo(s.empresa, "estoque")) throw ErroServidor("O plugin Estoque não está ativo para esta empresa.")
    }

    // ---------- Plugin Financeiro (junto com o Estoque) ----------

    fun financeiroAtivo(empresa: String) = pluginAtivo(empresa, PLUGIN_ESTOQUE_FINANCEIRO)

    /** Valor da hora de mão de obra da unidade. */
    fun valorHora(empresa: String, unidadeId: String): Double =
        JSONObject(prefs.getString(K_VALOR_HORA + empresa, "{}")).optDouble(unidadeId, 0.0)

    fun definirValorHora(s: Sessao, unidadeId: String, valor: Double) {
        exigeAdm(s)
        exigeEstoque(s)
        if (valor <= 0) throw ErroServidor("Informe o valor da hora.")
        val o = JSONObject(prefs.getString(K_VALOR_HORA + s.empresa, "{}")).put(unidadeId, valor)
        prefs.edit().putString(K_VALOR_HORA + s.empresa, o.toString()).apply()
    }

    /** Peças da OS com o preço atual do estoque da unidade (o orçamento se monta sozinho). */
    fun precificar(empresa: String, unidadeId: String, pecas: List<Peca>): List<ItemValor> {
        val itens = estoqueDaUnidade(empresa, unidadeId)
        return pecas.map { p ->
            val i = itens.firstOrNull { normalizar(it.nome) == normalizar(p.nome) }
            ItemValor(p.nome, p.quantidade, i?.preco ?: 0.0, i?.custo ?: 0.0)
        }
    }

    fun definirOrcamento(s: Sessao, numero: Int, minutos: Int, desconto: Double) {
        exigeAdm(s)
        if (minutos <= 0) throw ErroServidor("Informe as horas estimadas de mão de obra.")
        if (desconto < 0) throw ErroServidor("Desconto inválido.")
        atualizar(s, numero) {
            if (it.orcamento?.aprovado == true) throw ErroServidor("O orçamento já foi aprovado.")
            it.copy(orcamento = (it.orcamento ?: Orcamento()).copy(minutosEstimados = minutos, desconto = desconto, recusadoEm = 0, recusadoMotivo = ""))
        }
    }

    fun marcarOrcamentoEnviado(s: Sessao, numero: Int) {
        exigeAdm(s)
        atualizar(s, numero) {
            it.copy(
                orcamento = (it.orcamento ?: Orcamento()).copy(enviadoEm = agora()),
                historico = it.historico + EventoStatus(it.status, "Orçamento enviado ao cliente", s.nome, agora()),
            )
        }
    }

    /** Cliente aprovou: valores congelados e a OS fica autorizada para manutenção. */
    fun aprovarOrcamento(s: Sessao, numero: Int, nome: String, via: String) {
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
    }

    fun recusarOrcamento(s: Sessao, numero: Int, motivo: String) {
        exigeAdm(s)
        if (motivo.isBlank()) throw ErroServidor("Informe o motivo da recusa.")
        atualizar(s, numero) {
            it.copy(
                orcamento = (it.orcamento ?: Orcamento()).copy(recusadoMotivo = motivo.trim(), recusadoEm = agora()),
                historico = it.historico + EventoStatus(it.status, "Orçamento recusado: ${motivo.trim()}", s.nome, agora()),
            )
        }
    }

    /** ADM lança um pagamento (pode ser parcial). */
    fun registrarPagamento(s: Sessao, numero: Int, valor: Double, forma: FormaPagamento, obs: String) {
        exigeAdm(s)
        if (valor <= 0) throw ErroServidor("Informe o valor recebido.")
        atualizar(s, numero) {
            val c = it.cobranca ?: throw ErroServidor("A cobrança aparece quando o serviço é finalizado.")
            if (valor > c.saldo + 0.005) throw ErroServidor("Valor maior que o saldo (${reais(c.saldo)}).")
            it.copy(cobranca = c.copy(pagamentos = c.pagamentos + Pagamento(valor, forma, agora(), s.nome, obs.trim())))
        }
    }

    /** Congela os valores reais ao finalizar (preço do orçamento aprovado quando houver). */
    private fun montarCobranca(s: Sessao, os: OrdemServico, f: Finalizacao): Cobranca {
        val aprovados = os.orcamento?.itensAprovados ?: emptyList()
        val atuais = precificar(s.empresa, os.unidadeId, os.pecas + f.pecasExtras)
        val itens = atuais.map { a ->
            aprovados.firstOrNull { normalizar(it.nome) == normalizar(a.nome) }?.let { a.copy(preco = it.preco, custo = it.custo) } ?: a
        }
        val hora = os.orcamento?.valorHoraAprovado?.takeIf { it > 0 } ?: valorHora(s.empresa, os.unidadeId)
        return Cobranca(itens, hora, f.minutosMaoDeObra, os.orcamento?.desconto ?: 0.0)
    }

    // ---------- Unidades ----------

    fun unidades(empresa: String): List<Unidade> {
        val arr = JSONArray(prefs.getString(K_UNIDADES + empresa, "[]"))
        return (0 until arr.length()).map { Unidade(arr.getJSONObject(it).getString("id"), arr.getJSONObject(it).getString("nome")) }
            .sortedBy { it.nome.lowercase() }
    }

    fun unidade(empresa: String, id: String) = unidades(empresa).firstOrNull { it.id == id }

    /** ADM cria uma unidade com o nome que quiser. Devolve a unidade criada. */
    fun criarUnidade(s: Sessao, nome: String): Unidade {
        exigeAdm(s)
        val n = nome.trim()
        if (n.length < 2) throw ErroServidor("Digite o nome da unidade.")
        val lista = unidades(s.empresa)
        if (lista.any { normalizar(it.nome) == normalizar(n) }) throw ErroServidor("Já existe uma unidade com esse nome.")
        val u = Unidade(UUID.randomUUID().toString(), n)
        gravarUnidades(s.empresa, lista + u)
        return u
    }

    fun renomearUnidade(s: Sessao, id: String, nome: String) {
        exigeAdm(s)
        val n = nome.trim()
        if (n.length < 2) throw ErroServidor("Digite o nome da unidade.")
        val lista = unidades(s.empresa)
        if (lista.any { it.id != id && normalizar(it.nome) == normalizar(n) }) throw ErroServidor("Já existe uma unidade com esse nome.")
        gravarUnidades(s.empresa, lista.map { if (it.id == id) it.copy(nome = n) else it })
        // OS abertas passam a mostrar o nome novo
        gravarOrdens(s, ordens(s).map { if (it.unidadeId == id && it.status.aberta) it.copy(unidadeNome = n) else it })
    }

    private fun gravarUnidades(empresa: String, lista: List<Unidade>) {
        val arr = JSONArray()
        lista.forEach { arr.put(JSONObject().put("id", it.id).put("nome", it.nome)) }
        prefs.edit().putString(K_UNIDADES + empresa, arr.toString()).apply()
    }

    /** O drone foi levado para outra unidade: fica no histórico. */
    fun transferirUnidade(s: Sessao, numero: Int, unidadeId: String, obs: String) {
        val destino = unidade(s.empresa, unidadeId) ?: throw ErroServidor("Escolha a unidade de destino.")
        if (obs.isBlank()) throw ErroServidor("Informe o motivo da transferência.")
        var origem = ""
        atualizar(s, numero) {
            if (!it.status.aberta) throw ErroServidor("Essa OS já foi entregue.")
            if (it.unidadeId == unidadeId) throw ErroServidor("A OS já está nessa unidade.")
            origem = it.unidadeNome
            it.copy(
                unidadeId = destino.id, unidadeNome = destino.nome,
                historico = it.historico + EventoStatus(
                    it.status, "Transferida de ${it.unidadeNome} para ${destino.nome}: ${obs.trim()}", s.nome, agora(),
                ),
            )
        }
        avisar(s, numero, "OS nº %04d mudou de unidade".format(numero), "De $origem para ${destino.nome}. ${obs.trim()} (${s.nome})")
    }

    /** Assinatura: a senha de login daquela pessoa. */
    fun confereAssinatura(s: Sessao, usuarioId: String, senha: String): Boolean {
        val u = usuarios(s.empresa).firstOrNull { it.id == usuarioId && it.ativo } ?: return false
        return confere(u, senha)
    }

    private fun validaUsuario(lista: List<Usuario>, id: String?, nome: String, login: String) {
        if (nome.trim().split(Regex("\\s+")).size < 2) throw ErroServidor("Digite o nome completo (nome e sobrenome).")
        if (login.length < 3) throw ErroServidor("O usuário precisa ter pelo menos 3 letras (sem espaço).")
        if (lista.any { it.id != id && it.login == login }) throw ErroServidor("Esse usuário já existe na empresa.")
        if (lista.any { it.id != id && it.nome.equals(nome.trim(), ignoreCase = true) })
            throw ErroServidor("Já existe alguém com esse nome completo.")
    }

    private fun validaSenha(senha: String) {
        if (senha.length < 6) throw ErroServidor("A senha precisa ter pelo menos 6 caracteres.")
    }

    private fun exigeAdm(s: Sessao) {
        if (!s.adm) throw ErroServidor("Só o administrador da empresa pode fazer isso.")
    }

    private fun salvarUsuarios(empresa: String, lista: List<Usuario>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("login", it.login).put("nome", it.nome)
                    .put("papel", it.papel.name).put("ativo", it.ativo)
                    .put("sal", it.sal).put("hash", it.hash).put("unidade", it.unidadeId),
            )
        }
        prefs.edit().putString(K_USUARIOS + empresa, arr.toString()).apply()
    }

    // ---------- Ordens de serviço ----------

    fun ordens(s: Sessao): List<OrdemServico> {
        val arr = JSONArray(prefs.getString(K_ORDENS + s.empresa, "[]"))
        return (0 until arr.length()).map { osDe(arr.getJSONObject(it)) }.sortedByDescending { it.numero }
    }

    /** Salva a OS com o próximo número da empresa e devolve esse número. */
    fun salvarOrdem(s: Sessao, os: OrdemServico): Int {
        val numero = prefs.getInt(K_ULTIMO + s.empresa, 0) + 1
        val unidade = unidade(s.empresa, os.unidadeId) ?: throw ErroServidor("Escolha a unidade.")
        conferirPecas(s, unidade.id, os.pecas)
        val todas = ordens(s)
        val alertas = Inteligencia.analisar(os.serie, os.aeronave, os.categoria, os.pecas, todas)
        val comFinanceiro = financeiroAtivo(s.empresa)
        val nova = os.copy(
            numero = numero, registradaPorNome = s.nome,
            status = if (comFinanceiro) StatusOs.AguardandoAutorizacao else StatusOs.Recebido,
            autorizada = !comFinanceiro,
            orcamento = if (comFinanceiro) Orcamento() else null,
            unidadeNome = unidade.nome,
            retorno = alertas.any { it.titulo == "Retorno" },
            alertas = alertas.map { it.resumo() },
            historico = listOf(EventoStatus(StatusOs.Recebido, "Drone recebido na unidade ${unidade.nome}", s.nome, os.assinadaEm)) +
                if (comFinanceiro) listOf(EventoStatus(StatusOs.AguardandoAutorizacao, "Na fila: aguardando o cliente aprovar o orçamento", s.nome, os.assinadaEm)) else emptyList(),
        )
        gravarOrdens(s, todas + nova)
        prefs.edit().putInt(K_ULTIMO + s.empresa, numero).apply()
        movimentarPecasOs(s, numero, unidade.id, sai = os.pecas, volta = emptyList())
        avisar(s, numero, "Nova OS nº %04d".format(numero), "${os.cliente} — ${os.aeronave} (${unidade.nome}). Registrada por ${s.nome}.")
        // Alertas de reincidência vão para o ADM mesmo quando ele registrou
        alertas.filter { it.avisarAdm }.forEach {
            novoAviso(s.empresa, numero, "⚠ ${it.titulo} · OS nº %04d".format(numero), "${os.cliente} — ${os.aeronave} série ${os.serie}: ${it.texto}")
        }
        return numero
    }

    /**
     * Edição já assinada pelo mecânico. ADM: vale na hora.
     * Técnico: fica pendente até o administrador confirmar. Devolve true se ficou pendente.
     */
    fun editarOrdem(s: Sessao, numero: Int, editada: OrdemServico): Boolean {
        val agora = System.currentTimeMillis()
        val lista = ordens(s)
        val atual = lista.firstOrNull { it.numero == numero } ?: throw ErroServidor("OS não encontrada.")
        conferirPecas(s, atual.unidadeId, editada.pecas, devolvidas = atual.pecas)
        val nova = if (s.adm) {
            atual.comEntradaDe(editada).copy(
                versoes = atual.versoes + atual.retrato(),
                editadaPorNome = s.nome, editadaEm = agora, confirmadaPorNome = "",
                proposta = null, propostaPorNome = "", propostaEm = 0,
            )
        } else {
            atual.copy(
                proposta = atual.comEntradaDe(editada).copy(proposta = null),
                propostaPorNome = s.nome,
                propostaEm = agora,
            )
        }
        gravarOrdens(s, lista.map { if (it.numero == numero) nova else it })
        if (s.adm) movimentarPecasOs(s, numero, atual.unidadeId, sai = editada.pecas, volta = atual.pecas)
        avisar(s, numero, "Edição aguardando confirmação", "OS nº ${"%04d".format(numero)} (${atual.cliente}) editada por ${s.nome}.")
        return !s.adm
    }

    /** ADM aprova a edição pendente do técnico. */
    fun confirmarEdicao(s: Sessao, numero: Int) {
        exigeAdm(s)
        val lista = ordens(s)
        val atual = lista.firstOrNull { it.numero == numero } ?: return
        val p = atual.proposta ?: return
        conferirPecas(s, atual.unidadeId, p.pecas, devolvidas = atual.pecas)
        val aplicada = atual.comEntradaDe(p).copy(
            versoes = atual.versoes + atual.retrato(),
            editadaPorNome = atual.propostaPorNome, editadaEm = atual.propostaEm,
            confirmadaPorNome = s.nome, proposta = null, propostaPorNome = "", propostaEm = 0,
        )
        gravarOrdens(s, lista.map { if (it.numero == numero) aplicada else it })
        movimentarPecasOs(s, numero, atual.unidadeId, sai = p.pecas, volta = atual.pecas)
    }

    /** ADM descarta a edição pendente: a OS continua como estava. */
    fun recusarEdicao(s: Sessao, numero: Int) {
        exigeAdm(s)
        val lista = ordens(s)
        gravarOrdens(
            s,
            lista.map { if (it.numero == numero) it.copy(proposta = null, propostaPorNome = "", propostaEm = 0) else it },
        )
    }

    /** Técnico ou ADM muda o andamento (com observação do que falta). */
    fun mudarStatus(s: Sessao, numero: Int, status: StatusOs, obs: String) {
        atualizar(s, numero) {
            if (!it.status.aberta) throw ErroServidor("Essa OS já foi entregue.")
            if (obs.isBlank()) throw ErroServidor("Informe a observação do andamento.")
            if (!it.autorizada && status !in StatusOs.antesDaAutorizacao)
                throw ErroServidor("A OS aguarda a aprovação do orçamento. Até lá só triagem/diagnóstico.")
            it.copy(status = status, historico = it.historico + EventoStatus(status, obs.trim(), s.nome, agora()))
        }
        val os = ordens(s).first { it.numero == numero }
        avisar(
            s, numero, "OS nº %04d: ${status.rotulo}".format(numero),
            "${os.cliente} — ${os.aeronave}" + (if (obs.isNotBlank()) ". ${obs.trim()}" else "") + " (${s.nome})",
        )
    }

    /** Fecha o serviço (já assinado pelo mecânico): a OS fica Pronta para entrega. */
    fun finalizar(s: Sessao, numero: Int, f: Finalizacao) {
        val antes = ordens(s).firstOrNull { it.numero == numero } ?: throw ErroServidor("OS não encontrada.")
        if (!antes.autorizada) throw ErroServidor("A OS ainda aguarda a aprovação do orçamento pelo cliente.")
        conferirPecas(s, antes.unidadeId, f.pecasExtras)
        atualizar(s, numero) {
            if (it.status == StatusOs.Entregue) throw ErroServidor("Essa OS já foi entregue.")
            it.copy(
                status = StatusOs.Pronto,
                finalizacao = f,
                cobranca = if (financeiroAtivo(s.empresa)) montarCobranca(s, it, f) else it.cobranca,
                historico = it.historico + EventoStatus(StatusOs.Pronto, "Serviço finalizado", s.nome, agora()),
            )
        }
        movimentarPecasOs(s, numero, antes.unidadeId, sai = f.pecasExtras, volta = emptyList())
        val os = ordens(s).first { it.numero == numero }
        avisar(
            s, numero, "OS nº %04d pronta para entrega".format(numero),
            "${os.cliente} — ${os.aeronave}. Finalizada por ${f.tecnicoNome} (${formatarHoras(f.minutosMaoDeObra)}).",
        )
    }

    /** Cliente assinou na tela e retirou o drone. */
    fun entregar(s: Sessao, numero: Int, retiradoPor: String, assinatura: String) {
        atualizar(s, numero) {
            if (it.status != StatusOs.Pronto) throw ErroServidor("Finalize o serviço antes de entregar.")
            if (retiradoPor.isBlank()) throw ErroServidor("Informe quem está retirando.")
            it.copy(
                status = StatusOs.Entregue,
                entrega = Entrega(retiradoPor.trim(), assinatura, agora(), s.nome, it.unidadeNome),
                historico = it.historico + EventoStatus(StatusOs.Entregue, "Retirado por ${retiradoPor.trim()}", s.nome, agora()),
            )
        }
        avisar(s, numero, "OS nº %04d entregue".format(numero), "Retirado por ${retiradoPor.trim()}. Entrega registrada por ${s.nome}.")
    }

    private fun agora() = System.currentTimeMillis()

    // ---------- Avisos para o administrador ----------

    /** O que os técnicos fazem vira aviso para o ADM (o que o próprio ADM faz, não). */
    private fun avisar(s: Sessao, numero: Int, titulo: String, texto: String) {
        if (s.adm) return
        novoAviso(s.empresa, numero, titulo, texto)
    }

    private fun novoAviso(empresa: String, numero: Int, titulo: String, texto: String) {
        val novo = Aviso(UUID.randomUUID().toString(), numero, titulo, texto, agora(), notificado = false, lido = false)
        gravarAvisos(empresa, (avisos(empresa) + novo).takeLast(300))
    }

    /** OS abertas há mais de 7 dias úteis viram aviso para o ADM (uma vez por OS). */
    fun verificarAtrasos(s: Sessao) {
        if (!s.adm) return
        val chave = K_ATRASOS + s.empresa
        val ja = prefs.getStringSet(chave, emptySet())!!.toMutableSet()
        ordens(s).filter { it.finalizacao == null && it.status.aberta && Inteligencia.atrasada(it) && "${it.numero}" !in ja }
            .forEach {
                novoAviso(
                    s.empresa, it.numero, "Atraso · OS nº %04d".format(it.numero),
                    "${it.cliente} — ${it.aeronave} (${it.unidadeNome}) há ${Inteligencia.diasNaOficina(it)} dias úteis na oficina. " +
                        "Status: ${it.status.rotulo}. Causa provável: ${Inteligencia.causaAtraso(it)}.",
                )
                ja += "${it.numero}"
            }
        prefs.edit().putStringSet(chave, ja).apply()
    }

    fun avisos(empresa: String): List<Aviso> {
        val arr = JSONArray(prefs.getString(K_AVISOS + empresa, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Aviso(
                o.getString("id"), o.getInt("numero"), o.getString("titulo"), o.getString("texto"),
                o.getLong("em"), o.getBoolean("notificado"), o.getBoolean("lido"),
            )
        }
    }

    /** Avisos que ainda não viraram notificação no celular do ADM; já marca como notificados. */
    fun avisosParaNotificar(s: Sessao): List<Aviso> {
        if (!s.adm) return emptyList()
        val todos = avisos(s.empresa)
        val novos = todos.filter { !it.notificado }
        if (novos.isNotEmpty()) gravarAvisos(s.empresa, todos.map { it.copy(notificado = true) })
        return novos
    }

    fun marcarAvisosLidos(s: Sessao) {
        if (!s.adm) return
        gravarAvisos(s.empresa, avisos(s.empresa).map { it.copy(lido = true, notificado = true) })
    }

    private fun gravarAvisos(empresa: String, lista: List<Aviso>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("numero", it.numero).put("titulo", it.titulo).put("texto", it.texto)
                    .put("em", it.em).put("notificado", it.notificado).put("lido", it.lido),
            )
        }
        prefs.edit().putString(K_AVISOS + empresa, arr.toString()).apply()
    }

    private fun atualizar(s: Sessao, numero: Int, mudar: (OrdemServico) -> OrdemServico) {
        val lista = ordens(s)
        val atual = lista.firstOrNull { it.numero == numero } ?: throw ErroServidor("OS não encontrada.")
        val nova = mudar(atual)
        gravarOrdens(s, lista.map { if (it.numero == numero) nova else it })
    }

    // Não existe excluir OS nem técnico: por auditoria, só o suporte SYNCRONAG apaga.

    private fun gravarOrdens(s: Sessao, lista: List<OrdemServico>) {
        val arr = JSONArray()
        lista.sortedBy { it.numero }.forEach { arr.put(jsonDe(it)) }
        prefs.edit().putString(K_ORDENS + s.empresa, arr.toString()).apply()
    }

    private fun jsonDe(os: OrdemServico): JSONObject {
        val pecas = JSONArray()
        os.pecas.forEach { pecas.put(JSONObject().put("nome", it.nome).put("quantidade", it.quantidade)) }
        return JSONObject()
            .put("numero", os.numero)
            .put("data", os.data)
            .put("aeronave", os.aeronave)
            .put("cliente", os.cliente)
            .put("tipo", os.tipo.name)
            .put("problema", os.problema)
            .put("pecas", pecas)
            .put("tecnicoId", os.tecnicoId)
            .put("tecnicoNome", os.tecnicoNome)
            .put("registradaPorNome", os.registradaPorNome)
            .put("assinadaEm", os.assinadaEm)
            .put("fotos", JSONArray(os.fotos))
            .put("serie", os.serie)
            .put("unidadeId", os.unidadeId)
            .put("unidadeNome", os.unidadeNome)
            .put("categoria", os.categoria)
            .put("retorno", os.retorno)
            .put("alertas", JSONArray(os.alertas))
            .put("versoes", JSONArray().apply { os.versoes.forEach { put(jsonDe(it)) } })
            .put("autorizada", os.autorizada)
            .put("orcamento", os.orcamento?.let { orcamentoJson(it) } ?: JSONObject.NULL)
            .put("cobranca", os.cobranca?.let { cobrancaJson(it) } ?: JSONObject.NULL)
            .put("telefone", os.telefone)
            .put("status", os.status.name)
            .put("historico", JSONArray().apply {
                os.historico.forEach {
                    put(JSONObject().put("status", it.status.name).put("obs", it.obs).put("por", it.porNome).put("em", it.em))
                }
            })
            .put("finalizacao", os.finalizacao?.let { f ->
                JSONObject()
                    .put("servico", f.servicoExecutado).put("minutos", f.minutosMaoDeObra)
                    .put("testeVoo", f.testeVoo).put("testeVooObs", f.testeVooObs)
                    .put("checklist", JSONArray().apply { f.checklist.forEach { put(JSONObject().put("nome", it.nome).put("ok", it.ok)) } })
                    .put("pecasExtras", pecasJson(f.pecasExtras))
                    .put("obs", f.observacao).put("tecnicoId", f.tecnicoId).put("tecnicoNome", f.tecnicoNome)
                    .put("assinadaEm", f.assinadaEm)
            } ?: JSONObject.NULL)
            .put("entrega", os.entrega?.let { e ->
                JSONObject().put("retiradoPor", e.retiradoPor).put("assinatura", e.assinatura)
                    .put("em", e.em).put("por", e.registradaPorNome).put("unidade", e.unidadeNome)
            } ?: JSONObject.NULL)
            .put("editadaPorNome", os.editadaPorNome)
            .put("editadaEm", os.editadaEm)
            .put("confirmadaPorNome", os.confirmadaPorNome)
            .put("proposta", os.proposta?.let { jsonDe(it) } ?: JSONObject.NULL)
            .put("propostaPorNome", os.propostaPorNome)
            .put("propostaEm", os.propostaEm)
    }

    private fun itensJson(l: List<ItemValor>) = JSONArray().apply {
        l.forEach { put(JSONObject().put("nome", it.nome).put("qtd", it.quantidade).put("preco", it.preco).put("custo", it.custo)) }
    }

    private fun itensDe(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map {
        val o = a.getJSONObject(it)
        ItemValor(o.getString("nome"), o.getInt("qtd"), o.getDouble("preco"), o.optDouble("custo", 0.0))
    }

    private fun orcamentoJson(o: Orcamento) = JSONObject()
        .put("min", o.minutosEstimados).put("desconto", o.desconto).put("enviadoEm", o.enviadoEm)
        .put("aprovadoPor", o.aprovadoPor).put("aprovadoVia", o.aprovadoVia).put("aprovadoEm", o.aprovadoEm)
        .put("registradoPor", o.registradoPor).put("itens", itensJson(o.itensAprovados)).put("hora", o.valorHoraAprovado)
        .put("recusadoMotivo", o.recusadoMotivo).put("recusadoEm", o.recusadoEm)

    private fun orcamentoDe(o: JSONObject) = Orcamento(
        o.optInt("min"), o.optDouble("desconto", 0.0), o.optLong("enviadoEm"),
        o.optString("aprovadoPor"), o.optString("aprovadoVia"), o.optLong("aprovadoEm"), o.optString("registradoPor"),
        itensDe(o.optJSONArray("itens")), o.optDouble("hora", 0.0), o.optString("recusadoMotivo"), o.optLong("recusadoEm"),
    )

    private fun cobrancaJson(c: Cobranca) = JSONObject()
        .put("itens", itensJson(c.itens)).put("hora", c.valorHora).put("min", c.minutos).put("desconto", c.desconto)
        .put("pagamentos", JSONArray().apply {
            c.pagamentos.forEach {
                put(JSONObject().put("valor", it.valor).put("forma", it.forma.name).put("em", it.em).put("por", it.porNome).put("obs", it.obs))
            }
        })

    private fun cobrancaDe(o: JSONObject): Cobranca {
        val p = o.optJSONArray("pagamentos")
        return Cobranca(
            itensDe(o.optJSONArray("itens")), o.optDouble("hora", 0.0), o.optInt("min"), o.optDouble("desconto", 0.0),
            if (p == null) emptyList() else (0 until p.length()).map {
                val x = p.getJSONObject(it)
                Pagamento(x.getDouble("valor"), FormaPagamento.valueOf(x.getString("forma")), x.getLong("em"), x.optString("por"), x.optString("obs"))
            },
        )
    }

    private fun pecasJson(l: List<Peca>) =
        JSONArray().apply { l.forEach { put(JSONObject().put("nome", it.nome).put("quantidade", it.quantidade)) } }

    private fun pecasDe(p: JSONArray) =
        (0 until p.length()).map { Peca(p.getJSONObject(it).getString("nome"), p.getJSONObject(it).getInt("quantidade")) }

    private fun osDe(o: JSONObject): OrdemServico {
        val p = o.getJSONArray("pecas")
        return OrdemServico(
            numero = o.getInt("numero"),
            data = o.getLong("data"),
            aeronave = o.getString("aeronave"),
            cliente = o.getString("cliente"),
            tipo = TipoManutencao.valueOf(o.getString("tipo")),
            problema = o.optString("problema"),
            pecas = (0 until p.length()).map {
                Peca(p.getJSONObject(it).getString("nome"), p.getJSONObject(it).getInt("quantidade"))
            },
            tecnicoId = o.getString("tecnicoId"),
            tecnicoNome = o.getString("tecnicoNome"),
            registradaPorNome = o.optString("registradaPorNome"),
            assinadaEm = o.getLong("assinadaEm"),
            fotos = o.optJSONArray("fotos")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList(),
            serie = o.optString("serie"),
            unidadeId = o.optString("unidadeId"),
            unidadeNome = o.optString("unidadeNome"),
            categoria = o.optString("categoria"),
            retorno = o.optBoolean("retorno"),
            alertas = o.optJSONArray("alertas")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            versoes = o.optJSONArray("versoes")?.let { v -> (0 until v.length()).map { osDe(v.getJSONObject(it)) } } ?: emptyList(),
            autorizada = o.optBoolean("autorizada", true),
            orcamento = o.optJSONObject("orcamento")?.let { orcamentoDe(it) },
            cobranca = o.optJSONObject("cobranca")?.let { cobrancaDe(it) },
            telefone = o.optString("telefone"),
            status = runCatching { StatusOs.valueOf(o.optString("status")) }.getOrDefault(StatusOs.Recebido),
            historico = o.optJSONArray("historico")?.let { h ->
                (0 until h.length()).map {
                    val e = h.getJSONObject(it)
                    EventoStatus(StatusOs.valueOf(e.getString("status")), e.optString("obs"), e.optString("por"), e.getLong("em"))
                }
            } ?: emptyList(),
            finalizacao = o.optJSONObject("finalizacao")?.let { f ->
                val c = f.getJSONArray("checklist")
                Finalizacao(
                    servicoExecutado = f.getString("servico"),
                    minutosMaoDeObra = f.getInt("minutos"),
                    testeVoo = f.getBoolean("testeVoo"),
                    testeVooObs = f.optString("testeVooObs"),
                    checklist = (0 until c.length()).map { ItemChecklist(c.getJSONObject(it).getString("nome"), c.getJSONObject(it).getBoolean("ok")) },
                    pecasExtras = pecasDe(f.getJSONArray("pecasExtras")),
                    observacao = f.optString("obs"),
                    tecnicoId = f.getString("tecnicoId"),
                    tecnicoNome = f.getString("tecnicoNome"),
                    assinadaEm = f.getLong("assinadaEm"),
                )
            },
            entrega = o.optJSONObject("entrega")?.let { e ->
                Entrega(e.getString("retiradoPor"), e.getString("assinatura"), e.getLong("em"), e.optString("por"), e.optString("unidade"))
            },
            editadaPorNome = o.optString("editadaPorNome"),
            editadaEm = o.optLong("editadaEm"),
            confirmadaPorNome = o.optString("confirmadaPorNome"),
            proposta = o.optJSONObject("proposta")?.let { osDe(it) },
            propostaPorNome = o.optString("propostaPorNome"),
            propostaEm = o.optLong("propostaEm"),
        )
    }

    // ---------- Empresas (só o suporte SYNCRONAG cria) ----------

    private fun empresa(codigo: String): Empresa? {
        val o = JSONObject(prefs.getString(K_EMPRESAS, "{}")).optJSONObject(codigo) ?: return null
        return Empresa(codigo, o.getString("nome"), o.getBoolean("ativa"))
    }

    /** Contas de demonstração do modo de teste (no lugar do painel do suporte). */
    private fun semear() {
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
        prefs.edit().putString(K_EMPRESAS, empresas.toString()).putBoolean("semeado", true).apply()
        semearOrdens(empresas.getJSONObject("oficinademo").getString("nome"))
        logoExemplo("oficinademo")
    }

    /**
     * 30 OS de exemplo ao longo de um ano, nas duas unidades, para ver as pastas,
     * os gráficos e os alertas funcionando. Sempre as mesmas (sorteio com semente fixa).
     */
    private fun semearOrdens(nomeEmpresa: String) {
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

        val fotos = (1..3).mapNotNull { fotoExemplo(it) }
        val assinatura = assinaturaExemplo()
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
                    ent = Entrega(p.a.cliente.substringBefore(" ") + " (responsável)", assinatura, t, p.tec.nome, p.uni.nome)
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
        prefs.edit().putInt(K_ULTIMO + emp, feitas.size).apply()
    }

    /** Logo de exemplo da Oficina Demo (no lugar da que o suporte cadastraria). */
    private fun logoExemplo(empresa: String) = runCatching {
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
        Fotos.arquivoLogo(contexto, empresa).outputStream().use {
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Modo de teste: o ADM troca a logo (depois isso fica só no painel do suporte). */
    fun definirLogo(s: Sessao, uri: android.net.Uri): Boolean {
        exigeAdm(s)
        return Fotos.guardarLogo(contexto, s.empresa, uri)
    }

    /** Rabisco de assinatura para a OS de exemplo entregue. */
    private fun assinaturaExemplo(): String? = runCatching {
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
        Fotos.arquivo(contexto, nome).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        nome
    }.getOrNull()

    /** Imagem simples desenhada pelo app, só para as OS de exemplo terem fotos. */
    private fun fotoExemplo(n: Int): String? = runCatching {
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
        Fotos.arquivo(contexto, nome).outputStream().use {
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, it)
        }
        nome
    }.getOrNull()

    // ---------- Senhas (guardadas só como hash) ----------

    private fun confere(u: Usuario, senha: String): Boolean =
        b64(derivar(senha, Base64.decode(u.sal, Base64.NO_WRAP))) == u.hash

    private fun gerarHash(senha: String): Pair<String, String> {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return b64(sal) to b64(derivar(senha, sal))
    }

    private fun derivar(senha: String, sal: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(senha.toCharArray(), sal, 20_000, 256))
            .encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private companion object {
        const val K_EMPRESAS = "empresas"
        const val K_USUARIOS = "usuarios:"
        const val K_ORDENS = "ordens:"
        const val K_ULTIMO = "ultimo_numero:"
        const val K_AVISOS = "avisos:"
        const val K_UNIDADES = "unidades:"
        const val K_ATRASOS = "atrasos_avisados:"
        const val K_PLUGINS = "plugins:"
        const val VERSAO_DADOS = 5
        const val K_VALOR_HORA = "valor_hora:"
        const val K_PEDIDOS = "pedidos_plugins"
        const val K_ESTOQUE = "estoque:"
        const val K_MOVIMENTOS = "movimentos:"
        const val S_EMPRESA = "sessao_empresa"
        const val S_USUARIO = "sessao_usuario"
    }
}
