# Design System — "Glass Console"

> Dono: **Design**. Implementação: [app/src/main/java/io/screenmirror/ui/Theme.kt](../app/src/main/java/io/screenmirror/ui/Theme.kt).
> Todo valor visual no código vem dos tokens abaixo — nada de cor/tamanho "solto" em tela.

## Inspiração
Referência validada pelo usuário (print do Dribbble "AI-Enhanced E-commerce Data-Driven Platform" / "Revenue Pulse AI"):
fundo preto, cards `#1C1A26` com borda sutil, gradiente **violeta `#6667FD` → menta `#66FDB1`**, anel luminoso,
legendas em MAIÚSCULAS violeta, números grandes em negrito, pill "● LIVE" verde, tipografia **Satoshi**.

**Princípio do produto:** o conteúdo é o vídeo. A UI é um *overlay* discreto em vidro escuro que some sozinho.

## Tokens
### Cor
| Token | Hex | Uso |
|---|---|---|
| `bg` | `#000000` | fundo/letterbox (preto puro: OLED apaga o pixel) |
| `surface` | `#1C1A26` @ 90% | cards/painéis de vidro (90% garante contraste sobre vídeo claro) |
| `surfaceStroke` | `#FFFFFF` @ 8% | borda 1dp dos cards |
| `textPrimary` | `#F7F7FB` | texto principal |
| `textSecondary` | `#A6A4B8` | texto de apoio (`caption`) |
| `accent` | `#6667FD` | seleção, botões primários |
| `accentAlt` | `#66FDB1` | segundo ponto do gradiente, "ao vivo" |
| `accentSoft` | `#9091FE` | rótulos de seção em MAIÚSCULAS (como na referência) |
| `gradient` | `accent → accentAlt` 135° | chip ativo, slider, destaque de métrica |
| `onGradient` | = `bg` | texto sobre o gradiente (≥4.6:1) |
| `focus` | = `textPrimary` | anel de foco D-pad (visível sobre gradiente e vidro) |
| `live` | = `accentAlt` | "sinal OK" |
| `record` | `#FF4D6D` | gravação/erro |
| `warning` | `#FBBF24` | avisos (formato não suportado, pouco espaço) |

### Tipografia — Satoshi (ITF FFL; baixada no build, ver ADR-005)
| Token | Tamanho/peso | Uso |
|---|---|---|
| `metric` | 28sp / Bold, tabular | fps real, timer de gravação |
| `title` | 18sp / Bold | títulos de seção do painel |
| `body` | 14sp / Medium | opções |
| `label` | 12sp / Medium, +0.8 tracking, MAIÚSCULAS, `accentSoft` | rótulos de grupo |
| `caption` | 12sp / Regular, `textSecondary` | informação secundária |

### Espaço, forma, movimento
- Espaçamento base 4dp: `xs 4 · sm 8 · md 12 · lg 16 · xl 24`.
- Raio: cards `16dp`, chips `12dp`, botão gravar = círculo.
- Alvo de toque mínimo **48dp**.
- Medidor de áudio: `MeterHeight` 6dp; `SilenceLevel` 0.005 (pico abaixo disso = silêncio).
- Overlay: aparece 200ms fade; some após **4 s** sem interação, mesmo com foco de D-pad num controle (não some com painel aberto); ao sumir, o foco vai para a raiz e qualquer tecla D-pad traz o overlay de volta.
- Gravando: ponto `record` pulsando 1 s (`PulseMs`, alpha até `PulseMinAlpha` 0.25); timer atualiza a cada `TimerTickMs` 500ms.

## Componentes
| Componente | Descrição |
|---|---|
| `GlassCard` | `surface` + `surfaceStroke`, raio 16, padding lg |
| `StatusPill` | topo: ● live/aguardando (pulsa `record` gravando) · `1920×1080 · 60 fps` (fps **aplicado** pela placa; cai para o pedido se desconhecido) · fps medido (só ≥600dp) |
| `NoticeCard` | `Pill` sob o `StatusPill`, ≥48dp, focável (anel `focus`), toque/OK dispensa. Ponto de cor = severidade (`live` sucesso, `warning` aviso, `record` erro) + mensagem `body`. Linha opcional de **detalhe técnico** em `caption` (motivo do driver/exceção, para relato de bug): largura máx. `SidePanelWidth` (360dp), detalhe em no máx. **2 linhas** com reticências — nunca empurra o card além de ~1/4 da tela em 4,7" retrato. `FPS_ADJUSTED` é informativo (some em 4 s), detalhe "pedido X fps · placa aplicou Y fps". Erros ficam até dispensar e mantêm o overlay visível. |
| `AudioLevel` | só com áudio iniciado: `caption` "Recebendo áudio de {entrada}" ou, com pico < `SilenceLevel` (≈ -46 dBFS), "Conectado a {entrada} — sem som chegando"; abaixo, barra largura total, altura `MeterHeight` 6dp, trilho `surfaceStroke`, preenchimento `gradient` proporcional ao pico (0–1). Decorativa (o texto é o que o TalkBack lê). |
| Status de áudio | sob "Som da placa": motivo em `caption` cor `warning` (sem permissão / sem entrada / falha) + detalhe técnico em `caption`; só quando o áudio está ligado e **não** iniciou. |
| `OptionChip` | chip selecionável; ativo = gradiente; desabilitado = 38% opacidade + motivo |
| Chips de resolução | ordem: suportadas (maior → menor) e depois "· não suportado". Mesma resolução nos dois formatos: MJPEG primeiro com rótulo puro (`1920×1080`), YUY2 como `1920×1080 · sem compressão`. Nunca expor "MJPEG"/"YUY2" no rótulo nem no texto do aviso; o nome técnico vai só na linha de detalhe (`caption`). Rótulo em uma linha (sem quebra); a linha rola na horizontal. |
| `SegmentedScale` | Ajustar / Preencher / Esticar / 1:1 com ícone |
| `RecordButton` | círculo 64dp, anel `record`; gravando vira quadrado + `Pill` ao lado com timer `metric` |
| `SettingsPanel` | agrupa Resolução, FPS, Tela, Áudio e Sobre (nome + versão, link de licenças) com `label` |
| `ListButton` | ação de texto em largura total, ≥48dp, borda `surfaceStroke` + anel de foco |
| `LicensesPanel` | diálogo `GlassCard` rolável com componente · licença · URL (espelha THIRD_PARTY_NOTICES.md) + item "Ver texto da Apache License 2.0" (texto integral, um parágrafo focável por vez) |
| `SignalRing` | anel em gradiente com brilho (eco do anel da referência); gira enquanto conecta |
| `EmptyState` | `SignalRing` + título + instrução ("Conecte a placa de captura…") |

## Marca e ícone
**Análise de referências:** Elgato (captura) usa símbolo abstrato e geométrico; OBS, círculo de alto contraste;
apps "USB Camera" usam câmera literal, genérica e pouco memorável; o "Revenue Pulse" da referência usa uma forma
construída com **barras verticais em gradiente**, que lembra sinal ou pulso.
**Conceito escolhido:** contorno de um **monitor** (a função do app) com **barras de pulso** dentro (sinal ao vivo chegando),
gradiente violeta→menta sobre preto com brilho violeta. Lê bem em 48px, foge dos ícones genéricos de "espelhamento"
e conversa com a identidade da referência.
- Fonte da verdade: [brand/icon.svg](brand/icon.svg) (preview). Android: `res/drawable/ic_launcher_{background,foreground,monochrome}.xml`.
- Ícone adaptativo com camada **monocromática** (ícones temáticos do Android 13+); conteúdo a 85% para caber em qualquer máscara.

## Layout responsivo
| Largura | Painel de ajustes |
|---|---|
| < 600dp (celular retrato) | bottom sheet, altura até 70%, rolável |
| ≥ 600dp (paisagem/tablet/TV) | painel lateral direito 360dp |
- Respeitar `WindowInsets` (notch/cortes) nos controles; o vídeo ocupa a tela toda.
- TV/D-pad: todos os controles focáveis (inclusive Switch/Slider), foco visível (borda `focus` 2dp). Abrir ajustes foca o 1º controle do painel; fechar (botão ou Back) devolve o foco a "Ajustes"; com o diálogo de licenças aberto, Back fecha só o diálogo. Overlay some em 4 s mesmo com foco de D-pad; o foco vai para a raiz e qualquer tecla o traz de volta. "Som da placa": a linha inteira é o controle (`toggleable`, papel Switch), lida uma vez pelo TalkBack.
- Painel lateral aberto (≥600dp): pill e botões se deslocam para não ficarem cobertos.
- Avisos de **erro** ficam até serem tocados; informativos somem em 4 s.

## Checklist de fidelidade (Design revisa o PR do Dev)
- [ ] Nenhuma cor/dp literal fora de `Theme.kt`.
- [ ] Alvos ≥ 48dp; `contentDescription` em ícones.
- [ ] Contraste ≥ 4.5:1 em texto.
- [ ] Bottom sheet < 600dp, painel lateral ≥ 600dp.
- [ ] Estados: vazio, sem permissão, formato não suportado, gravando, desabilitado (RN-04).
- [ ] Overlay some em 4 s; não some com painel aberto.
