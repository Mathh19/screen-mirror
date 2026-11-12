# Design System — "Glass Console"

> Dono: **Design**. Implementação: [app/src/main/java/io/screenmirror/ui/Theme.kt](../app/src/main/java/io/screenmirror/ui/Theme.kt).
> Todo valor visual no código vem dos tokens abaixo — nada de cor/tamanho "solto" em tela.

## Inspiração
Referência: Dribbble "AI-Enhanced E-commerce Data-Driven Platform" — dashboards escuros orientados a dados,
cards translúcidos, acentos em gradiente violeta→ciano, números grandes em destaque.
⚠️ A página não pôde ser lida automaticamente (U-03 em PRODUCT.md). Paleta abaixo segue o gênero; ajustar se o usuário enviar print.

**Princípio do produto:** o conteúdo é o vídeo. A UI é um *overlay* discreto em vidro escuro que some sozinho.

## Tokens
### Cor
| Token | Hex | Uso |
|---|---|---|
| `bg` | `#07080D` | fundo/letterbox (quase preto, não cansa em tela OLED) |
| `surface` | `#141725` @ 90% | cards/painéis de vidro (90% garante contraste sobre vídeo claro) |
| `surfaceStroke` | `#FFFFFF` @ 8% | borda 1dp dos cards |
| `textPrimary` | `#F4F5FA` | texto principal (contraste 17:1 sobre bg) |
| `textSecondary` | `#9AA0B8` | rótulos (contraste 7.6:1) |
| `accent` | `#7C5CFF` | seleção, foco, botões primários |
| `accentAlt` | `#22D3EE` | segundo ponto do gradiente, métricas |
| `gradient` | `accent → accentAlt` 135° | chip ativo, slider, destaque de métrica |
| `onGradient` | = `bg` | texto sobre o gradiente (≥4.6:1) |
| `focus` | = `textPrimary` | anel de foco D-pad (visível sobre gradiente e vidro) |
| `live` | `#34D399` | "sinal OK" |
| `record` | `#FF4D6D` | gravação/erro |
| `warning` | `#FBBF24` | avisos (formato não suportado, pouco espaço) |

### Tipografia (fonte do sistema — sem download)
| Token | Tamanho/peso | Uso |
|---|---|---|
| `metric` | 28sp / SemiBold, tabular | fps real, timer de gravação |
| `title` | 18sp / SemiBold | títulos de seção do painel |
| `body` | 14sp / Medium | opções |
| `label` | 12sp / Medium, +0.4 tracking, MAIÚSCULAS | rótulos de grupo |

### Espaço, forma, movimento
- Espaçamento base 4dp: `xs 4 · sm 8 · md 12 · lg 16 · xl 24`.
- Raio: cards `20dp`, chips `12dp`, botão gravar = círculo.
- Alvo de toque mínimo **48dp**.
- Overlay: aparece 200ms fade; some após **4 s** sem interação (não some com painel aberto ou com foco de D-pad).
- Gravando: ponto `record` pulsando 1 s.

## Componentes
| Componente | Descrição |
|---|---|
| `GlassCard` | `surface` + `surfaceStroke`, raio 20, padding lg |
| `StatusPill` | topo: ● live/aguardando · `1920×1080 · 60 fps` · fps medido |
| `OptionChip` | chip selecionável; ativo = gradiente; desabilitado = 38% opacidade + motivo |
| `SegmentedScale` | Ajustar / Preencher / Esticar / 1:1 com ícone |
| `RecordButton` | círculo 64dp, anel `record`; gravando vira quadrado + timer `metric` |
| `SettingsPanel` | agrupa Resolução, FPS, Tela, Áudio em `GlassCard`s com `label` |
| `EmptyState` | sem placa: ilustração simples + "Conecte a placa de captura via USB-OTG" |

## Layout responsivo
| Largura | Painel de ajustes |
|---|---|
| < 600dp (celular retrato) | bottom sheet, altura até 70%, rolável |
| ≥ 600dp (paisagem/tablet/TV) | painel lateral direito 360dp |
- Respeitar `WindowInsets` (notch/cortes) nos controles; o vídeo ocupa a tela toda.
- TV/D-pad: todos os controles focáveis, foco visível (borda `focus` 2dp).
- Painel lateral aberto (≥600dp): pill e botões se deslocam para não ficarem cobertos.
- Avisos de **erro** ficam até serem tocados; informativos somem em 4 s.

## Checklist de fidelidade (Design revisa o PR do Dev)
- [ ] Nenhuma cor/dp literal fora de `Theme.kt`.
- [ ] Alvos ≥ 48dp; `contentDescription` em ícones.
- [ ] Contraste ≥ 4.5:1 em texto.
- [ ] Bottom sheet < 600dp, painel lateral ≥ 600dp.
- [ ] Estados: vazio, sem permissão, formato não suportado, gravando, desabilitado (RN-04).
- [ ] Overlay some em 4 s; não some com painel aberto.
