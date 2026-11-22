# Arquitetura

> Dono: **Dev**. Mudança estrutural ou nova dependência ⇒ novo ADR aqui.

## ADR-001 — Stack: Kotlin (app) + Rust (núcleo USB nativo)
**Problema técnico central:** placas de captura HDMI→USB (MS2109, MS2130…) entregam vídeo por **transferência isócrona**.
A API Java `UsbDeviceConnection` só faz control/bulk/interrupt — **isócrono exige código nativo** falando com o
`usbfs` do kernel via `ioctl`. Por isso apps como "USB Camera" usam libusb/libuvc em C.

| Opção | Prós | Contras | Veredito |
|---|---|---|---|
| Camera2 API "EXTERNAL" | zero código nativo | só funciona se o fabricante habilitar o HAL — maioria dos celulares não | ❌ como base |
| libusb + libuvc (C) via NDK | maduro, usado pelo mercado | C parseando dados de um dispositivo não confiável = risco de memória; libuvc com manutenção irregular | ❌ |
| Flutter / React Native | UI multiplataforma | ainda precisam do mesmo núcleo nativo + ponte extra; iOS não ajuda (USB host bloqueado no iPhone) | ❌ |
| **Kotlin + Rust (usbfs direto)** | Rust = segurança de memória no parser de pacotes; sem libusb/libuvc; toolchain oficial (rustup, cargo-ndk) | requer rustup + NDK no build | ✅ |

**Divisão de responsabilidades (mínimo nativo possível):**
- **Rust** (`native/`): só o que a plataforma não faz — fila de URBs isócronos/bulk via `usbfs`, parse do cabeçalho
  de payload UVC e montagem de quadros com limite de memória. Crates: `jni`, `libc` (mantidos, amplamente usados).
- **Kotlin** (`app/`): permissões, descritores, negociação probe/commit (control transfer pela API oficial),
  decodificação MJPEG com `BitmapFactory` (libjpeg-turbo do sistema) e YUY2→ARGB em Kotlin (`media/Yuy2.kt`,
  `IntArray` + `Bitmap` reutilizados), render, áudio, gravação, UI.

## ADR-002 — Áudio pela pilha nativa do Android
O kernel do Android já expõe a interface de áudio (UAC) da placa como `AudioDeviceInfo.TYPE_USB_DEVICE`.
`AudioRecord` (dispositivo preferido = placa) → `AudioTrack` low-latency. Zero código de UAC próprio.
Só a interface de **vídeo** é reivindicada pelo app; a de áudio fica com o kernel.

## ADR-006 — Áudio direto por USB (UAC1) como fallback
Teste em aparelho real: o Android de muitos celulares **não expõe** a placa como entrada de áudio
("a placa não expôs entrada de áudio"), então o caminho do ADR-002 sozinho deixa o app mudo.
Fallback: `UsbAudioInput` abre uma **segunda** `UsbDeviceConnection` (completions do usbfs são por fd, assim áudio e
vídeo nunca reapam URBs um do outro), reserva a interface AudioStreaming, escolhe o alt 48 kHz/16-bit estéreo e
lê PCM isócrono pelo mesmo núcleo Rust (`startAudio`/`readAudio`, ring de 250 ms alinhado a quadros de 4 bytes).
Quirk MS2109 (igual ao Linux): anuncia 96 kHz mono, envia 48 kHz estéreo. UAC2 ainda não suportado (`ponytail:`).
Ordem: entrada do sistema (se existir e houver RECORD_AUDIO) → USB direto (não precisa de permissão de microfone).

## ADR-003 — Render e gravação via `Surface.lockHardwareCanvas`
Quadro decodificado (Bitmap reutilizado) é desenhado pela GPU no `SurfaceView` (preview) e, gravando,
na `Surface` de entrada do encoder H.264 (`MediaCodec`). Escala/recorte (RF-04) = retângulo de destino do `drawBitmap`.
Áudio PCM é duplicado (tee) para o encoder AAC. `MediaMuxer` → MP4 em `MediaStore` (sem permissão de armazenamento).
`ponytail:` upload de textura por quadro; se 4K60 for requisito, migrar para decodificação direto em textura (GLES/Vulkan).

## ADR-007 — Uma sessão de codificador para gravação e replay (RN-13)
`media/Recorder` deixou de ser "um arquivo": é a **sessão** H.264 + AAC, aberta enquanto houver gravação **ou** replay ligado
(replay desligado = mesmo ciclo de antes: abre ao gravar, fecha ao parar). Um encoder só, com dois consumidores (sem interface):
- **gravação**: `MediaMuxer` novo; vídeo entra a partir do **próximo keyframe** (pedido com `REQUEST_SYNC_FRAME`), áudio com pts ≥ o desse keyframe;
- **replay**: `ReplayRing`, anel das amostras já codificadas (bytes + pts + flags) num `SharedMemory` (ashmem: até 128 MB fora do
  limite do heap Java, liberado em `close()`, não pelo GC). Sempre começa num keyframe: tempo e espaço são liberados por GOP inteiro.
  "Salvar replay" congela o anel, escreve num MP4 novo (`Replay_<data>.mp4`, mesmo caminho/IS_PENDING da gravação) e o zera.
Gravação e replay juntos usam o mesmo encoder. Trocar modo/fps, desconectar ou ir para o fundo (RN-07/12) fecha a sessão (zera o anel).
Durações oferecidas = `replayDurations()`: (s + 1 GOP) × (vídeo + AAC) × 1,2 ≤ 128 MB. Ex.: 1080p30 → 30/60/120 s, 1080p60 → 30/60 s,
4K30 → 30 s, 4K60 (40 Mb/s) → nenhuma.
GOP de 1 s (`KEY_I_FRAME_INTERVAL` 1, já era o da gravação): o corte do replay erra no máximo 1 s. Custo: o bitrate alvo não muda
(o arquivo tem o mesmo tamanho); a qualidade cai pouco (~5–10 % dos bits vão para I-frames a mais que um GOP de 2–5 s).
`ponytail:` anel só em memória e zerado após cada salvamento (fica congelado enquanto escreve); se 2 min a 1080p60/4K precisarem
caber, anel em arquivo no cache; se clipes seguidos sobrepostos importarem, cursor de despejo em vez de congelar.

## ADR-004 — UI Jetpack Compose + Material 3, sem ViewModel
Activity declara `configChanges` (rotação não reinicia o stream). Estado vive em `MonitorController`
(classe simples, dona do ciclo de vida do dispositivo). Persistência: `SharedPreferences`.
Sem DI framework, sem Room, sem DataStore — não há necessidade hoje.

## ADR-005 — Fonte Satoshi baixada no build
A licença ITF FFL permite **embutir** a fonte no app, mas proíbe **redistribuir** os arquivos (inclusive em repositórios).
Por isso os `.otf` não são versionados: a task `satoshiFonts` baixa o zip oficial da Fontshare, confere o **SHA-256 fixado**
e extrai Regular/Medium/Bold para `app/build/generated/fontRes/font/`. Se a Fontshare publicar nova versão, o build falha
de propósito: revise a licença nova e atualize o hash em `app/build.gradle.kts`.
O texto do `tv_banner.xml` são **contornos** (paths) da Satoshi Bold/Medium gerados offline com fontTools: uso como arte/logotipo, permitido pela ITF FFL; nenhum arquivo de fonte é versionado.

## Camadas (clean architecture enxuta)
```
ui/       Compose: MonitorScreen, Theme (tokens do design system)      → depende de app/, domain/
app/      MonitorController: orquestra casos de uso, estado observável  → depende de usb/, media/, domain/
usb/      UvcDescriptors (parser puro), UvcCamera (probe/commit/stream), UvcNative (JNI)
media/    FrameRenderer, VideoPipeline (MJPEG/YUY2), AudioMonitor, Recorder (sessão de encoder), ReplayRing
domain/   modelos e regras puras (VideoMode, ScaleMode, seleção de modo RN-03, alt setting)
native/   Rust: usbfs URB loop + montagem de quadros UVC
```
Regras de dependência: `domain` não importa Android. `usb`/`media` não conhecem UI.

## Threads e fluxo de dados
```
[placa] ─iso URBs─▶ Rust thread "uvc-stream" ─quadro completo (slot "último quadro", descarta antigos)─┐
                                                                                                     ▼
                                Kotlin thread "decode": nextFrame() → BitmapFactory(inBitmap) → drawBitmap
                                  (YUY2: yuy2ToArgb → IntArray → Bitmap.setPixels, ambos reutilizados) ┤
                                                                       ├─▶ SurfaceView (preview)
                                                                       └─▶ encoder Surface (se gravando ou replay, ADR-007)
[placa áudio] → AudioRecord thread "audio" → AudioTrack (+ tee PCM → encoder AAC se gravando ou replay)
[microfone] → AudioRecord thread "narration" → PcmMixer (RN-19, só com narração + sessão de encoder) → mistura no tee, nunca no AudioTrack
Saída dos encoders → MediaMuxer (gravação) e/ou ReplayRing (replay).
Muxer: sincronizado (lock), inicia quando todas as trilhas têm formato.
```
Latência: slot de 1 quadro (sempre o mais novo), buffers de áudio mínimos.

## Interface JNI (`io.screenmirror.usb.UvcNative`)
| Função | Contrato |
|---|---|
| `start(fd, endpoint, packetSize, iso, maxFrameSize): Boolean` | inicia thread; um stream por vez (RN-10) |
| `nextFrame(buf: ByteArray, timeoutMs): Int` | >0 bytes copiados · 0 timeout · -1 parado/erro · -2 buffer pequeno |
| `stop()` | idempotente; bloqueia até a thread terminar (antes de fechar a conexão USB) |

## Build
Gradle (AGP 8.7, Kotlin 2.1, compileSdk 35, minSdk 29). Task `cargoBuild` roda `cargo ndk` antes do `preBuild`
e joga as `.so` em `app/build/rustJniLibs`. ABIs: arm64-v8a, armeabi-v7a, x86_64.
