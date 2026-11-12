# Status do projeto

> Ponto de retomada. Mantido pelo PO via `/handoff`. Leia isto primeiro; não releia o histórico do git.

## Última sessão
- Data: 2026-11-12 (ciclo 2) · Branch: `feat/mvp` · Último commit: ver `git log -1 --oneline`
- Ambiente da sessão **não tinha** Java, Android SDK nem Rust → nada foi compilado nem executado. Revisões feitas de forma estática.

## Feito (ciclo 1 — MVP)
- Guias, agentes (po/dev/design/qa/security) e skills (`/cycle`, `/handoff`, `/commit`).
- ADR-001..004: Kotlin + Compose (app) e Rust com usbfs (núcleo), áudio pela pilha nativa, render/gravação via `lockHardwareCanvas`.
- `native/`: fila de URBs isócronos/bulk, montagem de quadros UVC com teto de 16 MiB, ponte JNI e testes.
- `usb/`: parser de descritores (inclusive companion USB 3) e probe/commit, com testes de entrada hostil.
- `domain/`: RN-01/02/03, escala RF-04, escolha de alt setting, com testes.
- `media/`: preview, decodificação MJPEG, AudioMonitor (RF-05), Recorder MP4 (RF-06, RN-05..08).
- `app/` + `ui/`: MonitorController, design system "Glass Console", tela responsiva, permissões CAMERA, USB e áudio.
- Revisões do ciclo 1: corrigidos BUG-01..05, SEC-01/02, falta da permissão CAMERA e os itens de prioridade alta do design.
- Decisões do usuário (U-01..U-04) aplicadas: paleta e fonte Satoshi da referência (ADR-005), ícone adaptativo (docs/brand/icon.svg),
  `SignalRing` no estado vazio, distribuição por APK, licença proprietária + THIRD_PARTY_NOTICES.
- Ciclo 2: B-12 CI (`.github/workflows/ci.yml`, actions fixadas por SHA, Dependabot), B-03/B-04 (D-pad, Back fecha painel,
  timer `Type.Metric`, foco em Switch/Slider), B-05 (literais → tokens), B-13 (Sobre + licenças com texto Apache-2.0 embutido).
  Revisões ciclo 2: QA BUG-01..03, SEC-01/02, design (Back, 48dp, TalkBack) corrigidos.

## Em andamento
- Nada pela metade.

## Próximo passo
0. **CI:** repo privado `github.com/Mathh19/screen-mirror` (remote `origin`), `main` e `feat/mvp` enviadas em 2026-11-12.
   Ler o resultado do workflow `CI` em Actions (ou `gh run view --log-failed` se o gh CLI estiver instalado) e corrigir as falhas.
   Esta é a primeira compilação real do projeto.
1. **Alternativa local:** instalar o NDK 27.2 e o rustup com cargo-ndk (README › Compilando) e rodar `cd native && cargo test` e `./gradlew :app:testDebugUnitTest`. Corrigir eventuais erros de compilação, que são o primeiro risco porque o código nunca foi compilado.
2. `./gradlew :app:installDebug` em um aparelho com placa MS2109 e executar T-01..T-16 de docs/QA.md. O primeiro item a validar é T-01/T-02, permissão CAMERA + USB.
3. Conferir visualmente o ícone no launcher (máscara redonda e squircle) e a fonte Satoshi carregada.

## Backlog (prioridade)
| ID | Item | Dono |
|---|---|---|
| B-01 | Validar build e aparelho (próximo passo acima) | dev/qa |
| B-02 | Suporte a YUY2 (conversão em Rust → Bitmap) — RN-02 | dev |
| B-06 | Mostrar na UI quando o áudio morrer em runtime (BUG-04 parte UI) | dev |
| B-07 | Strings em `strings.xml` + inglês | dev |
| B-08 | Banner Android TV (leanback) com a marca nova | design |
| B-09 | Gravação em background (foreground service) — RN-12 | PO decide |
| B-10 | Captura de tela (foto) · iPadOS (v2) | PO |
| B-11 | Intervalos contínuos de fps: expor valores intermediários (`ponytail:` em UvcDescriptors) | dev |
| B-14 | Versionar `native/Cargo.lock` após o primeiro build e usar `--locked` no CI (SEC-02 restante) | dev |
| B-15 | Validar em TV/D-pad e TalkBack: foco volta ao esconder overlay, Back no painel, leitura do switch (T-15) | qa |
| B-16 | Assinatura estável no CI (keystore em GitHub Secret) para APKs de runs diferentes instalarem por cima | dev |

## Bugs abertos
- Nenhum bloqueante ou alto conhecido. Pendentes de aparelho: T-01..T-16.

## Vulnerabilidades abertas
- Nenhuma. SEC-01 e SEC-02 corrigidas.

## Decisões pendentes do usuário
Nenhuma. U-01..U-04 resolvidas (ver PRODUCT.md).
