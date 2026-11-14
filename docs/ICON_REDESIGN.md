# Screen Mirror — Redesign do ícone (v2)

> Para o PO. Referência visual: seção **06 · Ícone e banner** em `Screen Mirror.dc.html`.

## Por que mudar
O ícone da v0.1.6 (monitor com contorno em gradiente violeta→menta, barras de equalizador e brilho neon) parecia **genérico, com cara de ícone gerado por IA**: poderia ser de qualquer app de áudio, streaming ou cripto. Além disso, as 5 barras finas viravam ruído abaixo de 48px.

## O que inspirou (referências enviadas)
Das referências vem a linguagem atual de ícones de produto: **um único objeto forte, campo de cor sólido, volume por luz e sombra (não por brilho)** e poucos elementos. Não copiamos nenhuma forma; aplicamos esse princípio ao nosso contexto.

## A proposta
| Elemento | Decisão | Por quê |
|---|---|---|
| Forma | **Conector HDMI** (retângulo com chanfro inferior) | É o único objeto que identifica o app na hora, e também se lê como uma tela. |
| Ponto | **Ponto menta** no canto superior direito da tela | É o mesmo sinal “ao vivo” do pill de status: ícone e interface falam a mesma língua. |
| Fundo | **Campo violeta sólido** `#5B5CF6`, iluminado de cima | Destaca na grade de apps (o preto sumia em temas escuros) e mantém a cor da marca sem neon. |
| Profundidade | Luz radial no campo + sombra suave sob o glifo | Fica tátil e atual, sem efeito “glow”. |
| Simplicidade | 3 elementos: campo, moldura, ponto | Legível até 24px e funciona em versão monocromática. |

## Especificação
- **Grade:** adaptativo 108dp; glifo 52×38dp centralizado, dentro do círculo seguro de 66dp.
- **Moldura:** 4dp de espessura; chanfro a 60% da altura e 14% da largura.
- **Ponto:** Ø 8,6dp, halo de 24% de opacidade.
- **Cores:**
  - Campo `#5B5CF6` (radial `#8284FF` → `#3B3CCB`, luz no topo-esquerda).
  - Moldura `#FFFFFF` → `#DCDBEA`.
  - Tela `#272440` → `#100F17`.
  - Ponto `#66FDB1`.
- **Sombra do glifo:** y 3dp · blur 4dp · `#160E6E` 55%.

## Entregáveis
1. Ícone adaptativo (foreground + background) — launcher.
2. Camada monocromática — ícone temático Android 13+.
3. Ícone de notificação 24dp — glifo branco vazado.
4. Banner Android TV 320×180dp — campo violeta + glifo + “Screen Mirror” em branco (Satoshi Bold) + “MONITOR HDMI PORTÁTIL”.
5. Ícone da Play Store 512×512.

## Regras de uso
- O glifo colorido vai **sempre sobre o campo violeta**. Sobre preto ou foto, use a versão branca.
- O ponto é **sempre menta**. Vermelho significa “gravando” no app.
- **Nada de gradiente violeta→menta, brilho ou contorno extra** na marca. O gradiente de sinal fica só na interface.

## Impacto
- Só arte: sem mudança de código além de trocar os recursos (`mipmap`, `ic_launcher_monochrome`, `ic_stat_*`, `banner`).
- **Pendente:** vetorização final (VectorDrawable / SVG) a partir da grade acima.
