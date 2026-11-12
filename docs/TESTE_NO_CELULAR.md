# Testando no celular

Guia para instalar o Screen Mirror num aparelho real e validar com uma placa de captura.
Para os casos de teste em si, use [QA.md](QA.md). Este guia cobre como chegar até lá.

## 0. Antes de tudo: o CI precisa estar verde
O APK só existe se o build passar. Abra **https://github.com/Mathh19/screen-mirror/actions** e confira se o último
run do workflow **CI** na branch `feat/mvp` terminou com ✅. Se falhou, cole o log do job vermelho numa sessão do
Claude Code (`/cycle`): as falhas viram correções antes do teste.

## 1. O que você precisa
| Item | Detalhe |
|---|---|
| Celular/tablet | Android **10 ou mais novo**, com USB-C (ou micro-USB com OTG) |
| Placa de captura HDMI→USB | MS2109 (USB 2.0) ou MS2130 (USB 3.0); qualquer UVC com MJPEG |
| Adaptador OTG | USB-A fêmea → USB-C, se a placa tiver plugue USB-A |
| Fonte HDMI | notebook, console, Raspberry Pi, câmera… |
| (Opcional) PC com `adb` | para ver logs se algo der errado ([seção 5](#5-se-der-erro-coletar-logs)) |

> Dica: alguns celulares (Xiaomi, Oppo, Realme) têm **OTG desligado por padrão**: *Configurações › Conexões/Recursos
> adicionais › OTG*. Ele desliga sozinho após alguns minutos sem uso.

## 2. Baixar o APK
**Opção mais fácil — direto no celular, pelas Releases:** no navegador do celular, logado no GitHub (repo privado),
abra **https://github.com/Mathh19/screen-mirror/releases/latest** e toque em `ScreenMirror-vX.Y.Z.apk`.
Versões novas instalam por cima, sem desinstalar. Como publicar uma versão: [RELEASE.md](RELEASE.md).

**Opção A — build de teste do CI (para testar um commit que ainda não virou release):**
1. Em *Actions*, abra o run ✅ mais recente da `feat/mvp`.
2. No fim da página, em **Artifacts**, baixe **`app-debug`** (vem em `.zip`).
3. Extraia o `app-debug.apk`.

**Opção B — compilar no PC (ambiente já instalado nesta máquina):** `./gradlew :app:assembleDebug` na pasta do projeto
e use `app/build/outputs/apk/debug/app-debug.apk`. Com o celular conectado por adb: `./gradlew :app:installDebug`.

## 3. Instalar no celular
**Pelo próprio celular (sem PC):**
1. Envie o `app-debug.apk` para o celular (Google Drive, cabo, Telegram “mensagens salvas”…).
2. Toque no arquivo. O Android vai pedir para **permitir instalar apps desconhecidos** para o app que abriu o arquivo
   (Arquivos, Drive…). Permita e volte.
3. Toque em **Instalar**. Se o Play Protect avisar "app não verificado", toque em *Mais detalhes › Instalar assim mesmo*
   (esperado: o APK não vem da Play Store).

**Pelo PC (com `adb`):** `adb install -r app-debug.apk`

> ⚠️ **Atualizando para um APK de outro run do CI:** cada run assina o APK de debug com uma chave diferente.
> Se o Android disser *"App não instalado"* / *"conflito com pacote existente"*, **desinstale o Screen Mirror** e instale de novo.
> (Configurações salvas são perdidas; gravações na galeria ficam.)

## 4. Primeiro uso
1. Ligue a fonte HDMI na placa e a placa no celular (pelo OTG).
2. O Android pergunta *"Abrir Screen Mirror para lidar com…?"* → **OK** (marque *usar por padrão* para não perguntar sempre).
   - Se não perguntar: abra o app pelo ícone; ele detecta a placa sozinho.
3. Permissões, nesta ordem:
   - **Câmera**: obrigatória. O Android trata placas de captura como câmeras e não libera o USB sem ela.
   - **Acesso ao dispositivo USB**: aceite.
   - **Microfone**: para o áudio da placa (o Android trata a entrada de áudio da placa como microfone). Se negar, o vídeo funciona sem som.
4. A imagem da fonte deve aparecer. Toque na tela para ver os controles: ⚙️ ajustes · ⏺️ gravar.

### Roteiro mínimo (10 minutos)
| # | Faça | Esperado |
|---|---|---|
| 1 | Conectar a placa | Imagem aparece; pill no topo mostra resolução, fps e "fps reais" |
| 2 | ⚙️ › Resolução: trocar 1080p → 720p | Troca em até 2 s, sem tela preta permanente |
| 3 | ⚙️ › Taxa de quadros | Só aparecem fps que a placa suporta |
| 4 | ⚙️ › Tela: Ajustar / Preencher / Esticar / 1:1 | Imagem muda de enquadramento |
| 5 | ⚙️ › Áudio: ligar e mexer no volume | Som da fonte sai no celular |
| 6 | ⏺️ gravar 30 s, parar | Aviso "Gravação salva"; vídeo em *Galeria › Filmes/ScreenMirror* com som |
| 7 | Girar o celular | Imagem continua, sem reconectar |
| 8 | Desconectar a placa gravando | Arquivo salvo mesmo assim |

Roteiro completo: [QA.md › Casos manuais](QA.md#casos-manuais) (T-01..T-16).

## 5. Se der erro: coletar logs
A porta USB do celular está ocupada pela placa, então use **depuração sem fio** (Android 11+):
1. Instale o [Android Platform-Tools](https://developer.android.com/tools/releases/platform-tools) no PC (contém o `adb`).
2. No celular: *Configurações › Sobre o telefone* → toque 7× em **Número da versão** (ativa *Opções do desenvolvedor*).
3. *Opções do desenvolvedor › Depuração sem fio* → ligar → **Parear dispositivo com código**. Celular e PC na mesma rede Wi-Fi.
4. No PC:
   ```bash
   adb pair IP:PORTA_DE_PAREAMENTO     # digite o código mostrado no celular
   adb connect IP:PORTA                 # a porta exibida na tela principal de "Depuração sem fio"
   adb logcat -c                        # limpa o log
   adb logcat -s uvcstream:* MonitorController:* AndroidRuntime:E
   ```
5. Reproduza o problema e copie o que aparecer no terminal.

No Android 10 não há depuração sem fio: conecte o celular por cabo ao PC **sem a placa**, rode `adb tcpip 5555`,
desconecte, `adb connect IP_DO_CELULAR:5555`, e então ligue a placa.

## 6. Reportar
Use o template curto de [QA.md](QA.md#template-de-bug-curto): passos, esperado × obtido, modelo do celular + versão do Android,
modelo da placa, e o log da seção 5. Cole numa sessão do Claude Code com `/cycle` para virar correção.
