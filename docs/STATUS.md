# Status do projeto

> Ponto de retomada. Mantido pelo PO via `/handoff`. Leia isto primeiro; não releia o histórico do git.

## Última sessão
- Data: 2026-11-12 · Branch: `feat/mvp` · Último commit: ver `git log -1 --oneline`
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

## Em andamento
- Nada pela metade.

## Próximo passo
1. **No PC do usuário:** instalar o NDK 27.2 e o rustup com cargo-ndk (README › Compilando) e rodar `cd native && cargo test` e `./gradlew :app:testDebugUnitTest`. Corrigir eventuais erros de compilação, que são o primeiro risco porque o código nunca foi compilado.
2. `./gradlew :app:installDebug` em um aparelho com placa MS2109 e executar T-01..T-16 de docs/QA.md. O primeiro item a validar é T-01/T-02, permissão CAMERA + USB.
3. Conferir visualmente o ícone no launcher (máscara redonda e squircle) e a fonte Satoshi carregada.

## Backlog (prioridade)
| ID | Item | Dono |
|---|---|---|
| B-01 | Validar build e aparelho (próximo passo acima) | dev/qa |
| B-02 | Suporte a YUY2 (conversão em Rust → Bitmap) — RN-02 | dev |
| B-03 | Design média: foco D-pad entra no painel e volta ao fechar; overlay não some com controle focado | dev/design |
| B-04 | Design média: timer em `Type.Metric` junto ao RecordButton; borda de foco em Switch/Slider | dev/design |
| B-05 | Design baixa: literais (`500`, `0.25f`) → tokens | design |
| B-06 | Mostrar na UI quando o áudio morrer em runtime (BUG-04 parte UI) | dev |
| B-07 | Strings em `strings.xml` + inglês | dev |
| B-08 | Banner Android TV (leanback) com a marca nova | design |
| B-09 | Gravação em background (foreground service) — RN-12 | PO decide |
| B-10 | Captura de tela (foto) · iPadOS (v2) | PO |
| B-11 | Intervalos contínuos de fps: expor valores intermediários (`ponytail:` em UvcDescriptors) | dev |
| B-12 | CI (GitHub Actions: cargo test + gradle test + cargo audit) | dev |
| B-13 | Tela "Sobre / Licenças" exibindo THIRD_PARTY_NOTICES no app (exigência de MIT/Apache ao distribuir APK) | dev/design |

## Bugs abertos
- Nenhum bloqueante ou alto conhecido. Pendentes de aparelho: T-01..T-16.

## Vulnerabilidades abertas
- Nenhuma. SEC-01 e SEC-02 corrigidas.

## Decisões pendentes do usuário
Nenhuma. U-01..U-04 resolvidas (ver PRODUCT.md).
