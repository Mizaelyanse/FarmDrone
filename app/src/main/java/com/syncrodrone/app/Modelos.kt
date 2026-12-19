package com.syncrodrone.app

import java.text.Normalizer

/*
 * Modelos do app: empresas, pessoas, unidades e ordens de serviço.
 * (Plugins, estoque e financeiro ficam em ModelosPlugins.kt.)
 */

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
    // Proteção contra chute de senha (login e assinatura)
    val falhas: Int = 0,
    val esperaAte: Long = 0,
    val travado: Boolean = false, // errou demais: só o ADM (ou o suporte, se for ADM) destrava
    val excluido: Boolean = false, // conta excluída a pedido (LGPD): sem login; o nome fica só nas OS assinadas
)

/** Pedido de exclusão de conta (LGPD), atendido pelo suporte SYNCRONAG. */
data class PedidoExclusao(
    val id: String,
    val empresa: String,
    val empresaNome: String,
    val usuarioId: String,
    val nome: String,
    val contato: String,
    val motivo: String,
    val em: Long,
    val concluidoEm: Long = 0,
    val concluidoPor: String = "",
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
    Aguardando("Aguardando"), // espera por outro motivo (cliente etc.); o motivo vai na observação
    Pronto("Pronto"),
    Entregue("Entregue");

    val aberta get() = this != Entregue

    companion object {
        /** Status que se escolhe à mão (Pronto vem do "Finalizar"; Entregue, da entrega). */
        val manuais = listOf(Recebido, EmDiagnostico, AguardandoPeca, Aguardando, EmManutencao)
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
    val cpf: String = "", // CPF de quem retirou (só números)
    val terceiro: Boolean = false, // quem retirou não é o proprietário
    val proprietarioNome: String = "",
    val cpfProprietario: String = "",
)

/** Só os números do CPF. */
fun soNumerosCpf(cpf: String) = cpf.filter { it.isDigit() }

/** CPF válido (11 dígitos, dígitos verificadores certos, não todos iguais). */
fun cpfValido(cpf: String): Boolean {
    val d = soNumerosCpf(cpf).map { it - '0' }
    if (d.size != 11 || d.all { it == d[0] }) return false
    fun dv(n: Int): Int {
        val soma = (0 until n).sumOf { d[it] * (n + 1 - it) }
        val r = soma * 10 % 11
        return if (r == 10) 0 else r
    }
    return dv(9) == d[9] && dv(10) == d[10]
}

/** CPF para fora do app (PDF, listas): 529.***.***-25 */
fun mascararCpf(cpf: String): String {
    val n = soNumerosCpf(cpf)
    return if (n.length != 11) "" else "${n.substring(0, 3)}.***.***-${n.substring(9)}"
}

/** 12345678909 → 123.456.789-09 */
fun formatarCpf(cpf: String): String {
    val n = soNumerosCpf(cpf)
    return if (n.length != 11) cpf else "${n.substring(0, 3)}.${n.substring(3, 6)}.${n.substring(6, 9)}-${n.substring(9)}"
}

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
