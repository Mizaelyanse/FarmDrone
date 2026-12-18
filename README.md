# SYNCRO Drone

App Android para registrar, catalogar e administrar as informações de uma oficina de drones.

## O que já tem
- Login com e-mail e senha (criar conta, entrar, sair)
- Tela inicial com o título e os menus: **Registrar ordem de serviço**, **Registros** e **Configurações**
- Configurações: conta, servidor, versão e "Sair da conta"

## Servidor (Firebase)
Sem o arquivo `app/google-services.json`, o app roda em **modo de teste**: as contas ficam salvas só no celular.
Com o arquivo, o login passa a usar o Firebase Authentication (nuvem do Google), sem mudar nada no código.

## APK de teste e prints
A cada push, o GitHub Actions compila o APK (aba **Actions** → execução → `syncro-drone-apk`)
e abre o app num emulador para tirar prints das telas, que ficam no ramo **prints**.
