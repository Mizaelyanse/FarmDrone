# SYNCRO Drone

App Android para registrar, catalogar e administrar as informações de uma oficina de drones.

## O que já tem
- Login por **Empresa + Usuário + Senha** (contas fornecidas pela SYNCRO Drone; não há cadastro pelo app)
- Cada empresa vê só os próprios dados
- Perfis: **Administrador** (cadastra/altera/bloqueia técnicos, exclui OS) e **Técnico** (registra e vê OS)
- **Registrar ordem de serviço**: data, aeronave, cliente, preventiva/corretiva, problema, peças com quantidade,
  mecânico (só nomes cadastrados) e **assinatura com a senha de login** do mecânico
- **Registros**: lista com busca e detalhe de cada OS

## Servidor
Por enquanto o app roda em **modo de teste**: o "servidor" fica dentro do celular (`Dados.kt`, classe `Servidor`),
com a mesma organização do banco na nuvem. No fim, essa classe passa a usar o Firebase sem mudar as telas.

Contas de exemplo do modo de teste:

| Empresa | Usuário | Senha | Perfil |
|---|---|---|---|
| Oficina Demo | admin | admin123 | Administrador |
| Oficina Demo | carlos | carlos123 | Técnico |
| Outra Oficina | admin | outra123 | Administrador |

## APK de teste e prints
A cada push, o GitHub Actions compila o APK (aba **Actions** → execução → `syncro-drone-apk`)
e abre o app num emulador para tirar prints das telas, que ficam no ramo **prints**.
