# Status do projeto

> Ponto de retomada. Mantido pelo PO via `/handoff`. Leia isto primeiro; não releia o histórico do git.

## Última sessão
- Data: 2026-11-14 (ciclo 8, fechado) · Branch: `feat/v0.5` · Último commit: ver `git log -1 --oneline`
- **Ambiente local completo** (2026-11-12): JDK 17, Android SDK 35 + NDK 27.2 em `D:\DevTools`, Rust + cargo-ndk (README › Compilando).
- **Releases:** tag `v*` → APK release assinado em GitHub Releases (docs/RELEASE.md). Chave em `D:\DevTools\keys`.
  **v0.1.1 publicada** (2026-11-12): CI e Release verdes, assinatura e checksum conferidos. A tag `v0.1.0` ficou órfã (sem release; falhou pela fonte).
- **v0.1.2** (2026-11-12): corrige "Sinal perdido" em toda conexão (VideoPipeline.start() parava o stream nativo recém-iniciado,
  regressão da correção do BUG-01). O app agora mostra o motivo técnico sob o aviso (UvcNative.lastError).
- **v0.1.3**: fps aplicado pela placa visível + diagnóstico de áudio. **v0.1.4**: áudio direto por USB (UAC1, ADR-006) —
  o Android do celular do usuário não expunha a placa como entrada de áudio. Aguardando teste do usuário.
- `gh` CLI instalado e autenticado (conta Mathh19): use `gh run list` / `gh run view --log-failed` para ler o CI.
- **Primeiro build real OK:** `cargo test` 6/6, Kotlin 15/15, `lintDebug` 0 erros, `app-debug.apk` gerado. Falta só teste em aparelho.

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
- Ciclo 3 (v0.1.5): revisão das correções de campo v0.1.2..v0.1.4; B-06 (áudio morto aparece na UI), B-11 (fps em faixa contínua).
  Corrigidos QA BUG-01..05 (permissão de microfone voltou a ser pedida quando o USB direto falha, fallback do AudioRecord,
  interface USB liberada, avisos órfãos), design (card de aviso limitado, erro mantém overlay) e SEC-01 (release em 2 jobs,
  build sem credencial). Pendente de aparelho: T-17/T-18 (áudio USB direto).
- Ciclo 4 (v0.1.6): B-02 vídeo YUY2 ("sem compressão"), B-19 política de fonte de áudio testada. Revisão: QA BUG-01 (fallback
  usava modo sem formato) corrigido, laço de vídeo não derruba mais o app, textos para leigos. Pendente de aparelho: T-19.

- Ciclo 5 (v0.2.0): redesign DESIGN_SYSTEM.md v0.2 (desvios em §11).
  - DS-1: tokens, foco duplo, pill com saúde do sinal e medidor, avisos empilháveis com "Abrir", Gravar 72dp com tempo restante, última gravação, barra da TV.
  - DS-2: predefinições (domain `presets`), painel novo, estado vazio com linha de encaixe, onboarding de 2 telas, licenças.
  - Revisão: corrigidos QA BUG-01..05 (troca de modo durante o início da gravação, avisos), SEC-03/04 (texto da placa sanitizado e limitado) e design (layout com área estreita, rodapé, foco no "Salvando").

- Ciclo 6 (v0.3.0): I-00 ícone v2 + banner TV, I-01 girar/espelhar (também na gravação), I-02 zoom, I-04 guias, I-07 travar toque,
  I-12 atraso do som (só na reprodução), I-20 "Sobre a placa" com relatório copiável (resolveu B-21). Spec de UI em DESIGN_SYSTEM §12.
  Revisão: corrigidos QA BUG-01..03 (zoom ao girar a tela, áudio "não suportado", pinça na animação), SEC-13 (U+2028 no nome), overflow de pixels, layout em 360dp e no diálogo deitado.

- Ciclo 7 (v0.4.0): I-15 replay instantâneo (ADR-007: o codificador é compartilhado entre gravação e replay, num anel em ashmem de 128 MB), I-09 janela flutuante (PiP),
  I-08 gestos, I-14 silenciar. RN-13..15. Patch notes obrigatórias (CHANGELOG.md → texto da release, SEC-15).
  Revisão: corrigidos QA BUG-01..06 (A/V após queda do áudio, toggle durante save, encoder 2×…), SEC-14 (vazamento no init) e layouts estreitos.

- Ciclo 8 (v0.5.0): I-17 galeria (MediaStore, resolveu B-24), I-13 narração (PcmMixer, só no arquivo), I-16 qualidade e H.265 de hardware com fallback, I-18 timer. RN-16..19.
  Revisão: corrigidos SEC-16 (narração reabria o microfone após desconectar), QA BUG-01..05 e layouts estreitos e de diálogo.

## Em andamento
- Nada pela metade.

## Próximo passo
1. **Usuário:** instalar a v0.5.0 e rodar T-34..T-37 (docs/QA.md). Pontos críticos: eco e atraso da narração, H.265 tocando, galeria após reinstalar.
2. **Ciclo 9:** o ROADMAP não tem mais versão fechada. Montar a v0.6 com "Conforto e compatibilidade" (I-03, I-06, I-10, I-11; I-21 conforme os relatórios da I-20) + B-25 (PRs do Dependabot). Propor ao usuário antes de começar.

## Backlog (prioridade)
Recursos novos para o usuário ficam em [ROADMAP.md](ROADMAP.md) (I-xx). Aqui só o débito técnico e validação.

| ID | Item | Dono |
|---|---|---|
| B-01 | Validar build e aparelho (próximo passo acima) | dev/qa |
| B-07 | Strings em `strings.xml` + inglês | dev |
| B-09 | Gravação em background (foreground service) — RN-12 | PO decide |
| B-10 | Captura de tela (foto) · iPadOS (v2) | PO |
| B-18 | Tolerância de arredondamento no step de fps contínuo (só se uma placa real precisar) | dev |
| B-22 | Conversão YUY2 em Rust/GPU se 1080p sem compressão em fps alto for necessário (`ponytail:` em Yuy2.kt) | dev |
| B-15 | Validar em TV/D-pad e TalkBack: foco volta ao esconder overlay, Back no painel, leitura do switch (T-15) | qa |
| B-23 | "Aplicando…" no chip/predefinição (controller expor modo pendente) e indicador de página no onboarding | dev |
| B-25 | PRs do Dependabot abertos: #12 (grupo gradle, CI falhando) e #4 (libc 0.2.191). Investigar a falha do #12 e decidir merge | dev |
| B-17 | Ciclo de upgrade de versões maiores (AGP 9, Gradle 9, Kotlin 2.4, Compose BOM 2026, jni 0.22, actions v5+): uma por vez, com build + teste em aparelho | dev |

## Bugs abertos
- Nenhum bloqueante ou alto conhecido. Pendentes de aparelho: T-01..T-37 + layout v0.2 (celular deitado com painel, TV/D-pad, onboarding com placa já conectada, estimativa de tempo vs. arquivo real).

## Vulnerabilidades abertas
- Nenhuma. SEC-01 e SEC-02 corrigidas.

## Decisões pendentes do usuário
- U-05: transmissão ao vivo (I-22) quebra o princípio "nada sai do aparelho". Sem pressa: só entra se o usuário pedir.
