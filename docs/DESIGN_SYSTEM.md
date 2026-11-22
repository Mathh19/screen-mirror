# Screen Mirror — Design System v0.2

> Documento de handoff para PO e desenvolvimento. Evolui a identidade aprovada (Satoshi, preto, violeta → menta) sem trocá-la.
> Referência visual e interativa: `Screen Mirror.dc.html` (canvas) e `SM Screen.dc.html` (tela paramétrica / protótipo).
> Alvo técnico: Android 10+ · Jetpack Compose + Material 3 · pt-BR.

---

## 1. Princípios

1. **O vídeo é o conteúdo.** Toda a UI é uma camada por cima do vídeo e some sozinha após 4 s sem interação.
2. **Escuro sempre.** Não há tema claro.
3. **Diagnóstico honesto.** Primeiro uma frase simples dizendo o que aconteceu e o que fazer. Depois, se houver, uma linha técnica em fonte mono.
4. **Qualquer tela.** São 4 formatos (celular em pé, celular deitado, tablet e TV), e tudo funciona com D-pad.
5. **Nada sai do aparelho.** Sem login, sem internet, sem anúncios.

---

## 2. O que mudou em relação à v0.1.6

| # | Mudança | Problema do brief que resolve |
|---|---|---|
| 1 | **Onboarding em 2 telas** antes dos diálogos do Android: encaixe físico + por que pedimos “câmera” | §7.1 |
| 2 | **Ajustes com predefinições** (Menor atraso / Equilibrado / Melhor qualidade) no topo; resolução e fps em “Avançado” | §7.2 |
| 3 | **Resoluções em grade de 2 colunas**, sem rolagem horizontal escondida | §7.3 |
| 4 | **Atalho “última gravação”** (miniatura 56dp) + **tempo restante** junto do timer + bloco “Gravações” no painel | §7.4 |
| 5 | **Pill com saúde do sinal** (barras coloridas = fps reais ÷ fps pedidos), tag “sem compressão” e **mini-medidor de som** | §7.5 e §7.7 |
| 6 | **Estado vazio com linha de encaixe** (Console › Placa › OTG › Aparelho), em que cada peça já conectada acende | §7.6 |
| 7 | **Layout próprio para TV**: escala 1,25× e barra de blocos com valor atual | §7.8 |
| 8 | **Dois tokens novos de violeta** para cumprir contraste ≥ 4,5:1 | acessibilidade |
| 9 | Botão de gravar de **64 → 72dp** (ação principal sobre o vídeo) | — |
| 10 | Licenças rebaixadas para um link no rodapé do painel | §7.2 |

---

## 3. Tokens

### 3.1 Cores

| Token | Valor | Uso | Contraste (sobre `#1C1A26`) |
|---|---|---|---|
| `bg` | `#000000` | Fundo do app, faixas pretas do vídeo, scrim | — |
| `surface` | `#1C1A26` @ 90–96% | Pill, avisos, painel, diálogos | — |
| `surface2` | `#252233` | Chips, predefinições, blocos dentro do painel | — |
| `surfacePressed` | `#2E2B40` | Fundo pressionado; fundo do foco na TV | — |
| `border` | `#FFFFFF` @ 8% | Contorno de superfícies | — |
| `text` | `#F7F7FB` | Títulos, valores, corpo | 16,1:1 |
| `textSecondary` | `#A6A4B8` | Descrições, legendas, linha técnica | 7,1:1 |
| `violet` | `#6667FD` | Borda de selecionado, gradiente, ícones. **Não usar em texto** | 3,6:1 |
| `violetText` **(novo)** | `#9A9BFF` | Rótulos MAIÚSCULOS, links | 7,0:1 |
| `violetStrong` **(novo)** | `#5B5CF6` | Fundo do botão principal (texto branco) | 4,9:1 com branco |
| `mint` | `#66FDB1` | Ao vivo, sucesso, sinal bom, marcador de seleção | 13,3:1 |
| `red` | `#FF4D6D` | Gravar, erro, sinal ruim | 5,3:1 |
| `yellow` | `#FBBF24` | Atenção, sinal instável | 10,3:1 |
| `gradientSignal` | `#6667FD → #66FDB1` (135° ou 90°) | Anel, medidor, chave ligada, marca. Só decorativo | — |

**Superfícies de seleção (derivadas):**
- Chip / opção selecionada: fundo `violet` @ 20% + borda 1dp `violet`.
- Predefinição selecionada: fundo `linear-gradient(135°, violet @ 26%, mint @ 6%)` + borda 1dp `violet` + rádio em `mint`.
- Aviso de atenção no painel: fundo `yellow` @ 12% + borda `yellow` @ 35%.

**Contraste sobre vídeo claro:** todo texto sobre o vídeo fica dentro de uma `surface` com pelo menos 90% de opacidade, nunca solto. No phone, os controles inferiores têm um scrim de `#000` 60% → 0% de baixo para cima.

**Fallback sem blur (Android < 12):** sem `RenderEffect`, todas as superfícies ficam com 96% de opacidade. O contraste não muda.

### 3.2 Tipografia

Fontes: **Satoshi** (Regular 400 / Medium 500 / Bold 700) e **JetBrains Mono** (OFL), esta só para a linha técnica.
Números sempre com **algarismos tabulares** (`fontFeatureSettings = "tnum"`).

| Estilo | Tamanho / peso / altura | Uso |
|---|---|---|
| Display | 28sp · Bold · 1.12 | Títulos do onboarding |
| Métrica | 32sp · Bold · tabular | Timer de gravação (28sp em telas largas) |
| Título | 20sp · Bold | Cabeçalho do painel, título do estado vazio |
| Item | 15sp · Bold | Nome de predefinição, linhas do painel |
| Corpo | 14sp · Medium · 1.4 | Mensagens, avisos |
| Rótulo | 12sp · Bold · MAIÚSCULAS · +0.12em · `violetText` | Títulos de seção (QUALIDADE, SOM…) |
| Legenda | 12sp · Medium · `textSecondary` | Descrições, detalhes |
| Técnico | JetBrains Mono 11sp · Regular · `textSecondary` | Linha técnica dos avisos (máx. 2 linhas, reticências) |

**TV:** a escala inteira é multiplicada por **1,25** (ex.: corpo 14 → 17,5dp).

### 3.3 Espaço, forma e tamanhos

| Token | Valor |
|---|---|
| Grade base | 4dp |
| Espaços | 4 · 8 · 12 · 16 · 20 · 24 · 32 |
| Margem da tela | 16dp (celular) · 24dp (telas largas) |
| Raio tag | 6dp |
| Raio chip | 12dp |
| Raio card / aviso / predefinição | 16dp |
| Raio folha / diálogo | 24dp (folha só nos cantos superiores) |
| Pill e botões redondos | 999 (totalmente arredondado) |
| Alvo de toque mínimo | **48dp** |
| Botão Ajustes | 56dp |
| Botão Gravar | **72dp** (miolo 52dp círculo / 24dp quadrado r6) |
| Miniatura última gravação | 56dp, raio 14 |
| Pill de status | altura 40dp |
| Painel lateral | 360dp |
| Folha inferior | até 72% da altura |
| Bloco TV | altura mín. 56dp (×1,25 = 70) |

### 3.4 Sombras, brilho e blur

| Token | Valor |
|---|---|
| Sombra overlay (pill, avisos) | `0 8 24` · preto 40% |
| Sombra painel lateral / folha | `-12 0 40` / `0 -12 40` · preto 45–50% |
| Sombra diálogo | `0 24 60` · preto 60% |
| Brilho do anel | drop-shadow `0 0 10` · `violet` 60% |
| Brilho do botão gravar | `0 0 18` · `red` 45% |
| Brilho do ponto de aviso | `0 0 10` · cor do aviso |
| Blur pill / botões | 16dp (Android 12+) |
| Blur painel | 24dp (Android 12+) |

### 3.5 Foco (D-pad)

O foco é igual em todos os formatos: **anel de 3dp `#F7F7FB` com 3dp de respiro `#000`** por fora do elemento (dois contornos). O respiro preto garante que o anel aparece sobre vídeo claro e escuro.
Na **TV**, o elemento com foco também ganha fundo `surfacePressed` e **escala 1,04**.
Com toque, o anel não aparece (só com navegação por teclado ou D-pad).

### 3.6 Movimento

Apenas fade, escala e cor. Nada que redesenhe pesado sobre o vídeo.

| Evento | Duração / curva |
|---|---|
| Controles aparecem | 200ms ease-out (fade) |
| Controles somem | 300ms, após **4 s** sem interação |
| Painel / folha entra | 240ms decelerate |
| Pill e botões se deslocam ao abrir o painel | 200ms ease |
| Seleção de chip | 120ms |
| Gravar ⇄ parar (morph círculo → quadrado) | 160ms |
| Anel “Conectando…” | rotação 1,4 s linear, contínua |
| Ponto de gravação | pulso de opacidade 1,2 s |
| Aviso informativo | some em 4 s |
| Aviso de erro | fica até o toque em ✕ |
| Medidor de som | atualiza ~8×/s, transição 120ms linear |

---

## 4. Componentes

Estados obrigatórios: **normal · pressionado · foco · selecionado · desabilitado · carregando** (quando se aplicam).
Desabilitado = opacidade 40–45%, sem interação.

### 4.1 Pill de status
- Superfície `surface` 90% + borda + blur, altura 40dp, centralizada no topo (20dp no celular, 16dp nas telas largas).
- Conteúdo: **ponto** (menta = ao vivo; vermelho pulsando = gravando) · **modo** · [tag “sem compressão”] | **barras de saúde** · [fps reais] | **ícone de som + 3 barras de nível**.
- Celular: modo compacto `1080p · 60`, sem a tag e sem “fps reais”.
- Telas largas: `1920×1080 · 60 fps` + `58 fps reais`.
- **Saúde do sinal** (fps reais ÷ fps pedidos): ≥ 93% → 4 barras `mint`; ≥ 80% → 3 barras `yellow` e texto amarelo; < 80% → 2 barras `red`.
- Com som desligado: ícone `volume_off` em `textSecondary`, sem barras.
- Com o painel lateral aberto, o pill se centraliza na área que sobra à esquerda do painel.

### 4.2 Aviso (toast)
- Fica sob o pill, com largura máx. 360dp. Pode haver mais de um empilhado (gap 8).
- Ponto de cor 8dp (verde / amarelo / vermelho) + mensagem (Corpo) + linha técnica opcional (mono, máx. 2 linhas).
- Variações: **sucesso + ação** (botão “Abrir” em menta), **atenção**, **atenção + técnico**, **erro + técnico + ✕**.
- Erros ficam até o toque em ✕ (alvo de 48dp). Os demais somem em 4 s.
- Os avisos continuam visíveis mesmo com os controles ocultos.

### 4.3 Botão Ajustes
- Círculo de 56dp, `surface` 90% + borda + blur, ícone `tune`.
- Pressionado: escala 0,94 + fundo `surfacePressed`. Foco: anel padrão.

### 4.4 Botão Gravar
- Círculo de 72dp, borda 3dp `#F7F7FB` 90% e fundo `surface` 60%.
- **Parado:** miolo em círculo vermelho de 52dp com brilho. **Gravando:** quadrado vermelho de 24dp (r6).
- **Pressionado:** escala 0,94 e miolo `#E0405E`. **Salvando (carregando):** borda em arco e miolo a 40%. **Desabilitado:** 45%.
- **Timer:** Métrica `00:42`, com “Espaço para ~4 h 50 min” abaixo. No celular fica acima da linha de botões; nas telas largas, num cartão à esquerda dos botões.

### 4.5 Miniatura “última gravação”
- 56dp, raio 14, borda 2dp branca, ícone `play_arrow`. Só aparece depois que existe uma gravação.
- Abre o vídeo na Galeria (intent `ACTION_VIEW`).

### 4.6 Predefinição de qualidade (card de rádio)
- Grade `40dp ícone | texto | 24dp rádio`, altura mín. 64dp, raio 16.
- Linha 1: nome (Item). Linha 2: `resolução · fps · finalidade` (Legenda).
- Selecionado: gradiente de seleção + borda violeta + ícone e rádio em menta.
- Se o modo atual não corresponde a nenhuma predefinição, aparece abaixo a linha “Personalizado: {modo}”.

| Predefinição | Modo |
|---|---|
| Menor atraso | 1280×720 · 60 fps |
| Equilibrado | 1920×1080 · 30 fps |
| Melhor qualidade | 1920×1080 · 60 fps |

> Os modos são sugestões. Na implementação, escolha o melhor modo **que a placa anuncia**: maior fps para “Menor atraso”, maior resolução com ≥ 30 fps para “Equilibrado”, e maior resolução com maior fps para “Melhor qualidade”. Se a placa não oferecer um modo adequado, esconda a predefinição.

### 4.7 Chip de opção (Avançado)
- Altura mín. 48dp, raio 12, `surface2` + borda.
- Rótulo (14 Bold) + sufixo opcional em Legenda: “sem compressão” ou “não suportado”.
- Resoluções em **grade de 2 colunas**. As taxas de quadros ficam numa linha que quebra (chip mín. 84dp).
- Estados: normal · pressionado (`surfacePressed`) · foco · selecionado · desabilitado (“não suportado” ou durante gravação) · **carregando** (“Aplicando…” com spinner, ≤ 2 s).

### 4.8 Controle de tamanho da imagem
- Grade de 4 colunas: Ajustar · Preencher · Esticar · 1:1. Cada botão tem um desenho de 40×28dp mostrando o resultado (moldura + retângulo em gradiente).
- Abaixo do controle, uma frase descreve a opção escolhida (ver Textos).

### 4.9 Som: chave, volume e medidor
- **Chave:** trilho 52×32 (ligado = gradiente de sinal, polegar branco; desligado = `#3A3748`, polegar `textSecondary`), dentro de um alvo de 64×48dp.
- **Volume:** trilho 4dp, preenchimento em gradiente, polegar branco de 20dp, área de toque de 48dp, % à direita.
- **Medidor:** barra de 6dp com preenchimento em gradiente proporcional ao nível. O mesmo nível aparece no pill (3 barras).
- Durante a gravação a chave fica desabilitada. O volume continua livre.

### 4.10 Painel / folha de ajustes
- **< 600dp:** folha que sobe de baixo, até 72% da altura, com alça e scrim preto 45%. Fecha com ✕, com toque fora ou com Voltar. Os botões inferiores somem enquanto ela está aberta.
- **≥ 600dp:** painel lateral direito de 360dp, altura total, rolável. O pill, os avisos e os botões se deslocam para a esquerda. Tocar no vídeo fecha o painel.
- **Ordem:** Cabeçalho → [aviso de gravação] → QUALIDADE (predefinições + Avançado) → TAMANHO DA IMAGEM (+ girar/espelhar, §12.1) → GUIAS (§12.3) → SOM (+ atraso, §12.5) → GRAVAÇÕES → Sobre a placa (§12.6) → rodapé (versão + licenças).
- **Foco:** ao abrir, vai para o 1º controle habilitado. Ao fechar, volta para o botão Ajustes (ou o bloco Ajustes, na TV).

### 4.11 Estado vazio
- Anel em gradiente de 104–112dp com ícone central. O anel fica **parado** em “Conecte” e em “Permita” e **gira** em “Conectando…”.
- Título (20 Bold) + texto (14 Medium) + **linha de encaixe** com 4 peças: Console ou PC › Placa de captura › Adaptador OTG › Este celular/tablet.
  - A peça conectada fica com borda sólida e ícone menta. A peça pendente tem borda tracejada e ícone em `textSecondary`.
  - Na TV, a 3ª peça vira “Cabo USB” (TV box não precisa de OTG) e a 4ª vira “Esta TV”.

| Estado | Peças acesas |
|---|---|
| Sem placa | Console, Aparelho |
| Aguardando permissão | Console, Placa, OTG |
| Conectando | Todas |

### 4.12 Diálogo de licenças
- Modal centralizado com largura máx. 400dp, raio 24 e scrim preto 70%.
- Lista rolável: nome (14 Medium) + licença (mono 11).
- Fecha com ✕, “Fechar” ou Voltar.

### 4.13 Barra de controles da TV
- Barra centralizada no rodapé, `surface` 92% + blur, raio 24, com 5 blocos: **Gravar · Qualidade · Tela · Som · Ajustes**.
- Cada bloco tem ícone (24) + rótulo MAIÚSCULO (10) + **valor atual** (14 Bold), como “Menor atraso”, “Ajustar”, “70%” ou o timer `00:42`.
- ← → navega entre os blocos; OK em Gravar grava ou para; OK em Som silencia (com o som tocando; senão abre o painel); OK em Replay salva (§13.5); OK nos demais abre o painel; Voltar fecha.
- A barra fica oculta enquanto o painel está aberto. O painel usa o mesmo conteúdo dos tablets, na escala 1,25×.

---

## 5. Layouts por formato

| Formato | Tamanho (dp) | Controles | Ajustes |
|---|---|---|---|
| Celular em pé | 360×800 | Rodapé: Ajustes (esq.) · Gravar (centro) · Última gravação (dir.) | Folha inferior |
| Celular deitado | 800×360 | Canto inferior direito: [timer] · [última] · Ajustes · Gravar | Painel lateral 360 |
| Tablet | 1280×800 | Igual ao deitado | Painel lateral 360 |
| TV | 960×540 (1080p) | Barra de blocos centralizada, escala 1,25× | Painel lateral 360 (×1,25) |

Estados entregues em cada formato: **vazio · conectando · assistindo · controles ocultos · ajustes · gravando · erro** (+ extras: avançado, gravação salva, avisos, permissão USB, licenças, ajustes durante gravação).

---

## 6. Fluxos

1. **Primeira vez:** placa ligada → “Abrir Screen Mirror?” (sistema) → **Boas-vindas** → **Por que pedimos** → Câmera → USB → Microfone (sistema) → Conectando… → Ao vivo. Da segunda vez em diante, o app abre direto em “Conectando…”.
2. **Trocar qualidade:** toque no vídeo → Ajustes → predefinição (ou Avançado → chip) → chip “Aplicando…” → vídeo reinicia em ≤ 2 s. Se a placa recusar, o app volta ao modo anterior e mostra o aviso.
3. **Gravar:** toque → Gravar → ponto vermelho pulsando + timer + tempo restante → Parar → aviso “Gravação salva…” com **Abrir** → a miniatura da última gravação passa a aparecer.
4. **Desconectar:** finaliza e salva a gravação em andamento → estado vazio.
5. **Erro:** aviso em linguagem simples + linha técnica → o usuário tira print e manda ao suporte.

---

## 7. Textos finais (pt-BR)

Diretrizes: frases curtas, voz ativa, dizer o que fazer a seguir. Termos técnicos só na linha mono. Os layouts deixam ~30% de folga para tradução.

### 7.1 Onboarding
| Item | Texto |
|---|---|
| Tela 1 · sobretítulo | MONITOR HDMI PORTÁTIL |
| Tela 1 · título | Use este aparelho como tela |
| Tela 1 · texto | Ligue um console, notebook, câmera ou Raspberry Pi na placa de captura e veja a imagem aqui, com som e em tela cheia. |
| Tela 2 · sobretítulo | ANTES DE COMEÇAR |
| Tela 2 · título | O Android vai pedir 3 permissões |
| Tela 2 · texto | Nada sai do aparelho: sem login, sem internet, sem anúncios. |
| Câmera · Obrigatória | O Android trata a placa de captura como uma câmera. A câmera do aparelho não é usada. |
| Acesso USB · Obrigatória | Para ler a imagem que chega da placa. |
| Microfone · Opcional | Para tocar o som da placa. Sem ele, só o som fica de fora. |
| Botão | Continuar |

### 7.2 Estado vazio (§4.1)
| Estado | Título | Texto |
|---|---|---|
| Sem placa | Conecte a placa de captura | Ligue o cabo HDMI na placa e a placa neste aparelho com o adaptador USB-OTG. |
| Aguardando permissão | Permita o acesso à placa | Toque em “OK” no aviso do Android para mostrar a imagem. |
| Conectando | Conectando… | Combinando resolução e taxa de quadros com a placa. |

Linha de encaixe: Console ou PC › Placa de captura › Adaptador OTG › Este celular · na TV: Cabo USB · Esta TV.

### 7.3 Ajustes (§4.3)
| Item | Texto |
|---|---|
| Cabeçalho | Ajustes |
| Aviso durante gravação | Pare a gravação para alterar qualidade ou ligar e desligar o som. |
| Seção | QUALIDADE |
| Predefinições | Menor atraso — `1280×720 · 60 fps · ideal para jogos` · Equilibrado — `1920×1080 · 30 fps · uso geral` · Melhor qualidade — `1920×1080 · 60 fps · mais nítido` |
| Fora das predefinições | Personalizado: {modo} |
| Avançado | Avançado / Escolher resolução e taxa de quadros |
| Subseções | RESOLUÇÃO · TAXA DE QUADROS |
| Sufixos de chip | · sem compressão · não suportado |
| Seção | TAMANHO DA IMAGEM |
| Ajustar | Imagem inteira, com faixas pretas se preciso. |
| Preencher | Ocupa a tela toda; corta as bordas. |
| Esticar | Ocupa a tela toda; distorce a imagem. |
| 1:1 | Um pixel da placa = um pixel da tela. |
| Seção | SOM |
| Linha | Som da placa |
| Seção | GRAVAÇÕES |
| Pasta | Filmes/ScreenMirror · {n} GB livres · cerca de {h} h em 1080p · botão “Abrir” |
| Rodapé | Screen Mirror {versão} · Licenças de código aberto |
| Diálogo | Licenças de código aberto · botão “Fechar” |

### 7.4 Estados do som
| Situação | Texto | Cor do ponto |
|---|---|---|
| Iniciando | Conectando ao som da placa… | neutro |
| Com som | Recebendo áudio de {placa} (+ medidor) | menta |
| Silencioso | Conectado a {placa}, mas nenhum som está chegando | amarelo |
| Sem permissão | Sem permissão de microfone. O vídeo continua normal. | amarelo |
| Placa sem áudio | Esta placa não envia som | neutro |
| Falha | Não foi possível iniciar o som (+ linha técnica) | vermelho |
| Desligado pelo usuário | Desligado. O vídeo continua normal. | — |

### 7.5 Avisos (§4.4)
| Aviso | Mensagem | Detalhe / ação | Cor | Duração |
|---|---|---|---|---|
| Gravação salva | Gravação salva em Filmes/ScreenMirror | Ação: **Abrir** | verde | 4 s |
| Gravação falhou | Não foi possível gravar nesta resolução | linha técnica | vermelho | até tocar |
| Pouco espaço | Pouco espaço livre. A gravação precisa de pelo menos 500 MB. | — | amarelo | 4 s |
| Sinal perdido | Sinal perdido. Confira o cabo HDMI. | linha técnica | amarelo | 4 s |
| Formato não suportado | A placa usa um formato de vídeo que ainda não é suportado | linha técnica | amarelo | 4 s |
| Falha ao abrir | Não foi possível abrir a placa. Desconecte e conecte de novo. | linha técnica | vermelho | até tocar |
| Modo recusado | A placa recusou essa resolução. Voltamos para a anterior. | `pedido 1920×1080 · 60 fps` | amarelo | 4 s |
| Permissão negada | Permissão negada. Desconecte e conecte a placa para tentar de novo. | — | amarelo | 4 s |
| fps ajustado | A placa não aceitou essa taxa de quadros | `pedido 60 fps · placa aplicou 30 fps` | amarelo | 4 s |

### 7.6 Rótulos de acessibilidade (contentDescription)
Ajustes · Fechar ajustes · Gravar · Parar gravação · Abrir última gravação · Som da placa · Volume · Dispensar · Fechar · Saúde do sinal · Nível do som.

---

## 8. Marca

Ícone v2 (conector HDMI + ponto menta sobre campo violeta) e banner da TV: especificação e regras de uso em [ICON_REDESIGN.md](ICON_REDESIGN.md). A prévia está em [brand/icon.svg](brand/icon.svg). No Android: `res/drawable/ic_launcher_{background,foreground,monochrome}.xml` e `tv_banner.xml`.

---

## 9. Mapeamento para Compose / Material 3

| Design | Compose |
|---|---|
| Cores | `darkColorScheme(background = bg, surface = surface, surfaceVariant = surface2, primary = violetStrong, onPrimary = Color.White, secondary = mint, error = red, onSurface = text, onSurfaceVariant = textSecondary, outline = border)` + `ExtendedColors` para `violet`, `violetText`, `yellow` e `gradientSignal` |
| Tipografia | `Typography(displaySmall = Display, titleLarge = Título, titleSmall = Item, bodyMedium = Corpo, labelMedium = Rótulo, bodySmall = Legenda)` + estilo `Technical` (mono) |
| Formas | `Shapes(extraSmall = 6.dp, small = 12.dp, medium = 16.dp, extraLarge = 24.dp)` |
| Foco | `Modifier.onFocusChanged` + `border(3.dp, text)` sobre `border(3.dp, Color.Black)` (dois contornos); na TV, + `graphicsLayer { scaleX = scaleY = 1.04f }` |
| Blur | `Modifier.graphicsLayer { renderEffect = BlurEffect(…) }` com `if (SDK_INT >= 31)`; senão, alpha 0.96 |
| Folha / painel | `ModalBottomSheet` (< 600dp) · `Box` animado com `slideInHorizontally` (≥ 600dp), escolhido por `WindowSizeClass` |
| Auto-ocultar | `LaunchedEffect(lastInteraction) { delay(4_000); visible = false }`; reinicia em qualquer toque ou tecla |
| Chips | `FilterChip` customizado (altura mín. 48dp) ou `Surface(onClick)` com `selected` |
| Chave | `Switch` com `SwitchDefaults.colors` + trilho em gradiente via `drawBehind` |

---

## 10. Critérios de aceite (checklist para QA)

- [ ] Todo texto tem contraste ≥ 4,5:1, inclusive sobre vídeo claro.
- [ ] Todo alvo de toque tem ≥ 48dp.
- [ ] Todo controle é alcançável só com setas + OK + Voltar e mostra o anel de foco.
- [ ] Abrir os ajustes leva o foco ao 1º controle habilitado; fechar devolve o foco para Ajustes.
- [ ] Os controles somem em 4 s sem interação; qualquer toque ou tecla os traz de volta.
- [ ] Durante a gravação, as predefinições, os chips de resolução/fps e a chave de som ficam desabilitados, com o aviso amarelo no topo do painel.
- [ ] Avisos de erro só saem com toque em ✕; os outros saem em 4 s.
- [ ] Desconectar a placa durante a gravação salva o arquivo.
- [ ] Nenhum termo técnico (MJPEG, YUY2, UVC…) aparece fora da linha mono.
- [ ] Os layouts aguentam textos 30% maiores sem quebrar.
- [ ] Sem blur no Android < 12, as superfícies ficam a 96% de opacidade.

---

## 11. Notas de implementação (decisões do PO, ciclo 5)

- **Fonte da verdade no código:** [ui/Theme.kt](../app/src/main/java/io/screenmirror/ui/Theme.kt). Nenhuma cor ou dp literal fora dele.
- **Blur:** Compose não tem *backdrop blur* (o `RenderEffect` desfoca o próprio conteúdo, não o vídeo atrás). Todas as superfícies usam opacidade sólida (90% overlay, 96% painel), que é o fallback previsto em §3.1. Revisitar só se o Compose ganhar backdrop blur estável.
- **Linha técnica:** usa `FontFamily.Monospace` do sistema em vez de JetBrains Mono, o que evita uma dependência nova. A aparência é equivalente.
- **Ícones:** usar os de `material-icons-core` quando existirem. Os que faltam (`tune`, `volume_off`…) viram `ImageVector` próprio em `ui/Icons.kt`; não adicionar `material-icons-extended`, que pesa vários MB.
- **Chips de resolução:** suportadas da maior para a menor, depois as "não suportado". Se a mesma resolução existe em MJPEG e YUY2, o MJPEG vem primeiro com o rótulo puro e o YUY2 vem com o sufixo "sem compressão". Os nomes MJPEG e YUY2 aparecem só na linha técnica.
- **"Gravações › Abrir"** abre a última gravação. Sem nenhuma gravação, o botão some, porque o Android não tem um *intent* confiável para abrir uma pasta.
- **Predefinições** são calculadas a partir dos modos que a placa anuncia (§4.6), por uma função pura em `domain/` com teste.
- **Marca (§8):** ícone e banner seguem os atuais até chegar o vetor final.
- **Sombras e brilhos (§3.4):** não implementados no DS-1. As superfícies a 90–96% já garantem o contraste; `Modifier.shadow` do Android não reproduz brilho colorido. Revisitar se o teste em aparelho pedir mais separação do vídeo.
- **Última gravação (§4.5):** vale só durante a sessão do app; reabrir o app começa sem miniatura.
- **Placa que falha no 1º modo** (sem modo anterior para voltar) mostra "Falha ao abrir" em vez de "Modo recusado", porque não há para onde voltar.
- **Predefinições (DS-2):** Menor atraso = maior fps; entre modos empatados, o menor com ≥ 720p (abaixo disso a imagem fica mole demais), senão o maior. Equilibrado = maior resolução com ≥ 30 fps, no menor fps ≥ 30. Se duas caem no mesmo modo, aparece só uma: Melhor qualidade, depois Menor atraso, vencem Equilibrado (um "equilíbrio" igual a um extremo não é meio-termo). Ícones: raio · polegar · HD.
- **"Aplicando…" (§4.7):** não implementado; o controller não expõe um estado de modo pendente. O pill mostra o modo novo quando ele entra. Revisitar se a troca passar de ~1 s no aparelho.
- **Folha / painel (§9):** `Box` + `AnimatedVisibility` próprios em vez de `ModalBottomSheet`, para manter o fluxo de foco do D-pad na mesma árvore. A alça é só visual (sem arrastar para fechar).
- **Foco ao abrir:** vai para a 1ª predefinição (ou "Avançado", durante a gravação), pulando o ✕, para um OK acidental não fechar o painel. Na TV, ao fechar, o foco volta ao bloco que abriu o painel (comportamento do DS-1).
- **Gravações:** "{n} GB" em unidades SI (como o Android); "cerca de {h} h em 1080p" estimado a 1080p60, o modo comum mais pesado, para não prometer demais.
- **Chips de resolução:** um formato não suportado só aparece se nenhum modo suportado tiver aquela resolução.
- **Estado vazio:** a 4ª peça diz "Este tablet" quando a menor largura da tela é ≥ 600dp.
- **Licenças:** o scrim de 70% é o *dim* da janela do diálogo; tocar na margem de 24dp em volta do cartão não fecha.
- **Onboarding:** sem indicador de página; em telas ≥ 600dp, texto à esquerda e lista/botão à direita.
- **Toque travado (§12.4):** o aviso usa o ponto `mint`, porque §4.2 não tem cor “informativa”. O anel volta a zero com `ChipMs` (120ms), sem token próprio. No TalkBack, o toque duplo na dica destrava direto: é uma ação de acessibilidade, que a palma apoiada não dispara. O estado não é lembrado; o app sempre abre destravado (decisão do PO).
- **Zoom (§12.2):** o indicador só diz “Toque para voltar ao tamanho normal” quando é botão; durante a pinça, diz só “Zoom 2,0×”. Na volta a 1× (200ms), o deslocamento encolhe em linha reta junto com o zoom.
- **Girar/espelhar (§12.1):** a gravação usa a orientação do momento em que começou; como os chips ficam bloqueados durante a gravação, tela e arquivo nunca divergem.
- **Atraso do som (§12.5):** subir o atraso dá um silêncio curto até o buffer encher; baixar descarta o som atrasado, sem tocar tudo acelerado. Desabilitado também quando a placa não envia som (`NO_DEVICE`), como o texto pede.
- **Sobre a placa (§12.6):** a entrada só aparece com uma placa aberta (inclusive sem formato suportado, quando o relatório é mais útil). Sem nome legível, mostra “Placa de captura”. Toda linha YUY2 leva “sem compressão”, porque o diálogo já nomeia cada formato. A lista mostra até 48 linhas e depois “e mais {n}”; o relatório tem no máximo 4 000 caracteres (regra 4). Áudio UAC fora de 48 kHz/16 bit aparece com o sufixo “não suportado”; se só a entrada do sistema funciona (ex.: UAC2), mostra 48 kHz · estéreo. “Copiar relatório” ocupa a largura toda, com “Fechar” embaixo à direita, para caber em 360dp.
- **Silenciar (§13.2):** fica na sessão (sobrevive a reconectar a placa) e só some ao fechar o app. Na TV, OK em Som só silencia com som tocando; nos outros casos (desligado, sem som, sem permissão) abre o painel.
- **Gestos (§13.3):** o brilho parte do ajuste do sistema lido de forma linear (0–255); em aparelhos com curva própria o 1º movimento pode dar um pequeno salto. O brilho da janela é solto ao entrar na janela flutuante (para não valer para a tela inteira) e volta ao expandir. A largura de 56dp do indicador virou o token `GestureCard`.
- **Janela flutuante (§13.4):** abrir a última gravação (“Abrir”) não conta como sair do app, então não abre a janela flutuante; vale RN-12, como antes. O `Toast` de sucesso ou de pouco espaço tira o aviso correspondente do app; o de erro continua esperando o ✕. O anel do estado vazio aparece sem o ícone do meio.
- **Replay (§13.5):** enquanto salva, o anel fica congelado (não continua enchendo) e recomeça vazio depois (ADR-007). Salvar ocupa a thread do dispositivo por alguns segundos sem parar vídeo, gravação nem codificador; um toque em Gravar/Parar nesse meio tempo é aplicado logo depois. O chip marcado é a duração em uso. stateDescription em 60 s: “último minuto”.
- **H.265 (§14.2, decisão do PO):** só com codificador HEVC de hardware; sem um, a linha some. Se o modo não couber no codificador, ou ele falhar ao configurar/iniciar, aquele modo grava em H.264 pelo resto da sessão, sem aviso de erro. Embaixo da chave aparece uma linha com ponto amarelo: “O H.265 do aparelho não aceita este modo de vídeo. Nele, a gravação usa H.264.” ou “O H.265 falhou neste modo de vídeo. Nele, a gravação usa H.264.” A estimativa da pasta só usa o 0,6× quando o H.265 está mesmo em uso.
- **Aviso de gravação (§14):** com a I-13, usa o texto de §14: “Pare a gravação para mudar qualidade, som, replay, timer, narração ou girar a imagem.”
- **Narração (§14.4, RN-19):** a chave **não** é lembrada (RN-19, já em §14.4); só os dois volumes são. Se o microfone não abrir (sem conflito com a entrada do sistema) ou cair, a chave volta a desligada com o aviso “O microfone parou…” + linha técnica. Qualquer falha ao abrir o microfone enquanto a placa usa a entrada do sistema conta como “Este aparelho não deixa…” e vale até fechar o app. “Abrir configurações” só aparece com a chave desligada; a legenda de permissão some ao ligar com a permissão já liberada. O mini pill fica no canto superior esquerdo sempre que os controles estão ocultos (o toque travado já os oculta).
- **Cronômetro (§14.2):** os minutos são arredondados para baixo (17 min 56 s = “~17 min”), como em “Espaço para”.
- **Galeria (§14.3):** os avisos ficam no rodapé da galeria, não no topo, para não cobrir o cabeçalho. Sem miniatura, o card mostra só o `Videocam`, sem o círculo de ▶ por cima. Abaixo de 1 GB o tamanho vai em MB (“850 MB”). No renomear, os botões ficam sempre em 2 linhas (Salvar com a largura toda em cima), sem medir se cabem numa. ← → seguem a ordem do card; ↓ na miniatura passa pela linha de ações antes do próximo card (busca geométrica do Compose). Carregando ou vazia, o foco vai para ←. Depois de apagar, ele vai para a miniatura do 1º card. Se quem abriu a galeria sumiu (ex.: apagou o último vídeo), o foco volta para Ajustes.
- **Galeria e permissões (RN-18):** sem permissão de armazenamento, o MediaStore só lista os arquivos que esta instalação criou. Arquivos de uma instalação anterior podem nem aparecer. Quando aparecem, apagar ou renomear passa pela confirmação do Android.

---

## 12. Recursos v0.3

UI de I-01, I-02, I-04, I-07, I-12 e I-20 ([ROADMAP](ROADMAP.md)). Só reaproveita componentes de §4; os tokens novos estão em §12.7.
**Aviso de gravação (substitui o texto de §7.3):** “Pare a gravação para alterar qualidade, som ou girar a imagem.”

### 12.1 Girar e espelhar (I-01) — painel, seção TAMANHO DA IMAGEM
| Item | Especificação |
|---|---|
| Lugar | Abaixo da frase de §4.8: linha de **3 chips** (§4.7) em colunas iguais, e uma legenda embaixo. |
| Comportamento | Chips **independentes** (liga/desliga), não rádio: `toggleable`, `Role.Switch`. Ligado = superfície de selecionado (§3.1). Lembrados entre sessões. |
| Textos | `Girar 180°` · `Espelhar ↔` · `Espelhar ↕` · legenda: “Girar e espelhar também valem para a gravação.” |
| Gravando | Desabilitados (45%), porque mudam o arquivo. O aviso amarelo do topo explica o motivo. |
| D-pad / TV | ← → entre os chips, OK alterna. Na TV ficam no painel (bloco **Tela**). |
| contentDescription | “Girar 180 graus” · “Espelhar na horizontal” · “Espelhar na vertical” + stateDescription “ligado/desligado”. |

### 12.2 Zoom (I-02) — sobre o vídeo, só no toque
| Item | Especificação |
|---|---|
| Gestos | Pinça: de 1× a `ZoomMax` (4×). Arrastar com 1 dedo só quando > 1×, sem passar das bordas da imagem. **Toque duplo** volta a 1× (animação `ZoomResetMs`). Com 1×, o toque duplo não faz nada (fica reservado para a I-08). |
| Indicador | `Pill` (§4.1, 40dp) com o valor `2,0×` (Chip, tabular), no **canto superior direito**, alinhado ao pill de status (mesma margem de §3.3). Aparece durante a pinça e some `ZoomHintMs` depois. Com os controles visíveis e zoom > 1×, ele fica na tela e vira botão (alvo de 48dp): o toque volta a 1×. **Em `narrow`** (< `NarrowControlsBreakpoint` ao lado do painel) ele desce para a linha de baixo do pill (TopEnd, topo = `pillTop + PillHeight + Sm`) e, enquanto estiver visível, a coluna de avisos desce para baixo dele; o pill de status guarda `Touch + Sm` de folga dos dois lados para nunca encostar no cadeado (§12.4). |
| Toque simples | Continua mostrando e ocultando os controles. Para distinguir do toque duplo, ele espera ~300 ms (aceitável). |
| Bloqueios | Sem zoom com o painel ou a folha aberta, com o toque travado (§12.4) ou na TV. O zoom volta a 1× ao trocar o modo, o tamanho da imagem ou ao reconectar. Não é lembrado. A gravação sai sem zoom. |
| contentDescription | Indicador: “Zoom 2,0×. Toque para voltar ao tamanho normal”. |

### 12.3 Guias (I-04) — painel, seção nova GUIAS; linhas sobre o vídeo
| Item | Especificação |
|---|---|
| Controle | 4 chips de **escolha única** (§4.7, rádio) em grade de 2 colunas: `Nenhuma` · `Terços` · `Grade` · `Área segura`. Legenda: “Só aparecem na tela; não vão para a gravação.” Ficam liberados durante a gravação. São lembrados. |
| Desenho | As linhas ficam no **retângulo da imagem** (não da tela) e acompanham o zoom, sem engrossar o traço. Cada linha tem halo `GuideHalo` de 3dp por baixo e traço `GuideLine` de 1dp por cima. O halo escuro aparece no vídeo claro e o traço claro aparece no escuro, como no foco (§3.5). |
| Terços | 2 + 2 linhas a 1/3 e 2/3. |
| Grade | 4×4 (3 + 3 linhas). |
| Área segura | Retângulo de 90% contínuo + retângulo de 80% tracejado (`Dash` 4dp), centralizados. Sem rótulos sobre o vídeo. |
| Camada | Acima do vídeo e abaixo de pill, avisos e controles. Ficam visíveis com os controles ocultos e com o toque travado. |
| TV | Igual (o vídeo é o mesmo). Sem foco nas linhas, que são só decoração (`contentDescription = null`). |

### 12.4 Travar o toque (I-07) — overlay; não existe na TV
| Item | Especificação |
|---|---|
| Botão | `RoundButton` de 48dp (`Touch`) com ícone de cadeado aberto, no **canto superior esquerdo** em todos os formatos de toque (§5), alinhado ao centro do pill de status. Some e aparece junto com os controles. |
| Ao travar | Os controles, o pill e o indicador de zoom somem (como em “controles ocultos”). Aviso informativo (§4.2, 4 s): “Toque travado. Toque e segure o cadeado por 2 s para destravar.” Avisos e guias continuam visíveis; o ✕ dos erros só funciona depois de destravar. |
| Toque travado | Qualquer toque mostra no **centro** uma `GlassCard` com `RoundButton` de 56dp (cadeado fechado) e o texto “Toque e segure 2 s para destravar” (Corpo). A dica some `UnlockHintMs` depois do último toque. |
| Progresso | Só conta um toque **novo que começa no cadeado**, para a palma apoiada não destravar. Um anel `RingStroke` em `gradientSignal` enche em `UnlockHoldMs` (linear). Se soltar antes, o anel volta a zero em 120ms. Ao completar: vibração curta, a dica some e os controles voltam. |
| Teclas | Volume, teclado e D-pad continuam funcionando. Qualquer tecla traz os controles de volta, e OK no botão de cadeado destrava na hora. |
| contentDescription | Botão: “Travar toque” / “Destravar toque”. Dica: “Destravar toque: toque e segure”. |

### 12.5 Atraso do som (I-12) — painel, seção SOM, abaixo do volume
| Item | Especificação |
|---|---|
| Controle | Linha “Atraso do som” (Item) com o valor à direita (Chip, tabular). Abaixo, o slider de §4.9 (mesmo trilho e polegar) de 0 a 300 ms, com passo de `AudioDelayStepMs` (31 posições). Abaixo, a legenda. |
| Valor | `Sem atraso` (0) · `+120 ms` (de 10 a 300). |
| Legenda | “Se o som chegar antes da imagem, atrase até os dois baterem.” |
| Estados | Desabilitado (45%) com o som desligado ou sem som da placa, como o volume. **Liberado durante a gravação** (não afeta o arquivo). Lembrado. |
| D-pad | ← → muda de 10 em 10 ms. |
| contentDescription | “Atraso do som” + stateDescription “120 milissegundos”. |

> Fone Bluetooth **atrasa** o som, e atrasar mais não corrige isso. Por isso a legenda não promete corrigir o Bluetooth.

### 12.6 Sobre a placa (I-20) — painel → diálogo
| Item | Especificação |
|---|---|
| Entrada | `ListButton` “Sobre a placa”, entre GRAVAÇÕES e o rodapé. Funciona durante a gravação. |
| Diálogo | Mesmo molde de §4.12 (máx. 400dp, raio 24, scrim 70%, lista rolável, itens focáveis para o D-pad rolar). Fecha com ✕, “Fechar” ou Voltar, e também quando a placa é desconectada. |
| Cabeçalho | Título “Sobre a placa” + nome da placa (Item) + linha mono `VID:PID 534d:2109 · UVC 1.00`. |
| VÍDEO | Rótulo de seção. Uma linha por formato e resolução: `1920×1080 · 60, 30 fps` (Corpo) + sufixo em Legenda (“sem compressão” / “não suportado”) + nome do formato em mono à direita (`MJPEG`, `YUY2`, `NV12`…). A ordem segue §11 (suportados primeiro). Se a placa não informar nenhum modo: “A placa não informou nenhum modo.” |
| SOM | Rótulo de seção. `48 kHz · estéreo` + mono `UAC · 16 bit`. Sem áudio: “Esta placa não envia som”. |
| Botões | Fixos fora da rolagem: `PrimaryButton` “Copiar relatório” (recebe o foco ao abrir) + `TextAction` “Fechar”. Depois de copiar, o botão mostra “Copiado” com ✓ em `mint` por `CopiedMs` e depois volta ao normal. |
| Relatório | Texto simples, com nomes técnicos permitidos: versão do app, Android e modelo do aparelho, e as mesmas listas. Só os textos sanitizados (regra 4). Vai só para a área de transferência. |
| contentDescription | “Copiar relatório” · “Fechar”. |

### 12.7 Tokens novos (em `ui/Theme.kt`)
| Token | Valor | Uso |
|---|---|---|
| `GuideLine` | `text` @ 70% | Traço das guias |
| `GuideHalo` | `bg` @ 45% | Halo das guias (contraste em vídeo claro) |
| `GuideStroke` / `GuideHaloStroke` | 1dp / 3dp | Espessuras |
| `SafeAreaAction` / `SafeAreaTitle` | 0,90 / 0,80 | Retângulos da área segura |
| `GridDivisions` | 4 | Grade 4×4 |
| `ZoomMax` · `ZoomResetMs` · `ZoomHintMs` | 4× · 200ms · 1 000ms | Zoom |
| `UnlockHoldMs` · `UnlockHintMs` | 2 000ms · 3 000ms | Travar toque |
| `AudioDelayMaxMs` · `AudioDelayStepMs` | 300 · 10 | Atraso do som |
| `CopiedMs` | 2 000ms | Estado “Copiado” |

---

## 13. Recursos v0.4

UI de I-14, I-08, I-09 e I-15 ([ROADMAP](ROADMAP.md)), com as regras RN-13..15 de [PRODUCT](PRODUCT.md). Só reaproveita §4 e §12; os tokens novos estão em §13.6.
**Substitui §4.13:** OK em Gravar grava ou para; OK em Som silencia (§13.2); OK em Replay salva (§13.5); OK nos demais abre o painel.

### 13.1 Onde fica cada coisa (§5)
| Formato | Silenciar | Salvar replay (só com a chave ligada) | Gestos | Janela flutuante |
|---|---|---|---|---|
| Celular em pé | `RoundButton` 48dp no **canto superior direito**, espelhando o cadeado | Rodapé: Ajustes (borda esq.) · **Replay** · Gravar (centro) · Última (borda dir.). O Replay fica centrado no vão entre Ajustes e Gravar (8dp de cada lado) e o Gravar não sai do centro | Sim | Sim |
| Celular deitado / tablet | Igual | Linha inferior direita: [timer] · [última] · Ajustes · **Replay** · Gravar | Sim | Sim |
| TV | Bloco **Som** da barra | Bloco novo **Replay**, logo depois de Gravar | Não (sem toque) | Não (RN-14) |

`ponytail:` o vão do rodapé em pé só cabe a partir de 360dp de largura (a base de §5). Se aparecer um aparelho de 320dp, o Replay sobe para a linha do timer.
**Ordem de foco (teclado/D-pad):** cadeado → silenciar → [zoom] → rodapé, da esquerda para a direita (o zoom é composto depois do Silenciar).
**`narrow`** = largura que sobra ao lado do painel **menos os insets horizontais de `safeDrawing`** (recorte, barras) abaixo de `NarrowControlsBreakpoint` (640dp). Em `narrow` **com o painel aberto**, a linha inferior mostra só **Replay** e **Gravar**: Ajustes e Última saem (o painel tem o próprio Fechar; o timer continua acima). Em `narrow` com fonte do sistema acima de `PillFpsMaxFontScale` (1,15×), o pill mostra só `1080p`, sem o `· 60`.
**Barra da TV:** cada bloco divide a largura (`weight(1f, fill = false)`, nunca empurrado para fora) e o valor corta com reticências. O bloco Replay tem contentDescription “Salvar replay” + stateDescription do botão (§13.5).

### 13.2 Silenciar (I-14) — overlay
| Item | Especificação |
|---|---|
| Botão | `RoundButton` 48dp (`Touch`) na mesma linha do cadeado (§12.4), alinhado ao centro do pill. Aparece e some junto com os controles, e some também com o toque travado. Em `narrow`, ele ocupa a folga `Touch + Sm` que o pill já guarda à direita, e o zoom continua na linha de baixo (§12.2). Fora de `narrow`, o indicador de zoom passa para a esquerda dele (fim = `Touch + Sm`), fixo, sem pular quando os controles somem. |
| Estados | **Com som:** ícone `volume_up`. **Silenciado:** ícone `volume_off` com a superfície de selecionado (§3.1: `violet` 20% + borda 1dp `violet`) por cima do `surface` 90%. **Desabilitado** (45%): quando não há som tocando (som desligado, placa sem som, sem permissão ou falha). |
| Regra | Só zera a reprodução (RN-15): a gravação e o replay continuam com som. Funciona durante a gravação. Mexer no volume (slider ou gesto) tira o silêncio. Não é lembrado: o app sempre abre com som. |
| Pill de status | **Silenciado ≠ desligado.** Silenciado: `volume_off` em `text` **com** as 3 barras de nível vivas (o som chega e vai para o arquivo). Desligado ou sem som: `volume_off` em `textSecondary`, sem barras (§4.1). |
| Painel, SOM | Linha de estado (§7.4) sem ponto: “Silenciado. A gravação continua com som.” O medidor continua ativo. |
| TV | OK no bloco Som silencia ou volta o som. O valor muda de `70%` para `Silenciado`, com o ícone `volume_off`. Com o som desligado (valor “Desligado”), OK abre o painel em SOM, como hoje. Volume e atraso ficam no painel. |
| contentDescription | Botão: “Silenciar” / “Ativar som” (o rótulo muda, como no cadeado). Pill: “Som silenciado” / “Som da placa desligado”. |

### 13.3 Gestos (I-08) — sobre o vídeo, só no toque
| Item | Especificação |
|---|---|
| Quando valem | Só com zoom 1×, toque destravado e painel/folha fechados, e nunca na TV nem na janela flutuante (RN-15). O dedo precisa começar no vídeo (não num botão) e fora de `WindowInsets.systemGestures`, para não brigar com a cortina de notificações nem com o gesto de Voltar. |
| Deslizar | Com 1 dedo, mais vertical que horizontal, depois do *touch slop*. **Metade esquerda = brilho, metade direita = volume.** Para cima aumenta. Percorrer `GestureFullSwipe` da altura vai de 0 a 100%. Um 2º dedo cancela o deslize e vira pinça (zoom). Não mostra nem esconde os controles. |
| Indicador | `GlassCard` em pílula (raio 999) com 56dp de largura, no **centro da tela**. De cima para baixo: ícone (24), trilho vertical `GestureTrack` × `MeterHeight` com fundo `BarOff` e preenchimento em `gradientSignal` subindo de baixo, e o valor `70%` (Chip, tabular). Aparece no 1º movimento (`FadeInMs`), segue o dedo sem animação e some `GestureHintMs` depois de soltar (`FadeOutMs`). |
| Brilho | Ícone de sol. Começa no brilho atual do sistema, com piso em `BrightnessMin` (aparece `1%`) para a tela nunca apagar. É o brilho da janela: vale só com o app aberto, não é lembrado e, ao sair do app, o do sistema volta. |
| Volume | É o mesmo valor do slider de SOM (§4.9). Ícone `volume_up`, que vira `volume_off` em 0%. Tira o silêncio (§13.2). Sem som tocando, o indicador aparece a 45% com `volume_off` e `Sem som`, e nada muda. |
| Toque duplo | Ajustar → Preencher; de Preencher, Esticar ou 1:1 → Ajustar. Aviso curto: `Pill` de 40dp no centro com o nome do modo (`Preencher` / `Ajustar`, Chip), que some em `GestureHintMs`. Muda o mesmo ajuste do painel (lembrado). Com zoom > 1×, o toque duplo continua voltando a 1× (§12.2). |
| Acessibilidade | Todo gesto tem um equivalente: volume → slider de SOM; tamanho → TAMANHO DA IMAGEM (painel ou bloco Tela); brilho → brilho do sistema (de propósito, sem controle próprio). Com o TalkBack, os gestos não chegam ao app, mas tudo continua nos controles. O indicador e o aviso não recebem foco nem contentDescription, porque só repetem o gesto. |

### 13.4 Janela flutuante (I-09) — picture-in-picture
| Item | Especificação |
|---|---|
| Quando | Ao sair do app (Início ou Recentes) com a placa conectada e o vídeo na tela (RN-14). No estado vazio e no onboarding, o app sai normalmente. A janela tem a proporção da imagem (já girada), dentro do limite do Android (2,39:1). A entrada usa `sourceRectHint` = retângulo da imagem, para animar sem salto. |
| Ao entrar | Fecham painel, folha e diálogos. O zoom volta a 1×. Somem controles, pill, avisos, guias, o indicador de gesto e a dica de destravar. Se o toque estava travado, ele continua travado na volta. |
| Dentro | Só o vídeo, em **Ajustar** (a janela já tem a proporção certa). **Gravando:** ponto `red` de `LiveDot` pulsando (`PulseMs`) no canto superior esquerdo, com margem `Sm` e contorno de `ThumbnailStroke` em `bg` para aparecer sobre vídeo vermelho. Nada mais: nenhum texto é legível nesse tamanho. |
| Placa desconectada | Só o anel parado de §4.11, centralizado, com `PipEmptyRingFraction` da altura e sem textos. Ao expandir, aparece o estado vazio normal. |
| Ações (`RemoteAction`) | No máximo 2, nesta ordem: **Silenciar / Ativar som** (o ícone mostra a **ação**, não o estado: `volume_off` em Silenciar, `volume_up` em Ativar som) e **Salvar replay** (ícone de replay; só aparece com a chave ligada e fica desabilitado com o buffer vazio ou enquanto salva). Gravar e Parar ficam de fora: para isso, o usuário expande a janela. Expandir e Fechar já vêm do sistema. |
| Retorno | O aviso de §4.2 não cabe na janela, então usa o `Toast` do sistema: “Replay salvo em Filmes/ScreenMirror”. Em caso de falha: “Não foi possível salvar o replay. Abra o app para ver o motivo.”, e o aviso de erro fica esperando no app até o ✕. Pouco espaço: a mesma mensagem de §13.5. |
| Voltar ao app | Expandir volta com os controles ocultos (aparecem no 1º toque), em zoom 1× e com o tamanho de antes. Fechar a janela aplica RN-12. |
| Textos | `RemoteAction` (título = contentDescription): “Silenciar” · “Ativar som” · “Salvar replay”. |

### 13.5 Replay instantâneo (I-15) — painel (GRAVAÇÕES) e overlay
| Item | Especificação |
|---|---|
| Chave | Em GRAVAÇÕES, abaixo da linha da pasta e antes de “Sobre a placa”: linha `Replay instantâneo` (Item) + a chave de §4.9 (mesmo molde de “Som da placa”, `Role.Switch`). Legenda: “Guarda os últimos instantes para você salvar depois. Gasta mais bateria e esquenta o aparelho.” Vem desligada (RN-13) e é lembrada. **Durante a gravação, a chave e os chips de duração ficam desabilitados (45%)**, como a qualidade (RN-04), e o aviso do topo do painel passa a dizer “Pare a gravação para alterar qualidade, som, replay ou girar a imagem.” O botão Salvar replay continua funcionando. |
| Duração | Só com a chave ligada: 3 chips de escolha única (§4.7, rádio) em 3 colunas: `30 s` · `1 min` · `2 min`. Padrão `30 s`, lembrado. ← → entre os chips. |
| Não cabe (RN-13) | Os chips que não cabem nos 128 MB ficam **desabilitados (45%)**, sem sumir, para a linha não pular ao trocar de qualidade. Abaixo deles, a legenda “Na qualidade atual, cabe até 1 min.” Se a escolhida não couber, vale a maior que cabe (esse chip aparece marcado), e a escolhida volta quando couber de novo. Se nenhuma couber, a chave fica desabilitada com “O replay não cabe na memória nesta qualidade.” **PO: RN-13 diz “só aparecem”; peço que aceite desabilitar em vez de esconder.** |
| Botão | Círculo de 56dp (`SettingsButton`) com `surface` 90% + borda, como o Ajustes. No miolo, o ícone de replay (`IconSmall`) em cima do tempo `0:42` (`Type.RoundValue`). Na borda, um anel `RingStroke` em `gradientSignal` (o mesmo do destravar, §12.4) que enche conforme o buffer enche. Pressionado = §4.3. |
| Estados | **Vazio** (logo depois de ligar, reconectar ou trocar a qualidade, que zera o buffer): `0:00`, anel vazio, desabilitado (45%). **Enchendo:** anel parcial, tempo subindo de 1 em 1 s. **Cheio:** anel completo, tempo parado na duração (`0:30` · `1:00` · `2:00`). **Salvando:** o anel vira um arco girando (`SpinMs`), o miolo fica a `SavingAlpha` e o botão não aceita toque (como Gravar, §4.4). Enquanto salva, **Gravar** fica desabilitado (45%, stateDescription “aguarde”; na TV o bloco continua focável com o valor `Aguarde` e OK não faz nada): nem começa nem para a gravação. **Depois de salvar** o buffer **não** zera: guarda o mesmo conteúdo e volta a encher a partir do próximo quadro-chave, então um 2º salvamento pode repetir parte do 1º. Os poucos segundos do próprio salvamento não entram no buffer (`ponytail:` aceito pelo PO; um cursor fixado durante o salvamento os incluiria). Funciona igual durante uma gravação. Some junto com os controles e com o toque travado. |
| Salvo | Aviso de sucesso (§4.2, verde, 4 s): “Replay salvo em Filmes/ScreenMirror” + **Abrir**. A miniatura da última gravação passa a mostrar o replay. |
| Falhas | Pouco espaço (RN-08, amarelo, 4 s): “Pouco espaço livre. O replay precisa de pelo menos 500 MB.” Erro (vermelho, fica até o ✕): “Não foi possível salvar o replay” + linha técnica. |
| TV | Bloco **Replay**, só com a chave ligada, entre Gravar e Qualidade: ícone de replay, rótulo REPLAY e valor `0:42` / `1:00` / `Salvando…`. OK salva. Vazio ou salvando, o bloco continua focável (o D-pad não pula), mas OK não faz nada. Com 6 blocos, `TvBlockMinWidth` = 104dp para caber em 720dp. |
| contentDescription | Botão: “Salvar replay” + stateDescription “últimos 42 segundos” / “últimos 2 minutos” / “vazio” / “salvando”. Chave: “Replay instantâneo”. Chips: “30 segundos” · “1 minuto” · “2 minutos”. |

### 13.6 Tokens novos e alterados (em `ui/Theme.kt`)
| Token | Valor | Uso |
|---|---|---|
| `GestureTrack` | 96dp (espessura = `MeterHeight`) | Trilho vertical de brilho/volume |
| `GestureCard` | 56dp | Largura do indicador de gesto |
| `GestureFullSwipe` | 0,60 da altura | Deslize de 0 a 100%. É o ajuste de sensibilidade: calibrar no aparelho |
| `GestureHintMs` | = `ZoomHintMs` (1 000ms) | Indicador de gesto e aviso Ajustar/Preencher |
| `BrightnessMin` | 0,01 | Piso do brilho da janela |
| `PipEmptyRingFraction` | 0,50 | Anel do estado vazio na janela flutuante |
| `Type.RoundValue` | 12sp · Bold · tabular · `text` | Tempo dentro do botão de replay |
| `TvBlockMinWidth` | 112 → **104dp** | Barra da TV com 6 blocos |
| `NarrowControlsBreakpoint` | 480 → **640dp** (descontados os insets horizontais) | Layout `narrow` dos controles (§13.1) |
| `PillFpsMaxFontScale` | 1,15 | Acima disso, em `narrow`, o pill omite o `· 60` |

---

## 14. Recursos v0.5

UI de I-18, I-16, I-17 e I-13 ([ROADMAP](ROADMAP.md)), com as regras RN-16..19 de [PRODUCT](PRODUCT.md). Só reaproveita §4, §12 e §13; os tokens novos estão em §14.6.
**Aviso de gravação (substitui §13.5):** “Pare a gravação para mudar qualidade, som, replay, timer, narração ou girar a imagem.”
**Ordem do painel (substitui §4.10):** … SOM → **GRAVAÇÕES** (pasta · Ver gravações · Qualidade da gravação · H.265 · Timer · Replay) → **NARRAÇÃO** (§14.4) → Sobre a placa → rodapé. A narração tem seção própria: ela nunca toca no alto-falante, então não cabe em SOM (o que se ouve), e assim GRAVAÇÕES não fica comprida demais.
**Miniatura “última gravação” (substitui §4.5 e §11):** abre a **galeria** (§14.3), não o vídeo. Vem do MediaStore (o vídeo mais novo), então continua entre sessões (B-24). Some com a galeria vazia e se atualiza depois de apagar ou renomear. O ícone `play_arrow` vira `VideoLibrary`; contentDescription: “Ver gravações”. O “Abrir” do aviso “Gravação salva” continua abrindo o vídeo direto.

### 14.1 Onde fica cada coisa (§5)
| Formato | Timer · Qualidade · Narração | Galeria | Indicador de microfone |
|---|---|---|---|
| Celular em pé / deitado / tablet | Painel, GRAVAÇÕES e NARRAÇÃO | Miniatura do rodapé ou GRAVAÇÕES › “Ver gravações” | No pill e, com os controles ocultos, no mini pill do canto superior esquerdo |
| TV | Painel (bloco Ajustes), ×1,25 | Só GRAVAÇÕES › “Ver gravações” (a barra continua com 6 blocos) | No pill e no mini pill |

### 14.2 Timer (I-18) e qualidade (I-16) — painel, GRAVAÇÕES
| Item | Especificação |
|---|---|
| Pasta | A linha de §7.3 continua, sem o “Abrir”. O “cerca de {h} h em 1080p” passa a usar a qualidade e o codec escolhidos, e muda na hora ao trocar. Logo abaixo: `ListButton` “Ver gravações”, sempre visível (o vazio é tratado na galeria) e liberado durante a gravação. |
| Qualidade | Linha `Qualidade da gravação` (Item) + 3 cards de rádio de §4.6 **sem a coluna de ícone** (`selectableGroup`, ↑↓). Legenda dentro do card: **Econômica** “Arquivos com metade do tamanho; imagem mais suave.” · **Padrão** “Bom para quase tudo.” · **Alta** “Mais nítida em movimento; arquivos 50% maiores.” Padrão vem marcada. É lembrada. |
| Aviso de replay | Com o replay ligado, embaixo dos cards: “Trocar a qualidade apaga o replay guardado.” (Legenda). |
| H.265 | `SwitchRow` “Arquivos menores (H.265)” + legenda “Mesma imagem em arquivos menores. Alguns apps de vídeo e TVs antigas não abrem esse formato.” Se o aparelho não tiver o codificador HEVC, a linha **some** (não fica desabilitada). Vem desligada e é lembrada. **PO/dev:** a promessa de “menor” só vale se o HEVC usar um bitrate menor (ex.: 0,6×) e a estimativa da pasta levar isso em conta; senão o texto precisa virar “Imagem melhor no mesmo tamanho”. |
| Timer | Linha `Parar a gravação sozinha` (Item) + 5 chips de escolha única (§4.7) em grade de **3 colunas** (3 + 2, a última célula vazia): `Desligado` · `15 min` · `30 min` · `1 h` · `2 h`. Legenda: “Volta para Desligado quando você fecha o app.” (RN-16). |
| Gravando | Cards, chave H.265 e chips do timer ficam desabilitados (45%). O aviso amarelo do topo explica o motivo. |
| contentDescription | Cards: o nome + a legenda. Chips: “Timer desligado” · “15 minutos” · “30 minutos” · “1 hora” · “2 horas”. |

**Cronômetro gravando (substitui a 2ª linha de §4.4):** fica a linha que acaba primeiro. Com o timer antes do fim do espaço: “Para sozinha em ~17 min”, “Para sozinha em ~1 h 05 min” e, no último minuto, “Para sozinha em 42 s” (com contagem por segundo). Sem timer, ou se o espaço acabar antes: “Espaço para ~…” como hoje. Sempre em minutos, nunca `17:56`, para não parecer hora do relógio.
**TV:** o bloco Gravar mantém o valor `12:04` e ganha uma 4ª linha em Legenda, só com o timer ligado: “para em ~17 min”. O Gravar recebe o stateDescription “gravando, para sozinha em 17 minutos”.
**Ao parar sozinha:** o mesmo aviso de sucesso de §7.5 (verde, 4 s, **Abrir**), com o texto “Tempo do timer acabou. Gravação salva em Filmes/ScreenMirror”. A miniatura se atualiza.

### 14.3 Galeria (I-17) — tela cheia sobre o monitor
| Item | Especificação |
|---|---|
| Container | Tela cheia composta por cima do vídeo (mesma Activity, sem PiP ao abrir), fundo `SurfacePanel`, entra com `FadeInMs`. O vídeo, o som, a gravação e o replay continuam por trás. Os avisos (§4.2) ficam **por cima** da galeria. Fecha com Voltar ou com o botão ← do cabeçalho; ao fechar, o foco volta para quem a abriu. Padding `safeDrawing` + margem de §3.3. |
| Cabeçalho | `RoundButton` 48dp com `ArrowBack` (“Voltar”) · título **Gravações** (Título, `heading()`) · abaixo, em Legenda, “{n} vídeos · {x} GB”. Gravando, à direita: `Pill` com `PulsingDot` vermelho + `12:04` (+ `Mic` se a narração estiver ativa). |
| Grade | **Um layout só:** `LazyVerticalGrid(GridCells.Adaptive(GalleryCellMin))`, com gap `Md`. Isso dá 1 coluna no celular em pé, 3 deitado, 4–5 no tablet e 3 na TV. Ordem: do mais novo para o mais antigo (RN-18). Sem lista separada. |
| Card | `GlassCard` (raio 16, `Surface2`). **Miniatura** 16:9 (`ThumbAspect`) cortada em `RadiusCard` no topo, com `loadThumbnail` em IO (como em `LastRecordingButton`); sem miniatura: `Surface2` + `Videocam` em `textSecondary`. Por cima dela: círculo `IconBox` `Surface` 90% com `PlayArrow` (centro), tag de duração `12:04` em baixo à direita e tag **REPLAY** em cima à esquerda (só nos replays). As tags têm raio 6, fundo `Surface`, padding `Xs`/`Sm` e texto em `Type.Label` (REPLAY em `VioletText`, duração em `text`). Abaixo: nome (Item, máx. 2 linhas, reticências) e, em Legenda (máx. 2 linhas), “Hoje · 14:32 · 1,2 GB” (ou “Ontem”, “22 nov”, “22 nov 2025”; tamanho em SI). Por último, uma linha à direita com 3 `RoundButton` de 48dp: `Share` · `Edit` · `Delete`. Sem menu ⋮: as ações ficam à vista e o D-pad as percorre. |
| Ações | **Assistir:** tocar ou dar OK na miniatura (`ACTION_VIEW`, como hoje). **Compartilhar:** seletor do sistema “Compartilhar vídeo”; o botão some se nada puder receber (comum na TV). **Renomear** e **Apagar:** diálogos abaixo. Sem app de vídeo: aviso amarelo “Nenhum app instalado abre este vídeo.” |
| Renomear | `AppDialog` “Renomear”. Rótulo “Nome do vídeo” (Legenda) + campo: altura mín. `FieldMinHeight`, `Surface2`, raio 12, borda 1dp `border` (com foco: `FieldFocusStroke` `violet`), texto em Item e sufixo fixo `.mp4` em Legenda, fora da edição. Abre com o nome atual (sem extensão) todo selecionado, com o foco no campo e o teclado aberto (na TV, OK abre o teclado). IME Done = Salvar. Botões: `PrimaryButton` “Salvar” + `TextAction` “Cancelar”. “Salvar” fica desabilitado sem mudança ou com erro. |
| Validação | Corta os espaços das pontas. Mensagem em `red` (Legenda, `liveRegion` polite) e borda do campo em `red`, só depois de digitar: vazio → “Digite um nome.” · `/ \ : * ? " < > \|` ou começando com ponto → “Não use / \ : * ? " < > \| nem ponto no início.” · mais de 80 caracteres → “Use até 80 caracteres.” · já existe (sem diferenciar maiúsculas) → “Já existe um vídeo com esse nome.” |
| Apagar | `AppDialog` “Apagar vídeo?” + Corpo: “‘{nome}’ será apagado deste aparelho. Não dá para desfazer.” Botões: `TextAction` “Cancelar” (`violetText`, **recebe o foco**, para um OK acidental não apagar) e `TextAction` “Apagar” (`red`, 5,3:1). Depois: aviso verde “Vídeo apagado.” e o card some. |
| Sistema | Arquivos de outra instalação (RN-18) abrem a confirmação do Android antes de apagar ou renomear. Se o usuário recusar, nada muda e não há aviso. Se falhar: aviso amarelo “Não foi possível apagar este vídeo.” / “Não foi possível renomear este vídeo.” + linha técnica. |
| Carregando | 3 cards vazios `Surface2`, parados (§3.6: sem shimmer), sem foco. |
| Vazio | `SignalRing` parado com `Videocam` + título “Nenhuma gravação ainda” + texto “Grave ou salve um replay e o vídeo aparece aqui. Os vídeos ficam em Filmes/ScreenMirror.” O foco vai para ←. |
| Erro | O mesmo molde do vazio, com o ícone `Warning`: “Não foi possível ler as gravações” + linha técnica + `TextAction` “Tentar de novo”, que recebe o foco. |
| Gravação em andamento | Não aparece (o arquivo ainda está pendente). Ela entra no topo ao terminar, sem recarregar a tela. |
| D-pad / foco | Ao abrir, o foco vai para a miniatura do 1º card. Dentro do card: miniatura → Compartilhar → Renomear → Apagar (← →); ↑↓ passa para os cards vizinhos. Anel de §3.5 em tudo (na TV, + escala 1,04). |
| contentDescription | Miniatura: “Assistir {nome}. Replay, 12 minutos e 4 segundos, hoje às 14:32, 1,2 GB” (o “Replay” só nos replays). Nome e legenda ficam fora do TalkBack (`clearAndSetSemantics`), porque a miniatura já os lê. Botões: “Compartilhar {nome}” · “Renomear {nome}” · “Apagar {nome}”. Campo: “Nome do vídeo”. |

### 14.4 Narração (I-13) — painel, seção NARRAÇÃO
| Item | Especificação |
|---|---|
| Chave | `SwitchRow` “Narração pelo microfone” + legenda “Sua voz entra só no vídeo gravado e no replay. Ela não sai no alto-falante.” Vem desligada e **não** é lembrada (RN-19): cada sessão começa desligada, para o microfone não ficar aberto com o replay sem a pessoa lembrar. Ao ligar sem a permissão, o pedido do Android aparece; se o usuário negar, a chave volta a desligada e aparece o aviso amarelo “Sem permissão de microfone. A narração ficou desligada.” |
| Ligada | Abaixo da chave, dois controles no molde de §12.5 (linha Item + valor `100%` em Chip + slider de §4.9, 0–100%, ← → de 5 em 5): **“Som da placa na gravação”** e **“Microfone”**. Depois, o medidor de §4.9 com o nível do microfone, e por último a dica (Legenda): “Use fone de ouvido para o som do alto-falante não entrar no microfone.” Os volumes são lembrados e ficam **liberados durante a gravação**. Sem narração, a placa grava a 100% (os sliders somem). |
| Medidor | Só acende com o microfone em uso (gravando, ou com o replay ligado). Fora disso, no lugar dele: “O nível aparece quando o microfone estiver em uso.” O app não abre o microfone só para mostrar o nível. |
| Desabilitado (45%) | **Gravando:** a chave (o aviso do topo explica). **Aparelho não deixa:** a chave fica desabilitada com a legenda “Este aparelho não deixa usar o microfone junto com o som da placa.” **Permissão negada para sempre:** a chave fica habilitada, com a legenda “Sem permissão de microfone. Libere em Configurações do Android.” + `TextAction` “Abrir configurações” (detalhes do app). **Placa sem som:** só o slider “Som da placa na gravação” fica a 45%. **Aparelho sem microfone** (comum em TV box): a seção NARRAÇÃO some. |
| Falha gravando | Se o microfone cair (ex.: uma ligação), aparece o aviso amarelo “O microfone parou. A gravação continua só com o som da placa.” O indicador some. |
| Indicador (privacidade) | Sempre que o microfone estiver capturando (gravando **ou** replay ligado), o pill de status (§4.1) mostra o ícone `Mic` (`IconSmall`, `text`) logo depois do ponto. **Com os controles ocultos ou o toque travado**, um mini `Pill` de 40dp fica no canto superior esquerdo (no lugar do cadeado), com o ponto vermelho (se estiver gravando) + `Mic`, sem foco e sem toque. **Na janela flutuante**, o `Mic` aparece ao lado do ponto de §13.4, com o mesmo contorno `bg`, porque o Android 10–11 não tem indicador do sistema. |
| contentDescription | Chave: “Narração pelo microfone”. Sliders: “Volume do som da placa na gravação” · “Volume do microfone” + stateDescription “80 por cento”. Medidor: “Nível do microfone”. Pill e mini pill: “Microfone ligado”. |
| Galeria (privacidade, PO) | O pill do cabeçalho (§14.3) aparece também sem gravar quando o microfone está capturando (replay ligado), só com o `Mic`; gravando, ponto + `Mic` + cronômetro. |

> Com replay + narração ligados, o microfone fica aberto o tempo todo enquanto o vídeo está na tela. A legenda e o indicador deixam isso visível, e a chave volta a desligada a cada sessão (RN-19).

### 14.5 Texto 30% maior e telas estreitas
- Cards de qualidade e da galeria crescem na altura (sem altura fixa), e as legendas quebram em até 2 linhas.
- Os chips do timer ficam em 3 colunas para “Desligado” caber em 360dp com fonte de 1,3×.
- Na galeria, a linha de ações nunca quebra: 3×48 + 2×`Sm` = 160dp < `GalleryCellMin`.
- No diálogo de renomear, “Salvar” e “Cancelar” vão para 2 linhas (Salvar em cima, com a largura toda) quando não couberem, como em §12.6.

### 14.6 Tokens novos (em `ui/Theme.kt`)
| Token | Valor | Uso |
|---|---|---|
| `GalleryCellMin` | 220dp | Largura mínima da coluna da galeria |
| `ThumbAspect` | 16/9 | Miniatura do card |
| `FieldMinHeight` | 56dp | Campo de texto (renomear) |
| `FieldFocusStroke` | 2dp | Borda do campo com foco |

**Ícones novos (`ui/Icons.kt`):** `VideoLibrary` (pilha de quadros com ▶, na miniatura do rodapé). Os demais já existem no `material-icons-core` (`Share`, `Edit`, `Delete`, `PlayArrow`, `Warning`, `AutoMirrored.ArrowBack`) ou em `AppIcons` (`Mic`, `Videocam`).
