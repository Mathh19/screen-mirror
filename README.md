# Screen Mirror

Transforme qualquer celular, tablet ou TV box Android em um **monitor HDMI portátil**.

```
[console / câmera / PC / Raspberry] ──HDMI──▶ [placa de captura USB] ──USB-OTG──▶ [Android]
```

Funciona com placas de captura HDMI→USB baratas (UVC), como MS2109 e MS2130, sem root.

## Funcionalidades

| | |
|---|---|
| 🖥️ **Monitor em tela cheia** | baixa latência, tela imersiva, controles somem sozinhos |
| 📐 **Resolução** | escolha entre as resoluções que a placa anuncia (até 4K se a placa suportar) |
| 🎞️ **Taxa de quadros** | 60/50/30… fps conforme a resolução escolhida, com fps real medido na tela |
| 🔲 **Tamanho de tela** | Ajustar (sem cortes), Preencher (sem bordas), Esticar, 1:1 (pixel nativo) |
| 🔊 **Áudio** | som HDMI tocado no alto-falante/fone do aparelho, com volume próprio |
| ⏺️ **Gravação** | MP4 (H.264 + AAC) na resolução da fonte, salvo em *Filmes/ScreenMirror* |
| 💾 **Memória** | lembra a última resolução, fps, modo de tela e áudio |
| 🔒 **Privacidade** | sem internet, sem conta, sem analytics — nada sai do aparelho |

## Requisitos de uso

- Android **10+** com suporte a **USB Host/OTG** (quase todos os celulares com USB‑C).
- Placa de captura **UVC** que ofereça **MJPEG** (praticamente todas; formatos YUY2/NV12 aparecem como "não suportado").
- Adaptador OTG (USB‑A fêmea → USB‑C) se a placa tiver plugue USB‑A.

> 📱 **Primeira vez testando num aparelho?** Siga o passo a passo em [docs/TESTE_NO_CELULAR.md](docs/TESTE_NO_CELULAR.md)
> (baixar o APK do CI, instalar, permissões, roteiro rápido e como coletar logs).

### Como usar
1. Ligue a fonte HDMI na placa e a placa no aparelho.
2. O Android pergunta se deseja abrir o **Screen Mirror** → aceite (marque "usar por padrão" para não perguntar de novo).
3. Toque na tela para mostrar os controles: ⚙️ ajustes · ⏺️ gravar.
4. Na primeira vez que o áudio for usado, permita o microfone (o Android trata a entrada de áudio da placa como microfone USB).

## Arquitetura

Kotlin (app) + Rust (núcleo USB). Detalhes e decisões em [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
Visual: design system "Glass Console" (preto, vidro `#1C1A26`, gradiente `#6667FD → #66FDB1`, fonte Satoshi) em
[docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md). Ícone: [docs/brand/icon.svg](docs/brand/icon.svg).

**Por que Rust?** Placas de captura transmitem vídeo por transferências USB *isócronas*, que a API Java do Android
não oferece. É preciso código nativo falando direto com o kernel (`usbfs`). Esse código lê bytes de um dispositivo
externo não confiável — Rust garante segurança de memória exatamente onde C/C++ seria mais perigoso.
Todo o resto usa o próprio Android: decodificação JPEG do sistema, `MediaCodec` para gravar, `AudioRecord`/`AudioTrack`
para áudio, Jetpack Compose para UI.

```
native/                 Rust: fila de URBs usbfs + montagem de quadros UVC (com teto de memória)
app/src/main/java/io/screenmirror/
  domain/               regras puras (modos de vídeo, escala, escolha de alt setting) — sem Android
  usb/                  descritores UVC, negociação probe/commit, ponte JNI
  media/                render (GPU), pipeline de decodificação, áudio, gravador MP4
  app/                  MonitorController: estado, threads, persistência
  ui/                   Compose: tokens do design system, componentes, tela, Activity
docs/                   produto, arquitetura, design system, QA, segurança, status
.claude/                agentes (PO, dev, design, QA, segurança) e skills do projeto
```

Fluxo: `placa → URBs (thread Rust) → último quadro MJPEG → decodifica (Bitmap reutilizado) → GPU → tela (+ encoder H.264 se gravando)`.
O áudio segue `placa → AudioRecord → AudioTrack (+ AAC se gravando)`.

## Compilando

### Pré-requisitos (sem Android Studio)
| Ferramenta | Versão | Onde (nesta máquina) |
|---|---|---|
| JDK (Eclipse Temurin) | 17 | `D:\DevTools\jdk-17` (`JAVA_HOME`) |
| Android SDK: platform 35, build-tools 35.0.0, platform-tools | — | `D:\DevToolsndroid-sdk` (`ANDROID_HOME`) |
| Android NDK | 27.2.12479018 | `D:\DevToolsndroid-sdk
dk.2.12479018` |
| Rust (rustup, host `x86_64-pc-windows-gnu`) + targets Android | stable | `~/.cargo`, `~/.rustup` |
| cargo-ndk | 4.1.2 | `~/.cargo/bin` |
| Gradle | 8.11.1 | via `./gradlew` (wrapper versionado, SHA-256 fixado) |

`local.properties` (fora do git) aponta o SDK: `sdk.dir=D\:/DevTools/android-sdk`.

Para reproduzir em outra máquina:
```bash
# JDK 17: https://adoptium.net  ·  Android command-line tools: https://developer.android.com/studio#command-tools
android sdk install "platforms;android-35" "build-tools;35.0.0" "platform-tools" "ndk;27.2.12479018"
# Rust: https://rustup.rs (no Windows sem Visual Studio, use --default-host x86_64-pc-windows-gnu)
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --version =4.1.2 --locked
```
(Android Studio também serve: SDK Manager → SDK 35 + NDK 27.2.12479018.)

### Build
```bash
./gradlew :app:assembleDebug        # compila Rust (cargo ndk --locked) + app → app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug         # instala no aparelho conectado (adb)
./gradlew :app:lintDebug            # Android Lint (o CI falha com erro de lint)
```
A task `cargoBuild` roda automaticamente antes do build e coloca as `.so` em `app/build/rustJniLibs`.
A task `satoshiFonts` baixa a fonte Satoshi da Fontshare **no primeiro build** (precisa de internet nessa hora), confere o hash
e a extrai para `app/build/generated/fontRes`. Os arquivos da fonte nunca vão para o git (a licença proíbe redistribuição).

### Instalação por APK (distribuição atual — sem Play Store)
- **Teste rápido:** `./gradlew :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`. Copie para o aparelho e abra
  (o Android pede para permitir "instalar apps desconhecidos" para o app usado na instalação).
- **APK para uso contínuo (release):** no Android Studio, *Build › Generate Signed App Bundle / APK › APK*, crie uma keystore
  e gere o release. **Guarde a keystore e a senha fora do repositório** (o `.gitignore` já bloqueia `*.jks`/`*.keystore`):
  atualizações futuras precisam ser assinadas com a mesma chave, senão o Android recusa instalar por cima.

### Testes
```bash
cd native && cargo test             # montagem de quadros UVC, limites, pacotes malformados
./gradlew :app:testDebugUnitTest    # parser de descritores (inclusive entradas hostis), regras, probe/commit
```
CI (testes Rust + `cargo audit`, testes Kotlin e APK debug): [.github/workflows/ci.yml](.github/workflows/ci.yml).
Roteiro de testes manuais em aparelho: [docs/QA.md](docs/QA.md).

## Segurança
- O dispositivo USB é tratado como **hostil**: descritores, respostas de controle e pacotes de vídeo são validados com limites rígidos (quadro máx. 16 MiB).
- `unsafe` em Rust restrito ao módulo `usbfs`, cada bloco justificado.
- Única permissão: microfone (para o áudio da placa). Sem `INTERNET`. Backup desligado.
- Arquivos gravados via MediaStore, sem acesso amplo ao armazenamento.

Modelo de ameaças e checklist: [docs/SECURITY.md](docs/SECURITY.md).

## Solução de problemas
| Sintoma | Causa provável / solução |
|---|---|
| Nada acontece ao conectar | Aparelho sem OTG, ou OTG desligado nas configurações (alguns Xiaomi/Oppo) |
| "A placa não oferece MJPEG" | Placa só YUY2 — ainda não suportada (backlog) |
| Imagem trava em 1080p60 | Banda USB 2.0 no limite: use 1080p30 ou 720p60 |
| Sem som | Permita o microfone; algumas placas só expõem áudio após alguns segundos |
| "Não foi possível gravar nesta resolução" | O encoder H.264 do aparelho não suporta esse tamanho (ex.: 4K em aparelho de entrada) |

## Desenvolvimento com agentes (Claude Code)
O projeto é guiado por agentes especializados definidos em [.claude/agents/](.claude/agents/):

| Agente | Papel |
|---|---|
| **po** | Coordena, decide produto/regras de negócio, divide demandas; só consulta o dono do projeto no que só ele pode decidir |
| **dev** | Implementa com arquitetura limpa, performance e segurança |
| **design** | Mantém o design system e revisa a fidelidade da UI |
| **qa** | Valida regras de negócio e caça bugs |
| **security** | Revisa e ataca o app em busca de vulnerabilidades |

Skills: `/cycle` (roda um ciclo completo como PO), `/handoff` (salva ponto de retomada), `/commit` (padrão de commits).
Para retomar o trabalho em uma nova sessão: abra o Claude Code na pasta e rode **`/cycle`** — ele começa por [docs/STATUS.md](docs/STATUS.md).

### Convenções
- [Conventional Commits](https://www.conventionalcommits.org/) (`feat(ui): …`, `fix(native): …`), commits atômicos, sem co‑autoria de IA.
- Trabalho em branches `feat/*` / `fix/*`; nunca direto na `main`.
- Nova dependência só de fonte oficial e mantida, com versão fixa e ADR.

## Roadmap
Veja o backlog em [docs/STATUS.md](docs/STATUS.md). Próximos: suporte YUY2, captura de tela (foto), gravação em segundo plano,
banner para Android TV, iPadOS (UVC nativo no iPadOS 17+).

## Licença
**Proprietária — todos os direitos reservados** ([LICENSE](LICENSE)). Componentes de terceiros e suas licenças:
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). A fonte Satoshi é usada sob a ITF Free Font License.
