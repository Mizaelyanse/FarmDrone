# SYNCRONAG

App Android para controle de manutenção de oficinas (hoje focado em drones): entrada, andamento,
saída, peças, auditoria e histórico de cada aeronave. Várias empresas no mesmo app, cada uma
vendo só os próprios dados.

## O que o app faz
- **Login** por Empresa + Usuário + Senha (contas fornecidas pela SYNCRONAG)
- **Perfis**: Administrador (equipe, unidades, edições, gráficos, plugins) e Técnico (registra e acompanha)
- **Unidades** (oficinas da empresa): técnico ligado a uma unidade, OS nasce nela, transferência com motivo
- **Registrar OS**: tudo obrigatório (cliente, telefone, aeronave, série, categoria, problema, peças ou
  "nenhuma", fotos) e assinatura do mecânico com a senha de login
- **OS em andamento**: por status e unidade, atraso acima de 7 dias úteis, finalizar e entregar com assinatura do cliente
- **Registros**: pastas por ano e mês, visão por aeronave, busca e filtros; PDF de cada OS
- **Auditoria**: nada é apagado; edição do técnico fica pendente para o ADM; versões anteriores guardadas
- **Alertas automáticos**: retorno, mesmo problema (com o que verificar), mesma peça, padrão da frota, atraso
- **Gráficos** (ADM) e **avisos/notificações** para o ADM
- **Plugins** liberados pela SYNCRONAG: *Estoque e Financeiro* (estoque por unidade, orçamento com
  aprovação do cliente, cobrança e aba Financeiro). Em breve: acompanhamento do cliente, clientes e frota, garantia.

## Organização do código (`app/src/main/java/com/syncrodrone/app`)

| Parte | Arquivos | O que tem |
|---|---|---|
| Modelos | `Modelos.kt`, `ModelosPlugins.kt` | Empresa, pessoas, unidades, OS, estoque, orçamento, cobrança |
| Armazenamento | `Armazenamento.kt` | Onde os dados ficam (hoje o celular). **Única parte que muda no Firebase** |
| Regras ("servidor") | `Servidor.kt` (login e permissões) e `ServidorEquipe`, `ServidorOrdens`, `ServidorAvisos`, `ServidorPlugins`, `ServidorEstoque`, `ServidorFinanceiro`, `JsonOrdens` | Tudo o que pode ou não pode, um arquivo por assunto. As telas só chamam estas funções |
| Alertas | `Inteligencia.kt` | Regras de reincidência, atraso e dias úteis |
| Telas | `Tela*.kt`, `Detalhe*.kt`, `ListasOs.kt`, `Componentes*.kt` | Interface (Jetpack Compose) |
| Arquivos | `Fotos.kt`, `Pdf.kt`, `PdfOrcamento.kt`, `Notificacoes.kt` | Fotos comprimidas, PDFs, notificações |
| Exemplo | `DadosExemplo.kt` | Dados do modo de teste |

## Testes
`app/src/test` tem os testes automáticos das regras que não podem quebrar: login e empresas separadas,
permissões, unidades, OS e edição com versões, avisos, plugins, estoque (baixa e saldo), orçamento,
autorização e cobrança, alertas e dias úteis. Rodam a cada push, antes de gerar o APK:

```
gradle testDebugUnitTest
```

## Modo de teste
Os dados ficam só no celular. Contas de exemplo (aparecem como botões no login):

| Empresa | Usuário | Senha | Perfil |
|---|---|---|---|
| Oficina Demo | admin | admin123 | Administrador |
| Oficina Demo | carlos | carlos123 | Técnico (Ribeirão Preto) |
| Oficina Demo | marcos | marcos123 | Técnico (Uberaba) |
| Outra Oficina | admin | outra123 | Administrador |
| SYNCRONAG | suporte | syncro123 | Suporte (aprova plugins) |

## APK de teste e prints
A cada push, o GitHub Actions roda os testes e gera dois APKs (aba **Actions** → execução):
- `syncronag-apk`: APK de teste (com as contas de exemplo no login);
- `syncronag-apk-loja`: versão da loja, com R8 (código encolhido e embaralhado), sem contas de exemplo.

Os prints no emulador rodam **só quando pedidos** (para economizar minutos do Actions): botão
**Run workflow** na aba Actions, ou `[prints]` na mensagem do commit. Fluxo principal no ramo **prints**;
plugins (usando a versão da loja) no ramo **prints-plugins**.

## Segurança
- Senhas guardadas só como hash (PBKDF2 com sal); a senha também é a assinatura nas OS.
- Limite de tentativas (login e assinatura): 4 erros → espera de 1 minuto; mais 2 erros → travado até
  o ADM destravar (ADM travado: o suporte SYNCRONAG destrava). Cada um troca a própria senha confirmando a atual.
- Permissões conferidas nas regras (não só nas telas) e cobertas pelos testes.
- Na versão real, a segurança passa para o servidor (Firebase: regras, Auth com 2 etapas, App Check).
