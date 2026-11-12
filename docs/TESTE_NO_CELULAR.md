# Testando no celular

Guia para instalar o Screen Mirror num aparelho real e validar com uma placa de captura.
Para os casos de teste em si, use [QA.md](QA.md). Este guia cobre como chegar até lá.

## Resumo (caminho mais curto)
1. No celular, abra o navegador **logado no GitHub** → **https://github.com/Mathh19/screen-mirror/releases/latest**.
2. Toque em `ScreenMirror-vX.Y.Z.apk` → baixe → abra o arquivo → **Instalar**.
3. Ligue fonte HDMI → placa → OTG → celular, aceite as permissões (**Câmera**, **USB**, **Microfone**). Pronto.

Os detalhes de cada passo estão abaixo.

## 1. O que você precisa
| Item | Detalhe |
|---|---|
| Celular/tablet | Android **10 ou mais novo**, com USB-C (ou micro-USB com OTG) |
| Placa de captura HDMI→USB | MS2109 (USB 2.0) ou MS2130 (USB 3.0); qualquer UVC com MJPEG |
| Adaptador OTG | USB-A fêmea → USB-C, se a placa tiver plugue USB-A |
| Fonte HDMI | notebook, console, Raspberry Pi, câmera… |
| Conta GitHub logada no celular | o repositório é **privado**: sem login o link da release dá 404 |
| (Opcional) PC com `adb` | para ver logs se algo der errado ([seção 5](#5-se-der-erro-coletar-logs)) |

> Dica: alguns celulares (Xiaomi, Oppo, Realme) têm **OTG desligado por padrão**: *Configurações › Conexões/Recursos
> adicionais › OTG*. Ele desliga sozinho após alguns minutos sem uso.

## 2. Baixar o APK
**Recomendado — Releases (versão assinada, atualiza por cima):**
1. No navegador do celular, entre em **github.com** com sua conta (uma vez só).
2. Abra **https://github.com/Mathh19/screen-mirror/releases/latest**.
3. Em *Assets*, toque em **`ScreenMirror-vX.Y.Z.apk`**. Se o Chrome avisar *"este tipo de arquivo pode ser perigoso"*,
   toque em **Baixar mesmo assim** (é o aviso padrão para qualquer APK fora da Play Store).
4. (Opcional) Compare o SHA-256 com o arquivo `.sha256` da mesma release.

Se *Actions › Release* estiver vermelho ou a release não aparecer, a versão não foi publicada: veja [RELEASE.md](RELEASE.md).

**Alternativa — build de teste do CI** (um commit que ainda não virou release; APK de *debug*):
*Actions* › run ✅ do workflow **CI** › *Artifacts* › **`app-debug`** (.zip) → extraia o `app-debug.apk` e envie ao celular.

**Alternativa — compilar no PC:** `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`,
ou com o celular no adb: `./gradlew :app:installDebug`.

## 3. Instalar no celular
1. Abra o APK baixado (notificação do download ou app *Arquivos › Downloads*).
2. Na primeira vez, o Android pede para **permitir instalar apps desconhecidos** para o navegador/app que abriu o arquivo.
   Permita e volte.
3. Toque em **Instalar**. Se o Play Protect avisar "app não verificado", toque em *Mais detalhes › Instalar assim mesmo*
   (esperado: o APK não vem da Play Store).

**Pelo PC (com `adb`):** `adb install -r ScreenMirror-vX.Y.Z.apk`

**Atualizar:** baixe a release nova e instale por cima. Configurações e gravações são mantidas.

> ⚠️ **Trocando entre APK de release e APK de debug** (ou entre debugs de runs diferentes do CI): as chaves de assinatura
> são diferentes. Se o Android disser *"App não instalado"* / *"conflito com pacote existente"*, **desinstale o
> Screen Mirror** e instale de novo. As configurações salvas são perdidas; as gravações na galeria ficam.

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
